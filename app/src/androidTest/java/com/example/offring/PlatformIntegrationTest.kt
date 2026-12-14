package com.example.offring

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.offring.data.DataStoreSettingsRepository
import com.example.offring.data.HistoryDatabase
import com.example.offring.data.RejectionEntity
import com.example.offring.domain.Decision
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.Presentation
import com.example.offring.domain.RoleStatus
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.StatsSlots
import com.example.offring.platform.AndroidRoleGateway
import com.example.offring.platform.NoticeBootReceiver
import com.example.offring.service.TelecomCallMapper
import com.example.offring.service.TelecomResponses
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** PR-03, RF-02 y RF-06 comprobados sobre el APK instalado, no sobre el código fuente. */
@RunWith(AndroidJUnit4::class)
class ManifestAuditTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val pm = context.packageManager

    @Test
    fun installedPackageRequestsOnlyNotificationsCallLogWriteAndBoot() {
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions.orEmpty().toSet()
        // WRITE_CALL_LOG solo para OP-05 (opcional); la lectura del registro sigue prohibida.
        // RECEIVE_BOOT_COMPLETED solo para restaurar el aviso fijo (D-45), con su receptor deshabilitado de fábrica.
        val allowed = setOf(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.RECEIVE_BOOT_COMPLETED,
            "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        assertTrue("Permisos inesperados: ${requested - allowed}", (requested - allowed).isEmpty())
        val forbidden = listOf(
            Manifest.permission.INTERNET, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_PHONE_STATE, Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_SMS, Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.SYSTEM_ALERT_WINDOW, Manifest.permission.WAKE_LOCK, Manifest.permission.FOREGROUND_SERVICE,
            Manifest.permission.SCHEDULE_EXACT_ALARM,
        )
        forbidden.forEach { assertFalse(it, it in requested) }
    }

    @Test
    fun bootReceiverIsPrivateAndDisabledByDefault() {
        val component = ComponentName(context, NoticeBootReceiver::class.java)
        @Suppress("DEPRECATION")
        val receiver = pm.getReceiverInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertFalse(receiver.exported)
        // Valor del manifiesto, no el estado actual: solo se habilita mientras el aviso está activado.
        assertFalse(receiver.enabled)
    }

    @Test
    fun screeningServiceIsDeclaredForTelecomOnly() {
        val services = pm.queryIntentServices(
            Intent(CallScreeningService.SERVICE_INTERFACE).setPackage(context.packageName),
            PackageManager.GET_META_DATA,
        )
        val service = services.single().serviceInfo
        assertEquals("com.example.offring.service.CallFilterService", service.name)
        assertTrue(service.exported)
        assertEquals(Manifest.permission.BIND_SCREENING_SERVICE, service.permission)
    }

    @Test
    fun backupIsDisabledAndNoAccessibilityOrAdminComponentsExist() {
        val app = pm.getApplicationInfo(context.packageName, 0)
        assertEquals(0, app.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS)
        val permissions = info.services.orEmpty().map { it.permission } + info.receivers.orEmpty().map { it.permission }
        assertFalse(Manifest.permission.BIND_ACCESSIBILITY_SERVICE in permissions)
        assertFalse(Manifest.permission.BIND_DEVICE_ADMIN in permissions)
    }

    @Test
    fun callScreeningRoleIsAvailableAndReadable() {
        val roles = context.getSystemService(RoleManager::class.java)
        assertTrue(roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING))
        val status = AndroidRoleGateway(context).status()
        assertTrue(status == RoleStatus.HELD || status == RoleStatus.NOT_HELD)
    }
}

@RunWith(AndroidJUnit4::class)
class TelecomResponseTest {
    @Test
    fun rejectionDisallowsAndRejectsWithoutSilencing() {
        val response = TelecomResponses.build(Decision.reject(DecisionReason.UNSAVED_NUMBER))
        assertTrue(response.disallowCall)
        assertTrue(response.rejectCall)
        assertTrue(response.skipNotification)
        assertFalse(response.silenceCall)
    }

