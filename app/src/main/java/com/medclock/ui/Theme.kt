package com.medclock.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.medclock.data.DoseState

private val Light = lightColorScheme(
    primary = Color(0xFF0E7C7B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB2EBE8),
    onPrimaryContainer = Color(0xFF00201F),
    secondary = Color(0xFF4A6362),
    tertiary = Color(0xFFB5651D),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF80D5D3),
    onPrimary = Color(0xFF003736),
    primaryContainer = Color(0xFF00504F),
    onPrimaryContainer = Color(0xFFB2EBE8),
    secondary = Color(0xFFB0CCCA),
    tertiary = Color(0xFFFFB77C),
)

@Composable
fun MedTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

object StatusColors {
    val taken = Color(0xFF2E7D32)
    val skipped = Color(0xFF8D6E63)
    val missed = Color(0xFFC62828)
    val due = Color(0xFFEF6C00)
    val partial = Color(0xFFF9A825)

    fun of(state: DoseState): Color = when (state) {
        DoseState.TAKEN -> taken
        DoseState.SKIPPED -> skipped
        DoseState.MISSED -> missed
        DoseState.DUE -> due
        DoseState.UPCOMING -> Color.Gray
    }

    fun label(state: DoseState): String = when (state) {
        DoseState.TAKEN -> "Принято"
        DoseState.SKIPPED -> "Пропущено"
        DoseState.MISSED -> "Не принято"
        DoseState.DUE -> "Пора принять"
        DoseState.UPCOMING -> "Запланировано"
    }
}
