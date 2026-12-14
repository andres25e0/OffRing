package com.example.offring

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.offring.data.RoomHistoryRepository
import com.example.offring.domain.CallLogCleaner
import com.example.offring.domain.DecisionMetrics
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.PauseRules
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.SecondAttemptMemory
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.StatsSlots
import com.example.offring.domain.TimeText
import com.example.offring.fakes.FakeCallLogEraser
import com.example.offring.fakes.FakeClock
import com.example.offring.fakes.FakeDeviceInfo
import com.example.offring.fakes.FakeFaultStore
import com.example.offring.fakes.FakeNotices
import com.example.offring.fakes.FakeRejectionDao
import com.example.offring.fakes.FakeTotalsDao
import com.example.offring.fakes.FakeRoleGateway
import com.example.offring.fakes.FakeSettingsRepository
import com.example.offring.fakes.FakeTile
import com.example.offring.fakes.millisAt
import com.example.offring.fakes.sampleDevice
import com.example.offring.platform.DeviceFamily
import com.example.offring.platform.DeviceReport
import com.example.offring.ui.MainViewModel
import com.example.offring.ui.OffRingApp
import com.example.offring.ui.PlatformActions
import com.example.offring.ui.theme.OffRingTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Doble de la plataforma: registra lo que la interfaz pide a Android sin abrir pantallas del sistema. */
class FakePlatformActions : PlatformActions {
    var roleRequests = 0
    var roleSelectorAvailable = true
    var locked = false
    var secureWindow = false
    var defaultAppsOpened = 0
    var permissionRequests = 0
    var callLogRequests = 0
    var appDetailsOpened = 0
    var autostartOpened = 0

    /** Simula el diálogo de permisos de Android; la prueba decide la respuesta. */
    var onCallLogRequest: () -> Unit = {}
    override fun requestRole(): Boolean {
        roleRequests++
        return roleSelectorAvailable
    }

    override fun notificationPermissionRequired() = false
    override fun requestNotificationPermission() {
        permissionRequests++
    }

    override fun requestCallLogPermission() {
        callLogRequests++
        onCallLogRequest()
    }

    override fun openAppDetails(): Boolean {
        appDetailsOpened++
        return true
    }

    override fun openAutostartSettings(): Boolean {
        autostartOpened++
        return true
    }

    override fun openDefaultApps(): Boolean {
        defaultAppsOpened++
        return true
    }

    override fun openNotificationSettings() = true
    override val canRequestAddTile = false
    override fun requestAddTile() = Unit
    override fun setSecure(secure: Boolean) {
        secureWindow = secure
    }

    override fun isDeviceLocked() = locked
}

