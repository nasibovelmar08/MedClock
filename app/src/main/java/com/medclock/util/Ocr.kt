package com.medclock.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.time.LocalTime

/** On-device text recognition (Tesseract, Russian + English). Works without internet. */
object Ocr {
    private val LANGS = listOf("rus", "eng")

    /** Copies the language models from the APK into app storage once. */
    private fun dataDir(ctx: Context): File {
        val root = File(ctx.filesDir, "ocr")
        val tess = File(root, "tessdata").apply { mkdirs() }
        for (lang in LANGS) {
            val f = File(tess, "$lang.traineddata")
            if (f.exists() && f.length() > 0) continue
            ctx.assets.open("tessdata/$lang.traineddata").use { input ->
                f.outputStream().use { input.copyTo(it) }
            }
        }
        return root
    }

    private fun decode(ctx: Context, uri: Uri, maxSide: Int = 2200): Bitmap? {
        val resolver = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rotation = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (rotation != 0f) {
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
        }
        return bmp.copy(Bitmap.Config.ARGB_8888, false)
    }

    /** Returns recognized text. Throws with a readable message on failure. */
    fun recognize(ctx: Context, uri: Uri): String {
        val bmp = decode(ctx, uri) ?: error("Не удалось открыть фото")
        val dir = try {
            dataDir(ctx)
        } catch (e: Exception) {
            error("Модель распознавания не найдена в приложении")
        }
        val api = TessBaseAPI()
        try {
            if (!api.init(dir.absolutePath, LANGS.joinToString("+"))) error("Не удалось запустить распознавание")
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(bmp)
            return api.getUTF8Text() ?: ""
        } finally {
            api.recycle()
            bmp.recycle()
        }
    }
}

/** What could be understood from a prescription or a package. */
data class OcrSuggestion(
    val name: String? = null,
    val dose: String? = null,
    val note: String? = null,
    val times: List<LocalTime>? = null,
    val intervalHours: Int? = null,
    val courseDays: Int? = null,
    val lines: List<String> = emptyList(),
)

object OcrParser {
    private val SKIP = Regex(
        "(рецепт|дата|врач|пациент|ф\\.?\\s?и\\.?\\s?о|подпись|печать|поликлиник|больниц|адрес|телефон|" +
            "годен|серия|хранить|производ|состав|инструкц|www|http|штрих|rp\\.?|recipe)",
        RegexOption.IGNORE_CASE,
    )
    private val STRENGTH = Regex(
        "(\\d+(?:[.,]\\d+)?)\\s?(мг|mg|мкг|mcg|µg|г|g|мл|ml|ме|iu|ед)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val PER_INTAKE = Regex(
        "по\\s+(\\d+(?:[.,]\\d+)?|1/2|½|одной|одну|половине|две|два)\\s+(таб\\w*|капс\\w*|кап\\w*|ложк\\w*|мл|пак\\w*|доз\\w*)",
        RegexOption.IGNORE_CASE,
    )
    private val TIMES_A_DAY = Regex(
        "(\\d)\\s*(?:-?\\s*х\\s*)?(?:раз[а]?\\s*(?:в|/)\\s*(?:день|сут\\w*)|р\\s*/\\s*д|р\\.?\\s?в\\s?д)",
        RegexOption.IGNORE_CASE,
    )
    private val EVERY_HOURS = Regex("кажды[ейх]\\s+(\\d+)\\s*час", RegexOption.IGNORE_CASE)
    private val COURSE = Regex(
        "(?:в\\s+течени[ие]|курс\\w*)\\s*(\\d+)\\s*(?:дн\\w*|сут\\w*|день)|(\\d+)\\s*(?:дн\\w*|сут\\w*)",
        RegexOption.IGNORE_CASE,
    )

    private fun timesFor(n: Int): List<LocalTime>? = when (n) {
        1 -> listOf(LocalTime.of(8, 0))
        2 -> listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))
        3 -> listOf(LocalTime.of(8, 0), LocalTime.of(14, 0), LocalTime.of(20, 0))
        4 -> listOf(LocalTime.of(8, 0), LocalTime.of(12, 0), LocalTime.of(16, 0), LocalTime.of(20, 0))
        5 -> listOf(LocalTime.of(7, 0), LocalTime.of(10, 0), LocalTime.of(13, 0), LocalTime.of(16, 0), LocalTime.of(19, 0))
        else -> null
    }

    fun parse(text: String): OcrSuggestion {
        val lines = text.lines()
            .map { it.replace(Regex("\\s+"), " ").trim(' ', '|', '_', '—', '-', '.', ',') }
            .filter { line -> line.length >= 3 && line.count { it.isLetter() } >= 2 }
        val flat = lines.joinToString(" ")
        val lower = flat.lowercase()

        val strength = STRENGTH.find(flat)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }
        val perIntake = PER_INTAKE.find(flat)?.value
        val dose = when {
            perIntake != null && strength != null -> "$strength, $perIntake"
            perIntake != null -> perIntake
            else -> strength
        }

        val timesADay = TIMES_A_DAY.find(flat)?.groupValues?.get(1)?.toIntOrNull()
            ?: when {
                "трижды" in lower -> 3
                "дважды" in lower -> 2
                "однократно" in lower || "1 раз" in lower -> 1
                else -> null
            }
        val every = EVERY_HOURS.find(flat)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..24 }

        val note = when {
            "после еды" in lower || "после приема пищи" in lower || "после приёма пищи" in lower -> "После еды"
            "до еды" in lower || "перед едой" in lower -> "До еды"
            "во время еды" in lower -> "Во время еды"
            "натощак" in lower -> "Натощак"
            "перед сном" in lower || "на ночь" in lower -> "Перед сном"
            else -> null
        }

        val course = COURSE.find(flat)?.let { m ->
            (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull()
        }?.takeIf { it in 1..365 }

        val name = lines.firstOrNull { line ->
            line.length in 3..40 &&
                !SKIP.containsMatchIn(line) &&
                !STRENGTH.containsMatchIn(line) &&
                line.count { it.isLetter() } >= line.length * 0.6
        }?.replaceFirstChar { it.titlecase() }

        return OcrSuggestion(
            name = name,
            dose = dose,
            note = note,
            times = if (every == null) timesADay?.let { timesFor(it) } else null,
            intervalHours = every,
            courseDays = course,
            lines = lines,
        )
    }
}
