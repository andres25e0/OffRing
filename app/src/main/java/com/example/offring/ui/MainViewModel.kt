package com.example.offring.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.offring.AppContainer
import com.example.offring.data.HistoryRepository
import com.example.offring.data.SettingsRepository
import com.example.offring.domain.AppClock
import com.example.offring.domain.AreaCodeEffect
import com.example.offring.domain.AreaCodeRule
import com.example.offring.domain.Appearance
import com.example.offring.domain.CallLogCleaner
import com.example.offring.domain.CallLogCleanupStats
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.DecisionMetrics
import com.example.offring.domain.FaultCode
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.HistoryPolicy
import com.example.offring.domain.NumberException
import com.example.offring.domain.PauseRules
import com.example.offring.domain.PhoneNumbers
import com.example.offring.domain.ProtectionState
import com.example.offring.domain.ProtectionStatus
import com.example.offring.domain.Rejection
import com.example.offring.domain.RejectionSlot
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.ScheduleRule
import com.example.offring.domain.SecondAttemptMemory
import com.example.offring.domain.SettingsMutations
import com.example.offring.platform.DeviceInfoSource
import com.example.offring.platform.DeviceReport
import com.example.offring.platform.FaultStore
import com.example.offring.platform.RoleGateway
import com.example.offring.platform.StatusNotices
import com.example.offring.platform.TileComponent
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface HistoryUi {
    data object Loading : HistoryUi
    data object Error : HistoryUi
    /** Eventos retenidos (30 días) y totales sin número de las estadísticas (D-46). */
    data class Loaded(val items: List<Rejection>, val totals: List<RejectionSlot> = emptyList()) : HistoryUi
}

/** Mensajes breves que la interfaz muestra junto al control que los provocó (RV-10). */
enum class Feedback {
    SAVE_FAILED,
    ROLE_NOT_GRANTED,
    ROLE_SELECTOR_UNAVAILABLE,
    ACTIVATION_NEEDS_ROLE,
    NOTICES_DENIED,
    NOTICES_BLOCKED,
    DETAIL_NEEDS_UNLOCK,
    HISTORY_DELETED,
    RECORD_DELETED,
    RESET_DONE,
    EXCEPTION_INVALID,
    EXCEPTION_ADDED,
    AREA_CODE_INVALID,
    SCHEDULE_INVALID,
    RULE_ADDED,
    TILE_ADDED,
    TILE_NOT_ADDED,
    SETTINGS_UNAVAILABLE,
    CALL_LOG_ENABLED,
    CALL_LOG_DENIED,
    CALL_LOG_DISABLED,
}

enum class ExceptionValidity(val durationMillis: Long?) {
    ONE_HOUR(60 * 60_000L),
    ONE_DAY(24 * 60 * 60_000L),
    ONE_WEEK(7 * 24 * 60 * 60_000L),
    NO_EXPIRY(null),
}

data class UiState(
    val settings: FilterSettings? = null,
    val settingsError: Boolean = false,
    val role: RoleStatus = RoleStatus.CHECKING,
    val nowMillis: Long = 0L,
    val zone: ZoneId = ZoneId.systemDefault(),
    val history: HistoryUi = HistoryUi.Loading,
    val noticesPermitted: Boolean = false,
    val fault: FaultCode? = null,
    val feedback: Feedback? = null,
    val busy: Boolean = false,
    val roleRequestInFlight: Boolean = false,
    val device: DeviceReport? = null,
    val latency: DecisionMetrics.Summary? = null,
    /** OP-05: permiso de Android para borrar del registro (null = aún sin comprobar) y contadores del proceso. */
    val callLogPermitted: Boolean? = null,
    val callLogStats: CallLogCleanupStats? = null,
) {
    val loaded: Boolean get() = settings != null || settingsError
    val protection: ProtectionState get() = ProtectionStatus.derive(settings, settingsError, role, nowMillis)
    val historyItems: List<Rejection> get() = (history as? HistoryUi.Loaded)?.items.orEmpty()
    val historyTotals: List<RejectionSlot> get() = (history as? HistoryUi.Loaded)?.totals.orEmpty()
    val todayCount: Int get() = HistoryPolicy.countToday(historyItems, nowMillis, zone)
    val deviceCard: DeviceCard get() = DeviceGuidance.homeCard(protection, device, settings?.deviceTipsDismissed == true)
}

