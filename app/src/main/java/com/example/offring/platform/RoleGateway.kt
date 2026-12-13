package com.example.offring.platform

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import com.example.offring.domain.RoleStatus

/** Acceso al rol separado de la interfaz para probar cancelación, pérdida del rol y errores. */
interface RoleGateway {
    fun status(): RoleStatus
}

/**
 * RoleManager.ROLE_CALL_SCREENING (Android 10+). Primero isRoleAvailable y después isRoleHeld;
 * el resultado de la solicitud nunca se da por bueno sin volver a consultar isRoleHeld.
 */
class AndroidRoleGateway(context: Context) : RoleGateway {
    private val appContext = context.applicationContext

    private fun manager(): RoleManager? = appContext.getSystemService(RoleManager::class.java)

    override fun status(): RoleStatus = try {
        val manager = manager()
        when {
            manager == null || !manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) -> RoleStatus.UNAVAILABLE
            manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) -> RoleStatus.HELD
            else -> RoleStatus.NOT_HELD
        }
    } catch (_: RuntimeException) {
        RoleStatus.ERROR
    }

    /** Intent del diálogo oficial de Android. null si el rol no existe o el sistema no lo ofrece. */
    fun createRequestIntent(): Intent? = try {
        val manager = manager()
        if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else {
            null
        }
    } catch (_: RuntimeException) {
        null
    }
}
