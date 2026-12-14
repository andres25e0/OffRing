package com.example.offring.domain

/** Dirección que Telecom informa en Call.Details. */
enum class CallDirection { INCOMING, OUTGOING, UNKNOWN }

/**
 * Presentación del identificador. Android no garantiza este dato en el servicio de filtrado
 * (CallScreeningService solo documenta dirección, estado de verificación, tiempos y handle),
 * por eso NOT_REPORTED se trata igual que ALLOWED y la decisión se apoya en el handle.
 */
enum class Presentation { ALLOWED, RESTRICTED, UNKNOWN, PAYPHONE, UNAVAILABLE, NOT_REPORTED }

/** Datos mínimos de una llamada que el servicio entrega al motor. No incluye nombres. */
data class IncomingCall(
    val direction: CallDirection,
    val scheme: String?,
    val number: String?,
    val presentation: Presentation = Presentation.NOT_REPORTED,
)

enum class CallAction { ALLOW, REJECT }

/** Motivo de cada decisión. Solo REJECT se guarda en el historial (si está activado). */
enum class DecisionReason {
    NOT_INCOMING,
    NOT_ELIGIBLE,
    NOT_CONFIGURED,
    FILTER_OFF,
    PAUSED,
    EXCEPTION,
    AREA_CODE_ALLOWED,
    AREA_CODE_BLOCKED,
    SCHEDULE_ALLOWED,
    SECOND_ATTEMPT,
    UNSAVED_NUMBER,
    RULES_UNAVAILABLE,
    TIMEOUT,
}

data class Decision(val action: CallAction, val reason: DecisionReason) {
    companion object {
        fun allow(reason: DecisionReason) = Decision(CallAction.ALLOW, reason)
        fun reject(reason: DecisionReason) = Decision(CallAction.REJECT, reason)
    }
}

enum class Appearance { SYSTEM, LIGHT, DARK }

/**
 * Instantánea única de las preferencias. La comparten el servicio, la interfaz, el aviso y el
 * botón de ajustes rápidos: es el único origen de verdad. Los valores por defecto describen una
 * instalación limpia: filtro sin confirmar, historial apagado y funciones opcionales apagadas.
 */
data class FilterSettings(
    val welcomed: Boolean = false,
    /** El usuario confirmó al menos una vez el modo «Solo contactos». Distinto del rol de Android. */
    val confirmed: Boolean = false,
    /** Decisión actual del usuario de mantener la protección encendida. */
    val enabled: Boolean = false,
    val pauseUntilMillis: Long = 0L,
    val historyEnabled: Boolean = false,
    /** Se incrementa al borrar o cambiar el consentimiento para invalidar escrituras en curso. */
    val historyEpoch: Long = 0L,
    /**
     * OP-05 (añadida a petición del usuario; no está en la especificación v2.0). Borra del registro
     * de llamadas de Android los rechazos de OffRing posteriores a [callLogCleanupSinceMillis].
     * Solo puede estar activa con el historial activado: OffRing queda como único registro.
     */
    val callLogCleanup: Boolean = false,
    val callLogCleanupSinceMillis: Long = 0L,
    val appearance: Appearance = Appearance.SYSTEM,
    /** Aviso de estado fijo (D-45): permanece hasta que el usuario lo apague en Ajustes. */
    val noticesEnabled: Boolean = false,
    /** Inicio deja de recomendar los ajustes del fabricante (Samsung o Xiaomi); restablecer lo devuelve. */
    val deviceTipsDismissed: Boolean = false,
    val optional: OptionalRules = OptionalRules(),
)

/** OP-01 a OP-04. Todas apagadas de fábrica. */
data class OptionalRules(
    val country: CountryPlan = CountryPlan.MX,
    val exceptionsEnabled: Boolean = false,
    val exceptions: List<NumberException> = emptyList(),
    val rulesEnabled: Boolean = false,
    val schedules: List<ScheduleRule> = emptyList(),
    val areaCodes: List<AreaCodeRule> = emptyList(),
    val secondAttemptEnabled: Boolean = false,
    val tileEnabled: Boolean = false,
)
