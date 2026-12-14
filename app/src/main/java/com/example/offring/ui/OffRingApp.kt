package com.example.offring.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.offring.R
import com.example.offring.domain.PauseRules
import com.example.offring.ui.screens.AuthorizationScreen
import com.example.offring.ui.screens.DiagnosticsActions
import com.example.offring.ui.screens.DiagnosticsScreen
import com.example.offring.ui.screens.ExceptionActions
import com.example.offring.ui.screens.ExceptionsScreen
import com.example.offring.ui.screens.HelpScreen
import com.example.offring.ui.screens.HistoryActions
import com.example.offring.ui.screens.HistoryScreen
import com.example.offring.ui.screens.HomeActions
import com.example.offring.ui.screens.HomeScreen
import com.example.offring.ui.screens.OptionalActions
import com.example.offring.ui.screens.OptionalScreen
import com.example.offring.ui.screens.PauseScreen
import com.example.offring.ui.screens.PrivacyActions
import com.example.offring.ui.screens.PrivacyNoticeScreen
import com.example.offring.ui.screens.PrivacyScreen
import com.example.offring.ui.screens.RulesActions
import com.example.offring.ui.screens.RulesScreen
import com.example.offring.ui.screens.SettingsActions
import com.example.offring.ui.screens.DeviceSetupActions
import com.example.offring.ui.screens.DeviceSetupScreen
import com.example.offring.ui.screens.SettingsScreen
import com.example.offring.ui.screens.StatsActions
import com.example.offring.ui.screens.StatsScreen
import com.example.offring.ui.screens.WelcomeScreen
import com.example.offring.ui.theme.OffRingTheme
import com.example.offring.ui.theme.LocalReducedMotion
import com.example.offring.ui.theme.motionSpec
import kotlinx.coroutines.delay

/** Destinos. Los tres primeros son la barra inferior (RV-01); el resto se apila sobre su destino. */
enum class Route(val tab: Tab) {
    HOME(Tab.HOME),
    HISTORY(Tab.HISTORY),
    SETTINGS(Tab.SETTINGS),
    AUTHORIZATION(Tab.HOME),
    PAUSE(Tab.HOME),
    PRIVACY(Tab.SETTINGS),
    PRIVACY_NOTICE(Tab.SETTINGS),
    HELP(Tab.SETTINGS),
    DIAGNOSTICS(Tab.SETTINGS),
    DEVICE_SETUP(Tab.SETTINGS),
    OPTIONAL(Tab.SETTINGS),
    EXCEPTIONS(Tab.SETTINGS),
    RULES(Tab.SETTINGS),
    STATS(Tab.HISTORY),
    ;

    /** Pantallas de un solo paso: sin barra inferior para no distraer de la decisión. */
    val focused: Boolean get() = this == AUTHORIZATION || this == PAUSE
}

enum class Tab(val root: String, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME("HOME", R.string.nav_home, R.drawable.ic_home),
    HISTORY("HISTORY", R.string.nav_history, R.drawable.ic_history),
    SETTINGS("SETTINGS", R.string.nav_settings, R.drawable.ic_settings),
}

/** Pila de navegación guardada como texto: sobrevive a rotación y a la muerte del proceso. */
private fun List<Route>.encode() = joinToString(",") { it.name }
private fun decodeStack(value: String): List<Route> =
    value.split(",").mapNotNull { name -> Route.entries.firstOrNull { it.name == name } }.ifEmpty { listOf(Route.HOME) }

@Composable
fun OffRingApp(viewModel: MainViewModel, state: UiState, platform: PlatformActions) {
    var stackText by rememberSaveable { mutableStateOf(Route.HOME.name) }
    val stack = decodeStack(stackText)
    val current = stack.last()
    fun setStack(routes: List<Route>) {
        stackText = routes.encode()
        viewModel.consumeFeedback()
    }
    fun push(route: Route) = setStack(stack + route)
    fun pop() = setStack(if (stack.size > 1) stack.dropLast(1) else listOf(Route.HOME))
    fun popTo(route: Route) = setStack(listOf(route))

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPause() }
    MinuteTicker(state, viewModel::tick)

    val settings = state.settings
    if (settings == null && !state.settingsError) {
        Box(Modifier.fillMaxSize().testTag("cargando"))
        return
    }
    if (settings != null && !settings.welcomed) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            WelcomeScreen(
                state = state,
                onConfigure = {
                    viewModel.markWelcomed()
                    setStack(listOf(Route.HOME, Route.AUTHORIZATION))
                },
                onNotNow = {
                    viewModel.markWelcomed()
                    setStack(listOf(Route.HOME))
                },
            )
        }
        return
    }

    BackHandler(enabled = stack.size > 1 || current != Route.HOME) { pop() }
    val holder = rememberSaveableStateHolder()
    Scaffold(
        containerColor = OffRingTheme.colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!current.focused) BottomBar(current.tab) { tab -> popTo(Route.valueOf(tab.root)) }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            val reduced = LocalReducedMotion.current
            AnimatedContent(
                targetState = current,
                transitionSpec = { fadeIn(motionSpec(reduced)) togetherWith fadeOut(motionSpec(reduced)) },
                label = "pantalla",
            ) { route ->
                holder.SaveableStateProvider(route.name) {
                    Screen(route, state, viewModel, platform, ::push, ::pop, ::popTo)
                }
            }
        }
    }
}

