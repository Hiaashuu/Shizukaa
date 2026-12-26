package af.shizuku.manager.management

import af.shizuku.core.ui.AppBarActivity
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.authorization.AuthorizationManager
import af.shizuku.manager.database.ActivityLogManager
import af.shizuku.manager.databinding.AppsActivityBinding
import af.shizuku.manager.databinding.SwipeHintOverlayBinding
import af.shizuku.manager.management.AppViewHolder.Callbacks
import af.shizuku.manager.utils.HapticUtils
import af.shizuku.manager.utils.ShizukuStateMachine
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextPaint
import android.util.TypedValue
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import androidx.core.widget.doOnTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.AdapterDataObserver
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.lifecycle.Status
import rikka.recyclerview.addEdgeSpacing
import rikka.recyclerview.fixEdgeEffect
import timber.log.Timber
import java.util.Objects

open class ApplicationManagementActivity :
    AppBarActivity(),
    AppViewHolder.Callbacks {
    private val viewModel: AppsViewModel by viewModels()
    private val adapter = AppsAdapter()
    private lateinit var recyclerView: RecyclerView
    private val regroupRunnable = Runnable { viewModel.regroup() }

    private var bottomDock: AppsBottomDock? = null
    private var dockSettingAtCreate = false
    private var dockStyleAtCreate = ""
    private var firstLoad = true
    private var backCallback: androidx.activity.OnBackPressedCallback? = null
    private var swipeRightAction = "none"
    private var swipeLeftAction = "none"
    private var isFirstResume = true

    private val stateListener: (ShizukuStateMachine.State) -> Unit = { state ->
        when {
            ShizukuStateMachine.isDead() && !isFinishing -> finish()
            state == ShizukuStateMachine.State.RUNNING -> viewModel.load()
        }
    }

    override fun getLayoutId() = R.layout.apps_appbar_activity

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ShizukuStateMachine.isDead()) {
            finish()
            return
        }

        val binding = AppsActivityBinding.inflate(layoutInflater, rootView, false)
        setContentView(binding.root)

        recyclerView = binding.list
        recyclerView.isVerticalScrollBarEnabled = false

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar?.navigationIcon = wrapInCircularWell(
            androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_arrow_back_24),
        )
        toolbar?.overflowIcon = wrapInCircularWell(toolbar?.overflowIcon)
        toolbar?.setTitleTextAppearance(this, R.style.TextAppearance_OneUI_TitleLarge)

        val emptyStateView = binding.emptyStateView
        emptyStateView.setIcon(R.drawable.ic_empty_search_24)
        emptyStateView.setTitle(R.string.empty_state_title_no_results)
        emptyStateView.setDescription(R.string.empty_state_description_no_results)
        emptyStateView.hideActionButton()

        if (!ShizukuStateMachine.isRunning()) {
            emptyStateView.setTitle(R.string.empty_state_title_service_starting)
            emptyStateView.setDescription(R.string.empty_state_description_service_starting)
            emptyStateView.visibility = View.VISIBLE
        }

        backCallback =
            object : androidx.activity.OnBackPressedCallback(false) {

                override fun handleOnBackProgressed(backEvent: androidx.activity.BackEventCompat) {
                    if (!ShizukuSettings.isExpressiveAnimationsEnabled()) return

                    val p = backEvent.progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: return
                    val scale = 1f - 0.08f * p * p
                    recyclerView.scaleX = scale
                    recyclerView.scaleY = scale
                    recyclerView.alpha = 1f - 0.15f * p
                }

                override fun handleOnBackCancelled() = resetListPreview()

                override fun handleOnBackPressed() {
                    resetListPreview()
                    if (adapter.isSelectionMode) {
                        adapter.isSelectionMode = false
                        invalidateOptionsMenu()
                        val isOneUi = ShizukuSettings.isOneUiThemeEnabled()
                        val isOneHanded = ShizukuSettings.isOneHandedModeEnabled()
                        supportActionBar?.title = if (isOneUi || isOneHanded) "" else getString(R.string.home_app_management_title)
                        this.isEnabled = false
                    }
                }
            }
        backCallback?.let {
            onBackPressedDispatcher.addCallback(this, it)
        }

        adapter.setSelectionListener { inSelectionMode, selectedCount ->
            backCallback?.isEnabled = inSelectionMode
            invalidateOptionsMenu()
            bottomDock?.showSelection(inSelectionMode, selectedCount, viewModel.filterState == FilterState.HIDDEN)
            if (inSelectionMode) {
                val titleText = getString(R.string.app_management_selected_count, selectedCount)
                supportActionBar?.title = titleText
                toolbar?.title = titleText
            } else {
                val oneUi = ShizukuSettings.isOneUiThemeEnabled()
                val oneHanded = ShizukuSettings.isOneHandedModeEnabled()
                val defaultTitle = if (oneUi || oneHanded) "" else getString(R.string.home_app_management_title)
                supportActionBar?.title = defaultTitle
                toolbar?.title = defaultTitle
            }
        }

        val isOneUi = ShizukuSettings.isOneUiThemeEnabled()
        val isOneHanded = ShizukuSettings.isOneHandedModeEnabled()
        val oneUiHeader = rootView.findViewById<View>(R.id.oneui_header_container)
        val oneUiSubtitle = rootView.findViewById<TextView>(R.id.oneui_header_subtitle)

        if (isOneUi || isOneHanded) {
            oneUiHeader?.visibility = View.VISIBLE
            val screenHeight = resources.displayMetrics.heightPixels
            val minHeaderHeight = if (isOneHanded) (screenHeight * 0.16f).toInt() else 0
            oneUiHeader?.minimumHeight = minHeaderHeight
            supportActionBar?.title = ""
            toolbar?.title = ""

            viewModel.grantedCount.observe(this) { res ->

                val count = res?.data ?: return@observe
                oneUiSubtitle?.text = resources.getQuantityString(R.plurals.home_app_management_authorized_apps_count, count, count)
            }
        }

        val searchLayout = rootView.findViewById<TextInputLayout>(R.id.search_layout)
        val searchEditText = rootView.findViewById<EditText>(R.id.search_edit_text)
        val pillRadius = 28f * resources.displayMetrics.density
        val squircleRadius = 16f * resources.displayMetrics.density
        var cornerAnimator: android.animation.ValueAnimator? = null

        fun animateSearchCorners(toRadius: Float) {
            cornerAnimator?.cancel()
            val currentRadius = searchLayout.boxCornerRadiusTopStart
            if (kotlin.math.abs(currentRadius - toRadius) < 0.5f) return
            cornerAnimator =
                android.animation.ValueAnimator.ofFloat(currentRadius, toRadius).apply {
                    duration = 250L
                    interpolator =
                        androidx.interpolator.view.animation
                            .FastOutSlowInInterpolator()
                    addUpdateListener { animator ->
                        val r = animator.animatedValue as Float
                        searchLayout.setBoxCornerRadii(r, r, r, r)
                    }
                    start()
                }
        }

        searchEditText.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                af.shizuku.manager.utils.HapticUtils
                    .tick(searchEditText)
                animateSearchCorners(squircleRadius)
            } else if (searchEditText.text.isNullOrEmpty()) {
                animateSearchCorners(pillRadius)
            }
        }

        searchEditText.doOnTextChanged { text, _, _, _ ->
            val query = text?.toString() ?: ""
            viewModel.setSearch(query)
            if (query.isNotEmpty() && !searchEditText.hasFocus()) {
                animateSearchCorners(squircleRadius)
            } else if (query.isEmpty() && !searchEditText.hasFocus()) {
                animateSearchCorners(pillRadius)
            }
        }

        setUpSortChip(rootView.findViewById(R.id.chip_sort))

        val chipGroup = rootView.findViewById<ChipGroup>(R.id.filter_chip_group)
        chipGroup.setOnCheckedStateChangeListener { group, checkedIds ->
            if (checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            af.shizuku.manager.utils.HapticUtils
                .segmentTick(group)
            when (checkedIds.first()) {
                R.id.chip_all -> viewModel.setFilter(FilterState.ALL)
                R.id.chip_granted -> viewModel.setFilter(FilterState.GRANTED)
                R.id.chip_denied -> viewModel.setFilter(FilterState.DENIED)
                R.id.chip_hidden -> viewModel.setFilter(FilterState.HIDDEN)
            }
        }

        rootView.findViewById<com.google.android.material.chip.Chip>(R.id.chip_group_by_access)?.apply {
            isChecked = viewModel.groupByAccess
            with(af.shizuku.manager.utils.MotionUtils) { applySpringTouch() }
            setOnCheckedChangeListener { chip, checked ->
                af.shizuku.manager.utils.HapticUtils
                    .segmentTick(chip)
                viewModel.setGroupByAccess(checked)
            }
        }

        viewModel.packages.observe(this) {
            when (it.status) {
                Status.SUCCESS -> {
                    val data = it.data ?: emptyList()
                    adapter.updateData(data)

                    emptyStateView.setTitle(R.string.empty_state_title_no_results)
                    emptyStateView.setDescription(R.string.empty_state_description_no_results)

                    val hasData = data.isNotEmpty()
                    emptyStateView.visibility = if (hasData) View.GONE else View.VISIBLE
                    recyclerView.visibility = if (hasData) View.VISIBLE else View.GONE

                    if (firstLoad && !data.isNullOrEmpty()) {
                        firstLoad = false
                        recyclerView.scheduleLayoutAnimation()
                        maybeShowSwipeHint()
                    }
                }
                Status.ERROR -> {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        finish()
                        Toast.makeText(this, Objects.toString(it.error, "unknown"), Toast.LENGTH_SHORT).show()
                    }
                    Timber.w("load apps failed", it.error)
                }
                Status.LOADING -> {}
            }
        }

        if (ShizukuStateMachine.isRunning()) viewModel.load()

        recyclerView.adapter = adapter
        recyclerView.clipToPadding = false

        dockSettingAtCreate = ShizukuSettings.isAppsControlsAtBottom()
        dockStyleAtCreate = ShizukuSettings.getAppsDockStyle()
        if (dockSettingAtCreate) {
            val coordinator = rootView.findViewById<androidx.coordinatorlayout.widget.CoordinatorLayout>(R.id.coordinator_root)
            val controls = rootView.findViewById<View>(R.id.app_controls)
            if (coordinator != null && controls != null) {
                bottomDock = AppsBottomDock(this, coordinator, controls, recyclerView) { performSelectionAction(it) }
            }
        }

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(recyclerView) { v, insets ->
            val bars =
                insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type
                        .systemBars() or
                        androidx.core.view.WindowInsetsCompat.Type
                            .displayCutout(),
                )
            val extraBottomPadding =
                if (af.shizuku.manager.widget.FloatingNavBar
                        .isTopLevel(this)
                ) {
                    af.shizuku.manager.widget.FloatingNavBar
                        .contentClearancePx(this)
                } else {
                    (24 * resources.displayMetrics.density).toInt()
                }
            bottomDock?.place(bars.bottom)
            val dockPadding = bottomDock?.let { it.reach + (8 * resources.displayMetrics.density).toInt() } ?: 0
            v.setPadding(bars.left, 0, bars.right, maxOf(bars.bottom + extraBottomPadding, dockPadding))
            insets
        }

        recyclerView.layoutAnimation =
            AnimationUtils.loadLayoutAnimation(
                this,
                R.anim.layout_animation_slide_bottom,
            )

        recyclerView.isVerticalScrollBarEnabled = false
        recyclerView.setBackgroundColor(Color.TRANSPARENT)
        recyclerView.addItemDecoration(AppListItemDecoration(this))
        recyclerView.fixEdgeEffect()
        recyclerView.addEdgeSpacing(top = 8f, bottom = 8f, unit = TypedValue.COMPLEX_UNIT_DIP)

        adapter.registerAdapterDataObserver(
            object : AdapterDataObserver() {
                override fun onItemRangeChanged(
                    positionStart: Int,
                    itemCount: Int,
                    payload: Any?,
                ) {
                    viewModel.load(true)

                    recyclerView.removeCallbacks(regroupRunnable)
                    recyclerView.postDelayed(regroupRunnable, REGROUP_DELAY_MS)
                }

                override fun onChanged() {
                    backCallback?.isEnabled = adapter.isSelectionMode
                    if (adapter.isSelectionMode) {
                        supportActionBar?.title = getString(R.string.app_management_selected, adapter.selectedPackages.size)
                        invalidateOptionsMenu()
                    }
                }
            },
        )

        setupSwipe(recyclerView)
        ShizukuStateMachine.addListener(stateListener)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val isOneUi = ShizukuSettings.isOneUiThemeEnabled()
        val isOneHanded = ShizukuSettings.isOneHandedModeEnabled()
        if (isOneUi || isOneHanded) {
            supportActionBar?.title = ""
            toolbar?.title = ""
            setupOneUiHeaderCollapse()
        }
    }

    private fun setupOneUiHeaderCollapse() {
        val appBar = toolbarContainer ?: return
        val oneUiTitle = rootView.findViewById<TextView>(R.id.oneui_header_title)
        val oneUiSubtitle = rootView.findViewById<TextView>(R.id.oneui_header_subtitle)

        appBar.addOnOffsetChangedListener { appBarLayout, verticalOffset ->
            if (adapter.isSelectionMode) return@addOnOffsetChangedListener
            val totalScrollRange = appBarLayout.totalScrollRange
            if (totalScrollRange == 0) return@addOnOffsetChangedListener
            val fraction = kotlin.math.abs(verticalOffset).toFloat() / totalScrollRange

            if (fraction >= 0.75f) {
                if (supportActionBar?.title.isNullOrEmpty()) {
                    supportActionBar?.title = getString(R.string.home_app_management_title)
                    toolbar?.title = getString(R.string.home_app_management_title)
                }
            } else {
                if (!supportActionBar?.title.isNullOrEmpty()) {
                    supportActionBar?.title = ""
                    toolbar?.title = ""
                }
            }

            val alpha = (1f - fraction * 1.8f).coerceIn(0f, 1f)
            oneUiTitle?.alpha = alpha
            oneUiSubtitle?.alpha = alpha
        }
    }

    private val sortLabels =
        linkedMapOf(
            SortOrder.NAME_ASC to R.string.app_management_sort_a_to_z,
            SortOrder.LAST_INSTALLED to R.string.app_management_sort_last_installed,
            SortOrder.LAST_UPDATED to R.string.app_management_sort_last_updated,
            SortOrder.GRANTED_FIRST to R.string.app_management_sort_granted_first,
        )

    private var sortArrow: android.graphics.drawable.RotateDrawable? = null

    private fun setUpSortChip(chip: com.google.android.material.chip.Chip) {
        sortArrow =
            android.graphics.drawable.RotateDrawable().apply {
                drawable =
                    androidx.core.content.ContextCompat
                        .getDrawable(this@ApplicationManagementActivity, R.drawable.ic_outline_arrow_downward_24)
                fromDegrees = 0f
                toDegrees = 180f
                level = if (viewModel.sortReversed) 10000 else 0
            }
        chip.chipIcon = sortArrow
        with(af.shizuku.manager.utils.MotionUtils) { chip.applySpringTouch() }
        val open = { _: View ->
            af.shizuku.manager.utils.HapticUtils
                .tap(chip)
            showSortMenu(chip)
        }
        chip.setOnClickListener(open)
        chip.setOnCloseIconClickListener(open)
        updateSortChip(chip, animate = false)
    }

    private fun showSortMenu(chip: com.google.android.material.chip.Chip) {
        val popup = androidx.appcompat.widget.PopupMenu(this, chip)
        sortLabels.entries.forEachIndexed { i, (order, label) ->
            popup.menu
                .add(1, i, i, label)
                .setCheckable(true)
                .isChecked = order == viewModel.sortOrder
        }
        popup.menu.setGroupCheckable(1, true, true)
        popup.menu
            .add(2, REVERSE_ITEM, sortLabels.size, R.string.app_management_sort_reverse)
            .setCheckable(true)
            .isChecked = viewModel.sortReversed
        popup.setOnMenuItemClickListener { item ->
            af.shizuku.manager.utils.HapticUtils
                .segmentTick(chip)
            if (item.itemId == REVERSE_ITEM) {
                viewModel.setSortReversed(!viewModel.sortReversed)
            } else {
                viewModel.setSortOrder(sortLabels.keys.elementAt(item.itemId))
            }
            updateSortChip(chip, animate = true)
            true
        }
        popup.show()
    }

    private fun updateSortChip(
        chip: com.google.android.material.chip.Chip,
        animate: Boolean,
    ) {
        val label = getString(sortLabels.getValue(viewModel.sortOrder))
        chip.text = label
        chip.contentDescription =
            getString(
                if (viewModel.sortReversed) R.string.app_management_sort_chip_cd_reversed else R.string.app_management_sort_chip_cd,
                label,
            )
        androidx.appcompat.widget.TooltipCompat
            .setTooltipText(chip, chip.contentDescription)
        val arrow = sortArrow ?: return
        val target = if (viewModel.sortReversed) 10000 else 0
        val duration = ShizukuSettings.scaledAnimationDuration(250)
        if (!animate || duration <= 0L) {
            arrow.level = target
            return
        }
        android.animation.ValueAnimator.ofInt(arrow.level, target).apply {
            this.duration = duration
            interpolator = af.shizuku.manager.utils.MotionUtils.EMPHASIZED_DECELERATE
            addUpdateListener { arrow.level = it.animatedValue as Int }
            start()
        }
    }

    private fun resetListPreview() {
        recyclerView.scaleX = 1f
        recyclerView.scaleY = 1f
        recyclerView.alpha = 1f
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (adapter.isSelectionMode) {
            menu.add(0, 10, 0, R.string.app_management_bulk_select_all).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            menu.add(0, 11, 0, R.string.app_management_bulk_grant).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            menu.add(0, 12, 0, R.string.app_management_bulk_revoke).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)

            if (viewModel.filterState == FilterState.HIDDEN) {
                menu.add(0, 14, 0, R.string.app_management_undo).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            } else {
                menu.add(0, 13, 0, R.string.app_management_bulk_hide).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            }
            return true
        }
        menuInflater.inflate(R.menu.apps_management_menu, menu)
        menu.findItem(R.id.action_hidden_apps)?.isVisible = false
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i)
            if (item.icon != null) {
                item.icon = wrapInCircularWell(item.icon)
            }
        }
        return true
    }

    private fun wrapInCircularWell(source: android.graphics.drawable.Drawable?): android.graphics.drawable.Drawable? {
        val icon = source?.mutate() ?: return null
        val d = resources.displayMetrics.density
        val circleBg = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(
                com.google.android.material.color.MaterialColors.getColor(
                    this@ApplicationManagementActivity,
                    com.google.android.material.R.attr.colorSurfaceContainerHighest,
                    android.graphics.Color.DKGRAY,
                ),
            )
        }
        icon.setTint(
            com.google.android.material.color.MaterialColors.getColor(
                this@ApplicationManagementActivity,
                com.google.android.material.R.attr.colorOnSurface,
                android.graphics.Color.WHITE,
            ),
        )
        val inset = (8 * d).toInt()
        val sz = (38 * d).toInt()
        return android.graphics.drawable.LayerDrawable(arrayOf(circleBg, icon)).apply {
            setLayerInset(1, inset, inset, inset, inset)
            setBounds(0, 0, sz, sz)
        }
    }

    private fun bulkSetAuthorized(grant: Boolean) {
        val targets =
            adapter.selectedPackages.toList().mapNotNull { pkg ->
                viewModel.packages.value
                    ?.data
                    ?.find { it.packageName == pkg }
                    ?.applicationInfo
                    ?.uid
                    ?.let { uid -> pkg to uid }
            }
        adapter.isSelectionMode = false
        lifecycleScope.launch(Dispatchers.IO) {
            var failed = 0

            val changed = mutableListOf<Pair<String, Int>>()
            for ((pkg, uid) in targets) {
                runCatching {
                    val was = AuthorizationManager.granted(pkg, uid)
                    if (was == grant) return@runCatching
                    if (grant) AuthorizationManager.grant(pkg, uid) else AuthorizationManager.revoke(pkg, uid)
                    changed += pkg to uid
                }.onFailure { failed++ }
            }
            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed) return@withContext
                if (failed > 0) {
                    Toast.makeText(this@ApplicationManagementActivity, getString(R.string.toast_operation_failed), Toast.LENGTH_SHORT).show()
                }
                viewModel.load()
                if (changed.isEmpty()) return@withContext
                val msg =
                    resources.getQuantityString(
                        if (grant) R.plurals.app_management_bulk_allowed else R.plurals.app_management_bulk_denied,
                        changed.size,
                        changed.size,
                    )
                af.shizuku.manager.app.SnackbarHelper.show(
                    context = this@ApplicationManagementActivity,
                    view = rootView,
                    msg = msg,
                    duration = Snackbar.LENGTH_LONG,
                    actionText = getString(R.string.app_management_undo),
                    action = { undoBulkSetAuthorized(changed, grant) },
                )
            }
        }
    }

    private fun undoBulkSetAuthorized(
        changed: List<Pair<String, Int>>,
        granted: Boolean,
    ) {
        lifecycleScope.launch(Dispatchers.IO) {
            for ((pkg, uid) in changed) {
                runCatching {
                    if (granted) AuthorizationManager.revoke(pkg, uid) else AuthorizationManager.grant(pkg, uid)
                }
            }
            withContext(Dispatchers.Main) {
                if (!isFinishing && !isDestroyed) viewModel.load()
            }
        }
    }

    private fun performSelectionAction(id: Int) {
        when (id) {
            10 -> {
                viewModel.packages.value
                    ?.data
                    ?.map { it.packageName }
                    ?.let { adapter.selectAll(it) }
            }
            11 -> bulkSetAuthorized(grant = true)
            12 -> bulkSetAuthorized(grant = false)
            13 -> {
                adapter.selectedPackages.toList().forEach { viewModel.hidePackage(it) }
                adapter.isSelectionMode = false
                viewModel.load()
            }
            14 -> {
                adapter.selectedPackages.toList().forEach { viewModel.unhidePackage(it) }
                adapter.isSelectionMode = false
                viewModel.load()
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (adapter.isSelectionMode) {
            when (item.itemId) {
                10, 11, 12, 13, 14 -> performSelectionAction(item.itemId)
                android.R.id.home -> {
                    adapter.isSelectionMode = false
                    backCallback?.isEnabled = false
                    invalidateOptionsMenu()
                    val isOneUi = ShizukuSettings.isOneUiThemeEnabled()
                    val isOneHanded = ShizukuSettings.isOneHandedModeEnabled()
                    supportActionBar?.title = if (isOneUi || isOneHanded) "" else getString(R.string.home_app_management_title)
                }
            }
            return true
        }
        return when (item.itemId) {
            android.R.id.home -> {
                finishAfterTransition()
                true
            }
            R.id.action_swipe_hint -> {
                showSwipeHint()
                true
            }
            R.id.action_select_multiple -> {
                adapter.isSelectionMode = true
                true
            }
            R.id.action_root_compat -> {
                startActivity(Intent(this, af.shizuku.manager.settings.RootCompatibilityActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onHideApp(packageName: String) {
        if (viewModel.filterState == FilterState.HIDDEN) {
            viewModel.unhidePackage(packageName)
            af.shizuku.manager.app.SnackbarHelper.show(
                context = this,
                view = rootView,
                msg = getString(R.string.app_management_undo),
                duration = Snackbar.LENGTH_LONG,
            )
            viewModel.load()
        } else {
            viewModel.hidePackage(packageName)
            af.shizuku.manager.app.SnackbarHelper.show(
                context = this,
                view = rootView,
                msg = getString(R.string.app_management_hidden),
                duration = Snackbar.LENGTH_LONG,
                actionText = getString(R.string.app_management_undo),
                action = {
                    viewModel.unhidePackage(packageName)
                    viewModel.load()
                },
            )
        }
    }

    private val swipePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val swipeBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val swipeTextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    private val swipeRect = RectF()
    private val swipeBadgeRect = RectF()

    private class SwipeVisual(
        val bgColor: Int,
        val onColor: Int,
        val icon: android.graphics.drawable.Drawable?,
        val label: String,
    )

    private val swipeVisuals = HashMap<String, SwipeVisual>()

    private fun swipeVisual(
        v: View,
        action: String,
    ): SwipeVisual =
        swipeVisuals.getOrPut(action) {
            val spec = SwipeActionStyle.of(action)
            val onColor = MaterialColors.getColor(v, spec.role.onContainerAttr)
            SwipeVisual(
                bgColor = MaterialColors.getColor(v, spec.role.containerAttr),
                onColor = onColor,
                icon = AppCompatResources.getDrawable(this, spec.iconRes)?.mutate()?.apply { setTint(onColor) },
                label = getString(spec.labelRes),
            )
        }

    private val swipeBadgePop = androidx.dynamicanimation.animation.FloatValueHolder(1f)
    private var swipeBadgeSpring: androidx.dynamicanimation.animation.SpringAnimation? = null

    private fun springSwipeBadge(
        rv: RecyclerView,
        target: Float,
    ) {
        val scale = ShizukuSettings.getAnimationDurationScale()
        if (scale <= 0f) {
            swipeBadgeSpring?.cancel()
            swipeBadgePop.value = target
            rv.invalidate()
            return
        }
        val anim =
            swipeBadgeSpring ?: androidx.dynamicanimation.animation
                .SpringAnimation(swipeBadgePop)
                .setSpring(androidx.dynamicanimation.animation.SpringForce())

                .setMinimumVisibleChange(androidx.dynamicanimation.animation.DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
                .addUpdateListener { _, _, _ -> rv.invalidate() }
                .also { swipeBadgeSpring = it }
        val force =
            af.shizuku.manager.utils.MotionUtils
                .spring(this, com.google.android.material.R.attr.motionSpringFastSpatial)
        anim.spring.setStiffness(force.stiffness / (scale * scale)).setDampingRatio(force.dampingRatio)
        anim.animateToFinalPosition(target)
    }

    private fun setupSwipe(rv: RecyclerView) {
        swipeRightAction = ShizukuSettings.getSwipeRightAction()
        swipeLeftAction = ShizukuSettings.getSwipeLeftAction()

        val cb =
            object : ItemTouchHelper.SimpleCallback(
                0,
                ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            ) {
                private var thresholdActivated = false

                override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float = SwipeActionStyle.THRESHOLD

                override fun getSwipeEscapeVelocity(defaultValue: Float): Float = defaultValue * 1.4f

                override fun getSwipeVelocityThreshold(defaultValue: Float): Float = defaultValue * 0.8f

                override fun getSwipeDirs(
                    r: RecyclerView,
                    vh: RecyclerView.ViewHolder,
                ): Int {
                    if (vh !is AppViewHolder) return 0
                    if (!ShizukuSettings.isSwipeGesturesEnabled()) return 0
                    var dirs = 0
                    if (swipeRightAction != "none") dirs = dirs or ItemTouchHelper.RIGHT
                    if (swipeLeftAction != "none") dirs = dirs or ItemTouchHelper.LEFT
                    return dirs
                }

                override fun onMove(
                    r: RecyclerView,
                    v: RecyclerView.ViewHolder,
                    t: RecyclerView.ViewHolder,
                ) = false

                override fun onSwiped(
                    vh: RecyclerView.ViewHolder,
                    direction: Int,
                ) {
                    thresholdActivated = false

                    val pos = vh.adapterPosition
                    val items = adapter.getItems<Any>()
                    val item = items.getOrNull(pos) as? PackageInfo
                    adapter.notifyItemChanged(pos)
                    item ?: return

                    val action = if (direction == ItemTouchHelper.RIGHT) swipeRightAction else swipeLeftAction
                    handleSwipeAction(item, action, vh.itemView)
                }

                override fun onChildDraw(
                    c: Canvas,
                    rv: RecyclerView,
                    vh: RecyclerView.ViewHolder,
                    dX: Float,
                    dY: Float,
                    actionState: Int,
                    isCurrentlyActive: Boolean,
                ) {
                    val v = vh.itemView
                    val action = if (dX > 0) swipeRightAction else swipeLeftAction

                    val cardInset = 16f * rv.resources.displayMetrics.density
                    val saveCount = c.save()
                    c.clipRect(
                        maxOf(v.left.toFloat(), cardInset),
                        v.top.toFloat(),
                        minOf(v.right.toFloat(), rv.width - cardInset),
                        v.bottom.toFloat(),
                    )
                    if (action != "none") {
                        val threshold = SwipeActionStyle.THRESHOLD * v.width
                        val absDx = kotlin.math.abs(dX)
                        val pastThreshold = absDx >= threshold

                        if (isCurrentlyActive) {
                            if (pastThreshold && !thresholdActivated) {
                                thresholdActivated = true
                                HapticUtils.gestureThreshold(v)
                                springSwipeBadge(rv, BADGE_POP)
                            } else if (!pastThreshold && thresholdActivated) {
                                thresholdActivated = false
                                HapticUtils.gestureThresholdRelease(v)
                                springSwipeBadge(rv, 1f)
                            }
                        } else if (thresholdActivated) {
                            thresholdActivated = false
                            springSwipeBadge(rv, 1f)
                        }

                        drawSwipeBackground(c, v, dX, action, pastThreshold)
                    }
                    super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
                    c.restoreToCount(saveCount)
                }
            }
        ItemTouchHelper(cb).attachToRecyclerView(rv)
    }

    internal fun handleSwipeAction(
        item: PackageInfo,
        action: String,
        itemView: View,
    ) {
        val opts =
            ActivityOptions
                .makeCustomAnimation(
                    this,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                ).toBundle()

        val appLabel = item.applicationInfo?.loadLabel(packageManager)?.toString() ?: item.packageName
        ActivityLogManager.log(appLabel, item.packageName, "Swipe: $action")

        when (action) {
            "none" -> HapticUtils.error(itemView)
            "toggle_permission" -> Unit
            else -> HapticUtils.success(itemView)
        }

        when (action) {
            "open_app" -> {
                val intent = packageManager.getLaunchIntentForPackage(item.packageName)
                if (intent != null) {
                    startActivity(intent, opts)
                } else {
                    af.shizuku.manager.app.SnackbarHelper
                        .show(this, findViewById(android.R.id.content), getString(R.string.app_management_no_launcher))
                }
            }
            "app_info" ->
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", item.packageName, null),
                    ),
                    opts,
                )
            "toggle_permission" -> {
                val uid = item.applicationInfo?.uid ?: return

                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (AuthorizationManager.granted(item.packageName, uid)) {
                            AuthorizationManager.revoke(item.packageName, uid)
                        } else {
                            AuthorizationManager.grant(item.packageName, uid)
                        }
                        withContext(Dispatchers.Main) {
                            HapticUtils.success(itemView)
                            val items = adapter.getItems<Any>()
                            val pos =
                                items.indexOfFirst {
                                    it is PackageInfo && it.packageName == item.packageName
                                }
                            if (pos >= 0) adapter.notifyItemChanged(pos, Any())
                            adapter.notifyItemChanged(0)
                        }
                    } catch (_: SecurityException) {
                        withContext(Dispatchers.Main) {
                            HapticUtils.error(itemView)
                            Toast
                                .makeText(
                                    this@ApplicationManagementActivity,
                                    R.string.app_management_dialog_adb_is_limited_title,
                                    Toast.LENGTH_SHORT,
                                ).show()
                        }
                    }
                }
            }
            "hide_from_list" -> onHideApp(item.packageName)
        }
    }

    private fun drawSwipeBackground(
        c: Canvas,
        v: android.view.View,
        dX: Float,
        action: String,
        isPastThreshold: Boolean = false,
    ) {
        val absDx = kotlin.math.abs(dX)
        if (absDx < 4f) return

        val visual = swipeVisual(v, action)
        val bgColor = visual.bgColor
        val onColor = visual.onColor
        val density = resources.displayMetrics.density
        val threshold = SwipeActionStyle.THRESHOLD * v.width
        val progress = (absDx / threshold).coerceIn(0f, 1f)

        val cornerRadius =
            af.shizuku.manager.utils.CornerScale
                .scaled(16f) * density
        swipePaint.color = bgColor
        if (dX > 0) {
            swipeRect.set(v.left.toFloat(), v.top.toFloat() + 2f * density, v.left + dX, v.bottom.toFloat() - 2f * density)
        } else {
            swipeRect.set(v.right + dX, v.top.toFloat() + 2f * density, v.right.toFloat(), v.bottom.toFloat() - 2f * density)
        }
        c.drawRoundRect(swipeRect, cornerRadius, cornerRadius, swipePaint)

        val scale = (0.75f + 0.25f * progress) * swipeBadgePop.value
        val badgeSize = 44f * density * scale
        val iconSize = 24f * density * scale
        val centerY = v.top + v.height / 2f
        val margin = 20f * density

        val icon = visual.icon
        icon?.alpha = (255 * (0.35f + 0.65f * progress)).toInt()

        val label = visual.label
        swipeTextPaint.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics)
        val textBaseline = centerY - (swipeTextPaint.descent() + swipeTextPaint.ascent()) / 2f

        if (dX > 0) {
            val badgeCenterX =
                if (absDx < margin * 2 + badgeSize) {
                    v.left + absDx / 2f
                } else {
                    v.left + margin + badgeSize / 2f
                }
            swipeBadgeRect.set(
                badgeCenterX - badgeSize / 2f,
                centerY - badgeSize / 2f,
                badgeCenterX + badgeSize / 2f,
                centerY + badgeSize / 2f,
            )
            swipeBadgePaint.color = ColorUtils.setAlphaComponent(onColor, if (isPastThreshold) 50 else 25)
            c.drawRoundRect(swipeBadgeRect, badgeSize / 2f, badgeSize / 2f, swipeBadgePaint)

            icon?.setBounds(
                (badgeCenterX - iconSize / 2f).toInt(),
                (centerY - iconSize / 2f).toInt(),
                (badgeCenterX + iconSize / 2f).toInt(),
                (centerY + iconSize / 2f).toInt(),
            )
            icon?.draw(c)

            if (isPastThreshold) {
                swipeTextPaint.color = onColor
                val textX = badgeCenterX + badgeSize / 2f + 12f * density
                if (textX + swipeTextPaint.measureText(label) < v.left + dX - 8f * density) {
                    c.drawText(label, textX, textBaseline, swipeTextPaint)
                }
            }
        } else {
            val badgeCenterX =
                if (absDx < margin * 2 + badgeSize) {
                    v.right - absDx / 2f
                } else {
                    v.right - margin - badgeSize / 2f
                }
            swipeBadgeRect.set(
                badgeCenterX - badgeSize / 2f,
                centerY - badgeSize / 2f,
                badgeCenterX + badgeSize / 2f,
                centerY + badgeSize / 2f,
            )
            swipeBadgePaint.color = ColorUtils.setAlphaComponent(onColor, if (isPastThreshold) 50 else 25)
            c.drawRoundRect(swipeBadgeRect, badgeSize / 2f, badgeSize / 2f, swipeBadgePaint)

            icon?.setBounds(
                (badgeCenterX - iconSize / 2f).toInt(),
                (centerY - iconSize / 2f).toInt(),
                (badgeCenterX + iconSize / 2f).toInt(),
                (centerY + iconSize / 2f).toInt(),
            )
            icon?.draw(c)

            if (isPastThreshold) {
                swipeTextPaint.color = onColor
                val textWidth = swipeTextPaint.measureText(label)
                val textX = badgeCenterX - badgeSize / 2f - 12f * density - textWidth
                if (textX > v.right + dX + 8f * density) {
                    c.drawText(label, textX, textBaseline, swipeTextPaint)
                }
            }
        }
    }

    private var swipeHintOverlay: View? = null

    private fun maybeShowSwipeHint() {
        val prefs = getSharedPreferences("app_management_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("swipe_hint_shown", false)) return
        prefs.edit().putBoolean("swipe_hint_shown", true).apply()
        recyclerView.postDelayed({ if (!isFinishing) showSwipeHint() }, 500)
    }

    private fun showSwipeHint() {
        if (swipeHintOverlay != null) return

        val hintBinding = SwipeHintOverlayBinding.inflate(layoutInflater, rootView as ViewGroup, false)
        val hint = hintBinding.root
        swipeHintOverlay = hint
        (rootView as ViewGroup).addView(hint)

        val rightConfig = SwipeActionStyle.of(swipeRightAction)
        val leftConfig = SwipeActionStyle.of(swipeLeftAction)

        val rightBgColor = MaterialColors.getColor(hint, rightConfig.role.containerAttr)
        val rightOnColor = MaterialColors.getColor(hint, rightConfig.role.onContainerAttr)
        val leftBgColor = MaterialColors.getColor(hint, leftConfig.role.containerAttr)
        val leftOnColor = MaterialColors.getColor(hint, leftConfig.role.onContainerAttr)

        hintBinding.hintTextRight.text = getString(rightConfig.labelRes)
        hintBinding.hintIconRight.setImageResource(rightConfig.iconRes)
        hintBinding.hintIconRight.imageTintList = ColorStateList.valueOf(rightOnColor)
        hintBinding.hintIconRight.background =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(rightBgColor)
            }

        hintBinding.hintTextLeft.text = getString(leftConfig.labelRes)
        hintBinding.hintIconLeft.setImageResource(leftConfig.iconRes)
        hintBinding.hintIconLeft.imageTintList = ColorStateList.valueOf(leftOnColor)
        hintBinding.hintIconLeft.background =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(leftBgColor)
            }

        val card = hintBinding.hintCard
        card.alpha = 0f
        hintBinding.hintScrim.alpha = 0f

        var isDismissing = false
        var hintBackCallback: androidx.activity.OnBackPressedCallback? = null

        fun dismissHint() {
            if (isDismissing) return
            isDismissing = true
            hintBackCallback?.remove()
            hintBinding.hintScrim
                .animate()
                .alpha(0f)
                .setDuration(ShizukuSettings.scaledAnimationDuration(200))
                .start()
            card
                .animate()
                .translationY(card.height.toFloat() + dpToPx(32f))
                .alpha(0f)
                .setDuration(ShizukuSettings.scaledAnimationDuration(260))
                .setInterpolator(af.shizuku.manager.utils.MotionUtils.EMPHASIZED_ACCELERATE)
                .withEndAction {
                    (hint.parent as? ViewGroup)?.removeView(hint)
                    if (swipeHintOverlay === hint) swipeHintOverlay = null
                }.start()
        }

        hintBackCallback =
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    dismissHint()
                }
            }.also {
                onBackPressedDispatcher.addCallback(this, it)
            }

        card.doOnLayout {
            hintBinding.hintScrim
                .animate()
                .alpha(1f)
                .setDuration(ShizukuSettings.scaledAnimationDuration(250))
                .start()

            card.translationY = (card.height + dpToPx(32f)).coerceAtLeast(dpToPx(240f))
            card
                .animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(ShizukuSettings.scaledAnimationDuration(380))
                .setInterpolator(af.shizuku.manager.utils.MotionUtils.EMPHASIZED_DECELERATE)
                .start()

            val iconRight = hintBinding.hintIconRight
            iconRight.postDelayed({
                if (swipeHintOverlay == null) return@postDelayed
                iconRight
                    .animate()
                    .translationX(dpToPx(16f))
                    .setDuration(ShizukuSettings.scaledAnimationDuration(300))
                    .setInterpolator(af.shizuku.manager.utils.MotionUtils.EMPHASIZED_DECELERATE)
                    .withEndAction {
                        iconRight
                            .animate()
                            .translationX(0f)
                            .setDuration(ShizukuSettings.scaledAnimationDuration(200))
                            .setInterpolator(af.shizuku.manager.utils.MotionUtils.STANDARD)
                            .start()
                    }.start()
            }, 450)

            val iconLeft = hintBinding.hintIconLeft
            iconLeft.postDelayed({
                if (swipeHintOverlay == null) return@postDelayed
                iconLeft
                    .animate()
                    .translationX(-dpToPx(16f))
                    .setDuration(ShizukuSettings.scaledAnimationDuration(300))
                    .setInterpolator(af.shizuku.manager.utils.MotionUtils.EMPHASIZED_DECELERATE)
                    .withEndAction {
                        iconLeft
                            .animate()
                            .translationX(0f)
                            .setDuration(ShizukuSettings.scaledAnimationDuration(200))
                            .setInterpolator(af.shizuku.manager.utils.MotionUtils.STANDARD)
                            .start()
                    }.start()
            }, 850)
        }

        hintBinding.hintScrim.setOnClickListener { dismissHint() }
        hintBinding.hintCard.setOnClickListener {  }
        hintBinding.hintButtonClose.setOnClickListener { dismissHint() }
        hintBinding.hintButtonGotIt.setOnClickListener { dismissHint() }
        hintBinding.hintButtonSettings.setOnClickListener {
            dismissHint()
            val intent =
                Intent(this, af.shizuku.manager.settings.SettingsActivity::class.java).apply {
                    putExtra("highlight_key", "category_app_interactions")
                }
            startActivity(intent)
        }
    }

    private fun dpToPx(dp: Float) = dp * resources.displayMetrics.density

    override fun onDestroy() {
        if (::recyclerView.isInitialized) recyclerView.removeCallbacks(regroupRunnable)
        ShizukuStateMachine.removeListener(stateListener)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()

        if (ShizukuSettings.isAppsControlsAtBottom() != dockSettingAtCreate ||
            (dockSettingAtCreate && ShizukuSettings.getAppsDockStyle() != dockStyleAtCreate)
        ) {
            recreate()
            return
        }

        if (isFirstResume) {
            isFirstResume = false
        } else {
            viewModel.refresh()
            adapter.notifyDataSetChanged()
        }

        swipeRightAction = ShizukuSettings.getSwipeRightAction()
        swipeLeftAction = ShizukuSettings.getSwipeLeftAction()
        androidx.core.view.ViewCompat
            .requestApplyInsets(recyclerView)
    }
}

class AppListItemDecoration(
    context: Context,
) : af.shizuku.manager.widget.M3ECardItemDecoration(context) {

    override val cardMargin: Float = 16f * density

    private val dividerInset = 80f * density

    override fun shouldDecorate(view: View): Boolean {

        return view !is com.google.android.material.card.MaterialCardView &&
            view.id != af.shizuku.manager.R.id.app_list_section_header
    }

    override fun shouldDrawDivider(
        parent: RecyclerView,
        index: Int,
        count: Int,
    ): Boolean {
        for (i in index + 1 until count) {
            val next = parent.getChildAt(i) ?: continue
            if (next.visibility != View.VISIBLE) continue
            return shouldDecorate(next)
        }
        return false
    }

    override fun getDividerInset(view: View): Float = dividerInset

    override fun getDividerEndInset(view: View): Float = 16f * density
}

private const val REGROUP_DELAY_MS = 1200L

private const val BADGE_POP = 1.15f

private const val REVERSE_ITEM = 100
