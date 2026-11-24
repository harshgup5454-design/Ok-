package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.GameBoostEmptyState
import com.example.ui.components.SectionLabel
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.TelemetryArcGauge
import com.example.ui.theme.*
import java.util.Locale

/**
 * Original geometric ZeroX vector card backdrop for installed games (no copied game posters).
 */
@Composable
fun ZeroXGeometricGameBackdrop(
    seedKey: String,
    accentColor: Color = ZeroXAccent,
    modifier: Modifier = Modifier
) {
    val variant = remember(seedKey) { (seedKey.hashCode() and 0x7fffffff) % 3 }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    DarkSurfaceElevated,
                    Color(0xFF121018),
                    DarkSurface
                ),
                start = Offset.Zero,
                end = Offset(w, h)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.18f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.85f, h * 0.18f)
        )

        // Subtle geometric slash lines unique to ZeroX branding
        val lineColor = accentColor.copy(alpha = 0.16f)
        val gridTint = Color.White.copy(alpha = 0.045f)
        for (i in 0..3) {
            val startX = w * (0.18f + i * 0.22f)
            drawLine(
                color = if (i == variant) lineColor else gridTint,
                start = Offset(startX, 0f),
                end = Offset(startX - h * 0.45f, h),
                strokeWidth = if (i == variant) 2.dp.toPx() else 1.dp.toPx()
            )
        }

        // Geometric corner chevron
        val cornerPath = Path().apply {
            moveTo(w * 0.65f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.42f)
            close()
        }
        drawPath(path = cornerPath, color = accentColor.copy(alpha = 0.08f))
    }
}

/**
 * Three-tile summary strip: Game Library, Gaming Tools, and System / Thermal Status.
 * Carries testTag("dashboard_protection_card") on the thermal tile (with optional expandable alert tray).
 */