class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val history: HistoryRepository,
    private val role: RoleGateway,
    private val notices: StatusNotices,
    private val faults: FaultStore,
    private val attempts: SecondAttemptMemory,
    private val tile: TileComponent,
    private val deviceInfo: DeviceInfoSource,
    private val metrics: DecisionMetrics,
    private val callLog: CallLogCleaner,
    private val clock: AppClock,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val mutableState = MutableStateFlow(UiState(nowMillis = clock.nowMillis(), zone = clock.zone()))
    val state: StateFlow<UiState> = mutableState.asStateFlow()

    private var settingsJob: Job? = null
    private var historyJob: Job? = null
    private var refreshJob: Job? = null

    init {
        observeSettings()
        observeHistory()
    }

    private fun observeSettings() {
        settingsJob?.cancel()
        settingsJob = viewModelScope.launch {
            try {
                settingsRepository.settings.collect { settings ->
                    mutableState.update { it.copy(settings = settings, settingsError = false) }
                    syncPlatform()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(settingsError = true, feedback = Feedback.SETTINGS_UNAVAILABLE) }
            }
        }
    }

    private fun observeHistory() {
        historyJob?.cancel()
        mutableState.update { it.copy(history = HistoryUi.Loading) }
        historyJob = viewModelScope.launch {
            try {
                history.observe()
                    .combine(history.observeTotals()) { items, totals -> HistoryUi.Loaded(items, totals) }
                    .collect { loaded -> mutableState.update { it.copy(history = loaded) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(history = HistoryUi.Error) }
            }
        }
    }

    /** Al recuperar el foco: el rol se consulta antes de volver a mostrar cualquier estado (RV-02). */
    fun onResume() {
        refresh()
    }

    fun onPause() {
        refreshJob?.cancel()
        mutableState.update { it.copy(role = RoleStatus.CHECKING) }
    }

    fun refresh() {
        mutableState.update { it.copy(role = RoleStatus.CHECKING, nowMillis = clock.nowMillis(), zone = clock.zone()) }
        if (state.value.settingsError) observeSettings()
        if (state.value.history == HistoryUi.Error) observeHistory()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val checked = withContext(io) {
                Checked(
                    role = role.status(),
                    fault = faults.last(),
                    notices = runCatching { notices.permissionGranted() }.getOrDefault(false),
                    device = runCatching { deviceInfo.read() }.getOrNull(),
                    latency = metrics.summary(),
                    callLogPermitted = callLog.permitted(),
                )
            }
            mutableState.update {
                it.copy(
                    role = checked.role, fault = checked.fault, noticesPermitted = checked.notices,
                    device = checked.device, latency = checked.latency, nowMillis = clock.nowMillis(),
                    callLogPermitted = checked.callLogPermitted,
                )
            }
            syncPlatform()
            purgeExpired()
            sweepCallLog()
        }
    }

    private data class Checked(
        val role: RoleStatus,
        val fault: FaultCode?,
        val notices: Boolean,
        val device: DeviceReport?,
        val latency: DecisionMetrics.Summary?,
        val callLogPermitted: Boolean,
    )

    /** Avanza el reloj de la interfaz (cada minuto mientras está visible) para pausas y «hoy». */
    fun tick() {
        mutableState.update { it.copy(nowMillis = clock.nowMillis(), zone = clock.zone()) }
        syncPlatform()
    }

    private fun purgeExpired() {
        viewModelScope.launch {
            runCatching {
                withContext(io) {
                    history.purgeExpired()
                    val now = clock.nowMillis()
                    val current = state.value.settings
                    if (current != null && current.optional.exceptions.any { !it.isValidAt(now) }) {
                        settingsRepository.update { SettingsMutations.purgeExpiredExceptions(it, now) }
                    }
                }
            }
        }
    }

    /** Aviso y botón rápido siguen al estado verificado; nunca a un estado sin comprobar. */
    private fun syncPlatform() {
        val current = state.value
        val settings = current.settings ?: return
        runCatching { tile.setEnabled(settings.optional.tileEnabled) }
        if (current.role == RoleStatus.CHECKING) return
        runCatching { notices.update(settings, current.role, current.nowMillis) }
        runCatching { tile.requestRefresh() }
    }

    fun consumeFeedback() = mutableState.update { it.copy(feedback = null) }

    private fun feedback(value: Feedback?) = mutableState.update { it.copy(feedback = value) }

    private fun mutate(success: Feedback? = null, after: (() -> Unit)? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            mutableState.update { it.copy(busy = true, feedback = null) }
            try {
                withTimeout(MUTATION_TIMEOUT_MS) { withContext(io) { block() } }
                if (success != null) feedback(success)
                after?.invoke()
            } catch (_: TimeoutCancellationException) {
                feedback(Feedback.SAVE_FAILED)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback(Feedback.SAVE_FAILED)
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    // --- Bienvenida y autorización ---

    fun markWelcomed() = mutate { settingsRepository.update(SettingsMutations::markWelcomed) }

    /** Se llama justo antes de abrir el diálogo oficial; impide abrirlo dos veces seguidas. */
    fun beginRoleRequest(): Boolean {
        if (state.value.roleRequestInFlight) return false
        mutableState.update { it.copy(roleRequestInFlight = true, feedback = null) }
        return true
    }

    fun onRoleSelectorUnavailable() {
        mutableState.update { it.copy(roleRequestInFlight = false, feedback = Feedback.ROLE_SELECTOR_UNAVAILABLE) }
        refresh()
    }

    /** El resultado del diálogo no se da por bueno: se vuelve a consultar isRoleHeld. */
    fun onRoleRequestResult(@Suppress("UNUSED_PARAMETER") resultOk: Boolean) {
        viewModelScope.launch {
            val status = withContext(io) { role.status() }
            mutableState.update {
                it.copy(
                    role = status,
                    roleRequestInFlight = false,
                    feedback = if (status == RoleStatus.HELD) null else Feedback.ROLE_NOT_GRANTED,
                )
            }
            syncPlatform()
        }
    }

    fun activate() {
        viewModelScope.launch {
            val status = withContext(io) { role.status() }
            mutableState.update { it.copy(role = status) }
            if (status != RoleStatus.HELD) {
                feedback(Feedback.ACTIVATION_NEEDS_ROLE)
                return@launch
            }
            mutate { settingsRepository.update(SettingsMutations::activate) }
        }
    }

    fun deactivate() = mutate { settingsRepository.update(SettingsMutations::deactivate) }

    fun pause(minutes: Int) {
        require(minutes in PauseRules.OPTIONS_MINUTES)
        viewModelScope.launch {
            val status = withContext(io) { role.status() }
            mutableState.update { it.copy(role = status) }
            if (status != RoleStatus.HELD) return@launch
            // El plazo empieza al confirmar, no al abrir la pantalla de pausa.
            mutate { settingsRepository.update { SettingsMutations.pause(it, PauseRules.pauseEnd(clock.nowMillis(), minutes)) } }
        }
    }

    /** «Reanudar ahora» elimina el plazo y vuelve a comprobar el rol (RV-16). */
    fun resume() = mutate(after = ::refresh) { settingsRepository.update(SettingsMutations::resume) }

    // --- Apariencia y avisos ---

    fun setAppearance(value: Appearance) = mutate { settingsRepository.update { SettingsMutations.appearance(it, value) } }

    /** D-44: «Ya los revisé» en la tarjeta de Inicio. Restablecer la vuelve a mostrar. */
    fun dismissDeviceTips() = mutate { settingsRepository.update(SettingsMutations::deviceTipsDismissed) }

    fun setNotices(enabled: Boolean) {
        if (enabled && !notices.permissionGranted()) {
            mutableState.update { it.copy(noticesPermitted = false, feedback = Feedback.NOTICES_BLOCKED) }
            return
        }
        mutate { settingsRepository.update { SettingsMutations.notices(it, enabled) } }
    }

    fun onNoticePermissionResult(granted: Boolean) {
        val permitted = notices.permissionGranted()
        mutableState.update { it.copy(noticesPermitted = permitted) }
        if (granted && permitted) {
            mutate { settingsRepository.update { SettingsMutations.notices(it, true) } }
        } else {
            feedback(if (granted) Feedback.NOTICES_BLOCKED else Feedback.NOTICES_DENIED)
        }
    }

    // --- Historial ---

    fun enableHistory() = mutate { history.setEnabled(enabled = true, deletePrevious = false) }

    fun disableHistory(deletePrevious: Boolean) = mutate(if (deletePrevious) Feedback.HISTORY_DELETED else null) {
        history.setEnabled(enabled = false, deletePrevious = deletePrevious)
    }

    fun deleteRecord(id: Long) = mutate(Feedback.RECORD_DELETED) { history.delete(id) }

    fun deleteAllHistory() = mutate(Feedback.HISTORY_DELETED) { history.deleteAll() }

    fun detailNeedsUnlock() = feedback(Feedback.DETAIL_NEEDS_UNLOCK)

    // --- OP-05: borrar los rechazos del registro de llamadas de Android ---

    /**
     * Se llama después del aviso de privacidad y solo con el permiso ya concedido; si falta, la
     * interfaz lo pide antes. Activa también el historial: OffRing queda como único registro.
     */
    fun enableCallLogCleanup() {
        viewModelScope.launch {
            val permitted = withContext(io) { callLog.permitted() }
            mutableState.update { it.copy(callLogPermitted = permitted) }
            if (!permitted) {
                feedback(Feedback.CALL_LOG_DENIED)
                return@launch
            }
            mutate(Feedback.CALL_LOG_ENABLED, after = ::sweepCallLog) {
                settingsRepository.update { SettingsMutations.enableCallLogCleanup(it, clock.nowMillis()) }
            }
        }
    }

    /** Resultado del diálogo de permisos de Android. Si no se concede, la opción no se activa. */
    fun onCallLogPermissionResult(granted: Boolean) {
        if (granted) {
            enableCallLogCleanup()
        } else {
            mutableState.update { it.copy(callLogPermitted = callLog.permitted(), feedback = Feedback.CALL_LOG_DENIED) }
        }
    }

    fun disableCallLogCleanup() = mutate(Feedback.CALL_LOG_DISABLED) {
        settingsRepository.update(SettingsMutations::disableCallLogCleanup)
    }

    /** Borra lo que haya quedado pendiente, por ejemplo si Android congeló el proceso tras un rechazo. */
    private fun sweepCallLog() {
        viewModelScope.launch {
            withContext(io) { runCatching { callLog.sweep() } }
            mutableState.update { it.copy(callLogStats = callLog.stats()) }
        }
    }

    // --- Restablecimiento y diagnóstico ---

    fun reset() = mutate(Feedback.RESET_DONE) {
        history.resetAll()
        attempts.clear()
        faults.clear()
        metrics.clear()
        callLog.clearStats()
        notices.cancel()
        tile.setEnabled(false)
    }

    fun clearFault() = mutate(after = ::refresh) { faults.clear() }

    // --- Funciones opcionales (OP-01 a OP-04) ---

    fun setCountry(plan: CountryPlan) = mutate { settingsRepository.update { SettingsMutations.country(it, plan) } }

    fun setExceptionsEnabled(enabled: Boolean) = mutate { settingsRepository.update { SettingsMutations.exceptionsEnabled(it, enabled) } }

    /** Devuelve true si el número se pudo normalizar y guardar. */
    fun addException(raw: String, validity: ExceptionValidity): Boolean {
        val plan = state.value.settings?.optional?.country ?: CountryPlan.MX
        val normalized = PhoneNumbers.normalize(raw, plan)
        if (normalized == null) {
            feedback(Feedback.EXCEPTION_INVALID)
            return false
        }
        val now = clock.nowMillis()
        val exception = NumberException(UUID.randomUUID().toString(), normalized, validity.durationMillis?.let { now + it })
        mutate(Feedback.EXCEPTION_ADDED) { settingsRepository.update { SettingsMutations.addException(it, exception) } }
        return true
    }

    fun removeException(id: String) = mutate { settingsRepository.update { SettingsMutations.removeException(it, id) } }

    fun clearExceptions() = mutate { settingsRepository.update(SettingsMutations::clearExceptions) }

    fun setRulesEnabled(enabled: Boolean) = mutate { settingsRepository.update { SettingsMutations.rulesEnabled(it, enabled) } }

    fun addSchedule(days: Set<DayOfWeek>, startMinute: Int, endMinute: Int): Boolean {
        val valid = days.isNotEmpty() && startMinute != endMinute &&
            startMinute in 0 until ScheduleRule.MINUTES_PER_DAY && endMinute in 0 until ScheduleRule.MINUTES_PER_DAY
        if (!valid) {
            feedback(Feedback.SCHEDULE_INVALID)
            return false
        }
        val rule = ScheduleRule(UUID.randomUUID().toString(), days, startMinute, endMinute)
        mutate(Feedback.RULE_ADDED) { settingsRepository.update { SettingsMutations.addSchedule(it, rule) } }
        return true
    }

    fun removeSchedule(id: String) = mutate { settingsRepository.update { SettingsMutations.removeSchedule(it, id) } }

    fun addAreaCode(code: String, effect: AreaCodeEffect): Boolean {
        val plan = state.value.settings?.optional?.country ?: CountryPlan.MX
        val trimmed = code.trim()
        if (!AreaCodeRule.isValidAreaCode(trimmed, plan)) {
            feedback(Feedback.AREA_CODE_INVALID)
            return false
        }
        val rule = AreaCodeRule(UUID.randomUUID().toString(), trimmed, effect)
        mutate(Feedback.RULE_ADDED) { settingsRepository.update { SettingsMutations.addAreaCode(it, rule) } }
        return true
    }

    fun removeAreaCode(id: String) = mutate { settingsRepository.update { SettingsMutations.removeAreaCode(it, id) } }

    /** Al apagar el segundo intento se borra de inmediato la memoria temporal. */
    fun setSecondAttempt(enabled: Boolean) = mutate {
        settingsRepository.update { SettingsMutations.secondAttempt(it, enabled) }
        if (!enabled) attempts.clear()
    }

    fun setTileEnabled(enabled: Boolean) = mutate {
        settingsRepository.update { SettingsMutations.tile(it, enabled) }
        tile.setEnabled(enabled)
    }

    fun onTileAddResult(added: Boolean) = feedback(if (added) Feedback.TILE_ADDED else Feedback.TILE_NOT_ADDED)

    companion object {
        private const val MUTATION_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MainViewModel(
                    settingsRepository = container.settings,
                    history = container.history,
                    role = container.role,
                    notices = container.notices,
                    faults = container.faults,
                    attempts = container.attempts,
                    tile = container.tile,
                    deviceInfo = container.deviceInfo,
                    metrics = container.metrics,
                    callLog = container.callLog,
                    clock = container.clock,
                )
            }
        }
    }
}
