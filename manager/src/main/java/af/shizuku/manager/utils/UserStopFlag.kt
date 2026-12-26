package af.shizuku.manager.utils

import af.shizuku.manager.ShizukuSettings

object UserStopFlag {
    private const val KEY = "user_stopped"

    fun mark() {
        runCatching {
            ShizukuSettings
                .getPreferences()
                .edit()
                .putBoolean(KEY, true)
                .apply()
        }
    }

    fun clear() {
        runCatching {
            ShizukuSettings
                .getPreferences()
                .edit()
                .remove(KEY)
                .apply()
        }
    }

    fun isSet(): Boolean = runCatching { ShizukuSettings.getPreferences().getBoolean(KEY, false) }.getOrDefault(false)
}
