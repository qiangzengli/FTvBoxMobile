package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class LibraryVodCardItem(
    val key: String,
    val title: String,
    val pic: String?,
    val sourceName: String,
    val note: String? = null
)

@Composable
fun VodLibraryScreen(
    title: String,
    emptyMessage: String,
    items: List<LibraryVodCardItem>,
    isGrid: Boolean,
    isTv: Boolean,
    delMode: Boolean,
    showClearConfirm: Boolean,
    clearConfirmMessage: String,
    onToggleDelMode: () -> Unit,
    onRequestClearAll: () -> Unit,
    onConfirmClearAll: () -> Unit,
    onDismissClearConfirm: () -> Unit,
    onItemClick: (Int) -> Unit,
    onItemLongClick: (Int) -> Unit
) {
    val firstCardFocus = remember { FocusRequester() }
    val clearBtnFocus = remember { FocusRequester() }

    LaunchedEffect(isTv, items.isEmpty()) {
        if (isTv) {
            runCatching {
                if (items.isNotEmpty()) firstCardFocus.requestFocus() else clearBtnFocus.requestFocus()
            }
        }
    }

    FBoxTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FBoxColors.Bg)
                .padding(horizontal = if (isTv) 28.dp else 14.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = FBoxColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                if (delMode) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "点击删除，按返回退出",
                        color = FBoxColors.Danger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                FBoxFocusableSurface(
                    onClick = onToggleDelMode,
                    selected = delMode,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "删除模式",
                        tint = if (delMode) FBoxColors.Danger else FBoxColors.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                FBoxFocusableSurface(
                    onClick = onRequestClearAll,
                    modifier = Modifier
                        .size(44.dp)
                        .focusRequester(clearBtnFocus)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ClearAll,
                        contentDescription = "清空全部",
                        tint = FBoxColors.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (items.isEmpty()) {
                    Text(
                        text = emptyMessage,
                        color = FBoxColors.TextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else if (isGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(items = items, key = { _, item -> item.key }) { index, item ->
                            val focusMod = if (index == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                            VodGridCard(
                                item = item,
                                delMode = delMode,
                                modifier = focusMod,
                                onClick = { onItemClick(index) },
                                onLongClick = { onItemLongClick(index) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(items = items, key = { _, item -> item.key }) { index, item ->
                            VodMobileRowCard(
                                item = item,
                                delMode = delMode,
                                onClick = { onItemClick(index) },
                                onLongClick = { onItemLongClick(index) }
                            )
                        }
                    }
                }
            }
        }

        if (showClearConfirm) {
            FBoxConfirmDialog(
                title = "清空记录",
                message = clearConfirmMessage,
                confirmText = "清空",
                cancelText = "取消",
                onConfirm = onConfirmClearAll,
                onDismiss = onDismissClearConfirm
            )
        }
    }
}

@Composable
private fun VodGridCard(
    item: LibraryVodCardItem,
    delMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    FBoxFocusableSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = RoundedCornerShape(10.dp),
        normalBg = FBoxColors.Card,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
            ) {
                FBoxPosterImage(
                    url = item.pic,
                    title = item.title,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.sourceName.isNotEmpty()) {
                    Text(
                        text = item.sourceName,
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(FBoxColors.BadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (!item.note.isNullOrEmpty()) {
                    Text(
                        text = item.note,
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(FBoxColors.BadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (delMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x88000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "删除",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(FBoxColors.Danger)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Text(
                text = item.title,
                color = FBoxColors.TextPrimary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun VodMobileRowCard(
    item: LibraryVodCardItem,
    delMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    FBoxFocusableSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = RoundedCornerShape(10.dp),
        normalBg = FBoxColors.Card,
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FBoxPosterImage(
                url = item.pic,
                title = item.title,
                modifier = Modifier
                    .width(58.dp)
                    .height(76.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = FBoxColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.sourceName.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.sourceName,
                        color = FBoxColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!item.note.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.note,
                        color = FBoxColors.Accent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (delMode) {
                Text(
                    text = "删除",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(FBoxColors.Danger)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun CollectScreen(
    items: List<LibraryVodCardItem> = emptyList(),
    isGrid: Boolean = true,
    isTv: Boolean = false,
    delMode: Boolean = false,
    showClearConfirm: Boolean = false,
    onToggleDelMode: () -> Unit = {},
    onRequestClearAll: () -> Unit = {},
    onConfirmClearAll: () -> Unit = {},
    onDismissClearConfirm: () -> Unit = {},
    onItemClick: (Int) -> Unit = {},
    onItemLongClick: (Int) -> Unit = {}
) {
    VodLibraryScreen(
        title = "收藏夹",
        emptyMessage = "暂无收藏，在影片详情页点击加入收藏",
        items = items,
        isGrid = isGrid,
        isTv = isTv,
        delMode = delMode,
        showClearConfirm = showClearConfirm,
        clearConfirmMessage = "清空全部收藏？此操作无法撤销。",
        onToggleDelMode = onToggleDelMode,
        onRequestClearAll = onRequestClearAll,
        onConfirmClearAll = onConfirmClearAll,
        onDismissClearConfirm = onDismissClearConfirm,
        onItemClick = onItemClick,
        onItemLongClick = onItemLongClick
    )
}

@Preview(showBackground = true, widthDp = 960, heightDp = 540)
@Composable
fun CollectScreenPreview() {
    CollectScreen(
        items = listOf(
            LibraryVodCardItem("1", "兰香如故", null, "金牌 | 秒播"),
            LibraryVodCardItem("2", "后会友期", null, "雪梨 | 4K")
        ),
        isTv = true
    )
}
