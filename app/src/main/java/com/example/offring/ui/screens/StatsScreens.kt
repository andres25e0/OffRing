package com.example.offring.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.offring.R
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.HistoryPolicy
import com.example.offring.domain.HistoryStats
import com.example.offring.domain.PhoneNumbers
import com.example.offring.domain.RepeatedNumber
import com.example.offring.domain.StatsCalculator
import com.example.offring.ui.Feedback
import com.example.offring.ui.HistoryUi
import com.example.offring.ui.UiState
import com.example.offring.ui.components.BodyText
import com.example.offring.ui.components.FeedbackMessage
import com.example.offring.ui.components.InfoCard
import com.example.offring.ui.components.OffCard
import com.example.offring.ui.components.QuietButton
import com.example.offring.ui.components.ScreenContainer
import com.example.offring.ui.components.SupportText
import com.example.offring.ui.isError
import com.example.offring.ui.spokenLastTwo
import com.example.offring.ui.textRes
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class StatsActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onOpenPrivacy: () -> Unit,
    val onDetailNeedsUnlock: () -> Unit,
    val isDeviceLocked: () -> Boolean,
    val setSecure: (Boolean) -> Unit,
)

private val esMx: Locale = Locale.forLanguageTag("es-MX")
private val longDate = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", esMx)
private val shortDate = DateTimeFormatter.ofPattern("d MMM", esMx)
private val weekdayDate = DateTimeFormatter.ofPattern("EEE d MMM", esMx)
private val shortDateTime = DateTimeFormatter.ofPattern("d MMM, HH:mm", esMx)

private val weekdayShort = mapOf(
    DayOfWeek.MONDAY to R.string.day_mon,
    DayOfWeek.TUESDAY to R.string.day_tue,
    DayOfWeek.WEDNESDAY to R.string.day_wed,
    DayOfWeek.THURSDAY to R.string.day_thu,
    DayOfWeek.FRIDAY to R.string.day_fri,
    DayOfWeek.SATURDAY to R.string.day_sat,
    DayOfWeek.SUNDAY to R.string.day_sun,
)

/** Debajo de este total las tendencias por día u hora todavía dicen poco. */
private const val FEW_REJECTIONS = 20

fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(esMx).format(value)

private fun String.capitalized() = replaceFirstChar { if (it.isLowerCase()) it.titlecase(esMx) else it.toString() }

private fun dayName(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL, esMx)

private fun hourStart(hour: Int) = "%02d:00".format(esMx, hour)

/** Estadísticas calculadas en el teléfono; null mientras el historial carga o si no se pudo leer. */
@Composable
fun rememberHistoryStats(state: UiState): HistoryStats? {
    val loaded = state.history as? HistoryUi.Loaded
    val today = HistoryPolicy.localDate(state.nowMillis, state.zone)
    val plan = state.settings?.optional?.country ?: CountryPlan.MX
    return remember(loaded, today, state.zone, plan) {
        loaded?.let {
            StatsCalculator.compute(it.totals, HistoryPolicy.visible(it.items, state.nowMillis), today, state.zone, plan)
        }
    }
}

/** Resumen global en Historial; abre la sección de estadísticas. */
@Composable
fun StatsSummaryCard(stats: HistoryStats, onOpen: () -> Unit) {
    val colors = OffRingTheme.colors
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().testTag("resumen-estadisticas"),
        shape = RoundedCornerShape(Dimens.corner),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(Modifier.padding(horizontal = Dimens.margin, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatCount(stats.total), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        pluralStringResource(R.plurals.stats_total_caption, stats.total),
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                SupportText(stringResource(R.string.stats_summary_line, formatCount(stats.today), formatCount(stats.week), formatCount(stats.month)))
            }
            Spacer(Modifier.width(12.dp))
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = stringResource(R.string.stats_open), tint = colors.textSecondary)
        }
    }
}

/**
 * Sección de estadísticas (D-46). Totales por periodo, tendencias por día y por hora y números que
 * más insisten. Cada gráfica tiene inspector táctil, descripción para TalkBack y tabla de cifras.
 */
