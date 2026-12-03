package com.github.tvbox.osc.ui.compose

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.util.ScreenUtils

@Composable
fun RemoteDialogContent(
    address: String,
    qrBitmap: Bitmap?,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val isTv = ScreenUtils.isTv(LocalContext.current)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (qrBitmap != null) {
            Box(
                modifier = Modifier
                    .background(Color.White, RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "QR Code",
                    modifier = Modifier.size(if (isTv) 184.dp else 136.dp)
                )
            }
        }
        Text(
            text = "手机/电脑扫描上方二维码或者直接浏览器访问地址\n$address",
            color = Color(0xFFFFFFFF),
            fontSize = if (isTv) 16.sp else 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
        )
        if (isTv && onClose != null) {
            val closeFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
            TvFocusActionButton(
                text = "关闭",
                onClick = onClose,
                accent = true,
                focusRequester = closeFocus,
                modifier = Modifier.padding(top = 14.dp)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1D202A)
@Composable
private fun RemoteDialogPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        RemoteDialogContent(
            address = "http://192.168.1.100:9978",
            qrBitmap = null
        )
    }
}
