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

@Dao
interface RejectionDao {
    @Insert
    suspend fun insert(entity: RejectionEntity): Long

    @Query("SELECT * FROM call_log ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<RejectionEntity>>

    @Query("DELETE FROM call_log WHERE timestampMillis < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM call_log WHERE id = :id")
    suspend fun delete(id: Int): Int

    @Query("DELETE FROM call_log")
    suspend fun deleteAll(): Int

    @Query("SELECT COUNT(*) FROM call_log")
    suspend fun count(): Int
}

@Database(entities = [RejectionEntity::class], version = 1, exportSchema = true)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun rejections(): RejectionDao

    companion object {
        const val FILE_NAME = "offring_database"

        fun create(context: Context): HistoryDatabase =
            Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, FILE_NAME).build()
    }
}