@Composable
fun StatsScreen(state: UiState, actions: StatsActions) {
    val stats = rememberHistoryStats(state)
    // Se guarda el instante del último rechazo, no el número: el estado guardado no lleva datos personales.
    var openedLast by rememberSaveable { mutableStateOf<Long?>(null) }
    val historyEnabled = state.settings?.historyEnabled == true

    ScreenContainer(title = stringResource(R.string.stats_title), onBack = actions.onBack, modifier = Modifier.testTag("estadisticas")) {
        when {
            state.history == HistoryUi.Error -> InfoCard(stringResource(R.string.history_error), null, titleColor = OffRingTheme.colors.error) {
                QuietButton(stringResource(R.string.action_retry), actions.onRetry)
            }
            stats == null -> BodyText(stringResource(R.string.history_loading))
            stats.isEmpty -> InfoCard(
                stringResource(R.string.stats_empty_title),
                stringResource(if (historyEnabled) R.string.stats_empty_body else R.string.stats_off_body),
            ) {
                if (!historyEnabled) QuietButton(stringResource(R.string.action_review_privacy), actions.onOpenPrivacy)
            }
            else -> {
                TotalsCard(stats)
                RecentCard(stats)
                WeekdayCard(stats)
                HourCard(stats)
                RepeatedCard(stats, state.zone, needsUnlock = state.feedback == Feedback.DETAIL_NEEDS_UNLOCK) { item ->
                    if (actions.isDeviceLocked()) actions.onDetailNeedsUnlock() else openedLast = item.lastMillis
                }
                SupportText(stringResource(R.string.stats_note, dayName(stats.weekStart)))
            }
        }
    }

    val opened = stats?.repeated?.firstOrNull { it.lastMillis == openedLast }
    if (openedLast != null && opened == null && stats != null) openedLast = null
    if (opened != null) RepeatedNumberDetail(opened, state, actions.setSecure) { openedLast = null }
}

@Composable
private fun TotalsCard(stats: HistoryStats) {
    val colors = OffRingTheme.colors
    OffCard {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(formatCount(stats.total), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            BodyText(pluralStringResource(R.plurals.stats_total_caption, stats.total))
            stats.since?.let { SupportText(stringResource(R.string.stats_since, it.format(longDate))) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.base)) {
            StatTile(stringResource(R.string.stats_today), stats.today, Modifier.weight(1f))
            StatTile(stringResource(R.string.stats_week), stats.week, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.base)) {
            StatTile(stringResource(R.string.stats_month), stats.month, Modifier.weight(1f))
            StatTile(stringResource(R.string.stats_year), stats.year, Modifier.weight(1f))
        }
        if (stats.total < FEW_REJECTIONS) SupportText(stringResource(R.string.stats_few_data))
    }
}

@Composable
private fun StatTile(label: String, value: Int, modifier: Modifier = Modifier) {
    val colors = OffRingTheme.colors
    Surface(modifier.semantics(mergeDescendants = true) {}, shape = RoundedCornerShape(12.dp), color = colors.background) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            Text(formatCount(value), style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    OffCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = OffRingTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
        content()
    }
}

@Composable
private fun RecentCard(stats: HistoryStats) {
    val title = stringResource(R.string.stats_recent_title)
    val days = stats.recentDays
    ChartCard(title) {
        BarChart(
            title = title,
            values = days.map { it.calls },
            axisLabels = mapOf(
                0 to days.first().date.format(shortDate),
                days.size / 2 to days[days.size / 2].date.format(shortDate),
                days.lastIndex to stringResource(R.string.stats_today),
            ),
            barName = { days[it].date.format(weekdayDate).capitalized() },
        ) {
            SupportText(stringResource(R.string.stats_recent_average, "%.1f".format(esMx, stats.recentAverage), stats.recentActiveDays))
            stats.recordDay?.let {
                SupportText(pluralStringResource(R.plurals.stats_record_day, it.calls, formatCount(it.calls), it.date.format(longDate)))
            }
        }
    }
}

@Composable
private fun WeekdayCard(stats: HistoryStats) {
    val title = stringResource(R.string.stats_weekday_title)
    val days = stats.byWeekday
    val values = days.map { it.calls }
    val labels = days.mapIndexed { index, item -> index to stringResource(weekdayShort.getValue(item.day)) }.toMap()
    ChartCard(title) {
        BarChart(title = title, values = values, axisLabels = labels, barName = { dayName(days[it].day).capitalized() }) {
            PeakSentence(values, R.string.stats_peak_many_days) { dayName(days[it].day) }
        }
    }
}

@Composable
private fun HourCard(stats: HistoryStats) {
    val title = stringResource(R.string.stats_hour_title)
    val range = stringResource(R.string.stats_hour_range)
    val labels = listOf(0, 6, 12, 18).associateWith { stringResource(R.string.stats_hour_axis, it) }
    fun name(hour: Int) = range.format(hourStart(hour), hourStart((hour + 1) % 24))
    ChartCard(title) {
        BarChart(title = title, values = stats.byHour, axisLabels = labels, barName = ::name) {
            PeakSentence(stats.byHour, R.string.stats_peak_many_hours, ::name)
        }
    }
}

