package com.example.offring.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.offring.MainActivity
import com.example.offring.OffRingApplication
import com.example.offring.R
import com.example.offring.domain.AppClock
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.ProtectionState
import com.example.offring.domain.ProtectionStatus
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.TimeText
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Aviso de estado opcional (CT-06). Independiente de la protección: el filtro no lo necesita. */
interface StatusNotices {
    /** Permiso de ejecución (Android 13+), avisos de la app y canal no bloqueado. */
    fun permissionGranted(): Boolean
    fun update(settings: FilterSettings, role: RoleStatus, nowMillis: Long)
    fun cancel()
}

/**
 * Aviso silencioso, descartable, sin número ni nombre y sin acciones: tocarlo abre la app, que
 * requiere desbloquear el teléfono. Refleja el último estado comprobado, no lo garantiza.
 * Durante una pausa se retira solo al vencer (setTimeoutAfter), sin alarmas.
 */
class AndroidStatusNotices(private val context: Context, private val clock: AppClock) : StatusNotices {
    private val manager = NotificationManagerCompat.from(context)

    @Volatile
    private var lastKey: String? = null

    override fun permissionGranted(): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(CHANNEL_ID)
        return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    override fun update(settings: FilterSettings, role: RoleStatus, nowMillis: Long) {
        if (!settings.noticesEnabled || settings.noticeDismissed || !permissionGranted()) {
            cancel()
            return
        }
        val state = ProtectionStatus.derive(settings, settingsError = false, role = role, nowMillis = nowMillis)
        if (state == ProtectionState.CHECKING) return
        val paused = state == ProtectionState.PAUSED
        val title = title(state, settings, nowMillis)
        val text = context.getString(if (paused) R.string.notice_paused_text else R.string.notice_text)
        val key = "$state|$title|${if (paused) settings.pauseUntilMillis else 0}"
        if (key == lastKey) return
        ensureChannel()

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismissed = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, NoticeDismissReceiver::class.java)
                .putExtra(NoticeDismissReceiver.EXTRA_PAUSE_END, if (paused) settings.pauseUntilMillis else 0L),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notice_public_text))
            .build()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setDeleteIntent(dismissed)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
        if (paused) builder.setTimeoutAfter((settings.pauseUntilMillis - nowMillis).coerceAtLeast(1L))

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try {
            manager.notify(NOTIFICATION_ID, builder.build())
            lastKey = key
        } catch (_: SecurityException) {
            // El permiso puede retirarse entre la comprobación y la publicación; el filtro sigue igual.
            lastKey = null
        }
    }

    override fun cancel() {
        lastKey = null
        manager.cancel(NOTIFICATION_ID)
    }

    /** Olvida lo publicado para que la siguiente actualización vuelva a mostrarse. */
    fun forget() {
        lastKey = null
    }

    private fun title(state: ProtectionState, settings: FilterSettings, nowMillis: Long): String = when (state) {
        ProtectionState.ACTIVE -> context.getString(R.string.state_active)
        ProtectionState.PAUSED -> when (val d = TimeText.deadline(settings.pauseUntilMillis, nowMillis, clock.zone())) {
            is TimeText.Deadline.Today -> context.getString(R.string.state_paused_today, d.time)
            is TimeText.Deadline.Tomorrow -> context.getString(R.string.state_paused_tomorrow, d.time)
            is TimeText.Deadline.Other -> context.getString(R.string.state_paused_other, d.time)
        }
        ProtectionState.DISABLED -> context.getString(R.string.state_disabled)
        ProtectionState.UNAUTHORIZED -> context.getString(R.string.state_unauthorized)
        ProtectionState.UNCONFIGURED -> context.getString(R.string.state_unconfigured)
        ProtectionState.UNSUPPORTED -> context.getString(R.string.state_unsupported)
        ProtectionState.UNVERIFIED, ProtectionState.CHECKING -> context.getString(R.string.state_unverified)
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.notice_channel), NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.notice_channel_description)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "protection_status"
        const val NOTIFICATION_ID = 10
    }
}

/**
 * Descarte del aviso. Si llega al vencer la pausa (retiro automático), publica el estado vigente;
 * si el usuario lo descartó, se respeta y no se vuelve a mostrar hasta que lo active en Ajustes.
 */
class NoticeDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as OffRingApplication).container
        val pauseEnd = intent.getLongExtra(EXTRA_PAUSE_END, 0L)
        val pending = goAsync()
        container.appScope.launch {
            try {
                withTimeout(5_000) {
                    val now = container.clock.nowMillis()
                    container.notices.forget()
                    // El retiro automático llega al vencer la pausa; un descarte del usuario llega antes.
                    val expiredPause = pauseEnd > 0L && now + EXPIRY_TOLERANCE_MS >= pauseEnd
                    if (expiredPause) {
                        container.notices.update(container.settings.snapshot(), container.role.status(), now)
                    } else {
                        container.settings.update(SettingsMutations::noticeDismissed)
                    }
                }
            } catch (_: Exception) {
                // Sin efecto en el filtro: el aviso es opcional.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_PAUSE_END = "pause_end"
        private const val EXPIRY_TOLERANCE_MS = 2_000L
    }
}
