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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
    cpuTelemetry: CpuTelemetrySnapshot = CpuTelemetryEngine.initialSnapshot(stats),
    deviceHealthReport: DeviceHealthReport? = null,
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
    onNavigateToSessionHud: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val adState by adManager.adState.collectAsState()
    val isOverlayRunning by GamingOverlayService.isServiceRunning.collectAsState()
    val lastOverlayError by GamingOverlayService.lastOverlayError.collectAsState()
    val quickBoostState by QuickBoostEngine.state.collectAsState()

    var hasOverlayPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
        )
    }
    var isMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (quickBoostState.actionResults.isEmpty()) {
            QuickBoostEngine.refreshState(
                context = context,
                statsOverride = stats,
                netStatsOverride = networkStats
            )
        }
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
    val shouldShowBannerAd = remember(adState, homeBannerVisibility) {
        adManager.canDisplayAds(homeBannerVisibility)
    }

    GameBoostAppBackground(showCharacterBackdrop = false) {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("dashboard_lazy_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. TOP GAMING COMMAND HEADER
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            ZeroXLogoMark(
                                size = 32.dp,
                                accentColor = ZeroXAccentBright,
                                modifier = Modifier.testTag("dashboard_brand_logo")
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(SpanStyle(color = TextPrimary)) { append("ZeroX ") }
                                            withStyle(SpanStyle(color = ZeroXAccentBright)) { append("BOOST") }
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (stats.displayRefreshRate > 0f) {
                                        StatusPillBadge(
                                            text = "${stats.displayRefreshRate.toInt()} Hz",
                                            color = if (isBenchmarking || autopilotState.isSessionActive) NeonGreen else MetallicSilver,
                                            showDot = false
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        isBenchmarking -> "Session Live · $formattedSessionTime"
                                        autopilotState.isAutopilotEnabled -> "Autopilot Armed"
                                        else -> stats.deviceModel.ifBlank { "Ready" }
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (isBenchmarking) NeonGreen else MetallicSilverMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceTitaniumElevated,
                                border = BorderStroke(1.dp, MetallicSilverBorder.copy(alpha = 0.75f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onNavigateToProfile() }
                                    .testTag("dashboard_profile_shortcut_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = "Player Profile",
                                        tint = MetallicSilver,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Box {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SurfaceTitaniumElevated,
                                    border = BorderStroke(1.dp, ZeroXAccentBright.copy(alpha = 0.50f)),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { isMenuExpanded = true }
                                        .testTag("dashboard_menu_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "Menu",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = isMenuExpanded,
                                    onDismissRequest = { isMenuExpanded = false },
                                    containerColor = SurfaceTitaniumElevated
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Sidebar", color = TextPrimary) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Layers, contentDescription = null, tint = ZeroXAccentBright)
                                        },
                                        onClick = {
                                            isMenuExpanded = false
                                            onNavigateToOverlay()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Diagnostics", color = TextPrimary) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Security, contentDescription = null, tint = MetallicSilver)
                                        },
                                        onClick = {
                                            isMenuExpanded = false
                                            onRunScanClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings", color = TextPrimary) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Settings, contentDescription = null, tint = MetallicSilverMuted)
                                        },
                                        onClick = {
                                            isMenuExpanded = false
                                            onNavigateToOverlaySettings()
                                        }
                                    )
                                    HorizontalDivider(color = SurfaceTitaniumBorder)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isPremium) "Pro Active" else "ZeroX Pro",
                                                color = AmberWarning,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Stars, contentDescription = null, tint = AmberWarning)
                                        },
                                        onClick = {
                                            isMenuExpanded = false
                                            onNavigateToPremium()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. COMPACT FEATURE & STATUS SUMMARY ROW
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

                // 3. LIVE HARDWARE & NETWORK TELEMETRY DIALS
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VisualGaugeCard(
                                modifier = Modifier.weight(1f),
                                title = "RAM Usage",
                                value = "${stats.memoryUsagePercent}%",
                                subtitle = "${stats.availableMemoryGb} GB free",
                                icon = Icons.Default.Memory,
                                accentColor = if (stats.memoryUsagePercent > 85) NeonOrange else ZeroXAccentBright,
                                progress = stats.memoryUsagePercent / 100f
                            )
                            val hasBatteryTemp = stats.batteryTemperatureC > 0f
                            VisualGaugeCard(
                                modifier = Modifier.weight(1f),
                                title = "Battery & Temp",
                                value = if (hasBatteryTemp) "${stats.batteryTemperatureC}°C" else "N/A",
                                subtitle = "${stats.batteryLevelPercent}% · ${stats.powerSource}",
                                icon = Icons.Default.BatteryChargingFull,
                                accentColor = if (!hasBatteryTemp) MetallicSilverMuted else if (stats.batteryTemperatureC >= 39.5f) NeonRed else NeonGreen,
                                progress = if (hasBatteryTemp) (stats.batteryTemperatureC / 50f).coerceIn(0f, 1f) else 0.05f
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val hasHeadroom = stats.thermalHeadroom >= 0f
                            VisualGaugeCard(
                                modifier = Modifier.weight(1f),
                                title = "Thermal Headroom",
                                value = if (hasHeadroom) "${(stats.thermalHeadroom * 100).toInt()}%" else "N/A",
                                subtitle = stats.powerManagerThermalStatus.take(14),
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
                                value = if (networkStats.pingMs < 0) "Test" else "${networkStats.pingMs} ms",
                                subtitle = if (networkStats.isConnected) "${networkStats.connectionType} · ±${networkStats.jitterMs}ms" else "Offline",
                                icon = Icons.Default.Wifi,
                                accentColor = if (!networkStats.isConnected || networkStats.jitterMs > 25) NeonOrange else MetallicSilver,
                                progress = if (networkStats.pingMs > 0) (networkStats.pingMs / 150f).coerceIn(0.1f, 1f) else 0.15f
                            )
                        }
                    }
                }

                // 4. ESPORTS HERO COMMAND DECK
                item {
                    val selectedGameIcon: ImageBitmap? = remember(selectedProfile?.packageName) {
                        selectedProfile?.packageName?.let { GameSpaceManager.getAppIcon(context, it) }
                    }
                    TacticalCardEntrance(delayMillis = 0) {
                        GameBoostHeroCard(
                            accentStart = ZeroXAccentBright,
                            accentEnd = MetallicSilverBorder,
                            cornerRadius = 18.dp,
                            backgroundResId = R.drawable.img_esports_player_bg,
                            rightAlignedArtwork = true,
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
                            contentSpacing = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = ZeroXAccentBright,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "COMMAND DECK",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            letterSpacing = 1.0.sp
                                        ),
                                        color = MetallicSilver,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                StatusPillBadge(
                                    text = when {
                                        isBenchmarking -> "LIVE"
                                        autopilotState.isAutopilotEnabled -> "AUTO"
                                        else -> "READY"
                                    },
                                    color = if (isBenchmarking) NeonGreen else ZeroXAccentBright,
                                    showDot = true
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = GlassSteel.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, MetallicSilverBorder.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { isGameSelectorExpanded = !isGameSelectorExpanded }
                                            .padding(horizontal = 4.dp)
                                            .testTag("dashboard_game_selector"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = SurfaceTitaniumElevated,
                                                border = BorderStroke(1.dp, ZeroXAccentBright.copy(alpha = 0.45f)),
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    if (selectedGameIcon != null) {
                                                        Image(
                                                            bitmap = selectedGameIcon,
                                                            contentDescription = selectedGameName,
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clip(RoundedCornerShape(8.dp))
                                                        )
                                                    } else {
                                                        Icon(
                                                            Icons.Default.SportsEsports,
                                                            contentDescription = null,
                                                            tint = ZeroXAccentBright,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Text(
                                                    text = "GAME",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.6.sp),
                                                    color = MetallicSilverMuted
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
                                        }
                                        Icon(
                                            imageVector = if (isGameSelectorExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Select Game",
                                            tint = MetallicSilver,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp)
                                            .width(1.dp)
                                            .height(26.dp)
                                            .background(SurfaceTitaniumBorder)
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Auto",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (autopilotState.isAutopilotEnabled) ZeroXAccentSoft else TextSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Switch(
                                            checked = autopilotState.isAutopilotEnabled,
                                            onCheckedChange = onToggleAutopilot,
                                            modifier = Modifier.testTag("dashboard_autopilot_switch"),
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = ZeroXAccent,
                                                uncheckedThumbColor = MetallicSilverMuted,
                                                uncheckedTrackColor = SurfaceTitaniumVariant
                                            )
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isGameSelectorExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GlassSteel.copy(alpha = 0.96f))
                                        .border(1.dp, SurfaceTitaniumBorderBright, RoundedCornerShape(10.dp))
                                        .padding(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val gameOptions = (listOf("Global Gaming Mode") + installedGames.map { it.name }).distinct().take(6)
                                    gameOptions.forEach { game ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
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
                                                fontWeight = if (selectedGameName == game) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                            if (selectedGameName == game) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = ZeroXAccentBright, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            PerformanceProfileSelectorCards(
                                selectedProfile = autopilotState.activeProfile,
                                onSelectProfile = onSelectAutopilotProfile
                            )

                            if (!isBenchmarking) {
                                PrimaryGradientButton(
                                    text = "Start Session",
                                    icon = Icons.Default.FlashOn,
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
                                    shape = RoundedCornerShape(12.dp),
                                    color = GlassSteel.copy(alpha = 0.94f),
                                    border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(NeonGreen))
                                                Text("Session Active", color = NeonGreen, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                            }
                                            Text(formattedSessionTime, style = TelemetryMonoStyle.copy(fontSize = 16.sp), color = TextPrimary)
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
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, MetallicSilverBorder),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MetallicSilver)
                                            ) {
                                                Text("HUD", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                            }
                                            Button(
                                                onClick = { onStopBenchmark(null, null) },
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("dashboard_stop_gaming_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = ZeroXAccent.copy(alpha = 0.18f)),
                                                border = BorderStroke(1.dp, ZeroXAccentBright.copy(alpha = 0.65f))
                                            ) {
                                                Icon(Icons.Default.Stop, contentDescription = null, tint = ZeroXAccentBright, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Stop Session", color = ZeroXAccentBright, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. PREMIUM DEVICE HEALTH SCORE CARD
                item {
                    TacticalCardEntrance(delayMillis = 40) {
                        DashboardDeviceHealthCard(
                            report = deviceHealthReport,
                            stats = stats,
                            networkStats = networkStats
                        )
                    }
                }

                // 6. PROMINENT QUICK BOOST COMMAND DECK
                item {
                    TacticalCardEntrance(delayMillis = 70) {
                        DashboardQuickBoostCard(
                            quickBoostState = quickBoostState,
                            onApplyQuickBoost = { dnd, brightness, rotation ->
                                QuickBoostEngine.applyQuickBoost(
                                    context = context,
                                    enableDnd = dnd,
                                    reduceBrightness = brightness,
                                    lockAutoRotate = rotation,
                                    statsOverride = stats,
                                    netStatsOverride = networkStats
                                )
                            },
                            onRestoreQuickBoost = {
                                QuickBoostEngine.restoreQuickBoost(
                                    context = context,
                                    statsOverride = stats,
                                    netStatsOverride = networkStats
                                )
                            },
                            onOpenPermissions = onOpenPermissionCenter
                        )
                    }
                }

                // 7. GAME SHOWCASE CAROUSEL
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

                // 9. TACTICAL SIDEBAR HUD BAR
                item {
                    GameBoostSurfaceCard(
                        modifier = Modifier.testTag("dashboard_sidebar_quick_card"),
                        borderColor = if (isOverlayRunning) ZeroXAccentBright.copy(alpha = 0.65f) else SurfaceTitaniumBorder,
                        hudCornerAccent = if (isOverlayRunning) ZeroXAccentBright else MetallicSilverBorder.copy(alpha = 0.70f),
                        cornerRadius = 15.dp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)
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
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isOverlayRunning) ZeroXAccent.copy(alpha = 0.22f) else SurfaceTitaniumElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isOverlayRunning) ZeroXAccentBright.copy(alpha = 0.65f) else MetallicSilverBorder.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Layers,
                                            contentDescription = "Sidebar",
                                            tint = if (isOverlayRunning) ZeroXAccentBright else MetallicSilver,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Floating Sidebar",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            isOverlayRunning -> "Active"
                                            hasOverlayPerm -> "Ready"
                                            else -> "Setup Needed"
                                        },
                                        color = when {
                                            isOverlayRunning -> NeonGreen
                                            hasOverlayPerm -> MetallicSilverMuted
                                            else -> NeonOrange
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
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
                                        .heightIn(min = 48.dp)
                                        .testTag("dashboard_sidebar_toggle_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = when {
                                            isOverlayRunning -> ZeroXAccent.copy(alpha = 0.18f)
                                            hasOverlayPerm -> ZeroXAccent
                                            else -> NeonOrange
                                        }
                                    )
                                ) {
                                    Text(
                                        text = when {
                                            isOverlayRunning -> "Stop"
                                            hasOverlayPerm -> "Enable"
                                            else -> "Grant"
                                        },
                                        color = when {
                                            isOverlayRunning -> ZeroXAccentBright
                                            hasOverlayPerm -> Color.White
                                            else -> Color.Black
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                OutlinedButton(
                                    onClick = onNavigateToOverlay,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dashboard_hud_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, MetallicSilverBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MetallicSilver)
                                ) {
                                    Text("Preview", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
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
                                        tint = MetallicSilverMuted,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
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

                // 10. CPU & THERMAL HARDWARE TELEMETRY CARD
                item {
                    DashboardCpuHardwareTelemetryCard(
                        stats = stats,
                        cpuTelemetry = cpuTelemetry
                    )
                }

                // 11. EXPANDABLE DEVICE TELEMETRY & ADVISOR CARD
                item {
                    DashboardDeviceTelemetryCard(
                        stats = stats,
                        bottleneckAnalysis = bottleneckAnalysis,
                        activeRecommendations = activeRecommendations,
                        onInspectClick = onOpenChecklistClick,
                        onDismissRecommendation = onDismissRecommendation
                    )
                }

                item { Spacer(modifier = Modifier.height(6.dp)) }
            }

            if (shouldShowBannerAd) {
                Surface(
                    color = CanvasMidnightDeep.copy(alpha = 0.94f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AdMobAdaptiveBannerSlot(
                        visibilityContext = homeBannerVisibility,
                        adManager = adManager,
                        testTagName = "dashboard_ad_banner_slot",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }

    // Session Validation / Permission Guidance Dialogs
    when (sessionLaunchPrompt) {
        is SessionLaunchPrompt.MissingOverlayPermission -> {
            AlertDialog(
                onDismissRequest = onDismissSessionPrompt,
                containerColor = SurfaceTitaniumElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("session_missing_overlay_dialog"),
                title = {
                    Text(
                        text = "Overlay Permission",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Allow 'Display over other apps' for the floating sidebar over ${sessionLaunchPrompt.gameTitle}.",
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
                            Text("Permission Center", color = ZeroXAccentSoft, fontWeight = FontWeight.Medium)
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
                        Text("Open Settings", color = Color.White, fontWeight = FontWeight.SemiBold)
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
                containerColor = SurfaceTitaniumElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("session_game_not_installed_dialog"),
                title = {
                    Text(
                        text = "Game Not Installed",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Text(
                        text = "${sessionLaunchPrompt.gameTitle} is not installed. Start Global Gaming Mode instead?",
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
                        Text("Start Global", color = Color.White, fontWeight = FontWeight.SemiBold)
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
                containerColor = SurfaceTitaniumElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("session_overlay_failed_dialog"),
                title = {
                    Text(
                        text = "Overlay Unavailable",
                        color = NeonOrange,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Text(
                        text = "${sessionLaunchPrompt.message} Session telemetry remains active.",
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
                        Text("OK", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
        null -> Unit
    }
}
