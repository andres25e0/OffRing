package com.example.offring.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.example.offring.R
import com.example.offring.domain.AreaCodeEffect
import com.example.offring.domain.AreaCodeRule
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.NumberException
import com.example.offring.domain.PhoneNumbers
import com.example.offring.domain.ScheduleRule
import com.example.offring.domain.TimeText
import com.example.offring.ui.ExceptionValidity
import com.example.offring.ui.Feedback
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.ConfirmDialog
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.OffCard
import com.example.offring.ui.components.PrimaryButton
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.RadioRow
import com.example.offring.ui.components.ScreenContainer
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.components.SwitchRow
import com.example.offring.ui.isError
import com.example.offring.ui.spokenLastTwo
import com.example.offring.ui.textRes
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme
import java.time.DayOfWeek

class OptionalActions(
    val onBack: () -> Unit,
    val onCountry: (CountryPlan) -> Unit,
    val onExceptionsEnabled: (Boolean) -> Unit,
    val onOpenExceptions: () -> Unit,
    val onRulesEnabled: (Boolean) -> Unit,
    val onOpenRules: () -> Unit,
    val onSecondAttempt: (Boolean) -> Unit,
    val onTileEnabled: (Boolean) -> Unit,
    val canRequestAddTile: Boolean,
    val onRequestAddTile: () -> Unit,
)

@Composable
private fun FeedbackFor(state: UiState, vararg accepted: Feedback) {
    state.feedback?.takeIf { it in accepted }?.let { FeedbackMessage(stringResource(it.textRes()), isError = it.isError) }
}

/** OP-01 a OP-04: apagadas por defecto, con su efecto y el orden de decisión explicados. */
@Composable
fun OptionalScreen(state: UiState, actions: OptionalActions) {
    var confirmSecond by rememberSaveable { mutableStateOf(false) }
    val optional = state.settings?.optional
    val ready = optional != null && !state.busy
    ScreenContainer(title = stringResource(R.string.optional_title), onBack = actions.onBack) {
        BodyText(stringResource(R.string.optional_intro))
        FeedbackFor(state, Feedback.SAVE_FAILED)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            SectionLabel(stringResource(R.string.optional_country))
            OffCard {
                listOf(CountryPlan.MX to R.string.country_mx, CountryPlan.NANP to R.string.country_nanp).forEach { (plan, label) ->
                    RadioRow(stringResource(label), selected = optional?.country == plan, onClick = { actions.onCountry(plan) })
                }
            }
        }
        OffCard {
            SwitchRow(
                stringResource(R.string.optional_exceptions),
                checked = optional?.exceptionsEnabled == true,
                onCheckedChange = actions.onExceptionsEnabled,
                enabled = ready,
                summary = stringResource(R.string.optional_exceptions_summary),
            )
            QuietButton(stringResource(R.string.optional_manage_exceptions), actions.onOpenExceptions)
        }
        OffCard {
            SwitchRow(
                stringResource(R.string.optional_rules),
                checked = optional?.rulesEnabled == true,
                onCheckedChange = actions.onRulesEnabled,
                enabled = ready,
                summary = stringResource(R.string.optional_rules_summary),
            )
            QuietButton(stringResource(R.string.optional_manage_rules), actions.onOpenRules)
        }
        OffCard {
            SwitchRow(
                stringResource(R.string.optional_second),
                checked = optional?.secondAttemptEnabled == true,
                onCheckedChange = { wanted -> if (wanted) confirmSecond = true else actions.onSecondAttempt(false) },
                enabled = ready,
                summary = stringResource(R.string.optional_second_summary),
            )
        }
        OffCard {
            SwitchRow(
                stringResource(R.string.optional_tile),
                checked = optional?.tileEnabled == true,
                onCheckedChange = actions.onTileEnabled,
                enabled = ready,
                summary = stringResource(R.string.optional_tile_summary),
            )
            if (optional?.tileEnabled == true) {
                FeedbackFor(state, Feedback.TILE_ADDED, Feedback.TILE_NOT_ADDED)
                if (actions.canRequestAddTile) QuietButton(stringResource(R.string.optional_add_tile), actions.onRequestAddTile)
                SupportText(stringResource(R.string.optional_tile_manual))
            }
        }
        InfoCard(stringResource(R.string.optional_precedence_title), stringResource(R.string.optional_precedence_body))
    }
    if (confirmSecond) {
        ConfirmDialog(
            title = stringResource(R.string.second_title),
            body = stringResource(R.string.second_body),
            confirmLabel = stringResource(R.string.second_action),
            onConfirm = {
                confirmSecond = false
                actions.onSecondAttempt(true)
            },
            onDismiss = { confirmSecond = false },
        )
    }
}

class ExceptionActions(
    val onBack: () -> Unit,
    val onAdd: (String, ExceptionValidity) -> Boolean,
    val onRemove: (String) -> Unit,
    val onClear: () -> Unit,
    val setSecure: (Boolean) -> Unit,
)

