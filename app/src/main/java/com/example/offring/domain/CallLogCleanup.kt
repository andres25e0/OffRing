package com.example.offring.domain

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * OP-05. Acceso de solo escritura al registro de llamadas de Android: con WRITE_CALL_LOG y sin
 * READ_CALL_LOG la app puede borrar filas que cumplan un criterio, pero no leer el registro.
 */
interface CallLogEraser {
    fun permitted(): Boolean

    /**
     * Borra las llamadas que Android registró como bloqueadas por el servicio de filtrado de
     * OffRing desde [sinceMillis]. Devuelve cuántas filas borró. Lanza SecurityException sin permiso.
     */
    fun eraseRejectedSince(sinceMillis: Long): Int
}

/**
 * Criterio de borrado. Telecom guarda en cada llamada bloqueada el componente del filtro que la
 * bloqueó y el motivo `BLOCK_REASON_CALL_SCREENING_SERVICE`; se exigen ambos y la fecha. Así no se
 * tocan llamadas que sonaron, llamadas bloqueadas por otra app ni rechazos anteriores a la activación.
 */
object CallLogQuery {
    /** Mismos valores que `CallLog.Calls` (la prueba instrumentada lo comprueba). */
    const val COLUMN_DATE = "date"
    const val COLUMN_BLOCK_REASON = "block_reason"
    const val COLUMN_SCREENING_COMPONENT = "call_screening_component_name"
    const val BLOCK_REASON_CALL_SCREENING_SERVICE = 1

    fun rejectedBy(componentNames: List<String>, sinceMillis: Long): Pair<String, Array<String>> {
        require(componentNames.isNotEmpty()) { "Falta el componente del filtro" }
        require(sinceMillis > 0L) { "Falta el instante de activación" }
        val placeholders = componentNames.joinToString(",") { "?" }
        val selection = "$COLUMN_SCREENING_COMPONENT IN ($placeholders) AND $COLUMN_BLOCK_REASON = ? AND $COLUMN_DATE >= ?"
        val args = componentNames + BLOCK_REASON_CALL_SCREENING_SERVICE.toString() + sinceMillis.toString()
        return selection to args.toTypedArray()
    }
}

/** Trabajo posterior a la respuesta de un rechazo. Nunca cambia la decisión ya enviada. */
fun interface RejectionCleanup {
    suspend fun afterRejection()
}

enum class CallLogCleanupProblem { PERMISSION_MISSING, FAILED }

/** Contadores del proceso actual para Diagnóstico. Sin números ni fechas de llamadas. */
data class CallLogCleanupStats(val attempts: Int, val deleted: Int, val lastProblem: CallLogCleanupProblem?)

/**
 * Android escribe la fila del registro al cortar la llamada, un instante después de la respuesta.
 * Por eso, tras cada rechazo, se intenta borrar unas pocas veces durante unos segundos (sin alarmas,
 * wakelocks ni servicios). Cada intento borra todos los rechazos de OffRing desde la activación, así
 * que lo que quede pendiente (por ejemplo, si Android congeló el proceso) se borra en el siguiente
 * rechazo o al abrir la app.
 */
class CallLogCleaner(
    private val eraser: CallLogEraser,
    private val currentSettings: suspend () -> FilterSettings,
    private val retryDelaysMillis: List<Long> = RETRY_DELAYS_MS,
) : RejectionCleanup {
    private val attempts = AtomicInteger()
    private val deleted = AtomicInteger()

    @Volatile
    private var lastProblem: CallLogCleanupProblem? = null

    fun permitted(): Boolean = try {
        eraser.permitted()
    } catch (_: Exception) {
        false
    }

    override suspend fun afterRejection() {
        for (wait in retryDelaysMillis) {
            delay(wait)
            if (sweep() == null) return
        }
    }

    /**
     * Un intento. Devuelve cuántas filas borró, o null si la opción está apagada, falta el permiso o
     * Android rechazó el borrado (en esos casos no se reintenta).
     */
    suspend fun sweep(): Int? {
        val settings = try {
            currentSettings()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        if (!settings.callLogCleanup || settings.callLogCleanupSinceMillis <= 0L) return null
        attempts.incrementAndGet()
        if (!permitted()) {
            lastProblem = CallLogCleanupProblem.PERMISSION_MISSING
            return null
        }
        return try {
            eraser.eraseRejectedSince(settings.callLogCleanupSinceMillis).also { count ->
                deleted.addAndGet(count)
                lastProblem = null
            }
        } catch (_: SecurityException) {
            lastProblem = CallLogCleanupProblem.PERMISSION_MISSING
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            lastProblem = CallLogCleanupProblem.FAILED
            null
        }
    }

    fun stats() = CallLogCleanupStats(attempts.get(), deleted.get(), lastProblem)

    fun clearStats() {
        attempts.set(0)
        deleted.set(0)
        lastProblem = null
    }

    companion object {
        /** Intentos a los 0.4, 1.6, 4.1 y 9.1 s de responder: antes de que Android congele un proceso en caché. */
        val RETRY_DELAYS_MS = listOf(400L, 1_200L, 2_500L, 5_000L)
    }
}