    @Test
    fun allowanceLeavesTheCallUntouched() {
        val response = TelecomResponses.build(Decision.allow(DecisionReason.FILTER_OFF))
        assertFalse(response.disallowCall)
        assertFalse(response.rejectCall)
        assertFalse(response.skipNotification)
        assertFalse(response.silenceCall)
        assertFalse(response.skipCallLog)
    }

    @Test
    fun presentationMappingTreatsMissingValuesAsVisible() {
        assertEquals(Presentation.NOT_REPORTED, TelecomCallMapper.presentation(0))
        assertEquals(Presentation.ALLOWED, TelecomCallMapper.presentation(android.telecom.TelecomManager.PRESENTATION_ALLOWED))
        assertEquals(Presentation.RESTRICTED, TelecomCallMapper.presentation(android.telecom.TelecomManager.PRESENTATION_RESTRICTED))
        assertEquals(Presentation.UNKNOWN, TelecomCallMapper.presentation(android.telecom.TelecomManager.PRESENTATION_UNKNOWN))
        assertEquals(Presentation.PAYPHONE, TelecomCallMapper.presentation(android.telecom.TelecomManager.PRESENTATION_PAYPHONE))
        assertTrue(Call.Details.DIRECTION_INCOMING != Call.Details.DIRECTION_OUTGOING)
    }
}

/** Room real sobre SQLite del dispositivo (en memoria): orden, retención y borrado. */
@RunWith(AndroidJUnit4::class)
class HistoryDatabaseTest {
    @Test
    fun daoOrdersPurgesAndDeletes() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HistoryDatabase::class.java).build()
        val dao = db.rejections()
        dao.insert(RejectionEntity(number = "+525512345678", timestampMillis = 1_000, reason = "UNSAVED_NUMBER"))
        dao.insert(RejectionEntity(number = "+525512345679", timestampMillis = 3_000, reason = "UNSAVED_NUMBER"))
        dao.insert(RejectionEntity(number = "+525512345670", timestampMillis = 2_000, reason = "AREA_CODE_BLOCKED"))
        assertEquals(listOf(3_000L, 2_000L, 1_000L), dao.observeAll().first().map { it.timestampMillis })
        assertEquals(1, dao.deleteOlderThan(1_500))
        val newest = dao.observeAll().first().first()
        assertEquals(1, dao.delete(newest.id))
        assertEquals(1, dao.count())
        assertEquals(1, dao.deleteAll())
        assertEquals(0, dao.count())
        db.close()
    }

    /** D-46 en el SQLite del dispositivo: suma sin UPSERT (Android 10 trae SQLite 3.22), resta y borrado. */
    @Test
    fun totalsAddSubtractAndClear() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HistoryDatabase::class.java).build()
        val totals = db.totals()
        totals.increment(7)
        totals.increment(7)
        totals.increment(9)
        assertEquals(listOf(7L to 2, 9L to 1), totals.observeAll().first().map { it.slot to it.calls })
        assertEquals(1, totals.decrement(9))
        assertEquals(1, totals.deleteIfEmpty(9))
        assertEquals(0, totals.decrement(9))
        assertEquals(0, totals.deleteIfEmpty(7))
        assertEquals(1, totals.deleteAll())
        assertTrue(totals.observeAll().first().isEmpty())
        db.close()
    }
}

/**
 * 1.2.0 → 1.3.0: la base del historial gana los totales sin perder registros. Se crea un archivo
 * con el esquema 1 tal como lo dejó 1.2.0 (app/schemas/…/1.json) y se abre con la base actual, igual
 * que en un teléfono que se actualiza: Room aplica MIGRATION_1_2 y valida el esquema resultante.
 * No usa MigrationTestHelper: room-testing 2.8.5 lee los JSON con kotlinx-serialization 1.8 y la app
 * trae la 1.7.3 por savedstate, lo que en el dispositivo termina en AbstractMethodError.
 */
