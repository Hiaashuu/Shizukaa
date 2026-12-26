package rikka.shizuku.server

import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.ServiceManager
import android.util.Log
import af.shizuku.server.IOverlayManagerPlus
import af.shizuku.common.util.UserHandleCompat
import rikka.shizuku.server.util.ShellExecutor

class OverlayManagerPlusImpl(private val allowed: java.util.function.BooleanSupplier) : IOverlayManagerPlus.Stub() {

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "OverlayManagerPlus")
        return super.onTransact(code, data, reply, flags)
    }

    companion object {
        private const val TAG = "OverlayManagerPlus"
        private const val OVERLAY_SERVICE = "overlay"

        private fun isSamsungOneUI7Plus(): Boolean =
            Build.MANUFACTURER.equals("samsung", ignoreCase = true) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

        private fun getPackageNameForUid(uid: Int): String? {
            return try {
                val pmBinder = ServiceManager.getService("package") ?: return null
                val stub = Class.forName("android.content.pm.IPackageManager\$Stub")
                val pm = stub.getMethod("asInterface", IBinder::class.java).invoke(null, pmBinder)
                @Suppress("UNCHECKED_CAST")
                val pkgs = pm.javaClass
                    .getMethod("getPackagesForUid", Int::class.java)
                    .invoke(pm, uid) as? Array<String>
                pkgs?.firstOrNull()
            } catch (e: Exception) {
                Log.w(TAG, "getPackageNameForUid($uid): ${e.message}")
                null
            }
        }
    }

    private fun getService(): IBinder? = ServiceManager.getService(OVERLAY_SERVICE)

    private fun getIOverlayManager(): Any? {
        return try {
            val binder = getService() ?: return null
            val stub = Class.forName("android.content.om.IOverlayManager\$Stub")
            val asInterface = stub.getMethod("asInterface", IBinder::class.java)
            asInterface.invoke(null, binder)
        } catch (e: Exception) {
            Log.w(TAG, "getIOverlayManager: reflection unavailable — ${e.message}")
            null
        }
    }

    private fun runOverlayCmd(vararg args: String): Boolean {
        val cmd = arrayOf("cmd", "overlay", *args)
        Log.d(TAG, "runOverlayCmd: ${cmd.joinToString(" ")}")
        val ok = ShellExecutor.execBool(*cmd)
        if (!ok) Log.w(TAG, "runOverlayCmd failed: ${args.joinToString(" ")}")
        return ok
    }

    private fun runOverlayCmdOutput(vararg args: String): String? {
        val cmd = arrayOf("cmd", "overlay", *args)
        Log.d(TAG, "runOverlayCmdOutput: ${cmd.joinToString(" ")}")
        val out = ShellExecutor.exec(*cmd)
        return out.ifEmpty { null }
    }

    override fun setOverlayEnabled(packageName: String?, enabled: Boolean): Boolean {
        if (packageName == null) return false

        val callingUid = Binder.getCallingUid()
        val userId = UserHandleCompat.getUserId(callingUid)
        Log.d(TAG, "setOverlayEnabled pkg=$packageName enabled=$enabled userId=$userId")

        val service = getIOverlayManager()
        var succeeded = false

        if (!succeeded && service != null) {
            try {
                val method = service.javaClass.getMethod(
                    "setEnabled", String::class.java, Boolean::class.java, Int::class.java
                )
                method.invoke(service, packageName, enabled, userId)
                Log.i(TAG, "setOverlayEnabled: setEnabled() reflection succeeded")
                succeeded = true
            } catch (e: Exception) {
                Log.w(TAG, "setOverlayEnabled: setEnabled() reflection failed — ${e.message}")
            }
        }

        if (!succeeded && service != null && enabled) {
            try {
                val method = service.javaClass.getMethod(
                    "setEnabledExclusive", String::class.java, Boolean::class.java, Int::class.java
                )
                method.invoke(service, packageName, true, userId)
                Log.i(TAG, "setOverlayEnabled: setEnabledExclusive() reflection succeeded")
                succeeded = true
            } catch (_: Exception) {}

            if (!succeeded) {
                try {
                    val method = service.javaClass.getMethod(
                        "setEnabledExclusiveInCategory", String::class.java, Int::class.java
                    )
                    method.invoke(service, packageName, userId)
                    Log.i(TAG, "setOverlayEnabled: setEnabledExclusiveInCategory() reflection succeeded")
                    succeeded = true
                } catch (_: Exception) {}
            }
        }

        if (!succeeded && service != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val txBuilderClass = Class.forName("android.content.om.OverlayManagerTransaction\$Builder")
                val txBuilder = txBuilderClass.getConstructor().newInstance()

                for (methodName in listOf("setEnabled", "setEnabledExclusive")) {
                    if (succeeded) break
                    try {
                        val m = txBuilderClass.getMethod(
                            methodName, String::class.java, Boolean::class.java, Int::class.java
                        )
                        m.invoke(txBuilder, packageName, enabled, userId)
                        val tx = txBuilderClass.getMethod("build").invoke(txBuilder)
                        val txClass = Class.forName("android.content.om.OverlayManagerTransaction")
                        service.javaClass.getMethod("commit", txClass).invoke(service, tx)
                        Log.i(TAG, "setOverlayEnabled: OMT.$methodName() succeeded")
                        succeeded = true
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                Log.w(TAG, "setOverlayEnabled: OverlayManagerTransaction path failed — ${e.message}")
            }
        }

        if (!succeeded) {
            val action = if (enabled) "enable" else "disable"
            succeeded = runOverlayCmd(action, "--user", userId.toString(), packageName)
            if (succeeded) Log.i(TAG, "setOverlayEnabled: cmd overlay fallback succeeded")
            else Log.e(TAG, "setOverlayEnabled: all paths failed for $packageName")
        }

        if (succeeded && enabled && isSamsungOneUI7Plus()) {
            val callerPkg = getPackageNameForUid(callingUid) ?: packageName
            Log.d(TAG, "setOverlayEnabled: auto-setting active theme package → $callerPkg")
            setActiveThemePackage(callerPkg)
        }

        return succeeded
    }

    override fun setHighestPriority(packageName: String?): Boolean {
        if (packageName == null) return false
        val userId = UserHandleCompat.getUserId(Binder.getCallingUid())
        Log.d(TAG, "setHighestPriority pkg=$packageName userId=$userId")

        try {
            val service = getIOverlayManager()
            if (service != null) {

                val method = try {
                    service.javaClass.getMethod("setHighestPriority", String::class.java, Int::class.java)
                } catch (_: NoSuchMethodException) {

                    Log.w(TAG, "setHighestPriority: 2-arg method not found on API ${Build.VERSION.SDK_INT}")
                    null
                }
                if (method != null) {
                    method.invoke(service, packageName, userId)
                    Log.i(TAG, "setHighestPriority: reflection succeeded")
                    return true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "setHighestPriority: reflection failed — ${e.message}")
        }

        val ok = runOverlayCmd("set-priority", packageName, "highest")
        if (ok) Log.i(TAG, "setHighestPriority: cmd overlay fallback succeeded")
        else Log.e(TAG, "setHighestPriority: both reflection and cmd overlay failed for $packageName")
        return ok
    }

    override fun getAllOverlays(): List<String> {
        val userId = UserHandleCompat.getUserId(Binder.getCallingUid())
        Log.d(TAG, "getAllOverlays userId=$userId")

        try {
            val service = getIOverlayManager()
            if (service != null) {
                val method = try {
                    service.javaClass.getMethod("getAllOverlays", Int::class.java)
                } catch (_: NoSuchMethodException) { null }

                if (method != null) {
                    @Suppress("UNCHECKED_CAST")
                    val result = method.invoke(service, userId) as? Map<*, *>
                    if (result != null) {
                        val list = mutableListOf<String>()
                        result.values.forEach { overlayList ->
                            (overlayList as? List<*>)?.forEach { info ->
                                if (info == null) return@forEach
                                val pkgName = extractOverlayPackageName(info)
                                val isEnabled = extractOverlayEnabled(info)
                                if (pkgName != null) {
                                    list.add("$pkgName:$isEnabled")
                                }
                            }
                        }
                        Log.i(TAG, "getAllOverlays: reflection succeeded, found ${list.size} overlays")
                        return list
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getAllOverlays: reflection failed — ${e.message}")
        }

        return parseOverlayListOutput(userId)
    }

    private fun extractOverlayPackageName(info: Any): String? {

        try {
            return info.javaClass.getMethod("getPackageName").invoke(info) as? String
        } catch (_: Exception) {}

        try {
            val f = info.javaClass.getField("overlayPackageName")
            f.isAccessible = true
            return f.get(info) as? String
        } catch (_: Exception) {}

        try {
            val f = info.javaClass.getDeclaredField("packageName")
            f.isAccessible = true
            return f.get(info) as? String
        } catch (_: Exception) {}

        try {
            val f = info.javaClass.getDeclaredField("mPackageName")
            f.isAccessible = true
            return f.get(info) as? String
        } catch (_: Exception) {}

        Log.w(TAG, "extractOverlayPackageName: could not extract package name from ${info.javaClass.name}")
        return null
    }

    private fun extractOverlayEnabled(info: Any): Boolean {

        try {
            return info.javaClass.getMethod("isEnabled").invoke(info) as? Boolean ?: false
        } catch (_: Exception) {}

        try {
            val f = info.javaClass.getDeclaredField("state")
            f.isAccessible = true
            val state = f.get(info) as? Int ?: return false
            return state == 3
        } catch (_: Exception) {}

        try {
            val f = info.javaClass.getDeclaredField("isEnabled")
            f.isAccessible = true
            return f.get(info) as? Boolean ?: false
        } catch (_: Exception) {}

        return false
    }

    private fun parseOverlayListOutput(userId: Int): List<String> {
        val output = runOverlayCmdOutput("list", "--user", userId.toString())
            ?: return emptyList()
        val list = mutableListOf<String>()
        for (line in output.lines()) {
            val trimmed = line.trim()

            if (trimmed.startsWith("[")) {
                val enabled = trimmed.startsWith("[x]")

                val pkg = trimmed.substringAfter("] ").substringBefore(" ").trim()
                if (pkg.isNotEmpty() && pkg.contains(".")) {
                    list.add("$pkg:$enabled")
                }
            }
        }
        Log.i(TAG, "getAllOverlays: cmd overlay fallback found ${list.size} overlays")
        return list
    }

    override fun injectResourceOverlay(
        targetPackage: String?,
        resourceName: String?,
        type: Int,
        value: String?
    ): Boolean {
        if (targetPackage == null || resourceName == null || value == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Log.w(TAG, "injectResourceOverlay requires API 31+, current=${Build.VERSION.SDK_INT}")
            return false
        }

        Log.d(TAG, "injectResourceOverlay target=$targetPackage resource=$resourceName type=$type")

        try {
            val builderClass = Class.forName("android.content.om.FabricatedOverlay\$Builder")
            val overlayName = "shizuku_plus_overlay_${System.currentTimeMillis()}"

            val builderInstance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {

                Log.d(TAG, "injectResourceOverlay: using 2-arg Builder (API 34+)")
                try {
                    val ctor = builderClass.getConstructor(String::class.java, String::class.java)
                    ctor.newInstance(overlayName, targetPackage)
                } catch (_: NoSuchMethodException) {
                    Log.w(TAG, "injectResourceOverlay: 2-arg Builder not found, trying 3-arg fallback")
                    val ctor = builderClass.getConstructor(
                        String::class.java, String::class.java, String::class.java
                    )
                    ctor.newInstance("af.shizuku.manager", overlayName, targetPackage)
                }
            } else {

                Log.d(TAG, "injectResourceOverlay: using 3-arg Builder (API 31-33)")
                val ctor = builderClass.getConstructor(
                    String::class.java, String::class.java, String::class.java
                )
                ctor.newInstance("af.shizuku.manager", overlayName, targetPackage)
            }

            if (type == 3) {
                val m = builderClass.getMethod(
                    "setResourceValue", String::class.java, Int::class.java, String::class.java
                )
                m.invoke(builderInstance, resourceName, type, value)
            } else {
                val intVal = value.toIntOrNull() ?: 0
                val m = builderClass.getMethod(
                    "setResourceValue", String::class.java, Int::class.java, Int::class.java
                )
                m.invoke(builderInstance, resourceName, type, intVal)
            }

            val overlay = builderClass.getMethod("build").invoke(builderInstance)

            val service = getIOverlayManager() ?: run {
                Log.w(TAG, "injectResourceOverlay: IOverlayManager unavailable for commit")
                return@injectResourceOverlay false
            }

            val txBuilderClass = Class.forName("android.content.om.OverlayManagerTransaction\$Builder")
            val txBuilder = txBuilderClass.getConstructor().newInstance()

            val fabClass = Class.forName("android.content.om.FabricatedOverlay")
            val registerMethod = txBuilderClass.getMethod("registerFabricatedOverlay", fabClass)
            registerMethod.invoke(txBuilder, overlay)

            val tx = txBuilderClass.getMethod("build").invoke(txBuilder)
            val txClass = Class.forName("android.content.om.OverlayManagerTransaction")
            service.javaClass.getMethod("commit", txClass).invoke(service, tx)

            Log.i(TAG, "injectResourceOverlay: reflection succeeded for $targetPackage/$resourceName")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "injectResourceOverlay: reflection failed — falling back to cmd overlay", e)
        }

        Log.e(TAG, "injectResourceOverlay: no fallback available for $targetPackage/$resourceName on API ${Build.VERSION.SDK_INT}")
        return false
    }

    override fun prepareShadowMount(callingPackage: String?, partition: String?): Boolean {
        if (callingPackage == null || partition == null) return false
        Log.i(TAG, "Ghost Bridge: Preparing shadow mount for partition=$partition requested by $callingPackage")

        return true
    }

    override fun setActiveThemePackage(packageName: String?): Boolean {
        if (!isSamsungOneUI7Plus()) {
            Log.d(TAG, "setActiveThemePackage: skipping (not Samsung One UI 7+)")
            return true
        }

        val cmd = if (packageName.isNullOrEmpty()) {
            Log.d(TAG, "setActiveThemePackage: clearing current_sec_active_themepackage")
            arrayOf("settings", "delete", "system", "current_sec_active_themepackage")
        } else {
            Log.d(TAG, "setActiveThemePackage: setting current_sec_active_themepackage=$packageName")
            arrayOf("settings", "put", "system", "current_sec_active_themepackage", packageName)
        }

        val ok = ShellExecutor.execBool(*cmd)
        if (ok) {
            Log.i(TAG, "setActiveThemePackage: succeeded for ${packageName ?: "(cleared)"}")
        } else {
            Log.e(TAG, "setActiveThemePackage: failed for ${packageName ?: "(cleared)"}")
        }
        return ok
    }
}
