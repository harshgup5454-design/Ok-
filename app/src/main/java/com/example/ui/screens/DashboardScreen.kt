package com.example.ui.screens

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ads.AdManager
import com.example.ads.AdScreenLocation
import com.example.ads.AdVisibilityContext
import com.example.ads.GoogleAdMobManager
import com.example.data.*
import com.example.service.GamingOverlayService
import com.example.smartgaming.AutopilotState
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.SessionLaunchPrompt
import java.util.Locale

@Composable
fun DashboardScreen(
    stats: DeviceStats,
    networkStats: NetworkStats,
    bottleneckAnalysis: BottleneckAnalysis?,
    activeRecommendations: List<AdvisorRecommendation> = emptyList(),
    installedGames: List<GameProfile> = emptyList(),
    benchmarkSessions: List<BenchmarkSessionReport> = emptyList(),
    isBenchmarking: Boolean = false,
    isScanning: Boolean = false,
    benchmarkSeconds: Int = 0,
    autopilotState: AutopilotState = AutopilotState(),
    smartAimControlState: SmartAimControlState = SmartAimControlState(),
    protectionStatus: GamingProtectionStatus = GamingProtectionStatus(),
    sessionLaunchPrompt: SessionLaunchPrompt? = null,
    isPremium: Boolean = false,
    adManager: AdManager = GoogleAdMobManager,
    onToggleAutopilot: (Boolean) -> Unit = {},
    onSelectAutopilotProfile: (ProfileType) -> Unit = {},
    onSetSmartAimMode: (AimOptimizationMode) -> Unit = {},
    onLaunchGame: (GameProfile) -> Unit = {},
    onStartGamingSession: ((GameProfile?, String, ProfileType, Boolean, Boolean) -> Unit)? = null,
    onDismissSessionPrompt: () -> Unit = {},
    onOpenPermissionCenter: () -> Unit = {},
    onStartBenchmark: (String, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onStopBenchmark: (Float?, Float?) -> Unit = { _, _ -> },
    onDismissRecommendation: (String) -> Unit = {},
    onResetDismissedRules: () -> Unit = {},
    onRunScanClick: () -> Unit,
    onOpenChecklistClick: () -> Unit,
    onNavigateToGamingSpace: () -> Unit = {},
    onNavigateToOverlay: () -> Unit = {},
    onNavigateToOverlaySettings: () -> Unit = {},
    onNavigateToNetwork: () -> Unit = {},
    onNavigateToBenchmark: () -> Unit = {},
    onNavigateToAim: () -> Unit = {},
    onNavigateToReports: () -> Unit = {},
    onNavigateToPremium: () -> Unit = {},
    onNavigateToSmartGaming: () -> Unit = {},
    onNavigateToSessionHud: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val adState by adManager.adState.collectAsState()
    val isOverlayRunning by GamingOverlayService.isServiceRunning.collectAsState()
    val lastOverlayError by GamingOverlayService.lastOverlayError.collectAsState()

    var hasOverlayPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
        )
    }

    DisposableEffect(lifecycleOwner, sessionLaunchPrompt) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.canDrawOverlays(context)
                } else true
                if (hasOverlayPerm && sessionLaunchPrompt is SessionLaunchPrompt.MissingOverlayPermission) {
                    onDismissSessionPrompt()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val defaultGame = remember(installedGames, autopilotState.targetGameTitle) {
        val installedMatch = installedGames.firstOrNull {
            it.name == autopilotState.targetGameTitle && it.isInstalled
        }?.name
        installedMatch
            ?: installedGames.firstOrNull { it.isInLibrary && it.isInstalled }?.name
            ?: autopilotState.targetGameTitle.takeIf { it.isNotBlank() && installedGames.isEmpty() }
            ?: "Global Gaming Mode"
    }
    var selectedGameName by remember(defaultGame) { mutableStateOf(defaultGame) }
    var isGameSelectorExpanded by remember { mutableStateOf(false) }
    val selectedProfile = remember(selectedGameName, installedGames) {
        if (selectedGameName == "Global Gaming Mode") null
        else installedGames.firstOrNull { it.name == selectedGameName }
    }

    val installedCount = remember(installedGames) {
        installedGames.count { it.isInLibrary && it.isInstalled }
    }
    val savedCount = remember(installedGames) {
        installedGames.count { it.isInLibrary }
    }

    val formattedSessionTime = remember(benchmarkSeconds) {
        val mins = benchmarkSeconds / 60
        val secs = benchmarkSeconds % 60
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    val homeBannerVisibility = AdVisibilityContext(
        location = AdScreenLocation.HOME_DASHBOARD,
        isGamingSessionActive = isBenchmarking || autopilotState.isSessionActive,
        isAutopilotSessionActive = autopilotState.isSessionActive,
        isBenchmarking = isBenchmarking,
        isScanning = isScanning,
        thermalSeverity = protectionStatus.overallSeverity
    )
    val shouldShowBannerAd = !isPremium && remember(adState, homeBannerVisibility) {
        adManager.canDisplayAds(homeBannerVisibility)
    }

    GameBoostAppBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("dashboard_lazy_column"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 1. COMPACT ZEROX BOOST HEADER
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.gameboost_logo),
                                contentDescription = "ZeroX Boost Logo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DarkSurface)
                                    .border(
                                        1.2.dp,
                                        Brush.linearGradient(listOf(ZeroXAccentBright, ZeroXAccentDeep)),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(3.dp)
                                    .testTag("dashboard_brand_logo")
                            )
                            Text(
                                text = "ZeroX BOOST",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.0.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isPremium) ZeroXAccent.copy(alpha = 0.20f) else DarkSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPremium) ZeroXAccentBright else DarkSurfaceBorderBright
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onNavigateToPremium() }
                                    .testTag("dashboard_pro_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Stars,
                                        contentDescription = "Pro",
                                        tint = ZeroXAccentSoft,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (isPremium) "PRO" else "GO PRO",
                                        color = ZeroXAccentSoft,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            StatusPillBadge(
                                text = "${stats.displayRefreshRate.toInt()} Hz",
                                color = if (stats.displayRefreshRate >= 90f) NeonGreen else NeonCyan
                            )
                        }
                    }
                }

                // 2. FEATURED GAME / SESSION HERO CARD (ONE CLEAR PRIMARY ACTION)
                item {
                    GameBoostHeroCard(
                        accentStart = ZeroXAccent,
                        accentEnd = ZeroXAccentDeep,
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        contentSpacing = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DarkBackground.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, DarkSurfaceBorderBright),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { isGameSelectorExpanded = !isGameSelectorExpanded }
                                    .testTag("dashboard_game_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.SportsEsports,
                                            contentDescription = null,
                                            tint = ZeroXAccentBright,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = selectedGameName,
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isGameSelectorExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Select Game",
                                        tint = ZeroXAccentSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (autopilotState.isAutopilotEnabled) ZeroXAccent.copy(alpha = 0.14f) else DarkBackground.copy(alpha = 0.85f),
                                border = BorderStroke(
                                    1.dp,
                                    if (autopilotState.isAutopilotEnabled) ZeroXAccent.copy(alpha = 0.45f) else DarkSurfaceBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "AUTO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (autopilotState.isAutopilotEnabled) ZeroXAccentSoft else TextMuted,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Switch(
                                        checked = autopilotState.isAutopilotEnabled,
                                        onCheckedChange = onToggleAutopilot,
                                        modifier = Modifier.testTag("dashboard_autopilot_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = ZeroXAccent,
                                            uncheckedThumbColor = TextSecondary,
                                            uncheckedTrackColor = DarkSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = isGameSelectorExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DarkBackground.copy(alpha = 0.90f))
                                    .border(1.dp, DarkSurfaceBorderBright, RoundedCornerShape(12.dp))
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val gameOptions = (listOf("Global Gaming Mode") + installedGames.map { it.name }).distinct().take(6)
                                gameOptions.forEach { game ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                selectedGameName = game
                                                isGameSelectorExpanded = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = game,
                                            color = if (selectedGameName == game) ZeroXAccentBright else TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selectedGameName == game) FontWeight.Bold else FontWeight.Normal
                                        )
                                        if (selectedGameName == game) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = ZeroXAccentBright, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        ZeroXSegmentedControl(
                            options = listOf(
                                ProfileType.SMOOTHNESS_FOCUS to "Stability",
                                ProfileType.BALANCED to "Balanced",
                                ProfileType.BATTERY_FRIENDLY to "Battery"
                            ),
                            selected = autopilotState.activeProfile,
                            onSelect = onSelectAutopilotProfile,
                            accentColor = ZeroXAccentBright
                        )

                        if (!isBenchmarking) {
                            PrimaryGradientButton(
                                text = "Start Session",
                                icon = Icons.Default.FlashOn,
                                startColor = ZeroXAccentDeep,
                                endColor = ZeroXAccentBright,
                                contentColor = Color.White,
                                onClick = {
                                    if (onStartGamingSession != null) {
                                        onStartGamingSession(
                                            selectedProfile,
                                            selectedGameName,
                                            autopilotState.activeProfile,
                                            false,
                                            false
                                        )
                                    } else {
                                        onStartBenchmark(
                                            "Session",
                                            selectedGameName,
                                            autopilotState.activeProfile.displayName,
                                            "PowerManager Thermal Telemetry",
                                            "Gaming session started from ZeroX Boost."
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("dashboard_start_gaming_button")
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = DarkBackground.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.65f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(NeonGreen))
                                            Text("Session Active", color = NeonGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        Text(formattedSessionTime, style = TelemetryMonoStyle.copy(fontSize = 18.sp), color = TextPrimary)
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onNavigateToSessionHud,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
                                        ) {
                                            Text("HUD", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        Button(
                                            onClick = { onStopBenchmark(null, null) },
                                            modifier = Modifier
                                                .weight(1.3f)
                                                .heightIn(min = 48.dp)
                                                .testTag("dashboard_stop_gaming_button"),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonRed.copy(alpha = 0.2f)),
                                            border = BorderStroke(1.dp, NeonRed.copy(alpha = 0.7f))
                                        ) {
                                            Icon(Icons.Default.Stop, contentDescription = null, tint = NeonRed, modifier = Modifier.size(17.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Stop Session", color = NeonRed, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. THREE-TILE SUMMARY ROW (Game Library, Gaming Tools, System/Thermal Status)
                item {
                    DashboardSummaryRow(
                        installedGamesCount = installedCount,
                        savedGamesCount = savedCount,
                        toolsCount = 6,
                        protectionStatus = protectionStatus,
                        batteryTempC = stats.batteryTemperatureC,
                        onOpenGameLibrary = onNavigateToGamingSpace,
                        onOpenTools = onRunScanClick,
                        onOpenSmartGaming = onNavigateToSmartGaming
                    )
                }

                // 4. LIVE HARDWARE TELEMETRY 2x2 BENTO GRID (Semantic Status Colors Only)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VisualGaugeCard(
                                modifier = Modifier.weight(1f),
                                title = "RAM Usage",
                                value = "${stats.memoryUsagePercent}%",
                                subtitle = "${stats.availableMemoryGb} GB free",
                                icon = Icons.Default.Memory,
                                accentColor = if (stats.memoryUsagePercent > 85) NeonOrange else NeonCyan,
                                progress = stats.memoryUsagePercent / 100f
                            )
                            val hasBatteryTemp = stats.batteryTemperatureC > 0f
                            VisualGaugeCard(
                                modifier = Modifier.weight(1f),
                                title = "Battery & Temp",
                                value = if (hasBatteryTemp) "${stats.batteryTemperatureC}°C" else "N/A",
                                subtitle = "${stats.batteryLevelPercent}% • ${stats.powerSource}",
                                icon = Icons.Default.BatteryChargingFull,
                                accentColor = if (!hasBatteryTemp) TextSecondary else if (stats.batteryTemperatureC >= 39.5f) NeonRed else NeonGreen,
                                progress = if (hasBatteryTemp) (stats.batteryTemperatureC / 50f).coerceIn(0f, 1f) else 0.05f
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val hasHeadroom = stats.thermalHeadroom >= 0f
                            VisualGaugeCard(
                                modifier = Modifier.weight(1f),
                                title = "Headroom",
                                value = if (hasHeadroom) "${(stats.thermalHeadroom * 100).toInt()}%" else "N/A",
                                subtitle = stats.powerManagerThermalStatus.take(10),
                                icon = Icons.Default.Thermostat,
                                accentColor = if (stats.powerManagerThermalStatusCode >= 2) NeonRed else if (stats.powerManagerThermalStatusCode == 1) NeonOrange else NeonGreen,
                                progress = if (hasHeadroom) stats.thermalHeadroom.coerceIn(0.05f, 1f) else 0.25f
                            )
                            VisualGaugeCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNavigateToNetwork() },
                                title = "Network",
                                value = if (networkStats.pingMs < 0) "Tap to test" else "${networkStats.pingMs} ms",
                                subtitle = if (networkStats.isConnected) "${networkStats.connectionType} • ±${networkStats.jitterMs}ms" else "Offline",
                                icon = Icons.Default.Wifi,
                                accentColor = if (!networkStats.isConnected || networkStats.jitterMs > 25) NeonOrange else NeonCyan,
                                progress = if (networkStats.pingMs > 0) (networkStats.pingMs / 150f).coerceIn(0.1f, 1f) else 0.15f
                            )
                        }
                    }
                }

                // 5. HORIZONTAL INSTALLED GAMES ROW WITH "SEE ALL" ACTION
                item {
                    DashboardInstalledGamesRow(
                        installedGames = installedGames,
                        latestSession = benchmarkSessions.firstOrNull(),
                        context = context,
                        onLaunchGame = onLaunchGame,
                        onNavigateToGamingSpace = onNavigateToGamingSpace,
                        onNavigateToReports = onNavigateToReports
                    )
                }

                // 6. FLOATING GAMING SIDEBAR QUICK CONTROL CARD
                item {
                    GameBoostSurfaceCard(
                        modifier = Modifier.testTag("dashboard_sidebar_quick_card"),
                        borderColor = if (isOverlayRunning) ZeroXAccent.copy(alpha = 0.55f) else DarkSurfaceBorder,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    modifier = Modifier.size(38.dp),
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (isOverlayRunning) ZeroXAccent.copy(alpha = 0.16f) else DarkSurfaceElevated,
                                    border = BorderStroke(1.dp, if (isOverlayRunning) ZeroXAccent.copy(alpha = 0.40f) else DarkSurfaceBorder)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Layers,
                                            contentDescription = "Sidebar",
                                            tint = if (isOverlayRunning) ZeroXAccentBright else TextSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Sidebar",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            isOverlayRunning -> "Active"
                                            hasOverlayPerm -> "Ready"
                                            else -> "Allow overlay"
                                        },
                                        color = when {
                                            isOverlayRunning -> NeonGreen
                                            hasOverlayPerm -> TextSecondary
                                            else -> NeonOrange
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            IconButton(
                                onClick = onNavigateToOverlaySettings,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("dashboard_sidebar_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Sidebar Settings",
                                    tint = ZeroXAccentSoft,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (!hasOverlayPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                        if (!PermissionManager.openPermissionSettings(context, AppPermissionType.OVERLAY)) {
                                            onNavigateToOverlaySettings()
                                        }
                                    } else if (isOverlayRunning) {
                                        GamingOverlayService.stopOverlay(context)
                                        GamingOverlayService.clearLastOverlayError()
                                    } else {
                                        GamingOverlayService.startOverlay(context)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashboard_sidebar_toggle_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when {
                                        isOverlayRunning -> NeonRed.copy(alpha = 0.2f)
                                        hasOverlayPerm -> ZeroXAccent
                                        else -> NeonOrange
                                    }
                                )
                            ) {
                                Icon(
                                    imageVector = when {
                                        isOverlayRunning -> Icons.Default.Stop
                                        hasOverlayPerm -> Icons.Default.Layers
                                        else -> Icons.Default.LockOpen
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        isOverlayRunning -> NeonRed
                                        hasOverlayPerm -> Color.White
                                        else -> Color.Black
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        isOverlayRunning -> "Stop"
                                        hasOverlayPerm -> "Enable"
                                        else -> "Grant"
                                    },
                                    color = when {
                                        isOverlayRunning -> NeonRed
                                        hasOverlayPerm -> Color.White
                                        else -> Color.Black
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = onNavigateToOverlay,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dashboard_hud_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DarkSurfaceBorderBright),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                            ) {
                                Text("Preview", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!lastOverlayError.isNullOrBlank()) {
                            GameBoostErrorBanner(
                                title = "Sidebar Error",
                                message = lastOverlayError.orEmpty(),
                                isWarning = true,
                                actionLabel = "Permissions",
                                onActionClick = onOpenPermissionCenter,
                                secondaryActionLabel = "Dismiss",
                                onSecondaryActionClick = { GamingOverlayService.clearLastOverlayError() },
                                modifier = Modifier.testTag("dashboard_overlay_error_text")
                            )
                        }
                    }
                }

                // 7. PERFORMANCE ADVISOR RECOMMENDATIONS
                if (activeRecommendations.isNotEmpty() || bottleneckAnalysis != null) {
                    item {
                        SectionLabel(
                            text = "Advisor",
                            accentColor = ZeroXAccent,
                            trailingAction = {
                                TextButton(
                                    onClick = onOpenChecklistClick,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text("Diagnostics", color = ZeroXAccentSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        )
                    }

                    item {
                        GameBoostSurfaceCard(
                            containerColor = DarkSurfaceElevated,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            if (bottleneckAnalysis != null) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Analytics, contentDescription = null, tint = Color(bottleneckAnalysis.primaryBottleneck.badgeColorHex), modifier = Modifier.size(18.dp))
                                    Text(
                                        text = bottleneckAnalysis.primaryBottleneck.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                }
                            }

                            activeRecommendations.take(3).forEach { rec ->
                                HorizontalDivider(color = DarkSurfaceBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(rec.title, color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(rec.suggestedAction, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(
                                        onClick = { onDismissRecommendation(rec.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Dismiss tip", tint = TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            if (activeRecommendations.isEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("All clear", color = NeonGreen, fontSize = 12.sp)
                                    TextButton(
                                        onClick = onResetDismissedRules,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Reset", color = ZeroXAccentSoft, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (shouldShowBannerAd) {
                AdMobAdaptiveBannerSlot(
                    visibilityContext = homeBannerVisibility,
                    adManager = adManager,
                    testTagName = "dashboard_ad_banner_slot",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                )
            }
        }
    }

    // Session Validation / Permission Guidance Dialogs
    when (sessionLaunchPrompt) {
        is SessionLaunchPrompt.MissingOverlayPermission -> {
            AlertDialog(
                onDismissRequest = onDismissSessionPrompt,
                containerColor = DarkSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.testTag("session_missing_overlay_dialog"),
                title = {
                    Text(
                        text = "Overlay Permission Needed",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "ZeroX Boost needs 'Display over other apps' permission to automatically show the floating gaming handle above ${sessionLaunchPrompt.gameTitle}.",
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                        TextButton(
                            onClick = {
                                onDismissSessionPrompt()
                                onOpenPermissionCenter()
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Open Permission Center", color = ZeroXAccentSoft, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            PermissionManager.openPermissionSettings(context, AppPermissionType.OVERLAY)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ZeroXAccent),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("session_prompt_grant_overlay")
                    ) {
                        Text("Open Overlay Settings", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            onStartGamingSession?.invoke(
                                sessionLaunchPrompt.gameProfile,
                                sessionLaunchPrompt.gameTitle,
                                sessionLaunchPrompt.profileType,
                                true,
                                false
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("session_prompt_continue_no_overlay")
                    ) {
                        Text("Start Without Overlay", color = TextSecondary)
                    }
                }
            )
        }
        is SessionLaunchPrompt.GameNotInstalled -> {
            AlertDialog(
                onDismissRequest = onDismissSessionPrompt,
                containerColor = DarkSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.testTag("session_game_not_installed_dialog"),
                title = {
                    Text(
                        text = "Game Not Installed",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Text(
                        text = "${sessionLaunchPrompt.gameTitle} (${sessionLaunchPrompt.packageName}) is not installed on this device. You can select another game or start Global Gaming Mode with the floating overlay.",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            selectedGameName = "Global Gaming Mode"
                            onStartGamingSession?.invoke(
                                null,
                                "Global Gaming Mode",
                                sessionLaunchPrompt.profileType,
                                false,
                                true
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ZeroXAccent),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("session_prompt_start_global")
                    ) {
                        Text("Start Global Session", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismissSessionPrompt,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }
        is SessionLaunchPrompt.OverlayStartFailed -> {
            AlertDialog(
                onDismissRequest = onDismissSessionPrompt,
                containerColor = DarkSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.testTag("session_overlay_failed_dialog"),
                title = {
                    Text(
                        text = "Overlay Could Not Start",
                        color = NeonOrange,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Text(
                        text = "${sessionLaunchPrompt.message} Your gaming session and telemetry remain active.",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onDismissSessionPrompt,
                        colors = ButtonDefaults.buttonColors(containerColor = ZeroXAccent),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("OK", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        null -> Unit
    }
}
