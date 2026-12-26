package af.shizuku.manager.settings

import af.shizuku.core.ui.AppActivity
import android.os.Bundle

class BugReportDialogActivity : AppActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BugReportDialog().show(supportFragmentManager, "BugReportDialog")
    }
}
