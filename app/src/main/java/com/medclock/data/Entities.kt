package com.medclock.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dose: String = "",
    val form: String = "Таблетка",
    val note: String = "",
    val photoPath: String? = null,
    /** TIMES = fixed times of day, INTERVAL = every N hours from a start time */
    val scheduleType: String = TYPE_TIMES,
    /** Comma separated "HH:mm" list, used for TYPE_TIMES */
    val times: String = "08:00",
    val intervalHours: Int = 8,
    val intervalStart: String = "08:00",
    /** bit 0 = Monday ... bit 6 = Sunday */
    val daysMask: Int = ALL_DAYS,
    /** epochDay */
    val startDate: Long = LocalDate.now().toEpochDay(),
    /** epochDay, inclusive; null = without end */
    val endDate: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val archivedAt: Long? = null,
) {
    companion object {
        const val TYPE_TIMES = "TIMES"
        const val TYPE_INTERVAL = "INTERVAL"
        const val ALL_DAYS = 0b1111111
    }
}

@Entity(
    tableName = "dose_logs",
    indices = [Index(value = ["medicineId", "scheduledAt"], unique = true), Index("scheduledAt")],
)
data class DoseLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val scheduledAt: Long,
    val status: String = PENDING,
    val actionAt: Long? = null,
    val renotifyCount: Int = 0,
) {
    companion object {
        const val PENDING = "PENDING"
        const val TAKEN = "TAKEN"
        const val SKIPPED = "SKIPPED"
        const val MISSED = "MISSED"
    }
}
