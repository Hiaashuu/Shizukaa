package af.shizuku.manager.home

import af.shizuku.manager.R
import af.shizuku.manager.authorization.AuthorizationManager
import af.shizuku.manager.databinding.HomeItemContainerBinding
import af.shizuku.manager.databinding.HomeManageAppsItemBinding
import af.shizuku.manager.ktx.startWithSceneTransition
import af.shizuku.manager.management.ApplicationManagementActivity
import af.shizuku.manager.model.ServiceStatus
import af.shizuku.manager.utils.HapticUtils
import af.shizuku.manager.utils.IconStyleHelper
import af.shizuku.manager.utils.MotionUtils.applySpringTouch
import android.content.Intent
import android.content.pm.PackageInfo
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.transition.TransitionManager
import com.google.android.material.materialswitch.MaterialSwitch
import rikka.core.content.asActivity
import rikka.recyclerview.BaseViewHolder
import rikka.recyclerview.BaseViewHolder.Creator
import java.util.concurrent.Executors

class ManageAppsViewHolder(
    private val binding: HomeManageAppsItemBinding,
    root: View,
) : BaseViewHolder<Pair<ServiceStatus, Int?>>(root),
    View.OnClickListener {
    companion object {
        private val executor = Executors.newSingleThreadExecutor()
        private val mainHandler = Handler(Looper.getMainLooper())

        val CREATOR =
            Creator<Pair<ServiceStatus, Int?>> { inflater: LayoutInflater, parent: ViewGroup? ->
                val outer = HomeItemContainerBinding.inflate(inflater, parent, false)
                val inner = HomeManageAppsItemBinding.inflate(inflater, outer.cardContent, true)
                ManageAppsViewHolder(inner, outer.root)
            }
    }

    private var isExpanded = false

    init {
        root.setOnClickListener(this)
        root.applySpringTouch()
    }

    private inline val title get() = binding.text1
    private inline val summary get() = binding.text2
    private inline val iconView get() = binding.icon
    private inline val expandBtn get() = binding.btnExpandApps
    private inline val expandContainer get() = binding.appsExpandContainer
    private inline val appsListContainer get() = binding.appsListContainer
    private inline val openFullBtn get() = binding.btnOpenAppManagement
    private val originalIcon = binding.icon.drawable

    override fun onBind() {
        val context = itemView.context
        (itemView as? com.google.android.material.card.MaterialCardView)?.let {
            af.shizuku.manager.utils.CardBorder
                .apply(it)
        }
        IconStyleHelper.applyToCardIcon(iconView, originalIcon, "home_manage_apps")

        openFullBtn.isSelected = true
        binding.btnOpenDebloater.isSelected = true
        openFullBtn.setOnClickListener { onClick(it) }
        binding.btnOpenDebloater.setOnClickListener { v ->
            val activity = v.context.asActivity<android.app.Activity>() ?: return@setOnClickListener
            activity.startWithSceneTransition(
                Intent(activity, af.shizuku.manager.debloat.AppDebloaterActivity::class.java),
            )
        }

        if (!data.first.isRunning) {
            itemView.isEnabled = false
            isExpanded = false
            expandBtn.visibility = View.GONE
            expandContainer.visibility = View.GONE
            title.setText(R.string.home_app_management_title)
            summary.text =
                context.getString(
                    R.string.home_status_service_not_running,
                    context.getString(R.string.app_name),
                )
        } else {
            itemView.isEnabled = true
            expandBtn.visibility = View.VISIBLE
            expandBtn.rotation = if (isExpanded) 180f else 0f
            expandContainer.visibility = if (isExpanded) View.VISIBLE else View.GONE
            expandBtn.setOnClickListener {
                HapticUtils.segmentTick(it)
                isExpanded = !isExpanded
                (itemView.parent as? ViewGroup)?.let { parent ->
                    TransitionManager.beginDelayedTransition(parent)
                }
                expandContainer.visibility = if (isExpanded) View.VISIBLE else View.GONE
                expandBtn.animate()
                    .rotation(if (isExpanded) 180f else 0f)
                    .setDuration(af.shizuku.manager.ShizukuSettings.scaledAnimationDuration(200))
                    .start()
                if (isExpanded) {
                    loadInlineApps()
                }
            }
            if (isExpanded) {
                loadInlineApps()
            }

            val count = data.second
            title.text =
                if (count == null) {
                    context.getString(R.string.home_app_management_title)
                } else {
                    context.resources.getQuantityString(
                        R.plurals.home_app_management_authorized_apps_count,
                        count,
                        count,
                    )
                }
            summary.text = context.getString(R.string.home_app_management_view_authorized_apps)
        }
    }

    private data class InlineAppRow(
        val packageName: String,
        val uid: Int,
        val label: String,
        val icon: Drawable?,
        val granted: Boolean,
    )

    private fun loadInlineApps() {
        val context = itemView.context
        val pm = context.packageManager
        executor.execute {
            val packages: List<PackageInfo> =
                runCatching { AuthorizationManager.getPackages() }.getOrDefault(emptyList())
            val rows =
                packages.mapNotNull { pi ->
                    val appInfo = pi.applicationInfo ?: return@mapNotNull null
                    val granted = runCatching { AuthorizationManager.granted(pi.packageName, appInfo.uid) }.getOrDefault(false)
                    val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(pi.packageName)
                    val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()
                    InlineAppRow(pi.packageName, appInfo.uid, label, icon, granted)
                }.sortedWith(compareByDescending<InlineAppRow> { it.granted }.thenBy { it.label.lowercase() })

            mainHandler.post {
                if (!isExpanded || !data.first.isRunning) return@post
                renderInlineApps(rows)
            }
        }
    }

    private fun renderInlineApps(rows: List<InlineAppRow>) {
        val context = itemView.context
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        appsListContainer.removeAllViews()

        if (rows.isEmpty()) {
            val emptyTv =
                TextView(context).apply {
                    text = context.getString(R.string.app_management_empty)
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                    alpha = 0.7f
                    setPadding(0, dp(4), 0, dp(4))
                }
            appsListContainer.addView(emptyTv)
            return
        }

        val maxRows = rows.take(12)
        for (row in maxRows) {
            val rowLayout =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams =
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply {
                            bottomMargin = dp(4)
                        }
                    setPadding(0, dp(4), 0, dp(4))
                }

            val iv =
                ImageView(context).apply {
                    layoutParams =
                        LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                            marginEnd = dp(12)
                        }
                    if (row.icon != null) setImageDrawable(row.icon)
                }

            val tv =
                TextView(context).apply {
                    layoutParams =
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(8)
                        }
                    text = row.label
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                }

            val sw =
                MaterialSwitch(context).apply {
                    isChecked = row.granted
                    setOnCheckedChangeListener { buttonView, isChecked ->
                        HapticUtils.toggleOn(buttonView)
                        executor.execute {
                            runCatching {
                                if (isChecked) {
                                    AuthorizationManager.grant(row.packageName, row.uid)
                                } else {
                                    AuthorizationManager.revoke(row.packageName, row.uid)
                                }
                            }
                            val newGranted =
                                runCatching {
                                    AuthorizationManager.getPackages().count { pi ->
                                        val ai = pi.applicationInfo ?: return@count false
                                        AuthorizationManager.granted(pi.packageName, ai.uid)
                                    }
                                }.getOrNull()
                            mainHandler.post {
                                if (newGranted != null) {
                                    title.text =
                                        context.resources.getQuantityString(
                                            R.plurals.home_app_management_authorized_apps_count,
                                            newGranted,
                                            newGranted,
                                        )
                                }
                            }
                        }
                    }
                }

            rowLayout.addView(iv)
            rowLayout.addView(tv)
            rowLayout.addView(sw)
            appsListContainer.addView(rowLayout)
        }
    }

    override fun onClick(v: View) {
        val activity = v.context.asActivity<android.app.Activity>() ?: return
        activity.startWithSceneTransition(
            Intent(activity, ApplicationManagementActivity::class.java),
        )
    }
}
