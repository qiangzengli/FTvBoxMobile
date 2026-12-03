package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.util.ScreenUtils

private val ShapeRadius = RoundedCornerShape(10.dp)

@Composable
fun QuickSearchDialogContent(
    words: List<String>,
    results: List<Movie.Video>,
    onWordClick: (String) -> Unit,
    onVideoClick: (Movie.Video) -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    val firstResultFocus = remember(results.size) { FocusRequester() }
    val firstWordFocus = remember(words.size) { FocusRequester() }

    LaunchedEffect(isTv, results.size, words.size) {
        if (!isTv) return@LaunchedEffect
        if (results.isNotEmpty()) {
            runCatching { firstResultFocus.requestFocus() }
        } else if (words.isNotEmpty()) {
            runCatching { firstWordFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(if (isTv) 12.dp else 0.dp)
    ) {
        Text(
            text = "其他数据源中的相关资源, 没有找到可以尝试选词重搜",
            color = Color(0xFFC4CFE2),
            fontSize = if (isTv) 14.sp else 13.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        if (words.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(words) { index, word ->
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .clip(ShapeRadius)
                            .background(if (focused) TvSurfaceFocusedBg else TvSurfaceBg, ShapeRadius)
                            .border(
                                width = if (focused) 2.dp else 1.dp,
                                color = if (focused) TvFocusedBorder else TvNormalBorder,
                                shape = ShapeRadius
                            )
                            .let { if (isTv && results.isEmpty() && index == 0) it.focusRequester(firstWordFocus) else it }
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onWordClick(word) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = word,
                            color = Color.White,
                            fontSize = if (isTv) 14.sp else 13.sp
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (isTv) 120.dp else 0.dp, max = if (isTv) 380.dp else 280.dp)
        ) {
            if (results.isEmpty()) {
                Text(
                    text = "正在搜索相关资源...",
                    color = Color(0x80FFFFFF),
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(results) { index, video ->
                        var focused by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ShapeRadius)
                                .background(if (focused) TvSurfaceFocusedBg else TvSurfaceBg, ShapeRadius)
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = if (focused) TvFocusedBorder else TvNormalBorder,
                                    shape = ShapeRadius
                                )
                                .let { if (isTv && index == 0) it.focusRequester(firstResultFocus) else it }
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { onVideoClick(video) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "${video.sourceKey ?: ""} : ${video.name ?: ""}",
                                color = Color.White,
                                fontSize = if (isTv) 15.sp else 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1D202A)
@Composable
private fun QuickSearchDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        QuickSearchDialogContent(
            words = listOf("词1", "词2"),
            results = emptyList(),
            onWordClick = {},
            onVideoClick = {}
        )
    }
}
