package com.fbox.mobile.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.fbox.mobile.MobileSheets
import com.github.tvbox.osc.R
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.dialog.BaseDialog
import com.github.tvbox.osc.ui.tv.QRCodeGen
import com.github.tvbox.osc.util.ImgUtil
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.viewmodel.SourceViewModel
import me.jessyan.autosize.utils.AutoSizeUtils
import org.greenrobot.eventbus.EventBus
import org.json.JSONObject
import java.util.Collections
import java.util.concurrent.Executors

object MobileConfigAuth {

    private fun isTvContext(context: Context?): Boolean {
        val ctx = context ?: runCatching { com.github.tvbox.osc.base.App.getInstance() }.getOrNull()
        return ctx != null && ScreenUtils.isTv(ctx)
    }

    @JvmStatic
    fun title(video: Movie.Video): String = title(null, video)

    @JvmStatic
    fun title(context: Context?, video: Movie.Video): String {
        val safeName = video.name ?: ""
        if (isTvContext(context)) return safeName
        val source: SourceBean? = ApiConfig.get().getSource(video.sourceKey)
        if (!ConfigAuthProvider.isQrAction(source, video.action, safeName)) return safeName
        if (safeName.endsWith("注册")) return safeName
        return safeName.replace("扫码登录", "手机登录").replace("扫码", "手机授权").replace("二维码", "授权链接")
    }

    @JvmStatic
    fun note(video: Movie.Video): String? = note(null, video)

    @JvmStatic
    fun note(context: Context?, video: Movie.Video): String? {
        val safeName = video.name ?: ""
        if (isTvContext(context)) return video.note
        val source: SourceBean? = ApiConfig.get().getSource(video.sourceKey)
        if (!ConfigAuthProvider.isQrAction(source, video.action, safeName)) return video.note
        if (safeName.endsWith("注册")) return "点击打开注册页面"
        val currentNote = video.note
        return currentNote?.replace("未扫码", "未登录")?.replace("扫码", "授权") ?: "App 授权 / 手机登录"
    }

    private fun getContext(owner: Any): Context {
        return (owner as? Context)
            ?: (owner as? com.github.tvbox.osc.base.ScreenSection)?.requireContext()
            ?: com.github.tvbox.osc.base.App.getInstance()
    }

    @JvmStatic
    fun handle(owner: LifecycleOwner, video: Movie.Video, refreshed: Runnable): Boolean =
        handle(owner, video, refreshed, null)

    @JvmStatic
    fun handle(
        owner: LifecycleOwner,
        video: Movie.Video,
        refreshed: Runnable,
        fallbackAction: Runnable?
    ): Boolean {
        val safeName = video.name ?: ""
        val source: SourceBean? = ApiConfig.get().getSource(video.sourceKey)
        if (!ConfigAuthProvider.isQrAction(source, video.action, safeName)) return false
        val provider = ConfigAuthProvider.fromTitle(safeName)
        val context = getContext(owner)
        if (ScreenUtils.isTv(context)) {
            if (provider == null || !ConfigAuthProvider.supportsMobileApi(source) || safeName.endsWith("注册")) {
                return false
            }
            TvQrLoginDialog(owner, source!!, provider, refreshed, PluginAuthClient(source), fallbackAction).show()
            return true
        }
        if (provider == null || !ConfigAuthProvider.supportsMobileApi(source)) {
            val dialog = BaseDialog(context)
            dialog.setTitle("手机授权暂不可用")
            val messageView = message(context, "这条订阅没有提供可兼容的手机授权接口。请使用配置中心的账号、验证码或手动输入入口，或更换支持手机授权的订阅。")
            dialog.setContentView(messageView)
            bind(owner, dialog) {}
            dialog.show()
            return true
        }
        LoginSheet(owner, source!!, provider, safeName.endsWith("注册"), refreshed, PluginAuthClient(source)).show()
        return true
    }

