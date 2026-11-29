package com.medclock.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.medclock.App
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
    private val RU = Locale("ru")
    private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val DAY = DateTimeFormatter.ofPattern("d MMMM, EEEE", RU)
    private val STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    private const val W = 595
    private const val H = 842
    private const val M = 40f

    private fun stateText(i: DoseItem): String = when (i.state) {
        DoseState.TAKEN -> "принято" + (i.log?.actionAt?.let { " в " + Schedule.timeText(it) } ?: "")
        DoseState.SKIPPED -> "пропущено"
        DoseState.MISSED -> "не принято"
        DoseState.DUE -> "ожидает отметки"
        DoseState.UPCOMING -> "запланировано"
    }

    private fun stateColor(s: DoseState): Int = when (s) {
        DoseState.TAKEN -> Color.rgb(46, 125, 50)
        DoseState.SKIPPED -> Color.rgb(141, 110, 99)
        DoseState.MISSED -> Color.rgb(198, 40, 40)
        else -> Color.DKGRAY
    }

    private class Writer(val doc: PdfDocument) {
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
            page!!.canvas.drawText("MedClock · стр. $pageNo", M, H - 20f, p)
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

    suspend fun create(ctx: Context, days: Int): File {
        val today = LocalDate.now()
        val from = today.minusDays((days - 1).toLong())
        val meds = App.db.medicines().getAll()
        val logs = App.db.logs().getRange(Schedule.dayStart(from), Schedule.dayStart(today.plusDays(1)))
        val now = System.currentTimeMillis()
        val byDay = (0 until days).map { from.plusDays(it.toLong()) }
            .associateWith { Doses.forDay(it, meds, logs, now) }
        val all = byDay.values.flatten()

        val doc = PdfDocument()
        val w = Writer(doc)
        w.text("Отчёт о приёме лекарств", size = 18f, bold = true, gapAfter = 8f)
        w.text("Период: ${from.format(DATE)} — ${today.format(DATE)} ($days дн.)")
        w.text("Сформирован: ${LocalDateTime.now().format(STAMP)}", color = Color.DKGRAY, gapAfter = 10f)

        val counted = all.filter { it.state == DoseState.TAKEN || it.state == DoseState.SKIPPED || it.state == DoseState.MISSED }
        val pct = Doses.adherence(all)
        w.text(
            if (pct == null) "Отмеченных приёмов за период нет."
            else "Принято ${counted.count { it.state == DoseState.TAKEN }} из ${counted.size} приёмов ($pct%)",
            size = 12f, bold = true, gapAfter = 12f,
        )

        w.text("По лекарствам", size = 13f, bold = true, gapAfter = 6f)
        val byMed = all.groupBy { it.medicine.id }
        if (byMed.isEmpty()) w.text("—")
        for ((_, items) in byMed.entries.sortedBy { it.value.first().medicine.name.lowercase() }) {
            val m = items.first().medicine
            val head = listOf(m.name, m.dose, m.form, m.note).filter { it.isNotBlank() }.joinToString(", ")
            w.text(head, size = 11f, bold = true, gapAfter = 2f)
            w.text("Расписание: " + Schedule.summary(m), indent = 10f, color = Color.DKGRAY, gapAfter = 2f)
            val t = items.count { it.state == DoseState.TAKEN }
            val s = items.count { it.state == DoseState.SKIPPED }
            val ms = items.count { it.state == DoseState.MISSED }
            val p = Doses.adherence(items)
            w.text(
                "Принято $t, пропущено $s, не принято $ms" + (p?.let { " · $it%" } ?: ""),
                indent = 10f, gapAfter = 8f,
            )
        }

        w.space(6f)
        w.text("Журнал по дням", size = 13f, bold = true, gapAfter = 6f)
        for ((date, items) in byDay.entries.sortedByDescending { it.key }) {
            if (items.isEmpty()) continue
            w.text(date.format(DAY).replaceFirstChar { it.titlecase(RU) }, size = 10.5f, bold = true, gapAfter = 3f)
            for (i in items) {
                val name = listOf(i.medicine.name, i.medicine.dose).filter { it.isNotBlank() }.joinToString(" · ")
                w.doseRow(Schedule.timeText(i.time), name, stateText(i), stateColor(i.state))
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
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Отчёт о приёме лекарств")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Отправить отчёт").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
