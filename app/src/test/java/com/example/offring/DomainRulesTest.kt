package com.example.offring

import com.example.offring.domain.AreaCodeEffect
import com.example.offring.domain.AreaCodeRule
import com.example.offring.domain.CallAction
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.DecisionMetrics
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.NumberException
import com.example.offring.domain.OptionalRulesCodec
import com.example.offring.domain.PauseRules
import com.example.offring.domain.PhoneNumbers
import com.example.offring.domain.ProtectionState
import com.example.offring.domain.ProtectionStatus
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.ScheduleRule
import com.example.offring.domain.SecondAttemptMemory
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.TileAction
import com.example.offring.domain.TilePolicy
import com.example.offring.domain.TimeText
import com.example.offring.fakes.MEXICO_CITY
import com.example.offring.fakes.millisAt
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test
    fun mexicanFormatsNormalizeToTheSameNumber() {
        listOf(
            "5512345678", "55 1234 5678", "(55) 1234-5678", "+52 55 1234 5678", "525512345678",
            "+52 1 55 1234 5678", "5215512345678", "0052 55 1234 5678", "0445512345678", "0455512345678", "015512345678",
        ).forEach { assertEquals(it, "+525512345678", PhoneNumbers.normalize(it, CountryPlan.MX)) }
    }

    @Test
    fun ambiguousNumbersAreNotNormalized() {
        listOf("12345678", "551234567", "55123456789", "+", "", "abc", "55*1234", "+52+5512345678").forEach {
            assertNull(it, PhoneNumbers.normalize(it, CountryPlan.MX))
        }
    }

    @Test
    fun foreignInternationalNumbersKeepTheirCountryCode() {
        assertEquals("+12125550100", PhoneNumbers.normalize("+1 212 555 0100", CountryPlan.MX))
        assertEquals("+12125550100", PhoneNumbers.normalize("2125550100", CountryPlan.NANP))
        assertEquals("+12125550100", PhoneNumbers.normalize("1 212 555 0100", CountryPlan.NANP))
    }

    @Test
    fun eligibilityAcceptsVisibleNumbersOnly() {
        assertTrue(PhoneNumbers.isEligibleHandle("+525512345678"))
        assertTrue(PhoneNumbers.isEligibleHandle("55 1234 5678"))
        assertFalse(PhoneNumbers.isEligibleHandle("*611"))
        assertFalse(PhoneNumbers.isEligibleHandle("911"))
        assertFalse(PhoneNumbers.isEligibleHandle("5512345678,123"))
        assertFalse(PhoneNumbers.isEligibleHandle(null))
    }

    @Test
    fun maskShowsOnlyTheLastTwoDigits() {
        val masked = PhoneNumbers.maskLastTwo("+525512345678")
        assertEquals("••• ••• ••78", masked)
        assertFalse(masked.contains("5512"))
    }

    @Test
    fun displayFormatIsReadable() {
        assertEquals("+52 55 1234 5678", PhoneNumbers.formatForDisplay("+525512345678"))
        assertEquals("+1 212 555 0100", PhoneNumbers.formatForDisplay("+12125550100"))
    }
}

