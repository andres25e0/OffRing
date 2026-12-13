package com.example.offring.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Resultado de consultar RoleManager. CHECKING evita mostrar un estado guardado sin verificar. */
enum class RoleStatus { CHECKING, HELD, NOT_HELD, UNAVAILABLE, ERROR }

/** Estados visibles de Inicio (página 7 del documento) más dos estados técnicos. */
enum class ProtectionState {
    /** Aún no se verifica el rol o no se han leído las reglas: no se muestra ningún estado. */
    CHECKING,
    UNCONFIGURED,
    UNAUTHORIZED,
    DISABLED,
    PAUSED,
    ACTIVE,
    UNVERIFIED,
    /** El sistema no ofrece ROLE_CALL_SCREENING (RF-01). */
    UNSUPPORTED,
}

object ProtectionStatus {
    fun derive(settings: FilterSettings?, settingsError: Boolean, role: RoleStatus, nowMillis: Long): ProtectionState = when {
        settingsError -> ProtectionState.UNVERIFIED
        settings == null || role == RoleStatus.CHECKING -> ProtectionState.CHECKING
        role == RoleStatus.ERROR -> ProtectionState.UNVERIFIED
        role == RoleStatus.UNAVAILABLE -> ProtectionState.UNSUPPORTED
        role == RoleStatus.NOT_HELD -> when {
            settings.confirmed && settings.enabled -> ProtectionState.UNAUTHORIZED
            settings.confirmed -> ProtectionState.DISABLED
            else -> ProtectionState.UNCONFIGURED
        }
        !settings.confirmed || !settings.enabled -> ProtectionState.DISABLED
        PauseRules.isPauseActive(settings.pauseUntilMillis, nowMillis) -> ProtectionState.PAUSED
        else -> ProtectionState.ACTIVE
    }
}

/** Formato de la hora de reanudación en 24 horas, con «mañana» o la fecha cuando corresponde. */
object TimeText {
    private val locale: Locale = Locale.forLanguageTag("es-MX")
    private val hourFormat = DateTimeFormatter.ofPattern("HH:mm", locale)
    private val dateFormat = DateTimeFormatter.ofPattern("d 'de' MMMM, HH:mm", locale)
    private val shortDate = DateTimeFormatter.ofPattern("d MMM", locale)

    sealed interface Deadline {
        val time: String
        data class Today(override val time: String) : Deadline
        data class Tomorrow(override val time: String) : Deadline
        data class Other(override val time: String) : Deadline
    }

    fun deadline(endMillis: Long, nowMillis: Long, zone: ZoneId): Deadline {
        val end = Instant.ofEpochMilli(endMillis).atZone(zone)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when (end.toLocalDate()) {
            today -> Deadline.Today(end.format(hourFormat))
            today.plusDays(1) -> Deadline.Tomorrow(end.format(hourFormat))
            else -> Deadline.Other(end.format(dateFormat))
        }
    }

    fun hour(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).format(hourFormat)
    fun shortDay(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).format(shortDate)
    fun minuteOfDay(minute: Int): String = "%02d:%02d".format(locale, minute / 60, minute % 60)
}
