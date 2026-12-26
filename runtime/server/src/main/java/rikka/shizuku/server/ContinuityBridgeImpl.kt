package rikka.shizuku.server

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import af.shizuku.server.IContinuityBridge
import af.shizuku.common.util.UserHandleCompat
import rikka.hidden.compat.ActivityManagerApis
import rikka.shizuku.server.api.IContentProviderUtils

class ContinuityBridgeImpl(private val allowed: java.util.function.BooleanSupplier) : IContinuityBridge.Stub() {

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "ContinuityBridge")
        return super.onTransact(code, data, reply, flags)
    }
    companion object {
        private const val TAG = "ContinuityBridgeImpl"
        private const val HANDOFF_SERVICE_NAME = "handoff"
    }

    override fun syncData(targetDeviceId: String?, key: String?, data: Bundle?): Boolean {
        if (targetDeviceId == null || key == null || data == null) {
            Log.w(TAG, "syncData called with null parameters")
            return false
        }

        if (android.os.Build.VERSION.SDK_INT < 35) {
            Log.w(TAG, "Handoff API not available on Android ${android.os.Build.VERSION.SDK_INT}")
            return false
        }

        return try {

            val handoffService = getHandoffService() ?: return false

            val syncMethod = handoffService.javaClass.getMethod(
                "syncData",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )
            syncMethod.invoke(handoffService, targetDeviceId, key, data) as? Boolean ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync data to $targetDeviceId with key $key", e)
            false
        }
    }

    override fun registerContinuityListener(listener: IBinder?) {
        if (listener == null) {
            Log.w(TAG, "registerContinuityListener called with null listener")
            return
        }

        try {

            listener.linkToDeath({
                Log.d(TAG, "Continuity listener died, cleaning up")

            }, 0)

            if (android.os.Build.VERSION.SDK_INT >= 35) {
                val handoffService = getHandoffService() ?: return
                val registerMethod = handoffService.javaClass.getMethod(
                    "registerListener",
                    IBinder::class.java
                )
                registerMethod.invoke(handoffService, listener)
            }
        } catch (e: RemoteException) {
            Log.e(TAG, "Listener already died during registration", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register continuity listener", e)
        }
    }

    override fun listEligibleDevices(): List<String> {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= 35) {
                val handoffService = getHandoffService()
                if (handoffService != null) {
                    val listMethod = handoffService.javaClass.getMethod("getEligibleDevices")
                    @Suppress("UNCHECKED_CAST")
                    val devices = listMethod.invoke(handoffService) as? List<String>
                    if (!devices.isNullOrEmpty()) {
                        Log.d(TAG, "Found ${devices.size} eligible devices")
                        return devices
                    }
                }
            }

            val userId = UserHandleCompat.getUserId(Binder.getCallingUid())
            val provider = ActivityManagerApis.getContentProviderExternal(
                "settings", userId, null, "com.android.shell"
            )
            val output = if (provider != null) {
                IContentProviderUtils.callCompat(
                    provider, null, "settings", "GET_global", "continuity_devices", null
                )?.getString("value")
            } else null

            if (!output.isNullOrBlank() && output != "null") {
                val devices = output.split(",").filter { it.isNotBlank() }
                Log.d(TAG, "Found ${devices.size} devices from settings")
                return devices
            }

            Log.d(TAG, "No eligible devices found")
            emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list eligible devices", e)
            emptyList()
        }
    }

    override fun requestHandoff(targetDeviceId: String?, taskState: Bundle?): Boolean {
        if (targetDeviceId == null || taskState == null) {
            Log.w(TAG, "requestHandoff called with null parameters")
            return false
        }

        if (android.os.Build.VERSION.SDK_INT < 35) {
            Log.w(TAG, "Handoff API not available on Android ${android.os.Build.VERSION.SDK_INT}")
            return false
        }

        return try {
            val handoffService = getHandoffService() ?: return false

            val handoffMethod = handoffService.javaClass.getMethod(
                "requestHandoff",
                String::class.java,
                Bundle::class.java
            )
            handoffMethod.invoke(handoffService, targetDeviceId, taskState) as? Boolean ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request handoff to $targetDeviceId", e)
            false
        }
    }

    private fun getHandoffService(): android.os.IBinder? {
        return try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val getServiceMethod = serviceManagerClass.getMethod("getService", String::class.java)
            getServiceMethod.invoke(null, HANDOFF_SERVICE_NAME) as? android.os.IBinder
        } catch (e: Exception) {
            Log.d(TAG, "HandoffService not available", e)
            null
        }
    }
}