@RunWith(AndroidJUnit4::class)
class HistoryMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val name = "migracion-${System.nanoTime()}"

    @After
    fun deleteFile() {
        context.deleteDatabase(name)
    }

    @Test
    fun version1RecordsAreKeptAndCountedInTheNewTotals() {
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).apply {
            execSQL("CREATE TABLE IF NOT EXISTS `call_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `phoneNumber` TEXT NOT NULL, `timestampMillis` INTEGER NOT NULL, `reason` TEXT NOT NULL)")
            execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'df43b3b1d577de011826bf0b8c77e194')")
            execSQL("INSERT INTO call_log (phoneNumber, timestampMillis, reason) VALUES ('+525512345678', 1000, 'UNSAVED_NUMBER')")
            execSQL("INSERT INTO call_log (phoneNumber, timestampMillis, reason) VALUES ('+525512345678', 2000, 'UNSAVED_NUMBER')")
            execSQL("INSERT INTO call_log (phoneNumber, timestampMillis, reason) VALUES ('+525512345679', ${StatsSlots.SLOT_MILLIS * 5 + 10}, 'AREA_CODE_BLOCKED')")
            version = 1
            close()
        }
        val db = Room.databaseBuilder(context, HistoryDatabase::class.java, name)
            .addMigrations(HistoryDatabase.MIGRATION_1_2)
            .build()
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(2, sql.version)
            sql.query("SELECT COUNT(*) FROM call_log").use { cursor ->
                cursor.moveToFirst()
                assertEquals(3, cursor.getInt(0))
            }
            val totals = runBlocking { db.totals().observeAll().first() }
            assertEquals(listOf(0L to 2, 5L to 1), totals.map { it.slot to it.calls })
        } finally {
            db.close()
        }
    }
}

/** DataStore en el sistema de archivos de Android: escrituras consecutivas y archivo dañado. */
@RunWith(AndroidJUnit4::class)
class SettingsStoreDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun <T> withStore(file: File, block: suspend (DataStoreSettingsRepository) -> T): T = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            block(
                DataStoreSettingsRepository(
                    PreferenceDataStoreFactory.create(
                        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                        scope = scope,
                        produceFile = { file },
                    ),
                ),
            )
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun consecutiveWritesAndRestartKeepTheLastValue() {
        val file = File(context.cacheDir, "prueba-${System.nanoTime()}.preferences_pb")
        withStore(file) { repo ->
            repo.update(SettingsMutations::activate)
            repo.update { SettingsMutations.pause(it, 123_456L) }
            repo.update(SettingsMutations::resume)
            repo.update(SettingsMutations::deactivate)
        }
        val restored = withStore(file) { it.snapshot() }
        assertTrue(restored.confirmed)
        assertFalse(restored.enabled)
        assertEquals(0L, restored.pauseUntilMillis)
        file.delete()
    }

    @Test
    fun corruptFileFallsBackToTheSafeDefault() {
        val file = File(context.cacheDir, "danado-${System.nanoTime()}.preferences_pb")
        file.writeBytes(byteArrayOf(0x13, 0x37, 0x00, 0x7f, 0x2a))
        val restored = withStore(file) { it.snapshot() }
        assertFalse(restored.confirmed)
        assertFalse(restored.enabled)
        file.delete()
    }

    @Test
    fun resetKeepsTheHistoryEpochMovingForward() {
        val file = File(context.cacheDir, "reset-${System.nanoTime()}.preferences_pb")
        withStore(file) { repo ->
            repo.update { SettingsMutations.history(SettingsMutations.activate(it), true) }
            val before = repo.snapshot().historyEpoch
            repo.update(SettingsMutations::reset)
            val after = repo.snapshot()
            assertFalse(after.enabled)
            assertFalse(after.historyEnabled)
            assertTrue(after.historyEpoch > before)
        }
        file.delete()
    }
}
