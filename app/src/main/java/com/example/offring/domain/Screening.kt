package com.example.offring.domain

import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Compuerta de una sola respuesta por llamada. Cada invocación de onScreenCall crea la suya; el
 * trabajo normal y la salida de contingencia compiten por ella y solo la primera envía respuesta.
 */
class ResponseGate(private val sink: (Decision) -> Unit) {
    private val sent = AtomicReference<Decision?>(null)

    /** @return true si esta llamada envió la respuesta; false si ya se había respondido. */
    fun respond(decision: Decision): Boolean {
        if (!sent.compareAndSet(null, decision)) return false
        sink(decision)
        return true
    }

    val response: Decision? get() = sent.get()
}

/** Códigos técnicos sin datos personales (CT-07). Nunca incluyen número, hora ni contadores. */
enum class FaultCode { RULES_READ_FAILED, RULES_READ_TIMEOUT, RESPONSE_TIMEOUT, RESPONSE_FAILED, HISTORY_WRITE_FAILED, TECHNICAL_ERROR }

fun interface FaultReporter {
    fun report(code: FaultCode)
}

/** Escritura opcional posterior a la respuesta. */
fun interface RejectionRecorder {
    suspend fun record(number: String, timestampMillis: Long, reason: DecisionReason, captured: FilterSettings)
}

fun interface Cancellable {
    fun cancel()
}

/** Planificador del plazo de contingencia; en producción usa un hilo propio, en pruebas es manual. */
fun interface DeadlineScheduler {
    fun schedule(delayMillis: Long, action: () -> Unit): Cancellable
}

/**
 * OP-03. Memoria temporal mínima: huellas HMAC con una clave aleatoria que solo existe en este
 * proceso, vigentes 3 minutos, sin escribir nada en disco. Si Android cierra el proceso, la
 * memoria se pierde y el siguiente intento se trata como el primero (modo estricto).
 */
class SecondAttemptMemory(private val capacity: Int = 32) {
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val entries = LinkedHashMap<String, Long>()

    @Synchronized
    fun lastRejection(attemptKey: String, nowMillis: Long): Long? {
        prune(nowMillis)
        return entries[fingerprint(attemptKey)]
    }

    @Synchronized
    fun remember(attemptKey: String, nowMillis: Long) {
        prune(nowMillis)
        val fp = fingerprint(attemptKey)
        entries.remove(fp)
        entries[fp] = nowMillis
        while (entries.size > capacity) entries.remove(entries.keys.first())
    }

    @Synchronized
    fun forget(attemptKey: String) {
        entries.remove(fingerprint(attemptKey))
    }

    @Synchronized
    fun clear() = entries.clear()

    @Synchronized
    fun size() = entries.size

    private fun prune(nowMillis: Long) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val age = nowMillis - iterator.next().value
            if (age >= CallDecisionEngine.SECOND_ATTEMPT_WINDOW_MS || age < 0) iterator.remove()
        }
    }

    private fun fingerprint(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Secuencia por llamada: exclusiones → instantánea de reglas con límite → decisión → una sola
 * respuesta → (después) segundo intento, historial opcional y, con OP-05, borrado del registro de
 * Android. Ante cualquier duda se permite.
 */
class ScreeningCoordinator(
    private val engine: CallDecisionEngine,
    private val readSettings: suspend () -> FilterSettings,
    private val attempts: SecondAttemptMemory,
    private val recorder: RejectionRecorder,
    private val faults: FaultReporter,
    private val clock: AppClock,
    private val scheduler: DeadlineScheduler,
    private val cleanup: RejectionCleanup = RejectionCleanup {},
    private val readTimeoutMillis: Long = READ_TIMEOUT_MS,
    private val deadlineMillis: Long = DEADLINE_MS,
) {
    /** Programa la salida de contingencia. Debe invocarse en cuanto Telecom entrega la llamada. */
    fun armDeadline(gate: ResponseGate): Cancellable = scheduler.schedule(deadlineMillis) {
        try {
            if (gate.respond(Decision.allow(DecisionReason.TIMEOUT))) faults.report(FaultCode.RESPONSE_TIMEOUT)
        } catch (_: Exception) {
            faults.report(FaultCode.RESPONSE_FAILED)
        }
    }

    suspend fun screen(call: IncomingCall, gate: ResponseGate, deadline: Cancellable) {
        try {
            val immediate = engine.preCheck(call)
            if (immediate != null) {
                send(gate, immediate)
                return
            }
            val settings = try {
                withTimeout(readTimeoutMillis) { readSettings() }
            } catch (_: TimeoutCancellationException) {
                faults.report(FaultCode.RULES_READ_TIMEOUT)
                send(gate, Decision.allow(DecisionReason.RULES_UNAVAILABLE))
                return
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                faults.report(FaultCode.RULES_READ_FAILED)
                send(gate, Decision.allow(DecisionReason.RULES_UNAVAILABLE))
                return
            }

            val now = clock.nowMillis()
            val key = PhoneNumbers.attemptKey(call.number, settings.optional.country)
            val decision = engine.decide(call, settings) { attempts.lastRejection(it, now) }
            if (!send(gate, decision)) return
            deadline.cancel()

            // Todo lo siguiente ocurre después de responder y no puede cambiar la respuesta.
            if (key != null) {
                if (decision.reason == DecisionReason.SECOND_ATTEMPT) attempts.forget(key)
                if (decision.action == CallAction.REJECT && settings.optional.secondAttemptEnabled) attempts.remember(key, now)
            }
            if (decision.action == CallAction.REJECT && settings.historyEnabled) {
                try {
                    recorder.record(call.number.orEmpty(), now, decision.reason, settings)
                } catch (e: CancellationException) {
                    faults.report(FaultCode.HISTORY_WRITE_FAILED)
                    throw e
                } catch (_: Exception) {
                    faults.report(FaultCode.HISTORY_WRITE_FAILED)
                }
            }
            // OP-05: primero queda en el historial y después se borra del registro de Android.
            if (decision.action == CallAction.REJECT && settings.callLogCleanup) {
                try {
                    cleanup.afterRejection()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // No afecta a la llamada ya rechazada; Diagnóstico muestra el último problema.
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            faults.report(FaultCode.TECHNICAL_ERROR)
            send(gate, Decision.allow(DecisionReason.RULES_UNAVAILABLE))
        } finally {
            deadline.cancel()
        }
    }

    /** Envía una vez; un fallo al enviar se registra y no se reintenta (Telecom permitirá al vencer). */
    private fun send(gate: ResponseGate, decision: Decision): Boolean = try {
        gate.respond(decision)
    } catch (_: Exception) {
        faults.report(FaultCode.RESPONSE_FAILED)
        false
    }

    companion object {
        /** Límite para leer las reglas, incluso con el proceso en frío. */
        const val READ_TIMEOUT_MS = 1_500L
        /** Salida de contingencia muy por debajo del límite de 5 s de Android. */
        const val DEADLINE_MS = 2_000L
    }
}
