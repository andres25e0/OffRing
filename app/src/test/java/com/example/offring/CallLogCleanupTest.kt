package com.example.offring

import com.example.offring.domain.CallLogCleaner
import com.example.offring.domain.CallLogCleanupProblem
import com.example.offring.domain.CallLogCleanupStats
import com.example.offring.domain.CallLogQuery
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.SettingsMutations
import com.example.offring.fakes.FakeCallLogEraser
import com.example.offring.fakes.FakeSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** OP-05: borrar del registro de Android los rechazos de OffRing (opcional, apagada de fábrica). */
@OptIn(ExperimentalCoroutinesApi::class)
class CallLogCleanupTest {
    private val start = 1_765_540_800_000L
    private val base = FilterSettings(welcomed = true, confirmed = true, enabled = true)
    private val settings = FakeSettingsRepository(base)
    private val eraser = FakeCallLogEraser(granted = true)

    private fun cleaner(delays: List<Long> = listOf(100L, 200L, 300L)) = CallLogCleaner(eraser, { settings.snapshot() }, delays)

    private fun enable() {
        settings.state.value = SettingsMutations.enableCallLogCleanup(settings.state.value, start)
    }

    // --- Ajustes ---

    @Test
    fun offByDefault() {
        assertFalse(FilterSettings().callLogCleanup)
        assertEquals(0L, FilterSettings().callLogCleanupSinceMillis)
    }

    @Test
    fun enablingTurnsOnTheHistoryAndRecordsTheStart() {
        val on = SettingsMutations.enableCallLogCleanup(base, start)
        assertTrue(on.callLogCleanup)
        assertTrue(on.historyEnabled)
        assertEquals(base.historyEpoch + 1, on.historyEpoch)
        assertEquals(start, on.callLogCleanupSinceMillis)
    }

    @Test
    fun enablingWithTheHistoryAlreadyOnKeepsItsEpoch() {
        val withHistory = SettingsMutations.history(base, true)
        val on = SettingsMutations.enableCallLogCleanup(withHistory, start)
        assertEquals(withHistory.historyEpoch, on.historyEpoch)
        assertTrue(on.callLogCleanup)
    }

    @Test
    fun enablingAgainKeepsTheOriginalStart() {
        val first = SettingsMutations.enableCallLogCleanup(base, start)
        assertEquals(start, SettingsMutations.enableCallLogCleanup(first, start + 60_000).callLogCleanupSinceMillis)
    }

    @Test
    fun turningTheHistoryOffAlsoStopsErasing() {
        val off = SettingsMutations.history(SettingsMutations.enableCallLogCleanup(base, start), false)
        assertFalse(off.historyEnabled)
        assertFalse(off.callLogCleanup)
        assertEquals(0L, off.callLogCleanupSinceMillis)
        // Volver a activar solo el historial no reactiva el borrado.
        assertFalse(SettingsMutations.history(off, true).callLogCleanup)
    }

    @Test
    fun disablingKeepsTheHistoryAndAFreshStartIsUsedNextTime() {
        val off = SettingsMutations.disableCallLogCleanup(SettingsMutations.enableCallLogCleanup(base, start))
        assertTrue(off.historyEnabled)
        assertFalse(off.callLogCleanup)
        assertEquals(0L, off.callLogCleanupSinceMillis)
        // No se borran los rechazos de cuando estuvo apagada.
        assertEquals(start + 5_000, SettingsMutations.enableCallLogCleanup(off, start + 5_000).callLogCleanupSinceMillis)
    }

    @Test
    fun resetTurnsItOff() {
        val reset = SettingsMutations.reset(SettingsMutations.enableCallLogCleanup(base, start))
        assertFalse(reset.callLogCleanup)
        assertEquals(0L, reset.callLogCleanupSinceMillis)
    }

    // --- Criterio de borrado ---

    @Test
    fun selectionRequiresOurComponentTheScreeningReasonAndTheStart() {
        val (selection, args) = CallLogQuery.rejectedBy(listOf("pkg/pkg.Service", "pkg/.Service"), start)
        assertEquals("call_screening_component_name IN (?,?) AND block_reason = ? AND date >= ?", selection)
        assertArrayEquals(arrayOf("pkg/pkg.Service", "pkg/.Service", "1", start.toString()), args)
    }