    @JvmStatic
    @JvmOverloads
    fun handleActionResult(
        owner: LifecycleOwner,
        jsonObject: JSONObject?,
        onDone: Runnable?,
        refreshOnPlainMsg: Boolean = false
    ) {
        if (jsonObject == null) return
        val context = getContext(owner)
        val qrPayload = jsonObject.optString("qr")
            .ifEmpty { jsonObject.optString("qrcode") }
            .ifEmpty { jsonObject.optString("qrUrl") }
        val imgPayload = jsonObject.optString("img")
            .ifEmpty { jsonObject.optString("image") }
        val type = jsonObject.optString("type")
        val action = jsonObject.optString("action")
        val urlPayload = if (type.contains("qr", ignoreCase = true) || action.contains("qr", ignoreCase = true)) {
            jsonObject.optString("url")
        } else {
            ""
        }
        val payload = qrPayload.ifEmpty { imgPayload }.ifEmpty { urlPayload }
        val msg = jsonObject.optString("msg").ifEmpty { jsonObject.optString("tip") }
        if (payload.isNotEmpty()) {
            val title = jsonObject.optString("title").ifEmpty { "扫码提示" }
            showStaticQrDialog(owner, context, title, payload, imgPayload.isNotEmpty() && qrPayload.isEmpty(), msg, onDone)
            return
        }
        if (msg.isNotEmpty()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            if (refreshOnPlainMsg) onDone?.run()
        }
    }