/** Recorridos V01 a V07 con dobles de prueba (sin Telecom real ni llamadas). */
@RunWith(AndroidJUnit4::class)
class UiFlowTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val clock = FakeClock()
    private val settings = FakeSettingsRepository()
    private val dao = FakeRejectionDao()
    private val role = FakeRoleGateway(RoleStatus.NOT_HELD)
    private val platform = FakePlatformActions()
    private val totals = FakeTotalsDao()
    private val history = RoomHistoryRepository(settings, { dao }, clock, { totals })
    private val callLogEraser = FakeCallLogEraser()
    private lateinit var viewModel: MainViewModel

    private fun s(@StringRes id: Int, vararg args: Any) = context.getString(id, *args)
    private fun p(@PluralsRes id: Int, count: Int, vararg args: Any) = context.resources.getQuantityString(id, count, *args)

    private fun launch(
        initial: FilterSettings,
        roleStatus: RoleStatus,
        wrapper: @Composable (@Composable () -> Unit) -> Unit = { it() },
        device: DeviceReport = sampleDevice(),
    ) {
        settings.state.value = initial
        role.current = roleStatus
        compose.runOnUiThread {
            viewModel = MainViewModel(
                settingsRepository = settings,
                history = history,
                role = role,
                notices = FakeNotices(),
                faults = FakeFaultStore(),
                attempts = SecondAttemptMemory(),
                tile = FakeTile(),
                deviceInfo = FakeDeviceInfo(device),
                metrics = DecisionMetrics(keepSeries = true),
                callLog = CallLogCleaner(callLogEraser, { settings.snapshot() }, retryDelaysMillis = listOf(0L)),
                clock = clock,
            )
        }
        compose.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            OffRingTheme(state.settings?.appearance) {
                wrapper { OffRingApp(viewModel, state, platform) }
            }
        }
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(text: String) {
        waitForText(text)
        val node = compose.onNodeWithText(text)
        runCatching { node.performScrollTo() } // los botones de diálogos y de la barra inferior no se desplazan
        node.performClick()
    }

    /** Destinos de la barra inferior (rol de pestaña), distintos de títulos con el mismo texto. */
    private fun clickTab(text: String) {
        val tab = hasText(text) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.waitUntil(5_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(tab).performClick()
    }

    private val active = FilterSettings(welcomed = true, confirmed = true, enabled = true)

    @Test
    fun v01_pr07_firstOpenOffersConfigureAndNotNowWithoutAccount() {
        launch(FilterSettings(), RoleStatus.NOT_HELD)
        waitForText(s(R.string.welcome_title))
        compose.onNodeWithText(s(R.string.action_not_now)).assertIsDisplayed()
        click(s(R.string.action_configure))
        waitForText(s(R.string.auth_title))
        assertTrue(settings.state.value.welcomed)
        assertFalse("la autorización no activa nada", settings.state.value.enabled)
    }

    @Test
    fun v01_notNowLeadsToUnconfiguredHome() {
        launch(FilterSettings(), RoleStatus.NOT_HELD)
        click(s(R.string.action_not_now))
        waitForText(s(R.string.state_unconfigured))
        compose.onNodeWithText(s(R.string.action_configure)).assertIsDisplayed()
    }

    @Test
    fun v05_case01_grantedRoleThenExplicitConfirmationActivates() {
        launch(FilterSettings(welcomed = true), RoleStatus.NOT_HELD)
        click(s(R.string.action_configure))
        click(s(R.string.auth_open_selector))
        assertEquals(1, platform.roleRequests)
        role.current = RoleStatus.HELD
        compose.runOnUiThread { viewModel.onRoleRequestResult(true) }
        waitForText(s(R.string.auth_granted))
        assertFalse(settings.state.value.enabled)
        click(s(R.string.action_activate))
        waitForText(s(R.string.confirm_activation_title))
        click(s(R.string.confirm_activation_action))
        waitForText(s(R.string.state_active))
        assertTrue(settings.state.value.confirmed && settings.state.value.enabled)
    }

    @Test
    fun v05_case01_cancelledSelectorExplainsAndOffersDefaultApps() {
        launch(FilterSettings(welcomed = true), RoleStatus.NOT_HELD)
        click(s(R.string.action_configure))
        click(s(R.string.auth_open_selector))
        compose.runOnUiThread { viewModel.onRoleRequestResult(false) }
        waitForText(s(R.string.auth_not_granted))
        click(s(R.string.action_open_default_apps))
        assertEquals(1, platform.defaultAppsOpened)
        assertFalse(settings.state.value.enabled)
    }

    @Test
    fun v06_case03_pauseShowsLocalTimeAndResumeRemovesDeadline() {
        launch(active, RoleStatus.HELD)
        click(s(R.string.action_pause))
        waitForText(s(R.string.pause_title))
        click(p(R.plurals.pause_option, 30, 30))
        click(p(R.plurals.pause_action, 30, 30))
        val end = PauseRules.pauseEnd(clock.now, 30)
        waitForText(s(R.string.state_paused_today, TimeText.hour(end, clock.zoneId)))
        assertEquals(end, settings.state.value.pauseUntilMillis)
        click(s(R.string.action_resume))
        waitForText(s(R.string.state_active))
        assertEquals(0L, settings.state.value.pauseUntilMillis)
    }

    @Test
    fun v06_pauseAt2350For30MinutesSaysTomorrow0020AndCancelKeepsFilter() {
        clock.now = com.example.offring.fakes.millisAt("2026-12-12T23:50:00")
        launch(active, RoleStatus.HELD)
        click(s(R.string.action_pause))
        click(p(R.plurals.pause_option, 30, 30))
        waitForText(s(R.string.pause_preview_tomorrow, "00:20"))
        // Volver sin confirmar no cambia el filtro.
        compose.onAllNodesWithText(s(R.string.action_back))[0].performClick()
        waitForText(s(R.string.state_active))
        assertEquals(0L, settings.state.value.pauseUntilMillis)
        click(s(R.string.action_pause))
        click(p(R.plurals.pause_option, 30, 30))
        click(p(R.plurals.pause_action, 30, 30))
        waitForText(s(R.string.state_paused_tomorrow, "00:20"))
    }

    @Test
    fun case03_deactivateAsksFirstAndCancelKeepsProtection() {
        launch(active, RoleStatus.HELD)
        click(s(R.string.action_deactivate))
        waitForText(s(R.string.deactivate_title))
        click(s(R.string.action_cancel))
        waitForText(s(R.string.state_active))
        assertTrue(settings.state.value.enabled)
        click(s(R.string.action_deactivate))
        click(s(R.string.deactivate_action))
        waitForText(s(R.string.state_disabled))
        assertFalse(settings.state.value.enabled)
    }

    @Test
    fun case06_rv13_historyDistinguishesDisabledFromEmpty() {
        launch(active, RoleStatus.HELD)
        clickTab(s(R.string.nav_history))
        waitForText(s(R.string.history_off_title))
        settings.state.value = settings.state.value.copy(historyEnabled = true, historyEpoch = 1)
        waitForText(s(R.string.history_empty))
    }

    @Test
    fun v07_listIsMaskedAndDetailNeedsUnlockAndSecureWindow() {
        launch(active.copy(historyEnabled = true, historyEpoch = 1), RoleStatus.HELD)
        runBlocking { history.record("+525512345678", clock.now, DecisionReason.UNSAVED_NUMBER, settings.state.value) }
        clickTab(s(R.string.nav_history))
        // La fila expone a TalkBack solo los dos últimos dígitos, separados; el número completo no está en el árbol.
        val rowDescription = s(R.string.history_row_description, "7 8", TimeText.hour(clock.now, clock.zoneId), s(R.string.reason_unsaved))
        val row = hasContentDescription(rowDescription)
        compose.waitUntil(5_000) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(p(R.plurals.history_today_header, 1, 1).uppercase(java.util.Locale.forLanguageTag("es-MX"))).assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("5512", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodes(hasContentDescription("5512", substring = true)).fetchSemanticsNodes().isEmpty())

        platform.locked = true
        compose.onNode(row).performClick()
        waitForText(s(R.string.feedback_detail_needs_unlock))
        assertFalse(platform.secureWindow)

        platform.locked = false
        compose.onNode(row).performClick()
        waitForText("+52 55 1234 5678")
        assertTrue(platform.secureWindow)
        click(s(R.string.action_close))
        compose.waitUntil(5_000) { !platform.secureWindow }
    }

    @Test
    fun d46_statsShowGlobalTotalsTrendsAndMaskedRepeatedNumbers() {
        launch(active.copy(historyEnabled = true, historyEpoch = 1), RoleStatus.HELD)
        runBlocking {
            val current = settings.state.value
            history.record("+525512345678", clock.now - 60_000, DecisionReason.UNSAVED_NUMBER, current)
            history.record("+525512345678", clock.now, DecisionReason.UNSAVED_NUMBER, current)
            history.record("+525598765432", clock.now - 3 * 86_400_000L, DecisionReason.UNSAVED_NUMBER, current)
        }
        // Un total de enero: ya no está en el historial de 30 días, pero sigue en el global.
        totals.rows.value = totals.rows.value + (StatsSlots.of(millisAt("2026-01-15T09:00:00")) to 4)

        clickTab(s(R.string.nav_history))
        waitForText(s(R.string.stats_summary_line, "2", "3", "3"))
        compose.onNodeWithTag("resumen-estadisticas").performScrollTo().performClick()

        waitForText(s(R.string.stats_week))
        compose.onNodeWithText(p(R.plurals.stats_total_caption, 7)).assertIsDisplayed()
        waitForText(s(R.string.stats_weekday_title))
        assertTrue(compose.onAllNodesWithText("5512", substring = true).fetchSemanticsNodes().isEmpty())

        val last = java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", java.util.Locale.forLanguageTag("es-MX"))
            .format(java.time.Instant.ofEpochMilli(clock.now).atZone(clock.zoneId))
        val row = hasContentDescription(s(R.string.stats_repeated_row_description, "7 8", p(R.plurals.stats_repeated_row, 2, "2", last)))
        compose.waitUntil(5_000) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(row).performScrollTo()

        platform.locked = true
        compose.onNode(row).performClick()
        waitForText(s(R.string.feedback_detail_needs_unlock))
        // El aviso sale junto a la fila tocada, no arriba de la pantalla, donde no se vería.
        compose.onNodeWithText(s(R.string.feedback_detail_needs_unlock)).assertIsDisplayed()
        assertFalse(platform.secureWindow)

        platform.locked = false
        compose.onNode(row).performScrollTo().performClick()
        waitForText("+52 55 1234 5678")
        assertTrue(platform.secureWindow)
        click(s(R.string.action_close))
        compose.waitUntil(5_000) { !platform.secureWindow }

        // Tabla accesible con las cifras de la gráfica por día de la semana.
        compose.onAllNodesWithText(s(R.string.stats_show_table))[1].performScrollTo().performClick()
        waitForText(s(R.string.stats_hide_table))
    }

    @Test
    fun v07_deleteAllAsksAndCanBeCancelled() {
        launch(active.copy(historyEnabled = true, historyEpoch = 1), RoleStatus.HELD)
        runBlocking { history.record("+525512345678", clock.now, DecisionReason.UNSAVED_NUMBER, settings.state.value) }
        clickTab(s(R.string.nav_history))
        click(s(R.string.history_delete_all))
        waitForText(s(R.string.history_delete_title))
        click(s(R.string.action_cancel))
        assertEquals(1, dao.rows.value.size)
        click(s(R.string.history_delete_all))
        click(s(R.string.action_delete))
        compose.waitUntil(5_000) { dao.rows.value.isEmpty() }
    }

    @Test
    fun case06_historyNeedsConsentAndOffersKeepOrDelete() {
        launch(active, RoleStatus.HELD)
        clickTab(s(R.string.nav_settings))
        click(s(R.string.settings_privacy))
        click(s(R.string.privacy_save_history))
        waitForText(s(R.string.privacy_enable_title))
        click(s(R.string.action_cancel))
        assertFalse(settings.state.value.historyEnabled)
        click(s(R.string.privacy_save_history))
        click(s(R.string.privacy_enable_action))
        compose.waitUntil(5_000) { settings.state.value.historyEnabled }
        click(s(R.string.privacy_save_history))
        waitForText(s(R.string.privacy_disable_title))
        click(s(R.string.privacy_keep))
        compose.waitUntil(5_000) { !settings.state.value.historyEnabled }
    }

    @Test
    fun v02_lostRoleShowsMissingAuthorizationWithRecovery() {
        launch(active, RoleStatus.NOT_HELD)
        waitForText(s(R.string.state_unauthorized))
        click(s(R.string.action_reconfigure))
        waitForText(s(R.string.auth_title))
    }

    @Test
    fun unsupportedSystemCannotBeConfigured() {
        launch(FilterSettings(), RoleStatus.UNAVAILABLE)
        waitForText(s(R.string.welcome_unsupported))
        click(s(R.string.action_not_now))
        waitForText(s(R.string.state_unsupported))
    }

    @Test
    fun optionalFeaturesStartOff() {
        launch(active, RoleStatus.HELD)
        clickTab(s(R.string.nav_settings))
        click(s(R.string.settings_optional))
        waitForText(s(R.string.optional_precedence_title))
        listOf(R.string.optional_exceptions, R.string.optional_rules, R.string.optional_second, R.string.optional_tile).forEach {
            compose.onNodeWithText(s(it)).performScrollTo()
        }
        assertFalse(settings.state.value.optional.exceptionsEnabled)
        click(s(R.string.optional_second))
        waitForText(s(R.string.second_title))
        click(s(R.string.action_cancel))
        assertFalse(settings.state.value.optional.secondAttemptEnabled)
    }

    @Test
    fun v04_narrowScreenAndDoubleFontKeepActionsReachable() {
        launch(
            active,
            RoleStatus.HELD,
            wrapper = { content ->
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.FontScale(2f) then DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 640.dp)),
                ) { content() }
            },
        )
        waitForText(s(R.string.state_active))
        compose.onNodeWithText(s(R.string.action_pause)).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(s(R.string.action_deactivate)).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(s(R.string.nav_settings)).assertIsDisplayed()
    }

    @Test
    fun v03_themeChoiceIsSavedAndNoticeSwitchReflectsPreference() {
        launch(active.copy(noticesEnabled = true), RoleStatus.HELD)
        clickTab(s(R.string.nav_settings))
        waitForText(s(R.string.settings_notices_body))
        compose.onNode(hasText(s(R.string.settings_notices))).assertIsOn()
        click(s(R.string.appearance_dark))
        compose.waitUntil(5_000) { settings.state.value.appearance == com.example.offring.domain.Appearance.DARK }
    }

    @Test
    fun v01_pr09_historySwitchStartsOff() {
        launch(active, RoleStatus.HELD)
        clickTab(s(R.string.nav_settings))
        click(s(R.string.settings_privacy))
        waitForText(s(R.string.privacy_history_off_summary))
        compose.onNode(hasText(s(R.string.privacy_save_history))).assertIsOff()
        // El aviso de privacidad es legible sin red y desde la propia app.
        click(s(R.string.settings_privacy_notice))
        waitForText(context.getString(R.string.privacy_notice_text).substringBefore("\n"), substring = true)
    }

    @Test
    fun op05_callLogCleanupShowsTheNoticeBeforeAskingAndroid() {
        launch(active, RoleStatus.HELD)
        clickTab(s(R.string.nav_settings))
        click(s(R.string.settings_privacy))
        waitForText(s(R.string.call_log_off_summary))
        compose.onNode(hasText(s(R.string.call_log_title))).assertIsOff()
        // Cancelar el aviso no pide nada a Android.
        click(s(R.string.call_log_title))
        waitForText(s(R.string.call_log_enable_title))
        click(s(R.string.action_cancel))
        assertEquals(0, platform.callLogRequests)
        assertFalse(settings.state.value.callLogCleanup)
        // Aceptar el aviso abre el diálogo de Android; si se concede, se activa junto con el historial.
        platform.onCallLogRequest = {
            callLogEraser.granted = true
            viewModel.onCallLogPermissionResult(true)
        }
        click(s(R.string.call_log_title))
        click(s(R.string.call_log_enable_action))
        compose.waitUntil(5_000) { settings.state.value.callLogCleanup }
        assertEquals(1, platform.callLogRequests)
        assertTrue(settings.state.value.historyEnabled)
        waitForText(s(R.string.feedback_call_log_enabled))
        compose.onNode(hasText(s(R.string.call_log_title))).assertIsOn()
        compose.onNode(hasText(s(R.string.privacy_save_history))).assertIsOn()
        // Apagarla no pide confirmación y conserva el historial.
        click(s(R.string.call_log_title))
        compose.waitUntil(5_000) { !settings.state.value.callLogCleanup }
        assertTrue(settings.state.value.historyEnabled)
        waitForText(s(R.string.feedback_call_log_disabled))
    }

    @Test
    fun op05_deniedPermissionLeavesTheOptionOff() {
        launch(active, RoleStatus.HELD)
        platform.onCallLogRequest = { viewModel.onCallLogPermissionResult(false) }
        clickTab(s(R.string.nav_settings))
        click(s(R.string.settings_privacy))
        click(s(R.string.call_log_title))
        click(s(R.string.call_log_enable_action))
        waitForText(s(R.string.feedback_call_log_denied))
        assertEquals(1, platform.callLogRequests)
        assertFalse(settings.state.value.callLogCleanup)
        assertFalse(settings.state.value.historyEnabled)
        waitForText(s(R.string.action_open_app_details))
    }

    @Test
    fun op05_revokedPermissionIsShownWithAWayToGrantItAgain() {
        launch(SettingsMutations.enableCallLogCleanup(active, clock.now), RoleStatus.HELD)
        clickTab(s(R.string.nav_settings))
        click(s(R.string.settings_privacy))
        waitForText(s(R.string.call_log_missing_permission))
        compose.onNode(hasText(s(R.string.call_log_title))).assertIsOn()
        click(s(R.string.call_log_grant))
        assertEquals(1, platform.callLogRequests)
    }

    // --- D-44: ajustes del fabricante (Samsung y Xiaomi) ---

    @Test
    fun d44_samsungHomeCardOpensItsStepsAndCanBeDismissed() {
        launch(active, RoleStatus.HELD, device = sampleDevice(DeviceFamily.SAMSUNG))
        waitForText(s(R.string.home_device_tips_title_samsung))
        click(s(R.string.action_view_device_setup))
        waitForText(s(R.string.device_samsung_sleep_title))
        compose.onNode(hasText(s(R.string.device_brand_samsung))).assertIsSelected()
        click(s(R.string.action_open_app_details))
        assertEquals(1, platform.appDetailsOpened)
        // «Volver» se desplaza con el contenido: tras bajar al paso, queda fuera de la vista.
        compose.onAllNodesWithText(s(R.string.action_back))[0].performScrollTo().performClick()
        click(s(R.string.action_device_tips_done))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(s(R.string.home_device_tips_title_samsung)).fetchSemanticsNodes().isEmpty()
        }
        assertTrue(runBlocking { settings.snapshot() }.deviceTipsDismissed)
    }

    @Test
    fun d44_restrictedXiaomiWarnsOnHomeEvenAfterDismissingAndOffersAutostart() {
        launch(
            SettingsMutations.deviceTipsDismissed(active),
            RoleStatus.HELD,
            device = sampleDevice(DeviceFamily.XIAOMI).copy(backgroundRestricted = true),
        )
        waitForText(s(R.string.home_device_restricted_title))
        click(s(R.string.action_fix_restriction))
        waitForText(s(R.string.device_status_restricted_title))
        click(s(R.string.action_open_autostart))
        assertEquals(1, platform.autostartOpened)
    }

    @Test
    fun d44_otherBrandsGetNoHomeCardButCanReadEveryBrandsSteps() {
        launch(active, RoleStatus.HELD, device = sampleDevice(DeviceFamily.OTHER).copy(backgroundRestricted = true))
        waitForText(s(R.string.state_active))
        assertTrue(compose.onAllNodesWithText(s(R.string.home_device_restricted_title)).fetchSemanticsNodes().isEmpty())
        clickTab(s(R.string.nav_settings))
        click(s(R.string.device_setup_title))
        waitForText(s(R.string.device_other_battery_title))
        waitForText(s(R.string.device_status_restricted_title))
        click(s(R.string.device_brand_xiaomi))
        waitForText(s(R.string.device_xiaomi_autostart_title))
        // El estado es de este teléfono: no se muestra junto a los pasos de otra marca.
        assertTrue(compose.onAllNodesWithText(s(R.string.device_status_restricted_title)).fetchSemanticsNodes().isEmpty())
    }
}
