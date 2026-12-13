package com.example.offring.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.offring.R
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FaultCode
import com.example.offring.domain.TimeText
import java.time.ZoneId

@StringRes
fun Feedback.textRes(): Int = when (this) {
    Feedback.SAVE_FAILED -> R.string.feedback_save_failed
    Feedback.ROLE_NOT_GRANTED -> R.string.auth_not_granted
    Feedback.ROLE_SELECTOR_UNAVAILABLE -> R.string.auth_selector_unavailable
    Feedback.ACTIVATION_NEEDS_ROLE -> R.string.auth_activation_needs_role
    Feedback.NOTICES_DENIED -> R.string.feedback_notices_denied
    Feedback.NOTICES_BLOCKED -> R.string.feedback_notices_blocked
    Feedback.DETAIL_NEEDS_UNLOCK -> R.string.feedback_detail_needs_unlock
    Feedback.HISTORY_DELETED -> R.string.feedback_history_deleted
    Feedback.RECORD_DELETED -> R.string.feedback_record_deleted
    Feedback.RESET_DONE -> R.string.feedback_reset_done
    Feedback.EXCEPTION_INVALID -> R.string.feedback_exception_invalid
    Feedback.EXCEPTION_ADDED -> R.string.feedback_exception_added
    Feedback.AREA_CODE_INVALID -> R.string.feedback_area_code_invalid
    Feedback.SCHEDULE_INVALID -> R.string.feedback_schedule_invalid
    Feedback.RULE_ADDED -> R.string.feedback_rule_added
    Feedback.TILE_ADDED -> R.string.feedback_tile_added
    Feedback.TILE_NOT_ADDED -> R.string.feedback_tile_not_added
    Feedback.SETTINGS_UNAVAILABLE -> R.string.feedback_settings_unavailable
    Feedback.CALL_LOG_ENABLED -> R.string.feedback_call_log_enabled
    Feedback.CALL_LOG_DENIED -> R.string.feedback_call_log_denied
    Feedback.CALL_LOG_DISABLED -> R.string.feedback_call_log_disabled
}

val Feedback.isError: Boolean
    get() = this in setOf(
        Feedback.SAVE_FAILED, Feedback.ROLE_NOT_GRANTED, Feedback.ROLE_SELECTOR_UNAVAILABLE,
        Feedback.ACTIVATION_NEEDS_ROLE, Feedback.NOTICES_DENIED, Feedback.NOTICES_BLOCKED,
        Feedback.EXCEPTION_INVALID, Feedback.AREA_CODE_INVALID, Feedback.SCHEDULE_INVALID,
        Feedback.TILE_NOT_ADDED, Feedback.SETTINGS_UNAVAILABLE, Feedback.CALL_LOG_DENIED,
    )

@StringRes
fun FaultCode.textRes(): Int = when (this) {
    FaultCode.RULES_READ_FAILED -> R.string.fault_rules_read_failed
    FaultCode.RULES_READ_TIMEOUT -> R.string.fault_rules_read_timeout
    FaultCode.RESPONSE_TIMEOUT -> R.string.fault_response_timeout
    FaultCode.RESPONSE_FAILED -> R.string.fault_response_failed
    FaultCode.HISTORY_WRITE_FAILED -> R.string.fault_history_write_failed
    FaultCode.TECHNICAL_ERROR -> R.string.fault_technical
}

@StringRes
fun DecisionReason.rejectionTextRes(): Int = when (this) {
    DecisionReason.AREA_CODE_BLOCKED -> R.string.reason_area_code
    else -> R.string.reason_unsaved
}

@Composable
fun pausedUntilText(endMillis: Long, nowMillis: Long, zone: ZoneId): String =
    when (val d = TimeText.deadline(endMillis, nowMillis, zone)) {
        is TimeText.Deadline.Today -> stringResource(R.string.state_paused_today, d.time)
        is TimeText.Deadline.Tomorrow -> stringResource(R.string.state_paused_tomorrow, d.time)
        is TimeText.Deadline.Other -> stringResource(R.string.state_paused_other, d.time)
    }

@Composable
fun pausePreviewText(endMillis: Long, nowMillis: Long, zone: ZoneId): String =
    when (val d = TimeText.deadline(endMillis, nowMillis, zone)) {
        is TimeText.Deadline.Today -> stringResource(R.string.pause_preview_today, d.time)
        is TimeText.Deadline.Tomorrow -> stringResource(R.string.pause_preview_tomorrow, d.time)
        is TimeText.Deadline.Other -> stringResource(R.string.pause_preview_other, d.time)
    }

/** Últimos dos dígitos separados para que TalkBack los lea uno por uno. */
fun spokenLastTwo(number: String): String = number.filter { it.isDigit() }.takeLast(2).toList().joinToString(" ")
