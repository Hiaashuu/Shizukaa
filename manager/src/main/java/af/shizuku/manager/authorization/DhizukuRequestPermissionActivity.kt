package af.shizuku.manager.authorization

import af.shizuku.core.ui.AppActivity
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.view.WindowManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.html.text.HtmlCompat

class DhizukuRequestPermissionActivity : AppActivity() {
    private var listener: IBinder? = null
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val extras = intent.getBundleExtra("bundle") ?: intent.extras
        val uid = extras?.getInt(PARAM_CLIENT_UID, -1) ?: -1
        listener = extras?.getBinder(PARAM_CLIENT_REQUEST_PERMISSION_BINDER)
        val packageName = if (uid >= 0) packageManager.getPackagesForUid(uid)?.firstOrNull() else null

        if (!ShizukuSettings.isDhizukuModeEnabled() ||
            packageName == null ||
            listener == null ||
            !af.shizuku.manager.DhizukuProvider
                .hasConnected(uid)
        ) {
            reply(false)
            finish()
            return
        }
        lifecycleScope.launch {
            val alreadyGranted = withContext(Dispatchers.IO) { DhizukuGrants.isGranted(packageName, uid) }
            if (alreadyGranted) {
                reply(true)
                finish()
                return@launch
            }
            if (isFinishing || isDestroyed) return@launch
            showDialog(packageName, uid)
        }
    }

    private fun showDialog(
        packageName: String,
        uid: Int,
    ) {
        val label =
            try {
                packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager)
            } catch (_: PackageManager.NameNotFoundException) {
                packageName
            }
        val dialog =
            MaterialAlertDialogBuilder(this)
                .setTitle(HtmlCompat.fromHtml(getString(R.string.dhizuku_request_title, label)))
                .setMessage(R.string.dhizuku_request_message)
                .setPositiveButton(R.string.dhizuku_request_allow) { _, _ ->
                    lifecycleScope.launch {
                        val ok =
                            withContext(Dispatchers.IO) {

                                DhizukuGrants.grant(packageName, uid)
                                try {
                                    if (rikka.shizuku.Shizuku.pingBinder()) AuthorizationManager.grant(packageName, uid)
                                } catch (t: Throwable) {
                                    timber.log.Timber.w(t, "Dhizuku: Shizuku grant skipped for %s", packageName)
                                }
                                true
                            }
                        af.shizuku.manager.database.ActivityLogManager
                            .log(label.toString(), packageName, if (ok) "Dhizuku: Granted by user" else "Dhizuku: Grant failed")
                        reply(ok)
                        finish()
                    }
                }.setNegativeButton(R.string.dhizuku_request_deny) { _, _ ->
                    af.shizuku.manager.database.ActivityLogManager
                        .log(label.toString(), packageName, "Dhizuku: Denied by user")
                    reply(false)
                }.setOnDismissListener { if (answered) finish() }
                .setCancelable(false)
                .create()
        dialog.setCanceledOnTouchOutside(false)
        try {
            dialog.show()

            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                dialog.window?.decorView?.filterTouchesWhenObscured = true
            }
        } catch (_: WindowManager.BadTokenException) {
            reply(false)
            finish()
        }
    }

    override fun onDestroy() {

        if (!isChangingConfigurations) reply(false)
        super.onDestroy()
    }

    private fun reply(granted: Boolean) {
        if (answered) return
        answered = true
        val binder = listener ?: return
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken("com.rosan.dhizuku.aidl.IDhizukuRequestPermissionListener")
            data.writeInt(if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED)
            binder.transact(IBinder.FIRST_CALL_TRANSACTION, data, null, IBinder.FLAG_ONEWAY)
        } catch (_: Exception) {
        } finally {
            data.recycle()
        }
    }

    private companion object {
        const val PARAM_CLIENT_UID = "uid"
        const val PARAM_CLIENT_REQUEST_PERMISSION_BINDER = "request_permission_binder"
    }
}
