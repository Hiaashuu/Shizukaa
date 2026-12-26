package rikka.shizuku.server.util

import android.util.Log
import af.shizuku.common.compat.Android17Compat

object PermissionSnapshot {
    private const val TAG = "PermissionSnapshot"

    private const val GET_PERMISSIONS = 4096L
    private const val REQUESTED_PERMISSION_GRANTED = 2

    data class RegrantResult(
        val granted: Int,
        val failed: List<String>,
    ) {
        val ok: Boolean get() = failed.isEmpty()
    }

    fun grantedOf(requested: Array<String>?, flags: IntArray?): List<String> {
        if (requested == null || flags == null) return emptyList()
        return requested.filterIndexed { i, _ -> flags.getOrElse(i) { 0 } and REQUESTED_PERMISSION_GRANTED != 0 }
    }

    fun grantedOfOrNull(requested: Array<String>?, flags: IntArray?): List<String>? {
        if (requested == null || requested.isEmpty()) return emptyList()
        if (flags == null || flags.size < requested.size) return null
        return requested.filterIndexed { i, _ -> flags[i] and REQUESTED_PERMISSION_GRANTED != 0 }
    }

    fun capture(packageName: String, userId: Int): List<String>? = try {
        val info = Android17Compat.getPackageInfo(packageName, GET_PERMISSIONS, userId)
        if (info == null) {
            Log.w(TAG, "could not read PackageInfo for $packageName (user $userId)")
            null
        } else {
            val granted = grantedOfOrNull(info.requestedPermissions, info.requestedPermissionsFlags)
            if (granted == null) {
                Log.w(TAG, "incomplete permission flags for $packageName (user $userId)")
            }
            granted
        }
    } catch (e: Throwable) {
        Log.w(TAG, "could not read the granted permissions of $packageName (user $userId)", e)
        null
    }

    fun regrant(packageName: String, userId: Int, permissions: List<String>): RegrantResult {
        var count = 0
        val failed = mutableListOf<String>()
        var postInfoLoaded = false
        var postRequested: Set<String>? = null
        var postGranted: Set<String>? = null

        fun loadPostInfo() {
            if (postInfoLoaded) return
            postInfoLoaded = true
            val info = try {
                Android17Compat.getPackageInfo(packageName, GET_PERMISSIONS, userId)
            } catch (e: Throwable) {
                Log.w(TAG, "could not verify post-install permissions of $packageName (user $userId)", e)
                null
            }
            if (info != null) {
                val req = info.requestedPermissions
                val grantedNow = grantedOfOrNull(req, info.requestedPermissionsFlags)
                if (grantedNow != null) {
                    postRequested = req?.toSet().orEmpty()
                    postGranted = grantedNow.toSet()
                }
            }
        }

        for (permission in permissions) {
            try {
                Android17Compat.grantRuntimePermission(packageName, permission, userId)
                count++
            } catch (e: Throwable) {
                loadPostInfo()
                if (postGranted?.contains(permission) == true) {

                    continue
                }
                if (postRequested != null && !postRequested!!.contains(permission)) {

                    continue
                }
                if (ShellExecutor.execCode("pm", "grant", "--user", userId.toString(), packageName, permission) == 0) {
                    count++
                } else {
                    Log.w(TAG, "failed to re-grant $permission to $packageName (user $userId)", e)
                    failed.add(permission)
                }
            }
        }
        return RegrantResult(count, failed)
    }
}
