package com.example.offring.domain

/**
 * Cambios de preferencias como funciones puras. El repositorio las aplica de forma atómica
 * (leer-modificar-escribir en una sola transacción de DataStore) y las pruebas las usan sin Android.
 */
object SettingsMutations {
    fun markWelcomed(s: FilterSettings) = s.copy(welcomed = true)

    /** Confirmación explícita del modo «Solo contactos» (RF-03). */
    fun activate(s: FilterSettings) = s.copy(welcomed = true, confirmed = true, enabled = true, pauseUntilMillis = 0L)

    /** Reactivación desde el botón rápido: solo si el usuario ya confirmó el modo antes. */
    fun reenable(s: FilterSettings) = if (s.confirmed) s.copy(enabled = true, pauseUntilMillis = 0L) else s

    /** Apagado indefinido, distinto de una pausa (RF-07). */
    fun deactivate(s: FilterSettings) = s.copy(enabled = false, pauseUntilMillis = 0L)

    /** Guarda el instante de fin. Una pausa nunca activa un filtro apagado o sin confirmar. */
    fun pause(s: FilterSettings, endMillis: Long) =
        if (s.confirmed && s.enabled) s.copy(pauseUntilMillis = endMillis) else s

    fun resume(s: FilterSettings) = s.copy(pauseUntilMillis = 0L)

    fun appearance(s: FilterSettings, value: Appearance) = s.copy(appearance = value)

    fun notices(s: FilterSettings, enabled: Boolean) = s.copy(noticesEnabled = enabled, noticeDismissed = false)

    fun noticeDismissed(s: FilterSettings) = s.copy(noticeDismissed = true)

    /**
     * Cambiar el consentimiento invalida cualquier escritura del historial que siga en curso. Sin
     * historial tampoco se borra del registro de Android (OP-05): los rechazos no quedarían en ninguna parte.
     */
    fun history(s: FilterSettings, enabled: Boolean) = s.copy(
        historyEnabled = enabled,
        historyEpoch = s.historyEpoch + 1,
        callLogCleanup = s.callLogCleanup && enabled,
        callLogCleanupSinceMillis = if (enabled) s.callLogCleanupSinceMillis else 0L,
    )

    /**
     * OP-05. Borra del registro de Android los rechazos desde [nowMillis] y activa el historial si
     * estaba apagado. Si ya estaba activa (por ejemplo, al volver a conceder el permiso) conserva
     * el inicio original para recoger también los rechazos que quedaron pendientes.
     */
    fun enableCallLogCleanup(s: FilterSettings, nowMillis: Long): FilterSettings {
        val withHistory = if (s.historyEnabled) s else history(s, enabled = true)
        val since = if (s.callLogCleanup && s.callLogCleanupSinceMillis > 0L) s.callLogCleanupSinceMillis else nowMillis
        return withHistory.copy(callLogCleanup = true, callLogCleanupSinceMillis = since)
    }

    fun disableCallLogCleanup(s: FilterSettings) = s.copy(callLogCleanup = false, callLogCleanupSinceMillis = 0L)

    fun bumpHistoryEpoch(s: FilterSettings) = s.copy(historyEpoch = s.historyEpoch + 1)

    /** Restablecimiento local (PR-10). Conserva solo una época mayor para descartar escrituras pendientes. */
    fun reset(s: FilterSettings) = FilterSettings(historyEpoch = s.historyEpoch + 1)

    fun country(s: FilterSettings, plan: CountryPlan) = s.copy(optional = s.optional.copy(country = plan))

    fun exceptionsEnabled(s: FilterSettings, enabled: Boolean) = s.copy(optional = s.optional.copy(exceptionsEnabled = enabled))

    fun addException(s: FilterSettings, e: NumberException) = s.copy(
        optional = s.optional.copy(exceptions = s.optional.exceptions.filterNot { it.number == e.number } + e),
    )

    fun removeException(s: FilterSettings, id: String) =
        s.copy(optional = s.optional.copy(exceptions = s.optional.exceptions.filterNot { it.id == id }))

    fun clearExceptions(s: FilterSettings) = s.copy(optional = s.optional.copy(exceptions = emptyList()))

    fun purgeExpiredExceptions(s: FilterSettings, nowMillis: Long): FilterSettings {
        val valid = s.optional.exceptions.filter { it.isValidAt(nowMillis) }
        return if (valid.size == s.optional.exceptions.size) s else s.copy(optional = s.optional.copy(exceptions = valid))
    }

    fun rulesEnabled(s: FilterSettings, enabled: Boolean) = s.copy(optional = s.optional.copy(rulesEnabled = enabled))

    fun addSchedule(s: FilterSettings, r: ScheduleRule) = s.copy(optional = s.optional.copy(schedules = s.optional.schedules + r))

    fun removeSchedule(s: FilterSettings, id: String) =
        s.copy(optional = s.optional.copy(schedules = s.optional.schedules.filterNot { it.id == id }))

    fun addAreaCode(s: FilterSettings, r: AreaCodeRule) = s.copy(
        optional = s.optional.copy(areaCodes = s.optional.areaCodes.filterNot { it.areaCode == r.areaCode } + r),
    )

    fun removeAreaCode(s: FilterSettings, id: String) =
        s.copy(optional = s.optional.copy(areaCodes = s.optional.areaCodes.filterNot { it.id == id }))

    fun secondAttempt(s: FilterSettings, enabled: Boolean) = s.copy(optional = s.optional.copy(secondAttemptEnabled = enabled))

    fun tile(s: FilterSettings, enabled: Boolean) = s.copy(optional = s.optional.copy(tileEnabled = enabled))
}
