package rikka.shizuku.server

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.ServiceManager
import android.util.Log
import af.shizuku.server.IActivityManagerPlus
import af.shizuku.common.compat.Android17Compat
import af.shizuku.common.util.UserHandleCompat
import rikka.hidden.compat.ActivityManagerApis
import rikka.shizuku.server.api.IContentProviderUtils
import rikka.shizuku.server.util.InputValidationUtils
import rikka.shizuku.server.util.ShellExecutor

class ActivityManagerPlusImpl(private val allowed: java.util.function.BooleanSupplier) : IActivityManagerPlus.Stub() {

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "ActivityManagerPlus")
        return super.onTransact(code, data, reply, flags)
    }

    companion object {
        private const val TAG = "ActivityManagerPlus"

        private fun packageManagerService(): Any? = try {
            val binder = ServiceManager.getService("package") ?: return null
            Class.forName("android.content.pm.IPackageManager\$Stub")
                .getDeclaredMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
        } catch (e: Exception) {
            Log.w(TAG, "packageManagerService unavailable", e)
            null
        }

        private fun activityManagerService(): Any? = try {
            val binder = ServiceManager.getService("activity") ?: return null
            Class.forName("android.app.IActivityManager\$Stub")
                .getDeclaredMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
        } catch (e: Exception) {
            Log.w(TAG, "activityManagerService unavailable", e)
            null
        }

        private fun usageStatsService(): Any? = try {
            val binder = ServiceManager.getService("usagestats") ?: return null
            Class.forName("android.app.usage.IUsageStatsManager\$Stub")
                .getDeclaredMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
        } catch (e: Exception) {
            Log.w(TAG, "usageStatsService unavailable", e)
            null
        }
    }

    private fun callingUserId() = UserHandleCompat.getUserId(Binder.getCallingUid())

    override fun deepForceStop(packageName: String?): Boolean {
        if (packageName == null) return false
        return try {
            ActivityManagerApis.forceStopPackageNoThrow(packageName, callingUserId())
            true
        } catch (e: Exception) {
            Log.w(TAG, "deepForceStop failed for $packageName", e)
            false
        }
    }

    override fun setAppStandbyBucket(packageName: String?, bucket: Int): Boolean {
        if (packageName == null) return false

        try {
            val um = usageStatsService() ?: error("no usagestats service")
            val method = um.javaClass.methods.firstOrNull { it.name == "setAppStandbyBucket" }
                ?: error("setAppStandbyBucket not found")
            method.invoke(um, packageName, bucket, callingUserId())
            return true
        } catch (e: Exception) {
            Log.w(TAG, "setAppStandbyBucket IPC failed, falling back to exec", e)
        }

        if (!InputValidationUtils.isValidPackageName(packageName)) return false
        val bucketStr = when (bucket) {
            10 -> "active"
            20 -> "working_set"
            30 -> "frequent"
            40 -> "rare"
            45, 50 -> "restricted"
            else -> bucket.toString()
        }
        return ShellExecutor.execBool("am", "set-standby-bucket", packageName, bucketStr)
    }

    override fun killAllBackgroundProcesses(): Boolean {

        try {
            val am = activityManagerService() ?: error("no activity service")
            val method = am.javaClass.methods.firstOrNull { it.name == "killAllBackgroundProcesses" }
                ?: error("killAllBackgroundProcesses not found")
            method.invoke(am)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "killAllBackgroundProcesses IPC failed, falling back to exec", e)
        }
        return ShellExecutor.execBool("am", "kill-all")
    }

    private fun setApplicationEnabledSetting(packageName: String, state: Int): Boolean {

        return try {
            val pm = packageManagerService() ?: error("no package service")
            val method = pm.javaClass.methods.firstOrNull { it.name == "setApplicationEnabledSetting" }
                ?: error("setApplicationEnabledSetting not found")
            method.invoke(pm, packageName, state, 0, callingUserId(), "com.android.shell")
            true
        } catch (e: Exception) {
            Log.w(TAG, "setApplicationEnabledSetting IPC failed for $packageName state=$state", e)
            false
        }
    }

    override fun freezeApp(packageName: String?): Boolean {
        if (packageName == null) return false
        if (BootCriticalPackages.refuse(TAG, "freezeApp", packageName, callingUserId())) return false

        if (setApplicationEnabledSetting(packageName, 3)) return true
        if (!InputValidationUtils.isValidPackageName(packageName)) return false

        if (ShellExecutor.execBool("pm", "disable-user", "--user", callingUserId().toString(), packageName)) {
            return true
        }

        return ShellExecutor.execBool("cmd", "package", "suspend", "--user", callingUserId().toString(), packageName)
    }

    override fun unfreezeApp(packageName: String?): Boolean {
        if (packageName == null) return false
        var restored = false

        if (setApplicationEnabledSetting(packageName, 0)) {
            restored = true
        }
        if (InputValidationUtils.isValidPackageName(packageName)) {
            ShellExecutor.execBool("cmd", "package", "unsuspend", "--user", callingUserId().toString(), packageName)
            if (!restored) {
                restored = ShellExecutor.execBool("pm", "enable", "--user", callingUserId().toString(), packageName)
            }
        }
        return restored
    }

    override fun isAppFrozen(packageName: String?): Boolean {
        if (packageName == null) return false

        try {
            val ai = Android17Compat.getApplicationInfo(packageName, 0L, callingUserId())
            if (ai != null) {
                val suspended = (ai.flags and (1 shl 30)) != 0
                return !ai.enabled || suspended
            }
        } catch (e: Exception) {
            Log.w(TAG, "isAppFrozen IPC failed for $packageName, falling back", e)
        }

        if (!InputValidationUtils.isValidPackageName(packageName)) return false

        return ShellExecutor.exec("pm", "list", "packages", "-d", "--user", callingUserId().toString(), packageName)
            .lineSequence()
            .any { it.trim() == "package:$packageName" }
    }

    override fun setAppProcessLimit(limit: Int) {

        try {
            val am = activityManagerService()
            val method = am?.javaClass?.methods?.firstOrNull { it.name == "setProcessLimit" }
            if (method != null) {
                method.invoke(am, limit)
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "setProcessLimit IPC failed", e)
        }

        try {
            val userId = callingUserId()
            val provider = ActivityManagerApis.getContentProviderExternal(
                "settings", userId, null, "com.android.shell"
            )
            if (provider != null) {
                val extras = Bundle().apply { putString("value", limit.toString()) }
                IContentProviderUtils.callCompat(provider, null, "settings", "PUT_global", "max_phantom_processes", extras)
            }
        } catch (_: Exception) {}
        ShellExecutor.execCode("am", "set-process-limit", limit.toString())
    }

    override fun getRunningProcesses(): List<String> {

        try {
            val am = activityManagerService() ?: error("no activity service")
            val method = am.javaClass.methods.firstOrNull { it.name == "getRunningAppProcesses" }
                ?: error("getRunningAppProcesses not found")
            @Suppress("UNCHECKED_CAST")
            val procs = method.invoke(am) as? List<*>
            if (!procs.isNullOrEmpty()) {
                return procs.mapNotNull { p ->
                    if (p == null) return@mapNotNull null
                    try {
                        val name = p.javaClass.getField("processName").get(p) as? String ?: return@mapNotNull null
                        val pid = p.javaClass.getField("pid").get(p) as? Int ?: 0
                        "$name $pid"
                    } catch (_: Exception) { null }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getRunningAppProcesses IPC failed, falling back to exec", e)
        }

        return ShellExecutor.exec("ps", "-A", "-o", "NAME,RSS,PID").lines()
    }

    private fun createPackageDataObserver(latch: java.util.concurrent.CountDownLatch): IBinder {

        return object : android.os.Binder() {
            init { attachInterface(null, "android.content.pm.IPackageDataObserver") }
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                return when (code) {
                    IBinder.FIRST_CALL_TRANSACTION -> {
                        data.enforceInterface("android.content.pm.IPackageDataObserver")
                        latch.countDown()
                        reply?.writeNoException()
                        true
                    }
                    else -> super.onTransact(code, data, reply, flags)
                }
            }
        }
    }

    override fun clearAppCache(packageName: String?): Boolean {
        if (packageName == null) return false
        val userId = callingUserId()

        try {
            val pm = packageManagerService() ?: error("no package service")
            val latch = java.util.concurrent.CountDownLatch(1)
            val observer = createPackageDataObserver(latch)
            val method = pm.javaClass.methods.firstOrNull { it.name == "deleteApplicationCacheFilesAsUser" }
                ?: pm.javaClass.methods.firstOrNull { it.name == "deleteApplicationCacheFiles" }
                ?: error("deleteApplicationCacheFiles[AsUser] not found")
            if (method.parameterCount == 3) {
                method.invoke(pm, packageName, observer, userId)
            } else {
                method.invoke(pm, packageName, observer)
            }
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "clearAppCache IPC failed for $packageName, falling back to exec", e)
        }

        if (!InputValidationUtils.isValidPackageName(packageName)) return false
        return ShellExecutor.execBool("pm", "clear-cache", "--user", callingUserId().toString(), packageName)
    }

    override fun clearAppData(packageName: String?): Boolean {
        if (packageName == null) return false
        val userId = callingUserId()

        if (BootCriticalPackages.refuse(TAG, "clearAppData", packageName, userId)) return false
        if (!InputValidationUtils.isValidPackageName(packageName)) return false

        try {
            val pm = packageManagerService() ?: error("no package service")
            val latch = java.util.concurrent.CountDownLatch(1)
            val observer = createPackageDataObserver(latch)
            val method = pm.javaClass.methods.firstOrNull { it.name == "clearApplicationUserData" }
                ?: error("clearApplicationUserData not found")
            method.invoke(pm, packageName, observer, userId)

            return latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.w(TAG, "clearAppData IPC failed for $packageName, falling back to exec", e)
        }
        return ShellExecutor.execBool("pm", "clear", "--user", userId.toString(), packageName)
    }
}
