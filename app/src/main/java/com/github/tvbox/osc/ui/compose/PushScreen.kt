package com.github.tvbox.osc.ui.compose

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PushScreen(
    url: String = "",
    errorText: String? = null,
    isTv: Boolean = false,
    qrBitmap: Bitmap? = null,
    addressText: String = "",
    onUrlChange: (String) -> Unit = {},
    onPasteClick: () -> Unit = {},
    onPlayClick: () -> Unit = {}
) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) {
        if (isTv) {
            runCatching { playFocus.requestFocus() }
        }
    }
    FBoxTheme {
        if (isTv) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FBoxColors.Bg)
                    .padding(32.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: QR Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(FBoxColors.Card)
                        .border(1.dp, FBoxColors.Border, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "扫码或网页推送",
                        color = FBoxColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    if (qrBitmap != null && !qrBitmap.isRecycled) {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "推送二维码",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(FBoxColors.Surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("正在生成二维码...", color = FBoxColors.TextSecondary, fontSize = 13.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = addressText.ifEmpty { "正在启动本地推送服务..." },
                        color = FBoxColors.TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }

                // Right: Direct link playback card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(FBoxColors.Card)
                        .border(1.dp, FBoxColors.Border, RoundedCornerShape(16.dp))
                        .padding(24.dp)
                ) {
                    Text(
                        text = "直接播放链接",
                        color = FBoxColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    PushUrlField(
                        url = url,
                        errorText = errorText,
                        onUrlChange = onUrlChange,
                        onPlayClick = onPlayClick
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FBoxFocusableSurface(
                            onClick = onPasteClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text("粘贴链接", color = FBoxColors.TextPrimary, fontSize = 15.sp)
                        }
                        FBoxFocusableSurface(
                            onClick = onPlayClick,
                            normalBg = FBoxColors.SurfaceSelected,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .focusRequester(playFocus)
                        ) {
                            Text("播放链接", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FBoxColors.Bg)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = "播放链接",
                    color = FBoxColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                PushUrlField(
                    url = url,
                    errorText = errorText,
                    onUrlChange = onUrlChange,
                    onPlayClick = onPlayClick
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FBoxFocusableSurface(
                        onClick = onPasteClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("粘贴链接", color = FBoxColors.TextPrimary, fontSize = 15.sp)
                    }
                    FBoxFocusableSurface(
                        onClick = onPlayClick,
                        normalBg = FBoxColors.SurfaceSelected,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("播放", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PushUrlField(
    url: String,
    errorText: String?,
    onUrlChange: (String) -> Unit,
    onPlayClick: () -> Unit
) {
    OutlinedTextField(
        value = url,
        onValueChange = onUrlChange,
        singleLine = true,
        isError = errorText != null,
        placeholder = { Text("输入或粘贴视频、网页链接", color = FBoxColors.TextSecondary) },
        supportingText = errorText?.let { err -> { Text(err, color = FBoxColors.Danger) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onPlayClick() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = FBoxColors.Surface,
            unfocusedContainerColor = FBoxColors.Surface,
            focusedBorderColor = FBoxColors.BorderFocused,
            unfocusedBorderColor = FBoxColors.Border,
            cursorColor = FBoxColors.Accent
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Preview(showBackground = true, widthDp = 960, heightDp = 540)
@Composable
fun PushScreenTvPreview() {
    PushScreen(isTv = true, addressText = "手机/电脑扫描二维码或浏览器访问\nhttp://192.168.1.2:9979/")
}

@Preview(showBackground = true, widthDp = 392, heightDp = 700)
@Composable
fun PushScreenMobilePreview() {
    PushScreen(isTv = false)
}
