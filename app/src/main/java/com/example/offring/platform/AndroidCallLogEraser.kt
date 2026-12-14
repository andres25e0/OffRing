package com.example.offring.platform

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.provider.CallLog
import android.util.Log
import androidx.core.content.PermissionChecker
import com.example.offring.BuildConfig
import com.example.offring.domain.CallLogEraser
import com.example.offring.domain.CallLogQuery
import com.example.offring.service.CallFilterService

/**
 * OP-05. Borra del registro de Android las llamadas bloqueadas por [CallFilterService]. Solo usa
 * WRITE_CALL_LOG: la app nunca consulta el registro (READ_CALL_LOG sigue excluido del manifiesto).
 */
class AndroidCallLogEraser(context: Context) : CallLogEraser {
    private val appContext = context.applicationContext
    private val componentNames = ComponentName(appContext, CallFilterService::class.java).let {
        listOf(it.flattenToString(), it.flattenToShortString()).distinct()
    }

    /**
     * PermissionChecker también consulta la operación de AppOps: en MIUI y HyperOS el permiso puede
     * figurar como concedido mientras la capa de Xiaomi lo deniega, y entonces Android ignora el
     * borrado sin avisar (devuelve 0 filas). Así la app lo muestra como «falta el permiso».
     */
    override fun permitted(): Boolean =
        PermissionChecker.checkSelfPermission(appContext, Manifest.permission.WRITE_CALL_LOG) == PermissionChecker.PERMISSION_GRANTED

    override fun eraseRejectedSince(sinceMillis: Long): Int {
        val (selection, args) = CallLogQuery.rejectedBy(componentNames, sinceMillis)
        val deleted = appContext.contentResolver.delete(CallLog.Calls.CONTENT_URI, selection, args)
        // Solo depuración y sin datos de la llamada: cuántas filas se borraron.
        if (BuildConfig.DEBUG) Log.d(LOG_TAG, "erase deleted=$deleted")
        return deleted
    }

    private companion object {
        const val LOG_TAG = "OffRingCallLog"
    }
}
