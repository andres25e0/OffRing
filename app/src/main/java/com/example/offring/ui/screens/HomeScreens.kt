package com.example.offring.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.offring.R
import com.example.offring.domain.PauseRules
import com.example.offring.domain.ProtectionState
import com.example.offring.domain.RoleStatus
import com.example.offring.ui.Feedback
import com.example.offring.ui.HistoryUi
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BadgeKind
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.ConfirmDialog
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.NavigationRow
import com.example.offring.ui.components.PrimaryButton
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.RadioRow
import com.example.offring.ui.components.ScreenContainer
import com.example.offring.ui.components.StatusBadge
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.isError
import com.example.offring.ui.pausePreviewText
import com.example.offring.ui.pausedUntilText
import com.example.offring.ui.textRes
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme
import com.example.offring.ui.theme.LocalReducedMotion
import com.example.offring.ui.theme.motionSpec

class HomeActions(
    val onConfigure: () -> Unit,
    val onActivate: () -> Unit,
    val onPause: () -> Unit,
    val onResume: () -> Unit,
    val onDeactivate: () -> Unit,
    val onRetry: () -> Unit,
    val onOpenHistory: () -> Unit,
    val onOpenPrivacy: () -> Unit,
    val onOpenDiagnostics: () -> Unit,
    val onOpenHelp: () -> Unit,
    val onOpenDeviceSetup: () -> Unit,
    val onDismissDeviceTips: () -> Unit,
)

private val homeFeedback = setOf(
    Feedback.SAVE_FAILED, Feedback.ACTIVATION_NEEDS_ROLE, Feedback.SETTINGS_UNAVAILABLE, Feedback.RESET_DONE,
)

/** Inicio: un solo estado verificado, su explicación y las acciones que corresponden (página 7). */
@Composable
fun HomeScreen(state: UiState, actions: HomeActions) {
    var confirmActivation by rememberSaveable { mutableStateOf(false) }
    var confirmDeactivation by rememberSaveable { mutableStateOf(false) }
    val protection = state.protection
    ScreenContainer(title = null, eyebrow = stringResource(R.string.home_eyebrow)) {
        val reduced = LocalReducedMotion.current
        AnimatedContent(
            targetState = protection,
            transitionSpec = { fadeIn(motionSpec(reduced)) togetherWith fadeOut(motionSpec(reduced)) },
            label = "estado",
        ) { shown -> StatusHeader(shown, state) }

        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            state.feedback?.takeIf { it in homeFeedback }?.let {
                FeedbackMessage(stringResource(it.textRes()), isError = it.isError)
            }
            when (protection) {
                ProtectionState.CHECKING -> Unit
                ProtectionState.UNCONFIGURED ->
                    PrimaryButton(stringResource(R.string.action_configure), actions.onConfigure)
                ProtectionState.UNAUTHORIZED -> {
                    PrimaryButton(stringResource(R.string.action_reconfigure), actions.onConfigure)
                    QuietButton(stringResource(R.string.action_deactivate), { confirmDeactivation = true }, destructive = true)
                }
                ProtectionState.DISABLED ->
                    if (state.role == RoleStatus.HELD) {
                        PrimaryButton(stringResource(R.string.action_activate), { confirmActivation = true }, enabled = !state.busy)
                    } else {
                        PrimaryButton(stringResource(R.string.action_reconfigure), actions.onConfigure)
                    }
                ProtectionState.PAUSED -> {
                    PrimaryButton(stringResource(R.string.action_resume), actions.onResume, enabled = !state.busy)
                    QuietButton(stringResource(R.string.action_deactivate), { confirmDeactivation = true }, destructive = true)
                }
                ProtectionState.ACTIVE -> {
                    PrimaryButton(stringResource(R.string.action_pause), actions.onPause, enabled = !state.busy)
                    QuietButton(stringResource(R.string.action_deactivate), { confirmDeactivation = true }, destructive = true)
                }
                ProtectionState.UNVERIFIED -> PrimaryButton(stringResource(R.string.action_retry), actions.onRetry)
                ProtectionState.UNSUPPORTED -> QuietButton(stringResource(R.string.action_open_help), actions.onOpenHelp)
            }
        }

        if (state.fault != null) {
            InfoCard(stringResource(R.string.fault_title), stringResource(R.string.fault_body), titleColor = OffRingTheme.colors.error) {
                QuietButton(stringResource(R.string.action_open_diagnostics), actions.onOpenDiagnostics)
            }
        }

        DeviceHomeCard(state, actions.onOpenDeviceSetup, actions.onDismissDeviceTips)

        HistorySummaryCard(state, actions)

        if (protection == ProtectionState.ACTIVE) SupportText(stringResource(R.string.home_contacts_hint))
    }

    if (confirmActivation) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_activation_title),
            body = stringResource(R.string.confirm_activation_body),
            confirmLabel = stringResource(R.string.confirm_activation_action),
            onConfirm = {
                confirmActivation = false
                actions.onActivate()
            },
            onDismiss = { confirmActivation = false },
        )
    }
    if (confirmDeactivation) {
        ConfirmDialog(
            title = stringResource(R.string.deactivate_title),
            body = stringResource(R.string.deactivate_body),
            confirmLabel = stringResource(R.string.deactivate_action),
            destructive = true,
            onConfirm = {
                confirmDeactivation = false
                actions.onDeactivate()
            },
            onDismiss = { confirmDeactivation = false },
        )
    }
}

