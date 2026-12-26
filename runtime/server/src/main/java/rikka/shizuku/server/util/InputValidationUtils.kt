package rikka.shizuku.server.util

import java.util.regex.Pattern

object InputValidationUtils {

    private val VALID_DNS_MODES = listOf(
        "off",
        "opportunistic",
        "hostname"
    )

    private val VALID_SPOOF_TARGETS = listOf(
        "auto",
        "pixel_9_pro_xl",
        "pixel_8_pro",
        "s24_ultra",
        "s23_ultra",
        "s22_ultra",
        "oneplus_12",
        "nothing_phone_2"
    )

    @JvmStatic
    fun isValidSpoofTarget(target: String?): Boolean {
        if (target.isNullOrEmpty()) return false
        return VALID_SPOOF_TARGETS.contains(target.lowercase())
    }

    @JvmStatic
    fun getValidSpoofTargets(): String {
        return VALID_SPOOF_TARGETS.joinToString(", ")
    }

    private val HOSTNAME_PATTERN = Pattern.compile(
        "^([a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?$"
    )

    private val SIMPLE_HOSTNAME_PATTERN = Pattern.compile(
        "^[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?$"
    )

    @JvmStatic
    fun isValidDnsMode(mode: String?): Boolean {
        if (mode.isNullOrEmpty()) {
            return false
        }
        return VALID_DNS_MODES.contains(mode.lowercase())
    }

    @JvmStatic
    fun isValidHostname(hostname: String?): Boolean {
        if (hostname.isNullOrEmpty()) {
            return false
        }

        if (hostname.length > 253) {
            return false
        }

        if (!hostname.contains(".")) {
            return SIMPLE_HOSTNAME_PATTERN.matcher(hostname).matches()
        }

        return HOSTNAME_PATTERN.matcher(hostname).matches()
    }

    @JvmStatic
    fun sanitizeHostname(hostname: String?): String? {
        if (hostname.isNullOrEmpty()) {
            return null
        }

        return hostname.replace("[^a-zA-Z0-9.\\-]".toRegex(), "")
    }

    @JvmStatic
    fun validateAndSanitizeHostname(hostname: String?): String? {
        val sanitized = sanitizeHostname(hostname)
        if (sanitized.isNullOrEmpty() || !isValidHostname(sanitized)) {
            return null
        }
        return sanitized
    }

    private val PACKAGE_NAME_PATTERN = Pattern.compile(
        "^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*$"
    )

    @JvmStatic
    fun isValidPackageName(packageName: String?): Boolean {
        if (packageName.isNullOrEmpty() || packageName.length > 255) return false
        return PACKAGE_NAME_PATTERN.matcher(packageName).matches()
    }

    private val ALLOWED_STORAGE_PREFIXES = listOf(
        "/data/data/",
        "/data/user/",
        "/data/app/",
        "/storage/emulated/",
        "/sdcard/",
        "/data/adb/shizuku/"
    )

    @JvmStatic
    fun isSafePath(path: String?): Boolean {
        if (path.isNullOrEmpty()) return false

        return try {

            val canonicalPath = java.io.File(path).canonicalPath

            ALLOWED_STORAGE_PREFIXES.any { prefix ->
                canonicalPath.startsWith(prefix) || canonicalPath == prefix.removeSuffix("/")
            }
        } catch (_: Exception) {

            false
        }
    }
}