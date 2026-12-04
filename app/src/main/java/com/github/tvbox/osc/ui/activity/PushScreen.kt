package com.github.tvbox.osc.ui.activity

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fbox.mobile.MobileSheets
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.event.ServerEvent
import com.github.tvbox.osc.receiver.PushReceiver
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.ui.compose.PushScreen as ComposePushScreen
import com.github.tvbox.osc.ui.tv.QRCodeGen
import com.github.tvbox.osc.util.ScreenUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

/** Entry point for direct links, TV QR push, and links handled by the subscription's push source. */
class PushScreen : ScreenController() {
    private var eventBusRegistered = false
    private var urlText by mutableStateOf("")
    private var errorText by mutableStateOf<String?>(null)
    private var qrBitmap by mutableStateOf<Bitmap?>(null)
    private var addressText by mutableStateOf("")

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): (@Composable () -> Unit) = {
        ComposePushScreen(
            url = urlText,
            errorText = errorText,
            isTv = ScreenUtils.isTv(this),
            qrBitmap = qrBitmap,
            addressText = addressText,
            onUrlChange = {
                urlText = it
                if (errorText != null) errorText = null
            },
            onPasteClick = ::pasteFromClipboard,
            onPlayClick = ::play
        )
    }

    override fun init() {
        if (ScreenUtils.isTv(this)) {
            EventBus.getDefault().register(this)
            eventBusRegistered = true
            updatePushQr()
        }
    }

    override fun onResume() {
        super.onResume()
        if (ScreenUtils.isTv(this)) {
            updatePushQr()
        }
    }

    private fun pasteFromClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.primaryClip == null) {
            Toast.makeText(this, "剪贴板中没有内容", Toast.LENGTH_SHORT).show()
            return
        }
        val value = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)
        urlText = value?.toString()?.trim() ?: ""
        errorText = null
    }

    private fun updatePushQr() {
        ControlManager.get().startServer()
        val address = ControlManager.get().getAddress(false)
        addressText = if (address.isNotEmpty()) {
            "手机/电脑扫描二维码或浏览器访问\n$address"
        } else {
            "正在启动本地推送服务..."
        }
        if (address.isNotEmpty()) {
            val size = MobileSheets.dp(this, 220f).coerceAtLeast(240)
            qrBitmap = QRCodeGen.generateBitmap(address, size, size)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun server(event: ServerEvent) {
        if (event.type == ServerEvent.SERVER_SUCCESS && ScreenUtils.isTv(this)) {
            updatePushQr()
        }
    }

    private fun play() {
        val url = urlText.trim()
        if (url.isEmpty()) {
            errorText = "请输入播放链接"
            return
        }
        PushReceiver.send(this, url)
    }

    override fun onDestroy() {
        if (eventBusRegistered) {
            EventBus.getDefault().unregister(this)
            eventBusRegistered = false
        }
        super.onDestroy()
    }
}
