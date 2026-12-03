package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.util.ScreenUtils

private val BoxShape = RoundedCornerShape(8.dp)

@Composable
fun DescDialogContent(
    describe: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    var focused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(if (isTv) 12.dp else 5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BoxShape)
                .background(if (focused) TvSurfaceFocusedBg else TvSurfaceBg, BoxShape)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) TvFocusedBorder else TvNormalBorder,
                    shape = BoxShape
                )
                .heightIn(max = if (isTv) 340.dp else 240.dp)
                .let {
                    if (isTv) {
                        it.onFocusChanged { state -> focused = state.isFocused }.focusable()
                    } else {
                        it
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            SelectionContainer {
                Text(
                    text = describe,
                    color = Color(0xFFFFFFFF),
                    fontSize = if (isTv) 16.sp else 15.sp,
                    lineHeight = if (isTv) 24.sp else 22.sp
                )
            }
        }
        if (isTv && onClose != null) {
            val closeFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TvFocusActionButton(
                    text = "关闭",
                    onClick = onClose,
                    accent = true,
                    focusRequester = closeFocus
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1D202A)
@Composable
private fun DescDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        DescDialogContent(
            describe = "这是一段影片简介详细信息。导演：某某，主演：某某。\n剧情简介：故事发生在一个阳光明媚的早晨……"
        )
    }
}
