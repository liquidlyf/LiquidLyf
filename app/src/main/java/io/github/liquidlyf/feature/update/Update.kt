package io.github.liquidlyf.feature.update

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.liquidlyf.R
import io.github.liquidlyf.core.data.update.ApkInstaller
import io.github.liquidlyf.core.data.update.AppUpdater
import io.github.liquidlyf.core.data.update.ManualCheck
import io.github.liquidlyf.core.data.update.UpdateFailure
import io.github.liquidlyf.core.data.update.UpdateInfo
import io.github.liquidlyf.core.data.update.UpdateState
import io.github.liquidlyf.core.data.update.UpdateStep
import io.github.liquidlyf.core.designsystem.LLIcons
import io.github.liquidlyf.core.designsystem.Spacing
import io.github.liquidlyf.core.designsystem.components.LLCard
import io.github.liquidlyf.core.designsystem.components.LLPrimaryButton
import io.github.liquidlyf.core.designsystem.components.LocalSnackbarHostState
import io.github.liquidlyf.core.designsystem.screenGutter
import io.github.liquidlyf.core.util.rememberSafeIntentLauncher
import javax.inject.Inject

/*
 * Plan 9.4, "update a" (17 Nov 2026; built for beta.2, A54): Home's "Update available" card and the
 * blocking "Please update" screen. "Get the update" downloads the release's own APK in the app,
 * checks it, and hands it to Android, which asks first. The very first time, Android must let
 * LiquidLyf install apps: that step comes before the download (D's §39). Everything happens in
 * place, on the card or the screen, and only on a tap.
 */

@HiltViewModel
class UpdateViewModel @Inject constructor(private val updater: AppUpdater, private val installer: ApkInstaller) : ViewModel() {
    val state = updater.state
    val step = updater.step

    fun getUpdate() = updater.getUpdate()

    fun cancel() = updater.cancel()

    fun notNow() = updater.notNow()

    /** A56: About's "Check for updates". */
    val manual = updater.manual

    fun checkNow() = updater.checkNow()

    fun clearManual() = updater.clearManual()

    fun allowInstallsIntent(): Intent = installer.allowInstallsIntent()
}

/** What the update UI can do: plain functions, so the gallery and tests can draw any state. */
data class UpdateActions(
    val onGetUpdate: () -> Unit = {},
    val onNotNow: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onBrowser: () -> Unit = {},
)

/** The real actions, for Home's card and the Please update screen. */
@Composable
private fun rememberUpdateActions(viewModel: UpdateViewModel, info: UpdateInfo): UpdateActions {
    val launcher = rememberSafeIntentLauncher()
    return remember(viewModel, info, launcher) {
        UpdateActions(
            onGetUpdate = viewModel::getUpdate,
            onNotNow = viewModel::notNow,
            onCancel = viewModel::cancel,
            onOpenSettings = { launcher.openSettings(viewModel.allowInstallsIntent()) },
            // The exact file (D's §39): no "Source code" zip to pick by mistake.
            onBrowser = { launcher.openUrl(info.apkUrl) },
        )
    }
}

/** Home's card, when there's an update for this phone; nothing otherwise (demo and dev builds never have one). */
@Composable
fun UpdateCardRoute(modifier: Modifier = Modifier, viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val step by viewModel.step.collectAsStateWithLifecycle()
    val info = (state as? UpdateState.Available)?.info ?: return
    UpdateCard(info, step, rememberUpdateActions(viewModel, info), modifier)
}

/**
 * Neutral, not red or amber (D's §39): red on Home is for "Request blood" and Critical, amber for
 * the notifications problem.
 */
@Composable
fun UpdateCard(info: UpdateInfo, step: UpdateStep, actions: UpdateActions, modifier: Modifier = Modifier) {
    LLCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Icon(painterResource(LLIcons.Download), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(
                        stringResource(R.string.update_available_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(R.string.update_available_body, info.versionName), style = MaterialTheme.typography.bodyMedium)
                    SizeAndData(info)
                }
            }
            StepPart(step, actions, main = false, browserAlways = false)
        }
    }
}