/** OP-01: números completos normalizados, con vigencia y borrado. La pantalla es segura. */
@Composable
fun ExceptionsScreen(state: UiState, actions: ExceptionActions) {
    var input by rememberSaveable { mutableStateOf("") }
    var validity by rememberSaveable { mutableStateOf(ExceptionValidity.ONE_DAY) }
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(Unit) {
        actions.setSecure(true)
        onDispose { actions.setSecure(false) }
    }
    val optional = state.settings?.optional
    val exceptions = optional?.exceptions.orEmpty().filter { it.isValidAt(state.nowMillis) }
    ScreenContainer(title = stringResource(R.string.exceptions_title), onBack = actions.onBack) {
        BodyText(stringResource(R.string.exceptions_intro))
        if (optional?.exceptionsEnabled != true) SupportText(stringResource(R.string.exceptions_disabled_note), color = OffRingTheme.colors.pause)
        OffCard {
            OutlinedTextField(
                value = input,
                onValueChange = { value -> input = value.filter { it.isDigit() || it in "+ -()." }.take(24) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.exceptions_input_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, autoCorrectEnabled = false),
            )
            SectionLabel(stringResource(R.string.exceptions_validity))
            listOf(
                ExceptionValidity.ONE_HOUR to R.string.validity_hour,
                ExceptionValidity.ONE_DAY to R.string.validity_day,
                ExceptionValidity.ONE_WEEK to R.string.validity_week,
                ExceptionValidity.NO_EXPIRY to R.string.validity_none,
            ).forEach { (value, label) -> RadioRow(stringResource(label), selected = validity == value, onClick = { validity = value }) }
            FeedbackFor(state, Feedback.EXCEPTION_INVALID, Feedback.EXCEPTION_ADDED, Feedback.SAVE_FAILED)
            PrimaryButton(
                stringResource(R.string.exceptions_add),
                { if (actions.onAdd(input, validity)) input = "" },
                enabled = input.isNotBlank() && optional != null && !state.busy,
            )
        }
        if (exceptions.isEmpty()) {
            BodyText(stringResource(R.string.exceptions_empty))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
                exceptions.forEach { exception -> ExceptionRow(exception, state) { pendingDelete = exception.id } }
            }
            QuietButton(stringResource(R.string.exceptions_clear), { confirmClear = true }, destructive = true)
        }
    }
    pendingDelete?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.exceptions_delete_title),
            body = stringResource(R.string.exceptions_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                pendingDelete = null
                actions.onRemove(id)
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.exceptions_clear_title),
            body = stringResource(R.string.exceptions_clear_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                confirmClear = false
                actions.onClear()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun ExceptionRow(exception: NumberException, state: UiState, onDelete: () -> Unit) {
    val expiry = exception.expiresAtMillis?.let { end ->
        val whenText = when (val d = TimeText.deadline(end, state.nowMillis, state.zone)) {
            is TimeText.Deadline.Today -> stringResource(R.string.when_today, d.time)
            is TimeText.Deadline.Tomorrow -> stringResource(R.string.when_tomorrow, d.time)
            is TimeText.Deadline.Other -> stringResource(R.string.when_other, d.time)
        }
        stringResource(R.string.exceptions_expires, whenText)
    } ?: stringResource(R.string.validity_none)
    RuleRow(
        title = PhoneNumbers.formatForDisplay(exception.number),
        summary = expiry,
        deleteDescription = stringResource(R.string.exceptions_delete_description, spokenLastTwo(exception.number)),
        onDelete = onDelete,
    )
}

@Composable
private fun RuleRow(title: String, summary: String?, deleteDescription: String, onDelete: () -> Unit) {
    OffCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = OffRingTheme.colors.textPrimary)
                if (summary != null) SupportText(summary)
            }
            IconButton(onClick = onDelete, modifier = Modifier.heightIn(min = Dimens.touch).semantics { contentDescription = deleteDescription }) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = OffRingTheme.colors.error)
            }
        }
    }
}

class RulesActions(
    val onBack: () -> Unit,
    val onAddSchedule: (Set<DayOfWeek>, Int, Int) -> Boolean,
    val onRemoveSchedule: (String) -> Unit,
    val onAddAreaCode: (String, AreaCodeEffect) -> Boolean,
    val onRemoveAreaCode: (String) -> Unit,
)

private val dayLabels = listOf(
    DayOfWeek.MONDAY to R.string.day_mon,
    DayOfWeek.TUESDAY to R.string.day_tue,
    DayOfWeek.WEDNESDAY to R.string.day_wed,
    DayOfWeek.THURSDAY to R.string.day_thu,
    DayOfWeek.FRIDAY to R.string.day_fri,
    DayOfWeek.SATURDAY to R.string.day_sat,
    DayOfWeek.SUNDAY to R.string.day_sun,
)

