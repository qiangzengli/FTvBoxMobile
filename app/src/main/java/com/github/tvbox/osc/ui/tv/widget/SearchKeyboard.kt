package com.github.tvbox.osc.ui.tv.widget

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.AttrRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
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
                        }
                    )
                }
            }
        }
        composeView = view
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun requestKeyboardFocus(): Boolean {
        return composeView?.requestFocus() == true || requestFocus()
    }

    fun setOnSearchKeyListener(listener: OnSearchKeyListener?) {
        searchKeyListener = listener
    }

    fun interface OnSearchKeyListener {
        fun onSearchKey(pos: Int, key: String)
    }
}
