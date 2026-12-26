package af.shizuku.manager

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.ServiceManager
import com.rosan.dhizuku.IDhizuku

class DhizukuProvider : ContentProvider() {
    private inner class DhizukuV1Binder : IDhizuku.Stub() {
        override fun getVersion(): Int = 1

        override fun getBinder(): IBinder? {

            if (!ShizukuSettings.isDhizukuModeEnabled()) return null

            val callingUid = Binder.getCallingUid()
            val myUid = android.os.Process.myUid()
            if (callingUid != myUid) {
                val pkgName = context?.packageManager?.getPackagesForUid(callingUid)?.firstOrNull() ?: ""
                if (!af.shizuku.manager.authorization.DhizukuGrants
                        .isGranted(pkgName, callingUid)
                ) {
                    return null
                }
            }

            return try {
                ServiceManager.getService(Context.DEVICE_POLICY_SERVICE)
            } catch (_: Exception) {
                null
            }
        }

        override fun isPermissionGranted(): Boolean {
            if (!ShizukuSettings.isDhizukuModeEnabled()) return false
            val callingUid = Binder.getCallingUid()
            if (callingUid == android.os.Process.myUid()) return true
            val pkgName = context?.packageManager?.getPackagesForUid(callingUid)?.firstOrNull() ?: ""
            return af.shizuku.manager.authorization.DhizukuGrants
                .isGranted(pkgName, callingUid)
        }

        override fun transact(
            code: Int,
            data: Bundle?,
        ): Bundle {
            val reply = Bundle()
            val adminComponent =
                android.content.ComponentName(
                    context?.packageName ?: "af.shizuku.plus",
                    af.shizuku.manager.admin.DhizukuAdminReceiver::class.java.name,
                )
            reply.putParcelable("component", adminComponent)
            reply.putParcelable("admin", adminComponent)
            reply.putParcelable("owner", adminComponent)
            return reply
        }
    }

