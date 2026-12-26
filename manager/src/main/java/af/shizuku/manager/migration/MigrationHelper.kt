package af.shizuku.manager.migration

import com.topjohnwu.superuser.Shell
import timber.log.Timber

object MigrationHelper {
    private const val TAG = "MigrationHelper"

    fun isRootAvailable(): Boolean =
        try {
            Shell.getShell().isRoot || rikka.shizuku.Shizuku.pingBinder()
        } catch (e: Exception) {
            try {
                rikka.shizuku.Shizuku.pingBinder()
            } catch (_: Exception) {
                Timber.tag(TAG).d(e, "Privileged shell check failed")
                false
            }
        }
}
