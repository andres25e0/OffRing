package com.example.offring.domain

import java.time.DayOfWeek
import java.time.LocalDateTime

/** OP-01. Número completo normalizado que puede pasar aunque no esté guardado. */
data class NumberException(
    val id: String,
    val number: String,
    /** null = sin vencimiento. */
    val expiresAtMillis: Long?,
) {
    fun isValidAt(nowMillis: Long) = expiresAtMillis == null || nowMillis < expiresAtMillis
}

/**
 * OP-02. Horario en el que pasan los números sin guardar. Los días indican el día de inicio:
 * una ventana 22:00–07:00 marcada el viernes cubre de viernes 22:00 a sábado 07:00.
 */
data class ScheduleRule(
    val id: String,
    val days: Set<DayOfWeek>,
    val startMinute: Int,
    val endMinute: Int,
) {
    init {
        require(startMinute in 0 until MINUTES_PER_DAY && endMinute in 0 until MINUTES_PER_DAY)
    }

    val crossesMidnight: Boolean get() = startMinute > endMinute
    val isValid: Boolean get() = days.isNotEmpty() && startMinute != endMinute

    fun isActive(local: LocalDateTime): Boolean {
        if (!isValid) return false
        val minute = local.hour * 60 + local.minute
        return if (!crossesMidnight) {
            local.dayOfWeek in days && minute >= startMinute && minute < endMinute
        } else {
            (local.dayOfWeek in days && minute >= startMinute) ||
                (local.dayOfWeek.minus(1) in days && minute < endMinute)
        }
    }

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}

enum class AreaCodeEffect { ALLOW, REJECT }

/** OP-02. Regla por lada del plan de país configurado. Compara prefijos, nunca sufijos. */
data class AreaCodeRule(
    val id: String,
    val areaCode: String,
    val effect: AreaCodeEffect,
) {
    fun matches(normalizedNumber: String, plan: CountryPlan): Boolean {
        val prefix = "+" + plan.callingCode
        if (!normalizedNumber.startsWith(prefix)) return false
        val national = normalizedNumber.removePrefix(prefix)
        return national.length == plan.nationalLength && national.startsWith(areaCode)
    }

    companion object {
        fun isValidAreaCode(code: String, plan: CountryPlan) =
            code.length in plan.areaCodeLengths && code.all { it in '0'..'9' } && code[0] != '0'
    }
}

/**
 * Serialización compacta y versionada para DataStore (sin dependencias adicionales).
 * Las entradas ilegibles se descartan: una regla corrupta nunca bloquea por sí sola.
 */
object OptionalRulesCodec {
    private const val SEP = "|"

    fun encodeException(e: NumberException) = listOf("e1", e.id, e.number, e.expiresAtMillis?.toString() ?: "-").joinToString(SEP)

    fun decodeException(s: String): NumberException? = runCatching {
        val p = s.split(SEP)
        if (p.size != 4 || p[0] != "e1") return null
        val number = p[2]
        if (!number.startsWith("+") || number.length !in 9..16 || !number.drop(1).all { it in '0'..'9' }) return null
        NumberException(p[1], number, if (p[3] == "-") null else p[3].toLong())
    }.getOrNull()

    fun encodeSchedule(r: ScheduleRule) =
        listOf("s1", r.id, r.days.sorted().joinToString(",") { it.value.toString() }, r.startMinute.toString(), r.endMinute.toString())
            .joinToString(SEP)

    fun decodeSchedule(s: String): ScheduleRule? = runCatching {
        val p = s.split(SEP)
        if (p.size != 5 || p[0] != "s1") return null
        val days = p[2].split(",").filter { it.isNotBlank() }.map { DayOfWeek.of(it.toInt()) }.toSet()
        ScheduleRule(p[1], days, p[3].toInt(), p[4].toInt()).takeIf { it.isValid }
    }.getOrNull()

    fun encodeAreaCode(r: AreaCodeRule) = listOf("a1", r.id, r.areaCode, r.effect.name).joinToString(SEP)

    fun decodeAreaCode(s: String): AreaCodeRule? = runCatching {
        val p = s.split(SEP)
        if (p.size != 4 || p[0] != "a1") return null
        if (p[2].length !in 2..3 || p[2][0] == '0' || !p[2].all { it in '0'..'9' }) return null
        AreaCodeRule(p[1], p[2], AreaCodeEffect.valueOf(p[3]))
    }.getOrNull()
}
