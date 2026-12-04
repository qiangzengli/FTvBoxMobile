package com.github.tvbox.osc.player.controller

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils

/**
 * 直播控制器 (pure Jetpack Compose overlay)
 */
class LiveController(context: Context) : BaseController(context) {
    private var minFlingDistance = 100 // 最小识别距离
    private var minFlingVelocity = 10 // 最小识别速度

    override fun getLayoutId(): Int = 0

    override fun initView() {
        super.initView()
        val composeView = ComposeView(context).apply {
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setContent {
                val baseDensity = LocalDensity.current
                val effectiveDensity = if (ScreenUtils.isTv(context)) {
                    Density(baseDensity.density, baseDensity.fontScale * ScreenUtils.TV_FONT_SCALE)
                } else {
                    baseDensity
                }
                CompositionLocalProvider(LocalDensity provides effectiveDensity) {
                    FBoxTheme {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (loadingVisible) {
                                CircularProgressIndicator(
                                    color = FBoxColors.BorderFocused,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                            if (slideInfoVisible && slideInfoText.isNotEmpty()) {
                                Text(
                                    text = slideInfoText,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xB3000000))
                                        .padding(horizontal = 18.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        addView(composeView)
    }

    interface LiveControlListener {
        fun singleTap(): Boolean
        fun longPress()
        fun playStateChanged(playState: Int)
        fun changeSource(direction: Int)
    }

    private var listener: LiveControlListener? = null

    fun setListener(listener: LiveControlListener?) {
        this.listener = listener
    }

    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        if (listener?.singleTap() == true) return true
        return super.onSingleTapConfirmed(e)
    }

    override fun onLongPress(e: MotionEvent) {
        listener?.longPress()
        super.onLongPress(e)
    }

    override fun onPlayStateChanged(playState: Int) {
        super.onPlayStateChanged(playState)
        listener?.playStateChanged(playState)
    }

    override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
        if (e1 != null) {
            if (e1.x - e2.x > minFlingDistance && Math.abs(velocityX) > minFlingVelocity) {
                listener?.changeSource(-1) // 左滑
            } else if (e2.x - e1.x > minFlingDistance && Math.abs(velocityX) > minFlingVelocity) {
                listener?.changeSource(1) // 右滑
            }
        }
        return false
    }
}
