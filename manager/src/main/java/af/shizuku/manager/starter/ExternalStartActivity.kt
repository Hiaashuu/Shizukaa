package af.shizuku.manager.starter

import af.shizuku.manager.ShizukuSettings
import android.app.Activity
import android.content.Intent
import android.os.Bundle

class ExternalStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, StarterActivity::class.java)
                .putExtra(StarterActivity.EXTRA_IS_ROOT, ShizukuSettings.getLastLaunchMode() == ShizukuSettings.LaunchMethod.ROOT),
        )
        finish()
    }
}
