package com.github.tvbox.osc.ui.dialog

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.recyclerview.widget.DiffUtil
import com.github.tvbox.osc.R
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils

class SelectDialog<T : Any> : BaseDialog {

    private var items by mutableStateOf<List<T>>(emptyList())
    private var selectedIndex by mutableIntStateOf(0)
    private var dialogInterface by mutableStateOf<SelectDialogAdapter.SelectDialogInterface<T>?>(null)

    @JvmOverloads
    constructor(context: Context, resId: Int = 0) : super(context) {
        setComposeContent("dialog_select") {
            val isTv = ScreenUtils.isTv(this.context)
            val data = items
            val selected = selectedIndex
            val cb = dialogInterface
            val selectedFocus = remember { FocusRequester() }
            val useGrid = isTv && data.size >= 8

            FBoxTheme {
                if (useGrid) {
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(data.size, selected) {
                        if (data.isNotEmpty() && selected in data.indices) {
                            gridState.scrollToItem(selected)
                            runCatching { selectedFocus.requestFocus() }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(data) { index, item ->
                            val label = cb?.getDisplay(item) ?: item.toString()
                            val isSelected = index == selected
                            val mod = if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier
                            FBoxFocusableSurface(
                                onClick = {
                                    selectedIndex = index
                                    cb?.click(item, index)
                                },
                                selected = isSelected,
                                modifier = mod
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color.White else FBoxColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已选中",
                                            tint = FBoxColors.Accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val listState = rememberLazyListState()
                    LaunchedEffect(data.size, selected) {
                        if (data.isNotEmpty() && selected in data.indices) {
                            listState.scrollToItem(selected)
                            if (isTv) runCatching { selectedFocus.requestFocus() }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(data) { index, item ->
                            val label = cb?.getDisplay(item) ?: item.toString()
                            val isSelected = index == selected
                            val mod = if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier
                            FBoxFocusableSurface(
                                onClick = {
                                    selectedIndex = index
                                    cb?.click(item, index)
                                },
                                selected = isSelected,
                                modifier = mod
                                    .fillMaxWidth()
                                    .height(48.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color.White else FBoxColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已选中",
                                            tint = FBoxColors.Accent,
                                            modifier = Modifier.size(18.dp)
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

    fun setTip(tip: String?) {
        sheetTitle = tip
    }

    fun setAdapter(
        sourceBeanSelectDialogInterface: SelectDialogAdapter.SelectDialogInterface<T>?,
        sourceBeanItemCallback: DiffUtil.ItemCallback<T>?,
        data: List<T>?,
        select: Int
    ) {
        dialogInterface = sourceBeanSelectDialogInterface
        items = data?.toList() ?: emptyList()
        selectedIndex = if (select in items.indices) select else 0
    }
}
