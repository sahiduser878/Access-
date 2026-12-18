package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "access_control_prefs")

class PreferencesManager(private val context: Context) {
    private val keyDeviceId = stringPreferencesKey("install_device_id")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keySessionTimeoutMinutes = intPreferencesKey("session_timeout_minutes")
    private val keyLastActiveMs = longPreferencesKey("last_active_ms")
    private val keyOtpFailedAttempts = intPreferencesKey("otp_failed_attempts")
    private val keyOtpLockoutUntilMs = longPreferencesKey("otp_lockout_until_ms")

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[keyThemeMode] ?: ThemeMode.DARK.name
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
    }

    val sessionTimeoutMinutesFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[keySessionTimeoutMinutes] ?: 30
    }

    val otpLockoutUntilMsFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[keyOtpLockoutUntilMs] ?: 0L
    }

    val otpFailedAttemptsFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[keyOtpFailedAttempts] ?: 0
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.dataStore.data.first()[keyDeviceId]
        if (!current.isNullOrBlank()) return current
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
        context.dataStore.edit { it[keyDeviceId] = generated }
        return generated
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[keyThemeMode] = mode.name }
    }

    suspend fun setSessionTimeoutMinutes(minutes: Int) {
        context.dataStore.edit { it[keySessionTimeoutMinutes] = minutes }
    }

    suspend fun recordSessionActivity(timestampMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[keyLastActiveMs] = timestampMs }
    }

    suspend fun isSessionExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.dataStore.data.first()
        val timeoutMinutes = prefs[keySessionTimeoutMinutes] ?: 30
        if (timeoutMinutes <= 0) return false
        val lastActive = prefs[keyLastActiveMs] ?: return false
        return (nowMs - lastActive) > timeoutMinutes * 60_000L
    }

    suspend fun recordOtpFailure(): Long {
        var lockoutUntil = 0L
        context.dataStore.edit { prefs ->
            val nextAttempts = (prefs[keyOtpFailedAttempts] ?: 0) + 1
            prefs[keyOtpFailedAttempts] = nextAttempts
            if (nextAttempts >= 5) {
                lockoutUntil = System.currentTimeMillis() + 5 * 60_000L
                prefs[keyOtpLockoutUntilMs] = lockoutUntil
            }
        }
        return lockoutUntil
    }

    suspend fun resetOtpRateLimit() {
        context.dataStore.edit { prefs ->
            prefs[keyOtpFailedAttempts] = 0
            prefs[keyOtpLockoutUntilMs] = 0L
        }
    }
}
