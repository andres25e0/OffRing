package com.example.offring.domain

import java.time.ZoneId

/**
 * Reloj de pared inyectable. El motor, la pausa, la retención del historial y el contador de hoy
 * lo usan para poder probar vencimientos exactos, cambios de fecha y zonas horarias sin teléfono.
 */
interface AppClock {
    fun nowMillis(): Long
    fun zone(): ZoneId
}

object SystemAppClock : AppClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}
