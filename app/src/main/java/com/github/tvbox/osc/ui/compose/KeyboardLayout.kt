package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.util.ScreenUtils

val DEFAULT_KEYBOARD_KEYS: List<String> = listOf(
    "远程搜索", "删除", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N",
    "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0"
)

@Composable
fun KeyboardLayout(
    onKeyClick: (pos: Int, key: String) -> Unit,
    modifier: Modifier = Modifier,
    keys: List<String> = DEFAULT_KEYBOARD_KEYS,
    focusRequestTrigger: Int = 0
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    val hostView = LocalView.current
    val keyHeight = if (isTv) 34.dp else 48.dp
    val initialKeyFocusRequester = remember { FocusRequester() }
    val initialKeyIndex = if (keys.size > 2) 2 else 0

    LaunchedEffect(focusRequestTrigger) {
        if (focusRequestTrigger > 0) {
            withFrameNanos { }
            if (!hostView.hasFocus()) {
                hostView.requestFocus()
            }
            try {
                initialKeyFocusRequester.requestFocus()
            } catch (_: IllegalStateException) {
            }
        }
    }

    // Clamp unbounded width passes (e.g. parent LinearLayout MeasureSpec.UNSPECIFIED)
    // so weighted Rows never divide Infinity into out-of-range Compose dimensions.
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
    ) {
        val columnModifier = if (constraints.hasBoundedWidth) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.width(if (isTv) 420.dp else 360.dp)
        }

        // Non-lazy rows measure safely inside bounded width and keep every key in the D-pad focus tree.
        Column(
            modifier = columnModifier.padding(horizontal = 2.dp)
        ) {
            if (keys.size >= 2) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    KeyboardItem(
                        keyText = keys[0],
                        onClick = { onKeyClick(0, keys[0]) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (initialKeyIndex == 0) Modifier.focusRequester(initialKeyFocusRequester) else Modifier),
                        keyHeight = keyHeight
                    )
                    KeyboardItem(
                        keyText = keys[1],
                        onClick = { onKeyClick(1, keys[1]) },
                        modifier = Modifier.weight(1f),
                        keyHeight = keyHeight
                    )
                }
            } else if (keys.size == 1) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    KeyboardItem(
                        keyText = keys[0],
                        onClick = { onKeyClick(0, keys[0]) },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(initialKeyFocusRequester),
                        keyHeight = keyHeight
                    )
                }
            }
            val keyRows = if (keys.size > 2) keys.drop(2).chunked(6) else emptyList()
            keyRows.forEachIndexed { rowIndex, rowKeys ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowKeys.forEachIndexed { colIndex, key ->
                        val absoluteIndex = 2 + rowIndex * 6 + colIndex
                        KeyboardItem(
                            keyText = key,
                            onClick = { onKeyClick(absoluteIndex, key) },
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (absoluteIndex == initialKeyIndex) {
                                        Modifier.focusRequester(initialKeyFocusRequester)
                                    } else {
                                        Modifier
                                    }
                                ),
                            keyHeight = keyHeight
                        )
                    }
                    repeat(6 - rowKeys.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF10131B, widthDp = 360)
@Composable
fun PreviewKeyboardLayout() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        KeyboardLayout(onKeyClick = { _, _ -> })
    }
}
