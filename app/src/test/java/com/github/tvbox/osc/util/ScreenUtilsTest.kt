package com.github.tvbox.osc.util

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import com.github.tvbox.osc.base.ScreenController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenUtilsTest {

    @Test
    fun isTvHandlesNullAndStubUnitTestContextSafely() {
        assertFalse(ScreenUtils.isTv(null))
        val stubContext: Context = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
            override fun getResources(): Resources? = null
            override fun getPackageManager(): PackageManager? = null
        }
        assertFalse(ScreenUtils.isTv(stubContext))
    }

    @Test
    fun detectsAndroidTvAndGoogleTvDevices() {
        assertTrue(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_TELEVISION,
                configUiMode = Configuration.UI_MODE_TYPE_TELEVISION,
                hasTelevisionFeature = true,
                hasLeanbackFeature = true
            )
        )
        assertTrue(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configUiMode = Configuration.UI_MODE_TYPE_TELEVISION,
                hasLeanbackOnlyFeature = true
            )
        )
        assertTrue(
            detect(
                uiModeManagerType = null,
                configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanbackFeature = true,
                hasTouchscreenFeature = false
            )
        )
        assertTrue(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                hasTelevisionFeature = true,
                hasTouchscreenFeature = true
            )
        )
        assertTrue(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanbackOnlyFeature = true,
                hasTouchscreenFeature = true
            )
        )
    }

    @Test
    fun detectsGenericTouchlessAospTvBoxes() {
        assertTrue(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                configTouchscreen = Configuration.TOUCHSCREEN_NOTOUCH,
                hasTouchscreenFeature = false,
                hasTelephonyFeature = false
            )
        )
        assertTrue(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                configNavigation = Configuration.NAVIGATION_DPAD,
                hasTouchscreenFeature = false,
                hasTelephonyFeature = false
            )
        )
    }

    @Test
    fun doesNotMisclassifyPhonesFoldablesWifiTabletsOrDesktopMode() {
        // Standard Android phone
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                configTouchscreen = Configuration.TOUCHSCREEN_FINGER,
                hasTouchscreenFeature = true,
                hasTelephonyFeature = true
            )
        )
        // Wi-Fi-only tablet (no telephony radio, large/xlarge screen, touchscreen present)
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                configTouchscreen = Configuration.TOUCHSCREEN_FINGER,
                hasTouchscreenFeature = true,
                hasTelephonyFeature = false
            )
        )
        // Foldable device without active telephony
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
                configTouchscreen = Configuration.TOUCHSCREEN_FINGER,
                hasTouchscreenFeature = true,
                hasTelephonyFeature = false
            )
        )
        // Phone/tablet in desktop/DeX mode
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_DESK,
                configUiMode = Configuration.UI_MODE_TYPE_DESK,
                configTouchscreen = Configuration.TOUCHSCREEN_FINGER,
                hasTouchscreenFeature = true,
                hasTelephonyFeature = false
            )
        )
        // Touch tablet that happens to report Leanback without TV mode
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configTouchscreen = Configuration.TOUCHSCREEN_FINGER,
                hasLeanbackFeature = true,
                hasTouchscreenFeature = true
            )
        )
    }

    @Test
    fun excludesWatchAutomotiveAndPcFormFactors() {
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_WATCH,
                configTouchscreen = Configuration.TOUCHSCREEN_NOTOUCH,
                hasWatchFeature = true
            )
        )
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_CAR,
                configTouchscreen = Configuration.TOUCHSCREEN_NOTOUCH,
                hasAutomotiveFeature = true
            )
        )
        assertFalse(
            detect(
                uiModeManagerType = Configuration.UI_MODE_TYPE_NORMAL,
                configTouchscreen = Configuration.TOUCHSCREEN_NOTOUCH,
                hasPcFeature = true
            )
        )
        // Bare unconfigured stub defaults do not falsely trigger TV mode
        assertFalse(detect())
    }

    @Test
    fun createTvOverrideConfigurationPreservesNightModeAndSetsTvUiMode() {
        val nightSource = Configuration().apply {
            fontScale = 1.25f
            uiMode = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_YES
            orientation = Configuration.ORIENTATION_PORTRAIT
        }
        val nightOverride = ScreenUtils.createTvOverrideConfiguration(nightSource)
        assertEquals(ScreenUtils.TV_FONT_SCALE, nightOverride.fontScale)
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, nightOverride.orientation)
        assertEquals(
            Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES,
            nightOverride.uiMode
        )

        val largeFontSource = Configuration().apply {
            fontScale = 1.5f
            uiMode = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_YES
        }
        assertEquals(1.5f, ScreenUtils.createTvOverrideConfiguration(largeFontSource).fontScale)

        val daySource = Configuration().apply {
            uiMode = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_NO
        }
        val dayOverride = ScreenUtils.createTvOverrideConfiguration(daySource)
        assertEquals(
            Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO,
            dayOverride.uiMode
        )
    }

    @Test
    fun screenControllerMetricsNeverTreatTvAsPhonePortrait() {
        assertFalse(ScreenController.computeIsPhonePortrait(isTv = true, orientation = Configuration.ORIENTATION_PORTRAIT))
        assertFalse(ScreenController.computeIsPhonePortrait(isTv = true, orientation = Configuration.ORIENTATION_LANDSCAPE))
        assertTrue(ScreenController.computeIsPhonePortrait(isTv = false, orientation = Configuration.ORIENTATION_PORTRAIT))
        assertFalse(ScreenController.computeIsPhonePortrait(isTv = false, orientation = Configuration.ORIENTATION_LANDSCAPE))

        assertTrue(ScreenController.computeIsBaseOnWidth(isPhonePortrait = false, widthPx = 1920, heightPx = 1080))
        assertEquals(1280f, ScreenController.computeSizeInDp(isPhonePortrait = false, baseOnWidth = true))
        assertEquals(720f, ScreenController.computeSizeInDp(isPhonePortrait = false, baseOnWidth = false))
        assertEquals(392f, ScreenController.computeSizeInDp(isPhonePortrait = true, baseOnWidth = true))
    }

    @Test
    fun isTvDoesNotRecurseWhenResourcesDelegatesBackToIsTv() {
        var depth = 0
        val reentrantContext: Context = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
            override fun getPackageManager(): PackageManager? = null
            override fun getResources(): Resources? {
                depth++
                if (depth == 1) {
                    // Simulate ScreenController.getResources() -> AutoSize -> ScreenUtils.isTv()
                    assertFalse(ScreenUtils.isTv(this))
                }
                check(depth <= 2) { "Infinite recursion in ScreenUtils.isTv" }
                return null
            }
        }
        assertFalse(ScreenUtils.isTv(reentrantContext))
        assertEquals(2, depth)
    }

    private fun detect(
        uiModeManagerType: Int? = null,
        configUiMode: Int = Configuration.UI_MODE_TYPE_UNDEFINED,
        configTouchscreen: Int = Configuration.TOUCHSCREEN_UNDEFINED,
        configNavigation: Int = Configuration.NAVIGATION_UNDEFINED,
        hasTelevisionFeature: Boolean = false,
        hasLeanbackFeature: Boolean = false,
        hasLeanbackOnlyFeature: Boolean = false,
        hasTouchscreenFeature: Boolean = false,
        hasWatchFeature: Boolean = false,
        hasAutomotiveFeature: Boolean = false,
        hasPcFeature: Boolean = false,
        hasTelephonyFeature: Boolean = false
    ): Boolean = ScreenUtils.detectTv(
        uiModeManagerType = uiModeManagerType,
        configUiMode = configUiMode,
        configTouchscreen = configTouchscreen,
        configNavigation = configNavigation,
        hasTelevisionFeature = hasTelevisionFeature,
        hasLeanbackFeature = hasLeanbackFeature,
        hasLeanbackOnlyFeature = hasLeanbackOnlyFeature,
        hasTouchscreenFeature = hasTouchscreenFeature,
        hasWatchFeature = hasWatchFeature,
        hasAutomotiveFeature = hasAutomotiveFeature,
        hasPcFeature = hasPcFeature,
        hasTelephonyFeature = hasTelephonyFeature
    )
}
