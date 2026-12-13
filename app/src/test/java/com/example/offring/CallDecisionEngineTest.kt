package com.example.offring

import com.example.offring.domain.AreaCodeEffect
import com.example.offring.domain.AreaCodeRule
import com.example.offring.domain.CallAction
import com.example.offring.domain.CallDecisionEngine
import com.example.offring.domain.CallDirection
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.IncomingCall
import com.example.offring.domain.NumberException
import com.example.offring.domain.OptionalRules
import com.example.offring.domain.PauseRules
import com.example.offring.domain.Presentation
import com.example.offring.domain.ScheduleRule
import com.example.offring.domain.SettingsMutations
import com.example.offring.fakes.FakeClock
import com.example.offring.fakes.millisAt
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallDecisionEngineTest {
    private val clock = FakeClock()
    private val engine = CallDecisionEngine(clock)
    private val active = FilterSettings(welcomed = true, confirmed = true, enabled = true)
    private val unsaved = IncomingCall(CallDirection.INCOMING, "tel", "+525512345678", Presentation.ALLOWED)

    private fun decide(settings: FilterSettings, call: IncomingCall = unsaved) = engine.decide(call, settings)

    // --- Estados de configuración (RF-03, RN-02) ---

    @Test
    fun unconfiguredAllows() {
        assertEquals(DecisionReason.NOT_CONFIGURED, decide(FilterSettings()).reason)
        assertEquals(CallAction.ALLOW, decide(FilterSettings()).action)
    }

    @Test
    fun roleGrantedButNotConfirmedAllows() {
        // La autorización de Android no basta: hasta confirmar, las llamadas pasan.
        val decision = decide(FilterSettings(welcomed = true, confirmed = false, enabled = false))
        assertEquals(CallAction.ALLOW, decision.action)
        assertEquals(DecisionReason.NOT_CONFIGURED, decision.reason)
    }

    @Test
    fun disabledAllows() {
        val decision = decide(SettingsMutations.deactivate(active))
        assertEquals(DecisionReason.FILTER_OFF, decision.reason)
    }

    @Test
    fun activeRejectsUnsavedVisibleNumber() {
        val decision = decide(active)
        assertEquals(CallAction.REJECT, decision.action)
        assertEquals(DecisionReason.UNSAVED_NUMBER, decision.reason)
    }

    @Test
    fun activeRejectsAgainWhenTheSameNumberCallsBack() {
        repeat(3) { assertEquals(CallAction.REJECT, decide(active).action) }
    }

    // --- Pausa (RF-05) ---

    @Test
    fun pausedAllows() {
        val paused = SettingsMutations.pause(active, PauseRules.pauseEnd(clock.now, 15))
        assertEquals(DecisionReason.PAUSED, decide(paused).reason)
    }

    @Test
    fun pauseAppliesUntilTheExactExpiryInstant() {
        val end = PauseRules.pauseEnd(clock.now, 30)
        val paused = SettingsMutations.pause(active, end)
        clock.now = end - 1
        assertEquals(CallAction.ALLOW, decide(paused).action)
        clock.now = end
        assertEquals(CallAction.REJECT, decide(paused).action)
        clock.now = end + 1
        assertEquals(CallAction.REJECT, decide(paused).action)
    }

    @Test
    fun pauseCrossingMidnightKeepsWorkingAfterTheDateChanges() {
        clock.now = millisAt("2026-12-12T23:50:00")
        val end = PauseRules.pauseEnd(clock.now, 30)
        assertEquals(millisAt("2026-12-13T00:20:00"), end)
        val paused = SettingsMutations.pause(active, end)
        clock.now = millisAt("2026-12-13T00:19:59")
        assertEquals(DecisionReason.PAUSED, decide(paused).reason)
        clock.now = millisAt("2026-12-13T00:20:00")
        assertEquals(DecisionReason.UNSAVED_NUMBER, decide(paused).reason)
    }

    @Test
    fun manualResumeEndsThePauseImmediately() {
        val paused = SettingsMutations.pause(active, PauseRules.pauseEnd(clock.now, 60))
        assertEquals(CallAction.REJECT, decide(SettingsMutations.resume(paused)).action)
    }

    @Test
    fun clockMovedBackDoesNotStretchThePauseBeyondSixtyMinutes() {
        val paused = SettingsMutations.pause(active, PauseRules.pauseEnd(clock.now, 15))
        clock.now -= 2 * 60 * 60_000L
        assertEquals(CallAction.REJECT, decide(paused).action)
    }

    @Test
    fun pauseOnlyAcceptsFifteenThirtyOrSixtyMinutes() {
        PauseRules.OPTIONS_MINUTES.forEach { PauseRules.pauseEnd(clock.now, it) }
        val failure = runCatching { PauseRules.pauseEnd(clock.now, 45) }
        assertTrue(failure.isFailure)
    }

    @Test
    fun pausingRequiresAnActiveFilter() {
        assertEquals(0L, SettingsMutations.pause(FilterSettings(), clock.now + 1).pauseUntilMillis)
    }

    // --- Exclusiones y datos inesperados (RF-04, RF-07) ---

    @Test
    fun outgoingAndUnknownDirectionsAreNeverRejected() {
        assertEquals(DecisionReason.NOT_INCOMING, decide(active, unsaved.copy(direction = CallDirection.OUTGOING)).reason)
        assertEquals(DecisionReason.NOT_INCOMING, decide(active, unsaved.copy(direction = CallDirection.UNKNOWN)).reason)
    }

    @Test
    fun hiddenPresentationsAreLeftToTheSystem() {
        listOf(Presentation.RESTRICTED, Presentation.UNKNOWN, Presentation.PAYPHONE, Presentation.UNAVAILABLE).forEach {
            assertEquals(DecisionReason.NOT_ELIGIBLE, decide(active, unsaved.copy(presentation = it)).reason)
        }
    }

    @Test
    fun missingPresentationDoesNotPreventFiltering() {
        // getHandlePresentation no está garantizado en onScreenCall: no se exige.
        assertEquals(CallAction.REJECT, decide(active, unsaved.copy(presentation = Presentation.NOT_REPORTED)).action)
    }

    @Test
    fun invalidOrUnexpectedHandlesAreAllowed() {
        listOf(null, "", "   ", "*86", "#31#5512345678", "55-12;34", "abc5512345678", "12345", "1234567890123456", "+52+5512345678")
            .forEach { number -> assertEquals(number.toString(), CallAction.ALLOW, decide(active, unsaved.copy(number = number)).action) }
        assertEquals(DecisionReason.NOT_ELIGIBLE, decide(active, unsaved.copy(scheme = "sip")).reason)
        assertEquals(DecisionReason.NOT_ELIGIBLE, decide(active, unsaved.copy(scheme = null)).reason)
    }

    @Test
    fun preCheckNeedsNoSettingsForExcludedCalls() {
        assertEquals(DecisionReason.NOT_INCOMING, engine.preCheck(unsaved.copy(direction = CallDirection.OUTGOING))?.reason)
        assertNull(engine.preCheck(unsaved))
    }

    // --- Funciones opcionales y precedencia (OP-01 a OP-03) ---

    private fun withOptional(optional: OptionalRules) = active.copy(optional = optional)

    @Test
    fun optionalFeaturesAreOffByDefault() {
        val defaults = OptionalRules()
        assertFalse(defaults.exceptionsEnabled)
        assertFalse(defaults.rulesEnabled)
        assertFalse(defaults.secondAttemptEnabled)
        assertFalse(defaults.tileEnabled)
    }

    @Test
    fun exceptionMatchesTheFullNumberInAnyMexicanFormat() {
        val settings = withOptional(OptionalRules(exceptionsEnabled = true, exceptions = listOf(NumberException("e", "+525512345678", null))))
        listOf("5512345678", "+52 55 1234 5678", "525512345678", "+5215512345678", "0445512345678").forEach {
            assertEquals(it, DecisionReason.EXCEPTION, decide(settings, unsaved.copy(number = it)).reason)
        }
    }

    @Test
    fun exceptionNeverMatchesBySuffix() {
        val settings = withOptional(OptionalRules(exceptionsEnabled = true, exceptions = listOf(NumberException("e", "+525512345678", null))))
        assertEquals(CallAction.REJECT, decide(settings, unsaved.copy(number = "+523312345678")).action)
        assertEquals(CallAction.REJECT, decide(settings, unsaved.copy(number = "12345678")).action)
    }

    @Test
    fun expiredOrDisabledExceptionsDoNotApply() {
        val expired = NumberException("e", "+525512345678", clock.now - 1)
        assertEquals(CallAction.REJECT, decide(withOptional(OptionalRules(exceptionsEnabled = true, exceptions = listOf(expired)))).action)
        val valid = NumberException("e", "+525512345678", null)
        assertEquals(CallAction.REJECT, decide(withOptional(OptionalRules(exceptionsEnabled = false, exceptions = listOf(valid)))).action)
    }

    @Test
    fun pauseAndDisabledTakePrecedenceOverEverything() {
        val optional = OptionalRules(rulesEnabled = true, areaCodes = listOf(AreaCodeRule("a", "55", AreaCodeEffect.REJECT)))
        val paused = SettingsMutations.pause(withOptional(optional), PauseRules.pauseEnd(clock.now, 15))
        assertEquals(DecisionReason.PAUSED, decide(paused).reason)
        assertEquals(DecisionReason.FILTER_OFF, decide(SettingsMutations.deactivate(withOptional(optional))).reason)
    }

    @Test
    fun exceptionWinsOverRejectingAreaCode() {
        val settings = withOptional(
            OptionalRules(
                exceptionsEnabled = true,
                exceptions = listOf(NumberException("e", "+525512345678", null)),
                rulesEnabled = true,
                areaCodes = listOf(AreaCodeRule("a", "55", AreaCodeEffect.REJECT)),
            ),
        )
        assertEquals(DecisionReason.EXCEPTION, decide(settings).reason)
    }

    @Test
    fun rejectingAreaCodeWinsOverAllowingAreaCodeAndSchedule() {
        val allDays = DayOfWeek.entries.toSet()
        val settings = withOptional(
            OptionalRules(
                rulesEnabled = true,
                areaCodes = listOf(AreaCodeRule("a1", "55", AreaCodeEffect.ALLOW), AreaCodeRule("a2", "55", AreaCodeEffect.REJECT)),
                schedules = listOf(ScheduleRule("s", allDays, 0, 23 * 60 + 59)),
            ),
        )
        assertEquals(DecisionReason.AREA_CODE_BLOCKED, decide(settings).reason)
    }

    @Test
    fun allowingAreaCodeLetsTheCallThrough() {
        val settings = withOptional(OptionalRules(rulesEnabled = true, areaCodes = listOf(AreaCodeRule("a", "33", AreaCodeEffect.ALLOW))))
        assertEquals(DecisionReason.AREA_CODE_ALLOWED, decide(settings, unsaved.copy(number = "3312345678")).reason)
        assertEquals(CallAction.REJECT, decide(settings).action)
    }

    @Test
    fun threeDigitAreaCodesMatchOnlyTheirPrefix() {
        val settings = withOptional(OptionalRules(rulesEnabled = true, areaCodes = listOf(AreaCodeRule("a", "999", AreaCodeEffect.ALLOW))))
        assertEquals(DecisionReason.AREA_CODE_ALLOWED, decide(settings, unsaved.copy(number = "9991234567")).reason)
        assertEquals(CallAction.REJECT, decide(settings, unsaved.copy(number = "9981234567")).action)
    }

    @Test
    fun scheduleCrossingMidnightIsActiveOnTheStartDayAndTheNextMorning() {
        // Sábado 22:00 a 07:00.
        val rule = ScheduleRule("s", setOf(DayOfWeek.SATURDAY), 22 * 60, 7 * 60)
        val settings = withOptional(OptionalRules(rulesEnabled = true, schedules = listOf(rule)))
        clock.now = millisAt("2026-12-12T23:30:00") // sábado
        assertEquals(DecisionReason.SCHEDULE_ALLOWED, decide(settings).reason)
        clock.now = millisAt("2026-12-13T06:59:00") // domingo temprano, parte del sábado
        assertEquals(DecisionReason.SCHEDULE_ALLOWED, decide(settings).reason)
        clock.now = millisAt("2026-12-13T07:00:00")
        assertEquals(CallAction.REJECT, decide(settings).action)
        clock.now = millisAt("2026-12-13T23:30:00") // domingo noche: no elegido
        assertEquals(CallAction.REJECT, decide(settings).action)
        clock.now = millisAt("2026-12-12T21:59:00")
        assertEquals(CallAction.REJECT, decide(settings).action)
    }

    @Test
    fun disabledRulesAreIgnored() {
        val settings = withOptional(OptionalRules(rulesEnabled = false, areaCodes = listOf(AreaCodeRule("a", "55", AreaCodeEffect.ALLOW))))
        assertEquals(CallAction.REJECT, decide(settings).action)
    }

    @Test
    fun secondAttemptAllowsOnlyWithinThreeMinutes() {
        val settings = withOptional(OptionalRules(secondAttemptEnabled = true))
        val first = clock.now
        assertEquals(CallAction.REJECT, engine.decide(unsaved, settings) { null }.action)
        clock.now = first + CallDecisionEngine.SECOND_ATTEMPT_WINDOW_MS - 1
        assertEquals(DecisionReason.SECOND_ATTEMPT, engine.decide(unsaved, settings) { first }.reason)
        clock.now = first + CallDecisionEngine.SECOND_ATTEMPT_WINDOW_MS
        assertEquals(CallAction.REJECT, engine.decide(unsaved, settings) { first }.action)
    }

    @Test
    fun secondAttemptIsIgnoredWhenDisabled() {
        assertEquals(CallAction.REJECT, engine.decide(unsaved, active) { clock.now - 1000 }.action)
    }

    @Test
    fun scheduleWinsOverSecondAttemptAndAreaCodeRejectWinsOverSecondAttempt() {
        val settings = withOptional(
            OptionalRules(
                rulesEnabled = true,
                areaCodes = listOf(AreaCodeRule("a", "55", AreaCodeEffect.REJECT)),
                secondAttemptEnabled = true,
            ),
        )
        assertEquals(DecisionReason.AREA_CODE_BLOCKED, engine.decide(unsaved, settings) { clock.now - 1000 }.reason)
    }

    @Test
    fun northAmericanPlanNormalizesTenDigitNumbers() {
        val settings = withOptional(
            OptionalRules(country = CountryPlan.NANP, exceptionsEnabled = true, exceptions = listOf(NumberException("e", "+12125550100", null))),
        )
        assertEquals(DecisionReason.EXCEPTION, decide(settings, unsaved.copy(number = "(212) 555-0100")).reason)
    }
}
