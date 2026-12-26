package af.shizuku.manager.adb

import af.shizuku.manager.receiver.NotifAttemptReceiver
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import timber.log.Timber

class LocalNetworkConsentActivity : ComponentActivity() {
    private val request =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> onAnswer(granted) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permission = LocalNetworkPermission.required()
        if (permission == null || LocalNetworkConsent.isSatisfied(this)) {

            proceed()
            return
        }

        if (savedInstanceState == null) request.launch(permission)
    }

    private fun onAnswer(granted: Boolean) {
        Timber.tag(TAG).i("local network prompt answered: granted=%b", granted)
        if (granted) {
            proceed()
            return
        }
        val permission = LocalNetworkPermission.required()
        LocalNetworkConsent.onDenied(
            applicationContext,
            rationaleStillShown = permission != null && shouldShowRequestPermissionRationale(permission),
        )
        finish()
    }

    private fun proceed() {
        LocalNetworkConsent.clear(applicationContext)
        NotifAttemptReceiver.attempt(applicationContext)
        finish()
    }

    private companion object {
        const val TAG = "LocalNetworkConsent"
    }
}
