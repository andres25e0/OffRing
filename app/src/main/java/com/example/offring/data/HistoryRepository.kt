package com.example.offring.data

import com.example.offring.domain.AppClock
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.HistoryPolicy
import com.example.offring.domain.Rejection
import com.example.offring.domain.RejectionRecorder
import com.example.offring.domain.RejectionSlot
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.StatsSlots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface HistoryRepository : RejectionRecorder {
    /** Eventos retenidos, del más reciente al más antiguo. Purga los de más de 30 días al consultar. */
    fun observe(): Flow<List<Rejection>>
    /** Totales sin número de las estadísticas (D-46). La purga de 30 días no los toca. */
    fun observeTotals(): Flow<List<RejectionSlot>>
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
 *
 * Cada evento suma uno a su total sin número en la misma transacción. Borrar un evento lo resta;
 * borrar todo, apagar el historial borrando lo anterior y restablecer vacían también los totales.
 */
class RoomHistoryRepository(
    private val settings: SettingsRepository,
    private val dao: () -> RejectionDao,
    private val clock: AppClock,
    private val totals: () -> RejectionTotalsDao,
    private val transaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) : HistoryRepository {
    private val mutex = Mutex()

    override fun observe(): Flow<List<Rejection>> = dao().observeAll()
        .onStart { purgeExpired() }
        .map { rows -> HistoryPolicy.visible(rows.map { it.toDomain() }, clock.nowMillis()) }

    override fun observeTotals(): Flow<List<RejectionSlot>> = totals().observeAll()
        .map { rows -> rows.map { RejectionSlot(it.slot, it.calls) } }

    override suspend fun purgeExpired() {
        mutex.withLock { dao().deleteOlderThan(HistoryPolicy.cutoff(clock.nowMillis())) }
    }

    override suspend fun record(number: String, timestampMillis: Long, reason: DecisionReason, captured: FilterSettings) {
        mutex.withLock {
            if (!HistoryPolicy.mayInsert(captured, settings.snapshot())) return
            transaction {
                dao().deleteOlderThan(HistoryPolicy.cutoff(clock.nowMillis()))
                dao().insert(RejectionEntity(number = number, timestampMillis = timestampMillis, reason = reason.name))
                totals().increment(StatsSlots.of(timestampMillis))
            }
        }
    }

    override suspend fun delete(id: Long) {
        mutex.withLock {
            transaction {
                val row = dao().find(id.toInt())
                if (row != null && dao().delete(row.id) > 0) {
                    val slot = StatsSlots.of(row.timestampMillis)
                    totals().decrement(slot)
                    totals().deleteIfEmpty(slot)
                }
            }
        }
    }

    override suspend fun deleteAll(): Int = mutex.withLock {
        settings.update(SettingsMutations::bumpHistoryEpoch)
        var deleted = 0
        transaction {
            deleted = dao().deleteAll()
            totals().deleteAll()
        }
        deleted
    }

    override suspend fun setEnabled(enabled: Boolean, deletePrevious: Boolean) {
        mutex.withLock {
            settings.update { SettingsMutations.history(it, enabled) }
            if (!enabled && deletePrevious) eraseAll()
        }
    }

    override suspend fun resetAll() {
        mutex.withLock {
            // Primero se apaga el filtro y se invalida toda escritura pendiente; luego se borra la base.
            settings.update(SettingsMutations::reset)
            eraseAll()
        }
    }

    private suspend fun eraseAll() = transaction {
        dao().deleteAll()
        totals().deleteAll()
    }

    private fun RejectionEntity.toDomain() = Rejection(
        id = id.toLong(),
        number = number,
        timestampMillis = timestampMillis,
        reason = DecisionReason.entries.firstOrNull { it.name == reason } ?: DecisionReason.UNSAVED_NUMBER,
    )
}
