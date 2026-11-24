package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

fun isRunningUnderRobolectric(): Boolean {
    return Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
}

internal const val SPLASH_ANIMATION_DURATION_MS = 2000
internal const val SPLASH_REDUCED_MOTION_DURATION_MS = 250L

internal data class SplashTimelineState(
    val glowAlpha: Float,
    val glowScale: Float,
    val streakAProgress: Float,
    val streakBProgress: Float,
    val pulseProgress: Float,
    val pulseIntensity: Float,
    val logoScale: Float,
    val overlayAlpha: Float
)

internal fun computeSplashTimelineState(
    progress: Float,
    reducedMotion: Boolean
): SplashTimelineState {
    val t = progress.coerceIn(0f, 1f)
    if (reducedMotion) {
        val fadeOut = if (t <= 0.65f) 1f else {
            1f - FastOutSlowInEasing.transform(((t - 0.65f) / 0.35f).coerceIn(0f, 1f))
        }
        return SplashTimelineState(
            glowAlpha = 0.28f * fadeOut,
            glowScale = 1f,
            streakAProgress = 1f,
            streakBProgress = 1f,
            pulseProgress = 0f,
            pulseIntensity = 0f,
            logoScale = 1f,
            overlayAlpha = fadeOut
        )
    }

    // 0.0 - 0.4s (t: 0.00 -> 0.20): Crimson center glow forms on obsidian background
    val glowForm = FastOutSlowInEasing.transform((t / 0.20f).coerceIn(0f, 1f))
    val glowSettle = if (t < 0.55f) 1f else {
        1f - 0.22f * FastOutSlowInEasing.transform(((t - 0.55f) / 0.25f).coerceIn(0f, 1f))
    }

    // 0.4 - 1.1s (t: 0.20 -> 0.55): Two sleek light streaks sweep in from opposite directions and cross
    val streakA = FastOutSlowInEasing.transform(((t - 0.20f) / 0.33f).coerceIn(0f, 1f))
    val streakB = FastOutSlowInEasing.transform(((t - 0.22f) / 0.33f).coerceIn(0f, 1f))

    // 1.1 - 1.6s (t: 0.55 -> 0.80): Restrained crimson energy pulse travels across the X and settles
    val pulseNorm = ((t - 0.55f) / 0.25f).coerceIn(0f, 1f)
    val pulsePos = FastOutSlowInEasing.transform(pulseNorm)
    val pulseIntensity = if (t in 0.55f..0.80f) {
        sin(pulseNorm * PI).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val settleScale = if (t in 0.55f..0.80f) {
        1f + 0.025f * pulseIntensity
    } else {
        1f
    }

    // 1.6 - 2.0s (t: 0.80 -> 1.00): Hold cleanly (1.6 - 1.78s), then smooth fade to home (1.78 - 2.0s)
    val exitFade = if (t <= 0.89f) {
        1f
    } else {
        1f - FastOutSlowInEasing.transform(((t - 0.89f) / 0.11f).coerceIn(0f, 1f))
    }
    val exitScale = if (t <= 0.89f) {
        settleScale
    } else {
        1f + 0.018f * FastOutSlowInEasing.transform(((t - 0.89f) / 0.11f).coerceIn(0f, 1f))
    }

    return SplashTimelineState(
        glowAlpha = (0.36f * glowForm * glowSettle).coerceIn(0f, 1f),
        glowScale = 0.72f + 0.28f * glowForm,
        streakAProgress = streakA,
        streakBProgress = streakB,
        pulseProgress = pulsePos,
        pulseIntensity = pulseIntensity,
        logoScale = exitScale,
        overlayAlpha = exitFade
    )
}

/**
 * Clean 2-second obsidian-and-crimson X emblem startup animation.
 * Shows only the X mark (no text, captions, or loading bar), honors reduced-motion settings,
 * allows instant tap-to-skip, and never blocks background initialization.
 */
@Composable
fun SplashTransitionOverlay(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val timeline = remember { Animatable(0f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) return@LaunchedEffect
        timeline.snapTo(0f)
        if (reducedMotion) {
            delay(SPLASH_REDUCED_MOTION_DURATION_MS)
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 120, easing = LinearEasing)
            )
            currentOnDismiss()
        } else {
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = SPLASH_ANIMATION_DURATION_MS, easing = LinearEasing)
            )
            currentOnDismiss()
        }
    }

    val state = computeSplashTimelineState(
        progress = timeline.value,
        reducedMotion = reducedMotion
    )

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = if (timeline.value >= 0.99f) ExitTransition.None else fadeOut(tween(120))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(state.overlayAlpha)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DeepNavyBg,
                            DarkBackground,
                            Color(0xFF040406)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = currentOnDismiss
                    )
                    .testTag("splash_screen_overlay")
            )
            Canvas(
                modifier = Modifier
                    .size(164.dp)
                    .semantics { contentDescription = "ZeroX Boost startup logo" }
                    .testTag("splash_x_logo")
            ) {
                drawZeroXStartupMark(state)
            }
        }
    }
}

