package com.medclock.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.medclock.App
import com.medclock.R
import com.medclock.alarm.DoseActions
import com.medclock.data.DoseLog
import com.medclock.data.Medicine
import com.medclock.data.Anchors
import com.medclock.data.Appointment
import com.medclock.data.HealthEntry
import com.medclock.data.Profile
import com.medclock.data.ProfileState
import com.medclock.data.Schedule
import com.medclock.data.Stock
import com.medclock.data.Travel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Backup to a single zip file: backup.json with all data plus the medicine photos. */
object Backup {
    private const val JSON_NAME = "backup.json"
    private const val PHOTOS = "photos/"
    private const val DRIVE_PACKAGE = "com.google.android.apps.docs"

    data class Result(val medicines: Int, val logs: Int)

    private fun JSONObject.optNullableLong(key: String): Long? = if (isNull(key) || !has(key)) null else getLong(key)
    private fun JSONObject.optNullableDouble(key: String): Double? = if (isNull(key) || !has(key)) null else getDouble(key)
    private fun JSONObject.optNullableString(key: String): String? = if (isNull(key) || !has(key)) null else getString(key)

    private fun medToJson(m: Medicine) = JSONObject().apply {
        put("id", m.id)
        put("name", m.name)
        put("dose", m.dose)
        put("form", m.form)
        put("note", m.note)
        put("photo", m.photoPath?.let { File(it).name } ?: JSONObject.NULL)
        put("pillPhoto", m.pillPhotoPath?.let { File(it).name } ?: JSONObject.NULL)
        put("scheduleType", m.scheduleType)
        put("times", m.times)
        put("intervalHours", m.intervalHours)
        put("intervalStart", m.intervalStart)
        put("daysMask", m.daysMask)
        put("startDate", m.startDate)
        put("endDate", m.endDate ?: JSONObject.NULL)
        put("createdAt", m.createdAt)
        put("archivedAt", m.archivedAt ?: JSONObject.NULL)
        put("stock", m.stock ?: JSONObject.NULL)
        put("stockPerDose", m.stockPerDose)
        put("lowStockThreshold", m.lowStockThreshold)
        put("lowStockWarned", m.lowStockWarned)
        put("profileId", m.profileId)
        put("asNeeded", m.asNeeded)
        put("minIntervalHours", m.minIntervalHours)
        put("maxPerDay", m.maxPerDay)
        put("doseSteps", m.doseSteps)
        put("anchors", m.anchors)
        put("spacing", m.spacing)
        put("zoneId", m.zoneId)
        put("dayTimes", m.dayTimes)
    }

