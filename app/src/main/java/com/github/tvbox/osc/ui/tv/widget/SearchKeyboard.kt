package com.github.tvbox.osc.ui.tv.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.AttrRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.github.tvbox.osc.ui.compose.KeyboardLayout

/**
 * @author pj567
 * @date :2020/12/23
 * @description:
 */
class SearchKeyboard @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    @AttrRes defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var searchKeyListener: OnSearchKeyListener? = null
    private var composeView: ComposeView? = null
    private var focusRequestTrigger by mutableIntStateOf(0)

    init {
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        initView()
    }

    private fun initView() {
        val view = ComposeView(context).apply {
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    KeyboardLayout(
                        onKeyClick = { pos, key ->
                            searchKeyListener?.onSearchKey(pos, key)
                        },
                        focusRequestTrigger = focusRequestTrigger
                    )
                }
            }
        }
        composeView = view
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val safeWidthSpec = if (widthMode == MeasureSpec.UNSPECIFIED) {
            val fallbackWidth = (parent as? View)?.measuredWidth?.takeIf { it > 0 }
                ?: resources.displayMetrics.widthPixels.coerceAtLeast(1)
            MeasureSpec.makeMeasureSpec(fallbackWidth, MeasureSpec.AT_MOST)
        } else {
            widthMeasureSpec
        }
        super.onMeasure(safeWidthSpec, heightMeasureSpec)
    }

    fun requestKeyboardFocus(): Boolean {
        focusRequestTrigger++
        return composeView?.requestFocusFromTouch() == true || requestFocusFromTouch()
    }

    fun setOnSearchKeyListener(listener: OnSearchKeyListener?) {
        searchKeyListener = listener
    }

    fun interface OnSearchKeyListener {
        fun onSearchKey(pos: Int, key: String)
    }
}
