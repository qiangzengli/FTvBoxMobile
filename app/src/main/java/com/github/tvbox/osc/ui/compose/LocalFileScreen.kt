package com.github.tvbox.osc.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

data class LocalFileEntry(
    val file: File,
    val displayName: String,
    val isDirectory: Boolean,
    val isParent: Boolean
)

@Composable
fun LocalFileScreen(
    title: String = "选择点播配置文件",
    path: String = "/storage/emulated/0/TVBox",
    entries: List<LocalFileEntry> = emptyList(),
    isTv: Boolean = false,
    onItemClick: (File) -> Unit = {}
) {
    val firstItemFocus = remember { FocusRequester() }
    LaunchedEffect(path, entries.size) {
        if (isTv && entries.isNotEmpty()) {
            runCatching { firstItemFocus.requestFocus() }
        }
    }
    FBoxTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FBoxColors.Bg)
                .padding(horizontal = if (isTv) 28.dp else 16.dp, vertical = 16.dp)
        ) {
            Text(
                text = title,
                color = FBoxColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = path,
                color = FBoxColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (entries.isEmpty()) {
                    Text(
                        text = "当前目录为空",
                        color = FBoxColors.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = entries,
                            key = { _, item -> item.file.absolutePath + if (item.isParent) "#parent" else "" }
                        ) { index, item ->
                            val focusMod = if (index == 0) Modifier.focusRequester(firstItemFocus) else Modifier
                            FBoxFocusableSurface(
                                onClick = { onItemClick(item.file) },
                                modifier = focusMod
                                    .fillMaxWidth()
                                    .height(52.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (item.isDirectory) "目录" else "文件",
                                        color = if (item.isDirectory) FBoxColors.Accent else FBoxColors.TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = item.displayName,
                                        color = FBoxColors.TextPrimary,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = if (item.isDirectory) "进入" else "选择",
                                        color = FBoxColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 450)
@Composable
fun LocalFileScreenPreview() {
    LocalFileScreen(
        entries = listOf(
            LocalFileEntry(File("/storage/emulated/0"), "..", isDirectory = true, isParent = true),
            LocalFileEntry(File("/storage/emulated/0/TVBox/demo.mp4"), "demo.mp4", isDirectory = false, isParent = false)
        )
    )
}
