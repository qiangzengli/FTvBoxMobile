package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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

@Composable
fun AboutDialogContent(
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    val edition = if (isTv) "FBox Android TV 版" else "FBox Android 手机版"
    val text = "$edition\n基于 TVBoxOS 20260914-1520 改编。\n\n" +
            "本软件提供聚合展示与播放功能，不提供内容源。\n\n" +
            "开源许可：GNU AGPL v3\n" +
            "项目源码：https://github.com/qiangzengli/FTvBoxMobile\n" +
            "上游：https://github.com/q215613905/TVBoxOS\n" +
            "原始项目：https://github.com/CatVodTVOfficial/TVBoxOSC"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(15.dp)
    ) {
        var textFocused by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (isTv) 320.dp else 420.dp)
                .clip(TvCardShape)
                .let {
                    if (isTv) {
                        it.border(
                            if (textFocused) 2.dp else 1.dp,
                            if (textFocused) TvFocusedBorder else TvNormalBorder,
                            TvCardShape
                        )
                            .onFocusChanged { state -> textFocused = state.isFocused }
                            .focusable()
                            .padding(12.dp)
                    } else {
                        it
                    }
                }
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = text,
                color = Color(0xFFFFFFFF),
                fontSize = if (isTv) 15.sp else 14.sp,
                lineHeight = if (isTv) 22.sp else 20.sp
            )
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
private fun AboutDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        AboutDialogContent()
    }
}
