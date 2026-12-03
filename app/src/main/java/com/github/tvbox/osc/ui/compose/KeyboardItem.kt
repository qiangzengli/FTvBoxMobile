package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val KeyboardItemShape = RoundedCornerShape(10.dp)
private val KeyboardItemBg = Color(0xFF1A2232)
private val KeyboardItemFocusedBg = Color(0xFF283956)
private val KeyboardItemStroke = Color(0x22FFFFFF)
private val KeyboardItemFocusedStroke = Color(0xFF00E5FF)

@Composable
fun KeyboardItem(
    keyText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 48.dp
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(keyHeight)
            .padding(2.dp)
            .clip(KeyboardItemShape)
            .background(if (isFocused) KeyboardItemFocusedBg else KeyboardItemBg, KeyboardItemShape)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) KeyboardItemFocusedStroke else KeyboardItemStroke,
                shape = KeyboardItemShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = keyText,
            color = if (isFocused) Color.White else Color(0xFFE6EAF2),
            fontSize = 14.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF10131B)
@Composable
fun PreviewKeyboardItem() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        KeyboardItem(keyText = "A", onClick = {})
    }
}