/**
 * A56, About's "Check for updates" (only in the published build: demo and dev can't update). The
 * result shows on the row; a newer version brings the same card as Home's, under the row, and
 * nothing downloads until "Get the update". A required one opens Please update (MainActivity).
 */
@Composable
fun CheckForUpdatesRoute(viewModel: UpdateViewModel = hiltViewModel()) {
    val check by viewModel.manual.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val step by viewModel.step.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) { onDispose { viewModel.clearManual() } }
    val info = (state as? UpdateState.Available)?.info?.takeIf { check == ManualCheck.Found }
    // After "Not now" on the card, the row starts afresh instead of saying "Update available" over nothing.
    val shown = if (check == ManualCheck.Found && info == null) ManualCheck.Idle else check
    CheckForUpdates(shown, viewModel::checkNow, info, step, info?.let { rememberUpdateActions(viewModel, it) } ?: UpdateActions())
}

/** The row, and the card under it when [info] (a found update) is there. */
@Composable
fun CheckForUpdates(check: ManualCheck, onCheck: () -> Unit, info: UpdateInfo?, step: UpdateStep, actions: UpdateActions) {
    CheckForUpdatesRow(check, onCheck)
    if (info != null) UpdateCard(info, step, actions, Modifier.padding(horizontal = screenGutter(), vertical = Spacing.xs))
}

/** A full row, one button for TalkBack; its second line is the result, said once (a polite live region). */
@Composable
private fun CheckForUpdatesRow(check: ManualCheck, onCheck: () -> Unit) {
    val result = when (check) {
        ManualCheck.Idle -> null
        // D's §41: said by the live region, so TalkBack hears the result, not only "Checking…".
        ManualCheck.Found -> R.string.update_available_title
        ManualCheck.Checking -> R.string.update_checking
        ManualCheck.UpToDate -> R.string.update_up_to_date
        is ManualCheck.Failed -> if (check.offline) R.string.error_network else R.string.error_unknown
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.update_check_now)) },
        supportingContent = result?.let { text ->
            {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    if (check == ManualCheck.Checking) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(stringResource(text), color = if (check is ManualCheck.Failed) MaterialTheme.colorScheme.error else Color.Unspecified)
                }
            }
        },
        leadingContent = { Icon(painterResource(LLIcons.Refresh), contentDescription = null) },
        // A second tap while it checks does nothing.
        modifier = Modifier.clickable(role = Role.Button) { if (check != ManualCheck.Checking) onCheck() },
    )
}

/** The blocking screen, before everything else: Back leaves the app. It works offline from what was stored. */
@Composable
fun PleaseUpdateRoute(info: UpdateInfo, viewModel: UpdateViewModel = hiltViewModel()) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    CompositionLocalProvider(LocalSnackbarHostState provides snackbar) {
        PleaseUpdateScreen(info, step, rememberUpdateActions(viewModel, info), snackbar)
    }
}

@Composable
fun PleaseUpdateScreen(info: UpdateInfo, step: UpdateStep, actions: UpdateActions, snackbar: SnackbarHostState = remember { SnackbarHostState() }) {
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = screenGutter(), vertical = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(painterResource(LLIcons.Download), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Text(
                    stringResource(R.string.update_required_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.update_required_body), style = MaterialTheme.typography.bodyLarge)
                SizeAndData(info)
                StepPart(step, actions, main = true, browserAlways = true)
            }
        }
    }
}

/** "Download size: about 4.7 MB" and the Wi-Fi note; no size line when update.json doesn't say (never "about 0 B"). */
@Composable
private fun SizeAndData(info: UpdateInfo) {
    val locale = LocalConfiguration.current.locales[0]
    val size = info.apkSizeBytes?.takeIf { it > 0 }?.let { megabytes(it, locale) }
    if (size != null) Text(stringResource(R.string.update_download_size, size), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.update_data_note), style = MaterialTheme.typography.bodySmall)
}

