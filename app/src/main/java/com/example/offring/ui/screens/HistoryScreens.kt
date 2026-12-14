package com.example.offring.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.offring.R
import com.example.offring.domain.HistoryPolicy
import com.example.offring.domain.PhoneNumbers
import com.example.offring.domain.Rejection
import com.example.offring.domain.TimeText
import com.example.offring.ui.Feedback
import com.example.offring.ui.HistoryUi
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.ConfirmDialog
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.ScreenTitle
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.isError
import com.example.offring.ui.rejectionTextRes
import com.example.offring.ui.spokenLastTwo
import com.example.offring.ui.textRes
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme
import com.example.offring.ui.theme.findActivity
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class HistoryActions(
    val onOpenPrivacy: () -> Unit,
    val onRetry: () -> Unit,
    val onDeleteAll: () -> Unit,
    val onDeleteRecord: (Long) -> Unit,
    val onOpenStats: () -> Unit,
    val onDetailNeedsUnlock: () -> Unit,
    val isDeviceLocked: () -> Boolean,
    val setSecure: (Boolean) -> Unit,
)

private val historyFeedback = setOf(
    Feedback.HISTORY_DELETED, Feedback.RECORD_DELETED, Feedback.DETAIL_NEEDS_UNLOCK, Feedback.SAVE_FAILED,
)

/** Lista paginada en pantalla (LazyColumn) con el mismo ancho máximo y márgenes que el resto. */
@Composable
fun LazyScreen(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = Dimens.maxContent).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Dimens.margin, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.base),
            content = content,
        )
    }
}

/** RN-04 y RV-11: lista enmascarada, más reciente primero, contador de hoy y detalle protegido. */
@Composable
fun HistoryScreen(state: UiState, actions: HistoryActions) {
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    val settings = state.settings
    val items = remember(state.history, state.nowMillis) { HistoryPolicy.visible(state.historyItems, state.nowMillis) }
    val groups = remember(items, state.zone) { items.groupBy { HistoryPolicy.localDate(it.timestampMillis, state.zone) } }
    val today = HistoryPolicy.localDate(state.nowMillis, state.zone)
    val historyEnabled = settings?.historyEnabled == true
    val stats = rememberHistoryStats(state)
    val hasStats = stats != null && !stats.isEmpty

    LazyScreen(Modifier.testTag("historial")) {
        item { ScreenTitle(stringResource(R.string.history_title)) }
        state.feedback?.takeIf { it in historyFeedback }?.let { feedback ->
            item { FeedbackMessage(stringResource(feedback.textRes()), isError = feedback.isError) }
        }
        when (val history = state.history) {
            HistoryUi.Loading -> item { BodyText(stringResource(R.string.history_loading)) }
            HistoryUi.Error -> item {
                InfoCard(stringResource(R.string.history_error), null, titleColor = OffRingTheme.colors.error) {
                    QuietButton(stringResource(R.string.action_retry), actions.onRetry)
                }
            }
            is HistoryUi.Loaded -> {
                val summary: LazyListScope.() -> Unit = {
                    if (stats != null && hasStats) item(key = "estadisticas") { StatsSummaryCard(stats, actions.onOpenStats) }
                }
                if (!historyEnabled && items.isEmpty()) {
                    item {
                        InfoCard(stringResource(R.string.history_off_title), stringResource(R.string.history_off_body)) {
                            QuietButton(stringResource(R.string.action_review_privacy), actions.onOpenPrivacy)
                        }
                    }
                    summary()
                } else {
                    if (!historyEnabled) item { SupportText(stringResource(R.string.history_off_kept), color = OffRingTheme.colors.pause) }
                    summary()
                    if (items.isEmpty()) {
                        item { InfoCard(stringResource(R.string.history_empty), stringResource(R.string.history_retention)) }
                    } else {
                        item { SupportText(stringResource(R.string.history_hint)) }
                        groups.forEach { (date, dayItems) ->
                            item(key = "h$date") { DayHeader(date, today, dayItems.size, dayItems.first().timestampMillis, state) }
                            items(dayItems, key = { it.id }) { rejection ->
                                RejectionRow(rejection, state) {
                                    if (actions.isDeviceLocked()) actions.onDetailNeedsUnlock() else selectedId = rejection.id
                                }
                            }
                        }
                        item { SupportText(stringResource(R.string.history_retention)) }
                    }
                }
                if (history.items.isNotEmpty() || historyEnabled) {
                    item {
                        val erasing = state.settings?.callLogCleanup == true && state.callLogPermitted != false
                        SupportText(stringResource(if (erasing) R.string.call_log_android_log else R.string.history_android_log))
                    }
                }
                if (items.isNotEmpty() || hasStats) {
                    item {
                        QuietButton(stringResource(R.string.history_delete_all), { confirmDeleteAll = true }, destructive = true, enabled = !state.busy)
                    }
                }
            }
        }
    }

    val selected = items.firstOrNull { it.id == selectedId }
    if (selectedId != null && selected == null && state.history is HistoryUi.Loaded) selectedId = null
    if (selected != null) {
        RejectionDetail(
            rejection = selected,
            state = state,
            setSecure = actions.setSecure,
            onClose = { selectedId = null },
            onDelete = {
                selectedId = null
                actions.onDeleteRecord(selected.id)
            },
        )
    }
    if (confirmDeleteAll) {
        ConfirmDialog(
            title = stringResource(R.string.history_delete_title),
            body = if (items.isEmpty()) {
                stringResource(R.string.history_delete_stats_only)
            } else {
                pluralStringResource(R.plurals.history_delete_body, items.size, items.size)
            },
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                confirmDeleteAll = false
                actions.onDeleteAll()
            },
            onDismiss = { confirmDeleteAll = false },
        )
    }
}