class OptionalRulesCodecTest {
    @Test
    fun rulesRoundTrip() {
        val exception = NumberException("id1", "+525512345678", 1234L)
        val permanent = NumberException("id2", "+525512345679", null)
        val schedule = ScheduleRule("id3", setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), 22 * 60, 7 * 60)
        val area = AreaCodeRule("id4", "33", AreaCodeEffect.REJECT)
        assertEquals(exception, OptionalRulesCodec.decodeException(OptionalRulesCodec.encodeException(exception)))
        assertEquals(permanent, OptionalRulesCodec.decodeException(OptionalRulesCodec.encodeException(permanent)))
        assertEquals(schedule, OptionalRulesCodec.decodeSchedule(OptionalRulesCodec.encodeSchedule(schedule)))
        assertEquals(area, OptionalRulesCodec.decodeAreaCode(OptionalRulesCodec.encodeAreaCode(area)))
    }

    @Test
    fun corruptEntriesAreDropped() {
        listOf("", "x", "e1|id", "e1|id|5512|nope", "zz|a|b|c").forEach { assertNull(OptionalRulesCodec.decodeException(it)) }
        listOf("s1|id|9|0|60", "s1|id|1|0|0", "s1|id||0|60").forEach { assertNull(OptionalRulesCodec.decodeSchedule(it)) }
        listOf("a1|id|0|REJECT", "a1|id|33|MAYBE").forEach { assertNull(OptionalRulesCodec.decodeAreaCode(it)) }
    }

    @Test
    fun areaCodeValidationFollowsTheCountryPlan() {
        assertTrue(AreaCodeRule.isValidAreaCode("55", CountryPlan.MX))
        assertTrue(AreaCodeRule.isValidAreaCode("999", CountryPlan.MX))
        assertFalse(AreaCodeRule.isValidAreaCode("5", CountryPlan.MX))
        assertFalse(AreaCodeRule.isValidAreaCode("055", CountryPlan.MX))
        assertFalse(AreaCodeRule.isValidAreaCode("55", CountryPlan.NANP))
    }

    @Test
    fun expiredExceptionsArePurged() {
        val now = 10_000L
        val settings = FilterSettings().let {
            SettingsMutations.addException(it, NumberException("a", "+525512345678", now - 1))
        }.let { SettingsMutations.addException(it, NumberException("b", "+525512345679", null)) }
        assertEquals(listOf("b"), SettingsMutations.purgeExpiredExceptions(settings, now).optional.exceptions.map { it.id })
    }
}

class ProtectionStatusTest {
    private val now = millisAt("2026-12-12T10:00:00")
    private val active = FilterSettings(welcomed = true, confirmed = true, enabled = true)

    private fun derive(settings: FilterSettings?, role: RoleStatus, error: Boolean = false) =
        ProtectionStatus.derive(settings, error, role, now)

    @Test
    fun everyVisibleStateIsDerivedFromVerifiedData() {
        assertEquals(ProtectionState.CHECKING, derive(active, RoleStatus.CHECKING))
        assertEquals(ProtectionState.CHECKING, derive(null, RoleStatus.HELD))
        assertEquals(ProtectionState.UNCONFIGURED, derive(FilterSettings(), RoleStatus.NOT_HELD))
        assertEquals(ProtectionState.UNAUTHORIZED, derive(active, RoleStatus.NOT_HELD))
        assertEquals(ProtectionState.DISABLED, derive(SettingsMutations.deactivate(active), RoleStatus.HELD))
        assertEquals(ProtectionState.DISABLED, derive(FilterSettings(welcomed = true), RoleStatus.HELD))
        assertEquals(ProtectionState.PAUSED, derive(SettingsMutations.pause(active, now + 60_000), RoleStatus.HELD))
        assertEquals(ProtectionState.ACTIVE, derive(active, RoleStatus.HELD))
        assertEquals(ProtectionState.UNVERIFIED, derive(active, RoleStatus.ERROR))
        assertEquals(ProtectionState.UNVERIFIED, derive(null, RoleStatus.HELD, error = true))
        assertEquals(ProtectionState.UNSUPPORTED, derive(active, RoleStatus.UNAVAILABLE))
    }

    @Test
    fun expiredPauseShowsActiveAgain() {
        val paused = SettingsMutations.pause(active, now)
        assertEquals(ProtectionState.ACTIVE, derive(paused, RoleStatus.HELD))
    }

    @Test
    fun deadlineTextSaysTomorrowAfterMidnight() {
        val late = millisAt("2026-12-12T23:50:00")
        val end = PauseRules.pauseEnd(late, 15)
        assertEquals(TimeText.Deadline.Tomorrow("00:05"), TimeText.deadline(end, late, MEXICO_CITY))
        assertEquals(TimeText.Deadline.Today("10:30"), TimeText.deadline(PauseRules.pauseEnd(now, 30), now, MEXICO_CITY))
        assertTrue(TimeText.deadline(now + 3 * 24 * 3_600_000L, now, MEXICO_CITY) is TimeText.Deadline.Other)
    }