    @Test(expected = IllegalArgumentException::class)
    fun selectionWithoutAStartIsRefused() {
        CallLogQuery.rejectedBy(listOf("pkg/pkg.Service"), 0L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun selectionWithoutAComponentIsRefused() {
        CallLogQuery.rejectedBy(emptyList(), start)
    }

    // --- Barrido ---

    @Test
    fun sweepDoesNothingWhileTheOptionIsOff() = runTest {
        val cleaner = cleaner()
        assertNull(cleaner.sweep())
        assertTrue(eraser.sinceCalls.isEmpty())
        assertEquals(CallLogCleanupStats(0, 0, null), cleaner.stats())
    }

    @Test
    fun sweepErasesFromTheActivationOnwards() = runTest {
        enable()
        eraser.pending = 3
        val cleaner = cleaner()
        assertEquals(3, cleaner.sweep())
        assertEquals(listOf(start), eraser.sinceCalls.toList())
        assertEquals(CallLogCleanupStats(1, 3, null), cleaner.stats())
        cleaner.clearStats()
        assertEquals(CallLogCleanupStats(0, 0, null), cleaner.stats())
    }

    @Test
    fun missingPermissionIsReportedWithoutTouchingTheProvider() = runTest {
        enable()
        eraser.granted = false
        val cleaner = cleaner()
        assertFalse(cleaner.permitted())
        assertNull(cleaner.sweep())
        assertTrue(eraser.sinceCalls.isEmpty())
        assertEquals(CallLogCleanupProblem.PERMISSION_MISSING, cleaner.stats().lastProblem)
    }

    @Test
    fun revokedPermissionAndProviderErrorsAreContained() = runTest {
        enable()
        val cleaner = cleaner()
        eraser.failure = SecurityException("permiso retirado")
        assertNull(cleaner.sweep())
        assertEquals(CallLogCleanupProblem.PERMISSION_MISSING, cleaner.stats().lastProblem)
        eraser.failure = IllegalStateException("proveedor no disponible")
        assertNull(cleaner.sweep())
        assertEquals(CallLogCleanupProblem.FAILED, cleaner.stats().lastProblem)
        eraser.failure = null
        assertEquals(0, cleaner.sweep())
        assertNull("un borrado correcto limpia el último problema", cleaner.stats().lastProblem)
    }

    @Test
    fun unreadableSettingsSkipTheSweep() = runTest {
        enable()
        settings.failReads = true
        assertNull(cleaner().sweep())
        assertTrue(eraser.sinceCalls.isEmpty())
    }

    @Test
    fun afterRejectionRetriesWhileAndroidWritesTheRow() = runTest {
        enable()
        val cleaner = cleaner(listOf(100L, 200L, 300L))
        val job = launch { cleaner.afterRejection() }
        runCurrent()
        assertTrue("nada antes del primer intervalo", eraser.sinceCalls.isEmpty())
        advanceTimeBy(101)
        assertEquals(1, eraser.sinceCalls.size)
        eraser.pending = 1 // Android escribe la fila un instante después de cortar
        advanceTimeBy(200)
        assertEquals(2, eraser.sinceCalls.size)
        advanceTimeBy(300)
        assertEquals(3, eraser.sinceCalls.size)
        job.join()
        assertEquals(CallLogCleanupStats(3, 1, null), cleaner.stats())
    }

    @Test
    fun afterRejectionStopsAsSoonAsTheOptionIsTurnedOff() = runTest {
        enable()
        val cleaner = cleaner(listOf(100L, 200L, 300L))
        val job = launch { cleaner.afterRejection() }
        advanceTimeBy(101)
        assertEquals(1, eraser.sinceCalls.size)
        settings.state.value = SettingsMutations.disableCallLogCleanup(settings.state.value)
        job.join()
        assertEquals(1, eraser.sinceCalls.size)
    }

    @Test
    fun afterRejectionStopsWhenThePermissionIsMissing() = runTest {
        enable()
        eraser.granted = false
        val cleaner = cleaner(listOf(100L, 200L, 300L))
        cleaner.afterRejection()
        assertEquals("un solo intento", 1, cleaner.stats().attempts)
    }

    @Test
    fun retriesAreFewAndEndBeforeAndroidFreezesACachedProcess() {
        assertTrue(CallLogCleaner.RETRY_DELAYS_MS.size <= 4)
        assertTrue(CallLogCleaner.RETRY_DELAYS_MS.sum() < 10_000)
    }
}
