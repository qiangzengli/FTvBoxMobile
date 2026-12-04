package com.github.tvbox.osc.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

@Composable
fun HistoryScreen(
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
        title = "历史记录",
        emptyMessage = "暂无观看记录，播放影片后会显示在这里",
        items = items,
        isGrid = isGrid,
        isTv = isTv,
        delMode = delMode,
        showClearConfirm = showClearConfirm,
        clearConfirmMessage = "清空全部观看记录？此操作无法撤销。",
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
fun HistoryScreenPreview() {
    HistoryScreen(
        items = listOf(
            LibraryVodCardItem("1", "兰香如故", null, "金牌 | 秒播", "上次看到1"),
            LibraryVodCardItem("2", "后会友期", null, "雪梨 | 4K", "上次看到2")
        ),
        isTv = true
    )
}
