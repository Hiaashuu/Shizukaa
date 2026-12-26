package af.shizuku.manager.utils

import android.content.ClipData
import android.os.PersistableBundle

private const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"

fun sensitivePlainText(
    label: CharSequence,
    text: CharSequence,
): ClipData =
    ClipData.newPlainText(label, text).apply {
        description.extras = PersistableBundle().apply { putBoolean(EXTRA_IS_SENSITIVE, true) }
    }
