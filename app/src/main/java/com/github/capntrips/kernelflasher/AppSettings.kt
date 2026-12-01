package com.github.capntrips.kernelflasher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.capntrips.kernelflasher.ui.theme.ThemeId

/**
 * Small persistent settings store (SharedPreferences, no extra dependencies).
 * Values are Compose state, so any composable that reads them recomposes when they change.
 * Call [ensureInit] with any Context before reading; it is cheap and idempotent.
 */
object AppSettings {
    private const val PREFS_NAME = "tropsi_settings"
    private const val KEY_THEME = "theme"
    private const val KEY_GLOW = "glow"
    private const val KEY_HAPTICS = "haptics"
    private const val KEY_RIM = "rim_border"
    private const val KEY_BACKUP_BEFORE_FLASH = "backup_before_flash"
    private const val KEY_KEEP_AUTO_BACKUPS = "keep_auto_backups"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_NOTIFICATION_ASKED = "notification_permission_asked"

    const val MIN_AUTO_BACKUPS = 1
    const val MAX_AUTO_BACKUPS = 10

    private var prefs: SharedPreferences? = null

    var themeId by mutableStateOf(ThemeId.TROPSI_RED)
        private set
    var glow by mutableStateOf(true)
        private set
    var haptics by mutableStateOf(true)
        private set
    var rimBorder by mutableStateOf(true)
        private set
    var backupBeforeFlash by mutableStateOf(true)
        private set
    var keepAutoBackups by mutableStateOf(3)
        private set
    var keepScreenOn by mutableStateOf(true)
        private set

    @Synchronized
    fun ensureInit(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        themeId = ThemeId.from(p.getString(KEY_THEME, null))
        glow = p.getBoolean(KEY_GLOW, true)
        haptics = p.getBoolean(KEY_HAPTICS, true)
        rimBorder = p.getBoolean(KEY_RIM, true)
        backupBeforeFlash = p.getBoolean(KEY_BACKUP_BEFORE_FLASH, true)
        keepAutoBackups = p.getInt(KEY_KEEP_AUTO_BACKUPS, 3).coerceIn(MIN_AUTO_BACKUPS, MAX_AUTO_BACKUPS)
        keepScreenOn = p.getBoolean(KEY_KEEP_SCREEN_ON, true)
    }

    /** True once the notification permission has been asked for, so we never nag. */
    fun hasAskedNotificationPermission(): Boolean = prefs?.getBoolean(KEY_NOTIFICATION_ASKED, false) ?: true

    fun markNotificationPermissionAsked() {
        prefs?.edit()?.putBoolean(KEY_NOTIFICATION_ASKED, true)?.apply()
    }

    fun updateThemeId(value: ThemeId) {
        themeId = value
        prefs?.edit()?.putString(KEY_THEME, value.key)?.apply()
    }

    fun updateGlow(value: Boolean) {
        glow = value
        prefs?.edit()?.putBoolean(KEY_GLOW, value)?.apply()
    }

    fun updateHaptics(value: Boolean) {
        haptics = value
        prefs?.edit()?.putBoolean(KEY_HAPTICS, value)?.apply()
    }

    fun updateRimBorder(value: Boolean) {
        rimBorder = value
        prefs?.edit()?.putBoolean(KEY_RIM, value)?.apply()
    }

    /** Puts theme and effect switches back to their defaults. Flashing options are left alone. */
    fun resetAppearance() {
        updateThemeId(ThemeId.TROPSI_RED)
        updateGlow(true)
        updateRimBorder(true)
        updateHaptics(true)
    }

    fun updateBackupBeforeFlash(value: Boolean) {
        backupBeforeFlash = value
        prefs?.edit()?.putBoolean(KEY_BACKUP_BEFORE_FLASH, value)?.apply()
    }

    fun updateKeepAutoBackups(value: Int) {
        val v = value.coerceIn(MIN_AUTO_BACKUPS, MAX_AUTO_BACKUPS)
        keepAutoBackups = v
        prefs?.edit()?.putInt(KEY_KEEP_AUTO_BACKUPS, v)?.apply()
    }

    fun updateKeepScreenOn(value: Boolean) {
        keepScreenOn = value
        prefs?.edit()?.putBoolean(KEY_KEEP_SCREEN_ON, value)?.apply()
    }
}
