package af.shizuku.manager.receiver

import android.app.Activity
import android.os.Bundle

class NotifAttemptActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) NotifAttemptReceiver.attempt(this)

        finish()
    }
}
