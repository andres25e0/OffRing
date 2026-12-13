package com.example.offring.platform

import com.example.offring.domain.FaultCode
import com.example.offring.domain.FaultReporter
import java.io.File

/** Último código técnico (CT-07). Sin número, hora de llamada, contador ni traza. */
interface FaultStore : FaultReporter {
    fun last(): FaultCode?
    fun clear()
}

/** Archivo en noBackupFilesDir: nunca entra en copias de seguridad ni transferencias. */
class FileFaultStore(directory: File) : FaultStore {
    private val file = File(directory, "last_fault")

    @Synchronized
    override fun report(code: FaultCode) {
        runCatching { file.writeText(code.name) }
    }

    @Synchronized
    override fun last(): FaultCode? = runCatching {
        if (!file.exists()) return null
        val text = file.readText().trim()
        FaultCode.entries.firstOrNull { it.name == text }
    }.getOrNull()

    @Synchronized
    override fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }
}
