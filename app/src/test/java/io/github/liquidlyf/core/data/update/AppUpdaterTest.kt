package io.github.liquidlyf.core.data.update

import io.github.liquidlyf.core.util.Clock
import io.github.liquidlyf.testing.FakeFeatureFlags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * A54 (plan 9.4, "update a"): the card's and the Please update screen's steps, with a real checker
 * (a local server, a temp folder) and stand-ins for the download and Android's installer.
 */
class AppUpdaterTest {
    @get:Rule val tmp = TemporaryFolder()

    private val server = MockWebServer()
    private var now = Instant.parse("2026-12-18T06:00:00Z")
    private lateinit var checker: AppUpdateChecker
    private lateinit var apk: File

    private val installs = FakeInstalls()
    private var downloads = 0
    private var script: (UpdateInfo) -> Flow<ApkDownload> = { flowOf(ApkDownload.Progress(50, 100), ApkDownload.Ready(apk)) }
    private val downloader = ApkDownloads { info -> downloads++; script(info) }

    @Before fun setUp() {
        server.start()
        checker = AppUpdateChecker(
            OkHttpClient(),
            server.url("/liquidlyf/LiquidLyf/releases/latest/download/update.json").toString(),
            AppUpdateStore(File(tmp.root, "update")),
            Clock { now },
            enabled = true,
        )
        apk = tmp.newFile("LiquidLyf-12.apk")
    }

    @After fun tearDown() = server.close()

    private class FakeInstalls(var allowed: Boolean = true, var throwOnInstall: Boolean = false) : ApkInstalls {
        /** Written on the installer's own thread (as Android's), read by the test. */
        val installed: MutableList<File> = java.util.concurrent.CopyOnWriteArrayList()
        val refusals = MutableSharedFlow<Int>(extraBufferCapacity = 1)
        override fun canInstall() = allowed
        override fun install(apk: File) {
            if (throwOnInstall) throw IOException("no space")
            // Copying into Android's install session takes a moment: a test that doesn't wait for it fails every time.
            Thread.sleep(20)
            installed += apk
        }
        override val failures: Flow<Int> = refusals
    }

    /**
     * [opened]: as at the app's start (onAppVisible), whose refresh runs on its own thread. A test
     * that publishes a required update right after must not open first, or that refresh may read it
     * (Please update at once) or not (the card), depending on the machine's speed (release run
     * 50158249832 failed on CI so, while the same commit passed minutes before).
     */
    private fun TestScope.updater(flags: FakeFeatureFlags = FakeFeatureFlags(), opened: Boolean = true) =
        AppUpdater(checker, downloader, installs, flags, installedVersionCode = 11, scope = backgroundScope).also { if (opened) it.onAppVisible() }

