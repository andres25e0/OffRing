package com.example.offring.data

import com.example.offring.domain.AppClock
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.HistoryPolicy
import com.example.offring.domain.Rejection
import com.example.offring.domain.RejectionRecorder
import com.example.offring.domain.SettingsMutations
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface HistoryRepository : RejectionRecorder {
    /** Eventos retenidos, del más reciente al más antiguo. Purga los de más de 30 días al consultar. */
    fun observe(): Flow<List<Rejection>>
    suspend fun purgeExpired()
    suspend fun delete(id: Long)
    suspend fun deleteAll(): Int
    /** Cambia el consentimiento; al apagar, `deletePrevious` decide si se borra lo anterior (RV-18). */
    suspend fun setEnabled(enabled: Boolean, deletePrevious: Boolean)
    /** Restablecimiento completo: preferencias y eventos en la misma sección crítica. */
    suspend fun resetAll()
}

/**
 * Las escrituras, borrados y cambios de consentimiento comparten un Mutex. Borrar o cambiar el
 * consentimiento incrementa la época antes de tocar la base, así que una escritura capturada antes
 * no puede reaparecer después del borrado.
 */
class RoomHistoryRepository(
    private val settings: SettingsRepository,
    private val dao: () -> RejectionDao,
    private val clock: AppClock,
) : HistoryRepository {
    private val mutex = Mutex()

    override fun observe(): Flow<List<Rejection>> = dao().observeAll()
        .onStart { purgeExpired() }
        .map { rows -> HistoryPolicy.visible(rows.map { it.toDomain() }, clock.nowMillis()) }

    override suspend fun purgeExpired() {
        mutex.withLock { dao().deleteOlderThan(HistoryPolicy.cutoff(clock.nowMillis())) }
    }

    override suspend fun record(number: String, timestampMillis: Long, reason: DecisionReason, captured: FilterSettings) {
        mutex.withLock {
            if (!HistoryPolicy.mayInsert(captured, settings.snapshot())) return
            dao().deleteOlderThan(HistoryPolicy.cutoff(clock.nowMillis()))
            dao().insert(RejectionEntity(number = number, timestampMillis = timestampMillis, reason = reason.name))
        }
    }

    override suspend fun delete(id: Long) {
        mutex.withLock { dao().delete(id.toInt()) }
    }

    override suspend fun deleteAll(): Int = mutex.withLock {
        settings.update(SettingsMutations::bumpHistoryEpoch)
        dao().deleteAll()
    }

    override suspend fun setEnabled(enabled: Boolean, deletePrevious: Boolean) {
        mutex.withLock {
            settings.update { SettingsMutations.history(it, enabled) }
            if (!enabled && deletePrevious) dao().deleteAll()
        }
    }

    override suspend fun resetAll() {
        mutex.withLock {
            // Primero se apaga el filtro y se invalida toda escritura pendiente; luego se borra la base.
            settings.update(SettingsMutations::reset)
            dao().deleteAll()
        }
    }

    private fun RejectionEntity.toDomain() = Rejection(
        id = id.toLong(),
        number = number,
        timestampMillis = timestampMillis,
        reason = DecisionReason.entries.firstOrNull { it.name == reason } ?: DecisionReason.UNSAVED_NUMBER,
    )
}
