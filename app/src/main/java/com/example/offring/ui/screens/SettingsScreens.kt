package com.example.offring.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.offring.BuildConfig
import com.example.offring.R
import com.example.offring.domain.Appearance
import com.example.offring.domain.CallLogCleanupProblem
import com.example.offring.domain.PauseRules
import com.example.offring.domain.RoleStatus
import com.example.offring.platform.DeviceFamily
import com.example.offring.platform.StandbyBucket
import com.example.offring.ui.Feedback
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.ConfirmDialog
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.NavigationRow
import com.example.offring.ui.components.OffCard
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.RadioRow
import com.example.offring.ui.components.ScreenContainer
import com.example.offring.ui.components.SecondaryButton
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.components.SwitchRow
import com.example.offring.ui.isError
import com.example.offring.ui.pausedUntilText
import com.example.offring.ui.textRes
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme
import java.util.Locale

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(Locale.forLanguageTag("es-MX")),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.labelSmall,
        color = OffRingTheme.colors.textSecondary,
    )
}

class SettingsActions(
    val onAppearance: (Appearance) -> Unit,
    val onNoticesChange: (Boolean) -> Unit,
    val onOpenNotificationSettings: () -> Unit,
    val onOpenPrivacy: () -> Unit,
    val onOpenHelp: () -> Unit,
    val onOpenDiagnostics: () -> Unit,
    val onOpenDeviceSetup: () -> Unit,
    val onOpenOptional: () -> Unit,
    val onOpenPrivacyNotice: () -> Unit,
    val onReset: () -> Unit,
)

private val settingsFeedback = setOf(
    Feedback.NOTICES_DENIED, Feedback.NOTICES_BLOCKED, Feedback.SAVE_FAILED, Feedback.RESET_DONE,
)

