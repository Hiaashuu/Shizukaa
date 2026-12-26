package af.shizuku.manager.adb

import af.shizuku.manager.R
import af.shizuku.manager.utils.ShizukuIssues
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import timber.log.Timber

class LocalNetworkConsentNeededException(
    message: String = "Local network access is not allowed, so wireless debugging cannot be discovered",
) : Exception(message)

object LocalNetworkConsent {

    fun enforced(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 37 && context.applicationInfo.targetSdkVersion >= 37

    fun isSatisfied(context: Context): Boolean = !enforced(context) || LocalNetworkPermission.granted(context)

    fun requireOrThrow(context: Context) {
        if (!isSatisfied(context)) throw LocalNetworkConsentNeededException()

        if (prefs(context).all.isNotEmpty()) prefs(context).edit().clear().apply()
    }

    fun reportPending(context: Context) {
        val p = prefs(context)
        report(context, denied = p.getBoolean(DENIED, false), permanent = p.getBoolean(PERMANENT, false))
    }

    fun onDenied(
        context: Context,
        rationaleStillShown: Boolean,
    ) {
        val p = prefs(context)
        val permanent = p.getBoolean(DENIED, false) && !rationaleStillShown
        p
            .edit()
            .putBoolean(DENIED, true)
            .putBoolean(PERMANENT, permanent)
            .apply()
        report(context, denied = true, permanent = permanent)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun report(
        context: Context,
        denied: Boolean = false,
        permanent: Boolean = false,
    ) {
        Timber.tag(TAG).i("card: denied=%b permanent=%b", denied, permanent)
        val action =
            if (permanent) {
                ShizukuIssues.Action(
                    context.getString(R.string.issue_local_network_open_settings),
                    PendingIntent.getActivity(
                        context,
                        REQUEST_APP_INFO,
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            } else {
                ShizukuIssues.Action(
                    context.getString(R.string.issue_local_network_allow),
                    PendingIntent.getActivity(
                        context,
                        REQUEST_ALLOW,
                        Intent(context, LocalNetworkConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        val text =
            when {
                permanent -> R.string.issue_local_network_settings_text
                denied -> R.string.issue_local_network_denied_text
                else -> R.string.issue_local_network_text
            }
        ShizukuIssues.report(
            context,
            ShizukuIssues.Issue(
                ShizukuIssues.KEY_LOCAL_NETWORK,
                ShizukuIssues.Severity.URGENT,
                context.getString(R.string.issue_local_network_title),
                context.getString(text),
                listOf(action, ShizukuIssues.openDoctorAction(context)),
            ),
        )
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        ShizukuIssues.clear(context, ShizukuIssues.KEY_LOCAL_NETWORK)
    }

    private const val TAG = "LocalNetworkConsent"
    private const val PREFS = "local_network_consent"
    private const val DENIED = "denied"
    private const val PERMANENT = "permanent"
    private const val REQUEST_ALLOW = 21
    private const val REQUEST_APP_INFO = 22
}
