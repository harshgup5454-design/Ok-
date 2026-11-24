package com.example

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.SPLASH_ANIMATION_DURATION_MS
import com.example.ui.screens.SplashTransitionOverlay
import com.example.ui.screens.computeSplashTimelineState
import com.example.ui.theme.GameBoostTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SplashStartupAnimationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun resetAccessibilityAndPowerFlags() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        Shadows.shadowOf(pm).setIsPowerSaveMode(false)
    }

    @Test
    fun timelinePhasesFollowTwoSecondSpecification() {
        assertEquals(2000, SPLASH_ANIMATION_DURATION_MS)

        // 0.0 - 0.4s: center crimson glow forms on dark background, streaks not yet visible
        val phase1 = computeSplashTimelineState(progress = 0.12f, reducedMotion = false)
        assertTrue(phase1.glowAlpha > 0f)
        assertEquals(0f, phase1.streakAProgress, 0.001f)
        assertEquals(0f, phase1.streakBProgress, 0.001f)
        assertEquals(0f, phase1.pulseIntensity, 0.001f)
        assertEquals(1f, phase1.overlayAlpha, 0.001f)

        // 0.4 - 1.1s: two streaks sweep in from opposite directions and cross
        val phase2 = computeSplashTimelineState(progress = 0.37f, reducedMotion = false)
        assertTrue(phase2.streakAProgress in 0.05f..0.95f)
        assertTrue(phase2.streakBProgress in 0.05f..0.95f)
        assertEquals(0f, phase2.pulseIntensity, 0.001f)
        assertEquals(1f, phase2.overlayAlpha, 0.001f)

        // 1.1 - 1.6s: streaks complete, restrained crimson energy pulse travels across X
        val phase3 = computeSplashTimelineState(progress = 0.675f, reducedMotion = false)
        assertEquals(1f, phase3.streakAProgress, 0.001f)
        assertEquals(1f, phase3.streakBProgress, 0.001f)
        assertTrue(phase3.pulseIntensity > 0.5f)
        assertEquals(1f, phase3.overlayAlpha, 0.001f)

        // 1.6 - 1.78s: clean crisp hold
        val phase4Hold = computeSplashTimelineState(progress = 0.84f, reducedMotion = false)
        assertEquals(1f, phase4Hold.streakAProgress, 0.001f)
        assertEquals(1f, phase4Hold.streakBProgress, 0.001f)
        assertEquals(0f, phase4Hold.pulseIntensity, 0.001f)
        assertEquals(1f, phase4Hold.overlayAlpha, 0.001f)

        // 1.78 - 2.0s: smooth fade transition out
        val phase4Fade = computeSplashTimelineState(progress = 0.95f, reducedMotion = false)
        assertTrue(phase4Fade.overlayAlpha in 0.01f..0.99f)

        val end = computeSplashTimelineState(progress = 1.0f, reducedMotion = false)
        assertEquals(0f, end.overlayAlpha, 0.001f)
    }

    @Test
    fun reducedMotionStateUsesStaticXWithNoStreakOrPulseMotion() {
        val start = computeSplashTimelineState(progress = 0.1f, reducedMotion = true)
        assertEquals(1f, start.streakAProgress, 0.001f)
        assertEquals(1f, start.streakBProgress, 0.001f)
        assertEquals(0f, start.pulseIntensity, 0.001f)
        assertEquals(1f, start.overlayAlpha, 0.001f)

        val endFade = computeSplashTimelineState(progress = 0.85f, reducedMotion = true)
        assertTrue(endFade.overlayAlpha < 1f)
    }

    @Test
    fun splashShowsOnlyXSymbolWithNoTextOrLoadingBarAndSupportsTapToSkip() {
        var dismissed = false
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.setContent {
            GameBoostTheme {
                SplashTransitionOverlay(
                    visible = true,
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(450L)

        composeTestRule.onNodeWithTag("splash_screen_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_x_logo").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("ZeroX Boost startup logo").assertIsDisplayed()

        // Must show only the X symbol — no app title, subtitle, or loading captions
        composeTestRule.onNodeWithText("ZeroX BOOST", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("HARDWARE TELEMETRY", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Non-Root", substring = true, ignoreCase = true).assertDoesNotExist()

        assertFalse(dismissed)
        composeTestRule.onNodeWithTag("splash_screen_overlay").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun splashCompletesAndDismissesWithinTwoSeconds() {
        var dismissed = false
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.setContent {
            GameBoostTheme {
                SplashTransitionOverlay(
                    visible = true,
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(1500L)
        assertFalse(dismissed)

        composeTestRule.mainClock.advanceTimeBy(600L)
        assertTrue(dismissed)
    }

    @Test
    fun splashAutoDismissesQuicklyWhenReducedMotionEnabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        var dismissed = false
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.setContent {
            GameBoostTheme {
                SplashTransitionOverlay(
                    visible = true,
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(450L)
        assertTrue(dismissed)
    }
}
