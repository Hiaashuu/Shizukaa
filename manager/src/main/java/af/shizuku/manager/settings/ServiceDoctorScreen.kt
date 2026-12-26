package af.shizuku.manager.settings

import af.shizuku.manager.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class DoctorCheckUi(
    val id: String,
    val title: String,
    val status: String,
    val ok: Boolean,
    val actionLabel: String,
    val isOptional: Boolean,
    val hasFix: Boolean,
    val hasQuickFix: Boolean,
    val hasGuide: Boolean,
    val onFix: (() -> Unit)? = null,
    val onQuickFix: (() -> Unit)? = null,
    val onGuide: (() -> Unit)? = null,
)

data class ServiceDoctorUiState(
    val isScanning: Boolean = true,
    val isAutoHealing: Boolean = false,
    val issuesCount: Int = 0,
    val fixableCount: Int = 0,
    val summaryTitle: String = "",
    val summarySubtitle: String = "",
    val checks: List<DoctorCheckUi> = emptyList(),
    val tipsText: String = "",
    val adaptiveAutoHeal: Boolean = true,
    val healPairingHelper: Boolean = true,
    val reportFailedFixes: Boolean = true,
    val helperNotifLevelText: String = "",
)

@Composable
fun ServiceDoctorScreen(
    state: ServiceDoctorUiState,
    onBackClick: () -> Unit,
    onRerunClick: () -> Unit,
    onAutoHealClick: () -> Unit,
    onToggleAdaptiveAutoHeal: (Boolean) -> Unit,
    onToggleHealPairingHelper: (Boolean) -> Unit,
    onToggleReportFailedFixes: (Boolean) -> Unit,
    onPickHelperNotifications: () -> Unit,
) {
    var automationExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
            ) {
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

                    Text(
                        text = stringResource(R.string.home_service_doctor_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).basicMarquee(),
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    FilledTonalIconButton(
                        onClick = onRerunClick,
                        enabled = !state.isScanning && !state.isAutoHealing,
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh_24),
                            contentDescription = stringResource(R.string.doctor_action_rerun),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. Summary Hero Card
            item(key = "summary_card") {
                val healthy = state.issuesCount == 0 && !state.isScanning
                val containerColor = when {
                    state.isScanning -> MaterialTheme.colorScheme.surfaceContainerHigh
                    healthy -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                }
                val contentColor = when {
                    state.isScanning -> MaterialTheme.colorScheme.onSurface
                    healthy -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onErrorContainer
                }
                val iconBg = when {
                    state.isScanning -> MaterialTheme.colorScheme.primaryContainer
                    healthy -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.error
                }
                val iconTint = when {
                    state.isScanning -> MaterialTheme.colorScheme.onPrimaryContainer
                    healthy -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.onError
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = containerColor,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(iconBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(
                                        when {
                                            state.isScanning -> R.drawable.ic_medical_services_24
                                            healthy -> R.drawable.ic_server_ok_24
                                            else -> R.drawable.ic_server_error_24
                                        },
                                    ),
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.summaryTitle.ifEmpty {
                                        stringResource(R.string.home_service_doctor_title)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = contentColor,
                                )
                                if (state.summarySubtitle.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = state.summarySubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = contentColor.copy(alpha = 0.85f),
                                    )
                                }
                            }
                        }

                        if (state.isScanning || state.isAutoHealing) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                            )
                        }

                        if (state.fixableCount > 0 && !state.isScanning) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onAutoHealClick,
                                enabled = !state.isAutoHealing,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_settings_suggest_24),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.isAutoHealing) {
                                        stringResource(R.string.doctor_action_auto_fix_all_running)
                                    } else {
                                        stringResource(R.string.doctor_action_auto_fix_all)
                                    },
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // 2. Diagnostic Checks Header
            if (state.checks.isNotEmpty()) {
                item(key = "checks_header") {
                    Text(
                        text = stringResource(R.string.settings_diagnostics_category),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
                    )
                }
            }

            // 3. Diagnostic Check Cards
            items(state.checks, key = { it.id }) { check ->
                DoctorCheckCard(check = check)
            }

            // 4. Self-Healing & Automation Collapsible Card
            item(key = "automation_card") {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { automationExpanded = !automationExpanded },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_settings_suggest_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.doctor_adaptive_self_heal_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (state.adaptiveAutoHeal) "Active · ${state.helperNotifLevelText}" else "Paused",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_outline_expand_more_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        AnimatedVisibility(visible = automationExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                DoctorSwitchRow(
                                    title = stringResource(R.string.doctor_adaptive_self_heal_title),
                                    checked = state.adaptiveAutoHeal,
                                    enabled = true,
                                    onCheckedChange = onToggleAdaptiveAutoHeal,
                                )
                                DoctorSwitchRow(
                                    title = stringResource(R.string.doctor_heal_pairing_helper_title),
                                    checked = state.healPairingHelper,
                                    enabled = state.adaptiveAutoHeal,
                                    onCheckedChange = onToggleHealPairingHelper,
                                )
                                DoctorSwitchRow(
                                    title = stringResource(R.string.doctor_report_failed_fixes_title),
                                    checked = state.reportFailedFixes,
                                    enabled = state.adaptiveAutoHeal,
                                    onCheckedChange = onToggleReportFailedFixes,
                                )
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(onClick = onPickHelperNotifications),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_helper_notifications),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = state.helperNotifLevelText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Icon(
                                            painter = painterResource(R.drawable.ic_chevron_right_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. System Tips Card
            if (state.tipsText.isNotBlank()) {
                item(key = "tips_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_info_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = state.tipsText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DoctorCheckCard(check: DoctorCheckUi) {
    val iconContainer = when {
        check.ok -> MaterialTheme.colorScheme.primaryContainer
        check.isOptional -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val iconTint = when {
        check.ok -> MaterialTheme.colorScheme.onPrimaryContainer
        check.isOptional -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.error
    }
    val iconRes = when {
        check.ok -> R.drawable.ic_check_24
        check.isOptional -> R.drawable.ic_info_24
        else -> R.drawable.ic_priority_high_24
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .then(
                if (check.hasGuide && check.onGuide != null) {
                    Modifier.clickable { check.onGuide.invoke() }
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = check.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = check.status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (check.hasFix && check.onFix != null) {
                Spacer(modifier = Modifier.width(10.dp))
                FilledTonalButton(
                    onClick = { (check.onQuickFix ?: check.onFix).invoke() },
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = check.actionLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DoctorSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            },
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
