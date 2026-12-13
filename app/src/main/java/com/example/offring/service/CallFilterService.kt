package com.example.offring.service

import android.os.Process
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.util.Log
import com.example.offring.BuildConfig
import com.example.offring.OffRingApplication
import com.example.offring.domain.CallAction
import com.example.offring.domain.CallDirection
import com.example.offring.domain.Decision
import com.example.offring.domain.IncomingCall
import com.example.offring.domain.Presentation
import com.example.offring.domain.ResponseGate
import kotlinx.coroutines.launch

/**
 * Servicio que Android vincula en cada llamada mientras la app tenga ROLE_CALL_SCREENING. Es el
 * único mecanismo de continuidad: no hay servicio en primer plano, alarmas, bucles ni wakelocks.
 * onScreenCall corre en el hilo principal: aquí solo se arma el plazo y se delega el trabajo.
 */
class CallFilterService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val startedNanos = SystemClock.elapsedRealtimeNanos()
        val call = TelecomCallMapper.toIncomingCall(callDetails)
        // Android ignora respondToCall para llamadas salientes; no se interfiere con ellas.
        if (call.direction == CallDirection.OUTGOING) return

        val container = (application as OffRingApplication).container
        // «En frío» solo si es la primera llamada del proceso y el proceso nació para atenderla.
        val firstInProcess = container.metrics.markInvocation()
        val processAgeMs = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        val coldProcess = firstInProcess && processAgeMs < COLD_PROCESS_WINDOW_MS
        val gate = ResponseGate { decision ->
            respondToCall(callDetails, TelecomResponses.build(decision))
            val elapsed = SystemClock.elapsedRealtimeNanos() - startedNanos
            container.metrics.record(elapsed, coldProcess, decision.action)
            if (BuildConfig.DEBUG) {
                // Solo compilaciones de depuración y sin número: acción, motivo y latencia.
                Log.d(LOG_TAG, "decision=${decision.action} reason=${decision.reason} latency_us=${elapsed / 1_000} cold=$coldProcess process_age_ms=$processAgeMs")
            }
        }
        val deadline = container.coordinator.armDeadline(gate)
        container.appScope.launch { container.coordinator.screen(call, gate, deadline) }
    }

    private companion object {
        const val LOG_TAG = "OffRingDecision"
        const val COLD_PROCESS_WINDOW_MS = 10_000L
    }
}

/** Traduce Call.Details a datos del dominio. Sin nombres ni otros campos. */
object TelecomCallMapper {
    fun toIncomingCall(details: Call.Details): IncomingCall {
        val direction = when (details.callDirection) {
            Call.Details.DIRECTION_INCOMING -> CallDirection.INCOMING
            Call.Details.DIRECTION_OUTGOING -> CallDirection.OUTGOING
            else -> CallDirection.UNKNOWN
        }
        val handle = details.handle
        return IncomingCall(direction, handle?.scheme, handle?.schemeSpecificPart, presentation(details.handlePresentation))
    }

    /** 0 = no informado: Android no garantiza este dato en el filtrado (ver docs/DECISIONES.md). */
    fun presentation(value: Int): Presentation = when (value) {
        TelecomManager.PRESENTATION_ALLOWED -> Presentation.ALLOWED
        TelecomManager.PRESENTATION_RESTRICTED -> Presentation.RESTRICTED
        TelecomManager.PRESENTATION_UNKNOWN -> Presentation.UNKNOWN
        TelecomManager.PRESENTATION_PAYPHONE -> Presentation.PAYPHONE
        PRESENTATION_UNAVAILABLE -> Presentation.UNAVAILABLE
        else -> Presentation.NOT_REPORTED
    }

    /** TelecomManager.PRESENTATION_UNAVAILABLE (constante pública desde Android 12; mismo valor antes). */
    private const val PRESENTATION_UNAVAILABLE = 5
}

/**
 * Combinaciones admitidas por CallResponse.Builder: rechazar exige no permitir; omitir el aviso de
 * llamada perdida solo aplica si no se permite. setSkipCallLog no se usa porque Android lo ignora
 * en apps que no son del sistema ni del operador; Android conserva su propio registro.
 */
object TelecomResponses {
    fun build(decision: Decision): CallScreeningService.CallResponse {
        val reject = decision.action == CallAction.REJECT
        return CallScreeningService.CallResponse.Builder()
            .setDisallowCall(reject)
            .setRejectCall(reject)
            .setSilenceCall(false)
            .setSkipNotification(reject)
            .build()
    }
}
