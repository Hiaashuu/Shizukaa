package af.shizuku.manager.security

import java.io.File

object SecurityGuard {

    fun isTampered(): Boolean = checkXposed() || checkFrida()

    private fun checkXposed(): Boolean {
        try {
            val classLoader = ClassLoader.getSystemClassLoader()
            classLoader.loadClass("de.robv.android.xposed.XposedBridge")
            return true
        } catch (_: Exception) {

        }
        return false
    }

    private fun checkFrida(): Boolean {

        val fridaFiles =
            listOf(
                "/data/local/tmp/frida-server",
                "/data/local/tmp/re.frida.server",
            )
        for (path in fridaFiles) {
            if (File(path).exists()) return true
        }
        return false
    }
}
