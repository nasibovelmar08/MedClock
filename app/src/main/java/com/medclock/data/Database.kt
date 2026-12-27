package com.medclock.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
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

    @Query("SELECT COUNT(*) FROM medicines WHERE profileId = :profileId AND archivedAt IS NULL")
    suspend fun countActiveFor(profileId: Long): Int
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

    @Query("SELECT * FROM dose_logs WHERE medicineId = :medicineId AND status = 'TAKEN' ORDER BY scheduledAt DESC LIMIT 1")
    suspend fun lastTaken(medicineId: Long): DoseLog?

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

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    fun observeAll(): Flow<List<Profile>>

    @Query("SELECT * FROM profiles ORDER BY id")
    suspend fun getAll(): List<Profile>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: Long): Profile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(p: Profile): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Profile>)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM profiles")
    suspend fun deleteAll()
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM health_entries WHERE profileId = :profileId ORDER BY time DESC")
    fun observeFor(profileId: Long): Flow<List<HealthEntry>>

    @Query("SELECT * FROM health_entries WHERE profileId = :profileId AND time >= :from AND time < :to ORDER BY time")
    suspend fun getRange(profileId: Long, from: Long, to: Long): List<HealthEntry>

    @Query("SELECT * FROM health_entries")
    suspend fun getAll(): List<HealthEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(e: HealthEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<HealthEntry>)

    @Delete
    suspend fun delete(e: HealthEntry)

    @Query("DELETE FROM health_entries")
    suspend fun deleteAll()

    @Query("DELETE FROM health_entries WHERE profileId = :profileId")
    suspend fun deleteFor(profileId: Long)
}

@Dao
interface AppointmentDao {
    @Query("SELECT * FROM appointments WHERE profileId = :profileId ORDER BY time")
    fun observeFor(profileId: Long): Flow<List<Appointment>>

    @Query("SELECT * FROM appointments")
    suspend fun getAll(): List<Appointment>

    @Query("SELECT * FROM appointments WHERE id = :id")
    suspend fun get(id: Long): Appointment?

    @Query("SELECT * FROM appointments WHERE done = 0 AND time > :now")
    suspend fun getUpcoming(now: Long): List<Appointment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(a: Appointment): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Appointment>)

    @Delete
    suspend fun delete(a: Appointment)

    @Query("DELETE FROM appointments")
    suspend fun deleteAll()

    @Query("DELETE FROM appointments WHERE profileId = :profileId")
    suspend fun deleteFor(profileId: Long)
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

private fun createV3Tables(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`name` TEXT NOT NULL, `color` INTEGER NOT NULL)",
    )
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `health_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`profileId` INTEGER NOT NULL, `time` INTEGER NOT NULL, `type` TEXT NOT NULL, `v1` REAL, `v2` REAL, " +
            "`note` TEXT NOT NULL)",
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_health_entries_profileId` ON `health_entries` (`profileId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_health_entries_time` ON `health_entries` (`time`)")
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `appointments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`profileId` INTEGER NOT NULL, `time` INTEGER NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, " +
            "`note` TEXT NOT NULL, `remindMinutes` INTEGER NOT NULL, `done` INTEGER NOT NULL)",
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_profileId` ON `appointments` (`profileId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_time` ON `appointments` (`time`)")
}

/** 1.0.6 -> 1.0.7: profiles, health diary, visits, as-needed medicines, dose steps, meal anchors, spacing. */
private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE medicines ADD COLUMN profileId INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE medicines ADD COLUMN asNeeded INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE medicines ADD COLUMN minIntervalHours INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE medicines ADD COLUMN maxPerDay INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE medicines ADD COLUMN doseSteps TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE medicines ADD COLUMN anchors TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE medicines ADD COLUMN spacing TEXT NOT NULL DEFAULT ''")
        createV3Tables(db)
        db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color) VALUES (1, '', 0)")
    }
}

/** 1.0.7 -> 1.0.8: photo of the pill, time zone of "every N hours" medicines. */
private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE medicines ADD COLUMN pillPhotoPath TEXT")
        db.execSQL("ALTER TABLE medicines ADD COLUMN zoneId TEXT NOT NULL DEFAULT ''")
    }
}

/** 1.0.8 -> 1.0.9: own times for each day of the week. */
private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE medicines ADD COLUMN dayTimes TEXT NOT NULL DEFAULT ''")
    }
}

@Database(
    entities = [Medicine::class, DoseLog::class, Profile::class, HealthEntry::class, Appointment::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicines(): MedicineDao
    abstract fun logs(): DoseLogDao
    abstract fun profiles(): ProfileDao
    abstract fun health(): HealthDao
    abstract fun appointments(): AppointmentDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "medclock.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color) VALUES (1, '', 0)")
                    }
                })
                .build()
    }
}
