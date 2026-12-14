package com.example.offring.domain

/**
 * D-45: el aviso de estado fijo se vuelve a publicar cuando Android lo retira sin que el usuario lo
 * apague en Ajustes. Este límite evita un ciclo si algún sistema lo retirara en cuanto se publica:
 * como máximo [limit] publicaciones por cada [windowMillis]; después espera a que pase la ventana.
 */
class RepostGuard(private val limit: Int = 20, private val windowMillis: Long = 60_000L) {
    private val recent = ArrayDeque<Long>()

    @Synchronized
    fun allow(nowMillis: Long): Boolean {
        while (recent.isNotEmpty() && nowMillis - recent.first() >= windowMillis) recent.removeFirst()
        if (recent.size >= limit) return false
        recent.addLast(nowMillis)
        return true
    }
}
