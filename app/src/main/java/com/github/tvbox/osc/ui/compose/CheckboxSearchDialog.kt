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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.bean.SourceBean

private val ShapeRadius = RoundedCornerShape(10.dp)

@Composable
fun CheckboxSearchDialogContent(
    sourceList: List<SourceBean>,
    checkedSources: Map<String, String>?,
    onSourceToggle: (SourceBean, Boolean) -> Unit,
    onCheckAll: () -> Unit,
    onClearAll: () -> Unit,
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
            .padding(horizontal = if (isTv) 16.dp else 0.dp, vertical = 4.dp)
            .padding(bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isTv) {
                TvFocusActionButton(
                    text = "全选",
                    onClick = onCheckAll,
                    focusRequester = firstFocus
                )
                TvFocusActionButton(
                    text = "全不选",
                    onClick = onClearAll
                )
            } else {
                MobileIconAction(R.drawable.ic_action_select_all, "全选", onCheckAll)
                MobileIconAction(R.drawable.ic_action_deselect, "全不选", onClearAll)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (isTv) 420.dp else 360.dp)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isTv) 3 else 2),
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sourceList) { source ->
                    val isChecked = checkedSources?.containsKey(source.key) == true
                    var isFocused by remember { mutableStateOf(false) }
                    val bgColor = when {
                        isFocused && isChecked -> TvSelectedFocusedBg
                        isFocused -> TvSurfaceFocusedBg
                        isChecked -> TvSelectedBg
                        else -> TvSurfaceBg
                    }
                    val borderColor = when {
                        isFocused -> TvFocusedBorder
                        isChecked -> TvSelectedBorder
                        else -> TvNormalBorder
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeRadius)
                            .background(bgColor, ShapeRadius)
                            .border(if (isFocused) 2.dp else 1.dp, borderColor, ShapeRadius)
                            .onFocusChanged { isFocused = it.isFocused }
                            .toggleable(
                                value = isChecked,
                                role = Role.Checkbox,
                                onValueChange = { onSourceToggle(source, it) }
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(
                                checkedColor = Color(0xFF00C2FF),
                                checkmarkColor = Color.White,
                                uncheckedColor = Color(0x80FFFFFF)
                            )
                        )
                        Text(
                            text = source.name ?: "",
                            color = if (isChecked || isFocused) Color(0xFFAEC6FF) else Color.White,
                            fontSize = if (isTv) 14.sp else 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1D202A)
@Composable
private fun CheckboxSearchDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        CheckboxSearchDialogContent(
            sourceList = emptyList(),
            checkedSources = null,
            onSourceToggle = { _, _ -> },
            onCheckAll = {},
            onClearAll = {}
        )
    }
}
