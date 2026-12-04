package com.github.tvbox.osc.ui.dialog

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.ComponentDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fbox.mobile.MobileSheets
import com.github.tvbox.osc.R
import com.github.tvbox.osc.base.findHostActivity
import com.github.tvbox.osc.base.findScreenController
import com.github.tvbox.osc.ui.activity.MainActivity
import com.github.tvbox.osc.util.ScreenUtils
import xyz.doikki.videoplayer.util.CutoutUtil

open class BaseDialog : ComponentDialog {
    private var phoneSheetInstalled = false
    private var tvDialogInstalled = false
    internal var tvHeaderTitleView: TextView? = null
    internal var tvHeaderDividerView: View? = null
    private var sheetLayout = ""
    var sheetLayoutName: String
        get() = sheetLayout
        set(value) {
            sheetLayout = value
        }
    @JvmField
    var sheetTitle: CharSequence? = null

    override fun setContentView(layoutResID: Int) {
        sheetLayout = context.resources.getResourceEntryName(layoutResID)
        super.setContentView(layoutResID)
    }

    override fun setContentView(view: View) {
        // Keep owners on the content while MobileSheets reparents it and on dialog reuse.
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        super.setContentView(view)
    }

    protected fun setComposeContent(layoutName: String = "", content: @Composable () -> Unit) {
        if (layoutName.isNotEmpty()) {
            sheetLayout = layoutName
        }
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val density = LocalDensity.current
                val effectiveDensity = if (ScreenUtils.isTv(context)) {
                    Density(density.density, maxOf(density.fontScale, ScreenUtils.TV_FONT_SCALE))
                } else {
                    density
                }
                CompositionLocalProvider(LocalDensity provides effectiveDensity) {
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { visible = true }
                    AnimatedVisibility(
                        visible = visible,
                        enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.94f),
                        exit = fadeOut(tween(150))
                    ) {
                        content()
                    }
                }
            }
        }
        setContentView(composeView)
    }

    override fun setTitle(title: CharSequence?) {
        sheetTitle = title
        super.setTitle(title)
    }

    open fun getSheetTitle(): CharSequence {
        val st = sheetTitle
        if (st != null) return st
        val titleId = context.resources.getIdentifier("title", "id", context.packageName)
        val epTitleId = context.resources.getIdentifier("episode_title", "id", context.packageName)
        for (id in intArrayOf(titleId, epTitleId)) {
            if (id != 0) {
                val label = findViewById<TextView>(id)
                if (label != null && label.text.isNotEmpty()) {
                    label.visibility = View.GONE
                    return label.text
                }
            }
        }
        return when (sheetLayout) {
            "dialog_api" -> "订阅配置"
            "dialog_api_history" -> "配置历史"
            "dialog_backup" -> "备份与恢复"
            "dialog_cast" -> "选择投屏设备"
            "dialog_checkbox_search" -> "搜索范围"
            "dialog_confirm" -> "清空记录"
            "dialog_danmu_api" -> "弹幕地址"
            "dialog_danmu_setting" -> "弹幕设置"
            "dialog_desc" -> "影片资料"
            "dialog_episode" -> "选集"
            "dialog_grid_filter" -> "筛选"
            "dialog_live_password" -> "频道密码"
            "dialog_quick_search" -> "快速搜索"
            "dialog_remote" -> "远程连接"
            "dialog_search_danmu" -> "搜索弹幕"
            "dialog_search_remotetv" -> "搜索设备"
            "dialog_search_subtitle" -> "搜索字幕"
            "dialog_subtitle" -> "字幕设置"
            "dialog_about" -> "关于 FBox"
            "dialog_xwalk" -> "安装播放组件"
            "dialog_tip" -> "提示"
            else -> "请选择"
        }
    }

    private fun bindScreen(context: Context) {
        val screen = context.findScreenController()
        if (screen == null) {
            context.findHostActivity()?.let { setOwnerActivity(it) }
            return
        }
        setOwnerActivity(screen.hostActivity)
        screen.lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY && isShowing) dismiss()
        })
    }

    constructor(context: Context) : super(wrapDialogContext(context), R.style.CustomDialogStyle) {
        bindScreen(this.context)
    }

    constructor(context: Context, customDialogStyle: Int) : super(wrapDialogContext(context), customDialogStyle) {
        bindScreen(this.context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CutoutUtil.adaptCutoutAboveAndroidP(this, true)
        super.onCreate(savedInstanceState)
    }

    override fun show() {
        if (isContextInvalid()) {
            return
        }
        initializeViewTreeOwners()
        window?.setFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        super.show()
        hideSysBar()
        window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        if (ScreenUtils.isTv(context)) {
            if (!tvDialogInstalled) {
                MobileSheets.installTv(this)
                tvDialogInstalled = true
            } else {
                MobileSheets.refreshTvHeader(this)
            }
            configureTvWindow()
            return
        }
        if (!phoneSheetInstalled) {
            MobileSheets.install(this)
            phoneSheetInstalled = true
        }
        configureMobileWindow()
    }

    private fun configureMobileWindow() {
        val metrics = context.resources.displayMetrics
        val portrait = metrics.heightPixels > metrics.widthPixels
        val win = window ?: return
        if (portrait) {
            win.setGravity(Gravity.BOTTOM)
            win.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            win.setWindowAnimations(R.style.MobileSheetBottomAnimation)
        } else {
            win.setGravity(Gravity.END or Gravity.TOP)
            val panelWidth = Math.min(metrics.widthPixels, MobileSheets.dp(context, 380f))
            win.setLayout(
                panelWidth,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            win.setWindowAnimations(R.style.MobileSheetRightAnimation)
        }
        win.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        win.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
    }

    private fun configureTvWindow() {
        val win = window ?: return
        val metrics = context.resources.displayMetrics
        val content = findViewById<ViewGroup>(android.R.id.content)
        val explicitWidth = clampExplicitTvWidth(content, metrics)
        val windowWidth = if (explicitWidth > 0) {
            WindowManager.LayoutParams.WRAP_CONTENT
        } else {
            defaultTvDialogWidth(metrics)
        }
        win.setGravity(Gravity.CENTER)
        win.setLayout(windowWidth, WindowManager.LayoutParams.WRAP_CONTENT)
        win.setWindowAnimations(0)
        win.setBackgroundDrawableResource(android.R.color.transparent)
        win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val attrs = win.attributes
        attrs.dimAmount = 0.6f
        win.attributes = attrs
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        content?.post {
            if (isShowing && win.currentFocus == null) {
                content.requestFocus()
            }
        }
    }

    private fun clampExplicitTvWidth(content: ViewGroup?, metrics: DisplayMetrics): Int {
        val maxContentWidth = (metrics.widthPixels * 0.84f).toInt()
        val clRoot = content?.findViewById<View>(R.id.cl_root)
        val clp = clRoot?.layoutParams
        if (clp != null && clp.width > 0) {
            if (clp.width > maxContentWidth) {
                clp.width = maxContentWidth
                clRoot.layoutParams = clp
            }
            return clp.width
        }
        return -1
    }

    private fun defaultTvDialogWidth(metrics: DisplayMetrics): Int {
        val isWide = sheetLayout in WIDE_TV_LAYOUTS
        val fraction = if (isWide) 0.66f else 0.54f
        val minDp = if (isWide) 480f else 420f
        val maxFraction = if (isWide) 0.82f else 0.72f
        val target = (metrics.widthPixels * fraction).toInt()
        val maxPx = maxOf(1, (metrics.widthPixels * maxFraction).toInt())
        val minPx = minOf(maxPx, MobileSheets.dp(context, minDp))
        return target.coerceIn(minPx, maxPx)
    }

    private fun isContextInvalid(): Boolean {
        val ctx = context.findHostActivity()
        if (ctx == null) {
            return false
        }
        return ctx.isFinishing || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && ctx.isDestroyed)
    }

    private fun hideSysBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            var uiOptions = window?.decorView?.systemUiVisibility ?: 0
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_FULLSCREEN
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            window?.decorView?.systemUiVisibility = uiOptions
        }
    }

    companion object {
        private fun wrapDialogContext(context: Context): Context {
            val screen = context.findScreenController()
                ?: (context.findHostActivity() as? MainActivity)?.currentScreen
            val base = screen ?: context
            val tvConfig = ScreenUtils.tvConfigurationOverride(base)
            if (tvConfig != null) {
                return ContextThemeWrapper(base, 0).apply {
                    applyOverrideConfiguration(tvConfig)
                }
            }
            return base
        }

        private val WIDE_TV_LAYOUTS = setOf(
            "dialog_episode",
            "dialog_api",
            "dialog_grid_filter",
            "dialog_quick_search",
            "dialog_cast",
            "dialog_subtitle",
            "dialog_danmu_setting",
            "dialog_search_danmu",
            "dialog_search_subtitle"
        )
    }
}
