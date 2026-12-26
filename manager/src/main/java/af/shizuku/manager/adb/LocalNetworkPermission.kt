package af.shizuku.manager.adb

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object LocalNetworkPermission {
    private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

    const val REQUEST_CODE = 0x10CA1

    fun required(): String? =
        when {
            Build.VERSION.SDK_INT >= 37 -> ACCESS_LOCAL_NETWORK
            Build.VERSION.SDK_INT >= 36 -> Manifest.permission.NEARBY_WIFI_DEVICES
            else -> null
        }

    fun granted(context: Context): Boolean {
        val permission = required() ?: return true
        return try {
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            true
        }
    }

    fun request(
        activity: Activity,
        requestCode: Int = REQUEST_CODE,
    ) {
        try {
            val permission = required() ?: return
            if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(arrayOf(permission), requestCode)
            }
        } catch (_: Throwable) {
        }
    }
}
