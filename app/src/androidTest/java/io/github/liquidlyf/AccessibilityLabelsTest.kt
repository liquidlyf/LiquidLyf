package io.github.liquidlyf

import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityHierarchyCheckResult
import com.google.android.apps.common.testing.accessibility.framework.Parameters
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage
import com.mikepenz.aboutlibraries.util.withJson
import io.github.liquidlyf.core.data.geo.BdGeoParser
import io.github.liquidlyf.core.data.geo.GeoRepository
import io.github.liquidlyf.core.data.push.LocalAlert
import io.github.liquidlyf.core.data.session.SessionState
import io.github.liquidlyf.core.designsystem.LiquidLyfTheme
import io.github.liquidlyf.core.designsystem.components.LocalSnackbarHostState
import io.github.liquidlyf.core.domain.EligibilityCalculator
import io.github.liquidlyf.core.domain.PhoneDisplay
import io.github.liquidlyf.core.model.AppLocale
import io.github.liquidlyf.core.model.BloodGroup
import io.github.liquidlyf.core.model.DonorResponse
import io.github.liquidlyf.core.model.InboxItem
import io.github.liquidlyf.core.model.InboxType
import io.github.liquidlyf.core.model.PatientCondition
import io.github.liquidlyf.core.model.RequestContact
import io.github.liquidlyf.core.model.ResponseStatus
import io.github.liquidlyf.core.model.UserProfile
import io.github.liquidlyf.core.util.Clock
import io.github.liquidlyf.feature.auth.ForgotPasswordScreen
import io.github.liquidlyf.feature.auth.ForgotPasswordUiState
import io.github.liquidlyf.feature.auth.SignInScreen
import io.github.liquidlyf.feature.auth.SignInUiState
import io.github.liquidlyf.feature.auth.SignUpScreen
import io.github.liquidlyf.feature.auth.SignUpUiState
import io.github.liquidlyf.feature.auth.VerifyEmailScreen
import io.github.liquidlyf.feature.auth.VerifyEmailUiState
import io.github.liquidlyf.feature.home.HomeScreen
import io.github.liquidlyf.feature.home.HomeUiState
import io.github.liquidlyf.feature.notifications.InboxEntry
import io.github.liquidlyf.feature.notifications.InboxScreen
import io.github.liquidlyf.feature.notifications.InboxUiState
import io.github.liquidlyf.feature.onboarding.OnboardingScreen
import io.github.liquidlyf.feature.profilesetup.BecomeDonorScreen
import io.github.liquidlyf.feature.profilesetup.BecomeDonorUiState
import io.github.liquidlyf.feature.profilesetup.ProfileSetupScreen
import io.github.liquidlyf.feature.profilesetup.ProfileSetupUiState
import io.github.liquidlyf.feature.profilesetup.SetupDraft
import io.github.liquidlyf.feature.request.create.CreateRequestScreen
import io.github.liquidlyf.feature.request.create.CreateRequestUiState
import io.github.liquidlyf.feature.request.create.CreateRequestViewModel
import io.github.liquidlyf.feature.request.create.OpenRequestLimit
import io.github.liquidlyf.feature.request.create.RequestForm
import io.github.liquidlyf.feature.request.detail.RequestDetailRoute
import io.github.liquidlyf.feature.request.detail.RequestDetailViewModel
import io.github.liquidlyf.feature.request.list.OfferItem
import io.github.liquidlyf.feature.request.list.PagedList
import io.github.liquidlyf.feature.request.list.RequestsScreen
import io.github.liquidlyf.feature.request.list.RequestsTab
import io.github.liquidlyf.feature.request.list.RequestsUiState
import io.github.liquidlyf.feature.settings.NotificationPrefsScreen
import io.github.liquidlyf.feature.settings.NotificationPrefsUiState
import io.github.liquidlyf.navigation.AppNavigationBar
import io.github.liquidlyf.navigation.TopLevelDestination
import io.github.liquidlyf.testing.FakeNetworkMonitor
import io.github.liquidlyf.testing.FakeOfferRepository
import io.github.liquidlyf.testing.FakeProfileRepository
import io.github.liquidlyf.testing.FakeReminders
import io.github.liquidlyf.testing.FakeRequestRepository
import io.github.liquidlyf.testing.FakeSafetyRepository
import io.github.liquidlyf.testing.FakeSessionManager
import io.github.liquidlyf.testing.FakeWorkerClient
import io.github.liquidlyf.testing.TestData
import io.github.liquidlyf.testing.request
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Phase 3 acceptance "TalkBack can complete sign-in", and the same for the Phase 4 request loop:
 * every control on these screens has a label TalkBack can read (text or a content description),
 * every text field has a label, and every control is at least 48 dp in both directions. Runs the
 * real screens on the phone.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityLabelsTest {

    @get:Rule
    val compose = createComposeRule()

    /**
     * Phase 8: `-Pandroid.testInstrumentationRunnerArguments.locale=bn` runs every check in that
     * language (Bangla text is longer: labels and 48 dp must still hold), and `screenshots=true`
     * saves each checked screen to the app's files folder (`a11y-<locale>/`), e.g. for the README.
     */
    private val arguments = InstrumentationRegistry.getArguments()
    private val localeTag: String? = arguments.getString("locale")
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val context: android.content.Context = localeTag?.let { tag ->
        target.createConfigurationContext(android.content.res.Configuration(target.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(tag)) })
    } ?: target

    /** Place names follow the test's language too. */
    private val appLocale = if (localeTag == "bn") io.github.liquidlyf.core.model.AppLocale.BN else io.github.liquidlyf.core.model.AppLocale.EN

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalContext provides context,
                androidx.compose.ui.platform.LocalConfiguration provides context.resources.configuration,
                androidx.compose.ui.platform.LocalResources provides context.resources,
                LocalSnackbarHostState provides SnackbarHostState(),
                // 8.5: fontScale=2 draws every screen at 200% text size (no clipped text; it scrolls).
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    androidx.compose.ui.platform.LocalDensity.current.density,
                    arguments.getString("fontScale")?.toFloatOrNull() ?: androidx.compose.ui.platform.LocalDensity.current.fontScale,
                ),
            ) {
                LiquidLyfTheme { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun saveScreenshot(screen: String) {
        if (arguments.getString("screenshots") != "true") return
        val image = runCatching { compose.onRoot().captureToImage().asAndroidBitmap() }.getOrNull() ?: return
        val scale = arguments.getString("fontScale")?.let { "-fs$it" }.orEmpty()
        val dir = java.io.File(target.getExternalFilesDir(null), "a11y-${localeTag ?: "en"}$scale").apply { mkdirs() }
        val name = screen.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        java.io.File(dir, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun SemanticsNode.label(): String? =
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()?.takeIf { it.isNotBlank() }
            ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }?.takeIf { it.isNotBlank() }

    /** Fails with a list of every unlabelled or too-small control on the screen. */
    private fun assertControlsAreLabelledAndBigEnough(screen: String) {
        val problems = mutableListOf<String>()
        val minPx = with(compose.density) { 48.dp.toPx() } - 1f // rounding
        val all = compose.onAllNodes(hasClickAction() or hasSetTextAction()).fetchSemanticsNodes()
        // With enlarged text (fontScale) much of a screen is below the fold: check what is fully on
        // screen. A control cut by the screen edge has clipped touch bounds and would measure small.
        val scaled = (arguments.getString("fontScale")?.toFloatOrNull() ?: 1f) > 1f
        // The display, not one root: an open menu or dialog is a second window.
        val screenWidth = target.resources.displayMetrics.widthPixels
        val screenHeight = target.resources.displayMetrics.heightPixels
        val controls = if (!scaled) all else all.filter { n ->
            val b = n.boundsInRoot
            b.left >= 0f && b.top >= 0f && b.right <= screenWidth && b.bottom <= screenHeight
        }
        assertTrue("$screen: found no controls at all, so the check proves nothing", controls.size >= if (scaled) 1 else 2)
        for (node in controls) {
            val label = node.label()
            if (label == null) problems += "no label: node ${node.id} ${node.config}"
            // Touch bounds are clipped to the screen, so a control scrolled out of view measures 0;
            // its own layout size still counts there.
            val touch = node.touchBoundsInRoot
            val width = maxOf(touch.width, node.size.width.toFloat())
            val height = maxOf(touch.height, node.size.height.toFloat())
            if (width < minPx || height < minPx) {
                problems += "smaller than 48 dp (${width.toInt()}x${height.toInt()} px): \"$label\""
            }
        }
        // 8.5: no words silently cut off. A text too long for its space must wrap, scroll or end in
        // "…" (a one-line tab once showed only "আমার" of the Bangla "আমার অনুরোধ"). Cut means lines
        // dropped by maxLines, or a line whose letters are wider than the text's box. (Compose's own
        // overflow flags compare the box with the width the text was laid out at, so they also flag
        // texts that fit.)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                for (layout in layouts) {
                    brokenWords(layout).forEach { problems += "word broken across lines: \"$it\" in \"${layout.layoutInput.text}\"" }
                    if (layout.layoutInput.overflow != TextOverflow.Clip) continue
                    val widest = (0 until layout.lineCount).maxOfOrNull { layout.getLineRight(it) - layout.getLineLeft(it) } ?: 0f
                    if (layout.multiParagraph.didExceedMaxLines || widest > layout.size.width + 1f) {
                        val dropped = if (layout.multiParagraph.didExceedMaxLines) ", lines dropped" else ""
                        problems += "text cut off (box ${layout.size.width} px, widest line ${widest.toInt()} px$dropped): " +
                            "\"${layout.layoutInput.text}\""
                    }
                }
            }
        // 8.5: the Accessibility Scanner's own checks (labels, touch targets, contrast, duplicate
        // descriptions, clickable bounds…), on every window of the app.
        scannerResults(screen).filter { it.type == AccessibilityCheckResultType.ERROR }.forEach { problems += "ATF: ${it.describe()}" }
        saveScreenshot(screen)
        assertTrue("$screen:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /**
     * The Accessibility Scanner's checks (the Accessibility Test Framework, latest preset), run the
     * way the Scanner runs them: on what an accessibility service sees of this app's windows (a
     * sheet or a menu is a window of its own), with a screenshot for the contrast checks. Warnings
     * go to the log under "LiquidLyfA11y"; errors fail the screen.
     */
    private fun scannerResults(screen: String): List<AccessibilityHierarchyCheckResult> {
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        runCatching { automation.waitForIdle(300, 3_000) } // a spinner never idles; the screen is drawn anyway
        val windows = automation.windows.filter { it.root?.packageName == target.packageName }
        assertTrue("no window of ${target.packageName} found for the Scanner's checks", windows.isNotEmpty())
        val hierarchy = AccessibilityHierarchyAndroid.newBuilder(windows, target).build()
        val parameters = Parameters().apply { automation.takeScreenshot()?.let { putScreenCapture(BitmapImage(it)) } }
        val results = AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)
            .flatMap { it.runCheckOnHierarchy(hierarchy, null, parameters) }
        results.filter { it.type == AccessibilityCheckResultType.WARNING }.forEach { Log.w("LiquidLyfA11y", "$screen: ${it.describe()}") }
        return results
    }

    private fun AccessibilityHierarchyCheckResult.describe(): String {
        // Explicit types: ATF's own nullness annotations aren't on the test classpath.
        val e: ViewHierarchyElement? = getElement()
        val what = listOfNotNull(e?.getText()?.toString(), e?.getContentDescription()?.toString()).joinToString(" / ")
        val bounds: Any? = e?.getBoundsInScreen() // where on the screen, when the item has no text
        val check: Class<*>? = getSourceCheckClass()
        return "${check?.simpleName}: ${getMessage(Locale.ENGLISH)} [$what] at $bounds"
    }

    /**
     * Short words a line break cut in two ("Offer/ed", "কাছাকা/ছি"): their box is too narrow. A word
     * longer than [LONG_WORD] (a web address on a narrow phone) may have to break.
     */
    private fun brokenWords(layout: TextLayoutResult): List<String> {
        val text = layout.layoutInput.text.text
        fun Char.inWord() = isLetterOrDigit() || Character.getType(this).toByte() in WORD_MARKS
        return (0 until layout.lineCount - 1).mapNotNull { line ->
            val end = layout.getLineEnd(line)
            if (end !in 1 until text.length || !text[end - 1].inWord() || !text[end].inWord()) return@mapNotNull null
            var start = end - 1
            while (start > 0 && text[start - 1].inWord()) start--
            var stop = end
            while (stop < text.length && text[stop].inWord()) stop++
            text.substring(start, stop).takeIf { it.length <= LONG_WORD }
        }
    }

    private companion object {
        const val LONG_WORD = 14

        /** Bangla vowel signs, the hasanta and the nukta are marks, not letters; ZWJ/ZWNJ join letters. */
        val WORD_MARKS = setOf(Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.FORMAT)
    }

    /** Proof that the Accessibility Test Framework really runs here: it must reject this button. */
    @Test
    fun theFrameworkChecksRunAndCatchATinyUnlabelledButton() {
        show { Box(Modifier.size(20.dp).clickable {}) }
        val results = scannerResults("self-test")
        assertTrue(
            "ATF passed a 20 dp button without a label: ${results.map { it.describe() }}",
            results.any { it.type == AccessibilityCheckResultType.ERROR },
        )
    }

    @Test
    fun onboarding() {
        show { OnboardingScreen(onFinished = {}) }
        assertControlsAreLabelledAndBigEnough("Onboarding")
    }

    @Test
    fun signInIncludingGoogle() {
        show { SignInScreen(SignInUiState(), {}, {}, {}, {}, {}, onContinueWithGoogle = {}) }
        assertControlsAreLabelledAndBigEnough("Sign in")
    }

    @Test
    fun signUp() {
        show { SignUpScreen(SignUpUiState(), {}, {}, {}, {}, {}, {}) }
        assertControlsAreLabelledAndBigEnough("Sign up")
    }

    @Test
    fun verifyEmail() {
        show { VerifyEmailScreen(VerifyEmailUiState(email = "rahim@example.test", resendIn = 0), {}, {}, {}) }
        assertControlsAreLabelledAndBigEnough("Verify email")
    }

    @Test
    fun forgotPassword() {
        show { ForgotPasswordScreen(ForgotPasswordUiState(), {}, {}, {}) }
        assertControlsAreLabelledAndBigEnough("Forgot password")
    }

    @Test
    fun everyProfileSetupStep() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val geo = context.assets.open("bd-geo.json").bufferedReader().use { BdGeoParser.parse(it.readText()) }
        val draft = SetupDraft(uid = "u1", division = "BD30", district = "BD3026", upazila = "BD30262000", bloodGroup = "B_POS")
        val step = mutableIntStateOf(0)
        // The short setup (D1), then the 3 steps of Become a donor.
        show {
            if (step.intValue == 0) {
                ProfileSetupScreen(ProfileSetupUiState(draft = draft, geo = geo, loaded = true, needsTerms = true), appLocale, {}, {}, {}, {})
            } else {
                BecomeDonorScreen(BecomeDonorUiState(draft.copy(step = step.intValue - 1)), {}, {}, {})
            }
        }
        for (s in 0..3) {
            compose.runOnUiThread { step.intValue = s }
            compose.waitForIdle()
            assertControlsAreLabelledAndBigEnough(if (s == 0) "Short setup" else "Become a donor step $s")
        }
    }

    // ---- Phase 4: the request loop ----

    private val geo by lazy {
        InstrumentationRegistry.getInstrumentation().targetContext.assets.open("bd-geo.json").bufferedReader().use { BdGeoParser.parse(it.readText()) }
    }

    @Test
    fun home() {
        val me = TestData.profile()
        val eligibility = EligibilityCalculator().evaluate(me, TestData.NOW)!!
        val feed = listOf(TestData.request(id = "r1"), TestData.request(id = "r2").copy(condition = PatientCondition.SURGERY))
        show { HomeScreen(HomeUiState(me, eligibility, available = true, requests = feed, geo = geo), online = false, {}, {}, {}, {}, {}) }
        assertControlsAreLabelledAndBigEnough("Home")
    }

    @Test
    fun everyRequestsTab() {
        val r = TestData.request(id = "r1")
        val offer = DonorResponse("uid-1", "r1", "requester-1", ResponseStatus.OFFERED, "Rahim U.", BloodGroup.B_POS, null, null, TestData.NOW, TestData.NOW)
        val tab = mutableStateOf(RequestsTab.NEARBY)
        show {
            val state = RequestsUiState(
                tab = tab.value,
                nearby = PagedList(listOf(r, TestData.request(id = "r2")), loaded = true),
                mine = PagedList(loaded = true), // empty: the "Request blood" action
                offers = PagedList(listOf(OfferItem(offer, r)), loaded = true),
                geo = geo,
            )
            RequestsScreen(state, online = true, {}, {}, {}, {}, {})
        }
        for (t in RequestsTab.entries) {
            compose.runOnUiThread { tab.value = t }
            compose.waitForIdle()
            assertControlsAreLabelledAndBigEnough("Requests, ${t.name}")
        }
    }

    @Test
    fun everyCreateRequestStepAndTheLimit() {
        val form = RequestForm(
            bloodGroup = "B_POS", division = "BD30", district = "BD3026", upazila = "BD30262000",
            hospitalName = "Dhaka Medical College Hospital", urgency = "PLANNED", contactName = "Rahim", contactPhone = "01712345678",
        )
        val state = mutableStateOf(CreateRequestUiState(form, loaded = true, geo = geo))
        show { CreateRequestScreen(state.value, online = true, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}) }
        for (s in 0 until CreateRequestViewModel.STEPS) {
            compose.runOnUiThread { state.value = state.value.copy(form = form.copy(step = s)) }
            compose.waitForIdle()
            assertControlsAreLabelledAndBigEnough("Create request step ${s + 1}")
        }
        compose.runOnUiThread { state.value = state.value.copy(limit = OpenRequestLimit(max = 3, newAccount = false)) }
        compose.waitForIdle()
        assertControlsAreLabelledAndBigEnough("Create request, open-request limit")
    }

    @Test
    fun notificationSettingsAndTheNotificationsOffBanner() {
        show { NotificationPrefsScreen(NotificationPrefsUiState(loaded = true), systemEnabled = false, onChange = {}, onOpenSystemSettings = {}, onBack = {}) }
        assertControlsAreLabelledAndBigEnough("Notification settings")
    }

    @Test
    fun blockedPeople() {
        show {
            io.github.liquidlyf.feature.safety.BlockedPeopleScreen(
                io.github.liquidlyf.feature.safety.BlockedPeopleUiState(
                    people = listOf(io.github.liquidlyf.feature.safety.BlockedPerson("a", "Rahim U."), io.github.liquidlyf.feature.safety.BlockedPerson("b", null)),
                ),
                onUnblock = {}, onBack = {},
            )
        }
        assertControlsAreLabelledAndBigEnough("Blocked people")
    }

    @Test
    fun moderationWithReports() {
        val report = { id: String, type: io.github.liquidlyf.core.model.ReportTarget, target: String ->
            io.github.liquidlyf.core.model.Report(id, "rep", type, target, io.github.liquidlyf.core.model.ReportReason.ASKING_MONEY, "Asked for bKash",
                TestData.NOW, io.github.liquidlyf.core.model.ReportStatus.OPEN)
        }
        val items = listOf(
            io.github.liquidlyf.feature.moderation.ModerationItem(report("1", io.github.liquidlyf.core.model.ReportTarget.REQUEST, "req-1"),
                request = TestData.request(id = "req-1").copy(flagged = true, reportCount = 2)),
            io.github.liquidlyf.feature.moderation.ModerationItem(report("2", io.github.liquidlyf.core.model.ReportTarget.USER, "pest"), personName = "Pest P."),
        )
        show {
            io.github.liquidlyf.feature.moderation.ModerationScreen(
                io.github.liquidlyf.feature.moderation.ModerationUiState(admin = true, items = items),
                onBack = {}, onRefresh = {}, onOpenRequest = {}, onDo = { _, _, _ -> }, now = TestData.NOW,
            )
        }
        assertControlsAreLabelledAndBigEnough("Moderation")
    }

    @Test
    fun suspendedAccount() {
        show { io.github.liquidlyf.feature.session.SuspendedScreen(onSignOut = {}) }
        assertControlsAreLabelledAndBigEnough("Suspended")
    }

    @Test
    fun safetyTips() {
        show { io.github.liquidlyf.feature.safety.SafetyTipsScreen(onBack = {}, onCallEmergency = {}) }
        assertControlsAreLabelledAndBigEnough("Safety tips")
    }

    @Test
    fun settingsForAGoogleOnlyAccount() {
        show {
            io.github.liquidlyf.feature.settings.SettingsContent(
                uiState = io.github.liquidlyf.feature.settings.SettingsUiState(
                    hasPassword = false, listed = true, available = true, bloodGroup = io.github.liquidlyf.core.model.BloodGroup.B_POS,
                ),
                onBack = {}, onThemeModeChange = {}, onOpenComponentGallery = {}, onEditProfile = {}, onChangePassword = {},
                onDeleteAccount = {}, onSignOut = {}, showDeveloperOptions = false, onAddPassword = {},
            )
        }
        compose.onNodeWithText(str(R.string.title_add_password)).assertExists()
        // 8.1: the language choice and the privacy switches (each row is one toggle).
        compose.onNodeWithText(str(R.string.language_bangla)).assertExists()
        compose.onNodeWithText(str(R.string.settings_list_me)).assertExists()
        assertControlsAreLabelledAndBigEnough("Settings, Google-only account")
    }

    @Test
    fun aboutCarriesTheLegalNotices() {
        show {
            io.github.liquidlyf.feature.about.AboutScreen(
                version = "1.0.0", onBack = {}, onOpenPrivacy = {}, onOpenTerms = {}, onOpenDeletionPage = {},
                onOpenMedicalDisclaimer = {}, onOpenHowMatchingWorks = {}, onOpenLicences = {}, onOpenSourceCode = {},
                onContact = {}, onSendFeedback = {},
                // A56: the published build's "Check for updates" row, after a check found nothing.
                updateRow = {
                    io.github.liquidlyf.feature.update.CheckForUpdates(
                        io.github.liquidlyf.core.data.update.ManualCheck.UpToDate, {}, null,
                        io.github.liquidlyf.core.data.update.UpdateStep.Idle, io.github.liquidlyf.feature.update.UpdateActions(),
                    )
                },
            )
        }
        compose.onAllNodes(hasText(str(R.string.update_check_now), substring = true) and hasClickAction()).assertCountEquals(1)
        // AGPL 7(b): forks must keep this line (LICENSING.md); and the source-code link (section 13).
        compose.onNodeWithText(str(R.string.about_based_on)).assertExists()
        compose.onNodeWithText(str(R.string.about_source_code)).assertExists()
        assertControlsAreLabelledAndBigEnough("About")
    }

    @Test
    fun licencesShowTheAreaDataAndTheLibraries() {
        show { io.github.liquidlyf.feature.about.LicencesScreen(onBack = {}) }
        compose.onNodeWithText(str(R.string.licences_area_title)).assertExists()
        // The list the AboutLibraries plugin generated from the build is in the APK and loads, as
        // the screen reads it (the lazy list only draws what's on screen, under the long MIT text).
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val libraries = com.mikepenz.aboutlibraries.Libs.Builder().withJson(context, R.raw.aboutlibraries).build().libraries
        assertTrue("${libraries.size} libraries", libraries.size > 100)
        assertTrue(libraries.any { "firebase-firestore" in it.uniqueId })
        assertTrue("every library has its licence", libraries.all { it.licenses.isNotEmpty() })
    }

    @Test
    fun addAPassword() {
        show {
            io.github.liquidlyf.feature.account.AddPasswordScreen(
                io.github.liquidlyf.feature.account.AddPasswordUiState(
                    email = "someone@gmail.com",
                    password = io.github.liquidlyf.core.domain.NewPassword("rokto2026").focusAgain(true).typeAgain("rokto2O"),
                ),
                onPassword = {}, onConfirm = {}, onAdd = {}, onBack = {},
            )
        }
        assertControlsAreLabelledAndBigEnough("Add a password")
    }

    @Test
    fun findDonorsFilters() {
        val me = TestData.profile()
        val filters = io.github.liquidlyf.feature.donors.DonorFilters(
            groups = setOf(io.github.liquidlyf.core.model.BloodGroup.B_POS), division = me.area.division, district = me.area.district,
        )
        show {
            io.github.liquidlyf.feature.donors.FindDonorsScreen(
                io.github.liquidlyf.feature.donors.FindDonorsUiState(
                    enabled = true, filters = filters, geo = geo, me = me,
                ),
                io.github.liquidlyf.feature.donors.FindDonorsActions(),
                now = TestData.NOW,
            )
        }
        assertControlsAreLabelledAndBigEnough("Find donors, filters")
    }

    @Test
    fun findDonorsResults() {
        val me = TestData.profile()
        val card = { uid: String, verified: Boolean -> io.github.liquidlyf.core.model.DonorCard(
            uid, "Donor $uid", io.github.liquidlyf.core.model.BloodGroup.B_POS, TestData.DHAKA_SOUTH, available = true,
            eligibleFrom = java.time.Instant.EPOCH, donationCount = 3, verifiedDonations = 1, phoneVerified = verified, lastActiveAt = TestData.NOW,
        ) }
        val filters = io.github.liquidlyf.feature.donors.DonorFilters(
            groups = setOf(io.github.liquidlyf.core.model.BloodGroup.B_POS), division = me.area.division, district = me.area.district,
        )
        show {
            io.github.liquidlyf.feature.donors.FindDonorsScreen(
                io.github.liquidlyf.feature.donors.FindDonorsUiState(
                    enabled = true, filters = filters, applied = filters, results = listOf(card("a", true), card("b", false)),
                    total = 2, geo = geo, me = me,
                ),
                io.github.liquidlyf.feature.donors.FindDonorsActions(),
                now = TestData.NOW,
            )
        }
        assertControlsAreLabelledAndBigEnough("Find donors, results")
    }

    @Test
    fun profileWithHistoryAndBadges() {
        val me = TestData.profile().copy(phoneVerified = true, lastDonationAt = TestData.NOW.minus(java.time.Duration.ofDays(30)), donationCount = 2)
        val eligibility = EligibilityCalculator().evaluate(me, TestData.NOW)!!
        val history = listOf(
            io.github.liquidlyf.core.model.Donation("r1", TestData.NOW.minus(java.time.Duration.ofDays(30)), io.github.liquidlyf.core.model.BloodComponent.WHOLE_BLOOD,
                "Dhaka Medical College Hospital", requestId = "r1", verified = true, source = io.github.liquidlyf.core.model.DonationSource.REQUEST, createdAt = TestData.NOW),
            io.github.liquidlyf.core.model.Donation("s1", TestData.NOW.minus(java.time.Duration.ofDays(400)), io.github.liquidlyf.core.model.BloodComponent.PLATELETS,
                null, requestId = null, verified = false, source = io.github.liquidlyf.core.model.DonationSource.SELF, createdAt = TestData.NOW),
        )
        val calc = io.github.liquidlyf.core.domain.BadgeCalculator()
        show {
            io.github.liquidlyf.feature.profile.ProfileScreen(
                io.github.liquidlyf.feature.profile.ProfileUiState(
                    profile = me, eligibility = eligibility, donations = history, geo = geo,
                    badges = calc.badges(history, me.gender, rapidResponder = true, TestData.NOW), impact = calc.impact(history),
                ),
                onEditProfile = {}, onOpenSettings = {}, onAddDonation = {}, onRemoveDonation = {}, onRetry = {}, now = TestData.NOW,
            )
        }
        assertControlsAreLabelledAndBigEnough("Profile")
    }

    /**
     * D36: each medal is one button, read once as "{name}, earned. {what it means}" or "{name}, not
     * earned yet, 2 of 3"; "see details" is its click label, so TalkBack says "Double-tap to see
     * details" itself and the description doesn't repeat it. The section title is one heading with
     * the count. A tap opens the medal's sheet, with its name as a heading.
     */
    @Test
    fun profileBadgesAreOneButtonEach() {
        val me = TestData.profile().copy(lastDonationAt = TestData.NOW.minus(java.time.Duration.ofDays(30)), donationCount = 2)
        val eligibility = EligibilityCalculator().evaluate(me, TestData.NOW)!!
        val history = listOf(
            io.github.liquidlyf.core.model.Donation("r1", TestData.NOW.minus(java.time.Duration.ofDays(30)), io.github.liquidlyf.core.model.BloodComponent.WHOLE_BLOOD,
                null, requestId = "r1", verified = true, source = io.github.liquidlyf.core.model.DonationSource.REQUEST, createdAt = TestData.NOW),
            io.github.liquidlyf.core.model.Donation("s1", TestData.NOW.minus(java.time.Duration.ofDays(400)), io.github.liquidlyf.core.model.BloodComponent.WHOLE_BLOOD,
                null, requestId = null, verified = false, source = io.github.liquidlyf.core.model.DonationSource.SELF, createdAt = TestData.NOW),
        )
        val calc = io.github.liquidlyf.core.domain.BadgeCalculator()
        show {
            io.github.liquidlyf.feature.profile.ProfileScreen(
                io.github.liquidlyf.feature.profile.ProfileUiState(
                    profile = me, eligibility = eligibility, donations = history, geo = geo,
                    badges = calc.badges(history, me.gender, rapidResponder = true, TestData.NOW), impact = calc.impact(history),
                ),
                onEditProfile = {}, onOpenSettings = {}, onAddDonation = {}, onRemoveDonation = {}, onRetry = {}, now = TestData.NOW,
            )
        }
        val s = { id: Int, args: Array<Any> -> context.getString(id, *args) }
        val name = { id: Int -> context.getString(id) }
        // 2 donations and Rapid responder: First drop and Rapid responder earned.
        val spoken = listOf(
            s(R.string.badge_talk_earned, arrayOf(name(R.string.badge_first_drop), name(R.string.badge_first_drop_desc))),
            s(R.string.badge_talk_not_yet_progress, arrayOf(name(R.string.badge_life_saver), s(R.string.badge_progress, arrayOf(2, 3)))),
            s(R.string.badge_talk_not_yet_progress, arrayOf(name(R.string.badge_hero), s(R.string.badge_progress, arrayOf(2, 5)))),
            s(R.string.badge_talk_not_yet_progress, arrayOf(name(R.string.badge_legend), s(R.string.badge_progress, arrayOf(2, 10)))),
            s(R.string.badge_talk_earned, arrayOf(name(R.string.badge_rapid_responder), name(R.string.badge_rapid_responder_desc))),
            s(R.string.badge_talk_not_yet, arrayOf(name(R.string.badge_regular))),
        )
        val seeDetails = name(R.string.action_see_details)
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(hasContentDescription(spoken.last()))
        spoken.forEach { cd ->
            val node = compose.onAllNodes(hasContentDescription(cd)).fetchSemanticsNodes().singleOrNull()
                ?: throw AssertionError("No single medal reads \"$cd\"")
            assertEquals(cd, Role.Button, node.config.getOrNull(SemanticsProperties.Role))
            assertEquals(cd, seeDetails, node.config.getOrNull(SemanticsActions.OnClick)?.label)
            assertTrue("\"$cd\" repeats the click label", seeDetails !in cd)
        }
        val heading = compose.onAllNodes(androidx.compose.ui.test.isHeading() and hasText(name(R.string.profile_badges_title)))
            .fetchSemanticsNodes().single()
        assertTrue(
            "The heading has the count",
            heading.config[SemanticsProperties.Text].any { it.text == s(R.string.badges_earned_count, arrayOf(2, 6)) },
        )
        compose.onAllNodes(hasContentDescription(spoken[1])).onFirst().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.isHeading() and hasText(name(R.string.badge_life_saver))).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText(name(R.string.badge_how_to_earn)).assertCountEquals(1)
    }

    private val update = io.github.liquidlyf.core.data.update.UpdateInfo(
        versionCode = 1_000_003, versionName = "1.0.0-beta.3",
        apkUrl = "https://github.com/liquidlyf/LiquidLyf/releases/download/v1.0.0-beta.3/LiquidLyf.apk",
        sha256 = "a".repeat(64), notesUrl = "https://github.com/liquidlyf/LiquidLyf/releases/tag/v1.0.0-beta.3",
        apkSizeBytes = 4_974_017,
    )

    /**
     * A54: the update card in each of its steps: labels and 48 dp (the first-time step, the errors),
     * the headings, and while downloading, a real progress bar for TalkBack with Cancel as a button.
     */
    @Test
    fun updateCardInEachStep() {
        val step = mutableStateOf<io.github.liquidlyf.core.data.update.UpdateStep>(io.github.liquidlyf.core.data.update.UpdateStep.Idle)
        // The card alone, in a scrolling column as on Home (on Home it pushes Home's own controls to
        // the screen's edge, where they'd be measured cut off). The gallery shows it in place.
        show {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp),
            ) {
                io.github.liquidlyf.feature.update.UpdateCard(update, step.value, io.github.liquidlyf.feature.update.UpdateActions())
            }
        }
        val scroller = androidx.compose.ui.test.hasScrollAction()
        // Each step with its last control, scrolled into view (200% text is taller than the screen).
        val cases = listOf(
            io.github.liquidlyf.core.data.update.UpdateStep.Idle to R.string.update_not_now,
            io.github.liquidlyf.core.data.update.UpdateStep.NeedsPermission to R.string.update_in_browser,
            io.github.liquidlyf.core.data.update.UpdateStep.Failed(io.github.liquidlyf.core.data.update.UpdateFailure.WrongFile) to R.string.update_in_browser,
        )
        cases.forEach { (s, last) ->
            step.value = s
            compose.waitForIdle()
            compose.onNode(scroller).performScrollToNode(hasText(context.getString(last)))
            assertControlsAreLabelledAndBigEnough("Update card: $s")
        }
        step.value = io.github.liquidlyf.core.data.update.UpdateStep.NeedsPermission
        compose.waitForIdle()
        listOf(R.string.update_available_title, R.string.update_allow_title).forEach { id ->
            compose.onAllNodes(androidx.compose.ui.test.isHeading() and hasText(context.getString(id))).assertCountEquals(1)
        }

        step.value = io.github.liquidlyf.core.data.update.UpdateStep.Downloading(2_090_000, 4_974_017)
        compose.waitForIdle()
        val cancel = context.getString(R.string.action_cancel)
        compose.onNode(scroller).performScrollToNode(hasText(cancel))
        val bar = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNodes().single()
        assertEquals(0.42f, bar.config[SemanticsProperties.ProgressBarRangeInfo].current, 0.01f)
        val button = compose.onAllNodes(hasText(cancel) and hasClickAction()).fetchSemanticsNodes().single()
        val minPx = with(compose.density) { 48.dp.toPx() } - 1f
        assertTrue("Cancel is 48 dp", button.size.height >= minPx && button.size.width >= minPx)
    }

    /** A54: the blocking Please update screen: its title is a heading, the controls are labelled and big enough. */
    @Test
    fun pleaseUpdateScreen() {
        show { io.github.liquidlyf.feature.update.PleaseUpdateScreen(update, io.github.liquidlyf.core.data.update.UpdateStep.Idle, io.github.liquidlyf.feature.update.UpdateActions()) }
        assertControlsAreLabelledAndBigEnough("Please update")
        compose.onAllNodes(androidx.compose.ui.test.isHeading() and hasText(context.getString(R.string.update_required_title))).assertCountEquals(1)
        compose.onAllNodes(hasText(context.getString(R.string.update_in_browser)) and hasClickAction()).assertCountEquals(1)
    }

    @Test
    fun homeWithNotificationsOff() {
        val me = TestData.profile()
        val eligibility = EligibilityCalculator().evaluate(me, TestData.NOW)!!
        show {
            HomeScreen(HomeUiState(me, eligibility, available = true, requests = emptyList(), geo = geo), online = true, {}, {}, {}, {}, {},
                unreadInbox = true, notificationsEnabled = false)
        }
        assertControlsAreLabelledAndBigEnough("Home, notifications off")
    }

    @Test
    fun inboxWithUpdatesAndAlerts() {
        val now = java.time.Instant.now()
        val entries = listOf(
            InboxEntry.Update(InboxItem("i1", InboxType.NEW_OFFER, "d1", "r1", now.minusSeconds(60))),
            InboxEntry.Alert(LocalAlert("r2", stillNeeded = true, bloodGroup = "O_POS", district = "BD3026", urgency = "URGENT", receivedAtMillis = now.minusSeconds(600).toEpochMilli())),
            InboxEntry.Update(InboxItem("i3", InboxType.DONATION_RECORDED, "r", "r3", now.minusSeconds(7200))),
        )
        show { InboxScreen(InboxUiState(entries = entries, seenAt = now.minusSeconds(3600), geo = geo), {}, {}, {}) }
        assertControlsAreLabelledAndBigEnough("Inbox")
    }

    private val donor = TestData.profile(uid = "donor")
    private val requester = TestData.profile(uid = "requester-1")

    /** The real detail screen on fakes: a donor or the requester, with or without an offer. */
    private fun detail(viewer: UserProfile, donorOffered: Boolean): RequestDetailViewModel {
        val requests = FakeRequestRepository().apply {
            put(TestData.request(id = "r1").copy(notes = "Surgery at 10 am", condition = PatientCondition.SURGERY))
            contacts["r1"] = RequestContact("requester-1", "Karim Hossain", "+8801812345678", "Abdul", "Ward 5")
        }
        val offers = FakeOfferRepository(requests)
        if (donorOffered) runBlocking { offers.offer(requests.requests.value.getValue("r1"), donor, "I can come at 4 pm") }
        val vm = RequestDetailViewModel(
            SavedStateHandle(mapOf("id" to "r1")),
            FakeSessionManager(SessionState.Ready(TestData.user(uid = viewer.uid), viewer)),
            requests, offers, FakeProfileRepository(), FakeSafetyRepository(), FakeWorkerClient(),
            object : GeoRepository {
                override suspend fun geo() = this@AccessibilityLabelsTest.geo
            },
            EligibilityCalculator(), Clock { TestData.NOW }, FakeNetworkMonitor(), FakeReminders(),
        )
        show { RequestDetailRoute(onBack = {}, viewModel = vm) }
        compose.waitUntil(5_000) { vm.uiState.value.request != null }
        compose.waitForIdle()
        return vm
    }

    @Test
    fun requestDetailForADonorBeforeOfferingAndTheSelfCheck() {
        detail(donor, donorOffered = false)
        assertControlsAreLabelledAndBigEnough("Request detail, donor")
        compose.onNode(hasText(str(R.string.detail_i_can_donate)) and hasClickAction()).performClick()
        compose.waitForIdle()
        assertControlsAreLabelledAndBigEnough("Before you offer sheet")
    }

    @Test
    fun requestDetailForADonorWhoOffered() {
        val vm = detail(donor, donorOffered = true)
        compose.waitUntil(5_000) { vm.uiState.value.contact != null }
        compose.waitForIdle()
        assertControlsAreLabelledAndBigEnough("Request detail, donor who offered")
        // D's Low 2: TalkBack gets the contact's number digit by digit; the screen still shows "+88 01812-345678".
        compose.onNodeWithText("+8 8, 0 1 8 1 2, 3 4 5 6 7 8", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText(PhoneDisplay.format("+8801812345678"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun requestDetailForTheRequesterAndItsMenu() {
        val vm = detail(requester, donorOffered = true)
        compose.waitUntil(5_000) { vm.uiState.value.responses.isNotEmpty() }
        compose.waitForIdle()
        assertControlsAreLabelledAndBigEnough("Request detail, requester")
        compose.onNode(hasContentDescription(str(R.string.action_more))).performClick()
        compose.waitForIdle()
        assertControlsAreLabelledAndBigEnough("Request detail, requester menu")
    }

    private fun str(id: Int) = context.getString(id)

    /**
     * VT-27: what TalkBack gets for each bottom tab, read from Android's own accessibility nodes (V's UI
     * dump showed no labels): the tab's name (its label is a child, read with it), the "Tab" role and
     * its place, "1 of 4".
     */
    @Test
    fun bottomTabsGiveTalkBackTheirNameRoleAndPlace() {
        show { AppNavigationBar(TopLevelDestination.HOME, onSelect = {}) }
        compose.waitForIdle()
        TopLevelDestination.entries.forEach { tab ->
            compose.onNode(hasText(str(tab.labelRes)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertExists()
        }
        // As the gallery's trees: the interactive windows (the content may not be the "active" one).
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        runCatching { automation.waitForIdle(200, 2_000) }
        val roots = automation.windows.mapNotNull { it.root }.filter { it.packageName == context.packageName }
        val tabs = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo) {
            if (n.extras.getCharSequence("AccessibilityNodeInfo.roleDescription")?.toString() == context.getString(androidx.compose.ui.R.string.tab)) tabs += n
            for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
        }
        roots.forEach(::walk)
        assertEquals("4 tabs", TopLevelDestination.entries.size, tabs.size)
        tabs.sortedBy { it.collectionItemInfo?.columnIndex ?: -1 }.forEachIndexed { i, node ->
            assertEquals("tab ${i + 1}: its place", i, node.collectionItemInfo?.columnIndex)
            val words = buildList {
                node.text?.let { add(it.toString()) }
                node.contentDescription?.let { add(it.toString()) }
                for (c in 0 until node.childCount) node.getChild(c)?.text?.let { add(it.toString()) }
            }
            assertTrue("tab ${i + 1} is read as ${TopLevelDestination.entries[i].name}: $words", str(TopLevelDestination.entries[i].labelRes) in words)
        }
        assertEquals(TopLevelDestination.entries.size, tabs.first().parent?.collectionInfo?.columnCount)
    }
}
