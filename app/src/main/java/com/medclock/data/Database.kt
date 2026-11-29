package com.medclock.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines WHERE archivedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines")
    fun observeAll(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines WHERE archivedAt IS NULL")
    suspend fun getActive(): List<Medicine>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun get(id: Long): Medicine?

    @Insert
    suspend fun insert(m: Medicine): Long

    @Update
    suspend fun update(m: Medicine)
}

@Dao
interface DoseLogDao {
    @Query("SELECT * FROM dose_logs WHERE scheduledAt >= :from AND scheduledAt < :to")
    fun observeRange(from: Long, to: Long): Flow<List<DoseLog>>

    @Query("SELECT * FROM dose_logs WHERE id = :id")
    suspend fun get(id: Long): DoseLog?

    @Query("SELECT * FROM dose_logs WHERE medicineId = :medicineId AND scheduledAt = :time")
    suspend fun find(medicineId: Long, time: Long): DoseLog?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: DoseLog): Long

    @Update
    suspend fun update(log: DoseLog)

    @Query("SELECT * FROM dose_logs WHERE status = 'PENDING'")
    suspend fun getPending(): List<DoseLog>

    @Query("SELECT * FROM dose_logs WHERE status = 'PENDING' AND medicineId = :medicineId")
    suspend fun getPendingFor(medicineId: Long): List<DoseLog>
}

@Database(entities = [Medicine::class, DoseLog::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicines(): MedicineDao
    abstract fun logs(): DoseLogDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "medclock.db").build()
    }
}
