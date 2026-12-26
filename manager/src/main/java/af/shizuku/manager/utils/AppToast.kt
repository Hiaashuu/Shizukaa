package af.shizuku.manager.utils

import af.shizuku.manager.ShizukuApplication
import af.shizuku.manager.ShizukuSettings
import android.content.Context
import android.widget.Toast
import timber.log.Timber

object AppToast {

    fun show(
        context: Context,
        text: CharSequence,
        long: Boolean = false,
    ): Boolean {
        if (!ShizukuApplication.isOnScreen() && !ShizukuSettings.isToastsOverOtherAppsEnabled()) {
            Timber.tag("AppToast").i("not shown over another app: %s", text)
            return false
        }
        Toast.makeText(context, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        return true
    }
}
