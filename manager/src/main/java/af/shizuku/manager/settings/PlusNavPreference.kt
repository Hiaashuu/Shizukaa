package af.shizuku.manager.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import kotlin.math.roundToInt

class PlusNavPreference(
    context: Context,
    attrs: AttributeSet?,
) : Preference(context, attrs) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val titleView = holder.findViewById(android.R.id.title) as? TextView ?: return
        titleView.isSingleLine = false
        applyPlusBadge(titleView)
    }

    private fun applyPlusBadge(titleView: TextView) {
        val tv = TypedValue()
        val bgColor =
            if (context.theme.resolveAttribute(com.google.android.material.R.attr.colorPrimaryContainer, tv, true)) {
                tv.data
            } else {
                0xFFE8DEF8.toInt()
            }
        val fgColor =
            if (context.theme.resolveAttribute(com.google.android.material.R.attr.colorOnPrimaryContainer, tv, true)) {
                tv.data
            } else {
                0xFF21005D.toInt()
            }
        val density = context.resources.displayMetrics.density
        val original = titleView.text
        val spannable =
            SpannableStringBuilder(original).apply {
                append("  ")
                val start = length
                append("PLUS")
                val end = length
                setSpan(
                    RoundedBadgeSpan(bgColor, fgColor, density),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
        titleView.text = spannable
    }

    private class RoundedBadgeSpan(
        private val bgColor: Int,
        private val fgColor: Int,
        private val density: Float,
    ) : ReplacementSpan() {
        private val hPad = 6f * density
        private val vPad = 2f * density
        private val cornerRadius = 6f * density

        private fun badgePaint(paint: Paint): Paint =
            Paint(paint).apply {
                textSize = paint.textSize * 0.65f
                typeface = Typeface.create(paint.typeface, Typeface.BOLD)
            }

        override fun getSize(
            paint: Paint,
            text: CharSequence,
            start: Int,
            end: Int,
            fm: Paint.FontMetricsInt?,
        ): Int {
            val p = badgePaint(paint)
            return (p.measureText(text, start, end) + hPad * 2f).roundToInt()
        }

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val p = badgePaint(paint)
            val textWidth = p.measureText(text, start, end)
            val fm = p.fontMetrics
            val textHeight = fm.descent - fm.ascent
            val centerY = (top + bottom) / 2f
            val rectTop = centerY - textHeight / 2f - vPad
            val rectBottom = centerY + textHeight / 2f + vPad
            val rect = RectF(x, rectTop, x + textWidth + hPad * 2f, rectBottom)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

            p.color = fgColor
            val textY = centerY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(text, start, end, x + hPad, textY, p)
        }
    }
}