    private fun profileToJson(p: Profile) = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("color", p.color)
    }

    private fun profileFromJson(o: JSONObject) = Profile(
        id = o.getLong("id"),
        name = o.optString("name", ""),
        color = o.optInt("color", 0),
    )

    private fun healthToJson(e: HealthEntry) = JSONObject().apply {
        put("id", e.id)
        put("profileId", e.profileId)
        put("time", e.time)
        put("type", e.type)
        put("v1", e.v1 ?: JSONObject.NULL)
        put("v2", e.v2 ?: JSONObject.NULL)
        put("note", e.note)
    }

    private fun healthFromJson(o: JSONObject) = HealthEntry(
        id = o.getLong("id"),
        profileId = o.optLong("profileId", 1L),
        time = o.getLong("time"),
        type = o.optString("type", HealthEntry.SIDE),
        v1 = o.optNullableDouble("v1"),
        v2 = o.optNullableDouble("v2"),
        note = o.optString("note", ""),
    )

    private fun visitToJson(a: Appointment) = JSONObject().apply {
        put("id", a.id)
        put("profileId", a.profileId)
        put("time", a.time)
        put("kind", a.kind)
        put("title", a.title)
        put("note", a.note)
        put("remindMinutes", a.remindMinutes)
        put("done", a.done)
    }

    private fun visitFromJson(o: JSONObject) = Appointment(
        id = o.getLong("id"),
        profileId = o.optLong("profileId", 1L),
        time = o.getLong("time"),
        kind = o.optString("kind", Appointment.VISIT),
        title = o.optString("title", ""),
        note = o.optString("note", ""),
        remindMinutes = o.optInt("remindMinutes", 60),
        done = o.optBoolean("done", false),
    )

    private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    private fun medFromJson(o: JSONObject, photoDir: File) = Medicine(
        id = o.getLong("id"),
        name = o.getString("name"),
        dose = o.optString("dose", ""),
        form = o.optString("form", "Таблетка"),
        note = o.optString("note", ""),
        photoPath = o.optNullableString("photo")?.let { File(photoDir, File(it).name) }
            ?.takeIf { it.exists() }?.absolutePath,
        pillPhotoPath = o.optNullableString("pillPhoto")?.let { File(photoDir, File(it).name) }
            ?.takeIf { it.exists() }?.absolutePath,
        scheduleType = o.optString("scheduleType", Medicine.TYPE_TIMES),
        times = o.optString("times", "08:00"),
        intervalHours = o.optInt("intervalHours", 8),
        intervalStart = o.optString("intervalStart", "08:00"),
        daysMask = o.optInt("daysMask", Medicine.ALL_DAYS),
        startDate = o.getLong("startDate"),
        endDate = o.optNullableLong("endDate"),
        createdAt = o.optLong("createdAt", 0L),
        archivedAt = o.optNullableLong("archivedAt"),
        stock = o.optNullableDouble("stock"),
        stockPerDose = o.optDouble("stockPerDose", 1.0),
        lowStockThreshold = o.optDouble("lowStockThreshold", 5.0),
        lowStockWarned = o.optBoolean("lowStockWarned", false),
        profileId = o.optLong("profileId", 1L),
        asNeeded = o.optBoolean("asNeeded", false),
        minIntervalHours = o.optInt("minIntervalHours", 0),
        maxPerDay = o.optInt("maxPerDay", 0),
        doseSteps = o.optString("doseSteps", ""),
        anchors = o.optString("anchors", ""),
        spacing = o.optString("spacing", ""),
        zoneId = o.optString("zoneId", ""),
        dayTimes = o.optString("dayTimes", ""),
    )

    private fun logToJson(l: DoseLog) = JSONObject().apply {
        put("id", l.id)
        put("medicineId", l.medicineId)
        put("scheduledAt", l.scheduledAt)
        put("status", l.status)
        put("actionAt", l.actionAt ?: JSONObject.NULL)
        put("renotifyCount", l.renotifyCount)
    }

    private fun logFromJson(o: JSONObject) = DoseLog(
        id = o.getLong("id"),
        medicineId = o.getLong("medicineId"),
        scheduledAt = o.getLong("scheduledAt"),
        status = o.optString("status", DoseLog.PENDING),
        actionAt = o.optNullableLong("actionAt"),
        renotifyCount = o.optInt("renotifyCount", 0),
    )

    suspend fun export(ctx: Context, uri: Uri): Result {
        val out = ctx.contentResolver.openOutputStream(uri) ?: error(Lang.wrap(ctx).getString(R.string.err_open_file))
        return out.use { write(ctx, it) }
    }

    /** A backup file in the app cache, ready to be sent to Google Drive or another app. */
    suspend fun exportToCache(ctx: Context): File {
        val dir = File(ctx.cacheDir, "backups").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "MedClock-backup-${java.time.LocalDate.now()}.zip")
        file.outputStream().use { write(ctx, it) }
        return file
    }

    /** Opens Google Drive to save [file]; without Drive, the usual list of apps. */
    fun sendToDrive(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        try {
            ctx.startActivity(Intent(send).setPackage(DRIVE_PACKAGE))
        } catch (_: ActivityNotFoundException) {
            ctx.startActivity(Intent.createChooser(send, null))
        }
    }

    private suspend fun write(ctx: Context, out: OutputStream): Result {
        val meds = App.db.medicines().getAll()
        val logs = App.db.logs().getAll()
        val root = JSONObject().apply {
            put("app", "MedClock")
            put("format", 1)
            put("exportedAt", System.currentTimeMillis())
            put("settings", JSONObject().apply {
                put("renotifyMinutes", Prefs.renotifyMinutes(ctx))
                put("maxRepeats", Prefs.maxRepeats(ctx))
                put("stockWarnDays", Stock.warnDays)
                put("travel", Travel.toJson())
                put("anchors", JSONObject().apply { Anchors.all().forEach { (k, v) -> put(k, v) } })
            })
            put("medicines", JSONArray().apply { meds.forEach { put(medToJson(it)) } })
            put("logs", JSONArray().apply { logs.forEach { put(logToJson(it)) } })
            put("profiles", JSONArray().apply { App.db.profiles().getAll().forEach { put(profileToJson(it)) } })
            put("health", JSONArray().apply { App.db.health().getAll().forEach { put(healthToJson(it)) } })
            put("visits", JSONArray().apply { App.db.appointments().getAll().forEach { put(visitToJson(it)) } })
        }
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            meds.flatMap { listOfNotNull(it.photoPath, it.pillPhotoPath) }.map { File(it) }.filter { it.exists() }.distinctBy { it.name }.forEach { f ->
                zip.putNextEntry(ZipEntry(PHOTOS + f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return Result(meds.size, logs.size)
    }

    /** Replaces all data in the app with the contents of the backup. */
    suspend fun import(ctx: Context, uri: Uri): Result {
        val photoDir = File(ctx.filesDir, "photos").apply { mkdirs() }
        var json: String? = null
        val input = ctx.contentResolver.openInputStream(uri) ?: error(Lang.wrap(ctx).getString(R.string.err_open_file))
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when {
                    entry.isDirectory -> Unit
                    entry.name == JSON_NAME -> {
                        val buf = ByteArrayOutputStream()
                        zip.copyTo(buf)
                        json = buf.toString("UTF-8")
                    }
                    entry.name.startsWith(PHOTOS) -> {
                        val name = File(entry.name).name
                        if (name.isNotBlank()) File(photoDir, name).outputStream().use { zip.copyTo(it) }
                    }
                }
                zip.closeEntry()
            }
        }
        val root = JSONObject(json ?: error(Lang.wrap(ctx).getString(R.string.err_no_data)))
        if (root.optString("app") != "MedClock") error(Lang.wrap(ctx).getString(R.string.err_not_backup))
        val medsJson = root.getJSONArray("medicines")
        val logsJson = root.getJSONArray("logs")
        val meds = (0 until medsJson.length()).map { medFromJson(medsJson.getJSONObject(it), photoDir) }
        val ids = meds.map { it.id }.toSet()
        val logs = (0 until logsJson.length()).map { logFromJson(logsJson.getJSONObject(it)) }.filter { it.medicineId in ids }

        // Backups from before 1.0.7 have no profiles: everything goes to profile 1
        val profiles = root.optJSONArray("profiles").mapObjects { profileFromJson(it) }
            .ifEmpty { listOf(Profile(id = 1, name = "")) }
        val health = root.optJSONArray("health").mapObjects { healthFromJson(it) }
        val visits = root.optJSONArray("visits").mapObjects { visitFromJson(it) }

        DoseActions.cancelAll(ctx)
        val db = App.db
        db.withTransaction {
            db.logs().deleteAll()
            db.medicines().deleteAll()
            db.health().deleteAll()
            db.appointments().deleteAll()
            db.profiles().deleteAll()
            db.profiles().insertAll(profiles)
            db.medicines().insertAll(meds)
            db.logs().insertAll(logs)
            db.health().insertAll(health)
            db.appointments().insertAll(visits)
        }
        if (profiles.none { it.id == ProfileState.current }) ProfileState.set(ctx, profiles.first().id)
        root.optJSONObject("settings")?.let { s ->
            if (s.has("renotifyMinutes")) Prefs.setRenotifyMinutes(ctx, s.getInt("renotifyMinutes"))
            if (s.has("maxRepeats")) Prefs.setMaxRepeats(ctx, s.getInt("maxRepeats"))
            Travel.restore(ctx, s.optJSONObject("travel"))
            if (s.has("stockWarnDays")) Stock.setWarnDays(ctx, s.getInt("stockWarnDays"))
            s.optJSONObject("anchors")?.let { a ->
                for (key in Anchors.ALL) {
                    Schedule.parseTime(a.optString(key, ""))?.let { Anchors.set(ctx, key, it) }
                }
            }
        }
        DoseActions.rescheduleAll(ctx)
        return Result(meds.size, logs.size)
    }
}
