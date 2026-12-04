package com.github.tvbox.osc.ui.dialog

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fbox.mobile.MobileSheets
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.event.ServerEvent
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.ui.adapter.ApiHistoryDialogAdapter
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.ui.tv.QRCodeGen
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.ScreenUtils
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.ArrayList

class ApiDialog(context: Context) : BaseDialog(context) {
    private var apiText by mutableStateOf(Hawk.get(HawkConfig.API_URL, ""))
    private var liveApiText by mutableStateOf(Hawk.get(HawkConfig.LIVE_API_URL, Hawk.get(HawkConfig.API_URL, "")))
    private var qrBitmap by mutableStateOf<Bitmap?>(null)
    private var addressText by mutableStateOf("")
    private var listener: OnListener? = null

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_API_URL_CHANGE) {
            val url = (event.obj as? String) ?: ""
            apiText = url
            liveApiText = url
        } else if (event.type == RefreshEvent.TYPE_LIVE_API_URL_CHANGE) {
            liveApiText = (event.obj as? String) ?: ""
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun server(event: ServerEvent) {
        if (event.type == ServerEvent.SERVER_SUCCESS && ScreenUtils.isTv(context)) {
            updateTvQrCode()
        }
    }

    init {
        setCanceledOnTouchOutside(false)
        sheetTitle = "订阅配置"

        setComposeContent("dialog_api") {
            val isTv = ScreenUtils.isTv(this.context)
            val confirmFocus = remember { FocusRequester() }
            val localBtnFocus = remember { FocusRequester() }

            LaunchedEffect(isTv) {
                if (isTv) {
                    updateTvQrCode()
                    runCatching { localBtnFocus.requestFocus() }
                }
            }

            FBoxTheme {
                val formContent: @androidx.compose.runtime.Composable (Modifier) -> Unit = { mod ->
                    Column(
                        modifier = mod,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("点播配置地址", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = apiText,
                            onValueChange = { apiText = it },
                            singleLine = true,
                            placeholder = { Text("输入点播配置 URL 或本地路径", color = FBoxColors.TextSecondary) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = apiFieldColors(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FBoxFocusableSurface(
                                onClick = { pasteInto(isLive = false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Text("粘贴地址", color = FBoxColors.TextPrimary, fontSize = 13.sp)
                            }
                            FBoxFocusableSurface(
                                onClick = { listener?.onLocalConfig(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .focusRequester(localBtnFocus)
                            ) {
                                Text("选择本地文件", color = FBoxColors.TextPrimary, fontSize = 13.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("直播配置地址", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = liveApiText,
                            onValueChange = { liveApiText = it },
                            singleLine = true,
                            placeholder = { Text("留空默认跟随点播配置", color = FBoxColors.TextSecondary) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { runCatching { confirmFocus.requestFocus() } }),
                            colors = apiFieldColors(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FBoxFocusableSurface(
                                onClick = { pasteInto(isLive = true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Text("粘贴直播", color = FBoxColors.TextPrimary, fontSize = 13.sp)
                            }
                            FBoxFocusableSurface(
                                onClick = { listener?.onLocalConfig(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Text("本地直播", color = FBoxColors.TextPrimary, fontSize = 13.sp)
                            }
                            FBoxFocusableSurface(
                                onClick = ::openLiveHistory,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Text("历史", color = FBoxColors.TextPrimary, fontSize = 13.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FBoxFocusableSurface(
                                onClick = { cancel() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("取消", color = FBoxColors.TextPrimary, fontSize = 14.sp)
                            }
                            FBoxFocusableSurface(
                                onClick = ::saveAndDismiss,
                                normalBg = FBoxColors.SurfaceSelected,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .focusRequester(confirmFocus)
                            ) {
                                Text("确定", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (isTv) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        formContent(Modifier.weight(1.5f))
                        Column(
                            modifier = Modifier.weight(0.9f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val bmp = qrBitmap
                            if (bmp != null && !bmp.isRecycled) {
                                Box(
                                    modifier = Modifier
                                        .size(160.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "配置二维码",
                                        modifier = Modifier.size(148.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = addressText.ifEmpty { "本地服务启动中..." },
                                color = FBoxColors.TextSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    formContent(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun apiFieldColors() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedContainerColor = FBoxColors.Surface,
        unfocusedContainerColor = FBoxColors.Surface,
        focusedBorderColor = FBoxColors.BorderFocused,
        unfocusedBorderColor = FBoxColors.Border,
        cursorColor = FBoxColors.Accent
    )

    private fun openLiveHistory() {
        val history = Hawk.get(HawkConfig.LIVE_API_HISTORY, ArrayList<String>())
        if (history.isEmpty()) {
            Toast.makeText(context, "直播历史为空", Toast.LENGTH_SHORT).show()
            return
        }
        val current = Hawk.get(HawkConfig.LIVE_API_URL, "")
        val idx = history.indexOf(current).coerceAtLeast(0)
        val dialog = ApiHistoryDialog(context)
        dialog.setTip("直播历史配置")
        dialog.setAdapter(object : ApiHistoryDialogAdapter.SelectDialogInterface {
            override fun click(value: String) {
                liveApiText = value
                dialog.dismiss()
            }

            override fun del(value: String, data: ArrayList<String>) {
                Hawk.put(HawkConfig.LIVE_API_HISTORY, data)
            }
        }, history, idx)
        dialog.show()
    }

    private fun updateTvQrCode() {
        ControlManager.get().startServer()
        val address = ControlManager.get().getAddress(false)
        addressText = if (address.isNotEmpty()) {
            "扫码或浏览器访问\n$address"
        } else {
            "本地服务启动中..."
        }
        if (address.isNotEmpty()) {
            val size = MobileSheets.dp(context, 160f).coerceAtLeast(180)
            qrBitmap = QRCodeGen.generateBitmap(address, size, size)
        }
    }

    private fun pasteInto(isLive: Boolean) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.primaryClip == null) {
            Toast.makeText(context, "剪贴板中没有内容", Toast.LENGTH_SHORT).show()
            return
        }
        val value = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim() ?: ""
        if (isLive) liveApiText = value else apiText = value
    }

    private fun saveAndDismiss() {
        val newApi = apiText.trim()
        var newLiveApi = liveApiText.trim()
        if (newApi.isNotEmpty()) {
            HistoryHelper.setApiHistory(newApi)
        }
        if (newLiveApi.isEmpty()) newLiveApi = newApi
        if (newLiveApi.isNotEmpty()) {
            HistoryHelper.setLiveApiHistory(newLiveApi)
        }
        Hawk.put(HawkConfig.LIVE_API_URL, newLiveApi)
        listener?.onchange(newApi)
        dismiss()
    }

    fun setOnListener(listener: OnListener?) {
        this.listener = listener
    }

    override fun onStart() {
        super.onStart()
        if (!EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().register(this)
        }
        if (ScreenUtils.isTv(context)) {
            updateTvQrCode()
        }
    }

    override fun onStop() {
        if (EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().unregister(this)
        }
        super.onStop()
    }

    fun setLocalApi(api: String?, live: Boolean) {
        if (live) liveApiText = api ?: "" else apiText = api ?: ""
    }

    interface OnListener {
        fun onchange(api: String)
        fun onLocalConfig(live: Boolean)
    }
}
