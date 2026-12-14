package com.example.offring

import com.example.offring.data.RoomHistoryRepository
import com.example.offring.domain.CallAction
import com.example.offring.domain.CallDecisionEngine
import com.example.offring.domain.CallDirection
import com.example.offring.domain.Decision
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FaultCode
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.IncomingCall
import com.example.offring.domain.OptionalRules
import com.example.offring.domain.Presentation
import com.example.offring.domain.RejectionCleanup
import com.example.offring.domain.RejectionRecorder
import com.example.offring.domain.ResponseGate
import com.example.offring.domain.ScreeningCoordinator
import com.example.offring.domain.SecondAttemptMemory
import com.example.offring.domain.SettingsMutations
import com.example.offring.fakes.FakeClock
import com.example.offring.fakes.FakeFaultStore
import com.example.offring.fakes.FakeRejectionDao
import com.example.offring.fakes.FakeTotalsDao
import com.example.offring.fakes.FakeSettingsRepository
import com.example.offring.fakes.ManualScheduler
import java.util.Collections
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreeningCoordinatorTest {
    private val clock = FakeClock()
    private val settings = FakeSettingsRepository(FilterSettings(welcomed = true, confirmed = true, enabled = true))
    private val dao = FakeRejectionDao()
    private val totals = FakeTotalsDao()
    private val history = RoomHistoryRepository(settings, { dao }, clock, { totals })
    private val faults = FakeFaultStore()
    private val scheduler = ManualScheduler()
    private val attempts = SecondAttemptMemory()
    private val unsaved = IncomingCall(CallDirection.INCOMING, "tel", "+525512345678", Presentation.ALLOWED)

    private fun coordinator(recorder: RejectionRecorder = history, cleanup: RejectionCleanup = RejectionCleanup {}) = ScreeningCoordinator(
        engine = CallDecisionEngine(clock),
        readSettings = { settings.snapshot() },
        attempts = attempts,
        recorder = recorder,
        faults = faults,
        clock = clock,
        scheduler = scheduler,
        cleanup = cleanup,
    )

    /** Ejecuta la secuencia completa como lo hace el servicio y devuelve todas las respuestas enviadas. */
    private suspend fun screenOnce(call: IncomingCall = unsaved, target: ScreeningCoordinator = coordinator()): List<Decision> {
        val responses = Collections.synchronizedList(mutableListOf<Decision>())
        val gate = ResponseGate { responses += it }
        val deadline = target.armDeadline(gate)
        target.screen(call, gate, deadline)
        return responses
    }

    @Test
    fun respondsExactlyOnceAndCancelsTheContingencyExit() = runTest {
        val responses = screenOnce()
        assertEquals(listOf(Decision.reject(DecisionReason.UNSAVED_NUMBER)), responses)
        assertEquals(0, scheduler.pendingCount)
        scheduler.fireAll()
        assertEquals(1, responses.size)
    }

    @Test
    fun outgoingCallIsAnsweredWithoutReadingSettings() = runTest {
        val responses = screenOnce(unsaved.copy(direction = CallDirection.OUTGOING))
        assertEquals(CallAction.ALLOW, responses.single().action)
        assertEquals(0, settings.reads)
    }

    @Test
    fun settingsReadFailureAllowsTheCallAndKeepsOnlyACode() = runTest {
        settings.failReads = true
        val responses = screenOnce()
        assertEquals(Decision.allow(DecisionReason.RULES_UNAVAILABLE), responses.single())
        assertEquals(listOf(FaultCode.RULES_READ_FAILED), faults.reported)
    }

    @Test
    fun slowSettingsReadTimesOutAndAllows() = runTest {
        settings.readDelayMillis = ScreeningCoordinator.READ_TIMEOUT_MS + 500
        val responses = screenOnce()
        assertEquals(Decision.allow(DecisionReason.RULES_UNAVAILABLE), responses.single())
        assertEquals(listOf(FaultCode.RULES_READ_TIMEOUT), faults.reported)
    }

    @Test
    fun contingencyExitAllowsWhenNoDecisionArrivesInTime() {
        val responses = mutableListOf<Decision>()
        val gate = ResponseGate { responses += it }
        coordinator().armDeadline(gate)
        scheduler.fireAll() // el trabajo normal nunca terminó
        assertEquals(listOf(Decision.allow(DecisionReason.TIMEOUT)), responses)
        assertEquals(listOf(FaultCode.RESPONSE_TIMEOUT), faults.reported)
        // Si después llega la decisión normal, no se envía una segunda respuesta.
        assertTrue(!gate.respond(Decision.reject(DecisionReason.UNSAVED_NUMBER)))
        assertEquals(1, responses.size)
    }

    @Test
    fun contingencyExitIsBelowTheFiveSecondTelecomLimit() {
        assertTrue(ScreeningCoordinator.DEADLINE_MS < 5_000)
        assertTrue(ScreeningCoordinator.READ_TIMEOUT_MS < ScreeningCoordinator.DEADLINE_MS)
    }

    @Test
    fun failingResponseSinkIsReportedAndNotRetried() = runTest {
        var attemptsToSend = 0
        val gate = ResponseGate {
            attemptsToSend++
            throw IllegalStateException("Telecom no disponible")
        }
        val target = coordinator()
        target.screen(unsaved, gate, target.armDeadline(gate))
        assertEquals(1, attemptsToSend)
        assertTrue(FaultCode.RESPONSE_FAILED in faults.reported)
    }

    @Test
    fun historyIsWrittenOnlyAfterRespondingAndOnlyWhenEnabled() = runTest {
        screenOnce()
        assertEquals(0, dao.rows.value.size)

        settings.state.value = settings.state.value.copy(historyEnabled = true, historyEpoch = 1)
        val order = mutableListOf<String>()
        val recorder = RejectionRecorder { number, ts, reason, captured ->
            order += "registro"
            history.record(number, ts, reason, captured)
        }
        val gate = ResponseGate { order += "respuesta" }
        val target = coordinator(recorder)
        target.screen(unsaved, gate, target.armDeadline(gate))
        assertEquals(listOf("respuesta", "registro"), order)
        assertEquals("+525512345678", dao.rows.value.single().number)
    }

    @Test
    fun historyWriteFailureDoesNotChangeOrRepeatTheResponse() = runTest {
        settings.state.value = settings.state.value.copy(historyEnabled = true)
        dao.failInserts = true
        val responses = screenOnce()
        assertEquals(listOf(Decision.reject(DecisionReason.UNSAVED_NUMBER)), responses)
        assertEquals(listOf(FaultCode.HISTORY_WRITE_FAILED), faults.reported)
    }

    @Test
    fun allowedCallsAreNeverRecorded() = runTest {
        settings.state.value = settings.state.value.copy(historyEnabled = true, enabled = false)
        screenOnce()
        assertEquals(0, dao.rows.value.size)
    }

    @Test
    fun consecutiveCallsAreIndependent() = runTest {
        repeat(5) { assertEquals(1, screenOnce().size) }
        assertEquals(5, scheduler.scheduled)
        assertEquals(0, scheduler.pendingCount)
    }

    @Test
    fun simultaneousCallsEachGetTheirOwnSingleResponse() = runTest {
        settings.readDelayMillis = 100
        val target = coordinator()
        val results = (1..8).map { index ->
            async { screenOnce(unsaved.copy(number = "+52551234567$index"), target) }
        }.awaitAll()
        results.forEach { assertEquals(1, it.size) }
    }

    @Test
    fun secondAttemptKeepsOnlyAnInMemoryFingerprint() = runTest {
        settings.state.value = settings.state.value.copy(optional = OptionalRules(secondAttemptEnabled = true))
        assertEquals(CallAction.REJECT, screenOnce().single().action)
        assertEquals(1, attempts.size())
        clock.advanceMinutes(2)
        assertEquals(DecisionReason.SECOND_ATTEMPT, screenOnce().single().reason)
        assertEquals(0, attempts.size())
        // Una tercera llamada vuelve a empezar: se rechaza.
        assertEquals(CallAction.REJECT, screenOnce().single().action)
    }

    @Test
    fun secondAttemptMemoryIsNotUsedWhenTheFeatureIsOff() = runTest {
        screenOnce()
        assertEquals(0, attempts.size())
    }

    @Test
    fun noFaultIsRecordedOnTheHappyPath() = runTest {
        screenOnce()
        assertNull(faults.last())
    }

    // --- OP-05: borrar el rechazo del registro de Android ---

    private fun enableCallLogCleanup() {
        settings.state.value = SettingsMutations.enableCallLogCleanup(settings.state.value, clock.nowMillis())
    }

    @Test
    fun callLogCleanupRunsOnlyAfterTheRejectionIsSentAndRecorded() = runTest {
        enableCallLogCleanup()
        val events = Collections.synchronizedList(mutableListOf<String>())
        val target = coordinator(cleanup = { events += "borrado con ${dao.count()} en historial" })
        val gate = ResponseGate { events += "respuesta ${it.action}" }
        target.screen(unsaved, gate, target.armDeadline(gate))
        assertEquals(listOf("respuesta REJECT", "borrado con 1 en historial"), events)
    }

    @Test
    fun callLogCleanupIsSkippedWhenOffAndForAllowedCalls() = runTest {
        var runs = 0
        val counting = RejectionCleanup { runs++ }
        screenOnce(target = coordinator(cleanup = counting)) // apagada
        assertEquals(0, runs)
        enableCallLogCleanup()
        settings.state.value = SettingsMutations.pause(settings.state.value, clock.nowMillis() + 15 * 60_000L)
        assertEquals(CallAction.ALLOW, screenOnce(target = coordinator(cleanup = counting)).single().action)
        assertEquals(0, runs)
        settings.state.value = SettingsMutations.resume(settings.state.value)
        assertEquals(CallAction.REJECT, screenOnce(target = coordinator(cleanup = counting)).single().action)
        assertEquals(1, runs)
    }

    @Test
    fun callLogCleanupFailureNeverChangesTheDecisionOrRaisesAFault() = runTest {
        enableCallLogCleanup()
        val responses = screenOnce(target = coordinator(cleanup = { throw IllegalStateException("proveedor") }))
        assertEquals(listOf(Decision.reject(DecisionReason.UNSAVED_NUMBER)), responses)
        assertTrue(faults.reported.isEmpty())
        assertEquals(1, dao.count())
    }
}
