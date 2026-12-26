package af.shizuku.manager.plugin

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

interface PlusFeatureModule {

    val id: String

    @get:StringRes
    val titleRes: Int

    @get:StringRes
    val summaryRes: Int

    @get:DrawableRes
    val iconRes: Int

    fun launchIntent(context: Context): Intent
}
