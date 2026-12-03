package com.github.tvbox.osc.ui.compose

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val TvCardShape = RoundedCornerShape(10.dp)
internal val TvSurfaceBg = Color(0xFF1A2232)
internal val TvSurfaceFocusedBg = Color(0xFF263754)
internal val TvSelectedBg = Color(0xFF1E3860)
internal val TvSelectedFocusedBg = Color(0xFF294D82)
internal val TvNormalBorder = Color(0x22FFFFFF)
internal val TvSelectedBorder = Color(0x5900C2FF)
internal val TvFocusedBorder = Color(0xFF00E5FF)

@Composable
internal fun TvFocusActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    focusRequester: FocusRequester? = null,
    contentDescription: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        !enabled -> Color(0xFF151B27)
        focused && accent -> Color(0xFF27528F)
        focused -> TvSurfaceFocusedBg
        accent -> TvSelectedBg
        else -> TvSurfaceBg
    }
    val borderColor = when {
        !enabled -> Color(0x14FFFFFF)
        focused -> TvFocusedBorder
        accent -> TvSelectedBorder
        else -> TvNormalBorder
    }
    val textColor = if (enabled) Color.White else Color(0x66FFFFFF)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 88.dp, minHeight = 44.dp)
            .clip(TvCardShape)
            .background(bgColor, TvCardShape)
            .border(if (focused) 2.dp else 1.dp, borderColor, TvCardShape)
            .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (focused || accent) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
internal fun TvFocusIconAction(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFFEFF3F8)
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(TvCardShape)
            .background(if (focused) TvSurfaceFocusedBg else TvSurfaceBg, TvCardShape)
            .border(if (focused) 2.dp else 1.dp, if (focused) TvFocusedBorder else TvNormalBorder, TvCardShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}