/** Frase con el máximo: uno o dos se nombran; con más empates solo se dice la cifra. */
@Composable
private fun PeakSentence(values: List<Int>, manyRes: Int, name: (Int) -> String) {
    val peaks = StatsCalculator.peaks(values)
    if (peaks.isEmpty()) return
    val value = formatCount(values[peaks.first()])
    val text = when (peaks.size) {
        1 -> stringResource(R.string.stats_peak_single, name(peaks[0]), value)
        2 -> stringResource(R.string.stats_peak_pair, name(peaks[0]), name(peaks[1]), value)
        else -> stringResource(manyRes, value)
    }
    BodyText(text, color = OffRingTheme.colors.textPrimary)
}

private val ValueSpace = 24.dp
private val AxisSpace = 28.dp
private val PlotHeight = 120.dp
private val MaxBarWidth = 24.dp
private val BarGap = 2.dp
private val BarRadius = 4.dp
private const val MAX_PEAK_LABELS = 3

private fun barIndex(x: Float, width: Int, count: Int): Int =
    if (width <= 0) 0 else (x / (width.toFloat() / count)).toInt().coerceIn(0, count - 1)

/**
 * Columnas de una sola serie, en el color de acción. Sin ejes con escala: se rotula directamente el
 * máximo y, al tocar o deslizar, la barra inspeccionada; las demás se atenúan. TalkBack lee una
 * descripción con todas las cifras y «Ver cifras» muestra la tabla. [summary] va entre la gráfica y
 * ese botón.
 */
@Composable
private fun BarChart(
    title: String,
    values: List<Int>,
    axisLabels: Map<Int, String>,
    barName: (Int) -> String,
    summary: @Composable () -> Unit = {},
) {
    val colors = OffRingTheme.colors
    var selected by rememberSaveable(title) { mutableIntStateOf(-1) }
    var showTable by rememberSaveable(title) { mutableStateOf(false) }
    val inspected = selected.takeIf { it in values.indices }
    val peaks = remember(values) { StatsCalculator.peaks(values).takeIf { it.size <= MAX_PEAK_LABELS }.orEmpty() }
    val measurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelMedium.copy(color = colors.textSecondary)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
    val description = chartDescription(title, values, barName)
    val top = values.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
        Text(
            if (inspected != null) {
                pluralStringResource(R.plurals.stats_bar_value, values[inspected], barName(inspected), formatCount(values[inspected]))
            } else {
                stringResource(R.string.stats_inspect_hint)
            },
            modifier = Modifier.clearAndSetSemantics { },
            style = MaterialTheme.typography.bodySmall,
            color = if (inspected != null) colors.textPrimary else colors.textSecondary,
            fontWeight = if (inspected != null) FontWeight.SemiBold else FontWeight.Normal,
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(ValueSpace + PlotHeight + AxisSpace)
                .pointerInput(values.size) {
                    detectTapGestures { offset ->
                        val index = barIndex(offset.x, size.width, values.size)
                        selected = if (selected == index) -1 else index
                    }
                }
                .pointerInput(values.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> selected = barIndex(offset.x, size.width, values.size) },
                    ) { change, _ -> selected = barIndex(change.position.x, size.width, values.size) }
                }
                .clearAndSetSemantics { contentDescription = description },
        ) {
            val baseline = size.height - AxisSpace.toPx()
            val plot = baseline - ValueSpace.toPx()
            val slot = size.width / values.size
            val barWidth = min(MaxBarWidth.toPx(), slot - BarGap.toPx()).coerceAtLeast(1f)
            fun barHeight(value: Int) = max(plot * value / top, 2.dp.toPx())
            fun center(index: Int) = slot * index + slot / 2

            values.forEachIndexed { index, value ->
                if (value <= 0) return@forEachIndexed
                val height = barHeight(value)
                val left = center(index) - barWidth / 2
                val radius = CornerRadius(minOf(BarRadius.toPx(), barWidth / 2, height))
                val bar = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = left, top = baseline - height, right = left + barWidth, bottom = baseline,
                            topLeftCornerRadius = radius, topRightCornerRadius = radius,
                            bottomRightCornerRadius = CornerRadius.Zero, bottomLeftCornerRadius = CornerRadius.Zero,
                        ),
                    )
                }
                val faded = inspected != null && inspected != index
                drawPath(bar, if (faded) colors.action.copy(alpha = 0.3f) else colors.action)
            }
            drawLine(colors.border, Offset(0f, baseline), Offset(size.width, baseline), strokeWidth = 1.dp.toPx())

            val labelled = if (inspected != null) listOf(inspected) else peaks
            labelled.forEach { index ->
                val value = values[index]
                if (value <= 0) return@forEach
                val text = measurer.measure(formatCount(value), valueStyle)
                val x = (center(index) - text.size.width / 2f).coerceIn(0f, max(0f, size.width - text.size.width))
                drawText(text, topLeft = Offset(x, baseline - barHeight(value) - text.size.height - 2.dp.toPx()))
            }
            axisLabels.forEach { (index, label) ->
                val text = measurer.measure(label, axisStyle)
                val x = (center(index) - text.size.width / 2f).coerceIn(0f, max(0f, size.width - text.size.width))
                drawText(text, topLeft = Offset(x, baseline + 4.dp.toPx()))
            }
        }
        summary()
        QuietButton(
            stringResource(if (showTable) R.string.stats_hide_table else R.string.stats_show_table),
            { showTable = !showTable },
            neutral = true,
        )
        if (showTable) StatsTable(values.indices.map { barName(it) to values[it] })
    }
}