private fun DrawScope.drawZeroXStartupMark(state: SplashTimelineState) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val half = size.minDimension * 0.34f
    val cut = half * 0.35f

    // Phase 1 & ambient atmospheric crimson center glow
    if (state.glowAlpha > 0.005f) {
        val outerRadius = size.minDimension * 0.56f * state.glowScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ZeroXAccent.copy(alpha = state.glowAlpha),
                    ZeroXAccentDeep.copy(alpha = state.glowAlpha * 0.45f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = outerRadius
            ),
            radius = outerRadius,
            center = Offset(cx, cy)
        )
    }

    // Center flare when the two streaks cross (~0.75s) or energy pulse passes (~1.35s)
    val crossProximity = if (state.streakAProgress in 0.25f..0.78f) {
        val norm = 1f - (kotlin.math.abs(state.streakAProgress - 0.5f) / 0.28f).coerceIn(0f, 1f)
        norm * 0.34f
    } else 0f
    val coreFlashAlpha = (crossProximity + state.pulseIntensity * 0.30f).coerceIn(0f, 0.45f)
    if (coreFlashAlpha > 0.01f) {
        val coreRadius = half * 0.68f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ZeroXAccentSoft.copy(alpha = coreFlashAlpha),
                    ZeroXAccentBright.copy(alpha = coreFlashAlpha * 0.4f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = coreRadius
            ),
            radius = coreRadius,
            center = Offset(cx, cy)
        )
    }

    // Chiseled Blade A (\: Top-Left -> Bottom-Right) and Blade B (/: Top-Right -> Bottom-Left)
    val bladeAPath = Path().apply {
        moveTo(cx - half, cy - half)
        lineTo(cx - half + cut, cy - half)
        lineTo(cx + half, cy + half)
        lineTo(cx + half - cut, cy + half)
        close()
    }
    val bladeBPath = Path().apply {
        moveTo(cx + half - cut, cy - half)
        lineTo(cx + half, cy - half)
        lineTo(cx - half + cut, cy + half)
        lineTo(cx - half, cy + half)
        close()
    }

    val startA = Offset(cx - half + cut * 0.5f, cy - half)
    val endA = Offset(cx + half - cut * 0.5f, cy + half)
    val startB = Offset(cx + half - cut * 0.5f, cy - half)
    val endB = Offset(cx - half + cut * 0.5f, cy + half)

    scale(scale = state.logoScale, pivot = Offset(cx, cy)) {
        // Draw Blade A revealed behind streak A
        if (state.streakAProgress > 0.005f) {
            drawRevealedBlade(
                bladePath = bladeAPath,
                start = startA,
                end = endA,
                progress = state.streakAProgress,
                halfSpan = half,
                primaryBrush = Brush.linearGradient(
                    colors = listOf(ZeroXAccentDeep, ZeroXAccent, ZeroXAccentBright),
                    start = Offset(cx - half, cy - half),
                    end = Offset(cx + half, cy + half)
                )
            )
        }

        // Draw Blade B revealed behind streak B from opposite side
        if (state.streakBProgress > 0.005f) {
            drawRevealedBlade(
                bladePath = bladeBPath,
                start = startB,
                end = endB,
                progress = state.streakBProgress,
                halfSpan = half,
                primaryBrush = Brush.linearGradient(
                    colors = listOf(ZeroXAccentBright, ZeroXAccent, ZeroXAccentDeep),
                    start = Offset(cx + half, cy - half),
                    end = Offset(cx - half, cy + half)
                )
            )
        }

        // Phase 3: Restrained crimson energy pulse traveling cleanly across the formed X
        if (state.pulseIntensity > 0.005f &&
            state.streakAProgress >= 0.99f &&
            state.streakBProgress >= 0.99f
        ) {
            val unionX = Path().apply {
                op(bladeAPath, bladeBPath, PathOperation.Union)
            }
            val sweepX = (cx - half * 1.35f) + (half * 2.7f) * state.pulseProgress
            val bandHalf = half * 0.48f
            clipPath(unionX) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            ZeroXAccentBright.copy(alpha = 0.55f * state.pulseIntensity),
                            TextPrimary.copy(alpha = 0.72f * state.pulseIntensity),
                            ZeroXAccentSoft.copy(alpha = 0.45f * state.pulseIntensity),
                            Color.Transparent
                        ),
                        start = Offset(sweepX - bandHalf, cy - half),
                        end = Offset(sweepX + bandHalf, cy + half)
                    ),
                    topLeft = Offset(cx - half * 1.2f, cy - half * 1.2f),
                    size = androidx.compose.ui.geometry.Size(half * 2.4f, half * 2.4f)
                )
            }
        }
    }
}

