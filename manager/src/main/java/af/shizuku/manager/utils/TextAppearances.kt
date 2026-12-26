package af.shizuku.manager.utils

import android.util.TypedValue
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.core.widget.TextViewCompat

fun TextView.useTextAppearance(
    @AttrRes attr: Int,
) {
    val value = TypedValue()
    if (context.theme.resolveAttribute(attr, value, true) && value.resourceId != 0) {
        TextViewCompat.setTextAppearance(this, value.resourceId)
    }
}
