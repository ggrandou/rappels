package net.grandou.rappels

import java.time.LocalTime
import android.content.Context

/** Appearance mode chosen by the user. */
enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "Du système"),
    LIGHT("light", "Clair"),
    DARK("dark", "Sombre");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/** App settings (SharedPreferences, local to the phone). */
class Settings(context: Context) {
    companion object {
        /** 04:00: late enough for a bedtime after midnight, early enough for a morning reminder. */
        private const val DEFAULT_DAY_START_MINUTES = 4 * 60

        /** Length of a postponement ("Reporter") unless the user chose another. */
        const val DEFAULT_SNOOZE_MINUTES = 30

        /** Durations offered for a postponement, in minutes. */
        val SNOOZE_CHOICES = listOf(5, 10, 15, 30, 45, 60, 90, 120)
    }

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString("theme", null))
        set(v) = prefs.edit().putString("theme", v.key).apply()

    /** Instant (epoch ms) of the last backup made from this phone; 0 = never. */
    var lastBackup: Long
        get() = prefs.getLong("last_backup", 0L)
        set(v) = prefs.edit().putLong("last_backup", v).apply()

    /**
     * Backup password, only if the user asked to remember it (null otherwise). Stored in clear: it protects the file
     * once off the phone, while the database itself sits unencrypted next to it in the app's private storage.
     */
    var backupPassword: String?
        get() = prefs.getString("backup_password", null)
        set(v) = prefs.edit().putString("backup_password", v).apply()

    /**
     * Persistent reminders (default): the notification stays until the occurrence gets an answer and comes back
     * if swiped away. Off: an ordinary notification that the user can dismiss for good.
     */
    var persistentReminders: Boolean
        get() = prefs.getBoolean("persistent_reminders", true)
        set(v) = prefs.edit().putBoolean("persistent_reminders", v).apply()

    /**
     * Time at which a day starts for the screens and for what is "missed" (see `engine/LogicalDay`), to the minute,
     * 04:00 by default. Ringing times do not depend on it.
     */
    var dayStart: LocalTime
        get() = LocalTime.ofSecondOfDay(prefs.getInt("day_start_minutes", DEFAULT_DAY_START_MINUTES).coerceIn(0, 24 * 60 - 1) * 60L)
        set(v) = prefs.edit().putInt("day_start_minutes", v.hour * 60 + v.minute).apply()

    /** Length of a postponement, in minutes (30 by default); read at each answer, so a change applies at once. */
    var snoozeMinutes: Int
        get() = prefs.getInt("snooze_minutes", DEFAULT_SNOOZE_MINUTES).coerceIn(1, 24 * 60)
        set(v) = prefs.edit().putInt("snooze_minutes", v).apply()

    /** Keys of the recognition engines the user turned off (see `recognize/Engine`); none by default. */
    var disabledEngines: Set<String>
        get() = prefs.getStringSet("disabled_engines", null)?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("disabled_engines", v).apply()

    /** Version of the start-up carousel the user has gone through; 0 = never. */
    var onboardingVersion: Int
        get() = prefs.getInt("onboarding_version", 0)
        set(v) = prefs.edit().putInt("onboarding_version", v).apply()

    /** Version of the medical warning the user has accepted; 0 = never. */
    var warningVersion: Int
        get() = prefs.getInt("warning_version", 0)
        set(v) = prefs.edit().putInt("warning_version", v).apply()
}