@Composable
private fun Screen(
    route: Route,
    state: UiState,
    viewModel: MainViewModel,
    platform: PlatformActions,
    push: (Route) -> Unit,
    pop: () -> Unit,
    popTo: (Route) -> Unit,
) {
    when (route) {
        Route.HOME -> HomeScreen(
            state,
            HomeActions(
                onConfigure = { push(Route.AUTHORIZATION) },
                onActivate = viewModel::activate,
                onPause = { push(Route.PAUSE) },
                onResume = viewModel::resume,
                onDeactivate = viewModel::deactivate,
                onRetry = viewModel::refresh,
                onOpenHistory = { popTo(Route.HISTORY) },
                onOpenPrivacy = { push(Route.PRIVACY) },
                onOpenDiagnostics = { push(Route.DIAGNOSTICS) },
                onOpenHelp = { push(Route.HELP) },
                onOpenDeviceSetup = { push(Route.DEVICE_SETUP) },
                onDismissDeviceTips = viewModel::dismissDeviceTips,
            ),
        )
        Route.AUTHORIZATION -> {
            val activated = state.settings?.let { it.confirmed && it.enabled } == true
            LaunchedEffect(activated, state.role) {
                if (activated && state.role == com.example.offring.domain.RoleStatus.HELD) popTo(Route.HOME)
            }
            AuthorizationScreen(
                state = state,
                onBack = pop,
                onOpenSelector = {
                    if (viewModel.beginRoleRequest() && !platform.requestRole()) viewModel.onRoleSelectorUnavailable()
                },
                onOpenDefaultApps = { if (!platform.openDefaultApps()) viewModel.onRoleSelectorUnavailable() },
                onConfirmActivation = viewModel::activate,
            )
        }
        Route.PAUSE -> PauseScreen(state, onBack = pop) { minutes ->
            viewModel.pause(minutes)
            pop()
        }
        Route.HISTORY -> HistoryScreen(
            state,
            HistoryActions(
                onOpenPrivacy = { push(Route.PRIVACY) },
                onRetry = viewModel::refresh,
                onDeleteAll = viewModel::deleteAllHistory,
                onDeleteRecord = viewModel::deleteRecord,
                onOpenStats = { push(Route.STATS) },
                onDetailNeedsUnlock = viewModel::detailNeedsUnlock,
                isDeviceLocked = platform::isDeviceLocked,
                setSecure = platform::setSecure,
            ),
        )
        Route.STATS -> StatsScreen(
            state,
            StatsActions(
                onBack = pop,
                onRetry = viewModel::refresh,
                onOpenPrivacy = { push(Route.PRIVACY) },
                onDetailNeedsUnlock = viewModel::detailNeedsUnlock,
                isDeviceLocked = platform::isDeviceLocked,
                setSecure = platform::setSecure,
            ),
        )
        Route.SETTINGS -> SettingsScreen(
            state,
            SettingsActions(
                onAppearance = viewModel::setAppearance,
                onNoticesChange = { wanted ->
                    if (wanted && platform.notificationPermissionRequired()) {
                        platform.requestNotificationPermission()
                    } else {
                        viewModel.setNotices(wanted)
                    }
                },
                onOpenNotificationSettings = { platform.openNotificationSettings() },
                onOpenPrivacy = { push(Route.PRIVACY) },
                onOpenHelp = { push(Route.HELP) },
                onOpenDiagnostics = { push(Route.DIAGNOSTICS) },
                onOpenDeviceSetup = { push(Route.DEVICE_SETUP) },
                onOpenOptional = { push(Route.OPTIONAL) },
                onOpenPrivacyNotice = { push(Route.PRIVACY_NOTICE) },
                onReset = viewModel::reset,
            ),
        )
        Route.PRIVACY -> PrivacyScreen(
            state,
            PrivacyActions(
                onEnableHistory = viewModel::enableHistory,
                onDisableHistory = viewModel::disableHistory,
                onEnableCallLog = {
                    // El aviso de privacidad ya se mostró; si falta el permiso, Android lo pide ahora.
                    if (state.callLogPermitted == true) viewModel.enableCallLogCleanup() else platform.requestCallLogPermission()
                },
                onDisableCallLog = viewModel::disableCallLogCleanup,
                onRequestCallLogPermission = platform::requestCallLogPermission,
                onOpenAppDetails = { platform.openAppDetails() },
                onOpenNotice = { push(Route.PRIVACY_NOTICE) },
                onBack = pop,
            ),
        )
        Route.PRIVACY_NOTICE -> PrivacyNoticeScreen(onBack = pop)
        Route.HELP -> HelpScreen(onBack = pop, onOpenDeviceSetup = { push(Route.DEVICE_SETUP) })
        Route.DIAGNOSTICS -> DiagnosticsScreen(
            state,
            DiagnosticsActions(
                onBack = pop,
                onRefresh = viewModel::refresh,
                onClearFault = viewModel::clearFault,
                onOpenAppDetails = platform::openAppDetails,
                onOpenDefaultApps = platform::openDefaultApps,
                onOpenDeviceSetup = { push(Route.DEVICE_SETUP) },
            ),
        )
        Route.DEVICE_SETUP -> DeviceSetupScreen(
            state,
            DeviceSetupActions(
                onBack = pop,
                onOpenAppDetails = platform::openAppDetails,
                onOpenAutostart = platform::openAutostartSettings,
            ),
        )
        Route.OPTIONAL -> OptionalScreen(
            state,
            OptionalActions(
                onBack = pop,
                onCountry = viewModel::setCountry,
                onExceptionsEnabled = viewModel::setExceptionsEnabled,
                onOpenExceptions = { push(Route.EXCEPTIONS) },
                onRulesEnabled = viewModel::setRulesEnabled,
                onOpenRules = { push(Route.RULES) },
                onSecondAttempt = viewModel::setSecondAttempt,
                onTileEnabled = viewModel::setTileEnabled,
                canRequestAddTile = platform.canRequestAddTile,
                onRequestAddTile = platform::requestAddTile,
            ),
        )
        Route.EXCEPTIONS -> ExceptionsScreen(
            state,
            ExceptionActions(
                onBack = pop,
                onAdd = viewModel::addException,
                onRemove = viewModel::removeException,
                onClear = viewModel::clearExceptions,
                setSecure = platform::setSecure,
            ),
        )
        Route.RULES -> RulesScreen(
            state,
            RulesActions(
                onBack = pop,
                onAddSchedule = viewModel::addSchedule,
                onRemoveSchedule = viewModel::removeSchedule,
                onAddAreaCode = viewModel::addAreaCode,
                onRemoveAreaCode = viewModel::removeAreaCode,
            ),
        )
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val colors = OffRingTheme.colors
    NavigationBar(containerColor = colors.card, contentColor = colors.textSecondary) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(stringResource(tab.label), textAlign = TextAlign.Center, maxLines = 2) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.action,
                    selectedTextColor = colors.action,
                    indicatorColor = colors.selection,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary,
                ),
            )
        }
    }
}

/**
 * Mientras la app está visible, actualiza la hora al cambiar el minuto y justo al vencer la pausa,
 * para que Inicio muestre «Protección activa» en el instante exacto (RF-05). Sin alarmas.
 */
@Composable
private fun MinuteTicker(state: UiState, tick: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val pauseEnd = state.settings?.pauseUntilMillis ?: 0L
    LaunchedEffect(owner, pauseEnd) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = System.currentTimeMillis()
                val toMinute = MINUTE_MS - now % MINUTE_MS
                val toPauseEnd = if (PauseRules.isPauseActive(pauseEnd, now)) pauseEnd - now else Long.MAX_VALUE
                delay(minOf(toMinute, toPauseEnd).coerceAtLeast(MIN_TICK_MS))
                tick()
            }
        }
    }
}

private const val MINUTE_MS = 60_000L
private const val MIN_TICK_MS = 50L
