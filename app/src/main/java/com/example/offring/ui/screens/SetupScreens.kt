package com.example.offring.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.example.offring.R
import com.example.offring.domain.RoleStatus
import com.example.offring.ui.Feedback
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BadgeKind
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.ConfirmDialog
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.PrimaryButton
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.ScreenContainer
import com.example.offring.ui.components.SecondaryButton
import com.example.offring.ui.components.StatusBadge
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.isError
import com.example.offring.ui.textRes
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme

/** RF-01 y RN-01: primera apertura sin cuenta, con «Configurar filtro» y «Ahora no». */
@Composable
fun WelcomeScreen(state: UiState, onConfigure: () -> Unit, onNotNow: () -> Unit) {
    val unsupported = state.role == RoleStatus.UNAVAILABLE
    ScreenContainer(title = null) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.margin),
        ) {
            StatusBadge(if (unsupported) BadgeKind.WARNING else BadgeKind.SHIELD)
            Text(
                stringResource(R.string.welcome_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = OffRingTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            BodyText(stringResource(R.string.welcome_body), textAlign = TextAlign.Center)
        }
        InfoCard(stringResource(R.string.welcome_offline_title), stringResource(R.string.welcome_offline_body))
        SupportText(stringResource(R.string.welcome_risk), color = OffRingTheme.colors.pause)
        if (unsupported) FeedbackMessage(stringResource(R.string.welcome_unsupported), isError = true)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            PrimaryButton(stringResource(R.string.action_configure), onConfigure, enabled = !unsupported && !state.busy)
            QuietButton(stringResource(R.string.action_not_now), onNotNow, neutral = true, enabled = !state.busy)
        }
    }
}

/**
 * RF-02 y RF-03: explica el diálogo oficial antes de abrirlo, vuelve a consultar el rol al regresar
 * y solo activa el filtro tras la confirmación explícita.
 */
@Composable
fun AuthorizationScreen(
    state: UiState,
    onBack: () -> Unit,
    onOpenSelector: () -> Unit,
    onOpenDefaultApps: () -> Unit,
    onConfirmActivation: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val roleHeld = state.role == RoleStatus.HELD
    val unsupported = state.role == RoleStatus.UNAVAILABLE
    val roleProblem = state.feedback == Feedback.ROLE_NOT_GRANTED || state.feedback == Feedback.ROLE_SELECTOR_UNAVAILABLE
    ScreenContainer(title = stringResource(R.string.auth_title), onBack = onBack, eyebrow = stringResource(R.string.auth_eyebrow)) {
        InfoCard("1. " + stringResource(R.string.auth_step1_title), stringResource(R.string.auth_step1_body))
        InfoCard("2. " + stringResource(R.string.auth_step2_title), stringResource(R.string.auth_step2_body))
        BodyText(stringResource(R.string.auth_step3))
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            when {
                unsupported -> FeedbackMessage(stringResource(R.string.state_unsupported_body), isError = true)
                state.role == RoleStatus.CHECKING || state.roleRequestInFlight ->
                    FeedbackMessage(stringResource(R.string.auth_checking))
                roleHeld -> FeedbackMessage(stringResource(R.string.auth_granted))
            }
            state.feedback?.let { feedback ->
                if (feedback == Feedback.ROLE_NOT_GRANTED || feedback == Feedback.ROLE_SELECTOR_UNAVAILABLE ||
                    feedback == Feedback.ACTIVATION_NEEDS_ROLE || feedback == Feedback.SAVE_FAILED
                ) {
                    FeedbackMessage(stringResource(feedback.textRes()), isError = feedback.isError)
                }
            }
            if (roleHeld) {
                PrimaryButton(stringResource(R.string.action_activate), { confirming = true }, enabled = !state.busy)
            } else {
                PrimaryButton(
                    stringResource(R.string.auth_open_selector),
                    onOpenSelector,
                    enabled = !unsupported && !state.roleRequestInFlight && state.role != RoleStatus.CHECKING,
                )
                if (roleProblem) SecondaryButton(stringResource(R.string.action_open_default_apps), onOpenDefaultApps)
            }
            QuietButton(stringResource(R.string.action_back), onBack, neutral = true)
        }
    }
    if (confirming) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_activation_title),
            body = stringResource(R.string.confirm_activation_body),
            confirmLabel = stringResource(R.string.confirm_activation_action),
            onConfirm = {
                confirming = false
                onConfirmActivation()
            },
            onDismiss = { confirming = false },
        )
    }
}