    /** GitHub's update.json now offers [version]. */
    private suspend fun offer(version: Int = 12, minSupported: Int = 0, rollout: Int = 100) {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"versionCode": $version, "versionName": "1.0.$version",
                    "apkUrl": "https://github.com/liquidlyf/LiquidLyf/releases/download/v1.0.$version/LiquidLyf.apk",
                    "sha256": "${"a".repeat(64)}", "notesUrl": "https://github.com/liquidlyf/LiquidLyf/releases/tag/v1.0.$version",
                    "rolloutPercent": $rollout, "minSupportedVersionCode": $minSupported, "apkSizeBytes": 100}""",
            ).build(),
        )
        checker.checkIfDue(Duration.ZERO)
    }

    /** The checker and the install run on real threads: wait in real time, not runTest's virtual time. */
    private suspend fun <T> real(block: suspend () -> T): T =
        withContext(Dispatchers.Default.limitedParallelism(1)) { withTimeout(30_000) { block() } }

    private suspend fun AppUpdater.stepIs(expected: UpdateStep) = real { step.first { it == expected } }

    private suspend fun AppUpdater.stateIs(test: (UpdateState) -> Boolean) = real { state.first(test) }

    private suspend fun until(condition: () -> Boolean) = real { while (!condition()) delay(10) }

    @Test
    fun `Get the update downloads, checks and hands the file to Android`() = runTest {
        offer()
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Installing)
        // "Installing" shows just before the file goes to Android's installer, on its own thread.
        until { installs.installed.isNotEmpty() }
        assertEquals(listOf(apk), installs.installed)
        assertEquals(1, downloads)
    }

    @Test
    fun `the first-time step comes before any download, and the switch going on carries on`() = runTest {
        offer()
        installs.allowed = false
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.getUpdate()
        assertEquals(UpdateStep.NeedsPermission, updater.step.value)
        assertEquals(0, downloads)
        // Back from Android's switch, still off: the explanation stays, with no error.
        updater.onAppHidden()
        updater.onAppVisible()
        assertEquals(UpdateStep.NeedsPermission, updater.step.value)
        // Back with it on: on to the download and Android's question.
        updater.onAppHidden()
        installs.allowed = true
        updater.onAppVisible()
        updater.stepIs(UpdateStep.Installing)
        assertEquals(1, downloads)
    }

    @Test
    fun `Cancel on the first-time step goes back to Get the update`() = runTest {
        offer()
        installs.allowed = false
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.getUpdate()
        updater.cancel()
        assertEquals(UpdateStep.Idle, updater.step.value)
    }

    @Test
    fun `Cancel stops the download`() = runTest {
        offer()
        var stopped = false
        script = {
            flow {
                emit(ApkDownload.Progress(42, 100))
                try {
                    awaitCancellation()
                } finally {
                    stopped = true
                }
            }
        }
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Downloading(42, 100))
        assertEquals(42, (updater.step.value as UpdateStep.Downloading).percent)
        updater.cancel()
        assertEquals(UpdateStep.Idle, updater.step.value)
        until { stopped }
        assertTrue(installs.installed.isEmpty())
    }

    @Test
    fun `each failure says why`() = runTest {
        offer()
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }

        script = { flowOf(ApkDownload.Failed(ApkDownload.Reason.Network)) }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Failed(UpdateFailure.Network))

        script = { flowOf(ApkDownload.Progress(100, 100), ApkDownload.Failed(ApkDownload.Reason.WrongFile)) }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Failed(UpdateFailure.WrongFile))

        script = { flowOf(ApkDownload.Ready(apk)) }
        installs.throwOnInstall = true
        updater.getUpdate()
        updater.stepIs(UpdateStep.Failed(UpdateFailure.Install))
        assertTrue(installs.installed.isEmpty())
    }

    @Test
    fun `Retry after Android's no reuses the checked file`() = runTest {
        offer()
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Installing)
        // Android answers only after the file is handed over (the session's commit): then the person taps Cancel.
        until { installs.installed.size == 1 }
        installs.refusals.emit(3)
        updater.stepIs(UpdateStep.Failed(UpdateFailure.Install))
        updater.getUpdate()
        until { installs.installed.size >= 2 }
        assertEquals(listOf(apk, apk), installs.installed)
        assertEquals(1, downloads)
    }

    @Test
    fun `Android's question closed without an answer counts as not installed`() = runTest {
        offer()
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Installing)
        updater.onAppHidden()
        updater.onAppVisible()
        assertEquals(UpdateStep.Failed(UpdateFailure.Install), updater.step.value)
    }

    @Test
    fun `a download that ends while the app is hidden waits for the return`() = runTest {
        offer()
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.onAppHidden()
        updater.getUpdate()
        until { downloads > 0 }
        // Android 10+ won't let a hidden app open its installer: nothing yet.
        assertTrue(installs.installed.isEmpty())
        updater.onAppVisible()
        updater.stepIs(UpdateStep.Installing)
        // Release run 50158249832 failed here on CI: the list was read before the installer's thread added to it.
        until { installs.installed.isNotEmpty() }
        assertEquals(listOf(apk), installs.installed)
    }

    @Test
    fun `Not now hides the card for 3 days, and a newer version shows at once`() = runTest {
        offer(version = 12)
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.notNow()
        updater.stateIs { it == UpdateState.None }

        // Still hidden after a restart, 2 days on.
        now += Duration.ofDays(2)
        val restarted = updater()
        restarted.refresh()
        assertEquals(UpdateState.None, restarted.state.value)

        now += Duration.ofDays(1)
        restarted.refresh()
        assertTrue(restarted.state.value is UpdateState.Available)

        restarted.notNow()
        restarted.stateIs { it == UpdateState.None }
        offer(version = 13)
        restarted.stateIs { (it as? UpdateState.Available)?.info?.versionCode == 13 }
    }

    @Test
    fun `a required update can't be hidden, and shows only at an open or a return`() = runTest {
        val updater = updater(opened = false)
        offer(version = 12, minSupported = 12)
        // Found while the app is in use: the card for now, never over a half-filled form.
        updater.stateIs { it is UpdateState.Available }
        updater.onAppHidden()
        updater.onAppVisible()
        updater.stateIs { it is UpdateState.Required }
        updater.notNow()
        updater.refresh()
        assertTrue(updater.state.value is UpdateState.Required)
    }

    @Test
    fun `Remote Config's switch forces Please update, ignoring the rollout`() = runTest {
        offer(version = 12, rollout = 0)
        assertEquals(UpdateState.None, checker.state(11))
        val updater = updater(FakeFeatureFlags(forceUpdateBelow = 12))
        updater.stateIs { it is UpdateState.Required }
    }

    private suspend fun AppUpdater.manualIs(expected: ManualCheck) = real { manual.first { it == expected } }

    /** What GitHub's update.json says next, without checking yet. */
    private fun answer(version: Int = 12, rollout: Int = 100) = server.enqueue(
        MockResponse.Builder().code(200).body(
            """{"versionCode": $version, "versionName": "1.0.$version",
                "apkUrl": "https://github.com/liquidlyf/LiquidLyf/releases/download/v1.0.$version/LiquidLyf.apk",
                "sha256": "${"a".repeat(64)}", "notesUrl": "https://github.com/liquidlyf/LiquidLyf/releases/tag/v1.0.$version",
                "rolloutPercent": $rollout, "apkSizeBytes": 100}""",
        ).build(),
    )

    @Test
    fun `Check for updates asks now, ignores Not now, and downloads nothing by itself`() = runTest {
        offer(version = 12)
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        updater.notNow()
        updater.stateIs { it == UpdateState.None }
        // Minutes later: the 24 h timer would say "not due", and Not now hides the card.
        now += Duration.ofMinutes(5)
        answer(version = 12)
        updater.checkNow()
        updater.manualIs(ManualCheck.Found)
        assertTrue(updater.state.value is UpdateState.Available)
        assertEquals(2, server.requestCount)
        assertEquals(UpdateStep.Idle, updater.step.value)
        assertEquals(0, downloads)
    }

    @Test
    fun `Check for updates respects the rollout`() = runTest {
        val updater = updater()
        answer(version = 12, rollout = 0)
        updater.checkNow()
        updater.manualIs(ManualCheck.UpToDate)
        assertEquals(UpdateState.None, updater.state.value)
    }

    @Test
    fun `Check for updates says offline, or that something went wrong`() = runTest {
        val updater = updater()
        server.enqueue(MockResponse.Builder().code(503).build())
        updater.checkNow()
        updater.manualIs(ManualCheck.Failed(offline = false))
        server.close()
        updater.checkNow()
        updater.manualIs(ManualCheck.Failed(offline = true))
    }

    @Test
    fun `Check for updates that finds a required one opens Please update at once`() = runTest {
        val updater = updater()
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"versionCode": 12, "versionName": "1.0.12",
                    "apkUrl": "https://github.com/liquidlyf/LiquidLyf/releases/download/v1.0.12/LiquidLyf.apk",
                    "sha256": "${"a".repeat(64)}", "notesUrl": "https://github.com/liquidlyf/LiquidLyf/releases/tag/v1.0.12",
                    "minSupportedVersionCode": 12}""",
            ).build(),
        )
        updater.checkNow()
        updater.manualIs(ManualCheck.Found)
        assertTrue(updater.state.value is UpdateState.Required)
    }

    @Test
    fun `Not now after an error closes the card`() = runTest {
        offer()
        val updater = updater()
        updater.stateIs { it is UpdateState.Available }
        script = { flowOf(ApkDownload.Failed(ApkDownload.Reason.Network)) }
        updater.getUpdate()
        updater.stepIs(UpdateStep.Failed(UpdateFailure.Network))
        updater.notNow()
        assertEquals(UpdateStep.Idle, updater.step.value)
        updater.stateIs { it == UpdateState.None }
    }

    @Test
    fun `Not now on a required update's card hides it only until the next open or return`() = runTest {
        val updater = updater(opened = false)
        offer(version = 12, minSupported = 12)
        updater.stateIs { it is UpdateState.Available }
        updater.notNow()
        assertEquals(UpdateState.None, updater.state.value)
        // Checked again while in use: still hidden.
        updater.refresh(requiredNow = false)
        assertEquals(UpdateState.None, updater.state.value)
        // The next return: Please update.
        updater.onAppHidden()
        updater.onAppVisible()
        updater.stateIs { it is UpdateState.Required }
    }

    @Test
    fun `nothing offered, nothing happens`() = runTest {
        val updater = updater()
        updater.refresh()
        assertEquals(UpdateState.None, updater.state.value)
        updater.getUpdate()
        assertEquals(UpdateStep.Idle, updater.step.value)
        assertEquals(0, downloads)
    }
}
