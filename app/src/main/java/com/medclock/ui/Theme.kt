package com.medclock.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.isSpecified
import com.medclock.R
import com.medclock.data.DoseState
import com.medclock.data.Medicine

/** The four looks the person can choose in Settings. */
enum class AppTheme(val key: String) {
    MEDICAL("medical"),
    DYNAMIC("dynamic"),
    CONTRAST("contrast"),
    WARM("warm");

    companion object {
        fun from(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: MEDICAL
    }
}

object ThemeState {
    private const val FILE = "settings"
    private const val KEY = "theme"

    var theme by mutableStateOf(AppTheme.MEDICAL)
        private set

    fun load(ctx: Context) {
        theme = AppTheme.from(ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
    }

    fun set(ctx: Context, t: AppTheme) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, t.key).apply()
        theme = t
    }
}

// 1. Medical clean: white, teal and green, soft cards
private val MedicalLight = lightColorScheme(
    primary = Color(0xFF0E7C7B), onPrimary = Color.White,
    primaryContainer = Color(0xFFB2EBE8), onPrimaryContainer = Color(0xFF00201F),
    secondary = Color(0xFF4A6362), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8E6), onSecondaryContainer = Color(0xFF051F1F),
    tertiary = Color(0xFF2E7D32), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC8E6C9), onTertiaryContainer = Color(0xFF0B3D0E),
    background = Color.White, onBackground = Color(0xFF191C1C),
    surface = Color.White, onSurface = Color(0xFF191C1C),
    surfaceVariant = Color(0xFFDAE5E3), onSurfaceVariant = Color(0xFF3F4948),
    outline = Color(0xFF6F7978), outlineVariant = Color(0xFFBEC9C7),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF4FAF9),
    surfaceContainer = Color(0xFFEEF5F4), surfaceContainerHigh = Color(0xFFE8F0EF),
    surfaceContainerHighest = Color(0xFFE2EBEA),
)
private val MedicalDark = darkColorScheme(
    primary = Color(0xFF80D5D3), onPrimary = Color(0xFF003736),
    primaryContainer = Color(0xFF00504F), onPrimaryContainer = Color(0xFFB2EBE8),
    secondary = Color(0xFFB0CCCA), onSecondary = Color(0xFF1B3534),
    secondaryContainer = Color(0xFF324B4A), onSecondaryContainer = Color(0xFFCCE8E6),
    tertiary = Color(0xFFA5D6A7), onTertiary = Color(0xFF0B3D0E),
    tertiaryContainer = Color(0xFF1B5E20), onTertiaryContainer = Color(0xFFC8E6C9),
    background = Color(0xFF0F1414), onBackground = Color(0xFFDEE4E3),
    surface = Color(0xFF0F1414), onSurface = Color(0xFFDEE4E3),
    surfaceVariant = Color(0xFF3F4948), onSurfaceVariant = Color(0xFFBEC9C7),
    outline = Color(0xFF889391), outlineVariant = Color(0xFF3F4948),
    surfaceContainerLowest = Color(0xFF0A0F0F), surfaceContainerLow = Color(0xFF171D1C),
    surfaceContainer = Color(0xFF1B2120), surfaceContainerHigh = Color(0xFF252B2B),
    surfaceContainerHighest = Color(0xFF303635),
)

// 3. Large and high contrast
private val ContrastLight = lightColorScheme(
    primary = Color(0xFF005A2B), onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F6CA), onPrimaryContainer = Color(0xFF00210B),
    secondary = Color(0xFF1F1F1F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0E0), onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF7A4F00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE08A), onTertiaryContainer = Color(0xFF261900),
    error = Color(0xFFB00020), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color.White, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFE0E0E0), onSurfaceVariant = Color(0xFF1A1A1A),
    outline = Color.Black, outlineVariant = Color(0xFF555555),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F5),
    surfaceContainer = Color(0xFFEFEFEF), surfaceContainerHigh = Color(0xFFE8E8E8),
    surfaceContainerHighest = Color(0xFFE0E0E0),
)
private val ContrastDark = darkColorScheme(
    primary = Color(0xFF7CFFA0), onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF00531F), onPrimaryContainer = Color(0xFFCFFFDA),
    secondary = Color(0xFFEEEEEE), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF333333), onSecondaryContainer = Color.White,
    tertiary = Color(0xFFFFD54F), onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF5C4200), onTertiaryContainer = Color(0xFFFFE08A),
    error = Color(0xFFFF6E6E), errorContainer = Color(0xFF8C0009), onErrorContainer = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color.Black, onSurface = Color.White,
    surfaceVariant = Color(0xFF2A2A2A), onSurfaceVariant = Color(0xFFEEEEEE),
    outline = Color.White, outlineVariant = Color(0xFFAAAAAA),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0E0E0E),
    surfaceContainer = Color(0xFF161616), surfaceContainerHigh = Color(0xFF1E1E1E),
    surfaceContainerHighest = Color(0xFF262626),
)