private fun DrawScope.drawRevealedBlade(
    bladePath: Path,
    start: Offset,
    end: Offset,
    progress: Float,
    halfSpan: Float,
    primaryBrush: Brush
) {
    val clamped = progress.coerceIn(0f, 1f)
    val vx = end.x - start.x
    val vy = end.y - start.y
    val len = hypot(vx, vy).coerceAtLeast(1f)
    val ux = vx / len
    val uy = vy / len
    val nx = -uy
    val ny = ux

    val padBack = halfSpan * 0.45f
    val frontDist = len * clamped + (if (clamped >= 0.999f) padBack else 0f)
    val perpWidth = halfSpan * 0.65f

    val backCenter = Offset(start.x - ux * padBack, start.y - uy * padBack)
    val frontCenter = Offset(start.x + ux * frontDist, start.y + uy * frontDist)

    val revealMask = Path().apply {
        moveTo(backCenter.x + nx * perpWidth, backCenter.y + ny * perpWidth)
        lineTo(frontCenter.x + nx * perpWidth, frontCenter.y + ny * perpWidth)
        lineTo(frontCenter.x - nx * perpWidth, frontCenter.y - ny * perpWidth)
        lineTo(backCenter.x - nx * perpWidth, backCenter.y - ny * perpWidth)
        close()
    }

    clipPath(revealMask) {
        drawPath(path = bladePath, brush = primaryBrush)
        // Subtle crisp ridge highlight down the inner spine of the blade
        drawLine(
            color = ZeroXAccentSoft.copy(alpha = 0.34f),
            start = start,
            end = end,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Butt
        )
    }

    // Sleek leading light streak while the arm sweeps in (0.4 - 1.1s)
    if (clamped in 0.01f..0.995f) {
        val streakFade = if (clamped > 0.85f) (1f - clamped) / 0.15f else 1f
        val head = Offset(start.x + ux * (len * clamped), start.y + uy * (len * clamped))
        val tailFraction = (clamped - 0.38f).coerceAtLeast(0f)
        val tail = Offset(start.x + ux * (len * tailFraction), start.y + uy * (len * tailFraction))

        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    ZeroXAccentBright.copy(alpha = 0.72f * streakFade),
                    TextPrimary.copy(alpha = 0.92f * streakFade)
                ),
                start = tail,
                end = head
            ),
            start = tail,
            end = head,
            strokeWidth = 3.2.dp.toPx(),
            cap = StrokeCap.Round
        )

        val tipGlowRadius = halfSpan * 0.24f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    TextPrimary.copy(alpha = 0.85f * streakFade),
                    ZeroXAccentBright.copy(alpha = 0.45f * streakFade),
                    Color.Transparent
                ),
                center = head,
                radius = tipGlowRadius
            ),
            radius = tipGlowRadius,
            center = head
        )
    }
}

