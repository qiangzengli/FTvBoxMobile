package com.github.tvbox.osc.ui.dialog

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils

@OptIn(ExperimentalLayoutApi::class)
class GridFilterDialog(context: Context) : BaseDialog(context) {
    private var sortDataState by mutableStateOf<MovieSort.SortData?>(null)
    private var selectionVersion by mutableIntStateOf(0)
    private var selectChange = false
    private var onChanged: Callback? = null

    init {
        setCanceledOnTouchOutside(false)
        setCancelable(true)
        sheetTitle = "筛选"
        setComposeContent("dialog_grid_filter") {
            val data = sortDataState
            val version = selectionVersion // subscribe to updates
            val isTv = ScreenUtils.isTv(this.context)
            val firstFocus = remember { FocusRequester() }

            LaunchedEffect(data, isTv) {
                if (isTv && data != null && data.filters.isNotEmpty()) {
                    runCatching { firstFocus.requestFocus() }
                }
            }

            FBoxTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val filters = data?.filters ?: emptyList()
                    var boundFirst = false
                    filters.forEach { filter ->
                        val key = filter.key ?: return@forEach
                        val entries = filter.values?.entries?.toList() ?: emptyList()
                        val selectedValue = if (version >= 0) data?.filterSelect?.get(key) else null
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = filter.name ?: "",
                                color = FBoxColors.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                entries.forEach { (label, value) ->
                                    val isSelected = value == selectedValue
                                    val focusMod = if (!boundFirst) {
                                        boundFirst = true
                                        Modifier.focusRequester(firstFocus)
                                    } else Modifier
                                    FBoxFocusableSurface(
                                        onClick = {
                                            val current = data?.filterSelect?.get(key)
                                            if (value == current) {
                                                data?.filterSelect?.remove(key)
                                            } else {
                                                data?.filterSelect?.put(key, value)
                                            }
                                            selectChange = true
                                            selectionVersion++
                                            onChanged?.change()
                                        },
                                        selected = isSelected,
                                        modifier = focusMod
                                            .widthIn(min = 84.dp)
                                            .height(42.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color.White else FBoxColors.TextPrimary,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 14.dp)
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

    fun interface Callback {
        fun change()
    }

    fun setOnDismiss(callback: Callback) {
        setOnDismissListener {
            if (selectChange) {
                callback.change()
            }
        }
    }

    fun setOnChanged(callback: Callback?) {
        onChanged = callback
    }

    fun setData(sortData: MovieSort.SortData) {
        sortDataState = sortData
        selectionVersion++
    }

    override fun show() {
        selectChange = false
        super.show()
    }
}