/**
 * The part that follows the steps, in place. [main]: the Please update screen, whose one action is
 * the filled main button; the card uses a tonal one. [browserAlways]: the screen keeps "Download in
 * the browser instead" in view; the card shows it after a wrong file and on the first-time step.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepPart(step: UpdateStep, actions: UpdateActions, main: Boolean, browserAlways: Boolean) {
    // The card is neutral (D's §39: red on Home is for "Request blood" and Critical): grey text buttons.
    val textColors = if (main) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
    val browser = @Composable {
        TextButton(onClick = actions.onBrowser, colors = textColors, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
            Text(stringResource(R.string.update_in_browser))
        }
    }
    val mainButton = @Composable { text: String, onClick: () -> Unit ->
        if (main) {
            LLPrimaryButton(text = text, onClick = onClick)
        } else {
            FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) { Text(text) }
        }
    }
    when (step) {
        UpdateStep.Idle -> {
            if (main) {
                mainButton(stringResource(R.string.update_available_action), actions.onGetUpdate)
            } else {
                Buttons {
                    mainButton(stringResource(R.string.update_available_action), actions.onGetUpdate)
                    TextButton(onClick = actions.onNotNow, colors = textColors, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                        Text(stringResource(R.string.update_not_now))
                    }
                }
            }
            if (browserAlways) browser()
        }
        UpdateStep.NeedsPermission -> {
            Text(
                stringResource(R.string.update_allow_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = Spacing.xs).semantics { heading() },
            )
            Text(stringResource(R.string.update_allow_body), style = MaterialTheme.typography.bodyMedium)
            Buttons {
                mainButton(stringResource(R.string.update_allow_action), actions.onOpenSettings)
                TextButton(onClick = actions.onCancel, colors = textColors, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
            browser()
        }
        is UpdateStep.Downloading -> Downloading(step.percent, actions.onCancel, textColors)
        UpdateStep.Installing -> Downloading(100, onCancel = null, textColors)
        is UpdateStep.Failed -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                // The outcome is said once, when it shows (D's §39: the start and the outcome only).
                modifier = Modifier.padding(top = Spacing.xs).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                Icon(painterResource(LLIcons.Error), contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                Text(stringResource(step.reason.messageRes()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (main) {
                mainButton(stringResource(R.string.action_retry), actions.onGetUpdate)
            } else {
                // D's §40 a: on the card an error isn't a dead end at the top of Home; Please update keeps no way out.
                Buttons {
                    mainButton(stringResource(R.string.action_retry), actions.onGetUpdate)
                    TextButton(onClick = actions.onNotNow, colors = textColors, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                        Text(stringResource(R.string.update_not_now))
                    }
                }
            }
            if (browserAlways || step.reason == UpdateFailure.WrongFile) browser()
        }
    }
}

/** The bar and "Downloading the update… 42%" (Bangla digits in Bangla); without a size, the bar runs with no number. */
@Composable
private fun Downloading(percent: Int?, onCancel: (() -> Unit)?, textColors: ButtonColors) {
    Column(Modifier.padding(top = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (percent != null) {
            LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.update_downloading, percent), style = MaterialTheme.typography.bodyMedium)
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (onCancel != null) {
            TextButton(onClick = onCancel, colors = textColors, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}

/** Two buttons side by side, stacked when they don't fit (200% Bangla). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/**
 * "5.0 MB", in the app's digits (Android's own formatter writes Latin digits in Bangla, 8.4), with a
 * no-break space so the number and its unit stay on one line at 200%.
 */
internal fun megabytes(bytes: Long, locale: java.util.Locale): String {
    val format = android.icu.text.NumberFormat.getInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    return format.format(bytes / 1_000_000.0) + "\u00A0MB"
}

private fun UpdateFailure.messageRes(): Int = when (this) {
    UpdateFailure.Network -> R.string.update_error_network
    UpdateFailure.WrongFile -> R.string.update_error_wrong_file
    UpdateFailure.Install -> R.string.update_error_install
}
