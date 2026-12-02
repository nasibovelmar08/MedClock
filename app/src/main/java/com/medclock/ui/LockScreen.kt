package com.medclock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.medclock.R
import com.medclock.util.AppLock

/** Shown instead of the app while it is locked: PIN pad and, if allowed, fingerprint. */
@Composable
fun LockScreen(activity: FragmentActivity) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val bio = AppLock.biometricOn(activity) && AppLock.biometricAvailable(activity)

    fun askBiometric() = AppLock.promptBiometric(activity) { AppLock.unlock() }

    LaunchedEffect(Unit) { if (bio) askBiometric() }

    fun press(d: String) {
        if (pin.length >= 8) return
        pin += d
        wrong = false
        if (pin.length >= 4 && AppLock.check(activity, pin)) AppLock.unlock()
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.lock_enter_pin), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Text(
                if (pin.isEmpty()) " " else "●".repeat(pin.length),
                style = MaterialTheme.typography.headlineMedium,
                letterSpacing = 6.sp,
            )
            Text(
                if (wrong) stringResource(R.string.lock_wrong) else " ",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { d -> Key(d) { press(d) } }
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (bio) {
                    IconButton(onClick = { askBiometric() }, modifier = Modifier.size(72.dp)) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = stringResource(R.string.lock_biometric), modifier = Modifier.size(36.dp))
                    }
                } else {
                    Spacer(Modifier.size(72.dp))
                }
                Key("0") { press("0") }
                IconButton(onClick = { pin = pin.dropLast(1) }, modifier = Modifier.size(72.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = stringResource(R.string.remove))
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                enabled = pin.length >= 4,
                onClick = {
                    if (AppLock.check(activity, pin)) AppLock.unlock() else {
                        wrong = true
                        pin = ""
                    }
                },
            ) { Text(stringResource(R.string.ok)) }
        }
    }
}

@Composable
private fun Key(d: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shape = CircleShape, modifier = Modifier.size(72.dp)) {
        Text(d, fontSize = 26.sp)
    }
}
