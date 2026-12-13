package com.example.offring.platform

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.offring.MainActivity
import com.example.offring.OffRingApplication
import com.example.offring.R
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.ProtectionState
import com.example.offring.domain.ProtectionStatus
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.TileAction
import com.example.offring.domain.TilePolicy
import com.example.offring.domain.TimeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Activa o desactiva el componente del botón (OP-04, apagado de fábrica). */
interface TileComponent {
    fun setEnabled(enabled: Boolean)
    fun requestRefresh()
}

class AndroidTileComponent(context: Context) : TileComponent {
    private val appContext = context.applicationContext
    val component = ComponentName(appContext, ProtectionTileService::class.java)

    override fun setEnabled(enabled: Boolean) {
        val wanted = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val pm = appContext.packageManager
        if (pm.getComponentEnabledSetting(component) != wanted) {
            pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
        }
    }

    override fun requestRefresh() {
        val pm = appContext.packageManager
        if (pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            runCatching { TileService.requestListeningState(appContext, component) }
        }
    }
}

/**
 * OP-04. Botón opcional de ajustes rápidos. Comprueba el rol y las reglas antes de cada cambio y
 * usa unlockAndRun: con el teléfono bloqueado Android pide desbloquear antes de modificar nada.
 */
class ProtectionTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container get() = (application as OffRingApplication).container

    private data class Snapshot(val settings: FilterSettings?, val role: RoleStatus, val state: ProtectionState)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { render(readState()) }
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun { scope.launch { handleClick() } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun readState(): Snapshot = withContext(Dispatchers.IO) {
        val settings = runCatching { withTimeout(1_500) { container.settings.snapshot() } }.getOrNull()
        val role = container.role.status()
        val state = ProtectionStatus.derive(settings, settings == null, role, container.clock.nowMillis())
        Snapshot(settings, role, state)
    }

    private suspend fun handleClick() {
        val before = readState()
        val action = TilePolicy.actionFor(before.state, before.settings, before.role)
        if (action == TileAction.OPEN_APP) {
            openApp()
            return
        }
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                withTimeout(3_000) {
                    when (action) {
                        TileAction.DEACTIVATE -> container.settings.update(SettingsMutations::deactivate)
                        TileAction.RESUME -> container.settings.update(SettingsMutations::resume)
                        TileAction.ACTIVATE -> container.settings.update(SettingsMutations::reenable)
                        TileAction.OPEN_APP -> container.settings.snapshot()
                    }
                }
            }.getOrNull()
        }
        val after = readState()
        render(after)
        if (saved != null) container.notices.update(saved, after.role, container.clock.nowMillis())
    }

    private fun render(snapshot: Snapshot) {
        val tile = qsTile ?: return
        val now = container.clock.nowMillis()
        tile.label = getString(R.string.tile_label)
        tile.state = if (snapshot.state == ProtectionState.ACTIVE) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val subtitle = when (snapshot.state) {
            ProtectionState.ACTIVE -> getString(R.string.tile_active)
            ProtectionState.PAUSED -> getString(
                R.string.tile_paused,
                TimeText.hour(snapshot.settings?.pauseUntilMillis ?: now, container.clock.zone()),
            )
            ProtectionState.DISABLED -> getString(R.string.tile_disabled)
            else -> getString(R.string.tile_open_app)
        }
        tile.subtitle = subtitle
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tile.stateDescription = subtitle
        tile.contentDescription = getString(R.string.tile_label) + ". " + subtitle
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            openAppBeforeAndroid14(intent)
        }
    }

    /**
     * Android 10–13 solo ofrecen la variante con Intent. La supresión se limita a esta rama, que
     * nunca se ejecuta en Android 14+ (allí se usa la variante con PendingIntent).
     */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openAppBeforeAndroid14(intent: Intent) {
        startActivityAndCollapse(intent)
    }
}
