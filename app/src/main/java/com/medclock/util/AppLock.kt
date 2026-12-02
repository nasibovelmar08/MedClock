package com.medclock.util

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.medclock.R
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** App lock by PIN and, optionally, fingerprint / face. The PIN is stored only as a salted hash. */
object AppLock {
    private const val FILE = "lock"
    private const val KEY_HASH = "pin_hash"
    private const val KEY_SALT = "pin_salt"
    private const val KEY_BIO = "biometric"
    private const val KEY_TIMEOUT = "timeout_sec"

    /** Seconds in the background before the app locks again. */
    val TIMEOUTS = listOf(0, 60, 300)

    var locked by mutableStateOf(false)
        private set
    private var backgroundSince = 0L

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = sp(ctx).contains(KEY_HASH)
    fun biometricOn(ctx: Context) = sp(ctx).getBoolean(KEY_BIO, false)
    fun setBiometric(ctx: Context, on: Boolean) = sp(ctx).edit().putBoolean(KEY_BIO, on).apply()
    fun timeout(ctx: Context) = sp(ctx).getInt(KEY_TIMEOUT, 60)
    fun setTimeout(ctx: Context, sec: Int) = sp(ctx).edit().putInt(KEY_TIMEOUT, sec).apply()

    private fun hash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun setPin(ctx: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(ctx).edit()
            .putString(KEY_SALT, Base64.getEncoder().encodeToString(salt))
            .putString(KEY_HASH, hash(pin, salt))
            .apply()
    }

    fun disable(ctx: Context) {
        sp(ctx).edit().clear().apply()
        locked = false
    }

    fun check(ctx: Context, pin: String): Boolean {
        val salt = sp(ctx).getString(KEY_SALT, null) ?: return false
        val stored = sp(ctx).getString(KEY_HASH, null) ?: return false
        return hash(pin, Base64.getDecoder().decode(salt)) == stored
    }

    fun unlock() {
        locked = false
    }

    /** Called when the app opens or comes back to the screen. */
    fun onStart(ctx: Context) {
        if (!enabled(ctx)) {
            locked = false
            return
        }
        val away = if (backgroundSince == 0L) Long.MAX_VALUE else SystemClock.elapsedRealtime() - backgroundSince
        if (away >= timeout(ctx) * 1000L) locked = true
    }

    fun onStop() {
        backgroundSince = SystemClock.elapsedRealtime()
    }

    fun biometricAvailable(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun promptBiometric(activity: FragmentActivity, onOk: () -> Unit) {
        val ctx = Lang.wrap(activity)
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(ctx.getString(R.string.lock_title))
            .setNegativeButtonText(ctx.getString(R.string.lock_use_pin))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
    }
}
