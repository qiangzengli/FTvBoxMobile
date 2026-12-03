package com.github.tvbox.osc.ui.compose

import com.fbox.mobile.MobileIconAction
import com.github.tvbox.osc.R
import com.github.tvbox.osc.util.ScreenUtils

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ShapeRadius = RoundedCornerShape(10.dp)

@Composable
fun ApiHistoryDialogContent(
    items: List<String>,
    selectedIndex: Int,
    onItemClick: (String, Int) -> Unit,
    onDeleteClick: (String, Int) -> Unit,
    title: String = "配置历史",
    modifier: Modifier = Modifier
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    val listState = rememberLazyListState()
    val targetIndex = if (selectedIndex in items.indices) selectedIndex else 0
    val targetFocus = remember(items.size, selectedIndex) { FocusRequester() }

    LaunchedEffect(isTv, items.size, selectedIndex) {
        if (isTv && items.isNotEmpty()) {
            listState.scrollToItem(targetIndex)
            runCatching { targetFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(bottom = if (isTv) 12.dp else 0.dp)
    ) {
        if (!isTv && title.isNotEmpty()) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (isTv) 380.dp else 300.dp)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(items) { index, item ->
                    val isSelected = index == selectedIndex
                    var isFocused by remember { mutableStateOf(false) }
                    val bgColor = when {
                        isFocused && isSelected -> TvSelectedFocusedBg
                        isFocused -> TvSurfaceFocusedBg
                        isSelected -> TvSelectedBg
                        else -> TvSurfaceBg
                    }
                    val strokeColor = when {
                        isFocused -> TvFocusedBorder
                        isSelected -> TvSelectedBorder
                        else -> TvNormalBorder
                    }
                    val textColor = if (isSelected || isFocused) Color(0xFFAEC6FF) else Color.White

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeRadius)
                            .background(bgColor, ShapeRadius)
                            .border(if (isFocused) 2.dp else 1.dp, strokeColor, ShapeRadius)
                            .let {
                                if (isTv && index == targetIndex) it.focusRequester(targetFocus) else it
                            }
                            .onFocusChanged { isFocused = it.isFocused }
                            .selectable(selected = isSelected, onClick = { onItemClick(item, index) })
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item,
                            color = textColor,
                            fontSize = if (isTv) 15.sp else 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (isTv) {
                            TvFocusIconAction(
                                icon = R.drawable.icon_delete,
                                contentDescription = "删除配置 $item",
                                onClick = { onDeleteClick(item, index) },
                                tint = Color(0xFFFFB4AB)
                            )
                        } else {
                            MobileIconAction(R.drawable.icon_delete, "删除配置 $item", { onDeleteClick(item, index) }, tint = Color(0xFFFFB4AB))
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1D202A)
@Composable
private fun ApiHistoryDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        ApiHistoryDialogContent(
            items = listOf("http://api1.com", "http://api2.com"),
            selectedIndex = 0,
            onItemClick = { _, _ -> },
            onDeleteClick = { _, _ -> }
        )
    }
}
