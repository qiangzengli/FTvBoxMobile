package com.github.tvbox.osc.util

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.Context.UI_MODE_SERVICE
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.DisplayMetrics

object ScreenUtils {

    private const val FEATURE_LEANBACK_ONLY = "android.software.leanback_only"
    private const val FEATURE_PC = "android.hardware.type.pc"

    @JvmStatic
    fun getSqrt(activity: Activity): Double {
        val wm = activity.windowManager
        val dm = DisplayMetrics()
        wm.defaultDisplay.getMetrics(dm)
        val x = Math.pow((dm.widthPixels / dm.xdpi).toDouble(), 2.0)
        val y = Math.pow((dm.heightPixels / dm.ydpi).toDouble(), 2.0)
        return Math.sqrt(x + y)
    }

    @JvmStatic
    fun isTv(context: Context?): Boolean {
        if (context == null) return false
        val uiModeManagerType = try {
            (context.getSystemService(UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        } catch (_: Throwable) {
            null
        }
        if (uiModeManagerType == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true
        }
        val config = try {
            context.resources?.configuration
        } catch (_: Throwable) {
            null
        }
        val pm = try {
            context.packageManager
        } catch (_: Throwable) {
            null
        }
        val hasFeature = { name: String ->
            try {
                pm?.hasSystemFeature(name) == true
            } catch (_: Throwable) {
                false
            }
        }
        return detectTv(
            uiModeManagerType = uiModeManagerType,
            configUiMode = config?.uiMode ?: Configuration.UI_MODE_TYPE_UNDEFINED,
            configTouchscreen = config?.touchscreen ?: Configuration.TOUCHSCREEN_UNDEFINED,
            configNavigation = config?.navigation ?: Configuration.NAVIGATION_UNDEFINED,
            hasTelevisionFeature = hasFeature(PackageManager.FEATURE_TELEVISION),
            hasLeanbackFeature = hasFeature(PackageManager.FEATURE_LEANBACK),
            hasLeanbackOnlyFeature = hasFeature(FEATURE_LEANBACK_ONLY),
            hasTouchscreenFeature = hasFeature(PackageManager.FEATURE_TOUCHSCREEN),
            hasWatchFeature = hasFeature(PackageManager.FEATURE_WATCH),
            hasAutomotiveFeature = hasFeature(PackageManager.FEATURE_AUTOMOTIVE),
            hasPcFeature = hasFeature(FEATURE_PC),
            hasTelephonyFeature = hasFeature(PackageManager.FEATURE_TELEPHONY)
        )
    }

    internal const val TV_FONT_SCALE = 1.28f

    internal fun createTvOverrideConfiguration(source: Configuration): Configuration =
        Configuration().apply {
            fontScale = maxOf(source.fontScale, TV_FONT_SCALE)
            uiMode = (source.uiMode and Configuration.UI_MODE_NIGHT_MASK) or
                Configuration.UI_MODE_TYPE_TELEVISION
            orientation = Configuration.ORIENTATION_LANDSCAPE
        }

    internal fun tvConfigurationOverride(context: Context, isTv: Boolean = isTv(context)): Configuration? {
        if (!isTv) return null
        val source = context.resources.configuration
        if ((source.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION &&
            source.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            source.fontScale >= TV_FONT_SCALE
        ) {
            return null
        }
        // The screen inflates before the host applies its requested orientation.
        // A portrait-qualified layout otherwise takes precedence over layout-television.
        return createTvOverrideConfiguration(source)
    }

    internal fun detectTv(
        uiModeManagerType: Int?,
        configUiMode: Int,
        configTouchscreen: Int,
        configNavigation: Int,
        hasTelevisionFeature: Boolean,
        hasLeanbackFeature: Boolean,
        hasLeanbackOnlyFeature: Boolean,
        hasTouchscreenFeature: Boolean,
        hasWatchFeature: Boolean,
        hasAutomotiveFeature: Boolean,
        hasPcFeature: Boolean,
        hasTelephonyFeature: Boolean
    ): Boolean {
        val configModeType = configUiMode and Configuration.UI_MODE_TYPE_MASK
        if (uiModeManagerType == Configuration.UI_MODE_TYPE_TELEVISION ||
            configModeType == Configuration.UI_MODE_TYPE_TELEVISION
        ) {
            return true
        }
        if (uiModeManagerType == Configuration.UI_MODE_TYPE_WATCH ||
            uiModeManagerType == Configuration.UI_MODE_TYPE_CAR ||
            configModeType == Configuration.UI_MODE_TYPE_WATCH ||
            configModeType == Configuration.UI_MODE_TYPE_CAR ||
            hasWatchFeature ||
            hasAutomotiveFeature ||
            hasPcFeature
        ) {
            return false
        }
        if (hasTelevisionFeature || hasLeanbackOnlyFeature) {
            return true
        }
        if (hasLeanbackFeature && !hasTouchscreenFeature) {
            return true
        }
        // Generic AOSP TV boxes without Leanback/UI_MODE_TYPE_TELEVISION lack touchscreen and telephony
        // while reporting TOUCHSCREEN_NOTOUCH or NAVIGATION_DPAD.
        if (!hasTouchscreenFeature && !hasTelephonyFeature &&
            (configTouchscreen == Configuration.TOUCHSCREEN_NOTOUCH ||
                configNavigation == Configuration.NAVIGATION_DPAD)
        ) {
            return true
        }
        return false
    }
}
