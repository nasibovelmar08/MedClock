package com.medclock.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.medclock.App
import com.medclock.R
import com.medclock.data.DoseItem
import com.medclock.data.DoseState
import com.medclock.data.Doses
import com.medclock.data.Schedule
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A plain A4 PDF of the last N days, to show a doctor. */
object ReportPdf {

    private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private val STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    private const val W = 595
    private const val H = 842
    private const val M = 40f

    private fun stateText(ctx: Context, i: DoseItem): String = when (i.state) {
        DoseState.TAKEN -> i.log?.actionAt?.let { ctx.getString(R.string.r_taken_at, Schedule.timeText(it)) } ?: ctx.getString(R.string.r_taken)
        DoseState.SKIPPED -> ctx.getString(R.string.r_skipped)
        DoseState.MISSED -> ctx.getString(R.string.r_missed)
        DoseState.DUE -> ctx.getString(R.string.r_due)
        DoseState.UPCOMING -> ctx.getString(R.string.r_upcoming)
    }

    private fun stateColor(s: DoseState): Int = when (s) {
        DoseState.TAKEN -> Color.rgb(46, 125, 50)
        DoseState.SKIPPED -> Color.rgb(141, 110, 99)
        DoseState.MISSED -> Color.rgb(198, 40, 40)
        else -> Color.DKGRAY
    }

