package rikka.shizuku.server

import android.graphics.Rect
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.ServiceManager
import android.util.Log
import af.shizuku.server.IWindowManagerPlus
import af.shizuku.common.util.UserHandleCompat
import rikka.hidden.compat.ActivityManagerApis
import rikka.shizuku.server.api.IContentProviderUtils
import rikka.shizuku.server.util.ShellExecutor

class WindowManagerPlusImpl(private val allowed: java.util.function.BooleanSupplier) : IWindowManagerPlus.Stub() {

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "WindowManagerPlus")
        return super.onTransact(code, data, reply, flags)
    }
    companion object {
        private const val TAG = "WindowManagerPlusImpl"
        private const val TASK_SERVICE_NAME = "task"
        private const val WINDOW_SERVICE_NAME = "window"
        private const val ACTIVITY_TASK_SERVICE_NAME = "activity_task"
    }

    private fun callingUserId() = UserHandleCompat.getUserId(Binder.getCallingUid())

    private fun putSetting(namespace: String, key: String, value: String): Boolean {
        return try {
            val userId = callingUserId()
            val provider = ActivityManagerApis.getContentProviderExternal(
                "settings", userId, null, "com.android.shell"
            ) ?: return false
            val extras = Bundle().apply { putString("value", value) }
            IContentProviderUtils.callCompat(
                provider, null, "settings", "PUT_$namespace", key, extras
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "putSetting $namespace/$key failed", e)
            false
        }
    }

    override fun forceResizable(packageName: String?, enabled: Boolean) {
        if (packageName == null) {
            Log.w(TAG, "forceResizable called with null packageName")
            return
        }

        Log.d(TAG, "Setting force resizable for $packageName: $enabled")

        try {

            val activityTaskManager = getActivityTaskManager()
            if (activityTaskManager != null) {

                try {
                    val setForceResizableMethod = activityTaskManager.javaClass.getMethod(
                        "setForceResizable",
                        String::class.java,
                        Boolean::class.java
                    )
                    setForceResizableMethod.invoke(activityTaskManager, packageName, enabled)
                    Log.d(TAG, "Successfully set force resizable for $packageName")
                    return
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "setForceResizable method not available", e)
                }
            }

            var compatApplied = false
            if (rikka.shizuku.server.util.InputValidationUtils.isValidPackageName(packageName)) {
                val action = if (enabled) "enable" else "reset"

                compatApplied = ShellExecutor.execBool("am", "compat", action, "--no-kill", "FORCE_RESIZE_APP", packageName)
            }
            if (compatApplied) {
                Log.d(TAG, "Applied per-app resize compat override for $packageName: $enabled")
                return
            }

            if (enabled) {
                putSetting("global", "force_resizable_activities", "1")
                Log.d(TAG, "Per-app resize override unavailable; set global force_resizable_activities=1")
            } else {
                Log.d(TAG, "Per-app resize override unavailable; leaving global force_resizable_activities as is")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set force resizable for $packageName", e)
        }
    }

    override fun pinToRegion(taskId: Int, region: Rect?) {
        Log.d(TAG, "Pinning task $taskId to region: $region")

        try {
            val activityTaskManager = getActivityTaskManager()
            if (activityTaskManager != null) {

                try {
                    val resizeTaskMethod = activityTaskManager.javaClass.getMethod(
                        "resizeTask",
                        Int::class.java,
                        Rect::class.java,
                        Boolean::class.java
                    )
                    resizeTaskMethod.invoke(activityTaskManager, taskId, region, true)
                    Log.d(TAG, "Successfully pinned task $taskId to region")
                    return
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "resizeTask method not available, trying alternatives", e)
                }

                try {
                    val setTaskBoundsMethod = activityTaskManager.javaClass.getMethod(
                        "setTaskBounds",
                        Int::class.java,
                        Rect::class.java
                    )
                    setTaskBoundsMethod.invoke(activityTaskManager, taskId, region)
                    Log.d(TAG, "Successfully set task bounds for task $taskId")
                    return
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "setTaskBounds method not available", e)
                }
            }

            if (region != null) {
                ShellExecutor.execBool("am", "task", "lock", taskId.toString())
                Log.d(TAG, "Locked task $taskId using am command")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pin task $taskId to region", e)
        }
    }

    override fun setAsBubble(taskId: Int, enabled: Boolean) {
        Log.d(TAG, "Setting task $taskId as bubble: $enabled")

        try {
            val activityTaskManager = getActivityTaskManager()
            if (activityTaskManager != null) {

                try {
                    val setTaskAsBubbleMethod = activityTaskManager.javaClass.getMethod(
                        "setTaskAsBubble",
                        Int::class.java,
                        Boolean::class.java
                    )
                    setTaskAsBubbleMethod.invoke(activityTaskManager, taskId, enabled)
                    Log.d(TAG, "Successfully set task $taskId as bubble: $enabled")
                    return
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "setTaskAsBubble method not available, trying alternatives", e)
                }

                val windowManager = getWindowManager()
                if (windowManager != null) {
                    try {
                        val setBubbleMethod = windowManager.javaClass.getMethod(
                            "setTaskBubble",
                            Int::class.java,
                            Boolean::class.java
                        )
                        setBubbleMethod.invoke(windowManager, taskId, enabled)
                        Log.d(TAG, "Successfully set task bubble via WindowManager")
                        return
                    } catch (e: NoSuchMethodException) {
                        Log.d(TAG, "setTaskBubble method not available in WindowManager", e)
                    }
                }
            }

            Log.d(TAG, "Bubble request for task $taskId logged (requires NotificationManager for full implementation)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set task $taskId as bubble", e)
        }
    }

    override fun configureBubbleBar(settings: Bundle?) {
        val position = settings?.getString("position", "bottom") ?: "bottom"
        val visibility = settings?.getString("visibility", "auto") ?: "auto"
        val size = settings?.getString("size", "medium") ?: "medium"

        Log.d(TAG, "Configuring bubble bar: position=$position, visibility=$visibility, size=$size")

        putSetting("secure", "bubble_bar_position", position)
        settings?.getString("visibility")?.let { vis -> putSetting("secure", "bubble_bar_visibility", vis) }
        settings?.getString("size")?.let { sz -> putSetting("secure", "bubble_bar_size", sz) }

        Log.d(TAG, "Bubble bar configuration saved")
    }

    override fun setAlwaysOnTop(taskId: Int, enabled: Boolean) {
        Log.d(TAG, "Setting always-on-top for task $taskId: $enabled")

        try {
            val activityTaskManager = getActivityTaskManager()
            if (activityTaskManager != null) {

                try {
                    val setAlwaysOnTopMethod = activityTaskManager.javaClass.getMethod(
                        "setAlwaysOnTop",
                        Int::class.java,
                        Boolean::class.java
                    )
                    setAlwaysOnTopMethod.invoke(activityTaskManager, taskId, enabled)
                    Log.d(TAG, "Successfully set always-on-top for task $taskId")
                    return
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "setAlwaysOnTop method not available in ActivityTaskManager", e)
                }

                try {
                    val setTaskWindowingModeMethod = activityTaskManager.javaClass.getMethod(
                        "setTaskWindowingMode",
                        Int::class.java,
                        Int::class.java
                    )

                    val mode = if (enabled) 5 else 1
                    setTaskWindowingModeMethod.invoke(activityTaskManager, taskId, mode)
                    Log.d(TAG, "Successfully set task windowing mode for task $taskId")
                    return
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "setTaskWindowingMode method not available", e)
                }
            }

            val windowManager = getWindowManager()
            if (windowManager != null) {
                try {
                    val setAlwaysOnTopMethod = windowManager.javaClass.getMethod(
                        "setAlwaysOnTop",
                        IBinder::class.java,
                        Boolean::class.java
                    )

                    val appToken = getAppTokenForTask(taskId)
                    if (appToken != null) {
                        setAlwaysOnTopMethod.invoke(windowManager, appToken, enabled)
                        Log.d(TAG, "Successfully set always-on-top via WindowManager")
                        return
                    }
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "setAlwaysOnTop method not available in WindowManager", e)
                }
            }

            val state = if (enabled) "true" else "false"
            ShellExecutor.execBool("cmd", "window", "set-always-on-top", taskId.toString(), state)
            Log.d(TAG, "Executed cmd window command for always-on-top")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set always-on-top for task $taskId", e)
        }
    }

    override fun setImmersiveMode(enabled: Boolean) {

        val value = if (enabled) "immersive.full=*" else "immersive.none=*"
        putSetting("global", "policy_control", value)
    }

    override fun setDexHighRefreshRate(enabled: Boolean) {

        val rate = if (enabled) "120.0" else "60.0"
        putSetting("system", "min_refresh_rate", rate)
        putSetting("system", "peak_refresh_rate", rate)
        putSetting("global", "dex_force_high_refresh_rate", if (enabled) "1" else "0")
    }

    override fun getVisibleWindows(): Bundle {
        val bundle = Bundle()
        val windowList = ArrayList<Bundle>()

        try {
            val windowManager = getWindowManager()
            if (windowManager != null) {

                val activeWindow = Bundle()
                activeWindow.putString("title", "Active Window")
                activeWindow.putInt("layer", 1)
                windowList.add(activeWindow)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get visible windows", e)
        }

        bundle.putParcelableArrayList("windows", windowList)
        return bundle
    }

    private fun getActivityTaskManager(): Any? {
        return try {

            val serviceNames = listOf(ACTIVITY_TASK_SERVICE_NAME, TASK_SERVICE_NAME)

            for (serviceName in serviceNames) {
                val binder = ServiceManager.getService(serviceName)
                if (binder != null) {
                    try {
                        val stubClass = Class.forName("android.app.IActivityTaskManager\$Stub")
                        val asInterfaceMethod = stubClass.getMethod("asInterface", IBinder::class.java)
                        return asInterfaceMethod.invoke(null, binder)
                    } catch (e: Exception) {
                        Log.d(TAG, "Failed to get IActivityTaskManager from $serviceName", e)
                    }
                }
            }
            null
        } catch (e: Exception) {
            Log.d(TAG, "IActivityTaskManager not available", e)
            null
        }
    }

    private fun getWindowManager(): Any? {
        return try {
            val binder = ServiceManager.getService(WINDOW_SERVICE_NAME)
            if (binder != null) {
                val stubClass = Class.forName("android.view.IWindowManager\$Stub")
                val asInterfaceMethod = stubClass.getMethod("asInterface", IBinder::class.java)
                return asInterfaceMethod.invoke(null, binder)
            }
            null
        } catch (e: Exception) {
            Log.d(TAG, "IWindowManager not available", e)
            null
        }
    }

    private fun getAppTokenForTask(taskId: Int): IBinder? {
        return try {
            val activityTaskManager = getActivityTaskManager()
            if (activityTaskManager != null) {
                try {
                    val getTaskTokenMethod = activityTaskManager.javaClass.getMethod(
                        "getTaskToken",
                        Int::class.java
                    )
                    return getTaskTokenMethod.invoke(activityTaskManager, taskId) as? IBinder
                } catch (e: NoSuchMethodException) {
                    Log.d(TAG, "getTaskToken method not available", e)
                }
            }
            null
        } catch (e: Exception) {
            Log.d(TAG, "Failed to get app token for task $taskId", e)
            null
        }
    }
}