    @Test
    fun tileNeverActivatesWithoutConfirmationAndRole() {
        assertEquals(TileAction.DEACTIVATE, TilePolicy.actionFor(ProtectionState.ACTIVE, active, RoleStatus.HELD))
        assertEquals(TileAction.RESUME, TilePolicy.actionFor(ProtectionState.PAUSED, active, RoleStatus.HELD))
        val off = SettingsMutations.deactivate(active)
        assertEquals(TileAction.ACTIVATE, TilePolicy.actionFor(ProtectionState.DISABLED, off, RoleStatus.HELD))
        assertEquals(TileAction.OPEN_APP, TilePolicy.actionFor(ProtectionState.DISABLED, FilterSettings(welcomed = true), RoleStatus.HELD))
        assertEquals(TileAction.OPEN_APP, TilePolicy.actionFor(ProtectionState.UNAUTHORIZED, active, RoleStatus.NOT_HELD))
        assertEquals(TileAction.OPEN_APP, TilePolicy.actionFor(ProtectionState.UNCONFIGURED, FilterSettings(), RoleStatus.NOT_HELD))
    }

    @Test
    fun resetReturnsToFactoryStateAndInvalidatesPendingHistoryWrites() {
        val used = active.copy(historyEnabled = true, historyEpoch = 4, noticesEnabled = true)
        val reset = SettingsMutations.reset(used)
        assertFalse(reset.enabled)
        assertFalse(reset.confirmed)
        assertFalse(reset.historyEnabled)
        assertEquals(5, reset.historyEpoch)
    }
}

class SecondAttemptMemoryTest {
    @Test
    fun entriesExpireAfterThreeMinutesAndAreBounded() {
        val memory = SecondAttemptMemory(capacity = 2)
        memory.remember("+525512345678", 0)
        assertEquals(0L, memory.lastRejection("+525512345678", 1_000))
        assertNull(memory.lastRejection("+525512345678", 180_000))
        memory.remember("a", 0)
        memory.remember("b", 1)
        memory.remember("c", 2)
        assertEquals(2, memory.size())
        assertNull(memory.lastRejection("a", 3))
    }

    @Test
    fun clockGoingBackwardsDropsEntries() {
        val memory = SecondAttemptMemory()
        memory.remember("x", 10_000)
        assertNull(memory.lastRejection("x", 5_000))
    }

    @Test
    fun clearForgetsEverything() {
        val memory = SecondAttemptMemory()
        memory.remember("x", 0)
        memory.clear()
        assertEquals(0, memory.size())
    }
}

class DecisionMetricsTest {
    @Test
    fun firstInvocationInTheProcessIsCold() {
        val metrics = DecisionMetrics(keepSeries = true)
        assertTrue(metrics.markInvocation())
        assertFalse(metrics.markInvocation())
    }

    @Test
    fun summaryComputesP95OverTheLastHundred() {
        val metrics = DecisionMetrics(keepSeries = true)
        (1..120).forEach { metrics.record(it * 1_000_000L, coldProcess = it == 1, action = CallAction.REJECT) }
        val summary = metrics.summary()!!
        assertEquals(100, summary.count)
        assertEquals(120_000L, summary.maxMicros)
        assertEquals(115_000L, summary.p95Micros)
        assertEquals(100, summary.withinOneSecond)
    }

    @Test
    fun releaseBuildsKeepOnlyTheLastSample() {
        val metrics = DecisionMetrics(keepSeries = false)
        metrics.record(5_000_000L, coldProcess = true, action = CallAction.ALLOW)
        metrics.record(2_000_000L, coldProcess = false, action = CallAction.REJECT)
        val summary = metrics.summary()!!
        assertEquals(1, summary.count)
        assertEquals(2_000L, summary.last.micros)
        metrics.clear()
        assertNull(metrics.summary())
    }
}
