package com.github.tvbox.osc.ui.dialog

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils

class EpisodeDialog(
    context: Context,
    title: String?,
    episodes: List<VodInfo.VodSeries>?,
    selectedPosition: Int,
    listener: EpisodeSelectListener?
) : BaseDialog(context) {

    fun interface EpisodeSelectListener {
        fun selectEpisode(position: Int)
    }

    init {
        if (context is Activity) setOwnerActivity(context)
        val list = episodes?.toList() ?: emptyList()
        val selected = selectedPosition.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        sheetTitle = title?.ifBlank { "选集" } ?: "选集"

        setComposeContent("dialog_episode") {
            val isTv = ScreenUtils.isTv(this.context)
            val maxLen = remember(list) { list.maxOfOrNull { (it.name ?: "").length } ?: 2 }
            val cols = when {
                isTv && maxLen <= 4 -> 6
                isTv && maxLen <= 8 -> 4
                isTv -> 3
                maxLen <= 4 -> 4
                maxLen <= 8 -> 3
                else -> 2
            }
            val gridState = rememberLazyGridState()
            val selectedFocus = remember { FocusRequester() }

            LaunchedEffect(list.size, selected) {
                if (list.isNotEmpty()) {
                    gridState.scrollToItem((selected - cols * 2).coerceAtLeast(0))
                    if (isTv) runCatching { selectedFocus.requestFocus() }
                }
            }

            FBoxTheme {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(list) { index, ep ->
                        val isSelected = index == selected
                        val mod = if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier
                        FBoxFocusableSurface(
                            onClick = {
                                dismiss()
                                listener?.selectEpisode(index)
                            },
                            selected = isSelected,
                            modifier = mod
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text(
                                text = ep.name ?: "",
                                color = if (isSelected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