/** RV-01 (destino Ajustes), RV-03 (apariencia), PR-06 (avisos opcionales) y RN-05 (restablecer). */
@Composable
fun SettingsScreen(state: UiState, actions: SettingsActions) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val settings = state.settings
    ScreenContainer(title = stringResource(R.string.settings_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            SectionLabel(stringResource(R.string.settings_appearance))
            val current = settings?.appearance ?: Appearance.SYSTEM
            OffCard {
                listOf(
                    Appearance.SYSTEM to R.string.appearance_system,
                    Appearance.LIGHT to R.string.appearance_light,
                    Appearance.DARK to R.string.appearance_dark,
                ).forEach { (value, label) ->
                    RadioRow(stringResource(label), selected = current == value, onClick = { actions.onAppearance(value) })
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            SectionLabel(stringResource(R.string.settings_notices))
            OffCard {
                SwitchRow(
                    title = stringResource(R.string.settings_notices),
                    checked = settings?.noticesEnabled == true && state.noticesPermitted,
                    onCheckedChange = actions.onNoticesChange,
                    enabled = settings != null && !state.busy,
                )
                SupportText(stringResource(R.string.settings_notices_body))
                state.feedback?.takeIf { it in settingsFeedback }?.let { feedback ->
                    FeedbackMessage(stringResource(feedback.textRes()), isError = feedback.isError)
                    if (feedback == Feedback.NOTICES_BLOCKED || feedback == Feedback.NOTICES_DENIED) {
                        QuietButton(stringResource(R.string.action_open_notification_settings), actions.onOpenNotificationSettings)
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            SectionLabel(stringResource(R.string.settings_more))
            NavigationRow(stringResource(R.string.settings_privacy), stringResource(R.string.settings_privacy_summary), actions.onOpenPrivacy)
            NavigationRow(stringResource(R.string.help_title), stringResource(R.string.settings_help_summary), actions.onOpenHelp)
            NavigationRow(stringResource(R.string.device_setup_title), stringResource(R.string.device_setup_summary), actions.onOpenDeviceSetup)
            NavigationRow(stringResource(R.string.settings_diagnostics), stringResource(R.string.settings_diagnostics_summary), actions.onOpenDiagnostics)
            NavigationRow(stringResource(R.string.settings_optional), stringResource(R.string.settings_optional_summary), actions.onOpenOptional)
            NavigationRow(stringResource(R.string.settings_privacy_notice), null, actions.onOpenPrivacyNotice)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            QuietButton(stringResource(R.string.settings_reset), { confirmReset = true }, destructive = true, enabled = !state.busy)
            SupportText(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
        }
    }
    if (confirmReset) {
        val count = state.historyItems.size
        ConfirmDialog(
            title = stringResource(R.string.reset_title),
            body = pluralStringResource(R.plurals.reset_body, count, count),
            confirmLabel = stringResource(R.string.reset_action),
            destructive = true,
            onConfirm = {
                confirmReset = false
                actions.onReset()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

class PrivacyActions(
    val onEnableHistory: () -> Unit,
    val onDisableHistory: (deletePrevious: Boolean) -> Unit,
    val onEnableCallLog: () -> Unit,
    val onDisableCallLog: () -> Unit,
    val onRequestCallLogPermission: () -> Unit,
    val onOpenAppDetails: () -> Unit,
    val onOpenNotice: () -> Unit,
    val onBack: () -> Unit,
)

private val callLogFeedback = setOf(Feedback.CALL_LOG_ENABLED, Feedback.CALL_LOG_DENIED, Feedback.CALL_LOG_DISABLED)

/**
 * PR-01 a PR-05: historial apagado por defecto, propósito y plazo al activarlo, conservar o borrar al
 * apagarlo. OP-05: borrar los rechazos del registro de Android, con aviso de privacidad antes del permiso.
 */
@Composable
fun PrivacyScreen(state: UiState, actions: PrivacyActions) {
    var confirmEnable by rememberSaveable { mutableStateOf(false) }
    var confirmDisable by rememberSaveable { mutableStateOf(false) }
    var confirmCallLog by rememberSaveable { mutableStateOf(false) }
    val enabled = state.settings?.historyEnabled == true
    val cleanup = state.settings?.callLogCleanup == true
    // Mientras el permiso no se ha comprobado (null) no se muestra una advertencia.
    val missingPermission = cleanup && state.callLogPermitted == false
    ScreenContainer(title = stringResource(R.string.privacy_title), onBack = actions.onBack) {
        OffCard {
            SwitchRow(
                title = stringResource(R.string.privacy_save_history),
                checked = enabled,
                onCheckedChange = { wanted -> if (wanted) confirmEnable = true else confirmDisable = true },
                enabled = state.settings != null && !state.busy,
                summary = stringResource(if (enabled) R.string.privacy_history_on_summary else R.string.privacy_history_off_summary),
            )
            state.feedback?.takeIf { it == Feedback.SAVE_FAILED || it == Feedback.HISTORY_DELETED }?.let {
                FeedbackMessage(stringResource(it.textRes()), isError = it.isError)
            }
        }
        OffCard {
            SwitchRow(
                title = stringResource(R.string.call_log_title),
                checked = cleanup,
                onCheckedChange = { wanted -> if (wanted) confirmCallLog = true else actions.onDisableCallLog() },
                enabled = state.settings != null && !state.busy,
                summary = stringResource(
                    when {
                        !cleanup -> R.string.call_log_off_summary
                        missingPermission -> R.string.call_log_missing_permission
                        else -> R.string.call_log_on_summary
                    },
                ),
            )
            if (missingPermission) {
                QuietButton(stringResource(R.string.call_log_grant), actions.onRequestCallLogPermission, enabled = !state.busy)
            }
            state.feedback?.takeIf { it in callLogFeedback }?.let { feedback ->
                FeedbackMessage(stringResource(feedback.textRes()), isError = feedback.isError)
                if (feedback == Feedback.CALL_LOG_DENIED || feedback == Feedback.CALL_LOG_DISABLED) {
                    QuietButton(stringResource(R.string.action_open_app_details), actions.onOpenAppDetails)
                }
            }
        }
        InfoCard(stringResource(R.string.privacy_local_title), stringResource(R.string.privacy_local_body))
        SupportText(stringResource(if (cleanup && !missingPermission) R.string.call_log_android_log else R.string.history_android_log))
        SecondaryButton(stringResource(R.string.settings_privacy_notice), actions.onOpenNotice)
    }
    if (confirmCallLog) {
        ConfirmDialog(
            title = stringResource(R.string.call_log_enable_title),
            body = stringResource(R.string.call_log_enable_body),
            confirmLabel = stringResource(R.string.call_log_enable_action),
            onConfirm = {
                confirmCallLog = false
                actions.onEnableCallLog()
            },
            onDismiss = { confirmCallLog = false },
        )
    }
    if (confirmEnable) {
        ConfirmDialog(
            title = stringResource(R.string.privacy_enable_title),
            body = stringResource(R.string.privacy_enable_body),
            confirmLabel = stringResource(R.string.privacy_enable_action),
            onConfirm = {
                confirmEnable = false
                actions.onEnableHistory()
            },
            onDismiss = { confirmEnable = false },
        )
    }
    if (confirmDisable) {
        val count = state.historyItems.size
        AlertDialog(
            onDismissRequest = { confirmDisable = false },
            containerColor = OffRingTheme.colors.card,
            titleContentColor = OffRingTheme.colors.textPrimary,
            textContentColor = OffRingTheme.colors.textSecondary,
            title = { Text(stringResource(R.string.privacy_disable_title), modifier = Modifier.semantics { heading() }) },
            text = {
                val body = pluralStringResource(R.plurals.privacy_disable_body, count, count)
                // OP-05 depende del historial: al apagarlo también se deja de borrar del registro de Android.
                val note = if (cleanup) "\n\n" + stringResource(R.string.privacy_disable_call_log_note) else ""
                Text(
                    body + note,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    DialogChoice(stringResource(R.string.action_cancel), OffRingTheme.colors.action) { confirmDisable = false }
                    DialogChoice(stringResource(R.string.privacy_keep), OffRingTheme.colors.action) {
                        confirmDisable = false
                        actions.onDisableHistory(false)
                    }
                    DialogChoice(stringResource(R.string.privacy_delete), OffRingTheme.colors.error) {
                        confirmDisable = false
                        actions.onDisableHistory(true)
                    }
                }
            },
        )
    }
}

@Composable
private fun DialogChoice(text: String, color: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) {
        Text(text, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PrivacyNoticeScreen(onBack: () -> Unit) {
    ScreenContainer(title = stringResource(R.string.settings_privacy_notice), onBack = onBack) {
        stringResource(R.string.privacy_notice_text).split("\n\n").forEach { BodyText(it, color = OffRingTheme.colors.textPrimary) }
    }
}

/** RF-08 y CT-04: límites explicados sin conexión. */
@Composable
fun HelpScreen(onBack: () -> Unit, onOpenDeviceSetup: () -> Unit) {
    ScreenContainer(title = stringResource(R.string.help_title), onBack = onBack) {
        InfoCard(stringResource(R.string.help_how_title), stringResource(R.string.help_how_body)) {
            QuietButton(stringResource(R.string.device_setup_title), onOpenDeviceSetup)
        }
        listOf(
            R.string.help_contacts_title to R.string.help_contacts_body,
            R.string.help_limits_title to R.string.help_limits_body,
            R.string.help_restart_title to R.string.help_restart_body,
            R.string.help_pause_title to R.string.help_pause_body,
            R.string.help_test_title to R.string.help_test_body,
        ).forEach { (title, body) -> InfoCard(stringResource(title), stringResource(body)) }
    }
}

class DiagnosticsActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onClearFault: () -> Unit,
    val onOpenAppDetails: () -> Boolean,
    val onOpenDefaultApps: () -> Boolean,
    val onOpenDeviceSetup: () -> Unit,
)

/** CT-05 y CT-06: diagnóstico local, ayuda según fabricante y ficha de la app como alternativa. */
@Composable
fun DiagnosticsScreen(state: UiState, actions: DiagnosticsActions) {
    var openFailed by rememberSaveable { mutableStateOf(false) }
    val settings = state.settings
    val device = state.device
    val unknown = stringResource(R.string.value_unknown)
    ScreenContainer(title = stringResource(R.string.diag_title), onBack = actions.onBack) {
        BodyText(stringResource(R.string.diag_intro))
        InfoCard(stringResource(R.string.diag_status_title), null) {
            Fact(
                stringResource(R.string.diag_role),
                stringResource(
                    when (state.role) {
                        RoleStatus.HELD -> R.string.diag_role_held
                        RoleStatus.NOT_HELD -> R.string.diag_role_not_held
                        RoleStatus.UNAVAILABLE -> R.string.diag_role_unavailable
                        RoleStatus.ERROR -> R.string.diag_role_error
                        RoleStatus.CHECKING -> R.string.diag_role_checking
                    },
                ),
            )
            Fact(
                stringResource(R.string.diag_filter),
                when {
                    settings == null -> unknown
                    !settings.confirmed -> stringResource(R.string.diag_filter_unconfirmed)
                    settings.enabled -> stringResource(R.string.value_on)
                    else -> stringResource(R.string.value_off)
                },
            )
            Fact(
                stringResource(R.string.diag_pause),
                if (settings != null && PauseRules.isPauseActive(settings.pauseUntilMillis, state.nowMillis)) {
                    pausedUntilText(settings.pauseUntilMillis, state.nowMillis, state.zone)
                } else {
                    stringResource(R.string.diag_pause_none)
                },
            )
            Fact(
                stringResource(R.string.diag_notices),
                stringResource(if (state.noticesPermitted) R.string.diag_notices_allowed else R.string.diag_notices_blocked),
            )
            Fact(
                stringResource(R.string.diag_history),
                stringResource(if (settings?.historyEnabled == true) R.string.value_on else R.string.value_off),
            )
            val callLogProblem = state.callLogStats?.lastProblem
            Fact(
                stringResource(R.string.diag_call_log),
                stringResource(
                    when {
                        settings?.callLogCleanup != true -> R.string.value_off
                        state.callLogPermitted == false || callLogProblem == CallLogCleanupProblem.PERMISSION_MISSING -> R.string.diag_call_log_missing
                        callLogProblem == CallLogCleanupProblem.FAILED -> R.string.diag_call_log_failed
                        else -> R.string.value_on
                    },
                ),
            )
            if (settings?.callLogCleanup == true) {
                SupportText(stringResource(R.string.diag_call_log_count, state.callLogStats?.deleted ?: 0))
            }
            QuietButton(stringResource(R.string.action_retry), actions.onRefresh)
        }
        InfoCard(stringResource(R.string.diag_device_title), null) {
            if (device == null) {
                BodyText(unknown)
            } else {
                Fact(stringResource(R.string.diag_model), "${device.manufacturer} ${device.model}".trim())
                Fact(stringResource(R.string.diag_android), stringResource(R.string.diag_android_value, device.androidRelease, device.sdkInt))
                Fact(stringResource(R.string.diag_dialer), device.defaultDialer ?: unknown)
                Fact(stringResource(R.string.diag_power_save), yesNo(device.powerSaveMode))
                Fact(stringResource(R.string.diag_bg_restricted), yesNo(device.backgroundRestricted))
                Fact(
                    stringResource(R.string.diag_battery_opt),
                    when (device.ignoringBatteryOptimizations) {
                        true -> stringResource(R.string.diag_battery_opt_off)
                        false -> stringResource(R.string.diag_battery_opt_on)
                        null -> unknown
                    },
                )
                Fact(stringResource(R.string.diag_bucket), device.standbyBucket?.let { stringResource(it.textRes()) } ?: unknown)
            }
            SupportText(stringResource(R.string.diag_battery_note))
        }
        InfoCard(stringResource(R.string.diag_latency_title), null) {
            val latency = state.latency
            if (latency == null) {
                BodyText(stringResource(R.string.diag_latency_none))
            } else {
                BodyText(
                    stringResource(
                        R.string.diag_latency_last,
                        millis(latency.last.micros),
                        stringResource(if (latency.last.coldProcess) R.string.diag_cold else R.string.diag_warm),
                    ),
                    color = OffRingTheme.colors.textPrimary,
                )
                if (latency.count > 1) {
                    BodyText(
                        stringResource(
                            R.string.diag_latency_series,
                            latency.count,
                            latency.withinOneSecond,
                            millis(latency.p95Micros),
                            millis(latency.maxMicros),
                        ),
                    )
                }
            }
            SupportText(stringResource(R.string.diag_latency_note))
        }
        InfoCard(stringResource(R.string.diag_fault_title), null) {
            val fault = state.fault
            if (fault == null) {
                BodyText(stringResource(R.string.diag_fault_none))
            } else {
                BodyText(stringResource(fault.textRes()), color = OffRingTheme.colors.error)
                QuietButton(stringResource(R.string.action_clear_fault), actions.onClearFault)
            }
        }
        InfoCard(
            stringResource(R.string.diag_help_title),
            stringResource(
                when (device?.family) {
                    DeviceFamily.SAMSUNG -> R.string.diag_help_samsung
                    DeviceFamily.XIAOMI -> R.string.diag_help_xiaomi
                    else -> R.string.diag_help_other
                },
            ),
        ) {
            QuietButton(stringResource(R.string.device_setup_title), actions.onOpenDeviceSetup)
            SupportText(stringResource(R.string.diag_unverified_paths))
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            if (openFailed) FeedbackMessage(stringResource(R.string.feedback_open_failed), isError = true)
            SecondaryButton(stringResource(R.string.action_open_default_apps), { openFailed = !actions.onOpenDefaultApps() })
            SecondaryButton(stringResource(R.string.action_open_app_details), { openFailed = !actions.onOpenAppDetails() })
        }
        InfoCard(stringResource(R.string.diag_test_title), stringResource(R.string.diag_test_body))
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = OffRingTheme.colors.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = OffRingTheme.colors.textPrimary)
    }
    HorizontalDivider(color = OffRingTheme.colors.border)
}

@Composable
private fun yesNo(value: Boolean?): String = when (value) {
    true -> stringResource(R.string.yes)
    false -> stringResource(R.string.no)
    null -> stringResource(R.string.value_unknown)
}

private fun millis(micros: Long): String = String.format(Locale.forLanguageTag("es-MX"), "%.1f", micros / 1000.0)

private fun StandbyBucket.textRes(): Int = when (this) {
    StandbyBucket.ACTIVE -> R.string.bucket_active
    StandbyBucket.WORKING_SET -> R.string.bucket_working_set
    StandbyBucket.FREQUENT -> R.string.bucket_frequent
    StandbyBucket.RARE -> R.string.bucket_rare
    StandbyBucket.RESTRICTED -> R.string.bucket_restricted
    StandbyBucket.OTHER -> R.string.bucket_other
}