@Composable
private fun DayHeader(date: LocalDate, today: LocalDate, count: Int, sampleMillis: Long, state: UiState) {
    val text = if (date == today) {
        pluralStringResource(R.plurals.history_today_header, count, count)
    } else {
        pluralStringResource(R.plurals.history_day_header, count, count, TimeText.shortDay(sampleMillis, state.zone))
    }
    Text(
        text.uppercase(Locale.forLanguageTag("es-MX")),
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.labelSmall,
        color = OffRingTheme.colors.textSecondary,
    )
}

@Composable
private fun RejectionRow(rejection: Rejection, state: UiState, onClick: () -> Unit) {
    val time = TimeText.hour(rejection.timestampMillis, state.zone)
    val reason = stringResource(rejection.reason.rejectionTextRes())
    val description = stringResource(R.string.history_row_description, spokenLastTwo(rejection.number), time, reason)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clearAndSetSemantics { contentDescription = description },
        shape = RoundedCornerShape(Dimens.corner),
        color = OffRingTheme.colors.card,
        border = BorderStroke(1.dp, OffRingTheme.colors.border),
    ) {
        Row(Modifier.padding(horizontal = Dimens.margin, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    PhoneNumbers.maskLastTwo(rejection.number),
                    style = MaterialTheme.typography.titleMedium,
                    color = OffRingTheme.colors.textPrimary,
                )
                SupportText(reason)
            }
            Text(time, style = MaterialTheme.typography.bodySmall, color = OffRingTheme.colors.textSecondary, fontWeight = FontWeight.SemiBold)
        }
    }
}

internal val detailDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("es-MX"))

/**
 * Detalle con número completo: solo con el teléfono desbloqueado, ventana segura (sin capturas ni
 * miniatura en recientes) y se cierra al perder el primer plano.
 */
@Composable
private fun RejectionDetail(
    rejection: Rejection,
    state: UiState,
    setSecure: (Boolean) -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    SecureWhileShown(setSecure, onClose)
    val secure = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.detail_delete_title),
            body = stringResource(R.string.detail_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        properties = secure,
        containerColor = OffRingTheme.colors.card,
        titleContentColor = OffRingTheme.colors.textPrimary,
        title = { Text(stringResource(R.string.detail_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DetailField(stringResource(R.string.detail_number), PhoneNumbers.formatForDisplay(rejection.number))
                DetailField(
                    stringResource(R.string.detail_date),
                    Instant.ofEpochMilli(rejection.timestampMillis).atZone(state.zone).format(detailDate),
                )
                DetailField(stringResource(R.string.detail_reason), stringResource(rejection.reason.rejectionTextRes()))
                SupportText(stringResource(R.string.detail_result_note))
            }
        },
        confirmButton = {
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = Dimens.touch)) {
                Text(stringResource(R.string.action_close), color = OffRingTheme.colors.action, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = Dimens.touch)) {
                Text(stringResource(R.string.detail_delete), color = OffRingTheme.colors.error, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

/**
 * Mientras se muestra un número completo: ventana segura (sin capturas ni miniatura en recientes) y
 * cierre al perder el primer plano, salvo al girar la pantalla.
 */
@Composable
internal fun SecureWhileShown(setSecure: (Boolean) -> Unit, onClose: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    DisposableEffect(lifecycleOwner) {
        setSecure(true)
        val observer = LifecycleEventObserver { _, event ->
            val rotating = context.findActivity()?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP && !rotating) close()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            setSecure(false)
        }
    }
}

@Composable
internal fun DetailField(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = OffRingTheme.colors.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = OffRingTheme.colors.textPrimary)
    }
}