    private class Writer(val doc: PdfDocument, val ctx: Context) {
        private var pageNo = 0
        private var page: PdfDocument.Page? = null
        var y = 0f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = Color.GRAY }
            page!!.canvas.drawText(ctx.getString(R.string.r_page, pageNo), M, H - 20f, p)
        }

        fun finish() {
            page?.let { doc.finishPage(it) }
            page = null
        }

        private fun wrap(text: String, maxWidth: Float): List<String> {
            val lines = mutableListOf<String>()
            var current = ""
            for (word in text.split(" ")) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) current = candidate
                else {
                    lines += current
                    current = word
                }
            }
            if (current.isNotEmpty()) lines += current
            return lines
        }

        fun text(
            s: String,
            size: Float = 10f,
            bold: Boolean = false,
            color: Int = Color.BLACK,
            indent: Float = 0f,
            gapAfter: Float = 3f,
        ) {
            paint.textSize = size
            paint.color = color
            paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            for (line in wrap(s, W - 2 * M - indent)) {
                if (page == null || y + size > H - 40f) newPage()
                y += size
                page!!.canvas.drawText(line, M + indent, y, paint)
                y += gapAfter
            }
        }

        /** Time, name and status on one row, the status coloured. */
        fun doseRow(time: String, name: String, status: String, color: Int) {
            val size = 9.5f
            if (page == null || y + size > H - 40f) newPage()
            y += size
            val c = page!!.canvas
            paint.textSize = size
            paint.typeface = Typeface.DEFAULT
            paint.color = Color.BLACK
            c.drawText(time, M + 10f, y, paint)
            var n = name
            while (n.length > 3 && paint.measureText(n) > 290f) n = n.dropLast(2) + "…"
            c.drawText(n, M + 50f, y, paint)
            paint.color = color
            c.drawText(status, M + 350f, y, paint)
            y += 3f
        }

        fun space(h: Float) {
            y += h
        }
    }

    suspend fun create(base: Context, days: Int): File {
        val ctx = Lang.wrap(base)
        val loc = Lang.locale(base)
        val dayFmt = DateTimeFormatter.ofPattern("d MMMM, EEEE", loc)
        val today = LocalDate.now()
        val from = today.minusDays((days - 1).toLong())
        val profileId = com.medclock.data.ProfileState.current
        val meds = App.db.medicines().getAll().filter { it.profileId == profileId }
        val diary = App.db.health().getRange(profileId, Schedule.dayStart(from), Schedule.dayStart(today.plusDays(1)))
        val profiles = App.db.profiles().getAll()
        val profileName = if (profiles.size > 1) com.medclock.data.ProfileState.displayName(ctx, profiles.firstOrNull { it.id == profileId }) else null
        val logs = App.db.logs().getRange(Schedule.dayStart(from), Schedule.dayStart(today.plusDays(1)))
        val now = System.currentTimeMillis()
        val byDay = (0 until days).map { from.plusDays(it.toLong()) }
            .associateWith { Doses.forDay(it, meds, logs, now) }
        val all = byDay.values.flatten()

        val doc = PdfDocument()
        val w = Writer(doc, ctx)
        w.text(ctx.getString(R.string.r_title), size = 18f, bold = true, gapAfter = 8f)
        if (profileName != null) w.text(ctx.getString(R.string.r_profile, profileName), bold = true)
        w.text(ctx.getString(R.string.r_period, from.format(DATE), today.format(DATE), days))
        w.text(ctx.getString(R.string.r_created, LocalDateTime.now().format(STAMP)), color = Color.DKGRAY, gapAfter = 10f)

        val counted = all.filter {
            !it.medicine.asNeeded && (it.state == DoseState.TAKEN || it.state == DoseState.SKIPPED || it.state == DoseState.MISSED)
        }
        val pct = Doses.adherence(all)
        w.text(
            if (pct == null) ctx.getString(R.string.r_none)
            else ctx.getString(R.string.r_total, counted.count { it.state == DoseState.TAKEN }, counted.size, pct),
            size = 12f, bold = true, gapAfter = 12f,
        )

        w.text(ctx.getString(R.string.r_by_med), size = 13f, bold = true, gapAfter = 6f)
        val byMed = all.groupBy { it.medicine.id }
        if (byMed.isEmpty()) w.text("—")
        for ((_, items) in byMed.entries.sortedBy { it.value.first().medicine.name.lowercase() }) {
            val m = items.first().medicine
            val head = listOf(m.name, m.dose, Texts.form(ctx, m.form), m.note).filter { it.isNotBlank() }.joinToString(", ")
            w.text(head, size = 11f, bold = true, gapAfter = 2f)
            w.text(ctx.getString(R.string.r_schedule, Schedule.summary(ctx, m)), indent = 10f, color = Color.DKGRAY, gapAfter = 2f)
            val t = items.count { it.state == DoseState.TAKEN }
            val s = items.count { it.state == DoseState.SKIPPED }
            val ms = items.count { it.state == DoseState.MISSED }
            val p = Doses.adherence(items)
            w.text(
                ctx.getString(R.string.r_counts, t, s, ms) + (p?.let { " · $it%" } ?: ""),
                indent = 10f, gapAfter = 8f,
            )
        }

        // Current medicines without planned doses in this period (as needed, not started yet)
        val others = meds.filter {
            it.archivedAt == null && it.id !in byMed.keys && (it.endDate == null || it.endDate >= from.toEpochDay())
        }.sortedBy { it.name.lowercase() }
        if (others.isNotEmpty()) {
            w.space(6f)
            w.text(ctx.getString(R.string.r_other_meds), size = 13f, bold = true, gapAfter = 6f)
            for (m in others) {
                w.text(
                    listOf(m.name, Schedule.doseOn(m, today), Texts.form(ctx, m.form), m.note).filter { it.isNotBlank() }.joinToString(", "),
                    size = 11f, bold = true, gapAfter = 2f,
                )
                w.text(ctx.getString(R.string.r_schedule, Schedule.summary(ctx, m)), indent = 10f, color = Color.DKGRAY, gapAfter = 8f)
            }
        }

        val visits = App.db.appointments().getUpcoming(now).filter { it.profileId == profileId }.sortedBy { it.time }
        if (visits.isNotEmpty()) {
            w.space(6f)
            w.text(ctx.getString(R.string.r_visits), size = 13f, bold = true, gapAfter = 6f)
            for (a in visits) {
                val whenText = java.time.Instant.ofEpochMilli(a.time).atZone(java.time.ZoneId.systemDefault()).format(STAMP)
                w.text(listOf("$whenText  ${a.title}", a.note).filter { it.isNotBlank() }.joinToString(", "), indent = 10f, gapAfter = 2f)
            }
        }

        if (diary.isNotEmpty()) {
            w.space(6f)
            w.text(ctx.getString(R.string.r_diary), size = 13f, bold = true, gapAfter = 6f)
            val stamp = DateTimeFormatter.ofPattern("dd.MM HH:mm")
            for (e in diary.sortedByDescending { it.time }) {
                val whenText = java.time.Instant.ofEpochMilli(e.time).atZone(java.time.ZoneId.systemDefault()).format(stamp)
                w.text(
                    "$whenText  ${com.medclock.data.Health.label(ctx, e.type)}: ${com.medclock.data.Health.value(ctx, e)}",
                    indent = 10f,
                    gapAfter = 2f,
                )
            }
        }

        w.space(6f)
        w.text(ctx.getString(R.string.r_log), size = 13f, bold = true, gapAfter = 6f)
        for ((date, items) in byDay.entries.sortedByDescending { it.key }) {
            if (items.isEmpty()) continue
            w.text(date.format(dayFmt).replaceFirstChar { it.titlecase(loc) }, size = 10.5f, bold = true, gapAfter = 3f)
            for (i in items) {
                val name = listOf(i.medicine.name, Schedule.doseOn(i.medicine, date)).filter { it.isNotBlank() }.joinToString(" · ")
                w.doseRow(Schedule.timeText(i.time), name, stateText(ctx, i), stateColor(i.state))
            }
            w.space(6f)
        }
        w.finish()

        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "MedClock-report-${today.format(DateTimeFormatter.ISO_LOCAL_DATE)}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun share(ctx: Context, file: File) {
        val c = Lang.wrap(ctx)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, c.getString(R.string.r_title))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, c.getString(R.string.r_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
