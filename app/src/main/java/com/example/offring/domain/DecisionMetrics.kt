package com.example.offring.domain

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Latencia desde la entrada de onScreenCall hasta el envío de la respuesta (reloj monotónico).
 * Solo vive en memoria: sin números, sin horas y sin escribir en disco. La serie de hasta 100
 * mediciones solo se conserva en compilaciones de depuración para el protocolo de prueba.
 */
class DecisionMetrics(private val keepSeries: Boolean) {
    data class Sample(val micros: Long, val coldProcess: Boolean, val action: CallAction)

    data class Summary(
        val last: Sample,
        val count: Int,
        val withinOneSecond: Int,
        val maxMicros: Long,
        val p95Micros: Long,
    )

    private val firstInvocation = AtomicBoolean(true)
    private val series = ArrayDeque<Sample>()

    @Volatile
    private var last: Sample? = null

    /** true solo en la primera invocación del servicio dentro de este proceso (arranque en frío). */
    fun markInvocation(): Boolean = firstInvocation.getAndSet(false)

    @Synchronized
    fun record(elapsedNanos: Long, coldProcess: Boolean, action: CallAction) {
        val sample = Sample(elapsedNanos / 1_000, coldProcess, action)
        last = sample
        if (keepSeries) {
            series.addLast(sample)
            while (series.size > SERIES_SIZE) series.removeFirst()
        }
    }

    @Synchronized
    fun summary(): Summary? {
        val latest = last ?: return null
        val values = if (keepSeries && series.isNotEmpty()) series.map { it.micros }.sorted() else listOf(latest.micros)
        val p95Index = ((values.size * 95 + 99) / 100 - 1).coerceIn(0, values.lastIndex)
        return Summary(
            last = latest,
            count = values.size,
            withinOneSecond = values.count { it <= 1_000_000 },
            maxMicros = values.last(),
            p95Micros = values[p95Index],
        )
    }

    @Synchronized
    fun clear() {
        series.clear()
        last = null
    }

    companion object {
        const val SERIES_SIZE = 100
    }
}
