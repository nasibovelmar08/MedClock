package com.medclock.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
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
import com.medclock.R
import com.medclock.data.DoseState
import com.medclock.data.Medicine

/**
 * One look: Material You (colours from the wallpaper, Android 12+), light or dark.
 * Older phones get a fixed Material 3 palette.
 */
enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun from(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

object ThemeState {
    private const val FILE = "settings"
    private const val KEY = "theme_mode"

    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    fun load(ctx: Context) {
        mode = ThemeMode.from(ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
    }

    fun set(ctx: Context, m: ThemeMode) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, m.key).apply()
        mode = m
    }
}

private val FallbackLight = lightColorScheme(
    primary = Color(0xFF0E7C7B), onPrimary = Color.White,
    primaryContainer = Color(0xFFB2EBE8), onPrimaryContainer = Color(0xFF00201F),
    secondary = Color(0xFF4A6362), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8E6), onSecondaryContainer = Color(0xFF051F1F),
    tertiary = Color(0xFF4B607C), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD3E4FF), onTertiaryContainer = Color(0xFF041C35),
    background = Color(0xFFF4FBFA), onBackground = Color(0xFF161D1D),
    surface = Color(0xFFF4FBFA), onSurface = Color(0xFF161D1D),
    surfaceVariant = Color(0xFFDAE5E3), onSurfaceVariant = Color(0xFF3F4948),
    outline = Color(0xFF6F7978), outlineVariant = Color(0xFFBEC9C7),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEFF5F4),
    surfaceContainer = Color(0xFFE9EFEE), surfaceContainerHigh = Color(0xFFE3E9E8),
    surfaceContainerHighest = Color(0xFFDDE4E3),
)
private val FallbackDark = darkColorScheme(
    primary = Color(0xFF80D5D3), onPrimary = Color(0xFF003736),
    primaryContainer = Color(0xFF00504F), onPrimaryContainer = Color(0xFFB2EBE8),
    secondary = Color(0xFFB0CCCA), onSecondary = Color(0xFF1B3534),
    secondaryContainer = Color(0xFF324B4A), onSecondaryContainer = Color(0xFFCCE8E6),
    tertiary = Color(0xFFB3C8E8), onTertiary = Color(0xFF1C314B),
    tertiaryContainer = Color(0xFF334863), onTertiaryContainer = Color(0xFFD3E4FF),
    background = Color(0xFF0E1514), onBackground = Color(0xFFDDE4E3),
    surface = Color(0xFF0E1514), onSurface = Color(0xFFDDE4E3),
    surfaceVariant = Color(0xFF3F4948), onSurfaceVariant = Color(0xFFBEC9C7),
    outline = Color(0xFF889391), outlineVariant = Color(0xFF3F4948),
    surfaceContainerLowest = Color(0xFF090F0F), surfaceContainerLow = Color(0xFF161D1D),
    surfaceContainer = Color(0xFF1A2121), surfaceContainerHigh = Color(0xFF252B2B),
    surfaceContainerHighest = Color(0xFF2F3636),
)

fun schemeFor(ctx: Context, dark: Boolean): ColorScheme =
    if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else if (dark) FallbackDark else FallbackLight

data class StatusPalette(
    val taken: Color,
    val skipped: Color,
    val missed: Color,
    val due: Color,
    val partial: Color,
    val upcoming: Color,
)

private val LightPalette = StatusPalette(
    taken = Color(0xFF2E7D32), skipped = Color(0xFF8D6E63), missed = Color(0xFFC62828),
    due = Color(0xFFEF6C00), partial = Color(0xFFF9A825), upcoming = Color.Gray,
)
private val DarkPalette = LightPalette.copy(
    taken = Color(0xFF66BB6A), skipped = Color(0xFFBCAAA4), missed = Color(0xFFEF5350), due = Color(0xFFFFA726),
)

val LocalStatus = staticCompositionLocalOf { LightPalette }

@Composable
fun isDarkTheme(): Boolean = when (ThemeState.mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun MedTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = isDarkTheme()
    CompositionLocalProvider(LocalStatus provides if (dark) DarkPalette else LightPalette) {
        MaterialTheme(colorScheme = schemeFor(ctx, dark), content = content)
    }
}

/** Kept for call sites from the earlier themes: no per-medicine tint any more. */
@Composable
@Suppress("UNUSED_PARAMETER")
fun medAccent(m: Medicine): Color? = null

@Composable
fun isBigUi(): Boolean = false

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
