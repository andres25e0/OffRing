package com.example.offring.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.example.offring.R
import com.example.offring.platform.DeviceFamily
import com.example.offring.ui.DeviceCard
import com.example.offring.ui.DeviceGuidance
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.RadioRow
import com.example.offring.ui.components.ScreenContainer
import com.example.offring.ui.components.SecondaryButton
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme

class DeviceSetupActions(
    val onBack: () -> Unit,
    val onOpenAppDetails: () -> Boolean,
    val onOpenAutostart: () -> Boolean,
)

private val brands = listOf(
    DeviceFamily.SAMSUNG to R.string.device_brand_samsung,
    DeviceFamily.XIAOMI to R.string.device_brand_xiaomi,
    DeviceFamily.OTHER to R.string.device_brand_other,
)

/**
 * D-44: ajustes del fabricante para que Android pueda despertar a OffRing con la app cerrada. La
 * marca detectada viene seleccionada; las demás se pueden consultar para ayudar con otro teléfono.
 * El estado (restricción de Android) solo se muestra para este teléfono.
 */
@Composable
fun DeviceSetupScreen(state: UiState, actions: DeviceSetupActions) {
    val device = state.device
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val family = brands.firstOrNull { it.first.name == chosen }?.first ?: device?.family ?: DeviceFamily.OTHER
    var failedStep by rememberSaveable { mutableStateOf<String?>(null) }

    @Composable
    fun OpenButton(@StringRes label: Int, step: String, open: () -> Boolean) {
        if (failedStep == step) FeedbackMessage(stringResource(R.string.feedback_open_failed), isError = true)
        SecondaryButton(stringResource(label), { failedStep = if (open()) null else step })
    }

    @Composable
    fun Step(@StringRes title: Int, @StringRes body: Int, button: @Composable () -> Unit = {}) {
        InfoCard(stringResource(title), stringResource(body)) { button() }
    }

    ScreenContainer(title = stringResource(R.string.device_setup_title), onBack = actions.onBack) {
        BodyText(stringResource(R.string.device_setup_intro))
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            Text(
                stringResource(R.string.device_brand_title),
                style = MaterialTheme.typography.titleMedium,
                color = OffRingTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            brands.forEach { (option, label) ->
                RadioRow(
                    text = stringResource(label),
                    selected = family == option,
                    onClick = { chosen = option.name },
                    supporting = if (option == device?.family) stringResource(R.string.device_brand_detected) else null,
                    filled = true,
                )
            }
        }
        if (device != null && family == device.family) {
            if (DeviceGuidance.restricted(device)) {
                InfoCard(
                    stringResource(R.string.device_status_restricted_title),
                    stringResource(R.string.device_status_restricted_body),
                    titleColor = OffRingTheme.colors.error,
                )
            } else {
                SupportText(stringResource(R.string.device_status_ok))
            }
        }
        when (family) {
            DeviceFamily.SAMSUNG -> {
                Step(R.string.device_samsung_battery_title, R.string.device_samsung_battery_body) {
                    OpenButton(R.string.action_open_app_details, "samsung_battery", actions.onOpenAppDetails)
                }
                Step(R.string.device_samsung_sleep_title, R.string.device_samsung_sleep_body)
                Step(R.string.device_samsung_contacts_title, R.string.device_samsung_contacts_body)
            }
            DeviceFamily.XIAOMI -> {
                Step(R.string.device_xiaomi_autostart_title, R.string.device_xiaomi_autostart_body) {
                    OpenButton(R.string.action_open_autostart, "xiaomi_autostart", actions.onOpenAutostart)
                }
                Step(R.string.device_xiaomi_battery_title, R.string.device_xiaomi_battery_body) {
                    OpenButton(R.string.action_open_app_details, "xiaomi_battery", actions.onOpenAppDetails)
                }
                Step(R.string.device_xiaomi_recents_title, R.string.device_xiaomi_recents_body)
                Step(R.string.device_xiaomi_contacts_title, R.string.device_xiaomi_contacts_body)
            }
            DeviceFamily.OTHER -> Step(R.string.device_other_battery_title, R.string.device_other_battery_body) {
                OpenButton(R.string.action_open_app_details, "other_battery", actions.onOpenAppDetails)
            }
        }
        Step(R.string.device_check_title, R.string.device_check_body)
        SupportText(stringResource(R.string.diag_unverified_paths))
    }
}

/** Tarjeta de Inicio (D-44): advertencia si la batería está «Restringida» o recomendación descartable. */
@Composable
fun DeviceHomeCard(state: UiState, onOpenDeviceSetup: () -> Unit, onDismiss: () -> Unit) {
    when (state.deviceCard) {
        DeviceCard.NONE -> Unit
        DeviceCard.RESTRICTED -> InfoCard(
            stringResource(R.string.home_device_restricted_title),
            stringResource(R.string.home_device_restricted_body),
            titleColor = OffRingTheme.colors.error,
        ) {
            QuietButton(stringResource(R.string.action_fix_restriction), onOpenDeviceSetup)
        }
        DeviceCard.RECOMMENDED -> InfoCard(
            stringResource(
                if (state.device?.family == DeviceFamily.SAMSUNG) R.string.home_device_tips_title_samsung else R.string.home_device_tips_title_xiaomi,
            ),
            stringResource(R.string.home_device_tips_body),
        ) {
            QuietButton(stringResource(R.string.action_view_device_setup), onOpenDeviceSetup)
            QuietButton(stringResource(R.string.action_device_tips_done), onDismiss, neutral = true)
        }
    }
}
