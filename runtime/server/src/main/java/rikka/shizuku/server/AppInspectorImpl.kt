package rikka.shizuku.server

import android.content.pm.PackageManager
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.ServiceManager
import android.util.Log
import af.shizuku.server.IAppInspector
import af.shizuku.common.compat.Android17Compat
import af.shizuku.common.util.UserHandleCompat
import rikka.hidden.compat.ActivityManagerApis
import rikka.shizuku.server.api.IContentProviderUtils
import rikka.shizuku.server.util.InputValidationUtils
import rikka.shizuku.server.util.ShellExecutor
import java.io.File
import java.nio.file.Files

class AppInspectorImpl(private val allowed: java.util.function.BooleanSupplier) : IAppInspector.Stub() {

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "AppInspector")
        return super.onTransact(code, data, reply, flags)
    }

    companion object {
        private const val TAG = "AppInspector"

        private fun activityManagerService(): Any? = try {
            val binder = ServiceManager.getService("activity") ?: return null
            Class.forName("android.app.IActivityManager\$Stub")
                .getDeclaredMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
        } catch (_: Exception) { null }

        private fun callingUserId() = UserHandleCompat.getUserId(Binder.getCallingUid())
    }

    private fun pipeProcess(vararg args: String): ParcelFileDescriptor? = try {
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

    override fun backupViaSystemAgent(packageName: String?): ParcelFileDescriptor? {
        if (packageName.isNullOrBlank()) return null
        if (!InputValidationUtils.isValidPackageName(packageName)) return null

        return pipeProcess("bu", "backup", "-noapk", packageName)
    }

    override fun dumpHeap(pid: Int, destPath: String?): Boolean {
        if (pid <= 0 || destPath.isNullOrBlank()) return false
        if (!InputValidationUtils.isSafePath(destPath)) return false

        try {
            val am = activityManagerService() ?: error("no activity service")
            val destFile = File(destPath)
            destFile.parentFile?.mkdirs()
            val pfd = ParcelFileDescriptor.open(
                destFile,
                ParcelFileDescriptor.MODE_WRITE_ONLY or
                ParcelFileDescriptor.MODE_CREATE or
                ParcelFileDescriptor.MODE_TRUNCATE
            )
            pfd.use {
                val invoked = am.javaClass.methods.filter { it.name == "dumpHeap" }.any { m ->
                    runCatching {

                        when (m.parameterTypes.size) {
                            6 -> { m.invoke(am, pid.toString(), -1, true, destPath, pfd, null); true }
                            8 -> { m.invoke(am, pid.toString(), -1, true, false, false, destPath, pfd, null); true }
                            else -> false
                        }
                    }.getOrDefault(false)
                }
                if (invoked) return destFile.exists() && destFile.length() > 0
            }
        } catch (e: Exception) {
            Log.w(TAG, "dumpHeap IPC failed for pid=$pid, falling back to exec", e)
        }

        return ShellExecutor.execBool("am", "dumpheap", pid.toString(), destPath)
    }

    override fun readLogcat(packageName: String?, maxLines: Int): String {
        val lines = maxLines.coerceIn(1, 10_000)
        return try {
            if (packageName.isNullOrBlank()) {

                ShellExecutor.exec("logcat", "-d", "-t", lines.toString())
            } else {

                val psOutput = ShellExecutor.exec("ps", "-A", "-o", "PID,NAME")
                val pids = psOutput.lines()
                    .drop(1)
                    .filter { it.contains(packageName) }
                    .mapNotNull { it.trim().split("\\s+".toRegex()).firstOrNull()?.toIntOrNull() }

                if (pids.isEmpty()) {

                    ShellExecutor.exec("logcat", "-d", "-t", lines.toString())
                        .lines()
                        .filter { it.contains(packageName) }
                        .takeLast(lines)
                        .joinToString("\n")
                } else {
                    val pidArgs = pids.flatMap { listOf("--pid=$it") }
                    val cmd = (listOf("logcat", "-d", "-t", lines.toString()) + pidArgs).toTypedArray()
                    ShellExecutor.exec(*cmd)
                }
            }
        } catch (_: Exception) { "" }
    }

    override fun getOpenFiles(pid: Int): List<String> {
        if (pid <= 0) return emptyList()

        val fdDir = File("/proc/$pid/fd")
        if (!fdDir.exists() || !fdDir.canRead()) return emptyList()
        return try {
            fdDir.listFiles()?.mapNotNull { fd ->
                try {
                    Files.readSymbolicLink(fd.toPath()).toString()
                        .takeIf { it.isNotBlank() && !it.startsWith("socket:") && !it.startsWith("anon_inode:") }
                } catch (_: Exception) { null }
            } ?: emptyList()
        } catch (_: Exception) { emptyList() }
    }

    override fun getExportedProviders(packageName: String?): List<String> {
        if (packageName.isNullOrBlank()) return emptyList()
        if (!InputValidationUtils.isValidPackageName(packageName)) return emptyList()

        try {
            val pi = Android17Compat.getPackageInfo(
                packageName, PackageManager.GET_PROVIDERS.toLong(), callingUserId()
            )
            if (pi != null) {
                val authorities = mutableListOf<String>()
                pi.providers?.forEach { provider ->
                    if (provider.exported) {

                        provider.authority?.split(";")?.forEach { auth ->
                            val trimmed = auth.trim()
                            if (trimmed.isNotEmpty()) authorities.add(trimmed)
                        }
                    }
                }
                return authorities.distinct()
            }
        } catch (e: Exception) {
            Log.w(TAG, "getExportedProviders IPC failed for $packageName, falling back", e)
        }

        val output = ShellExecutor.exec("pm", "dump", packageName)
        val authorities = mutableListOf<String>()
        var pendingExported = false
        for (line in output.lines()) {
            val t = line.trim()
            when {
                t.startsWith("ContentProviderRecord") -> pendingExported = false
                t == "exported=true" -> pendingExported = true
                pendingExported && t.startsWith("authority=") -> {
                    val auth = t.removePrefix("authority=").trim()
                    if (auth.isNotEmpty()) authorities.add(auth)
                    pendingExported = false
                }
            }
        }
        return authorities.distinct()
    }

    override fun callContentProvider(uri: String?, method: String?, arg: String?): Bundle {
        val result = Bundle()
        if (uri.isNullOrBlank() || !uri.startsWith("content://")) return result

        if (!method.isNullOrBlank()) {
            try {
                val authority = uri.removePrefix("content://").substringBefore("/").substringBefore("?")
                val provider = ActivityManagerApis.getContentProviderExternal(
                    authority, callingUserId(), null, "com.android.shell"
                )
                if (provider != null) {
                    return IContentProviderUtils.callCompat(
                        provider, "com.android.shell", authority, method, arg, null
                    ) ?: result
                }
            } catch (e: Exception) {
                Log.w(TAG, "callContentProvider IPC failed, falling back to exec", e)
            }
        }

        val cmd = mutableListOf("content", "call", "--uri", uri)
        if (!method.isNullOrBlank()) { cmd += listOf("--method", method) }
        if (!arg.isNullOrBlank()) { cmd += listOf("--arg", arg) }
        val output = ShellExecutor.exec(*cmd.toTypedArray())
        result.putString("raw", output)
        val inner = output.removePrefix("Bundle[{").removeSuffix("}]")
        for (pair in inner.split(", ")) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                result.putString(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim())
            }
        }
        return result
    }

    override fun queryContentProvider(uri: String?, projection: String?): List<Bundle> {
        if (uri.isNullOrBlank() || !uri.startsWith("content://")) return emptyList()
        val cmd = mutableListOf("content", "query", "--uri", uri)
        if (!projection.isNullOrBlank()) { cmd += listOf("--projection", projection) }
        val output = ShellExecutor.exec(*cmd.toTypedArray())

        return output.lines()
            .filter { it.trimStart().startsWith("Row:") }
            .map { row ->
                val bundle = Bundle()
                val content = row.substringAfter("Row:").trimStart().substringAfter(" ")
                for (pair in content.split(", ")) {
                    val eq = pair.indexOf('=')
                    if (eq > 0) {
                        bundle.putString(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim())
                    }
                }
                bundle
            }
    }

    override fun getDumpsys(serviceName: String?): String {
        if (serviceName.isNullOrBlank()) return ""

        if (!serviceName.matches(Regex("[a-zA-Z0-9_.\\-]+"))) return ""
        return ShellExecutor.exec("dumpsys", serviceName)
    }

    override fun readProcFile(pid: Int, filename: String?): String {
        if (pid <= 0 || filename.isNullOrBlank()) return ""

        val allowed = setOf(
            "maps", "status", "cmdline", "comm", "oom_score", "oom_adj",
            "smaps_rollup", "net/tcp", "net/tcp6", "net/unix", "net/udp6"
        )
        if (filename !in allowed) return ""
        return try {
            File("/proc/$pid/$filename").readText()
        } catch (_: Exception) { "" }
    }

    override fun getRunningAppPids(): Bundle {
        val bundle = Bundle()

        try {
            val am = activityManagerService() ?: error("no activity service")
            val method = am.javaClass.methods.firstOrNull { it.name == "getRunningAppProcesses" }
                ?: error("getRunningAppProcesses not found")
            @Suppress("UNCHECKED_CAST")
            val procs = method.invoke(am) as? List<*>
            if (!procs.isNullOrEmpty()) {
                procs.forEach { p ->
                    if (p == null) return@forEach
                    try {
                        val name = p.javaClass.getField("processName").get(p) as? String ?: return@forEach
                        val pid = p.javaClass.getField("pid").get(p) as? Int ?: return@forEach
                        if (name.contains('.') && !name.startsWith('/')) bundle.putInt(name, pid)
                    } catch (_: Exception) {}
                }
                return bundle
            }
        } catch (e: Exception) {
            Log.w(TAG, "getRunningAppPids IPC failed, falling back to exec", e)
        }

        try {
            val output = ShellExecutor.exec("ps", "-A", "-o", "PID,NAME")
            for (line in output.lines().drop(1)) {
                val parts = line.trim().split("\\s+".toRegex(), 2)
                val pid = parts.getOrNull(0)?.toIntOrNull() ?: continue
                val name = parts.getOrNull(1) ?: continue
                if (name.contains('.') && !name.startsWith('/')) bundle.putInt(name, pid)
            }
        } catch (_: Exception) {}
        return bundle
    }
}
