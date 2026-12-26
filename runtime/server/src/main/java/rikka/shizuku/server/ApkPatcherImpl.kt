package rikka.shizuku.server

import android.os.Binder
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.ServiceManager
import android.util.Log
import af.shizuku.server.IApkPatcher
import af.shizuku.common.compat.Android17Compat
import af.shizuku.common.util.UserHandleCompat
import rikka.shizuku.server.util.InputValidationUtils
import rikka.shizuku.server.util.PermissionSnapshot
import rikka.shizuku.server.util.ShellExecutor
import rikka.shizuku.server.util.VettedArchive
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ApkPatcherImpl private constructor(
    private val tmpDir: File,
    private val allowed: java.util.function.BooleanSupplier,
    private val unrestricted: java.util.function.BooleanSupplier,
) : IApkPatcher.Stub() {
    constructor(
        allowed: java.util.function.BooleanSupplier,
        unrestricted: java.util.function.BooleanSupplier,
    ) : this(File(TMP_DIR), allowed, unrestricted)

    internal constructor(
        allowed: java.util.function.BooleanSupplier,
        unrestricted: java.util.function.BooleanSupplier,
        tmpDir: File,
    ) : this(tmpDir, allowed, unrestricted)

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "ApkPatcher")
        return super.onTransact(code, data, reply, flags)
    }

    companion object {
        private const val TMP_DIR = "/data/local/tmp/splus_td"
        private const val TAG = "ApkPatcher"
        private val PERMISSION_NAME_REGEX = Regex("^[A-Za-z0-9._]+$")
    }

    private val sessions = ConcurrentHashMap<String, List<String>>()

    private val grantedBefore = ConcurrentHashMap<String, List<String>>()

    private val pendingRegrantOnly: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val preparing: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val sweepLock = Any()

    init {

        Thread({ runCatching { sweepStaleTempFiles() } }, "ApkPatcherSweep").start()
    }

    private fun isRestoredInstall(packageName: String): Boolean =
        try {
            val ai = Android17Compat.getApplicationInfo(packageName, 0L, 0)
            ai != null && (ai.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0
        } catch (e: Exception) {
            false
        }

    private fun grantsFile(packageName: String): File = File(tmpDir, "${packageName}_perms.txt")

    private fun saveGrants(packageName: String, grants: List<String>) {
        grantedBefore[packageName] = grants
        runCatching {
            tmpDir.mkdirs()
            grantsFile(packageName).writeText(grants.joinToString("\n"))
        }.onFailure { e ->
            Log.w(TAG, "could not persist permission snapshot for $packageName", e)
        }
    }

    private fun loadSavedGrants(packageName: String): List<String>? {
        grantedBefore[packageName]?.let { return it }
        val file = grantsFile(packageName)
        if (!file.isFile) return null
        return runCatching {
            val perms = file.readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && PERMISSION_NAME_REGEX.matches(it) }
            grantedBefore[packageName] = perms
            perms
        }.onFailure { e ->
            Log.w(TAG, "could not read persisted permission snapshot for $packageName", e)
        }.getOrNull()
    }

    private fun clearSavedGrants(packageName: String) {
        grantedBefore.remove(packageName)
        runCatching { grantsFile(packageName).delete() }
    }

    private fun savedOriginals(packageName: String): List<String> =
        tmpDir
            .listFiles()
            ?.filter { it.name.startsWith("${packageName}_orig_") }

            ?.sortedBy { if (it.name.endsWith("_orig_base.apk")) 0 else 1 }
            ?.map { it.absolutePath }
            .orEmpty()

    private fun sessionPaths(packageName: String): List<String>? {
        sessions[packageName]?.let { return it }
        val saved = savedOriginals(packageName)
        if (saved.isEmpty() || isRestoredInstall(packageName)) return null
        sessions[packageName] = saved
        return saved
    }

    private fun sweepStaleTempFiles() = synchronized(sweepLock) {
        val tracked = sessions.values.flatten().toSet()
        tmpDir.listFiles()?.forEach { f ->
            if (f.absolutePath in tracked) return@forEach
            if (preparing.any { f.name.startsWith("${it}_") }) return@forEach
            when {

                f.name.contains("_dbg_") -> f.delete()
                f.name.contains("_orig_") -> {
                    val pkg = f.name.substringBefore("_orig_")
                    if (isRestoredInstall(pkg)) f.delete()
                }
                f.name.endsWith("_perms.txt") -> {
                    val pkg = f.name.substringBefore("_perms.txt")
                    if (!sessions.containsKey(pkg) && !grantedBefore.containsKey(pkg) && isRestoredInstall(pkg)) f.delete()
                }
            }
        }
    }

    private fun pipe(vararg args: String): ParcelFileDescriptor? = try {
        val (readSide, writeSide) = ParcelFileDescriptor.createPipe()
        Thread {
            try {

                val proc = ProcessBuilder(*args).redirectError(ProcessBuilder.Redirect.to(java.io.File("/dev/null"))).start()
                try {
                    proc.inputStream.use { src ->
                        ParcelFileDescriptor.AutoCloseOutputStream(writeSide).use { dst ->
                            src.copyTo(dst)
                        }
                    }
                    proc.waitFor()
                } finally {
                    proc.destroy()
                }
            } catch (_: Exception) {
                try { writeSide.close() } catch (_: Exception) {}
            }
        }.also { it.isDaemon = true }.start()
        readSide
    } catch (_: Exception) { null }

    private fun callingUserId() = UserHandleCompat.getUserId(Binder.getCallingUid())

    private fun packageManagerService(): Any? = try {
        val binder = ServiceManager.getService("package") ?: return null
        Class.forName("android.content.pm.IPackageManager\$Stub")
            .getDeclaredMethod("asInterface", IBinder::class.java).invoke(null, binder)
    } catch (_: Exception) { null }

    private fun uninstallKeepData(packageName: String, userId: Int): Boolean {
        if (BootCriticalPackages.refuse(TAG, "uninstallKeepData", packageName, userId)) return false
        try {
            val pm = packageManagerService() ?: error("no package service")
            val latch = CountDownLatch(1)
            var result = -1

            val observer = object : android.os.Binder() {
                init { attachInterface(null, "android.content.pm.IPackageDeleteObserver") }
                override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                    return when (code) {
                        IBinder.FIRST_CALL_TRANSACTION -> {
                            data.enforceInterface("android.content.pm.IPackageDeleteObserver")
                            data.readString()
                            result = data.readInt()
                            latch.countDown()
                            reply?.writeNoException()
                            true
                        }
                        else -> super.onTransact(code, data, reply, flags)
                    }
                }
            }
            val invoked = pm.javaClass.methods
                .filter { it.name == "deletePackageAsUser" }
                .any { m ->
                    runCatching {
                        val DELETE_KEEP_DATA = 1
                        when (m.parameterTypes.size) {
                            4 -> m.invoke(pm, packageName, observer, userId, DELETE_KEEP_DATA)
                            5 -> m.invoke(pm, packageName, null, observer, userId, DELETE_KEEP_DATA)
                            else -> return@any false
                        }
                        true
                    }.getOrDefault(false)
                }
            if (invoked) {
                latch.await(30, TimeUnit.SECONDS)
                return result == 1
            }
        } catch (e: Exception) {
            Log.w(TAG, "uninstallKeepData IPC failed for $packageName, falling back to exec", e)
        }
        return ShellExecutor.execCode("pm", "uninstall", "--user", userId.toString(), "-k", packageName) == 0
    }

    private fun findAllApks(packageName: String): List<String> {

        try {
            val ai = Android17Compat.getApplicationInfo(packageName, 0L, callingUserId())
            if (ai != null) {
                val paths = mutableListOf<String>()
                ai.sourceDir?.let { if (it.isNotEmpty()) paths.add(it) }
                ai.splitSourceDirs?.forEach { if (it.isNotEmpty()) paths.add(it) }
                if (paths.isNotEmpty()) return paths
            }
        } catch (e: Exception) {
            Log.w(TAG, "findAllApks IPC failed for $packageName, falling back", e)
        }

        val out = ShellExecutor.exec("pm", "path", packageName)
        return out.lines()
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
    }

    private fun reinstall(packageName: String, apkPaths: List<String>, granted: List<String>, userId: Int): Boolean {
        if (!installViaSession(apkPaths, userId)) return false
        val result = PermissionSnapshot.regrant(packageName, userId, granted)
        Log.i(TAG, "reinstalled $packageName for user $userId, re-granted ${result.granted} of ${granted.size} permissions it held")
        if (!result.ok) {
            Log.w(TAG, "failed to re-grant permissions for $packageName (user $userId): ${result.failed}")
            return false
        }
        return true
    }

    private fun installViaSession(apkPaths: List<String>, userId: Int): Boolean {
        if (apkPaths.isEmpty()) return false

        if (installViaSessionIpc(apkPaths, userId)) return true
        Log.w(TAG, "IPC install failed, falling back to exec pm install-create/write/commit")

        val sessionOut = ShellExecutor.exec("pm", "install-create", "--user", userId.toString())
        val sessionId = Regex("\\[(\\d+)]").find(sessionOut)?.groupValues?.get(1)?.toIntOrNull()
            ?: return false

        for (path in apkPaths) {
            val fileName = File(path).name
            val splitName = when {
                fileName.contains("_orig_") -> fileName.substringAfter("_orig_")
                fileName.contains("_dbg_")  -> fileName.substringAfter("_dbg_")
                else                        -> fileName
            }
            if (ShellExecutor.execCode("pm", "install-write", sessionId.toString(), splitName, path) != 0) {
                ShellExecutor.execCode("pm", "install-abandon", sessionId.toString())
                return false
            }
        }
        return ShellExecutor.execCode("pm", "install-commit", sessionId.toString()) == 0
    }

    private fun installViaSessionIpc(apkPaths: List<String>, userId: Int): Boolean {
        return try {
            val pm = packageManagerService() ?: return false
            val installer = pm.javaClass.methods.firstOrNull { it.name == "getPackageInstaller" }
                ?.invoke(pm) ?: return false

            val paramsClass = Class.forName("android.content.pm.PackageInstaller\$SessionParams")
            val params = paramsClass.getConstructor(Int::class.java).newInstance(1)

            val sessionId = installer.javaClass.methods.filter { it.name == "createSession" }
                .firstNotNullOfOrNull { m ->
                    runCatching {
                        when (m.parameterTypes.size) {
                            4 -> m.invoke(installer, params, "com.android.shell", null, userId) as? Int
                            3 -> m.invoke(installer, params, "com.android.shell", userId) as? Int
                            2 -> m.invoke(installer, params, "com.android.shell") as? Int
                            else -> null
                        }?.takeIf { it >= 0 }
                    }.getOrNull()
                } ?: return false

            val session = installer.javaClass.methods.firstOrNull { it.name == "openSession" }
                ?.invoke(installer, sessionId) ?: run {
                installer.javaClass.methods.firstOrNull { it.name == "abandonSession" }?.invoke(installer, sessionId)
                return false
            }

            for (apkPath in apkPaths) {
                val file = File(apkPath)
                val splitName = when {
                    file.name.contains("_orig_") -> file.name.substringAfter("_orig_")
                    file.name.contains("_dbg_")  -> file.name.substringAfter("_dbg_")
                    else                         -> file.name
                }
                val pfd = session.javaClass.methods.filter { it.name == "openWrite" }
                    .firstNotNullOfOrNull { m ->
                        runCatching {
                            when (m.parameterTypes.size) {
                                3 -> m.invoke(session, splitName, 0L, file.length()) as? ParcelFileDescriptor
                                else -> null
                            }
                        }.getOrNull()
                    }
                if (pfd == null) {
                    session.javaClass.methods.firstOrNull { it.name == "abandon" }?.invoke(session)
                    return false
                }
                try {
                    file.inputStream().use { src ->
                        ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { dst -> src.copyTo(dst) }
                    }
                    session.javaClass.methods.firstOrNull { it.name == "fsync" }?.invoke(session, pfd)
                } catch (_: Exception) {
                    session.javaClass.methods.firstOrNull { it.name == "abandon" }?.invoke(session)
                    return false
                }
            }

            val latch = CountDownLatch(1)
            var success = false
            val intentSender = createLocalIntentSender { intent ->
                val status = intent?.getIntExtra("android.content.pm.extra.STATUS", -1) ?: -1
                success = (status == 0)
                latch.countDown()
            } ?: run {
                session.javaClass.methods.firstOrNull { it.name == "abandon" }?.invoke(session)
                return false
            }

            val commitMethods = session.javaClass.methods.filter { it.name == "commit" }
            val committed = commitMethods.any { m ->
                runCatching {
                    when (m.parameterTypes.size) {
                        2 -> m.invoke(session, intentSender, false).let { true }
                        1 -> m.invoke(session, intentSender).let { true }
                        else -> false
                    }
                }.getOrDefault(false)
            }
            if (!committed) {
                session.javaClass.methods.firstOrNull { it.name == "abandon" }?.invoke(session)
                return false
            }

            latch.await(60, TimeUnit.SECONDS)
            if (!success) session.javaClass.methods.firstOrNull { it.name == "abandon" }?.invoke(session)
            success
        } catch (e: Exception) {
            Log.w(TAG, "installViaSessionIpc failed", e)
            false
        }
    }

    private fun createLocalIntentSender(callback: (android.content.Intent?) -> Unit): android.content.IntentSender? {
        return try {
            val iIntentSenderDescriptor = "android.content.IIntentSender"
            val rawBinder = object : android.os.Binder() {
                init { attachInterface(null, iIntentSenderDescriptor) }
                override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                    if (code == android.os.IBinder.FIRST_CALL_TRANSACTION) {
                        data.enforceInterface(iIntentSenderDescriptor)
                        data.readInt()
                        val hasIntent = data.readInt() != 0
                        val intent = if (hasIntent) android.content.Intent.CREATOR.createFromParcel(data) else null
                        callback(intent)
                        reply?.writeNoException()
                        return true
                    }
                    return super.onTransact(code, data, reply, flags)
                }
            }
            val iIntentSenderStub = Class.forName("android.content.IIntentSender\$Stub")
            val asInterface = iIntentSenderStub.getMethod("asInterface", android.os.IBinder::class.java)
            val iSender = asInterface.invoke(null, rawBinder)
            val ctor = android.content.IntentSender::class.java
                .getDeclaredConstructor(Class.forName("android.content.IIntentSender"))
            ctor.isAccessible = true
            ctor.newInstance(iSender)
        } catch (e: Exception) {
            Log.w(TAG, "createLocalIntentSender failed", e)
            null
        }
    }

    private fun dataAccessAllowed(): Boolean {
        if (unrestricted.asBoolean) return true
        Log.w(TAG, "temp-debug data access refused: developer option off")
        return false
    }

    override fun prepareTempDebug(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        if (!dataAccessAllowed()) return false
        if (!InputValidationUtils.isValidPackageName(packageName)) return false
        if (sessionPaths(packageName) != null) return true
        if (!synchronized(sweepLock) { preparing.add(packageName) }) return false
        try {
            return prepareTempDebugLocked(packageName)
        } finally {
            preparing.remove(packageName)
        }
    }

    private fun prepareTempDebugLocked(packageName: String): Boolean {
        val apkPaths = findAllApks(packageName)
        if (apkPaths.isEmpty()) return false

        tmpDir.mkdirs()

        val origPaths = mutableListOf<String>()
        for (path in apkPaths) {
            val fileName = File(path).name
            val dest = File(tmpDir, "${packageName}_orig_$fileName").absolutePath
            try {
                File(path).copyTo(File(dest), overwrite = true)
            } catch (e: Exception) {
                Log.w(TAG, "copyTo failed for $path, falling back to exec cp", e)
                if (ShellExecutor.execCode("cp", path, dest) != 0) {
                    origPaths.forEach { File(it).delete() }
                    return false
                }
            }
            origPaths.add(dest)
        }

        val patchedPaths = mutableListOf<String>()
        try {
            for (origPath in origPaths) {
                val origBytes = File(origPath).readBytes()
                val fileName = File(origPath).name
                val isBase = fileName.endsWith("_orig_base.apk") || !fileName.contains("split_")
                val toSign = if (isBase) ApkBinaryXmlPatcher.patch(origBytes) else origBytes
                val signed = ApkSigner.sign(toSign)
                val patchedPath = File(tmpDir, "${packageName}_dbg_${fileName.substringAfter("_orig_")}").absolutePath
                File(patchedPath).writeBytes(signed)
                patchedPaths.add(patchedPath)
            }
        } catch (e: Exception) {
            Log.w(TAG, "patching or signing failed for $packageName", e)
            origPaths.forEach { File(it).delete() }
            patchedPaths.forEach { File(it).delete() }
            return false
        }

        val userId = callingUserId()
        val granted = PermissionSnapshot.capture(packageName, userId)
        if (granted == null) {
            Log.w(TAG, "refusing prepareTempDebug for $packageName (user $userId): could not capture granted permissions")
            origPaths.forEach { File(it).delete() }
            patchedPaths.forEach { File(it).delete() }
            return false
        }
        saveGrants(packageName, granted)

        if (!uninstallKeepData(packageName, userId)) {
            origPaths.forEach { File(it).delete() }
            patchedPaths.forEach { File(it).delete() }
            clearSavedGrants(packageName)
            return false
        }

        val installed = reinstall(packageName, patchedPaths, granted, userId)
        patchedPaths.forEach { File(it).delete() }

        if (!installed) {

            val stillInstalled = runCatching { Android17Compat.getApplicationInfo(packageName, 0L, userId) != null }.getOrDefault(false)
            val recovered = (!stillInstalled || uninstallKeepData(packageName, userId)) && reinstall(packageName, origPaths, granted, userId)
            if (recovered) {
                clearSavedGrants(packageName)
                origPaths.forEach { File(it).delete() }
            }
            return false
        }

        sessions[packageName] = origPaths
        return true
    }

    override fun streamDataDir(packageName: String?): ParcelFileDescriptor? {
        if (packageName.isNullOrBlank()) return null
        if (!dataAccessAllowed()) return null
        if (!InputValidationUtils.isValidPackageName(packageName)) return null
        if (sessionPaths(packageName) == null) return null
        return pipe("run-as", packageName, "tar", "-czf", "-", "-C", "/data/data/$packageName", ".")
    }

    override fun restoreDataDir(packageName: String?, tarStream: ParcelFileDescriptor?): Boolean {
        if (packageName.isNullOrBlank() || tarStream == null) return false
        if (!dataAccessAllowed()) return false
        if (!InputValidationUtils.isValidPackageName(packageName)) return false
        if (sessionPaths(packageName) == null) return false

        return VettedArchive.extract(tarStream, "/data/data/$packageName", packageName, TAG)
    }

    override fun restoreOriginal(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        if (!InputValidationUtils.isValidPackageName(packageName)) return false
        val origPaths = sessionPaths(packageName) ?: return false

        val userId = callingUserId()
        if (packageName in pendingRegrantOnly) {
            val saved = loadSavedGrants(packageName)
            if (saved == null) {
                Log.w(TAG, "restoreOriginal retry for $packageName (user $userId): missing saved permission snapshot")
                return false
            }
            val result = PermissionSnapshot.regrant(packageName, userId, saved)
            Log.i(TAG, "retried re-grant for $packageName (user $userId): ${result.granted} of ${saved.size}")
            if (!result.ok) {
                Log.w(TAG, "failed to re-grant permissions for $packageName (user $userId): ${result.failed}")
                return false
            }
            pendingRegrantOnly.remove(packageName)
            sessions.remove(packageName)
            clearSavedGrants(packageName)
            origPaths.forEach { File(it).delete() }
            return true
        }

        val installed = runCatching { Android17Compat.getApplicationInfo(packageName, 0L, userId) != null }.getOrDefault(true)

        val granted = if (installed) {
            val resolved = PermissionSnapshot.capture(packageName, userId) ?: loadSavedGrants(packageName)
            if (resolved == null) {
                Log.w(TAG, "refusing restoreOriginal for $packageName (user $userId): could not capture permissions and no saved snapshot exists")
                return false
            }

            saveGrants(packageName, resolved)
            resolved
        } else {
            loadSavedGrants(packageName) ?: run {
                Log.w(TAG, "restoreOriginal for uninstalled $packageName (user $userId): no saved permission snapshot; reinstalling without re-grants")
                emptyList()
            }
        }
        val installedOk = (!installed || uninstallKeepData(packageName, userId)) && installViaSession(origPaths, userId)

        if (!installedOk) {
            return false
        }
        val result = PermissionSnapshot.regrant(packageName, userId, granted)
        Log.i(TAG, "reinstalled $packageName for user $userId, re-granted ${result.granted} of ${granted.size} permissions it held")
        if (!result.ok) {
            Log.w(TAG, "failed to re-grant permissions for $packageName (user $userId): ${result.failed}")
            pendingRegrantOnly.add(packageName)
            return false
        }
        sessions.remove(packageName)
        clearSavedGrants(packageName)
        origPaths.forEach { File(it).delete() }
        return true
    }

    override fun streamOriginalApk(packageName: String?): ParcelFileDescriptor? {
        if (packageName.isNullOrBlank()) return null

        if (!InputValidationUtils.isValidPackageName(packageName)) return null
        val saved = sessionPaths(packageName) ?: return null
        val origPath = saved.firstOrNull { it.endsWith("_orig_base.apk") } ?: saved.firstOrNull() ?: return null

        return try {
            ParcelFileDescriptor.open(File(origPath), ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: Exception) {
            Log.w(TAG, "streamOriginalApk direct open failed, falling back to cat", e)
            pipe("cat", origPath)
        }
    }

    override fun isTempDebugging(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        if (!InputValidationUtils.isValidPackageName(packageName)) return false
        return sessionPaths(packageName) != null
    }

    override fun cleanupAllTempDebug() {

        val fromDisk =
            tmpDir.listFiles()?.mapNotNull { f ->
                f.name.substringBefore("_orig_", "").takeIf { it.isNotEmpty() }
            }.orEmpty()
        for (pkg in (sessions.keys + fromDisk).toSet()) {
            restoreOriginal(pkg)
        }

        sweepStaleTempFiles()
    }
}