    private fun showStaticQrDialog(
        owner: LifecycleOwner,
        context: Context,
        title: String,
        payload: String,
        isImageUrl: Boolean,
        msg: String,
        onDone: Runnable?
    ) {
        val dialog = BaseDialog(context)
        dialog.setTitle(title)
        dialog.setCanceledOnTouchOutside(true)
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = AutoSizeUtils.mm2px(context, 16f)
            setPadding(pad, pad, pad, pad)
        }
        val qrSize = AutoSizeUtils.mm2px(context, 280f).coerceAtLeast(240)
        val qrBox = createQrBox(context, qrSize)
        val qrImage = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        qrBox.addView(qrImage, FrameLayout.LayoutParams(-1, -1))
        when {
            payload.startsWith("data:image/") -> {
                val bmp = decodeEmbeddedQrBitmap(payload)
                if (bmp != null) qrImage.setImageBitmap(bmp)
            }
            isImageUrl && (payload.startsWith("http://") || payload.startsWith("https://")) -> {
                ImgUtil.load(payload, qrImage, AutoSizeUtils.mm2px(context, 6f), qrSize, qrSize, title, ImageView.ScaleType.FIT_CENTER)
            }
            else -> {
                val bmp = QRCodeGen.generateBitmap(payload, qrSize, qrSize, 1)
                if (bmp != null) qrImage.setImageBitmap(bmp)
            }
        }
        body.addView(qrBox, LinearLayout.LayoutParams(qrSize, qrSize))
        if (msg.isNotEmpty()) {
            val msgView = TextView(context).apply {
                text = msg
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, AutoSizeUtils.mm2px(context, 14f), 0, 0)
            }
            body.addView(msgView)
        }
        val closeButton = createTvButton(context, "关闭") { dialog.dismiss() }
        val btnParams = LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = AutoSizeUtils.mm2px(context, 16f)
        }
        body.addView(closeButton, btnParams)
        dialog.setContentView(body)
        bind(owner, dialog) { onDone?.run() }
        dialog.show()
        closeButton.post { closeButton.requestFocus() }
    }

    private fun createQrBox(context: Context, size: Int): FrameLayout {
        val frame = FrameLayout(context)
        val bg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = AutoSizeUtils.mm2px(context, 10f).toFloat()
        }
        frame.background = bg
        val pad = AutoSizeUtils.mm2px(context, 12f)
        frame.setPadding(pad, pad, pad, pad)
        frame.minimumWidth = size
        frame.minimumHeight = size
        return frame
    }

    private fun createTvButton(context: Context, label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            setBackgroundResource(R.drawable.mobile_surface)
            val padH = AutoSizeUtils.mm2px(context, 24f)
            val padV = AutoSizeUtils.mm2px(context, 10f)
            setPadding(padH, padV, padH, padV)
            setOnClickListener { onClick() }
        }
    }

    private fun decodeEmbeddedQrBitmap(payload: String): Bitmap? {
        if (!payload.startsWith("data:image/") || payload.length >= 1_000_000) return null
        return try {
            val comma = payload.indexOf(',')
            if (comma < 0 || !payload.substring(0, comma).endsWith(";base64")) return null
            val data = Base64.decode(payload.substring(comma + 1), Base64.DEFAULT)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
            if (options.outWidth <= 0 || options.outHeight <= 0 || options.outWidth > 2048 || options.outHeight > 2048) {
                return null
            }
            BitmapFactory.decodeByteArray(data, 0, data.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun message(context: Context, text: String): TextView {
        val view = TextView(context)
        view.text = text
        view.textSize = 15f
        view.setTextColor(Color.WHITE)
        view.setPadding(0, MobileSheets.dp(context, 12f), 0, MobileSheets.dp(context, 16f))
        return view
    }

    private fun bind(owner: LifecycleOwner, dialog: BaseDialog, cleanup: Runnable) {
        val lifecycle = owner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) dialog.dismiss()
        }
        lifecycle.addObserver(observer)
        dialog.setOnDismissListener {
            lifecycle.removeObserver(observer)
            cleanup.run()
        }
    }

    internal class LoginSheet(
        private val owner: LifecycleOwner,
        private val source: SourceBean,
        private val provider: ConfigAuthProvider,
        private val registration: Boolean,
        private val refreshed: Runnable,
        private val backend: AuthSession.Backend,
        private val openApp: (Context, ConfigAuthProvider, String) -> Boolean = AuthLinks::openApp
    ) {
        private val main = Handler(Looper.getMainLooper())
        private val context: Context = getContext(owner)
        private val dialog: BaseDialog
        private val status: TextView
        private val appButton: TextView
        private val browserButton: TextView
        private var session: AuthSession? = null
        private var url = ""

        init {
            dialog = BaseDialog(context)
            dialog.setTitle(provider.label + (if (registration) "注册" else "手机登录"))
            val body = LinearLayout(context)
            body.orientation = LinearLayout.VERTICAL
            status = message(context, if (registration) "正在读取注册入口…" else "正在准备授权…")
            body.addView(status)
            appButton = add(body, "重新尝试 App 授权") { start() }
            browserButton = add(body, "在浏览器继续授权") {
                if (!AuthLinks.openWeb(context, provider, url)) {
                    status.text = "没有可用的浏览器，请使用下方登录方式"
                } else {
                    status.text = "请在打开的页面确认授权，完成后返回 FBox"
                }
            }
            browserButton.visibility = View.GONE
            if (!registration && provider.supportsWebLogin()) {
                add(body, "网页登录") {
                    stopSession()
                    val intent = com.github.tvbox.osc.ui.activity.ScreenIntents.create(context, ConfigWebLoginScreen::class.java)
                    intent.putExtra("source", source.key)
                    intent.putExtra("provider", provider.id)
                    context.startActivity(intent)
                    dialog.dismiss()
                }
            }
            if (!registration && provider.saveAction.isNotEmpty()) {
                add(body, if (provider.cookieUrl.isEmpty()) "粘贴 Token" else "粘贴 Cookie") {
                    stopSession()
                    showManual()
                }
            }
            if (!registration) {
                body.addView(message(context, "优先打开对应 App。若 App 不支持此授权链接，可选择其他登录方式。只有登录信息保存成功后才会更新状态。"))
            }
            dialog.setContentView(body)
            bind(owner, dialog) { stopSession() }
        }

        private fun add(body: LinearLayout, label: String, click: Runnable): TextView {
            val button = MobileSheets.action(body.context, label)
            val params = LinearLayout.LayoutParams(-1, -2)
            params.topMargin = MobileSheets.dp(body.context, 8f)
            body.addView(button, params)
            button.setOnClickListener { click.run() }
            return button
        }

        fun show() {
            dialog.show()
            start()
        }

        private fun stopSession() {
            session?.close()
            session = null
        }

        private fun start() {
            stopSession()
            url = ""
            browserButton.visibility = View.GONE
            appButton.isEnabled = false
            status.text = if (registration) "正在读取注册入口…" else "正在准备授权…"
            if (registration) {
                val worker = Executors.newSingleThreadExecutor()
                worker.execute {
                    var link = provider.loginUrl
                    try {
                        val value = backend.request("status", Collections.emptyMap()).optString(provider.registerKey)
                        if (provider.allows(value)) link = value
                    } catch (ignored: Exception) {
                    }
                    val target = link
                    main.post {
                        if (dialog.isShowing) {
                            appButton.isEnabled = true
                            if (openApp(context, provider, target) ||
                                AuthLinks.openWeb(context, provider, target)
                            ) {
                                dialog.dismiss()
                            } else {
                                status.text = "当前注册入口不可用，请稍后重试"
                            }
                        }
                    }
                }
                worker.shutdown()
                return
            }
            session = AuthSession(
                backend,
                provider.id,
                Executors.newSingleThreadScheduledExecutor(),
                { command -> main.post(command) },
                object : AuthSession.Listener {
                    override fun ready(payload: String) {
                        url = AuthLinks.decode(provider, payload)
                        appButton.isEnabled = true
                        if (url.isEmpty()) {
                            status.text = "此平台未提供可直接打开的授权链接，请使用下方登录方式"
                            stopSession()
                            return
                        }
                        browserButton.visibility = View.VISIBLE
                        val opened = openApp(context, provider, url)
                        status.text = if (opened) {
                            "请在打开的 App 中确认授权，完成后返回 FBox"
                        } else {
                            "没有找到可接收此授权链接的 App，请选择下方其他登录方式。"
                        }
                    }

                    override fun waiting() {}

                    override fun success() {
                        saved()
                    }

                    override fun failed(message: String) {
                        appButton.isEnabled = true
                        browserButton.visibility = View.GONE
                        status.text = message
                    }
                }
            )
            session?.start()
        }

        private fun showManual() {
            val inputDialog = BaseDialog(context)
            inputDialog.setTitle(provider.label + " · 粘贴登录信息")
            val body = LinearLayout(context)
            body.orientation = LinearLayout.VERTICAL
            val input = EditText(context)
            input.setTextColor(Color.WHITE)
            input.setHintTextColor(0xFFADB4C4.toInt())
            input.hint = if (provider.cookieUrl.isEmpty()) "粘贴 Token" else "粘贴 Cookie"
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            input.minLines = 3
            input.maxLines = 6
            input.textSize = 14f
            body.addView(input)
            val result = message(context, "登录信息仅交给当前订阅保存，用于访问你的网盘或账号。")
            body.addView(result)
            val save = add(body, "保存登录信息") {}
            save.setOnClickListener {
                val value = input.text.toString().trim()
                if (value.isEmpty()) {
                    input.error = "请先粘贴登录信息"
                    return@setOnClickListener
                }
                if (value.length > 32768) {
                    input.error = "登录信息过长，请检查内容"
                    return@setOnClickListener
                }
                save.isEnabled = false
                result.text = "正在保存…"
                MobileSheets.hideKeyboard(input)
                val worker = Executors.newSingleThreadExecutor()
                worker.execute {
                    var success = false
                    try {
                        success = backend.request(provider.saveAction, Collections.singletonMap("value", value))
                            .optInt("code", -1) == 0
                    } catch (ignored: Exception) {
                    }
                    val saved = success
                    main.post {
                        if (!inputDialog.isShowing) {
                            if (saved) {
                                SourceViewModel.clearRuntimeCache()
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_CONFIG_AUTH_CHANGED))
                            }
                            return@post
                        }
                        save.isEnabled = true
                        if (saved) {
                            input.setText("")
                            inputDialog.dismiss()
                            saved()
                        } else {
                            result.text = "保存失败，请检查登录信息或重新登录"
                        }
                    }
                }
                worker.shutdown()
            }
            inputDialog.setContentView(body)
            bind(owner, inputDialog) { input.setText("") }
            inputDialog.show()
        }

        private fun saved() {
            dialog.dismiss()
            SourceViewModel.clearRuntimeCache()
            Toast.makeText(context, "登录信息已保存", Toast.LENGTH_SHORT).show()
            refreshed.run()
        }
    }

    internal class TvQrLoginDialog(
        private val owner: LifecycleOwner,
        private val source: SourceBean,
        private val provider: ConfigAuthProvider,
        private val refreshed: Runnable,
        private val backend: AuthSession.Backend,
        private val fallbackAction: Runnable? = null
    ) {
        private val main = Handler(Looper.getMainLooper())
        private val context: Context = getContext(owner)
        private val dialog: BaseDialog
        private val qrImage: ImageView
        private val loading: ProgressBar
        private val status: TextView
        private val refreshButton: TextView
        private val closeButton: TextView
        private var session: AuthSession? = null
        private var triedFallback = false

        init {
            dialog = BaseDialog(context)
            dialog.setTitle("${provider.label}扫码登录")
            dialog.setCanceledOnTouchOutside(true)

            val body = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val pad = AutoSizeUtils.mm2px(context, 16f)
                setPadding(pad, pad, pad, pad)
            }
            val qrSize = AutoSizeUtils.mm2px(context, 280f).coerceAtLeast(240)
            val qrBox = createQrBox(context, qrSize)
            qrImage = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                visibility = View.GONE
            }
            loading = ProgressBar(context)
            qrBox.addView(qrImage, FrameLayout.LayoutParams(-1, -1))
            qrBox.addView(loading, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            body.addView(qrBox, LinearLayout.LayoutParams(qrSize, qrSize))

            status = TextView(context).apply {
                text = "正在获取授权二维码…"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, AutoSizeUtils.mm2px(context, 14f), 0, 0)
            }
            body.addView(status, LinearLayout.LayoutParams(-1, -2))

            val buttonRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            refreshButton = createTvButton(context, "刷新二维码") { start() }
            closeButton = createTvButton(context, "关闭") { dialog.dismiss() }
            buttonRow.addView(refreshButton, LinearLayout.LayoutParams(-2, -2))
            buttonRow.addView(closeButton, LinearLayout.LayoutParams(-2, -2).apply {
                leftMargin = AutoSizeUtils.mm2px(context, 16f)
            })
            body.addView(buttonRow, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = AutoSizeUtils.mm2px(context, 16f)
            })

            dialog.setContentView(body)
            bind(owner, dialog) { stopSession() }
        }

        fun show() {
            dialog.show()
            closeButton.post { closeButton.requestFocus() }
            start()
        }

        private fun stopSession() {
            session?.close()
            session = null
        }

        private fun start() {
            stopSession()
            qrImage.visibility = View.GONE
            qrImage.setImageDrawable(null)
            loading.visibility = View.VISIBLE
            refreshButton.isEnabled = false
            status.text = "正在获取授权二维码…"
            session = AuthSession(
                backend,
                provider.id,
                Executors.newSingleThreadScheduledExecutor(),
                { command -> main.post(command) },
                object : AuthSession.Listener {
                    override fun ready(payload: String) {
                        val qrSize = AutoSizeUtils.mm2px(context, 260f).coerceAtLeast(240)
                        val bitmap = resolveQrBitmap(payload, qrSize)
                        loading.visibility = View.GONE
                        refreshButton.isEnabled = true
                        if (bitmap == null) {
                            status.text = "二维码生成失败，请点击刷新重试"
                            return
                        }
                        qrImage.setImageBitmap(bitmap)
                        qrImage.visibility = View.VISIBLE
                        status.text = "请使用手机「${provider.label}」App 扫描上方二维码"
                    }

                    override fun waiting() {}

                    override fun success() {
                        dialog.dismiss()
                        SourceViewModel.clearRuntimeCache()
                        Toast.makeText(context, "登录信息已保存", Toast.LENGTH_SHORT).show()
                        refreshed.run()
                    }

                    override fun failed(message: String) {
                        loading.visibility = View.GONE
                        refreshButton.isEnabled = true
                        if (fallbackAction != null && !triedFallback && message.contains("没有提供可用的")) {
                            triedFallback = true
                            dialog.dismiss()
                            fallbackAction.run()
                            return
                        }
                        status.text = message
                    }
                }
            )
            session?.start()
        }

        private fun resolveQrBitmap(payload: String, qrSize: Int): Bitmap? {
            if (payload.startsWith("data:image/")) {
                val decodedUrl = AuthLinks.decode(provider, payload)
                if (decodedUrl.isNotEmpty()) {
                    QRCodeGen.generateBitmap(decodedUrl, qrSize, qrSize, 1)?.let { return it }
                }
                return decodeEmbeddedQrBitmap(payload)
            }
            return QRCodeGen.generateBitmap(payload, qrSize, qrSize, 1)
        }
    }
}
