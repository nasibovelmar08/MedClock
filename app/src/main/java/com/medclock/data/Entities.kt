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
    /** TIMES = fixed times of day, INTERVAL = every N hours, ANCHOR = tied to meals and sleep */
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
    /** Units left; null = stock is not tracked */
    val stock: Double? = null,
    /** Units used per intake, e.g. 0.5 tablet */
    val stockPerDose: Double = 1.0,
    /** Warn when stock falls to this amount */
    val lowStockThreshold: Double = 5.0,
    /** A low stock warning was already shown for the current stock */
    val lowStockWarned: Boolean = false,
    // --- 1.0.7 ---
    val profileId: Long = 1,
    /** Taken only when needed: no schedule, no reminders */
    val asNeeded: Boolean = false,
    /** For as-needed: hours to wait between doses, 0 = no limit */
    val minIntervalHours: Int = 0,
    /** For as-needed: doses a day at most, 0 = no limit */
    val maxPerDay: Int = 0,
    /** Dose changes over time: "epochDay|dose;epochDay|dose" */
    val doseSteps: String = "",
    /** For TYPE_ANCHOR: "BREAKFAST:-30,DINNER:0" (minutes from the meal / sleep time) */
    val anchors: String = "",
    /** Spacing rules set by the person: "otherMedicineId:hours,..." */
    val spacing: String = "",
    // --- 1.0.8 ---
    /** Photo of the pill itself; photoPath is the package */
    val pillPhotoPath: String? = null,
    /** For TYPE_INTERVAL: the zone the first dose time was set in; empty = set before 1.0.8 */
    val zoneId: String = "",
    // --- 1.0.9 ---
    /** For TYPE_TIMES: own times per weekday, "0=08:00,20:00;5=10:00" (0 = Monday); empty = the same times every day */
    val dayTimes: String = "",
) {
    companion object {
        const val TYPE_TIMES = "TIMES"
        const val TYPE_INTERVAL = "INTERVAL"
        const val TYPE_ANCHOR = "ANCHOR"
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

/** A person whose medicines are kept on this phone. Profile 1 always exists. */
@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Empty for the first profile: shown as "Me" in the chosen language */
    val name: String = "",
    val color: Int = 0,
)

/** A health diary record: blood pressure, sugar, temperature, pulse, weight or a note. */
@Entity(tableName = "health_entries", indices = [Index("profileId"), Index("time")])
data class HealthEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val time: Long,
    val type: String,
    val v1: Double? = null,
    val v2: Double? = null,
    val note: String = "",
) {
    companion object {
        const val BP = "BP"
        const val SUGAR = "SUGAR"
        const val TEMP = "TEMP"
        const val PULSE = "PULSE"
        const val WEIGHT = "WEIGHT"
        const val SIDE = "SIDE"
        val TYPES = listOf(BP, SUGAR, TEMP, PULSE, WEIGHT, SIDE)
    }
}

/** A doctor visit or a medical test. */
@Entity(tableName = "appointments", indices = [Index("profileId"), Index("time")])
data class Appointment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val time: Long,
    val kind: String = VISIT,
    val title: String,
    val note: String = "",
    /** Remind this many minutes before; 0 = no reminder */
    val remindMinutes: Int = 60,
    val done: Boolean = false,
) {
    companion object {
        const val VISIT = "VISIT"
        const val TEST = "TEST"
    }
}