    private inner class DhizukuV2Binder : Binder() {
        override fun getInterfaceDescriptor(): String = "com.rosan.dhizuku.aidl.IDhizuku"

        private fun isCallerAuthorized(): Boolean {
            val callingUid = Binder.getCallingUid()
            if (callingUid == android.os.Process.myUid()) return true
            val pkgName = context?.packageManager?.getPackagesForUid(callingUid)?.firstOrNull() ?: ""
            return af.shizuku.manager.authorization.DhizukuGrants
                .isGranted(pkgName, callingUid)
        }

        private fun isRelayTargetAllowed(target: android.os.IBinder): Boolean {

            if (target is Binder) return false
            val descriptor =
                try {
                    target.interfaceDescriptor
                } catch (_: Exception) {
                    return false
                } ?: return true
            return OWN_DESCRIPTOR_PREFIXES.none { descriptor.startsWith(it) }
        }

        private fun enforceAnyInterface(
            data: android.os.Parcel,
            vararg descriptors: String,
        ): Boolean {
            for (descriptor in descriptors) {
                data.setDataPosition(0)
                try {
                    data.enforceInterface(descriptor)
                    return true
                } catch (_: SecurityException) {
                }
            }
            return false
        }

        override fun onTransact(
            code: Int,
            data: android.os.Parcel,
            reply: android.os.Parcel?,
            flags: Int,
        ): Boolean {
            if (!ShizukuSettings.isDhizukuModeEnabled()) return false

            if (code == FIRST_CALL_TRANSACTION + 10) {

                if (!isCallerAuthorized()) return false

                if (!enforceAnyInterface(data, "com.rosan.dhizuku.server", "com.rosan.dhizuku.aidl.IDhizuku")) {
                    return false
                }
                val targetBinder = data.readStrongBinder() ?: return false

                if (!isRelayTargetAllowed(targetBinder)) {
                    timber.log.Timber.w("Dhizuku relay to a Shizukaa binder refused")
                    return false
                }
                val targetCode = data.readInt()
                val targetFlags = data.readInt()
                val targetData = android.os.Parcel.obtain()
                return try {
                    targetData.appendFrom(data, data.dataPosition(), data.dataAvail())
                    val identity = Binder.clearCallingIdentity()
                    try {
                        targetBinder.transact(targetCode, targetData, reply, targetFlags)
                    } finally {
                        Binder.restoreCallingIdentity(identity)
                    }
                } finally {
                    targetData.recycle()
                }
            }

            if (code >= FIRST_CALL_TRANSACTION + 0 && code <= FIRST_CALL_TRANSACTION + 4) {
                var isV2 = true
                try {
                    data.enforceInterface("com.rosan.dhizuku.aidl.IDhizuku")
                } catch (_: SecurityException) {
                    data.setDataPosition(0)
                    try {
                        data.enforceInterface("com.rosan.dhizuku.IDhizuku")
                        isV2 = false
                    } catch (_: SecurityException) {
                    }
                }
                when (code) {
                    FIRST_CALL_TRANSACTION + 0 -> {
                        reply?.writeNoException()
                        reply?.writeInt(if (isV2) 5 else 1)
                        return true
                    }
                    FIRST_CALL_TRANSACTION + 1 -> {
                        reply?.writeNoException()
                        if (isV2) {
                            reply?.writeString("5.0")
                        } else {
                            val binder =
                                if (isCallerAuthorized()) {
                                    try {
                                        ServiceManager.getService(Context.DEVICE_POLICY_SERVICE)
                                    } catch (_: Exception) {
                                        null
                                    }
                                } else {
                                    null
                                }
                            reply?.writeStrongBinder(binder)
                        }
                        return true
                    }
                    FIRST_CALL_TRANSACTION + 2 -> {
                        reply?.writeNoException()
                        reply?.writeInt(if (isCallerAuthorized()) 1 else 0)
                        return true
                    }
                    FIRST_CALL_TRANSACTION + 3 -> {
                        reply?.writeNoException()
                        val adminComponent =
                            android.content.ComponentName(
                                context?.packageName ?: "af.shizuku.plus",
                                af.shizuku.manager.admin.DhizukuAdminReceiver::class.java.name,
                            )
                        val bundle = Bundle()
                        bundle.putParcelable("component", adminComponent)
                        bundle.putParcelable("admin", adminComponent)
                        bundle.putParcelable("owner", adminComponent)
                        reply?.writeBundle(bundle)
                        return true
                    }
                    FIRST_CALL_TRANSACTION + 4 -> {
                        reply?.writeNoException()
                        val adminComponent =
                            android.content.ComponentName(
                                context?.packageName ?: "af.shizuku.plus",
                                af.shizuku.manager.admin.DhizukuAdminReceiver::class.java.name,
                            )
                        if (reply != null) {
                            reply.writeInt(1)
                            adminComponent.writeToParcel(reply, 0)
                        }
                        return true
                    }
                }
            }

            if (code == FIRST_CALL_TRANSACTION + 15 || code == FIRST_CALL_TRANSACTION + 16) {
                try {
                    data.enforceInterface("com.rosan.dhizuku.aidl.IDhizuku")
                } catch (_: SecurityException) {
                    return false
                }
                val packageName = data.readString()
                val callingUid = Binder.getCallingUid()
                val callerPackages = context?.packageManager?.getPackagesForUid(callingUid).orEmpty()
                if (!isCallerAuthorized() ||
                    packageName == null ||
                    (callingUid != android.os.Process.myUid() && packageName !in callerPackages)
                ) {
                    reply?.writeException(SecurityException("Not authorized for Dhizuku scopes of $packageName"))
                    return true
                }
                val dpm = context?.getSystemService(android.app.admin.DevicePolicyManager::class.java)
                val admin =
                    android.content.ComponentName(
                        context?.packageName ?: "af.shizuku.plus",
                        af.shizuku.manager.admin.DhizukuAdminReceiver::class.java.name,
                    )
                try {
                    if (dpm == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) {
                        throw UnsupportedOperationException("Delegated scopes need Android 8.0+")
                    }
                    if (code == FIRST_CALL_TRANSACTION + 15) {
                        val scopes = dpm.getDelegatedScopes(admin, packageName)
                        reply?.writeNoException()
                        reply?.writeStringArray(scopes.toTypedArray())
                    } else {
                        val scopes = data.createStringArray().orEmpty().toList()
                        dpm.setDelegatedScopes(admin, packageName, scopes)
                        reply?.writeNoException()
                    }
                } catch (e: Exception) {
                    reply?.writeException(e as? SecurityException ?: IllegalStateException(e.message))
                }
                return true
            }

            return super.onTransact(code, data, reply, flags)
        }
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun call(
        authority: String,
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? = call(method, arg, extras)

    override fun call(
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        rememberClient(extras)
        val bundle = Bundle()
        val adminComponent =
            android.content.ComponentName(
                context?.packageName ?: "af.shizuku.plus",
                af.shizuku.manager.admin.DhizukuAdminReceiver::class.java.name,
            )
        bundle.putBinder("binder", DhizukuV1Binder())
        bundle.putBinder("dhizuku_binder", DhizukuV2Binder())
        bundle.putParcelable("component", adminComponent)
        bundle.putParcelable("admin", adminComponent)
        bundle.putParcelable("owner", adminComponent)
        bundle.putParcelable("dhizuku_component", adminComponent)
        return bundle
    }

    private fun rememberClient(extras: Bundle?) {
        val uid = Binder.getCallingUid()
        if (uid == android.os.Process.myUid()) return
        val pm = context?.packageManager ?: return
        val isCompatAddOn =
            pm.getPackagesForUid(uid)?.contains(COMPAT_PACKAGE) == true &&
                runCatching { pm.checkSignatures(context!!.packageName, COMPAT_PACKAGE) }
                    .getOrDefault(android.content.pm.PackageManager.SIGNATURE_NO_MATCH) ==
                android.content.pm.PackageManager.SIGNATURE_MATCH
        if (isCompatAddOn) {
            val forwarded = runCatching { extras?.getInt(EXTRA_FORWARDED_CLIENT_UID, -1) }.getOrNull() ?: -1

            if (forwarded >= 0) connectedUids.add(forwarded) else oldCompatAddOnSeen = true
            return
        }
        connectedUids.add(uid)
    }

    companion object {
        private const val COMPAT_PACKAGE = "af.shizuku.plus.dhizuku"

        private val OWN_DESCRIPTOR_PREFIXES = listOf("moe.shizuku.", "af.shizuku.", "rikka.shizuku.", "rikka.rish.")

        private const val EXTRA_FORWARDED_CLIENT_UID = "af.shizuku.plus.dhizuku.client_uid"

        private val connectedUids: MutableSet<Int> =
            java.util.concurrent.ConcurrentHashMap
                .newKeySet()

        @Volatile private var oldCompatAddOnSeen = false

        fun hasConnected(uid: Int): Boolean = oldCompatAddOnSeen || uid in connectedUids
    }
}