@Composable
private fun chartDescription(title: String, values: List<Int>, barName: (Int) -> String): String {
    val withCalls = values.indices.filter { values[it] > 0 }
    val parts = withCalls.joinToString("; ") { "${barName(it)}: ${formatCount(values[it])}" }
    return when {
        withCalls.isEmpty() -> stringResource(R.string.stats_chart_empty, title)
        withCalls.size < values.size -> stringResource(R.string.stats_chart_description_rest, title, parts)
        else -> stringResource(R.string.stats_chart_description, title, parts)
    }
}

@Composable
private fun StatsTable(rows: List<Pair<String, Int>>) {
    val colors = OffRingTheme.colors
    Column(Modifier.fillMaxWidth()) {
        rows.forEach { (label, value) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 32.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                Text(formatCount(value), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun RepeatedCard(stats: HistoryStats, zone: ZoneId, needsUnlock: Boolean, onOpen: (RepeatedNumber) -> Unit) {
    InfoCard(stringResource(R.string.stats_repeated_title), stringResource(R.string.stats_repeated_body)) {
        // Junto a las filas que se tocaron: arriba de esta pantalla larga quedaría fuera de la vista.
        if (needsUnlock) FeedbackMessage(stringResource(Feedback.DETAIL_NEEDS_UNLOCK.textRes()), isError = Feedback.DETAIL_NEEDS_UNLOCK.isError)
        if (stats.repeated.isEmpty()) SupportText(stringResource(R.string.stats_repeated_none))
        stats.repeated.forEach { item -> RepeatedRow(item, zone, onClick = { onOpen(item) }) }
        if (stats.distinctNumbers > 0) {
            SupportText(pluralStringResource(R.plurals.stats_distinct, stats.distinctNumbers, formatCount(stats.distinctNumbers)))
        }
    }
}

@Composable
private fun RepeatedRow(item: RepeatedNumber, zone: ZoneId, onClick: () -> Unit) {
    val colors = OffRingTheme.colors
    val last = Instant.ofEpochMilli(item.lastMillis).atZone(zone).format(shortDateTime)
    val summary = pluralStringResource(R.plurals.stats_repeated_row, item.calls, formatCount(item.calls), last)
    val description = stringResource(R.string.stats_repeated_row_description, spokenLastTwo(item.number), summary)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clearAndSetSemantics { contentDescription = description },
        shape = RoundedCornerShape(Dimens.corner),
        color = colors.background,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(PhoneNumbers.maskLastTwo(item.number), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                SupportText(summary)
            }
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = colors.textSecondary)
        }
    }
}

/** Número completo: mismas protecciones que el detalle del historial. */
@Composable
private fun RepeatedNumberDetail(item: RepeatedNumber, state: UiState, setSecure: (Boolean) -> Unit, onClose: () -> Unit) {
    SecureWhileShown(setSecure, onClose)
    AlertDialog(
        onDismissRequest = onClose,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        containerColor = OffRingTheme.colors.card,
        titleContentColor = OffRingTheme.colors.textPrimary,
        title = { Text(stringResource(R.string.stats_repeated_detail_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DetailField(stringResource(R.string.detail_number), PhoneNumbers.formatForDisplay(item.number))
                DetailField(stringResource(R.string.stats_repeated_count), formatCount(item.calls))
                DetailField(stringResource(R.string.stats_repeated_first), Instant.ofEpochMilli(item.firstMillis).atZone(state.zone).format(detailDate))
                DetailField(stringResource(R.string.stats_repeated_last), Instant.ofEpochMilli(item.lastMillis).atZone(state.zone).format(detailDate))
                SupportText(stringResource(R.string.stats_repeated_detail_note))
            }
        },
        confirmButton = {
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = Dimens.touch)) {
                Text(stringResource(R.string.action_close), color = OffRingTheme.colors.action, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
