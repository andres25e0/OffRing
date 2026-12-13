package com.example.offring

import android.Manifest
import android.content.ComponentName
import android.content.ContentValues
import android.provider.CallLog
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.offring.domain.CallLogQuery
import com.example.offring.platform.AndroidCallLogEraser
import com.example.offring.service.CallFilterService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * OP-05 contra el proveedor real del registro de llamadas de Android. Las filas de prueba usan números
 * ficticios 555 y se crean y retiran con la identidad del shell; el borrado se ejecuta con la identidad
 * de la app, que solo puede tener WRITE_CALL_LOG (READ_CALL_LOG está excluido del manifiesto).
 */
@RunWith(AndroidJUnit4::class)
class CallLogEraserDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val automation = instrumentation.uiAutomation
    private val resolver = context.contentResolver
    private val component = ComponentName(context, CallFilterService::class.java)
    private val since = System.currentTimeMillis()

    private class Row(val number: String, val date: Long, val component: String?, val reason: Int, val type: Int)

    private val rows = listOf(
        // Se borran: rechazos de OffRing desde la activación, con el nombre de componente completo o corto.
        Row("5559990001", since + 1_000, component.flattenToString(), CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE, CallLog.Calls.BLOCKED_TYPE),
        Row("5559990002", since + 2_000, component.flattenToShortString(), CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE, CallLog.Calls.BLOCKED_TYPE),
        // Se conservan: anterior a la activación, bloqueada por otra app, llamada que sonó y fila sin motivo de filtrado.
        Row("5559990003", since - 60_000, component.flattenToString(), CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE, CallLog.Calls.BLOCKED_TYPE),
        Row("5559990004", since + 3_000, "com.example.otra/.Filtro", CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE, CallLog.Calls.BLOCKED_TYPE),
        Row("5559990005", since + 4_000, null, CallLog.Calls.BLOCK_REASON_NOT_BLOCKED, CallLog.Calls.MISSED_TYPE),
        Row("5559990006", since + 5_000, component.flattenToString(), CallLog.Calls.BLOCK_REASON_NOT_BLOCKED, CallLog.Calls.MISSED_TYPE),
    )
    private val numbers = rows.map { it.number }.toTypedArray()
    private val byNumber = "${CallLog.Calls.NUMBER} IN (${numbers.joinToString(",") { "?" }})"

    private fun <T> asShell(block: () -> T): T {
        automation.adoptShellPermissionIdentity(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)
        try {
            return block()
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private fun remainingTestNumbers(): Set<String> = asShell {
        resolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER), byNumber, numbers, null)!!.use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
    }

    @Before
    fun insertTestRows() {
        asShell {
            resolver.delete(CallLog.Calls.CONTENT_URI, byNumber, numbers)
            rows.forEach { row ->
                val values = ContentValues().apply {
                    put(CallLog.Calls.NUMBER, row.number)
                    put(CallLog.Calls.DATE, row.date)
                    put(CallLog.Calls.DURATION, 0)
                    put(CallLog.Calls.TYPE, row.type)
                    put(CallLog.Calls.NEW, 0)
                    put(CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.PRESENTATION_ALLOWED)
                    put(CallLog.Calls.BLOCK_REASON, row.reason)
                    put(CallLog.Calls.CALL_SCREENING_COMPONENT_NAME, row.component)
                    put(CallLog.Calls.CALL_SCREENING_APP_NAME, row.component?.let { "Prueba" })
                }
                resolver.insert(CallLog.Calls.CONTENT_URI, values)
            }
        }
        assertEquals(numbers.toSet(), remainingTestNumbers())
    }

    @After
    fun removeTestRows() {
        asShell { resolver.delete(CallLog.Calls.CONTENT_URI, byNumber, numbers) }
    }

    @Test
    fun queryColumnsMatchTheAndroidContract() {
        assertEquals(CallLog.Calls.DATE, CallLogQuery.COLUMN_DATE)
        assertEquals(CallLog.Calls.BLOCK_REASON, CallLogQuery.COLUMN_BLOCK_REASON)
        assertEquals(CallLog.Calls.CALL_SCREENING_COMPONENT_NAME, CallLogQuery.COLUMN_SCREENING_COMPONENT)
        assertEquals(CallLog.Calls.BLOCK_REASON_CALL_SCREENING_SERVICE, CallLogQuery.BLOCK_REASON_CALL_SCREENING_SERVICE)
    }

    @Test
    fun withWriteOnlyPermissionTheAppErasesOnlyItsOwnRejectionsAndCannotRead() {
        automation.grantRuntimePermission(context.packageName, Manifest.permission.WRITE_CALL_LOG)
        val eraser = AndroidCallLogEraser(context)
        assertTrue(eraser.permitted())

        // Sin READ_CALL_LOG la app no puede consultar el registro aunque pueda borrar.
        val readBlocked = try {
            resolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER), byNumber, numbers, null).use { it == null || it.count == 0 }
        } catch (_: SecurityException) {
            true
        }
        assertTrue("La app pudo leer el registro de llamadas", readBlocked)

        assertEquals(2, eraser.eraseRejectedSince(since))
        assertEquals(setOf("5559990003", "5559990004", "5559990005", "5559990006"), remainingTestNumbers())
        // Un segundo intento no encuentra nada más.
        assertEquals(0, eraser.eraseRejectedSince(since))
    }
}