@Composable
private fun StatusHeader(protection: ProtectionState, state: UiState) {
    val colors = OffRingTheme.colors
    val (badge, title, body, titleColor) = when (protection) {
        ProtectionState.CHECKING -> HeaderText(BadgeKind.NEUTRAL, stringResource(R.string.state_checking), null, colors.textPrimary)
        ProtectionState.UNCONFIGURED -> HeaderText(
            BadgeKind.SHIELD_OFF, stringResource(R.string.state_unconfigured), stringResource(R.string.state_unconfigured_body), colors.textPrimary,
        )
        ProtectionState.UNAUTHORIZED -> HeaderText(
            BadgeKind.WARNING, stringResource(R.string.state_unauthorized), stringResource(R.string.state_unauthorized_body), colors.error,
        )
        ProtectionState.DISABLED -> HeaderText(
            BadgeKind.SHIELD_OFF, stringResource(R.string.state_disabled), stringResource(R.string.state_disabled_body), colors.textPrimary,
        )
        ProtectionState.PAUSED -> HeaderText(
            BadgeKind.PAUSE,
            pausedUntilText(state.settings?.pauseUntilMillis ?: state.nowMillis, state.nowMillis, state.zone),
            stringResource(R.string.state_paused_body),
            colors.pause,
        )
        ProtectionState.ACTIVE -> HeaderText(
            BadgeKind.SHIELD, stringResource(R.string.state_active), stringResource(R.string.state_active_body), colors.action,
        )
        ProtectionState.UNVERIFIED -> HeaderText(
            BadgeKind.WARNING, stringResource(R.string.state_unverified), stringResource(R.string.state_unverified_body), colors.error,
        )
        ProtectionState.UNSUPPORTED -> HeaderText(
            BadgeKind.WARNING, stringResource(R.string.state_unsupported), stringResource(R.string.state_unsupported_body), colors.error,
        )
    }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusBadge(badge)
        Text(
            title,
            modifier = Modifier
                .testTag("estado")
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            style = MaterialTheme.typography.headlineSmall,
            color = titleColor,
            textAlign = TextAlign.Center,
        )
        if (protection == ProtectionState.ACTIVE) {
            Text(
                stringResource(R.string.state_active_mode),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
        }
        if (body != null) BodyText(body, textAlign = TextAlign.Center)
    }
}

private data class HeaderText(val badge: BadgeKind, val title: String, val body: String?, val titleColor: Color)


@Composable
private fun HistorySummaryCard(state: UiState, actions: HomeActions) {
    val settings = state.settings ?: return
    if (settings.historyEnabled) {
        val summary = when (state.history) {
            is HistoryUi.Loaded -> pluralStringResource(R.plurals.home_history_today, state.todayCount, state.todayCount)
            HistoryUi.Loading -> stringResource(R.string.history_loading)
            HistoryUi.Error -> stringResource(R.string.history_error)
        }
        NavigationRow(stringResource(R.string.home_history_title), summary, actions.onOpenHistory)
    } else {
        InfoCard(stringResource(R.string.home_history_off), stringResource(R.string.home_history_off_body)) {
            QuietButton(stringResource(R.string.action_review_privacy), actions.onOpenPrivacy)
        }
    }
}

/** RF-05: 15, 30 o 60 minutos; vista previa con la hora local y «mañana» si cruza la medianoche. */
@Composable
fun PauseScreen(state: UiState, onBack: () -> Unit, onConfirm: (Int) -> Unit) {
    var minutes by rememberSaveable { mutableIntStateOf(PauseRules.OPTIONS_MINUTES.first()) }
    val canPause = state.protection == ProtectionState.ACTIVE
    ScreenContainer(title = stringResource(R.string.pause_title), onBack = onBack) {
        BodyText(stringResource(R.string.pause_body))
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            PauseRules.OPTIONS_MINUTES.forEach { option ->
                RadioRow(
                    text = pluralStringResource(R.plurals.pause_option, option, option),
                    selected = minutes == option,
                    onClick = { minutes = option },
                    filled = true,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                pausePreviewText(PauseRules.pauseEnd(state.nowMillis, minutes), state.nowMillis, state.zone),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
                color = OffRingTheme.colors.pause,
            )
            SupportText(stringResource(R.string.pause_clock_note))
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            if (!canPause && state.protection != ProtectionState.CHECKING) {
                FeedbackMessage(stringResource(R.string.state_disabled_body), isError = true)
            }
            state.feedback?.takeIf { it == Feedback.SAVE_FAILED }?.let { FeedbackMessage(stringResource(it.textRes()), isError = true) }
            PrimaryButton(
                pluralStringResource(R.plurals.pause_action, minutes, minutes),
                { onConfirm(minutes) },
                enabled = canPause && !state.busy,
            )
            QuietButton(stringResource(R.string.action_cancel), onBack, neutral = true)
        }
    }
}
