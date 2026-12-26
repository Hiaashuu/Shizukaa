package rikka.shizuku.server.util

object StorageAccessPolicy {

    private val PRIVATE_DATA_PREFIXES = listOf("/data/data", "/data/user", "/data/adb/shizuku")

    private val EXTERNAL_APP_DIRS =

        Regex("^(/storage/emulated/\\d+|/storage/self/primary|/sdcard)/Android/(data|obb)(/.*)?$", RegexOption.IGNORE_CASE)

    private const val APK_DIR = "/data/app"

    fun isAllowed(canonicalPath: String, write: Boolean, unrestricted: Boolean): Boolean {
        if (unrestricted) return true
        if (PRIVATE_DATA_PREFIXES.any { isUnder(canonicalPath, it) }) return false
        if (EXTERNAL_APP_DIRS.matches(canonicalPath)) return false
        if (write && isUnder(canonicalPath, APK_DIR)) return false
        return true
    }

    private fun isUnder(path: String, dir: String): Boolean = path == dir || path.startsWith("$dir/")
}
