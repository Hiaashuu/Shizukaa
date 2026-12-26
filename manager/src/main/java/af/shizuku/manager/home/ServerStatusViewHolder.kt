package af.shizuku.manager.home

import af.shizuku.manager.R
import af.shizuku.manager.databinding.HomeItemContainerBinding
import af.shizuku.manager.databinding.HomeServerStatusBinding
import af.shizuku.manager.ktx.startWithSceneTransition
import af.shizuku.manager.model.ServiceStatus
import af.shizuku.manager.utils.MotionUtils.applySpringTouch
import af.shizuku.manager.utils.springTo
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import rikka.core.content.asActivity
import rikka.html.text.HtmlCompat
import rikka.html.text.toHtml
import rikka.recyclerview.BaseViewHolder
import rikka.recyclerview.BaseViewHolder.Creator
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuApiConstants
import timber.log.Timber

class ServerStatusViewHolder(
    private val binding: HomeServerStatusBinding,
    root: View,
) : BaseViewHolder<ServiceStatus>(root) {

    private var lastMorphOk: Boolean? = null

    private val cardView: com.google.android.material.card.MaterialCardView = itemView as com.google.android.material.card.MaterialCardView

    private var isExpanded = false

    companion object {
        val CREATOR =
            Creator<ServiceStatus> { inflater: LayoutInflater, parent: ViewGroup? ->
                val outer = HomeItemContainerBinding.inflate(inflater, parent, false)
                outer.cardContent.setPadding(0, 0, 0, 0)
                val inner = HomeServerStatusBinding.inflate(inflater, outer.cardContent, true)
                ServerStatusViewHolder(inner, outer.root)
            }
    }

    private var prevBgColor: Int? = null

    init {
        cardView.applySpringTouch()
    }

    private inline val textView get() = binding.text1
    private inline val summaryView get() = binding.text2
    private inline val iconView get() = binding.icon
    private inline val statusChips get() = binding.statusChips
    private inline val expandButton get() = binding.btnExpandStatus
    private inline val logChip get() = binding.btnActivityLog
    private inline val diagnosticsChip get() = binding.btnDiagnostics
    private inline val serviceDoctorChip get() = binding.btnServiceDoctor

    override fun onBind() {
        val context = itemView.context
        af.shizuku.manager.utils.CardBorder
            .apply(cardView)
        val status = data
        val ok = status.isRunning
        val state =
            af.shizuku.manager.utils.ShizukuStateMachine
                .get()

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            itemView.setOnHoverListener { v, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_HOVER_ENTER -> {
                        v
                            ?.animate()
                            ?.scaleX(1.015f)
                            ?.scaleY(1.015f)
                            ?.translationZ(6f)
                            ?.setDuration(
                                af.shizuku.manager.ShizukuSettings
                                    .scaledAnimationDuration(150),
                            )?.setInterpolator(android.view.animation.DecelerateInterpolator())
                            ?.start()
                        true
                    }
                    android.view.MotionEvent.ACTION_HOVER_EXIT -> {
                        v
                            ?.animate()
                            ?.scaleX(1f)
                            ?.scaleY(1f)
                            ?.translationZ(0f)
                            ?.setDuration(
                                af.shizuku.manager.ShizukuSettings
                                    .scaledAnimationDuration(150),
                            )?.setInterpolator(android.view.animation.AccelerateInterpolator())
                            ?.start()
                        true
                    }
                    else -> false
                }
            }
        }

        logChip.visibility =
            if (ok &&
                af.shizuku.manager.ShizukuSettings
                    .showActivityLogHome()
            ) {
                View.VISIBLE
            } else {
                View.GONE
            }
        logChip.setOnClickListener {
            val activity = context.asActivity<android.app.Activity>() ?: return@setOnClickListener
            activity.startWithSceneTransition(
                android.content.Intent(activity, af.shizuku.manager.activitylog.ActivityLogActivity::class.java),
            )
        }

        diagnosticsChip.setOnLongClickListener(null)
        diagnosticsChip.isLongClickable = false
        ViewCompat.setTooltipText(diagnosticsChip, null)
        statusChips.visibility = if (isExpanded) View.VISIBLE else View.GONE
        expandButton.rotation = if (isExpanded) 180f else 0f
        expandButton.setOnClickListener {
            af.shizuku.manager.utils.HapticUtils.segmentTick(it)
            isExpanded = !isExpanded
            (cardView.parent as? ViewGroup)?.let { parent ->
                androidx.transition.TransitionManager.beginDelayedTransition(parent)
            }
            statusChips.visibility = if (isExpanded) View.VISIBLE else View.GONE
            expandButton.animate()
                .rotation(if (isExpanded) 180f else 0f)
                .setDuration(af.shizuku.manager.ShizukuSettings.scaledAnimationDuration(200))
                .start()
        }

        serviceDoctorChip.visibility = View.VISIBLE
        serviceDoctorChip.setOnClickListener {
            val activity = context.asActivity<android.app.Activity>() ?: return@setOnClickListener
            activity.startWithSceneTransition(
                android.content.Intent(activity, af.shizuku.manager.settings.ServiceDoctorActivity::class.java),
            )
        }

        if (ok) {
            diagnosticsChip.visibility = View.VISIBLE
            diagnosticsChip.text = context.getString(R.string.settings_diagnostics_category)
            diagnosticsChip.setIconResource(R.drawable.ic_server_ok_24)
            diagnosticsChip.setOnClickListener {
                val activity = context.asActivity<android.app.Activity>() ?: return@setOnClickListener
                activity.startWithSceneTransition(android.content.Intent(activity, SystemHubActivity::class.java))
            }
        } else if (af.shizuku.manager.ShizukuSettings
                .isDiagnosticsEnabled()
        ) {
            diagnosticsChip.visibility = View.VISIBLE
            diagnosticsChip.text = context.getString(R.string.home_status_diagnostics_tips)
            diagnosticsChip.setIconResource(R.drawable.ic_settings_suggest_24)
            ViewCompat.setTooltipText(diagnosticsChip, context.getString(R.string.home_service_doctor_title))
            diagnosticsChip.setOnClickListener {
                af.shizuku.manager.utils.DeactivationAdvisor.showStabilityTipsDialog(context) {
                    onBind()
                }
            }
            diagnosticsChip.setOnLongClickListener {
                context.startActivity(android.content.Intent(context, af.shizuku.manager.settings.ServiceDoctorActivity::class.java))
                true
            }
        } else {
            diagnosticsChip.visibility = View.GONE
        }
        binding.spaceStatusRow1.visibility =
            if (diagnosticsChip.visibility == View.VISIBLE && serviceDoctorChip.visibility == View.VISIBLE) {
                View.VISIBLE
            } else {
                View.GONE
            }

        val okColorAttr = if (ok) com.google.android.material.R.attr.colorPrimaryContainer else com.google.android.material.R.attr.colorErrorContainer
        val onColorAttr = if (ok) com.google.android.material.R.attr.colorOnPrimaryContainer else com.google.android.material.R.attr.colorOnErrorContainer

        val bgColor =
            com.google.android.material.color.MaterialColors.getColor(
                context,
                okColorAttr,
                com.google.android.material.color.MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorSurfaceContainerHigh,
                    android.graphics.Color.TRANSPARENT,
                ),
            )
        val textColor =
            com.google.android.material.color.MaterialColors.getColor(
                context,
                onColorAttr,
                com.google.android.material.color.MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorOnSurface,
                    android.graphics.Color.BLACK,
                ),
            )

        val prevBg = prevBgColor
        prevBgColor = bgColor
        if (prevBg != null && prevBg != bgColor) {
            android.animation.ValueAnimator
                .ofArgb(prevBg, bgColor)
                .apply {
                    duration =
                        af.shizuku.manager.ShizukuSettings
                            .scaledAnimationDuration(450)
                    interpolator = android.view.animation.AccelerateDecelerateInterpolator()
                    addUpdateListener { cardView.setCardBackgroundColor(it.animatedValue as Int) }
                }.start()
        } else {
            cardView.setCardBackgroundColor(bgColor)
        }

        if (af.shizuku.manager.ShizukuSettings
                .isShowStatusCardOutlineEnabled()
        ) {
            val strokeDp = 2f
            cardView.strokeWidth = (strokeDp * context.resources.displayMetrics.density + 0.5f).toInt()
            cardView.strokeColor =
                StatusOutlineColors.color(
                    context,
                    ok,
                    af.shizuku.manager.ShizukuSettings
                        .getStatusCardOutlineStyle(),
                )
        } else {
            cardView.strokeWidth = 0
        }

        textView.setTextColor(textColor)
        summaryView.setTextColor(textColor)
        expandButton.imageTintList =
            android.content.res.ColorStateList
                .valueOf(textColor)
        expandButton.backgroundTintList =
            android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.compositeColors(
                    androidx.core.graphics.ColorUtils
                        .setAlphaComponent(textColor, 0x1E),
                    bgColor,
                ),
            )
        binding.statusTrayDivider.setBackgroundColor(
            androidx.core.graphics.ColorUtils
                .setAlphaComponent(textColor, 0x26),
        )
        binding.statusTrayContent.setBackgroundColor(
            androidx.core.graphics.ColorUtils.compositeColors(
                androidx.core.graphics.ColorUtils
                    .setAlphaComponent(textColor, 0x0E),
                bgColor,
            ),
        )
        logChip.setTextColor(textColor)
        logChip.iconTint =
            android.content.res.ColorStateList
                .valueOf(textColor)
        diagnosticsChip.setTextColor(textColor)
        diagnosticsChip.iconTint =
            android.content.res.ColorStateList
                .valueOf(textColor)
        serviceDoctorChip.setTextColor(textColor)
        serviceDoctorChip.iconTint =
            android.content.res.ColorStateList
                .valueOf(textColor)

        val chipBg =
            android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.compositeColors(
                    androidx.core.graphics.ColorUtils
                        .setAlphaComponent(textColor, 0x1F),
                    bgColor,
                ),
            )
        val chipStroke =
            android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils
                    .setAlphaComponent(textColor, 0x80),
            )
        val strokePx = (1f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        val chipStyle =
            af.shizuku.manager.utils.SurfaceStyles
                .get(af.shizuku.manager.utils.Surface.STATUS_BUTTONS)
        for (chip in listOf(logChip, diagnosticsChip, serviceDoctorChip)) {
            chip.strokeWidth = strokePx
            when (chipStyle) {
                af.shizuku.manager.utils.SurfaceStyle.AMOLED -> {
                    val on = android.graphics.Color.WHITE
                    chip.backgroundTintList =
                        android.content.res.ColorStateList
                            .valueOf(android.graphics.Color.BLACK)
                    chip.strokeColor =
                        android.content.res.ColorStateList.valueOf(
                            androidx.core.graphics.ColorUtils
                                .setAlphaComponent(on, 0xB0),
                        )
                    chip.setTextColor(on)
                    chip.iconTint =
                        android.content.res.ColorStateList
                            .valueOf(on)
                }

                af.shizuku.manager.utils.SurfaceStyle.GLASS -> {
                    val frost =
                        androidx.core.graphics.ColorUtils.compositeColors(
                            androidx.core.graphics.ColorUtils
                                .setAlphaComponent(android.graphics.Color.WHITE, 0x40),
                            bgColor,
                        )
                    chip.backgroundTintList =
                        android.content.res.ColorStateList
                            .valueOf(frost)
                    chip.strokeColor =
                        android.content.res.ColorStateList.valueOf(
                            androidx.core.graphics.ColorUtils
                                .setAlphaComponent(android.graphics.Color.WHITE, 0x99),
                        )
                }

                else -> {
                    chip.backgroundTintList = chipBg
                    chip.strokeColor = chipStroke
                }
            }
        }

        val (iconPillColor, iconOnPillColor) =
            when {
                ok -> {

                    com.google.android.material.color.MaterialColors.getColor(
                        context,
                        com.google.android.material.R.attr.colorOnPrimaryContainer,
                        android.graphics.Color.WHITE,
                    ) to
                        com.google.android.material.color.MaterialColors.getColor(
                            context,
                            com.google.android.material.R.attr.colorPrimaryContainer,
                            android.graphics.Color.BLACK,
                        )
                }
                else -> {
                    com.google.android.material.color.MaterialColors.getColor(
                        context,
                        R.attr.colorError,
                        android.graphics.Color.RED,
                    ) to
                        com.google.android.material.color.MaterialColors.getColor(
                            context,
                            com.google.android.material.R.attr.colorOnError,
                            android.graphics.Color.WHITE,
                        )
                }
            }
        af.shizuku.manager.utils.IconStyleHelper
            .applyToStatusCardIcon(iconView, pillColor = iconPillColor, tintColor = iconOnPillColor)

        (iconView.background as? af.shizuku.manager.utils.MorphShapeDrawable)?.let { morph ->
            val target = if (ok) 1f else 0f
            val previous = lastMorphOk
            lastMorphOk = ok
            if (previous == null || previous == ok) {
                morph.progress = target
            } else {
                morph.progress = 1f - target
                morph.springTo(target)
            }
        }

        if (ok &&
            !af.shizuku.manager.ShizukuSettings
                .isStopInTopBarEnabled()
        ) {
            iconView.setOnClickListener {
                af.shizuku.manager.utils.HapticUtils
                    .tap(it)
                showStopServerDialog(it.context.asActivity<android.app.Activity>() ?: it.context)
            }
            iconView.contentDescription = context.getString(R.string.action_stop)
        } else {
            iconView.setOnClickListener(null)
            iconView.isClickable = false
            iconView.contentDescription = context.getString(R.string.accessibility_icon_server_status)
        }
        val isRoot = status.uid == 0
        val apiVersion = status.apiVersion
        val patchVersion = status.patchVersion
        if (ok) {
            iconView.setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_check_24))
        } else {
            iconView.setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_priority_high_24))
        }
        val user =
            when {
                isRoot -> context.getString(R.string.home_status_service_user_root)
                !status.startMethod.isNullOrEmpty() -> status.startMethod
                else -> context.getString(R.string.home_status_service_user_adb)
            }
        val title =
            if (ok) {
                context.getString(R.string.home_status_service_is_running, context.getString(R.string.app_name))
            } else {
                context.getString(R.string.home_status_service_not_running, context.getString(R.string.app_name))
            }
        val summary =
            if (ok) {

                val patchKnown = patchVersion >= 0
                val versionText = if (patchKnown) "$apiVersion.$patchVersion" else "$apiVersion"
                if (apiVersion != Shizuku.getLatestServiceVersion() || (patchKnown && patchVersion != ShizukuApiConstants.SERVER_PATCH_VERSION)) {
                    context.getString(
                        R.string.home_status_service_version_update,
                        user,
                        versionText,
                        "${Shizuku.getLatestServiceVersion()}.${ShizukuApiConstants.SERVER_PATCH_VERSION}",
                    )
                } else {
                    context.getString(R.string.home_status_service_version, user, versionText)
                }
            } else {
                context.getString(R.string.home_status_service_not_running_summary, context.getString(R.string.app_name))
            }

        val issue =
            af.shizuku.manager.utils.ShizukuIssues
                .top()
                ?.takeIf {
                    af.shizuku.manager.ShizukuSettings
                        .isProblemsOnHomeEnabled()
                }
        val problem =
            issue?.let {
                "<br><br><b>${TextUtils.htmlEncode(it.title)}</b><br>" +
                    TextUtils.htmlEncode(it.text.substringBefore("\n\n"))
            } ?: ""
        textView.text = title.toHtml(HtmlCompat.FROM_HTML_OPTION_TRIM_WHITESPACE)
        summaryView.text = (summary + problem).toHtml(HtmlCompat.FROM_HTML_OPTION_TRIM_WHITESPACE)
        summaryView.visibility = if (TextUtils.isEmpty(summaryView.text)) View.GONE else View.VISIBLE

        val tapIntent = issue?.contentIntent
        val helpId = issue?.helpCheckId
        if (helpId != null) {

            summaryView.setOnClickListener {
                af.shizuku.manager.knowledgebase.KnowledgebaseHelper
                    .showForCheck(summaryView.context, helpId)
            }
        } else if (tapIntent != null) {
            summaryView.setOnClickListener {
                try {
                    tapIntent.send()
                } catch (e: android.app.PendingIntent.CanceledException) {
                    Timber.w(e, "Problem card tap: intent was cancelled")
                }
            }
        } else {
            summaryView.setOnClickListener(null)
            summaryView.isClickable = false
        }
    }
}
