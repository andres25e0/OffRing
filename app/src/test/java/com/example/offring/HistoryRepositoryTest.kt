package com.example.offring

import com.example.offring.data.RejectionEntity
import com.example.offring.data.RoomHistoryRepository
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.HistoryPolicy
import com.example.offring.domain.Rejection
import com.example.offring.domain.StatsSlots
import com.example.offring.fakes.FakeClock
import com.example.offring.fakes.FakeRejectionDao
import com.example.offring.fakes.FakeTotalsDao
import com.example.offring.fakes.FakeSettingsRepository
import com.example.offring.fakes.MEXICO_CITY
import com.example.offring.fakes.millisAt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryRepositoryTest {
    private val clock = FakeClock()
    private val enabled = FilterSettings(welcomed = true, confirmed = true, enabled = true, historyEnabled = true, historyEpoch = 1)
    private val settings = FakeSettingsRepository(enabled)
    private val dao = FakeRejectionDao()
    private val totals = FakeTotalsDao()
    private val repository = RoomHistoryRepository(settings, { dao }, clock, { totals })
    private val number = "+525512345678"

    @Test
    fun historyOffStoresNothing() = runTest {
        val off = enabled.copy(historyEnabled = false)
        settings.state.value = off
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, off)
        assertEquals(0, dao.count())
    }

    @Test
    fun recordsNumberDateAndReasonOnlyWhenConsentIsCurrent() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        val row = dao.rows.value.single()
        assertEquals(number, row.number)
        assertEquals(clock.now, row.timestampMillis)
        assertEquals("UNSAVED_NUMBER", row.reason)
    }

    @Test
    fun writeCapturedBeforeDeleteAllNeverReappears() = runTest {
        val captured = settings.snapshot()
        repository.deleteAll() // incrementa la época
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, captured)
        assertEquals(0, dao.count())
    }

    @Test
    fun deleteAllWaitsForAnInFlightWriteAndRemovesIt() = runTest {
        val hold = CompletableDeferred<Unit>()
        dao.holdInserts = hold
        val write = launch { repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled) }
        runCurrent()
        val delete = launch { repository.deleteAll() }
        runCurrent()
        hold.complete(Unit)
        advanceUntilIdle()
        write.join()
        delete.join()
        assertEquals(0, dao.count())
        // Y una escritura posterior con la instantánea vieja tampoco entra.
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        assertEquals(0, dao.count())
    }

    @Test
    fun turningHistoryOffInvalidatesPendingWritesAndCanKeepOrDelete() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.setEnabled(enabled = false, deletePrevious = false)
        assertEquals(1, dao.count())
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        assertEquals(1, dao.count())

        repository.setEnabled(enabled = true, deletePrevious = false)
        val current = settings.snapshot()
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, current)
        assertEquals(2, dao.count())
        repository.setEnabled(enabled = false, deletePrevious = true)
        assertEquals(0, dao.count())
        assertFalse(settings.snapshot().historyEnabled)
    }

    @Test
    fun eventsOlderThanThirtyDaysArePurgedOnReadAndInsert() = runTest {
        val old = clock.now - HistoryPolicy.RETENTION_MS - 1
        val edge = clock.now - HistoryPolicy.RETENTION_MS
        dao.rows.value = listOf(
            RejectionEntity(id = 100, number = number, timestampMillis = old, reason = "UNSAVED_NUMBER"),
            RejectionEntity(id = 101, number = number, timestampMillis = edge, reason = "UNSAVED_NUMBER"),
        )
        val visible = repository.observe().first()
        assertEquals(listOf(101L), visible.map { it.id })
        assertEquals(1, dao.count())

        dao.rows.value = dao.rows.value + RejectionEntity(id = 102, number = number, timestampMillis = old, reason = "UNSAVED_NUMBER")
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        assertTrue(dao.rows.value.none { it.id == 102 })
    }

    @Test
    fun listIsNewestFirstAndCountsToday() = runTest {
        val yesterday = millisAt("2026-12-11T23:59:00")
        val earlyToday = millisAt("2026-12-12T00:01:00")
        repository.record(number, yesterday, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.record(number, earlyToday, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.record(number, clock.now, DecisionReason.AREA_CODE_BLOCKED, enabled)
        val items = repository.observe().first()
        assertEquals(listOf(clock.now, earlyToday, yesterday), items.map { it.timestampMillis })
        assertEquals(DecisionReason.AREA_CODE_BLOCKED, items.first().reason)
        assertEquals(2, HistoryPolicy.countToday(items, clock.now, MEXICO_CITY))
    }

    @Test
    fun deleteOneRemovesOnlyThatRecord() = runTest {
        repository.record(number, clock.now - 1000, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        val first = dao.rows.value.first().id.toLong()
        repository.delete(first)
        assertEquals(1, dao.count())
        assertTrue(dao.rows.value.none { it.id.toLong() == first })
    }

    @Test
    fun resetDisablesTheFilterAndDeletesEverything() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.resetAll()
        assertEquals(0, dao.count())
        val after = settings.snapshot()
        assertFalse(after.enabled)
        assertFalse(after.historyEnabled)
        assertFalse(after.confirmed)
    }

    @Test
    fun unknownStoredReasonIsShownAsUnsavedNumber() = runTest {
        dao.rows.value = listOf(RejectionEntity(id = 1, number = number, timestampMillis = clock.now, reason = "VALOR_ANTIGUO"))
        assertEquals(DecisionReason.UNSAVED_NUMBER, repository.observe().first().single().reason)
    }

    @Test
    fun visibleOrderBreaksTiesById() {
        val items = listOf(
            Rejection(1, number, 10, DecisionReason.UNSAVED_NUMBER),
            Rejection(2, number, 10, DecisionReason.UNSAVED_NUMBER),
        )
        assertEquals(listOf(2L, 1L), HistoryPolicy.visible(items, 10).map { it.id })
    }

    // --- Totales sin número de las estadísticas (D-46) ---

    @Test
    fun eachStoredRejectionAddsToItsQuarterHourTotal() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.record("+525598765432", clock.now + 60_000, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.record(number, clock.now + StatsSlots.SLOT_MILLIS, DecisionReason.AREA_CODE_BLOCKED, enabled)
        assertEquals(mapOf(StatsSlots.of(clock.now) to 2, StatsSlots.of(clock.now + StatsSlots.SLOT_MILLIS) to 1), totals.rows.value)
        assertEquals(listOf(2, 1), repository.observeTotals().first().map { it.calls })
    }

    @Test
    fun withoutConsentNeitherRecordsNorTotalsAreStored() = runTest {
        val off = enabled.copy(historyEnabled = false)
        settings.state.value = off
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, off)
        val captured = enabled
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, captured)
        assertEquals(0, totals.total)
    }

    @Test
    fun thePurgeKeepsTotalsAfterThirtyDays() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        clock.now += HistoryPolicy.RETENTION_MS + 60_000
        repository.purgeExpired()
        assertEquals(0, dao.count())
        assertEquals(1, totals.total)
    }

    @Test
    fun deletingOneRecordSubtractsItFromTheTotals() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.record(number, clock.now + 1_000, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.delete(dao.rows.value.first().id.toLong())
        assertEquals(mapOf(StatsSlots.of(clock.now) to 1), totals.rows.value)
        repository.delete(dao.rows.value.single().id.toLong())
        assertTrue("Un total en cero se elimina", totals.rows.value.isEmpty())
        repository.delete(999)
        assertTrue(totals.rows.value.isEmpty())
    }

    @Test
    fun deleteAllResetAndTurningOffWithDeleteEraseTheTotals() = runTest {
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        repository.deleteAll()
        assertEquals(0, totals.total)

        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, settings.snapshot())
        repository.setEnabled(enabled = false, deletePrevious = false)
        assertEquals("Conservar lo anterior también conserva los totales", 1, totals.total)
        repository.setEnabled(enabled = false, deletePrevious = true)
        assertEquals(0, totals.total)

        repository.setEnabled(enabled = true, deletePrevious = false)
        repository.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, settings.snapshot())
        repository.resetAll()
        assertEquals(0, totals.total)
    }

    @Test
    fun recordAndTotalShareOneTransaction() = runTest {
        var transactions = 0
        val counted = RoomHistoryRepository(settings, { dao }, clock, { totals }) { block ->
            transactions++
            block()
        }
        counted.record(number, clock.now, DecisionReason.UNSAVED_NUMBER, enabled)
        assertEquals(1, transactions)
        assertEquals(1, dao.count())
        assertEquals(1, totals.total)
    }
}
