package af.shizuku.manager.utils

import af.shizuku.manager.ShizukuSettings

object SentryEventDeduper {
    private const val WINDOW_MILLIS = 15 * 60 * 1000L
    private const val MAX_TRACKED_KEYS = 200
    private const val MAX_EVENTS_PER_DAY = 10
    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    private val lastSentAt = LinkedHashMap<String, Long>()

    @Synchronized
    fun shouldSend(
        tag: String,
        message: String,
    ): Boolean {
        val key = "$tag $message"
        val now = System.currentTimeMillis()
        val last = lastSentAt[key]
        if (last != null && now - last < WINDOW_MILLIS) {
            return false
        }
        lastSentAt[key] = now
        if (lastSentAt.size > MAX_TRACKED_KEYS) {
            val oldestKey = lastSentAt.entries.minByOrNull { it.value }?.key
            if (oldestKey != null) lastSentAt.remove(oldestKey)
        }
        return true
    }

    @Synchronized
    fun checkDailyLimitAndIncrement(): Boolean {
        val prefs = ShizukuSettings.getPreferences() ?: return true
        val now = System.currentTimeMillis()
        val windowStart = prefs.getLong("sentry_daily_window_start", 0L)
        val currentCount = prefs.getInt("sentry_daily_event_count", 0)

        if (now - windowStart > DAY_MILLIS || windowStart == 0L) {
            prefs
                .edit()
                .putLong("sentry_daily_window_start", now)
                .putInt("sentry_daily_event_count", 1)
                .apply()
            ShizukuSettings.setSentryLimitReached(false)
            return true
        }

        if (currentCount >= MAX_EVENTS_PER_DAY) {

            ShizukuSettings.setSentryLimitReached(true)
            return false
        }

        prefs.edit().putInt("sentry_daily_event_count", currentCount + 1).apply()
        return true
    }

    @Synchronized
    fun resetIfWindowExpired() {
        val prefs = ShizukuSettings.getPreferences() ?: return
        val now = System.currentTimeMillis()
        val windowStart = prefs.getLong("sentry_daily_window_start", 0L)
        if (now - windowStart > DAY_MILLIS && windowStart != 0L) {
            prefs
                .edit()
                .putLong("sentry_daily_window_start", now)
                .putInt("sentry_daily_event_count", 0)
                .apply()
            ShizukuSettings.setSentryLimitReached(false)
        }
    }
}
