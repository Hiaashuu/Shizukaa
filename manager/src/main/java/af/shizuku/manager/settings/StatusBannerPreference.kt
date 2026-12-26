package af.shizuku.manager.settings

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.color.MaterialColors

class StatusBannerPreference
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : Preference(context, attrs) {
        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)
            val on = MaterialColors.getColor(holder.itemView, com.google.android.material.R.attr.colorOnSecondaryContainer)
            (holder.findViewById(android.R.id.title) as? TextView)?.setTextColor(on)
            (holder.findViewById(android.R.id.summary) as? TextView)?.setTextColor(on)
            (holder.findViewById(android.R.id.icon) as? ImageView)?.imageTintList = ColorStateList.valueOf(on)
        }
    }
