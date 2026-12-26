package af.shizuku.manager.home

import af.shizuku.manager.R
import android.content.Context
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors

object StatusOutlineColors {
    fun color(
        context: Context,
        running: Boolean,
        style: String,
    ): Int {
        val semantic = ContextCompat.getColor(context, if (running) R.color.status_ok else R.color.status_error)
        return if (style == "status") {
            MaterialColors.harmonizeWithPrimary(context, semantic)
        } else {
            MaterialColors.getColor(context, if (running) R.attr.colorPrimary else R.attr.colorError, semantic)
        }
    }
}
