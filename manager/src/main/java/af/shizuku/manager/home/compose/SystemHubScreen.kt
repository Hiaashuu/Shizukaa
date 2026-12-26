package af.shizuku.manager.home.compose

import af.shizuku.manager.R
import af.shizuku.manager.widget.nonNegative
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SystemHubScreen(
    onBackClick: () -> Unit,
    // M3: no back arrow while System Hub is a tab on the floating nav bar.
    showBack: Boolean = true,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()
    val reachMode =
        af.shizuku.manager.ShizukuSettings
            .isOneUiThemeEnabled() ||
            af.shizuku.manager.ShizukuSettings
                .isOneHandedModeEnabled()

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
                        if (showBack) {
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
                                    contentDescription = stringResource(R.string.cd_navigate_back),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                        }

                        Text(
                            text = stringResource(R.string.system_hub_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.weight(1f).basicMarquee(),
                        )
                    }

                    // Shifting Segmented Pill Tab Switcher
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
                            val tabWidth = maxWidth / 2
                            val indicatorOffset by animateDpAsState(
                                targetValue = if (pagerState.currentPage == 0) 0.dp else tabWidth,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "tabIndicatorOffset",
                            )

                            Box(
                                modifier = Modifier
                                    .offset(x = indicatorOffset)
                                    .width(tabWidth)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            )

                            Row(modifier = Modifier.fillMaxSize()) {
                                val isPage0 = pagerState.currentPage == 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .clickable {
                                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.system_hub_tab_metrics),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isPage0) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPage0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                }

                                val isPage1 = pagerState.currentPage == 1
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .clickable {
                                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_category_activity_log),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isPage1) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPage1) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { rawPadding ->
        val innerPadding = rawPadding.nonNegative()
        val navClearance = if (!showBack) 160.dp else 0.dp
        var filterConnectedApps by remember { mutableStateOf(false) }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) { page ->
            when (page) {
                0 ->
                    ServerMetricsScreen(
                        bottomInset = innerPadding.calculateBottomPadding() + navClearance,
                        reachSpacer = !reachMode,
                        onConnectedAppsClick = {
                            filterConnectedApps = true
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        },
                    )
                1 ->
                    ActivityLogScreen(
                        bottomInset = innerPadding.calculateBottomPadding() + navClearance,
                        reachSpacer = !reachMode,
                        initialFilterConnected = filterConnectedApps,
                    )
            }
        }
    }
}