// 4. Warm minimal: beige and pastel
private val WarmLight = lightColorScheme(
    primary = Color(0xFFA0522D), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC8), onPrimaryContainer = Color(0xFF341100),
    secondary = Color(0xFF77574A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBCE), onSecondaryContainer = Color(0xFF2C160C),
    tertiary = Color(0xFF6B5E2F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5E2A7), onTertiaryContainer = Color(0xFF221B00),
    background = Color(0xFFFFF8F1), onBackground = Color(0xFF221A15),
    surface = Color(0xFFFFF8F1), onSurface = Color(0xFF221A15),
    surfaceVariant = Color(0xFFF4DED4), onSurfaceVariant = Color(0xFF52443C),
    outline = Color(0xFF85736A), outlineVariant = Color(0xFFD7C2B8),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF1E8),
    surfaceContainer = Color(0xFFFCEBDF), surfaceContainerHigh = Color(0xFFF6E5D9),
    surfaceContainerHighest = Color(0xFFF0DFD3),
)
private val WarmDark = darkColorScheme(
    primary = Color(0xFFFFB68E), onPrimary = Color(0xFF542100),
    primaryContainer = Color(0xFF773216), onPrimaryContainer = Color(0xFFFFDBC8),
    secondary = Color(0xFFE7BEAE), onSecondary = Color(0xFF442A1F),
    secondaryContainer = Color(0xFF5D4033), onSecondaryContainer = Color(0xFFFFDBCE),
    tertiary = Color(0xFFD8C68D), onTertiary = Color(0xFF3A3005),
    tertiaryContainer = Color(0xFF524619), onTertiaryContainer = Color(0xFFF5E2A7),
    background = Color(0xFF1A120E), onBackground = Color(0xFFF0DFD7),
    surface = Color(0xFF1A120E), onSurface = Color(0xFFF0DFD7),
    surfaceVariant = Color(0xFF52443C), onSurfaceVariant = Color(0xFFD7C2B8),
    outline = Color(0xFF9F8D84), outlineVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color(0xFF140D09), surfaceContainerLow = Color(0xFF221A15),
    surfaceContainer = Color(0xFF271E19), surfaceContainerHigh = Color(0xFF322823),
    surfaceContainerHighest = Color(0xFF3D332D),
)

