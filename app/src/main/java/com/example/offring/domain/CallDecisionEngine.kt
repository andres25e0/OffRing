package com.example.offring.domain

import java.time.Instant
import java.time.LocalDateTime

/**
 * Motor puro y determinista. No usa Android, red, disco ni la agenda: Telecom ya excluye a los
 * contactos que reconoce cuando la app no tiene READ_CONTACTS, así que toda llamada elegible que
 * llega aquí es de un número visible sin guardar.
 *
 * Orden de decisión (precedencia explícita, de mayor a menor):
 *  1. Exclusiones: no es entrante, no es tel:, identificador oculto o inválido → permitir.
 *  2. Sin confirmación, filtro apagado o pausa vigente → permitir.
 *  3. OP-01 excepción de número completo vigente → permitir.
 *  4. OP-02 lada con «Rechazar siempre» → rechazar; lada con «Dejar pasar» → permitir.
 *  5. OP-02 horario de paso activo → permitir.
 *  6. OP-03 segundo intento dentro de 3 minutos → permitir.
 *  7. Modo estricto → rechazar, aunque el número vuelva a llamar.
 */
class CallDecisionEngine(private val clock: AppClock) {

    /** Decisión que no necesita leer preferencias. null si la llamada es elegible para las reglas. */
    fun preCheck(call: IncomingCall): Decision? = when {
        call.direction != CallDirection.INCOMING -> Decision.allow(DecisionReason.NOT_INCOMING)
        !call.scheme.equals("tel", ignoreCase = true) -> Decision.allow(DecisionReason.NOT_ELIGIBLE)
        call.presentation in hiddenPresentations -> Decision.allow(DecisionReason.NOT_ELIGIBLE)
        !PhoneNumbers.isEligibleHandle(call.number) -> Decision.allow(DecisionReason.NOT_ELIGIBLE)
        else -> null
    }

    /**
     * @param lastRejectionAt consulta en memoria del último rechazo de ese número (OP-03);
     *        recibe la clave normalizada y devuelve el instante del rechazo o null.
     */
    fun decide(
        call: IncomingCall,
        settings: FilterSettings,
        lastRejectionAt: (String) -> Long? = { null },
    ): Decision {
        preCheck(call)?.let { return it }
        val now = clock.nowMillis()
        if (!settings.confirmed) return Decision.allow(DecisionReason.NOT_CONFIGURED)
        if (!settings.enabled) return Decision.allow(DecisionReason.FILTER_OFF)
        if (PauseRules.isPauseActive(settings.pauseUntilMillis, now)) return Decision.allow(DecisionReason.PAUSED)

        val optional = settings.optional
        val normalized = PhoneNumbers.normalize(call.number, optional.country)

        if (optional.exceptionsEnabled && normalized != null &&
            optional.exceptions.any { it.number == normalized && it.isValidAt(now) }
        ) return Decision.allow(DecisionReason.EXCEPTION)

        if (optional.rulesEnabled) {
            if (normalized != null) {
                val matching = optional.areaCodes.filter { it.matches(normalized, optional.country) }
                if (matching.any { it.effect == AreaCodeEffect.REJECT }) return Decision.reject(DecisionReason.AREA_CODE_BLOCKED)
                if (matching.any { it.effect == AreaCodeEffect.ALLOW }) return Decision.allow(DecisionReason.AREA_CODE_ALLOWED)
            }
            val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), clock.zone())
            if (optional.schedules.any { it.isActive(local) }) return Decision.allow(DecisionReason.SCHEDULE_ALLOWED)
        }

        if (optional.secondAttemptEnabled) {
            val key = PhoneNumbers.attemptKey(call.number, optional.country)
            val previous = key?.let(lastRejectionAt)
            if (previous != null && now >= previous && now - previous < SECOND_ATTEMPT_WINDOW_MS) {
                return Decision.allow(DecisionReason.SECOND_ATTEMPT)
            }
        }
        return Decision.reject(DecisionReason.UNSAVED_NUMBER)
    }

    companion object {
        const val SECOND_ATTEMPT_WINDOW_MS = 3 * 60_000L
        private val hiddenPresentations = setOf(
            Presentation.RESTRICTED, Presentation.UNKNOWN, Presentation.PAYPHONE, Presentation.UNAVAILABLE,
        )
    }
}

object PauseRules {
    val OPTIONS_MINUTES = listOf(15, 30, 60)
    const val MAX_PAUSE_MS = 60 * 60_000L

    /**
     * La pausa está vigente hasta el instante exacto de vencimiento (exclusivo). Si el reloj del
     * teléfono retrocede y el plazo restante supera la pausa máxima, se considera vencida para no
     * prolongar la pausa más de lo que el usuario eligió.
     */
    fun isPauseActive(pauseUntilMillis: Long, nowMillis: Long): Boolean =
        pauseUntilMillis > 0 && nowMillis < pauseUntilMillis && pauseUntilMillis - nowMillis <= MAX_PAUSE_MS

    fun pauseEnd(nowMillis: Long, minutes: Int): Long {
        require(minutes in OPTIONS_MINUTES) { "Duración no admitida" }
        return nowMillis + minutes * 60_000L
    }
}
