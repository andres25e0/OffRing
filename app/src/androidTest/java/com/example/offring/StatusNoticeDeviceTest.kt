package com.example.offring

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.SystemAppClock
import com.example.offring.platform.AndroidStatusNotices
import com.example.offring.platform.NoticeBootReceiver
import com.example.offring.platform.NoticeRestore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** D-45 sobre el NotificationManager real: aviso fijo, vuelve tras retirarse y sobrevive al reinicio. */
@RunWith(AndroidJUnit4::class)
class StatusNoticeDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val packages = context.packageManager
    private val boot = ComponentName(context, NoticeBootReceiver::class.java)
    private val notices = AndroidStatusNotices(context, SystemAppClock)
    private val on = FilterSettings(welcomed = true, confirmed = true, enabled = true, noticesEnabled = true)
    private val off = on.copy(noticesEnabled = false)

    @Before
    fun grantNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        assumeTrue("Avisos bloqueados en este dispositivo", notices.permissionGranted())
    }

    @After
    fun turnOff() {
        notices.update(off, RoleStatus.HELD, System.currentTimeMillis())
    }

    private fun posted(): StatusBarNotification? =
        manager.activeNotifications.firstOrNull { it.id == AndroidStatusNotices.NOTIFICATION_ID }

    /** NotificationManagerService publica y retira de forma asíncrona. */
    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return true
            SystemClock.sleep(50)
        }
        return condition()
    }

    @Test
    fun noticeIsOngoingAndBootRestoreFollowsTheSetting() {
        notices.update(on, RoleStatus.HELD, System.currentTimeMillis())
        assertTrue("No se publicó el aviso", waitUntil { posted() != null })
        val notification = posted()!!.notification
        assertTrue("El aviso debe ser fijo", notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull("Sin intent de retiro no podría volver a publicarse", notification.deleteIntent)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, packages.getComponentEnabledSetting(boot))

        notices.update(off, RoleStatus.HELD, System.currentTimeMillis())
        assertTrue("Apagarlo debe retirarlo", waitUntil { posted() == null })
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, packages.getComponentEnabledSetting(boot))
    }

    @Test
    fun removedNoticeIsPostedAgainWhileEnabled() = runBlocking {
        notices.update(on, RoleStatus.HELD, System.currentTimeMillis())
        assertTrue(waitUntil { posted() != null })
        // Equivale a deslizarlo en Android 14+: Android lo retira y envía el intent de retiro.
        manager.cancel(AndroidStatusNotices.NOTIFICATION_ID)
        assertTrue(waitUntil { posted() == null })

        assertTrue(NoticeRestore.restore(notices, { on }, { RoleStatus.HELD }, SystemAppClock))
        assertTrue("Debe volver mientras siga activado", waitUntil { posted() != null })
    }

    @Test
    fun removedNoticeStaysAwayOnceTurnedOff() = runBlocking {
        notices.update(on, RoleStatus.HELD, System.currentTimeMillis())
        assertTrue(waitUntil { posted() != null })
        manager.cancel(AndroidStatusNotices.NOTIFICATION_ID)

        NoticeRestore.restore(notices, { off }, { RoleStatus.HELD }, SystemAppClock)
        SystemClock.sleep(500)
        assertNull(posted())
    }
}