/** OP-02: horarios (incluso los que cruzan la medianoche) y ladas con precedencia explícita. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(state: UiState, actions: RulesActions) {
    var days by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val start = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
    val end = rememberTimePickerState(initialHour = 18, initialMinute = 0, is24Hour = true)
    var areaCode by rememberSaveable { mutableStateOf("") }
    var effect by rememberSaveable { mutableStateOf(AreaCodeEffect.ALLOW) }
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val optional = state.settings?.optional
    ScreenContainer(title = stringResource(R.string.rules_title), onBack = actions.onBack) {
        if (optional?.rulesEnabled != true) SupportText(stringResource(R.string.rules_disabled_note), color = OffRingTheme.colors.pause)
        FeedbackFor(state, Feedback.RULE_ADDED, Feedback.SAVE_FAILED)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            SectionLabel(stringResource(R.string.rules_schedule_title))
            SupportText(stringResource(R.string.rules_schedule_intro))
            OffCard {
                Text(stringResource(R.string.rules_days), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.base)) {
                    dayLabels.forEach { (day, label) ->
                        val selected = day.value in days
                        FilterChip(
                            selected = selected,
                            onClick = { days = if (selected) days - day.value else days + day.value },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Text(stringResource(R.string.rules_start), style = MaterialTheme.typography.titleMedium)
                TimeInput(state = start)
                Text(stringResource(R.string.rules_end), style = MaterialTheme.typography.titleMedium)
                TimeInput(state = end)
                FeedbackFor(state, Feedback.SCHEDULE_INVALID)
                PrimaryButton(
                    stringResource(R.string.rules_add_schedule),
                    {
                        val added = actions.onAddSchedule(
                            days.map { DayOfWeek.of(it) }.toSet(),
                            start.hour * 60 + start.minute,
                            end.hour * 60 + end.minute,
                        )
                        if (added) days = emptyList()
                    },
                    enabled = optional != null && !state.busy,
                )
            }
            val schedules = optional?.schedules.orEmpty()
            if (schedules.isEmpty()) BodyText(stringResource(R.string.rules_empty))
            schedules.forEach { rule -> ScheduleRow(rule) { pendingDelete = rule.id } }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
            SectionLabel(stringResource(R.string.rules_area_title))
            SupportText(stringResource(R.string.rules_area_intro))
            OffCard {
                OutlinedTextField(
                    value = areaCode,
                    onValueChange = { value -> areaCode = value.filter { it.isDigit() }.take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.rules_area_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, autoCorrectEnabled = false),
                )
                RadioRow(stringResource(R.string.rules_effect_allow), selected = effect == AreaCodeEffect.ALLOW, onClick = { effect = AreaCodeEffect.ALLOW })
                RadioRow(stringResource(R.string.rules_effect_reject), selected = effect == AreaCodeEffect.REJECT, onClick = { effect = AreaCodeEffect.REJECT })
                FeedbackFor(state, Feedback.AREA_CODE_INVALID)
                PrimaryButton(
                    stringResource(R.string.rules_add_area),
                    { if (actions.onAddAreaCode(areaCode, effect)) areaCode = "" },
                    enabled = areaCode.isNotBlank() && optional != null && !state.busy,
                )
            }
            val areaCodes = optional?.areaCodes.orEmpty()
            if (areaCodes.isEmpty()) BodyText(stringResource(R.string.rules_empty))
            areaCodes.forEach { rule -> AreaCodeRow(rule) { pendingDelete = rule.id } }
        }
    }
    pendingDelete?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.rules_delete_title),
            body = stringResource(R.string.rules_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                pendingDelete = null
                if (optional?.schedules.orEmpty().any { it.id == id }) actions.onRemoveSchedule(id) else actions.onRemoveAreaCode(id)
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun ScheduleRow(rule: ScheduleRule, onDelete: () -> Unit) {
    val dayText = dayLabels.filter { it.first in rule.days }.map { stringResource(it.second) }.joinToString(", ")
    val title = stringResource(
        R.string.rules_schedule_item,
        dayText,
        TimeText.minuteOfDay(rule.startMinute),
        TimeText.minuteOfDay(rule.endMinute),
    )
    RuleRow(
        title = title,
        summary = if (rule.crossesMidnight) stringResource(R.string.rules_crosses_midnight) else null,
        deleteDescription = stringResource(R.string.rules_delete_description, title),
        onDelete = onDelete,
    )
}

@Composable
private fun AreaCodeRow(rule: AreaCodeRule, onDelete: () -> Unit) {
    val title = stringResource(
        if (rule.effect == AreaCodeEffect.ALLOW) R.string.rules_area_allow else R.string.rules_area_reject,
        rule.areaCode,
    )
    RuleRow(title = title, summary = null, deleteDescription = stringResource(R.string.rules_delete_description, title), onDelete = onDelete)
}
