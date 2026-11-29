package com.medclock.util

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.medclock.App
import com.medclock.R
import com.medclock.alarm.DoseActions
import com.medclock.data.DoseLog
import com.medclock.data.Medicine
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Backup to a single zip file: backup.json with all data plus the medicine photos. */
object Backup {
    private const val JSON_NAME = "backup.json"
    private const val PHOTOS = "photos/"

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
    }

    private fun medFromJson(o: JSONObject, photoDir: File) = Medicine(
        id = o.getLong("id"),
        name = o.getString("name"),
        dose = o.optString("dose", ""),
        form = o.optString("form", "Таблетка"),
        note = o.optString("note", ""),
        photoPath = o.optNullableString("photo")?.let { File(photoDir, File(it).name) }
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
        val meds = App.db.medicines().getAll()
        val logs = App.db.logs().getAll()
        val root = JSONObject().apply {
            put("app", "MedClock")
            put("format", 1)
            put("exportedAt", System.currentTimeMillis())
            put("settings", JSONObject().apply {
                put("renotifyMinutes", Prefs.renotifyMinutes(ctx))
                put("maxRepeats", Prefs.maxRepeats(ctx))
            })
            put("medicines", JSONArray().apply { meds.forEach { put(medToJson(it)) } })
            put("logs", JSONArray().apply { logs.forEach { put(logToJson(it)) } })
        }
        val out = ctx.contentResolver.openOutputStream(uri) ?: error(Lang.wrap(ctx).getString(R.string.err_open_file))
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            meds.mapNotNull { it.photoPath }.map { File(it) }.filter { it.exists() }.distinctBy { it.name }.forEach { f ->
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

        DoseActions.cancelAll(ctx)
        val db = App.db
        db.withTransaction {
            db.logs().deleteAll()
            db.medicines().deleteAll()
            db.medicines().insertAll(meds)
            db.logs().insertAll(logs)
        }
        root.optJSONObject("settings")?.let { s ->
            if (s.has("renotifyMinutes")) Prefs.setRenotifyMinutes(ctx, s.getInt("renotifyMinutes"))
            if (s.has("maxRepeats")) Prefs.setMaxRepeats(ctx, s.getInt("maxRepeats"))
        }
        DoseActions.rescheduleAll(ctx)
        return Result(meds.size, logs.size)
    }
}
