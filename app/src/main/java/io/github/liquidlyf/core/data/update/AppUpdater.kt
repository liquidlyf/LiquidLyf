package io.github.liquidlyf.core.data.update

import io.github.liquidlyf.core.data.config.FeatureFlags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Where "Get the update" stands (plan 9.4, "update a", 17 Nov 2026). */
sealed interface UpdateStep {
    /** Not started: "Get the update". */
    data object Idle : UpdateStep

    /** The first time: Android must let LiquidLyf install apps ("Allow LiquidLyf to install its update"). */
    data object NeedsPermission : UpdateStep

    /** [total] from update.json; null when it doesn't say. */
    data class Downloading(val bytes: Long, val total: Long?) : UpdateStep {
        val percent: Int? get() = total?.takeIf { it > 0 }?.let { ((bytes * 100) / it).toInt().coerceIn(0, 100) }
    }

    /** Checked and handed to Android, which asks "Do you want to update this app?". */
    data object Installing : UpdateStep

    data class Failed(val reason: UpdateFailure) : UpdateStep
}

/** A56: About's "Check for updates", on the row's second line. */
sealed interface ManualCheck {
    data object Idle : ManualCheck

    data object Checking : ManualCheck

    /** No newer version for this phone (or outside the rollout, or no stable release). */
    data object UpToDate : ManualCheck

    /** A newer version: the card shows under the row. Nothing downloads until "Get the update". */
    data object Found : ManualCheck

    /** [offline]: the app's network words; otherwise its "something went wrong". */
    data class Failed(val offline: Boolean) : ManualCheck
}

enum class UpdateFailure {
    /** Offline, or the download stopped. */
    Network,

    /** Not the file the release lists: it was deleted. */
    WrongFile,

    /** Android didn't install it (refused, or the person said no). */
    Install,
}

/** The download, as [ApkDownloader] does it. */
fun interface ApkDownloads {
    fun download(info: UpdateInfo): Flow<ApkDownload>
}

/** Android's installer, as [ApkInstaller] uses it. */
interface ApkInstalls {
    fun canInstall(): Boolean

    fun install(apk: File)

    /** Android refused, or the person cancelled its question ([android.content.pm.PackageInstaller] statuses). */
    val failures: Flow<Int>
}

/**
 * The in-app update (plan 9.4). [state] says what the app shows: nothing, Home's dismissible
 * "Update available" card, or the blocking "Please update" screen (below update.json's
 * minSupportedVersionCode or Remote Config's `force_update_below_version_code`). [step] is where
 * "Get the update" stands. Both screens share it, and it lives in the app's scope, so a download
 * goes on while the person moves around the app.
 *
 * The rules: it downloads only on a tap, only the release's own APK (update.json's link, checked
 * by [AppUpdates.parse]), checks its SHA-256 while writing ([ApkDownloader]), and Android always
 * asks before it installs. The APK is deleted at the next start, installed or not.
 */