fun schemeFor(ctx: Context, theme: AppTheme, dark: Boolean): ColorScheme = when (theme) {
    AppTheme.MEDICAL -> if (dark) MedicalDark else MedicalLight
    AppTheme.DYNAMIC ->
        if (Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else if (dark) MedicalDark else MedicalLight
    AppTheme.CONTRAST -> if (dark) ContrastDark else ContrastLight
    AppTheme.WARM -> if (dark) WarmDark else WarmLight
}

data class StatusPalette(
    val taken: Color,
    val skipped: Color,
    val missed: Color,
    val due: Color,
    val partial: Color,
    val upcoming: Color,
)

private val NormalPalette = StatusPalette(
    taken = Color(0xFF2E7D32), skipped = Color(0xFF8D6E63), missed = Color(0xFFC62828),
    due = Color(0xFFEF6C00), partial = Color(0xFFF9A825), upcoming = Color.Gray,
)
private val NormalDarkPalette = NormalPalette.copy(
    taken = Color(0xFF66BB6A), skipped = Color(0xFFBCAAA4), missed = Color(0xFFEF5350), due = Color(0xFFFFA726),
)
private val ContrastLightPalette = StatusPalette(
    taken = Color(0xFF007A27), skipped = Color(0xFF5D4037), missed = Color(0xFFD50000),
    due = Color(0xFFC43E00), partial = Color(0xFFB27C00), upcoming = Color(0xFF333333),
)
private val ContrastDarkPalette = StatusPalette(
    taken = Color(0xFF5CFF85), skipped = Color(0xFFD7CCC8), missed = Color(0xFFFF5252),
    due = Color(0xFFFFAB40), partial = Color(0xFFFFD740), upcoming = Color(0xFFDDDDDD),
)

val LocalStatus = staticCompositionLocalOf { NormalPalette }
val LocalAppTheme = staticCompositionLocalOf { AppTheme.MEDICAL }

private fun TextStyle.scaled(f: Float) = copy(
    fontSize = if (fontSize.isSpecified) fontSize * f else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * f else lineHeight,
)

private fun Typography.scaled(f: Float) = Typography(
    displayLarge = displayLarge.scaled(f), displayMedium = displayMedium.scaled(f), displaySmall = displaySmall.scaled(f),
    headlineLarge = headlineLarge.scaled(f), headlineMedium = headlineMedium.scaled(f), headlineSmall = headlineSmall.scaled(f),
    titleLarge = titleLarge.scaled(f), titleMedium = titleMedium.scaled(f), titleSmall = titleSmall.scaled(f),
    bodyLarge = bodyLarge.scaled(f), bodyMedium = bodyMedium.scaled(f), bodySmall = bodySmall.scaled(f),
    labelLarge = labelLarge.scaled(f), labelMedium = labelMedium.scaled(f), labelSmall = labelSmall.scaled(f),
)

@Composable
fun MedTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val theme = ThemeState.theme
    val dark = isSystemInDarkTheme()
    val palette = when {
        theme == AppTheme.CONTRAST -> if (dark) ContrastDarkPalette else ContrastLightPalette
        dark -> NormalDarkPalette
        else -> NormalPalette
    }
    val typography = if (theme == AppTheme.CONTRAST) Typography().scaled(1.2f) else Typography()
    CompositionLocalProvider(LocalStatus provides palette, LocalAppTheme provides theme) {
        MaterialTheme(colorScheme = schemeFor(ctx, theme, dark), typography = typography, content = content)
    }
}

/** Pastel colour of a medicine in the warm theme, null in the other themes. */
private val PASTELS = listOf(
    Color(0xFFFFD6A5), Color(0xFFCAFFBF), Color(0xFF9BF6FF), Color(0xFFBDB2FF),
    Color(0xFFFFC6FF), Color(0xFFFDFFB6), Color(0xFFFFADAD), Color(0xFFA0C4FF),
)

@Composable
fun medAccent(m: Medicine): Color? {
    if (LocalAppTheme.current != AppTheme.WARM) return null
    val c = PASTELS[(m.id % PASTELS.size).toInt().let { if (it < 0) -it else it }]
    return if (isSystemInDarkTheme()) c.copy(alpha = 0.28f) else c.copy(alpha = 0.55f)
}

@Composable
fun isBigUi(): Boolean = LocalAppTheme.current == AppTheme.CONTRAST

object StatusColors {
    val taken: Color @Composable get() = LocalStatus.current.taken
    val skipped: Color @Composable get() = LocalStatus.current.skipped
    val missed: Color @Composable get() = LocalStatus.current.missed
    val due: Color @Composable get() = LocalStatus.current.due
    val partial: Color @Composable get() = LocalStatus.current.partial

    @Composable
    fun of(state: DoseState): Color = when (state) {
        DoseState.TAKEN -> taken
        DoseState.SKIPPED -> skipped
        DoseState.MISSED -> missed
        DoseState.DUE -> due
        DoseState.UPCOMING -> LocalStatus.current.upcoming
    }

    @Composable
    fun label(state: DoseState): String = stringResource(
        when (state) {
            DoseState.TAKEN -> R.string.state_taken
            DoseState.SKIPPED -> R.string.state_skipped
            DoseState.MISSED -> R.string.state_missed
            DoseState.DUE -> R.string.state_due
            DoseState.UPCOMING -> R.string.state_upcoming
        },
    )
}
