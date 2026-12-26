package af.shizuku.manager

import af.shizuku.manager.utils.MultiLocaleEntity

object Helps {
    // Points at Service-Connection's "Starting via PC ADB" section specifically — this link is
    // shown alongside "requires computer connection" copy, so it should land the reader
    // directly on the PC-adb walkthrough, not the page top (which used to be a dead
    // "Setup" page 404 before that, and even after fixing it to a real page, this exact
    // section didn't exist yet — the link resolved but didn't actually answer what the
    // reader came for).
    val ADB =
        MultiLocaleEntity().apply {
            put("zh-CN", "https://shizuku.rikka.app/zh-hans/guide/setup/#%E9%80%9A%E8%BF%87%E8%BF%9E%E6%8E%A5%E7%94%B5%E8%84%91%E5%90%AF%E5%8A%A8")
            put("zh-TW", "https://shizuku.rikka.app/zh-hant/guide/setup/#%E9%80%9A%E9%81%8E%E9%80%A3%E6%8E%A5%E9%9B%BB%E8%85%A6%E5%95%9F%E5%8B%95")
            put("en", "https://shizuku.rikka.app/guide/setup/#start-by-connecting-to-a-computer")
        }

    val ADB_ANDROID11 =
        MultiLocaleEntity().apply {
            put("zh-CN", "https://shizuku.rikka.app/zh-hans/guide/setup/#%E9%80%9A%E8%BF%87%E6%97%A0%E7%BA%BF%E8%B0%83%E8%AF%95%E5%90%AF%E5%8A%A8")
            put("zh-TW", "https://shizuku.rikka.app/zh-hant/guide/setup/#%E9%80%9A%E9%81%8E%E7%84%A1%E7%B7%9A%E8%AA%BF%E8%A9%A6%E5%95%9F%E5%8B%95")
            put("en", "https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging")
        }

    // "Supported-apps" doesn't exist as its own page either — Knowledgebase is the closest
    // real landing page until a dedicated compatibility list is written.

    val HOME =
        MultiLocaleEntity().apply {
            put("en", "https://github.com/Hiaashuu/Shizukaa/tree/master/README.md#developer-guide")
        }

    val ADB_PERMISSION =
        MultiLocaleEntity().apply {
            put("zh-CN", "https://github.com/Hiaashuu/Shizukaa/wiki/Service-Connection#error-reference")
            put("zh-TW", "https://github.com/Hiaashuu/Shizukaa/wiki/Service-Connection#error-reference")
            put("en", "https://github.com/Hiaashuu/Shizukaa/wiki/Service-Connection#error-reference")
        }

    val SUI =
        MultiLocaleEntity().apply {
            put("en", "https://github.com/RikkaApps/Sui")
        }

    val RISH =
        MultiLocaleEntity().apply {
            put("en", "https://github.com/Hiaashuu/Shizukaa/tree/master/rish")
        }
}