@Composable
fun DashboardSummaryRow(
    installedGamesCount: Int,
    savedGamesCount: Int,
    toolsCount: Int,
    protectionStatus: GamingProtectionStatus,
    batteryTempC: Float,
    onOpenGameLibrary: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSmartGaming: () -> Unit
) {
    var alertsExpanded by remember { mutableStateOf(false) }

    val thermalTint = when (protectionStatus.overallSeverity) {
        ProtectionSeverity.CRITICAL -> NeonRed
        ProtectionSeverity.WARNING -> NeonOrange
        ProtectionSeverity.ADVISORY -> NeonCyan
        ProtectionSeverity.SAFE -> NeonGreen
    }
    val thermalShortStatus = when (protectionStatus.overallSeverity) {
        ProtectionSeverity.CRITICAL -> "Throttling"
        ProtectionSeverity.WARNING -> "Caution"
        ProtectionSeverity.ADVISORY -> "Advisory"
        ProtectionSeverity.SAFE -> "Normal"
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryBentoTile(
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_summary_library"),
                title = "Library",
                value = if (installedGamesCount > 0) "$installedGamesCount Ready" else "$savedGamesCount Saved",
                icon = Icons.Default.SportsEsports,
                accentColor = ZeroXAccentBright,
                onClick = onOpenGameLibrary
            )

            SummaryBentoTile(
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_summary_tools"),
                title = "Tools",
                value = "$toolsCount Tools",
                icon = Icons.Default.Build,
                accentColor = ZeroXAccentSoft,
                onClick = onOpenTools
            )

            SummaryBentoTile(
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_protection_card"),
                title = "Thermal",
                value = thermalShortStatus,
                icon = if (protectionStatus.overallSeverity == ProtectionSeverity.SAFE) {
                    Icons.Default.VerifiedUser
                } else {
                    Icons.Default.HealthAndSafety
                },
                accentColor = thermalTint,
                borderAccent = thermalTint.copy(alpha = 0.45f),
                onClick = {
                    if (protectionStatus.alerts.isNotEmpty()) alertsExpanded = !alertsExpanded
                    else onOpenSmartGaming()
                }
            )
        }

        AnimatedVisibility(visible = alertsExpanded && protectionStatus.alerts.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = DarkSurface,
                border = BorderStroke(1.dp, thermalTint.copy(alpha = 0.40f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = protectionStatus.headline,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        StatusPillBadge(text = thermalShortStatus.uppercase(), color = thermalTint)
                    }
                    protectionStatus.alerts.forEach { alert ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DarkSurfaceElevated,
                            border = BorderStroke(1.dp, DarkSurfaceBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(alert.title, color = thermalTint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(alert.recommendation, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                        }
                    }
                    TextButton(
                        onClick = onOpenSmartGaming,
                        modifier = Modifier
                            .align(Alignment.End)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Autopilot", color = ZeroXAccentSoft, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBentoTile(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    borderAccent: Color = DarkSurfaceBorder,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(14.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, borderAccent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(accentColor.copy(alpha = 0.09f), Color.Transparent)
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VisualGaugeCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    progress: Float
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(14.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkSurfaceBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.08f), Color.Transparent),
                        radius = 220f
                    )
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryArcGauge(
                    progress = progress,
                    accentColor = accentColor,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = TelemetryMonoStyle.copy(fontSize = 14.sp, lineHeight = 16.sp),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 12.sp),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Horizontal Installed-Games row with "See All" action, real app icons, original geometric
 * backdrop, and an actionable empty state when no games are added yet.
 */
@Composable
fun DashboardInstalledGamesRow(
    installedGames: List<GameProfile>,
    latestSession: BenchmarkSessionReport?,
    context: Context,
    onLaunchGame: (GameProfile) -> Unit,
    onNavigateToGamingSpace: () -> Unit,
    onNavigateToReports: () -> Unit
) {
    val libraryGames = remember(installedGames) {
        installedGames
            .filter { it.isInLibrary }
            .sortedWith(compareByDescending<GameProfile> { it.isInstalled }.thenByDescending { it.isFavorite })
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(
            text = "Games",
            accentColor = ZeroXAccent,
            trailingAction = {
                TextButton(
                    onClick = onNavigateToGamingSpace,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_see_all_games_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "See All",
                        color = ZeroXAccentSoft,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "See all games",
                        tint = ZeroXAccentSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )

        if (libraryGames.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_games_empty_state"),
                shape = RoundedCornerShape(16.dp),
                color = DarkSurface,
                border = BorderStroke(1.dp, DarkSurfaceBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                            shape = RoundedCornerShape(10.dp),
                            color = ZeroXAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ZeroXAccent.copy(alpha = 0.35f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SportsEsports,
                                    contentDescription = "No games",
                                    tint = ZeroXAccentBright,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Text(
                            text = "No games added",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onNavigateToGamingSpace,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZeroXAccent),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Add Games",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.testTag("dashboard_installed_games_row")
            ) {
                items(libraryGames, key = { it.id }) { game ->
                    val appIcon: ImageBitmap? = remember(game.packageName) {
                        GameSpaceManager.getAppIcon(context, game.packageName)
                    }
                    Surface(
                        modifier = Modifier
                            .width(136.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = game.isInstalled) { onLaunchGame(game) }
                            .testTag("dashboard_game_card_${game.id}"),
                        shape = RoundedCornerShape(16.dp),
                        color = DarkSurface,
                        border = BorderStroke(
                            1.dp,
                            if (game.isInstalled) DarkSurfaceBorderBright else DarkSurfaceBorder
                        )
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(62.dp)
                            ) {
                                ZeroXGeometricGameBackdrop(
                                    seedKey = game.packageName,
                                    accentColor = if (game.isFavorite) ZeroXAccentBright else ZeroXAccent,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(9.dp),
                                    contentAlignment = Alignment.BottomStart
                                ) {
                                    Surface(
                                        modifier = Modifier.size(40.dp),
                                        shape = RoundedCornerShape(11.dp),
                                        color = DarkBackground.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, DarkSurfaceBorderBright)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (appIcon != null) {
                                                Image(
                                                    bitmap = appIcon,
                                                    contentDescription = game.name,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(11.dp))
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.SportsEsports,
                                                    contentDescription = game.name,
                                                    tint = ZeroXAccentSoft,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (game.isFavorite) {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = "Favorite",
                                        tint = ZeroXAccentBright,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(14.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.padding(9.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = game.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (game.isInstalled) "${game.fpsLock} FPS" else "Missing",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (game.isInstalled) NeonCyan else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Button(
                                    onClick = { onLaunchGame(game) },
                                    enabled = game.isInstalled,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ZeroXAccent,
                                        disabledContainerColor = DarkSurfaceVariant
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .then(
                                            if (game.id == libraryGames.firstOrNull()?.id) {
                                                Modifier.testTag("dashboard_quick_launch_button")
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play ${game.name}",
                                        tint = if (game.isInstalled) Color.White else TextMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (game.isInstalled) "Play" else "Missing",
                                        color = if (game.isInstalled) Color.White else TextMuted,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (latestSession != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onNavigateToReports() },
                shape = RoundedCornerShape(14.dp),
                color = DarkSurface,
                border = BorderStroke(1.dp, DarkSurfaceBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val mins = latestSession.durationSeconds / 60
                    val secs = latestSession.durationSeconds % 60
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = ZeroXAccentSoft, modifier = Modifier.size(16.dp))
                        Text(
                            text = String.format(Locale.US, "Last: %s • %dm %02ds", latestSession.gameTitle, mins, secs),
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = "View Reports", tint = ZeroXAccentSoft, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
