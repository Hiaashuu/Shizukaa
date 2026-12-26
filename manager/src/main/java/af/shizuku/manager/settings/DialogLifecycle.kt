package af.shizuku.manager.settings

import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

internal fun <T : Dialog> T.dismissWithOwner(): T {
    var c: Context? = context
    while (c is ContextWrapper && c !is LifecycleOwner) c = c.baseContext
    (c as? LifecycleOwner)?.lifecycle?.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (isShowing) dismiss()
            }
        },
    )
    return this
}
