package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
    keys: List<String> = DEFAULT_KEYBOARD_KEYS
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    val keyHeight = if (isTv) 38.dp else 48.dp

    // Non-lazy rows measure safely inside WRAP_CONTENT and keep every key in the D-pad focus tree.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    ) {
        if (keys.size >= 2) {
            Row(modifier = Modifier.fillMaxWidth()) {
                KeyboardItem(
                    keyText = keys[0],
                    onClick = { onKeyClick(0, keys[0]) },
                    modifier = Modifier.weight(1f),
                    keyHeight = keyHeight
                )
                KeyboardItem(
                    keyText = keys[1],
                    onClick = { onKeyClick(1, keys[1]) },
                    modifier = Modifier.weight(1f),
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
                        modifier = Modifier.weight(1f),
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

@Preview(showBackground = true, backgroundColor = 0xFF10131B, widthDp = 360)
@Composable
fun PreviewKeyboardLayout() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        KeyboardLayout(onKeyClick = { _, _ -> })
    }
}
