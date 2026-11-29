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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines WHERE archivedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines")
    fun observeAll(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines WHERE archivedAt IS NULL")
    suspend fun getActive(): List<Medicine>

    @Query("SELECT * FROM medicines")
    suspend fun getAll(): List<Medicine>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun get(id: Long): Medicine?

    @Insert
    suspend fun insert(m: Medicine): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Medicine>)

    @Update
    suspend fun update(m: Medicine)

    @Query("DELETE FROM medicines")
    suspend fun deleteAll()
}

@Dao
interface DoseLogDao {
    @Query("SELECT * FROM dose_logs WHERE scheduledAt >= :from AND scheduledAt < :to")
    fun observeRange(from: Long, to: Long): Flow<List<DoseLog>>

    @Query("SELECT * FROM dose_logs WHERE scheduledAt >= :from AND scheduledAt < :to")
    suspend fun getRange(from: Long, to: Long): List<DoseLog>

    @Query("SELECT * FROM dose_logs")
    suspend fun getAll(): List<DoseLog>

    @Query("SELECT * FROM dose_logs WHERE id = :id")
    suspend fun get(id: Long): DoseLog?

    @Query("SELECT * FROM dose_logs WHERE medicineId = :medicineId AND scheduledAt = :time")
    suspend fun find(medicineId: Long, time: Long): DoseLog?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: DoseLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<DoseLog>)

    @Update
    suspend fun update(log: DoseLog)

    @Query("SELECT * FROM dose_logs WHERE status = 'PENDING'")
    suspend fun getPending(): List<DoseLog>

    @Query("SELECT * FROM dose_logs WHERE status = 'PENDING' AND medicineId = :medicineId")
    suspend fun getPendingFor(medicineId: Long): List<DoseLog>

    @Query("DELETE FROM dose_logs")
    suspend fun deleteAll()
}

/** 1.0.2 -> 1.0.3: pill stock tracking. */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE medicines ADD COLUMN stock REAL")
        db.execSQL("ALTER TABLE medicines ADD COLUMN stockPerDose REAL NOT NULL DEFAULT 1.0")
        db.execSQL("ALTER TABLE medicines ADD COLUMN lowStockThreshold REAL NOT NULL DEFAULT 5.0")
        db.execSQL("ALTER TABLE medicines ADD COLUMN lowStockWarned INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [Medicine::class, DoseLog::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicines(): MedicineDao
    abstract fun logs(): DoseLogDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "medclock.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
