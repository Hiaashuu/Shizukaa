package af.shizuku.manager.debloat

import af.shizuku.manager.R
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppDebloaterScreen(
    apps: List<AppDebloaterEngine.DebloatApp>,
    isLoading: Boolean,
    isBusy: Boolean,
    serviceReady: Boolean,
    searchQuery: String,
    showCritical: Boolean,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleShowCritical: (Boolean) -> Unit,
    onDisableApp: (AppDebloaterEngine.DebloatApp) -> Unit,
    onEnableApp: (AppDebloaterEngine.DebloatApp) -> Unit,
    onUninstallApp: (AppDebloaterEngine.DebloatApp) -> Unit,
    onReinstallApp: (AppDebloaterEngine.DebloatApp) -> Unit,
    onRestoreAll: (List<AppDebloaterEngine.DebloatApp>) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    var pendingAction by remember { mutableStateOf<Pair<AppDebloaterEngine.DebloatApp, String>?>(null) }
    var showRestoreAllDialog by remember { mutableStateOf(false) }

    val filteredBySearch = remember(apps, searchQuery, showCritical) {
        apps.filter { app ->
            val matchesSearch = searchQuery.isBlank() ||
                app.label.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            val matchesSafety = showCritical || app.riskTier != AppDebloaterEngine.RiskTier.CRITICAL
            matchesSearch && matchesSafety
        }
    }

    val systemApps = remember(filteredBySearch) {
        filteredBySearch.filter { it.isSystemApp && it.isInstalled && it.isEnabled && it.recordedAction == null }
    }
    val userApps = remember(filteredBySearch) {
        filteredBySearch.filter { !it.isSystemApp && it.isInstalled && it.isEnabled && it.recordedAction == null }
    }
    val removedApps = remember(filteredBySearch) {
        filteredBySearch.filter { !it.isInstalled || !it.isEnabled || it.recordedAction != null }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = onBackClick,
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back_24),
                                contentDescription = "Back",
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App Debloater",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "DISABLE · UNINSTALL · REINSTALL",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.offset(y = (-2).dp),
                                maxLines = 1,
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        FilledTonalIconButton(
                            onClick = onRefreshClick,
                            enabled = !isLoading && !isBusy,
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh_24),
                                contentDescription = "Refresh",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        singleLine = true,
                        shape = CircleShape,
                        placeholder = { Text("Search packages or apps…") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search_24),
                                contentDescription = null,
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close_24),
                                        contentDescription = "Clear",
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .padding(4.dp),
                        ) {
                            val tabWidth = maxWidth / 3
                            val indicatorOffset by animateDpAsState(
                                targetValue = tabWidth * pagerState.currentPage,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "debloatTabOffset",
                            )

                            Box(
                                modifier = Modifier
                                    .offset(x = indicatorOffset)
                                    .width(tabWidth)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            )

                            val tabs = listOf(
                                "System (${systemApps.size})",
                                "User (${userApps.size})",
                                "Removed (${removedApps.size})",
                            )
                            Row(modifier = Modifier.fillMaxSize()) {
                                tabs.forEachIndexed { index, label ->
                                    val selected = pagerState.currentPage == index
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .clickable {
                                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(4.dp)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val pageApps = when (page) {
                        0 -> systemApps
                        1 -> userApps
                        else -> removedApps
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 32.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "safety_banner_$page") {
                            SafetyBannerCard(
                                serviceReady = serviceReady,
                                isRemovedTab = page == 2,
                                removedCount = removedApps.size,
                                showCritical = showCritical,
                                onToggleShowCritical = onToggleShowCritical,
                                onRestoreAllClick = { showRestoreAllDialog = true },
                            )
                        }

                        if (pageApps.isEmpty()) {
                            item(key = "empty_$page") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (page == 2) {
                                                "No disabled or uninstalled apps recorded."
                                            } else {
                                                "No matching apps found."
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            items(pageApps, key = { it.packageName }) { app ->
                                DebloatAppCard(
                                    app = app,
                                    enabled = serviceReady && !isBusy,
                                    onDisable = { pendingAction = app to "disable" },
                                    onEnable = { onEnableApp(app) },
                                    onUninstall = { pendingAction = app to "uninstall" },
                                    onReinstall = { onReinstallApp(app) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingAction?.let { (app, action) ->
        val isUninstall = action == "uninstall"
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (app.riskTier == AppDebloaterEngine.RiskTier.CAUTION || !app.isSystemApp) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(if (isUninstall) R.drawable.ic_delete_24 else R.drawable.ic_bedtime_24),
                        contentDescription = null,
                        tint = if (app.riskTier == AppDebloaterEngine.RiskTier.CAUTION || !app.isSystemApp) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                }
            },
            title = {
                Text(
                    text = if (isUninstall) "Uninstall ${app.label}?" else "Disable ${app.label}?",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = app.riskReason,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = when {
                            !isUninstall -> "Disabling freezes the app and can be undone in 1 tap from the Removed tab."
                            app.isSystemApp -> "This system app will be removed for user 0 and can be reinstalled anytime using Shizukaa."
                            else -> "Warning: This is a user-installed app. Uninstalling it deletes its APK and cannot be restored from system storage."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingAction = null
                        if (isUninstall) onUninstallApp(app) else onDisableApp(app)
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = if (isUninstall) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                ) {
                    Text(if (isUninstall) "Uninstall" else "Disable", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showRestoreAllDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreAllDialog = false },
            title = { Text("Restore all removed apps?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Re-enables all disabled apps and reinstalls all previously uninstalled system apps (${removedApps.size} items).")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreAllDialog = false
                        onRestoreAll(removedApps)
                    },
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text("Restore All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreAllDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SafetyBannerCard(
    serviceReady: Boolean,
    isRemovedTab: Boolean,
    removedCount: Int,
    showCritical: Boolean,
    onToggleShowCritical: (Boolean) -> Unit,
    onRestoreAllClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (serviceReady) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        val fg = if (serviceReady) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onErrorContainer
        }
        val bg = if (serviceReady) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        }

        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(fg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(if (serviceReady) R.drawable.ic_shield_24 else R.drawable.ic_warning_24),
                        contentDescription = null,
                        tint = bg,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (serviceReady) "Boot-loop protection active" else "Shizukaa service not running",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                    )
                    Text(
                        text = if (serviceReady) {
                            "Critical OS packages are locked. System apps remain recoverable."
                        } else {
                            "Start Shizukaa on the Home screen to disable, uninstall, or reinstall apps."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = fg.copy(alpha = 0.85f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Show protected core packages",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = showCritical,
                    onCheckedChange = onToggleShowCritical,
                )
            }

            if (isRemovedTab && removedCount > 0 && serviceReady) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onRestoreAllClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = fg,
                        contentColor = bg,
                    ),
                ) {
                    Icon(painterResource(R.drawable.ic_restore_24), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore All ($removedCount)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DebloatAppCard(
    app: AppDebloaterEngine.DebloatApp,
    enabled: Boolean,
    onDisable: () -> Unit,
    onEnable: () -> Unit,
    onUninstall: () -> Unit,
    onReinstall: () -> Unit,
) {
    val context = LocalContext.current
    val iconBitmap by produceState<Bitmap?>(initialValue = null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = app.appInfo?.loadIcon(context.packageManager) ?: return@runCatching null
                drawableToBitmap(drawable)
            }.getOrNull()
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap!!.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_apps_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DebloatBadge(
                            text = if (app.isSystemApp) "SYSTEM" else "USER",
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        val (tierBg, tierFg, tierLabel) = when (app.riskTier) {
                            AppDebloaterEngine.RiskTier.SAFE -> Triple(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.onPrimaryContainer,
                                "SAFE",
                            )
                            AppDebloaterEngine.RiskTier.CAUTION -> Triple(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                                "CAUTION",
                            )
                            AppDebloaterEngine.RiskTier.CRITICAL -> Triple(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                                "PROTECTED",
                            )
                        }
                        DebloatBadge(text = tierLabel, container = tierBg, content = tierFg)
                        if (!app.isInstalled) {
                            DebloatBadge(
                                text = "UNINSTALLED",
                                container = MaterialTheme.colorScheme.errorContainer,
                                content = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        } else if (!app.isEnabled) {
                            DebloatBadge(
                                text = "DISABLED",
                                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                                content = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (app.riskTier == AppDebloaterEngine.RiskTier.CRITICAL) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Locked by Shizukaa",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (!app.isInstalled && app.isSystemApp) {
                Button(
                    onClick = onReinstall,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_install_24), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reinstall System App", fontWeight = FontWeight.Bold)
                }
            } else if (!app.isEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onEnable,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_outline_play_arrow_24), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enable", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onUninstall,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_delete_24), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Uninstall", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onDisable,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_bedtime_24), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Disable", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onUninstall,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(painterResource(R.drawable.ic_delete_24), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Uninstall", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DebloatBadge(
    text: String,
    container: Color,
    content: Color,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = container,
    ) {
        Text(
            text = text,
            color = content,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val w = drawable.intrinsicWidth.coerceAtLeast(1)
    val h = drawable.intrinsicHeight.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}
