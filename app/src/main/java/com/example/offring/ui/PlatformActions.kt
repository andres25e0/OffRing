package com.example.offring.ui

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName

import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.example.offring.R
import com.example.offring.platform.ProtectionTileService
import com.example.offring.ui.theme.findActivity

/**
 * Todo lo que la interfaz necesita de Android fuera del ViewModel. Separa la API de roles y los
 * permisos de las pantallas para poder probarlas con un doble de prueba.
 */
interface PlatformActions {
    /** Abre el diálogo oficial de RoleManager. false si Android no ofrece el diálogo. */
    fun requestRole(): Boolean

    /** true si hay que pedir POST_NOTIFICATIONS (API 33+) antes de mostrar avisos. */
    fun notificationPermissionRequired(): Boolean
    fun requestNotificationPermission()

    /** OP-05: diálogo de Android para WRITE_CALL_LOG. Se abre solo después del aviso de privacidad. */
    fun requestCallLogPermission()

    fun openAppDetails(): Boolean

    /**
     * Xiaomi, Redmi o POCO: lista «Inicio automático» de la app Seguridad. Si esa pantalla no existe
     * (otra marca u otra versión), abre la ficha de la app, donde MIUI y HyperOS muestran el mismo ajuste.
     */
    fun openAutostartSettings(): Boolean
    fun openDefaultApps(): Boolean
    fun openNotificationSettings(): Boolean

    /** API 33+: Android muestra su propio diálogo para agregar el botón rápido. */
    val canRequestAddTile: Boolean
    fun requestAddTile()

    /** Evita capturas y miniaturas en recientes mientras se ve un número completo. */
    fun setSecure(secure: Boolean)
    fun isDeviceLocked(): Boolean
}

/** Pantalla de inicio automático de MIUI y HyperOS (app Seguridad). Sin verificar en un equipo físico. */
private const val MIUI_SECURITY_CENTER = "com.miui.securitycenter"
private const val MIUI_AUTOSTART = "com.miui.permcenter.autostart.AutoStartManagementActivity"

@Composable
fun rememberAndroidPlatformActions(
    onRoleResult: (Boolean) -> Unit,
    onNotificationPermissionResult: (Boolean) -> Unit,
    onCallLogPermissionResult: (Boolean) -> Unit,
    onTileResult: (Boolean) -> Unit,
): PlatformActions {
    val context = LocalContext.current
    val tileLabel = stringResource(R.string.tile_label)
    val roleCallback = rememberUpdatedState(onRoleResult)
    val noticeCallback = rememberUpdatedState(onNotificationPermissionResult)
    val callLogCallback = rememberUpdatedState(onCallLogPermissionResult)
    val tileCallback = rememberUpdatedState(onTileResult)
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        roleCallback.value(it.resultCode == Activity.RESULT_OK)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        noticeCallback.value(it)
    }
    val callLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        callLogCallback.value(it)
    }
    return remember(context, tileLabel) {
        object : PlatformActions {
            override fun requestRole(): Boolean {
                val manager = context.getSystemService(RoleManager::class.java) ?: return false
                return try {
                    if (!manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) return false
                    roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                } catch (_: RuntimeException) {
                    false
                }
            }

            override fun notificationPermissionRequired(): Boolean =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED

            override fun requestNotificationPermission() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    noticeCallback.value(true)
                }
            }

            override fun requestCallLogPermission() {
                try {
                    callLogLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
                } catch (_: ActivityNotFoundException) {
                    callLogCallback.value(false)
                }
            }

            override fun openAppDetails(): Boolean = start(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )

            override fun openAutostartSettings(): Boolean =
                start(Intent().setComponent(ComponentName(MIUI_SECURITY_CENTER, MIUI_AUTOSTART))) || openAppDetails()

            override fun openDefaultApps(): Boolean =
                start(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) || openAppDetails()

            override fun openNotificationSettings(): Boolean = start(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            ) || openAppDetails()

            override val canRequestAddTile: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

            override fun requestAddTile() {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    tileCallback.value(false)
                    return
                }
                val manager = context.getSystemService(StatusBarManager::class.java)
                if (manager == null) {
                    tileCallback.value(false)
                    return
                }
                try {
                    manager.requestAddTileService(
                        ComponentName(context, ProtectionTileService::class.java),
                        tileLabel,
                        Icon.createWithResource(context, R.drawable.ic_notification),
                        ContextCompat.getMainExecutor(context),
                    ) { result ->
                        tileCallback.value(
                            result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED,
                        )
                    }
                } catch (_: RuntimeException) {
                    tileCallback.value(false)
                }
            }

            override fun setSecure(secure: Boolean) {
                val activity = context.findActivity() ?: return
                if (secure) {
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) activity.setRecentsScreenshotEnabled(!secure)
            }

            override fun isDeviceLocked(): Boolean =
                context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked ?: true

            private fun start(intent: Intent): Boolean = try {
                val target = if (context.findActivity() != null) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(target)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
    }
}

