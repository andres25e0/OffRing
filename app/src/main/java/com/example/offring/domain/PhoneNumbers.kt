package com.example.offring.domain

/**
 * Plan de numeración para interpretar números sin prefijo internacional.
 * Solo se incluyen planes que se pueden normalizar sin una base de datos de numeración.
 */
enum class CountryPlan(val callingCode: String, val nationalLength: Int, val areaCodeLengths: IntRange) {
    /** México: 10 dígitos nacionales desde 2019; ladas de 2 o 3 dígitos. */
    MX("52", 10, 2..3),
    /** Plan de Norteamérica (Estados Unidos y Canadá): 10 dígitos; código de área de 3 dígitos. */
    NANP("1", 10, 3..3),
}

object PhoneNumbers {
    /** Dígitos mínimos para considerar un número visible elegible; los códigos cortos pasan. */
    const val MIN_ELIGIBLE_DIGITS = 7
    const val MAX_DIGITS = 15

    private val separators = setOf(' ', '-', '.', '(', ')', '/')

    /**
     * Valida el identificador que Telecom entrega en el URI tel:. Solo admite dígitos, separadores
     * y un «+» inicial. Rechaza códigos de servicio (*, #), pausas de marcación (, ;), letras y
     * longitudes fuera de rango: en esos casos el motor deja pasar la llamada.
     */
    fun isEligibleHandle(raw: String?): Boolean {
        if (raw == null) return false
        val text = raw.trim()
        if (text.isEmpty() || text.length > 40) return false
        var digits = 0
        text.forEachIndexed { index, c ->
            when {
                c.isAsciiDigit() -> digits++
                c == '+' && index == 0 -> Unit
                c in separators -> Unit
                else -> return false
            }
        }
        return digits in MIN_ELIGIBLE_DIGITS..MAX_DIGITS
    }

    /**
     * Normaliza a «+<código de país><número nacional>». Devuelve null si el número no se puede
     * interpretar con seguridad; nunca recorta dígitos para comparar sufijos.
     *
     * México acepta 10 dígitos, +52, 52 sin «+», 00 52, el antiguo «1» de celulares (+52 1),
     * y los prefijos retirados 01, 044 y 045.
     */
    fun normalize(raw: String?, plan: CountryPlan): String? {
        if (raw == null) return null
        val text = raw.trim()
        if (text.isEmpty() || text.length > 40) return null
        val plus = text.startsWith("+")
        if (text.drop(1).contains('+')) return null
        if (text.any { !(it.isAsciiDigit() || it == '+' || it in separators) }) return null
        var digits = text.filter { it.isAsciiDigit() }
        if (digits.isEmpty()) return null

        val international = plus || digits.startsWith("00")
        if (!plus && digits.startsWith("00")) digits = digits.drop(2)
        if (international) return canonicalInternational(digits)

        return when (plan) {
            CountryPlan.MX -> when {
                digits.length == 10 -> "+52$digits"
                digits.length == 12 && digits.startsWith("52") -> canonicalInternational(digits)
                digits.length == 13 && digits.startsWith("521") -> canonicalInternational(digits)
                digits.length == 13 && (digits.startsWith("044") || digits.startsWith("045")) -> "+52" + digits.drop(3)
                digits.length == 12 && digits.startsWith("01") -> "+52" + digits.drop(2)
                else -> null
            }
            CountryPlan.NANP -> when {
                digits.length == 10 -> "+1$digits"
                digits.length == 11 && digits.startsWith("1") -> "+$digits"
                else -> null
            }
        }
    }

    private fun canonicalInternational(digits: String): String? {
        // El «1» móvil mexicano (+52 1 + 10 dígitos) se retiró en 2019; ambos formatos son el mismo número.
        val canonical = if (digits.length == 13 && digits.startsWith("521")) "52" + digits.drop(3) else digits
        return if (canonical.length in 8..MAX_DIGITS && canonical[0] != '0') "+$canonical" else null
    }

    /** Clave estable dentro del proceso para el segundo intento, incluso si no se puede normalizar. */
    fun attemptKey(raw: String?, plan: CountryPlan): String? =
        normalize(raw, plan) ?: raw?.filter { it.isAsciiDigit() }?.takeIf { it.length >= MIN_ELIGIBLE_DIGITS }

    /** Muestra solo los dos últimos dígitos, como en la lista del historial. */
    fun maskLastTwo(number: String): String {
        val digits = number.filter { it.isAsciiDigit() }
        return "••• ••• ••" + digits.takeLast(2)
    }

    /** Formato legible para el detalle autorizado. No se usa en avisos, errores ni registros. */
    fun formatForDisplay(number: String): String {
        val digits = number.filter { it.isAsciiDigit() }
        if (number.startsWith("+52") && digits.length == 12) {
            val national = digits.drop(2)
            return "+52 ${national.take(2)} ${national.substring(2, 6)} ${national.substring(6)}"
        }
        if (number.startsWith("+1") && digits.length == 11) {
            val national = digits.drop(1)
            return "+1 ${national.take(3)} ${national.substring(3, 6)} ${national.substring(6)}"
        }
        return number.trim()
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}