@Composable
fun AboutGameBoostScreen(
    onBackClick: () -> Unit,
    onOpenHelpFaq: () -> Unit,
    onOpenPermissionCenter: () -> Unit
) {
    BackHandler { onBackClick() }

    GameBoostAppBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("about_gameboost_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GameBoostScreenHeader(
                    title = "About ZeroX Boost",
                    subtitle = "Engineering integrity, architecture & device transparency",
                    onBackClick = onBackClick,
                    backButtonTestTag = "about_back_button"
                )
            }

            item {
                GameBoostHeroCard {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.gameboost_logo),
                            contentDescription = "ZeroX Boost Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black)
                                .border(
                                    1.5.dp,
                                    Brush.linearGradient(listOf(NeonPurpleBright, NeonPurple, NeonCyan)),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(5.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ZeroX BOOST",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                StatusPillBadge(text = "v${BuildConfig.VERSION_NAME}", color = NeonPurpleBright, showDot = false)
                            }
                            Text(
                                text = "Build ${BuildConfig.VERSION_CODE} • Target API 35 (Android 15 Ready)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Runs cleanly in standard unrooted Android user space.",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonGreen
                            )
                        }
                    }
                }
            }

            item {
                SectionLabel("Engineering Standards", accentColor = NeonCyan)
            }

            item {
                GameBoostSurfaceCard {
                    AboutPrincipleItem(
                        icon = Icons.Default.VerifiedUser,
                        tint = NeonGreen,
                        title = "Zero Fake Telemetry Guarantee",
                        body = "ZeroX Boost never fabricates FPS counters, game-server ping, GPU clock boosts, or memory freed percentages. When Android isolates a metric, we explicitly mark it Unavailable or show the official PowerManager / system value."
                    )
                    HorizontalDivider(color = DarkSurfaceBorder)
                    AboutPrincipleItem(
                        icon = Icons.Default.Security,
                        tint = NeonCyan,
                        title = "Zero Game Tampering & Anti-Cheat Safe",
                        body = "We never inject libraries, patch APK/OBB assets, or inspect another game's memory. Sensitivity calculations and tuning guides provide clear reference numbers you apply inside your game."
                    )
                    HorizontalDivider(color = DarkSurfaceBorder)
                    AboutPrincipleItem(
                        icon = Icons.Default.Restore,
                        tint = NeonPurpleBright,
                        title = "Reversible System Profiles",
                        body = "Whenever Autopilot or Device Control adjusts brightness, screen timeout, auto-rotate, or Do Not Disturb, your baseline values are stored locally in Room so they restore cleanly on exit."
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenHelpFaq,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("about_open_faq_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Help & FAQ", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenPermissionCenter,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPurpleBright),
                        border = BorderStroke(1.dp, NeonPurpleBright.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Permissions", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutPrincipleItem(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = RoundedCornerShape(10.dp),
            color = tint.copy(alpha = 0.14f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

private data class FaqEntry(
    val id: String,
    val category: String,
    val question: String,
    val answer: String
)

@Composable
fun HelpFaqScreen(
    onBackClick: () -> Unit,
    onOpenPermissionCenter: () -> Unit
) {
    BackHandler { onBackClick() }

    val faqs = remember {
        listOf(
            FaqEntry(
                id = "fps",
                category = "Telemetry",
                question = "Why does ZeroX Boost show FPS as Unavailable unless I log it?",
                answer = "On standard unrooted Android devices, the OS sandbox isolates each app's graphics surface buffer. Third-party apps cannot read another game's live render FPS without root, ADB, or OEM-privileged APIs. ZeroX Boost provides the Display Refresh Rate (Hz), PowerManager thermal status, and lets you log observed FPS from OEM overlays (like Xiaomi Game Turbo or Samsung Game Plugins)."
            ),
            FaqEntry(
                id = "overlay",
                category = "Overlay",
                question = "Floating sidebar doesn't appear on Xiaomi / HyperOS / MIUI",
                answer = "On Xiaomi, Redmi, and POCO devices, grant 'Display over other apps' in Permission Center AND enable 'Display pop-up windows while running in the background' inside Android Settings -> Apps -> ZeroX Boost -> Other permissions. Also disable battery optimization restrictions if the OS kills background services."
            ),
            FaqEntry(
                id = "ping",
                category = "Network",
                question = "How does Gateway Ping differ from in-game server ping?",
                answer = "Network Intelligence measures real TCP socket round-trip time (8.8.8.8:53), DNS resolution latency, and RFC 3393 jitter between your device and public internet infrastructure. Actual in-game ping depends on the distance to your specific match server."
            ),
            FaqEntry(
                id = "autopilot",
                category = "Autopilot",
                question = "What settings can Autopilot safely change and restore?",
                answer = "When authorized via Modify System Settings and Do Not Disturb Access, Autopilot adjusts Screen Brightness, Screen Timeout, Auto-Rotate lock, and DND interruption filter—and saves your original system baseline in local storage so settings revert when your session ends."
            ),
            FaqEntry(
                id = "pro",
                category = "Billing",
                question = "Do I need ZeroX Boost Pro to use diagnostics or the sidebar?",
                answer = "No. Core hardware telemetry, Game Space, Network Intelligence, Benchmark Lab, Aim Lab, ZeroX Autopilot, and the Floating Sidebar are 100% free. Optional ZeroX Boost Pro removes idle ads, unlocks Purple/Green/OLED sidebar accents, adds Pro profile presets, and expands report history/export."
            )
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>("fps") }

    val filteredFaqs = remember(searchQuery, faqs) {
        if (searchQuery.isBlank()) faqs
        else faqs.filter {
            it.question.contains(searchQuery, ignoreCase = true) ||
                it.answer.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    GameBoostAppBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("help_faq_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GameBoostScreenHeader(
                    title = "Help & FAQ",
                    subtitle = "Answers about telemetry accuracy, overlay setup, and privacy",
                    onBackClick = onBackClick,
                    backButtonTestTag = "faq_back_button"
                )
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search questions or topics...", color = TextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NeonPurpleBright) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonPurpleBright,
                        unfocusedBorderColor = DarkSurfaceBorder,
                        focusedContainerColor = DarkSurface,
                        unfocusedContainerColor = DarkSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filteredFaqs.isEmpty()) {
                item {
                    GameBoostEmptyState(
                        icon = Icons.Default.SearchOff,
                        title = "No Matching Topics",
                        description = "Try searching for 'overlay', 'ping', 'FPS', 'Autopilot', or 'Pro'.",
                        actionLabel = "Clear Search",
                        onActionClick = { searchQuery = "" }
                    )
                }
            } else {
                items(filteredFaqs, key = { it.id }) { faq ->
                    val isExpanded = expandedId == faq.id
                    GameBoostSurfaceCard(
                        borderColor = if (isExpanded) NeonPurpleBright.copy(alpha = 0.55f) else DarkSurfaceBorder,
                        modifier = Modifier.clickable {
                            expandedId = if (isExpanded) null else faq.id
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                StatusPillBadge(text = faq.category.uppercase(), color = NeonCyan, showDot = false)
                                Text(
                                    text = faq.question,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                tint = NeonPurpleBright
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HorizontalDivider(color = DarkSurfaceBorder)
                                Text(
                                    text = faq.answer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            item {
                GameBoostSurfaceCard(containerColor = DarkSurfaceElevated) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Still need permission help?", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Inspect live Android permission status in Permission Center.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Button(
                            onClick = onOpenPermissionCenter,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonPurpleBright),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Open", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
