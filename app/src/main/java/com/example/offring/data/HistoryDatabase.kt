package com.example.offring.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.offring.domain.StatsSlots
import kotlinx.coroutines.flow.Flow

/**
 * Evento del historial opcional. La tabla conserva el nombre y las columnas del esquema 1 para que
 * una instalación anterior siga abriendo su base sin migraciones destructivas.
 */
@Entity(tableName = "call_log")
data class RejectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "phoneNumber") val number: String,
    @ColumnInfo(name = "timestampMillis") val timestampMillis: Long,
    @ColumnInfo(name = "reason") val reason: String,
)

/**
 * Total de rechazos de un cuarto de hora UTC (D-46). Sin número ni motivo: solo alimenta las
 * estadísticas y se conserva después de la purga de 30 días, hasta que el usuario borra el historial.
 */
@Entity(tableName = "rejection_totals")
data class RejectionTotalEntity(
    @PrimaryKey @ColumnInfo(name = "slot") val slot: Long,
    @ColumnInfo(name = "calls") val calls: Int,
)

@Dao
interface RejectionDao {
    @Insert
    suspend fun insert(entity: RejectionEntity): Long

    @Query("SELECT * FROM call_log ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<RejectionEntity>>

    @Query("SELECT * FROM call_log WHERE id = :id")
    suspend fun find(id: Int): RejectionEntity?

    @Query("DELETE FROM call_log WHERE timestampMillis < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM call_log WHERE id = :id")
    suspend fun delete(id: Int): Int

    @Query("DELETE FROM call_log")
    suspend fun deleteAll(): Int

    @Query("SELECT COUNT(*) FROM call_log")
    suspend fun count(): Int
}

@Dao
interface RejectionTotalsDao {
    /** Suma un rechazo a su cuarto de hora. Sin UPSERT: Android 10 trae SQLite 3.22. */
    @Query(
        "INSERT OR REPLACE INTO rejection_totals (slot, calls) VALUES " +
            "(:slot, COALESCE((SELECT calls FROM rejection_totals WHERE slot = :slot), 0) + 1)",
    )
    suspend fun increment(slot: Long)

    @Query("UPDATE rejection_totals SET calls = calls - 1 WHERE slot = :slot AND calls > 0")
    suspend fun decrement(slot: Long): Int

    @Query("DELETE FROM rejection_totals WHERE slot = :slot AND calls <= 0")
    suspend fun deleteIfEmpty(slot: Long): Int

    @Query("SELECT * FROM rejection_totals ORDER BY slot")
    fun observeAll(): Flow<List<RejectionTotalEntity>>

    @Query("DELETE FROM rejection_totals")
    suspend fun deleteAll(): Int
}

@Database(entities = [RejectionEntity::class, RejectionTotalEntity::class], version = 2, exportSchema = true)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun rejections(): RejectionDao
    abstract fun totals(): RejectionTotalsDao

    companion object {
        const val FILE_NAME = "offring_database"

        /**
         * 1.3.0: crea los totales de las estadísticas a partir de los eventos que ya estaban guardados,
         * para que no empiecen en cero. No borra ni cambia el historial.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rejection_totals` " +
                        "(`slot` INTEGER NOT NULL, `calls` INTEGER NOT NULL, PRIMARY KEY(`slot`))",
                )
                val slot = "timestampMillis / ${StatsSlots.SLOT_MILLIS}"
                db.execSQL("INSERT INTO rejection_totals (slot, calls) SELECT $slot, COUNT(*) FROM call_log GROUP BY $slot")
            }
        }

        fun create(context: Context): HistoryDatabase =
            Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
