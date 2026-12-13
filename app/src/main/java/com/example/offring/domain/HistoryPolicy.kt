package com.example.offring.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Evento del historial opcional: solo número, instante y motivo. */
data class Rejection(
    val id: Long,
    val number: String,
    val timestampMillis: Long,
    val reason: DecisionReason,
)

object HistoryPolicy {
    const val RETENTION_DAYS = 30
    const val RETENTION_MS = RETENTION_DAYS * 24L * 60 * 60 * 1000

    fun cutoff(nowMillis: Long) = nowMillis - RETENTION_MS

    fun isRetained(timestampMillis: Long, nowMillis: Long) = timestampMillis >= cutoff(nowMillis)

    /**
     * Una escritura pendiente solo se acepta si el historial seguía activado al decidir, sigue
     * activado ahora y nadie borró ni cambió el consentimiento entre tanto (misma época).
     */
    fun mayInsert(captured: FilterSettings, current: FilterSettings) =
        captured.historyEnabled && current.historyEnabled && captured.historyEpoch == current.historyEpoch

    fun localDate(timestampMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDate()

    /** Eventos desde la medianoche local (RV-13). */
    fun countToday(items: List<Rejection>, nowMillis: Long, zone: ZoneId): Int {
        val today = localDate(nowMillis, zone)
        return items.count { localDate(it.timestampMillis, zone) == today }
    }

    /** Lista visible: retenida y de la más reciente a la más antigua. */
    fun visible(items: List<Rejection>, nowMillis: Long): List<Rejection> =
        items.filter { isRetained(it.timestampMillis, nowMillis) }
            .sortedWith(compareByDescending<Rejection> { it.timestampMillis }.thenByDescending { it.id })
}

/** OP-04: qué hace el botón de ajustes rápidos según el estado verificado. */
enum class TileAction { OPEN_APP, DEACTIVATE, ACTIVATE, RESUME }

object TilePolicy {
    /**
     * Activar desde el botón solo es posible si el modo ya se confirmó en la app y Android conserva
     * el rol; la primera activación y la recuperación del rol siempre pasan por la app.
     */
    fun actionFor(state: ProtectionState, settings: FilterSettings?, role: RoleStatus): TileAction = when (state) {
        ProtectionState.ACTIVE -> TileAction.DEACTIVATE
        ProtectionState.PAUSED -> TileAction.RESUME
        ProtectionState.DISABLED ->
            if (settings?.confirmed == true && role == RoleStatus.HELD) TileAction.ACTIVATE else TileAction.OPEN_APP
        else -> TileAction.OPEN_APP
    }
}
