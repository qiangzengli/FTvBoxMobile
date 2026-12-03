package com.github.tvbox.osc.ui.activity

import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.fbox.mobile.MobileSheets
import com.github.tvbox.osc.R
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.event.ServerEvent
import com.github.tvbox.osc.receiver.PushReceiver
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.ui.tv.QRCodeGen
import com.github.tvbox.osc.util.ScreenUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

/** Entry point for direct links, TV QR push, and links handled by the subscription's push source. */
class PushScreen : ScreenController() {
    private var eventBusRegistered = false

    override fun getLayoutResID(): Int = R.layout.activity_push

    override fun init() {
        val isTv = ScreenUtils.isTv(this)
        val input: EditText = requireNotNull(findViewById(R.id.mobileLinkInput))
        val pasteBtn = findViewById<View>(R.id.pushLocal)
        val playBtn = findViewById<View>(R.id.mobilePlayLink)

        pasteBtn?.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.primaryClip == null) {
                Toast.makeText(this, "剪贴板中没有内容", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val value = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)
            input.setText(value?.toString()?.trim() ?: "")
            input.setSelection(input.length())
        }
        playBtn?.setOnClickListener { play(input) }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) {
                play(input)
                true
            } else {
                false
            }
        }

        if (isTv) {
            EventBus.getDefault().register(this)
            eventBusRegistered = true
            input.showSoftInputOnFocus = false
            input.setOnClickListener {
                input.showSoftInputOnFocus = true
                input.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
            }
            updatePushQr()
            (playBtn ?: pasteBtn ?: input).post {
                (playBtn ?: pasteBtn ?: input).requestFocus()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (ScreenUtils.isTv(this)) {
            updatePushQr()
        }
    }

    private fun updatePushQr() {
        val qrView = findViewById<ImageView>(R.id.ivQRCode) ?: return
        val addressView = findViewById<TextView>(R.id.tvAddress) ?: return
        qrView.visibility = View.VISIBLE
        addressView.visibility = View.VISIBLE
        ControlManager.get().startServer()
        val address = ControlManager.get().getAddress(false)
        addressView.text = if (address.isNotEmpty()) {
            "手机/电脑扫描二维码或浏览器访问\n$address"
        } else {
            "正在启动本地推送服务..."
        }
        if (address.isNotEmpty()) {
            val size = resources.getDimensionPixelSize(R.dimen.vs_240).takeIf { it > 0 } ?: MobileSheets.dp(this, 200f)
            qrView.setImageBitmap(QRCodeGen.generateBitmap(address, size, size))
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun server(event: ServerEvent) {
        if (event.type == ServerEvent.SERVER_SUCCESS && ScreenUtils.isTv(this)) {
            updatePushQr()
        }
    }

    private fun play(input: EditText) {
        val url = input.text.toString().trim()
        if (url.isEmpty()) {
            input.error = "请输入播放链接"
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
