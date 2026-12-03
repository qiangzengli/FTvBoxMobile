package com.github.tvbox.osc.ui.compose

import com.fbox.mobile.MobileIconAction
import com.github.tvbox.osc.R
import com.github.tvbox.osc.util.ScreenUtils

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ShapeRadius = RoundedCornerShape(10.dp)

@Composable
fun BackupDialogContent(
    backupList: List<String>,
    onBackupNow: () -> Unit,
    onStoragePermission: () -> Unit,
    onRestore: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(isTv) {
        if (isTv) {
            runCatching { firstFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isTv) {
                TvFocusActionButton(
                    text = "立即备份",
                    onClick = onBackupNow,
                    accent = true,
                    focusRequester = firstFocus
                )
                TvFocusActionButton(
                    text = "存储权限",
                    onClick = onStoragePermission
                )
            } else {
                MobileIconAction(R.drawable.ic_action_backup, "立即备份", onBackupNow, caption = "备份")
                MobileIconAction(R.drawable.ic_action_permission, "存储权限", onStoragePermission, caption = "权限")
            }
        }
        Text(
            text = "点击下方条目恢复或删除",
            color = Color(0xFFB0BCD0),
            fontSize = if (isTv) 14.sp else 15.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (isTv) 340.dp else 264.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(backupList) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        var restoreFocused by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(ShapeRadius)
                                .background(if (restoreFocused) TvSurfaceFocusedBg else TvSurfaceBg, ShapeRadius)
                                .border(
                                    width = if (restoreFocused) 2.dp else 1.dp,
                                    color = if (restoreFocused) TvFocusedBorder else TvNormalBorder,
                                    shape = ShapeRadius
                                )
                                .onFocusChanged { restoreFocused = it.isFocused }
                                .clickable { onRestore(item) }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = item,
                                color = Color.White,
                                fontSize = if (isTv) 15.sp else 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (isTv) {
                            TvFocusIconAction(
                                icon = R.drawable.icon_delete,
                                contentDescription = "删除备份 $item",
                                onClick = { onDelete(item) },
                                tint = Color(0xFFFFB4AB)
                            )
                        } else {
                            MobileIconAction(R.drawable.icon_delete, "删除备份 $item", { onDelete(item) }, tint = Color(0xFFFFB4AB))
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1D202A)
@Composable
private fun BackupDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        BackupDialogContent(
            backupList = listOf("2026-09-14-120000", "2026-09-10-100000"),
            onBackupNow = {},
            onStoragePermission = {},
            onRestore = {},
            onDelete = {}
        )
    }
}
