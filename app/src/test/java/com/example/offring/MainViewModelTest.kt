package com.example.offring

import com.example.offring.data.RoomHistoryRepository
import com.example.offring.domain.Appearance
import com.example.offring.domain.CallLogCleaner
import com.example.offring.domain.CallLogCleanupProblem
import com.example.offring.domain.DecisionMetrics
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FaultCode
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.PauseRules
import com.example.offring.domain.ProtectionState
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.SecondAttemptMemory
import com.example.offring.domain.SettingsMutations
import com.example.offring.fakes.FakeCallLogEraser
import com.example.offring.fakes.FakeClock
import com.example.offring.fakes.FakeDeviceInfo
import com.example.offring.fakes.sampleDevice
import com.example.offring.platform.DeviceFamily
import com.example.offring.platform.DeviceReport
import com.example.offring.ui.DeviceCard
import com.example.offring.fakes.FakeFaultStore
import com.example.offring.fakes.FakeNotices
import com.example.offring.fakes.FakeRejectionDao
import com.example.offring.fakes.FakeTotalsDao
import com.example.offring.fakes.FakeRoleGateway
import com.example.offring.fakes.FakeSettingsRepository
import com.example.offring.fakes.FakeTile
import com.example.offring.ui.ExceptionValidity
import com.example.offring.ui.Feedback
import com.example.offring.ui.HistoryUi
import com.example.offring.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock()
    private val settings = FakeSettingsRepository(FilterSettings(welcomed = true))
    private val dao = FakeRejectionDao()
    private val totals = FakeTotalsDao()
    private val role = FakeRoleGateway(RoleStatus.NOT_HELD)
    private val notices = FakeNotices()
    private val faults = FakeFaultStore()
    private val tile = FakeTile()
    private val attempts = SecondAttemptMemory()
    private val metrics = DecisionMetrics(keepSeries = true)
    private val callLogEraser = FakeCallLogEraser()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(device: DeviceReport = sampleDevice()): MainViewModel {
        val vm = MainViewModel(
            settingsRepository = settings,
            history = RoomHistoryRepository(settings, { dao }, clock, { totals }),
            role = role,
            notices = notices,
            faults = faults,
            attempts = attempts,
            tile = tile,
            deviceInfo = FakeDeviceInfo(device),
            metrics = metrics,
            callLog = CallLogCleaner(callLogEraser, { settings.snapshot() }, retryDelaysMillis = listOf(0L)),
            clock = clock,
            io = dispatcher,
        )
        vm.onResume()
        advanceUntilIdle()
        return vm
    }

    @Test
    fun stateIsNotShownUntilTheRoleIsVerified() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onPause()
        assertEquals(ProtectionState.CHECKING, vm.state.value.protection)
        vm.onResume()
        advanceUntilIdle()
        assertEquals(ProtectionState.UNCONFIGURED, vm.state.value.protection)
    }

    @Test
    fun roleResultIsRecheckedEvenWhenTheDialogSaysOk() = runTest(dispatcher) {
        val vm = viewModel()
        assertTrue(vm.beginRoleRequest())
        assertFalse("no se abre dos veces", vm.beginRoleRequest())
        vm.onRoleRequestResult(resultOk = true) // pero Android no asignó el rol
        advanceUntilIdle()
        assertEquals(RoleStatus.NOT_HELD, vm.state.value.role)
        assertEquals(Feedback.ROLE_NOT_GRANTED, vm.state.value.feedback)
        assertFalse(vm.state.value.roleRequestInFlight)
    }

    @Test
    fun cancelledSelectorLeavesTheFilterInactive() = runTest(dispatcher) {
        val vm = viewModel()
        vm.beginRoleRequest()
        vm.onRoleRequestResult(resultOk = false)
        advanceUntilIdle()
        assertFalse(settings.state.value.enabled)
        assertEquals(Feedback.ROLE_NOT_GRANTED, vm.state.value.feedback)
    }

    @Test
    fun grantedRoleStillNeedsExplicitConfirmation() = runTest(dispatcher) {
        val vm = viewModel()
        role.current = RoleStatus.HELD
        vm.beginRoleRequest()
        vm.onRoleRequestResult(resultOk = true)
        advanceUntilIdle()
        assertNull(vm.state.value.feedback)
        assertFalse(settings.state.value.confirmed)
        assertEquals(ProtectionState.DISABLED, vm.state.value.protection)

        vm.activate()
        advanceUntilIdle()
        assertTrue(settings.state.value.confirmed && settings.state.value.enabled)
        assertEquals(ProtectionState.ACTIVE, vm.state.value.protection)
    }

    @Test
    fun activationIsRefusedWithoutTheRole() = runTest(dispatcher) {
        val vm = viewModel()
        vm.activate()
        advanceUntilIdle()
        assertFalse(settings.state.value.enabled)
        assertEquals(Feedback.ACTIVATION_NEEDS_ROLE, vm.state.value.feedback)
    }

    @Test
    fun lostRoleIsReportedAsMissingAuthorization() = runTest(dispatcher) {
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true)
        role.current = RoleStatus.HELD
        val vm = viewModel()
        assertEquals(ProtectionState.ACTIVE, vm.state.value.protection)
        role.current = RoleStatus.NOT_HELD
        vm.onResume()
        advanceUntilIdle()
        assertEquals(ProtectionState.UNAUTHORIZED, vm.state.value.protection)
    }

    @Test
    fun pauseStartsWhenConfirmedAndResumeClearsIt() = runTest(dispatcher) {
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true)
        role.current = RoleStatus.HELD
        val vm = viewModel()
        clock.advanceMinutes(3) // el usuario tardó en elegir
        vm.pause(30)
        advanceUntilIdle()
        assertEquals(PauseRules.pauseEnd(clock.now, 30), settings.state.value.pauseUntilMillis)
        assertEquals(ProtectionState.PAUSED, vm.state.value.protection)

        vm.resume()
        advanceUntilIdle()
        assertEquals(0L, settings.state.value.pauseUntilMillis)
        assertEquals(ProtectionState.ACTIVE, vm.state.value.protection)
    }

    @Test
    fun expiredPauseIsShownAsActiveOnTheNextTick() = runTest(dispatcher) {
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true)
        role.current = RoleStatus.HELD
        val vm = viewModel()
        vm.pause(15)
        advanceUntilIdle()
        clock.now = settings.state.value.pauseUntilMillis
        vm.tick()
        assertEquals(ProtectionState.ACTIVE, vm.state.value.protection)
    }

    @Test
    fun failedSaveIsReportedAndStateIsUnchanged() = runTest(dispatcher) {
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true)
        role.current = RoleStatus.HELD
        val vm = viewModel()
        settings.failWrites = true
        vm.deactivate()
        advanceUntilIdle()
        assertEquals(Feedback.SAVE_FAILED, vm.state.value.feedback)
        assertTrue(settings.state.value.enabled)
    }

    @Test
    fun noticesRequirePermission() = runTest(dispatcher) {
        notices.permitted = false
        val vm = viewModel()
        vm.setNotices(true)
        advanceUntilIdle()
        assertFalse(settings.state.value.noticesEnabled)
        assertEquals(Feedback.NOTICES_BLOCKED, vm.state.value.feedback)

        vm.onNoticePermissionResult(granted = false)
        assertEquals(Feedback.NOTICES_DENIED, vm.state.value.feedback)

        notices.permitted = true
        vm.onNoticePermissionResult(granted = true)
        advanceUntilIdle()
        assertTrue(settings.state.value.noticesEnabled)
    }

    @Test
    fun noticeFollowsOnlyVerifiedStates() = runTest(dispatcher) {
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true, noticesEnabled = true)
        role.current = RoleStatus.HELD
        val vm = viewModel()
        assertTrue(notices.updates.isNotEmpty())
        assertTrue(notices.updates.none { it.second == RoleStatus.CHECKING })
        vm.setAppearance(Appearance.DARK)
        advanceUntilIdle()
        assertEquals(Appearance.DARK, settings.state.value.appearance)
    }

    @Test
    fun historyCanBeEnabledDisabledAndDeleted() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(HistoryUi.Loaded(emptyList()), vm.state.value.history)
        vm.enableHistory()
        advanceUntilIdle()
        assertTrue(settings.state.value.historyEnabled)

        RoomHistoryRepository(settings, { dao }, clock, { totals })
            .record("+525512345678", clock.now, DecisionReason.UNSAVED_NUMBER, settings.state.value)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.historyItems.size)
        assertEquals(1, vm.state.value.todayCount)

        vm.deleteRecord(vm.state.value.historyItems.single().id)
        advanceUntilIdle()
        assertEquals(0, vm.state.value.historyItems.size)
        assertEquals(Feedback.RECORD_DELETED, vm.state.value.feedback)

        vm.disableHistory(deletePrevious = false)
        advanceUntilIdle()
        assertFalse(settings.state.value.historyEnabled)
    }

    @Test
    fun resetDeletesLocalDataAndDisables() = runTest(dispatcher) {
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true, historyEnabled = true, noticesEnabled = true)
        role.current = RoleStatus.HELD
        val vm = viewModel()
        attempts.remember("+525512345678", clock.now)
        faults.report(FaultCode.RESPONSE_TIMEOUT)
        vm.reset()
        advanceUntilIdle()
        assertFalse(settings.state.value.enabled)
        assertFalse(settings.state.value.confirmed)
        assertEquals(0, attempts.size())
        assertNull(faults.last())
        assertTrue(notices.cancels > 0)
        assertFalse(tile.tileEnabled)
        assertEquals(Feedback.RESET_DONE, vm.state.value.feedback)
    }

    @Test
    fun exceptionsAreValidatedAndNormalized() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(vm.addException("1234", ExceptionValidity.ONE_DAY))
        assertEquals(Feedback.EXCEPTION_INVALID, vm.state.value.feedback)
        assertTrue(vm.addException("55 1234 5678", ExceptionValidity.ONE_HOUR))
        advanceUntilIdle()
        val saved = settings.state.value.optional.exceptions.single()
        assertEquals("+525512345678", saved.number)
        assertEquals(clock.now + 60 * 60_000L, saved.expiresAtMillis)
    }

    @Test
    fun invalidRulesAreRejected() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(vm.addSchedule(emptySet(), 60, 120))
        assertEquals(Feedback.SCHEDULE_INVALID, vm.state.value.feedback)
        assertFalse(vm.addAreaCode("0", com.example.offring.domain.AreaCodeEffect.ALLOW))
        assertEquals(Feedback.AREA_CODE_INVALID, vm.state.value.feedback)
    }

    @Test
    fun disablingSecondAttemptClearsTheTemporaryMemory() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setSecondAttempt(true)
        advanceUntilIdle()
        attempts.remember("+525512345678", clock.now)
        vm.setSecondAttempt(false)
        advanceUntilIdle()
        assertEquals(0, attempts.size())
    }

    @Test
    fun faultCodeIsShownAndCanBeCleared() = runTest(dispatcher) {
        faults.report(FaultCode.HISTORY_WRITE_FAILED)
        val vm = viewModel()
        assertEquals(FaultCode.HISTORY_WRITE_FAILED, vm.state.value.fault)
        vm.clearFault()
        advanceUntilIdle()
        assertNull(vm.state.value.fault)
    }

    // --- OP-05: borrar los rechazos del registro de llamadas de Android ---

    @Test
    fun callLogCleanupStaysOffWithoutThePermission() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(settings.state.value.callLogCleanup)
        assertEquals(false, vm.state.value.callLogPermitted)
        vm.enableCallLogCleanup()
        advanceUntilIdle()
        assertEquals(Feedback.CALL_LOG_DENIED, vm.state.value.feedback)
        vm.onCallLogPermissionResult(granted = false)
        advanceUntilIdle()
        assertEquals(Feedback.CALL_LOG_DENIED, vm.state.value.feedback)
        assertFalse(settings.state.value.callLogCleanup)
        assertFalse(settings.state.value.historyEnabled)
        assertTrue(callLogEraser.sinceCalls.isEmpty())
    }

    @Test
    fun grantingThePermissionTurnsOnCleanupAndHistoryAndErasesAtOnce() = runTest(dispatcher) {
        val vm = viewModel()
        callLogEraser.granted = true // el usuario aceptó el diálogo de Android
        callLogEraser.pending = 2
        vm.onCallLogPermissionResult(granted = true)
        advanceUntilIdle()
        val saved = settings.state.value
        assertTrue(saved.callLogCleanup)
        assertTrue(saved.historyEnabled)
        assertEquals(clock.now, saved.callLogCleanupSinceMillis)
        assertEquals(Feedback.CALL_LOG_ENABLED, vm.state.value.feedback)
        assertEquals(true, vm.state.value.callLogPermitted)
        assertEquals(listOf(clock.now), callLogEraser.sinceCalls.toList())
        assertEquals(2, vm.state.value.callLogStats?.deleted)
    }

    @Test
    fun turningCleanupOffKeepsTheHistory() = runTest(dispatcher) {
        callLogEraser.granted = true
        val vm = viewModel()
        vm.enableCallLogCleanup()
        advanceUntilIdle()
        vm.disableCallLogCleanup()
        advanceUntilIdle()
        assertFalse(settings.state.value.callLogCleanup)
        assertTrue(settings.state.value.historyEnabled)
        assertEquals(Feedback.CALL_LOG_DISABLED, vm.state.value.feedback)
    }

    @Test
    fun turningTheHistoryOffAlsoStopsCleanup() = runTest(dispatcher) {
        callLogEraser.granted = true
        val vm = viewModel()
        vm.enableCallLogCleanup()
        advanceUntilIdle()
        vm.disableHistory(deletePrevious = false)
        advanceUntilIdle()
        assertFalse(settings.state.value.historyEnabled)
        assertFalse(settings.state.value.callLogCleanup)
    }

    @Test
    fun openingTheAppErasesWhatWasLeftPending() = runTest(dispatcher) {
        callLogEraser.granted = true
        settings.state.value = SettingsMutations.enableCallLogCleanup(settings.state.value, clock.now - 60_000L)
        callLogEraser.pending = 1 // un rechazo que quedó en el registro mientras Android congelaba el proceso
        val vm = viewModel()
        assertEquals(listOf(clock.now - 60_000L), callLogEraser.sinceCalls.toList())
        assertEquals(1, vm.state.value.callLogStats?.deleted)
    }

    @Test
    fun aRevokedPermissionIsShownWhileTheOptionStaysOn() = runTest(dispatcher) {
        settings.state.value = SettingsMutations.enableCallLogCleanup(settings.state.value, clock.now)
        callLogEraser.granted = false // permiso retirado en la ficha de la app
        val vm = viewModel()
        assertTrue(settings.state.value.callLogCleanup)
        assertEquals(false, vm.state.value.callLogPermitted)
        assertEquals(CallLogCleanupProblem.PERMISSION_MISSING, vm.state.value.callLogStats?.lastProblem)
    }

    @Test
    fun resetTurnsCleanupOffAndClearsItsCounters() = runTest(dispatcher) {
        callLogEraser.granted = true
        callLogEraser.pending = 1
        val vm = viewModel()
        vm.enableCallLogCleanup()
        advanceUntilIdle()
        vm.reset()
        advanceUntilIdle()
        assertFalse(settings.state.value.callLogCleanup)
        assertFalse(settings.state.value.historyEnabled)
    }

    @Test
    fun deviceTipsShowOnSamsungWhileActiveAndStayDismissedUntilReset() = runTest(dispatcher) {
        role.current = RoleStatus.HELD
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true)
        val vm = viewModel(sampleDevice(DeviceFamily.SAMSUNG))
        assertEquals(DeviceCard.RECOMMENDED, vm.state.value.deviceCard)

        vm.dismissDeviceTips()
        advanceUntilIdle()
        assertEquals(DeviceCard.NONE, vm.state.value.deviceCard)
        assertTrue(settings.snapshot().deviceTipsDismissed)

        vm.reset()
        advanceUntilIdle()
        assertFalse("restablecer vuelve a mostrar la recomendación", settings.snapshot().deviceTipsDismissed)
    }

    @Test
    fun restrictedXiaomiIsFlaggedEvenWithTheTipsDismissed() = runTest(dispatcher) {
        role.current = RoleStatus.HELD
        settings.state.value = FilterSettings(welcomed = true, confirmed = true, enabled = true, deviceTipsDismissed = true)
        val vm = viewModel(sampleDevice(DeviceFamily.XIAOMI).copy(backgroundRestricted = true))
        assertEquals(DeviceCard.RESTRICTED, vm.state.value.deviceCard)
    }
}
