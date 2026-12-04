package com.github.tvbox.osc.ui.compose

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DecodeFormat
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.github.tvbox.osc.util.ImgUtil
import kotlin.math.abs

object FBoxColors {
    val Bg = Color(0xFF10131A)
    val Card = Color(0xFF171C26)
    val Surface = Color(0xFF1A2232)
    val SurfaceFocused = Color(0xFF263B5E)
    val SurfaceSelected = Color(0xFF1E3860)
    val Border = Color(0x22FFFFFF)
    val BorderFocused = Color(0xFF00C2FF)
    val BorderSelected = Color(0x8000C2FF)
    val Accent = Color(0xFFAEC6FF)
    val Danger = Color(0xFFFF6B6B)
    val TextPrimary = Color(0xFFEFF3F8)
    val TextSecondary = Color(0xFFA6B1C5)
    val BadgeBg = Color(0xB3000000)
}

@Composable
fun FBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = FBoxColors.Accent,
            background = FBoxColors.Bg,
            surface = FBoxColors.Card,
            onBackground = FBoxColors.TextPrimary,
            onSurface = FBoxColors.TextPrimary
        ),
        content = content
    )
}

private val FallbackPalette = listOf(
    Color(0xFF2A4E86),
    Color(0xFF2B6B6B),
    Color(0xFF6B3E5E),
    Color(0xFF4A5A2B),
    Color(0xFF7A4B2A),
    Color(0xFF3E4A7A)
)

@Composable
fun FBoxPosterImage(
    url: String?,
    title: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(url) {
        val raw = url?.trim()
        if (raw.isNullOrEmpty()) {
            bitmap = null
            onDispose { }
        } else if (ImgUtil.isBase64Image(raw)) {
            bitmap = runCatching { ImgUtil.decodeBase64ToBitmap(raw) }.getOrNull()
            onDispose { }
        } else if (ImgUtil.isInvalidImageUrl(raw)) {
            bitmap = null
            onDispose { }
        } else {
            val appCtx = context.applicationContext
            val target = object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    bitmap = resource
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    bitmap = null
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    bitmap = null
                }
            }
            val model = ImgUtil.getUrl(raw)
            val options = RequestOptions()
                .format(DecodeFormat.PREFER_RGB_565)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .dontAnimate()
            Glide.with(appCtx)
                .asBitmap()
                .load(model)
                .apply(options)
                .into(target)
            onDispose {
                runCatching { Glide.with(appCtx).clear(target) }
            }
        }
    }

    val loaded = bitmap
    if (loaded != null && !loaded.isRecycled) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = title,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        val label = title?.trim().orEmpty().ifEmpty { "F" }
        val initial = label.substring(0, 1).uppercase()
        val color = FallbackPalette[abs(label.hashCode()) % FallbackPalette.size]
        Box(
            modifier = modifier.background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FBoxFocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    shape: Shape = RoundedCornerShape(10.dp),
    normalBg: Color = FBoxColors.Surface,
    focusedBg: Color = FBoxColors.SurfaceFocused,
    selectedBg: Color = FBoxColors.SurfaceSelected,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.(focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val targetBg = when {
        focused -> focusedBg
        selected -> selectedBg
        else -> normalBg
    }
    val bg by animateColorAsState(targetBg, animationSpec = tween(150), label = "surfaceBg")
    val borderWidth: Dp = if (focused) 2.dp else if (selected) 1.5.dp else 1.dp
    val targetBorderColor = when {
        focused && selected -> Color.White
        focused -> FBoxColors.BorderFocused
        selected -> FBoxColors.BorderSelected
        else -> FBoxColors.Border
    }
    val borderColor by animateColorAsState(targetBorderColor, animationSpec = tween(150), label = "surfaceBorder")
    val scale by animateFloatAsState(if (focused) 1.025f else 1f, animationSpec = tween(150), label = "surfaceScale")
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .onFocusChanged { focused = it.isFocused }
            .background(bg, shape)
            .border(borderWidth, borderColor, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = contentAlignment
    ) {
        content(focused)
    }
}

@Composable
fun FBoxConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确认",
    cancelText: String = "取消",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 300.dp, max = 440.dp)
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(FBoxColors.Card)
                .border(1.dp, FBoxColors.Border, RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Text(
                text = title,
                color = FBoxColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                color = FBoxColors.TextSecondary,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                FBoxFocusableSurface(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .focusRequester(cancelFocus)
                ) {
                    Text(cancelText, color = FBoxColors.TextPrimary, fontSize = 14.sp)
                }
                FBoxFocusableSurface(
                    onClick = {
                        onConfirm()
                        onDismiss()
                    },
                    normalBg = Color(0xFF4A2028),
                    focusedBg = Color(0xFF6B2B36),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text(confirmText, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    DisposableEffect(Unit) {
        runCatching { cancelFocus.requestFocus() }
        onDispose { }
    }
}