class AppUpdater(
    private val checker: AppUpdateChecker,
    private val downloads: ApkDownloads,
    private val installs: ApkInstalls,
    private val flags: FeatureFlags,
    private val installedVersionCode: Int,
    private val scope: CoroutineScope,
) {
    private val shown = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = shown.asStateFlow()

    private val current = MutableStateFlow<UpdateStep>(UpdateStep.Idle)
    val step: StateFlow<UpdateStep> = current.asStateFlow()

    private var download: Job? = null

    /** The card stands in for a required update found mid-use (shown as Please update at the next open or return). */
    @Volatile private var requiredAsCard = false

    /** D's §40 d: "Not now" on that card hides it until the next open or return. */
    @Volatile private var requiredCardHidden = false

    private val manualState = MutableStateFlow<ManualCheck>(ManualCheck.Idle)
    val manual: StateFlow<ManualCheck> = manualState.asStateFlow()

    /** The checked APK of the version on offer, so "Retry" after Android's "no" needn't download again. */
    @Volatile private var ready: Pair<Int, File>? = null

    /**
     * [visible] and [waiting] change together under it: the download ends on a background thread
     * (the app's scope) while the person may come back on the main one. Without it, the file could
     * be put aside just after the return looked for it, and wait for the next return.
     */
    private val handover = Any()

    /** On screen (MainActivity's onStart to onStop). Android 10+ won't let a hidden app open its installer. */
    private var visible = false

    /** Downloaded while the app was hidden: Android's question opens when the person comes back. */
    private var waiting: File? = null

    init {
        // A check (the daily one, or at the app's start) or "Not now" saved something.
        scope.launch { checker.changes.collect { refresh(requiredNow = false) } }
        scope.launch {
            installs.failures.collect { current.compareAndSet(UpdateStep.Installing, UpdateStep.Failed(UpdateFailure.Install)) }
        }
    }

    /**
     * [requiredNow] false: a check finished while the app is in use. A newly required update then
     * shows as the card until the next open or return, never over a half-filled form (D's §39).
     */
    suspend fun refresh(requiredNow: Boolean = true) {
        val next = try {
            checker.state(installedVersionCode, flags.forceUpdateBelowVersionCode())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return // keep what was shown
        }
        if (requiredNow) requiredCardHidden = false
        val asCard = !requiredNow && next is UpdateState.Required && shown.value !is UpdateState.Required
        requiredAsCard = asCard
        shown.value = when {
            asCard && requiredCardHidden -> UpdateState.None
            asCard -> UpdateState.Available((next as UpdateState.Required).info)
            else -> next
        }
    }

    /** "Get the update", "Retry", and the Please update screen's button. */
    fun getUpdate() {
        val info = offered() ?: return
        if (download?.isActive == true || current.value == UpdateStep.Installing) return
        if (!installs.canInstall()) {
            current.value = UpdateStep.NeedsPermission
            return
        }
        val checked = ready?.takeIf { (version, apk) -> version == info.versionCode && apk.exists() }?.second
        download = scope.launch {
            if (checked != null) {
                install(checked)
                return@launch
            }
            current.value = UpdateStep.Downloading(0, info.apkSizeBytes)
            downloads.download(info).collect { d ->
                when (d) {
                    is ApkDownload.Progress -> current.value = UpdateStep.Downloading(d.bytes, d.total)
                    is ApkDownload.Ready -> {
                        ready = info.versionCode to d.apk
                        val now = synchronized(handover) { visible.also { if (!it) waiting = d.apk } }
                        if (now) install(d.apk)
                    }
                    is ApkDownload.Failed -> current.value = UpdateStep.Failed(
                        if (d.reason == ApkDownload.Reason.WrongFile) UpdateFailure.WrongFile else UpdateFailure.Network,
                    )
                }
            }
        }
    }

    private suspend fun install(apk: File) {
        current.value = UpdateStep.Installing
        try {
            withContext(Dispatchers.IO) { installs.install(apk) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            current.value = UpdateStep.Failed(UpdateFailure.Install)
        }
    }

    /** "Cancel" while it downloads, or on the permission question. The half file is deleted. */
    fun cancel() {
        download?.cancel()
        download = null
        if (current.value != UpdateStep.Installing) current.value = UpdateStep.Idle
    }

    /**
     * A56, About's "Check for updates". A second tap while checking does nothing. A required
     * update shows Please update at once (the person asked); a newer one shows the card, and
     * nothing downloads until "Get the update".
     */
    fun checkNow() {
        if (manualState.value == ManualCheck.Checking) return
        manualState.value = ManualCheck.Checking
        scope.launch {
            val result = try {
                checker.checkNow()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateCheck.Failed
            }
            manualState.value = when (result) {
                UpdateCheck.Offline -> ManualCheck.Failed(offline = true)
                UpdateCheck.Failed -> ManualCheck.Failed(offline = false)
                else -> {
                    refresh(requiredNow = true)
                    if (shown.value == UpdateState.None) ManualCheck.UpToDate else ManualCheck.Found
                }
            }
        }
    }

    /** Leaving About: the row starts afresh next time (a check under way still finishes and is saved). */
    fun clearManual() {
        if (manualState.value != ManualCheck.Checking) manualState.value = ManualCheck.Idle
    }

    /** "Not now": the card goes for a few days ([AppUpdateChecker.DISMISS_FOR]). */
    fun notNow() {
        val info = (shown.value as? UpdateState.Available)?.info ?: return
        cancel()
        if (requiredAsCard) {
            // A required update can't be put off for days: only until the next open or return.
            requiredCardHidden = true
            shown.value = UpdateState.None
            return
        }
        scope.launch { checker.dismiss(info.versionCode) }
    }

    /**
     * The app is on screen again (MainActivity.onStart). Back from Android's "Install unknown apps"
     * switch: if it's on now, the update goes on by itself (that's still the person's own tap).
     * Back while Android's question was open (it closed without an answer, as when the phone went
     * to Home): it wasn't installed. If Android restarted the app after the switch, nothing goes on
     * by itself: the card is back, ready for one tap.
     */
    fun onAppVisible() {
        val away = synchronized(handover) {
            visible = true
            waiting.also { waiting = null }
        }
        scope.launch { refresh() }
        when (current.value) {
            UpdateStep.NeedsPermission -> if (installs.canInstall()) {
                current.value = UpdateStep.Idle
                getUpdate()
            }
            UpdateStep.Installing -> current.compareAndSet(UpdateStep.Installing, UpdateStep.Failed(UpdateFailure.Install))
            else -> Unit
        }
        // Downloaded while away: Android's question now.
        if (away != null) download = scope.launch { install(away) }
    }

    /** MainActivity.onStop. */
    fun onAppHidden() {
        synchronized(handover) { visible = false }
    }

    private fun offered(): UpdateInfo? = when (val s = shown.value) {
        is UpdateState.Available -> s.info
        is UpdateState.Required -> s.info
        UpdateState.None -> null
    }
}
