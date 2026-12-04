package com.github.tvbox.osc.ui.activity

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fbox.mobile.sync.AccountScreen
import com.fbox.mobile.sync.AccountSync
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.api.DanmakuApi
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.IJKCode
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.adapter.ApiHistoryDialogAdapter
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.ui.dialog.AboutDialog
import com.github.tvbox.osc.ui.dialog.ApiDialog
import com.github.tvbox.osc.ui.dialog.ApiHistoryDialog
import com.github.tvbox.osc.ui.dialog.BackupDialog
import com.github.tvbox.osc.ui.dialog.DanmuApiDialog
import com.github.tvbox.osc.ui.dialog.SelectDialog
import com.github.tvbox.osc.ui.dialog.XWalkInitDialog
import com.github.tvbox.osc.util.AppManager
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.FileUtils
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.LOG
import com.github.tvbox.osc.util.OkGoHelper
import com.github.tvbox.osc.util.PlayerHelper
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.viewmodel.SourceViewModel
import com.lzy.okgo.OkGo
import com.lzy.okgo.callback.FileCallback
import com.lzy.okgo.model.Response
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.ArrayList
import java.util.Arrays

class SettingsScreen : ScreenController() {

    fun interface DevModeCallback {
        fun onChange()
    }

    companion object {
        private const val REQUEST_LOCAL_CONFIG = 1001

        @JvmField
        var callback: DevModeCallback? = null
    }

    private val mHandler = Handler(Looper.getMainLooper())
    private var currentApi: String? = null
    private var homeRec = 0
    private var currentLiveApi: String? = null
    var devMode: String = ""

    private var apiDialog: ApiDialog? = null
    private var selectLocalLive = false
    private var pendingApiState: Bundle? = null

    // Reactive UI state
    private var apiUrlText by mutableStateOf("")
    private var apiLineText by mutableStateOf("")
    private var showApiLine by mutableStateOf(false)
    private var homeSourceText by mutableStateOf("")
    private var nextEnterText by mutableStateOf("点播")
    private var homeRecText by mutableStateOf("")
    private var homeLayoutText by mutableStateOf("")
    private var searchViewText by mutableStateOf("")
    private var fastSearchText by mutableStateOf("")
    private var playerText by mutableStateOf("")
    private var ijkCodecText by mutableStateOf("")
    private var m3u8AdText by mutableStateOf("")
    private var danmuOpenText by mutableStateOf("")
    private var danmuApiText by mutableStateOf("")
    private var renderText by mutableStateOf("")
    private var autoSwitchLineText by mutableStateOf("")
    private var dnsText by mutableStateOf("")
    private var parseWebViewText by mutableStateOf("")
    private var historyMergeText by mutableStateOf("")
    private var historyNumText by mutableStateOf("")
    private var scaleText by mutableStateOf("")
    private var showPreviewText by mutableStateOf("")
    private var ijkCacheText by mutableStateOf("")
    private var debugOpenText by mutableStateOf("")
    private var showDebugRow by mutableStateOf(false)

    private val mDevModeRun = Runnable { devMode = "" }

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): (@Composable () -> Unit) = {
        val isTv = ScreenUtils.isTv(this)
        val portrait = !isTv && isPhonePortrait()
        val firstFocus = remember { FocusRequester() }
        val accountStatus by AccountSync.status.collectAsState()

        LaunchedEffect(isTv) {
            if (isTv) runCatching { firstFocus.requestFocus() }
        }

        FBoxTheme {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FBoxColors.Bg)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isTv) 20.dp else 14.dp, vertical = if (isTv) 16.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingRowItem("账号与同步", accountStatus.session?.username ?: "未登录") {
                    jumpActivity(AccountScreen::class.java)
                }
                if (portrait) {
                    SettingRowItem("配置地址", apiUrlText, onClick = { showApiDialog() })
                    SettingRowItem("配置历史", "", onClick = ::openApiHistory)
                    if (showApiLine) SettingRowItem("线路选择", apiLineText, onClick = ::openApiLine)
                    SettingRowItem("首页站源", homeSourceText, onClick = ::openHomeSourceDialog)
                    SettingRowItem("下次进入", nextEnterText, onClick = ::toggleDefaultLive)
                    SettingRowItem("首页推荐", homeRecText, onClick = ::openHomeRecDialog)
                    SettingRowItem("首页布局", homeLayoutText, onClick = ::openHomeLayoutDialog)
                    SettingRowItem("搜索展示", searchViewText, onClick = ::openSearchViewDialog)
                    SettingRowItem("聚合搜索", fastSearchText, onClick = ::toggleFastSearch)
                    SettingRowItem("播放器", playerText, onClick = ::openPlayerDialog)
                    SettingRowItem("IJK解码方式", ijkCodecText, onClick = ::openIjkCodecDialog)
                    SettingRowItem("去广告", m3u8AdText, onClick = ::toggleM3u8Ad)
                    SettingRowItem("弹幕", danmuOpenText, onClick = ::toggleDanmuOpen)
                    SettingRowItem("弹幕地址", danmuApiText, onClick = ::openDanmuApiDialog)
                    SettingRowItem("渲染方式", renderText, onClick = ::openRenderDialog)
                    SettingRowItem("自动换线", autoSwitchLineText, onClick = ::toggleAutoSwitchLine)
                    SettingRowItem("安全DNS", dnsText, onClick = ::openDnsDialog)
                    SettingRowItem("嗅探Webview", parseWebViewText, onClick = ::toggleParseWebView)
                    SettingRowItem("历史合并", historyMergeText, onClick = ::toggleHistoryMerge)
                    SettingRowItem("历史记录", historyNumText, onClick = ::openHistoryNumDialog)
                    SettingRowItem("换张壁纸", "", onClick = ::changeRemoteWallpaper)
                    SettingRowItem("重置壁纸", "", onClick = ::resetWallpaper)
                    SettingRowItem("画面缩放", scaleText, onClick = ::openScaleDialog)
                    SettingRowItem("窗口预览", showPreviewText, onClick = ::toggleShowPreview)
                    SettingRowItem("IJK缓存", ijkCacheText, onClick = ::toggleIjkCache)
                    SettingRowItem("清空缓存", "", onClick = ::clearCache)
                    SettingRowItem("数据备份", "", onClick = { BackupDialog(this@SettingsScreen).show() })
                    SettingRowItem("关于", "", onClick = { AboutDialog(this@SettingsScreen).show() })
                    if (showDebugRow) SettingRowItem("调试开关", debugOpenText, onClick = ::toggleDebugOpen)
                } else {
                    // Row 1: 配置地址 + 配置历史 (+ 线路)
                    SettingGroupRow {
                        SettingRowItem("配置地址", apiUrlText, Modifier.weight(if (showApiLine) 2f else 3f).focusRequester(firstFocus), onClick = { showApiDialog() })
                        SettingRowItem("配置历史", "", Modifier.weight(1f), onClick = ::openApiHistory)
                        if (showApiLine) SettingRowItem("线路", apiLineText, Modifier.weight(1f), onClick = ::openApiLine)
                    }
                    // Row 2: 首页站源 + 下次进入
                    SettingGroupRow {
                        SettingRowItem("首页站源", homeSourceText, Modifier.weight(3f), onClick = ::openHomeSourceDialog)
                        SettingRowItem("下次进入", nextEnterText, Modifier.weight(1f), onClick = ::toggleDefaultLive)
                    }
                    // Row 3: 首页推荐 + 首页布局 + 搜索展示 + 聚合搜索
                    SettingGroupRow {
                        SettingRowItem("首页推荐", homeRecText, Modifier.weight(1f), onClick = ::openHomeRecDialog)
                        SettingRowItem("首页布局", homeLayoutText, Modifier.weight(1f), onClick = ::openHomeLayoutDialog)
                        SettingRowItem("搜索展示", searchViewText, Modifier.weight(1f), onClick = ::openSearchViewDialog)
                        SettingRowItem("聚合搜索", fastSearchText, Modifier.weight(1f), onClick = ::toggleFastSearch)
                    }
                    // Row 4: 播放器 + IJK解码方式 + 去广告
                    SettingGroupRow {
                        SettingRowItem("播放器", playerText, Modifier.weight(2f), onClick = ::openPlayerDialog)
                        SettingRowItem("IJK解码方式", ijkCodecText, Modifier.weight(1f), onClick = ::openIjkCodecDialog)
                        SettingRowItem("去广告", m3u8AdText, Modifier.weight(1f), onClick = ::toggleM3u8Ad)
                    }
                    // Row 5: 弹幕 + 弹幕地址
                    SettingGroupRow {
                        SettingRowItem("弹幕", danmuOpenText, Modifier.weight(1f), onClick = ::toggleDanmuOpen)
                        SettingRowItem("弹幕地址", danmuApiText, Modifier.weight(1f), onClick = ::openDanmuApiDialog)
                    }
                    // Row 6: 渲染方式 + 自动换线 + 安全DNS
                    SettingGroupRow {
                        SettingRowItem("渲染方式", renderText, Modifier.weight(2f), onClick = ::openRenderDialog)
                        SettingRowItem("自动换线", autoSwitchLineText, Modifier.weight(1f), onClick = ::toggleAutoSwitchLine)
                        SettingRowItem("安全DNS", dnsText, Modifier.weight(1f), onClick = ::openDnsDialog)
                    }
                    // Row 7: 嗅探Webview + 历史合并 + 历史记录
                    SettingGroupRow {
                        SettingRowItem("嗅探Webview", parseWebViewText, Modifier.weight(2f), onClick = ::toggleParseWebView)
                        SettingRowItem("历史合并", historyMergeText, Modifier.weight(1f), onClick = ::toggleHistoryMerge)
                        SettingRowItem("历史记录", historyNumText, Modifier.weight(1f), onClick = ::openHistoryNumDialog)
                    }
                    // Row 8: 换张壁纸 + 重置壁纸 + 画面缩放 + 窗口预览
                    SettingGroupRow {
                        SettingRowItem("换张壁纸", "", Modifier.weight(1f), onClick = ::changeRemoteWallpaper)
                        SettingRowItem("重置壁纸", "", Modifier.weight(1f), onClick = ::resetWallpaper)
                        SettingRowItem("画面缩放", scaleText, Modifier.weight(1f), onClick = ::openScaleDialog)
                        SettingRowItem("窗口预览", showPreviewText, Modifier.weight(1f), onClick = ::toggleShowPreview)
                    }
                    // Row 9: IJK缓存 + 清空缓存 + 数据备份 + 关于
                    SettingGroupRow {
                        SettingRowItem("IJK缓存", ijkCacheText, Modifier.weight(1f), onClick = ::toggleIjkCache)
                        SettingRowItem("清空缓存", "", Modifier.weight(1f), onClick = ::clearCache)
                        SettingRowItem("数据备份", "", Modifier.weight(1f), onClick = { BackupDialog(this@SettingsScreen).show() })
                        SettingRowItem("关于", "", Modifier.weight(1f), onClick = { AboutDialog(this@SettingsScreen).show() })
                    }
                    if (showDebugRow) {
                        SettingRowItem("调试开关", debugOpenText, Modifier.fillMaxWidth(), onClick = ::toggleDebugOpen)
                    }
                }
            }
        }
    }

    @Composable
    private fun SettingGroupRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }

    @Composable
    private fun SettingRowItem(
        label: String,
        value: String,
        modifier: Modifier = Modifier.fillMaxWidth(),
        onClick: () -> Unit
    ) {
        FBoxFocusableSurface(
            onClick = onClick,
            modifier = modifier.height(50.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = FBoxColors.TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = value,
                    color = FBoxColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = ">", color = FBoxColors.TextSecondary, fontSize = 14.sp)
            }
        }
    }

    override fun init() {
        EventBus.getDefault().register(this)
        currentApi = Hawk.get(HawkConfig.API_URL, "")
        homeRec = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        currentLiveApi = Hawk.get(HawkConfig.LIVE_API_URL, "")
        refreshAllState()
        callback = DevModeCallback { showDebugRow = true }
    }

    private fun refreshAllState() {
        apiUrlText = Hawk.get(HawkConfig.API_URL, "")
        refreshApiLineState()
        homeSourceText = ApiConfig.get().getHomeSourceBean().name ?: ""
        nextEnterText = if (Hawk.get(HawkConfig.DEFAULT_LOAD_LIVE, false)) "直播" else "点播"
        homeRecText = getHomeRecName(Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC))
        homeLayoutText = if (Hawk.get(HawkConfig.HOME_REC_STYLE, true)) "多列海报" else "单列列表"
        searchViewText = if (Hawk.get(HawkConfig.SEARCH_VIEW, 0) == 0) "文字列表" else "缩略图"
        fastSearchText = if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) "开启" else "关闭"
        playerText = PlayerHelper.getPlayerName(Hawk.get(HawkConfig.PLAY_TYPE, 2))
        ijkCodecText = Hawk.get(HawkConfig.IJK_CODEC, "硬解码")
        m3u8AdText = if (Hawk.get(HawkConfig.M3U8_PURIFY, false)) "开启" else "关闭"
        danmuOpenText = if (DanmuHelper.isOpen()) "开启" else "关闭"
        refreshDanmuApiText()
        renderText = PlayerHelper.getRenderName(Hawk.get(HawkConfig.PLAY_RENDER, 0))
        autoSwitchLineText = if (Hawk.get(HawkConfig.AUTO_SWITCH_LINE, true)) "开启" else "关闭"
        dnsText = OkGoHelper.dnsHttpsList.getOrNull(Hawk.get(HawkConfig.DOH_URL, 0)) ?: ""
        parseWebViewText = if (Hawk.get(HawkConfig.PARSE_WEBVIEW, true)) "系统自带" else "XWalkView"
        historyMergeText = if (Hawk.get(HawkConfig.HISTORY_MERGE, false)) "开启" else "关闭"
        historyNumText = HistoryHelper.getHistoryNumName(Hawk.get(HawkConfig.HISTORY_NUM, 0))
        scaleText = PlayerHelper.getScaleName(Hawk.get(HawkConfig.PLAY_SCALE, 0))
        showPreviewText = if (Hawk.get(HawkConfig.SHOW_PREVIEW, true)) "开启" else "关闭"
        ijkCacheText = if (Hawk.get(HawkConfig.IJK_CACHE_PLAY, false)) "开启" else "关闭"
        val debugOpen = Hawk.get(HawkConfig.DEBUG_OPEN, false)
        debugOpenText = if (debugOpen) "已打开" else "已关闭"
        showDebugRow = !ScreenUtils.isTv(this) || debugOpen
    }

    private fun refreshApiLineState() {
        val apiLines = Hawk.get(HawkConfig.API_LINE_LIST, ArrayList<String>())
        val current = Hawk.get(HawkConfig.API_URL, "")
        val visible = HistoryHelper.isApiLineUrl(current)
        showApiLine = visible
        apiLineText = if (visible) {
            apiLines.firstOrNull { current == HistoryHelper.getApiLineUrl(it) }
                ?.let { HistoryHelper.getApiLineName(it) } ?: ""
        } else ""
    }

    private fun refreshDanmuApiText() {
        danmuApiText = when {
            DanmakuApi.isUseDefault() -> "默认"
            Hawk.get(HawkConfig.DANMU_API, "").isNotEmpty() -> "自定义"
            ApiConfig.get().danmaku.isNullOrEmpty() -> "默认"
            else -> "接口"
        }
    }

    private fun showApiDialog(savedState: Bundle? = null): ApiDialog {
        apiDialog?.let { return it }
        val dialog = ApiDialog(this)
        apiDialog = dialog
        dialog.setOnListener(object : ApiDialog.OnListener {
            override fun onchange(api: String) {
                val oldApi = Hawk.get(HawkConfig.API_URL, "")
                Hawk.put(HawkConfig.API_URL, api)
                if (!HistoryHelper.isApiLineHistory(api)) HistoryHelper.clearApiLineList()
                apiUrlText = api
                refreshApiLineState()
                if (oldApi != api) restartAppAfterConfigChanged()
            }

            override fun onLocalConfig(live: Boolean) {
                openLocalConfig(live)
            }
        })
        dialog.setOnDismissListener {
            hideSysBar()
            if (apiDialog === dialog) apiDialog = null
        }
        dialog.show()
        savedState?.let(dialog::onRestoreInstanceState)
        return dialog
    }

    private fun openApiHistory() {
        val history = Hawk.get(HawkConfig.API_HISTORY, ArrayList<String>())
        if (history.isEmpty()) return
        val current = Hawk.get(HawkConfig.API_URL, "")
        val idx = history.indexOf(current).coerceAtLeast(0)
        val dialog = ApiHistoryDialog(this)
        dialog.setTip("历史配置列表")
        dialog.setAdapter(object : ApiHistoryDialogAdapter.SelectDialogInterface {
            override fun click(value: String) {
                val oldApi = Hawk.get(HawkConfig.API_URL, "")
                if (!HistoryHelper.isApiLineHistory(value)) HistoryHelper.clearApiLineList()
                Hawk.put(HawkConfig.API_URL, value)
                Hawk.put(HawkConfig.LIVE_API_URL, value)
                HistoryHelper.setLiveApiHistory(value)
                apiUrlText = value
                refreshApiLineState()
                dialog.dismiss()
                if (oldApi != value) restartAppAfterConfigChanged()
            }

            override fun del(value: String, data: ArrayList<String>) {
                Hawk.put(HawkConfig.API_HISTORY, data)
            }
        }, history, idx)
        dialog.show()
    }

    private fun openApiLine() {
        val apiLines = Hawk.get(HawkConfig.API_LINE_LIST, ArrayList<String>())
        if (apiLines.isEmpty()) {
            Toast.makeText(this, "线路列表为空", Toast.LENGTH_SHORT).show()
            return
        }
        val current = Hawk.get(HawkConfig.API_URL, "")
        val idx = apiLines.indexOfFirst { current == HistoryHelper.getApiLineUrl(it) }.coerceAtLeast(0)
        val dialog = SelectDialog<String>(this)
        dialog.setTip("线路选择")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<String> {
            override fun click(value: String, pos: Int) {
                val newApi = HistoryHelper.getApiLineUrl(value)
                val oldApi = Hawk.get(HawkConfig.API_URL, "")
                if (newApi.isEmpty()) return
                Hawk.put(HawkConfig.API_URL, newApi)
                Hawk.put(HawkConfig.LIVE_API_URL, newApi)
                HistoryHelper.setLiveApiHistory(newApi)
                apiUrlText = newApi
                refreshApiLineState()
                dialog.dismiss()
                if (oldApi != newApi) restartAppAfterConfigChanged()
            }

            override fun getDisplay(valItem: String): String = HistoryHelper.getApiLineName(valItem)
        }, SelectDialogAdapter.stringDiff, apiLines, idx)
        dialog.show()
    }

    private fun openHomeSourceDialog() {
        val sites = ApiConfig.get().getSwitchSourceBeanList()
        if (sites.isEmpty()) return
        val select = sites.indexOf(ApiConfig.get().getHomeSourceBean()).coerceAtLeast(0)
        val dialog = SelectDialog<SourceBean>(this)
        dialog.setTip("请选择首页数据源")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<SourceBean> {
            override fun click(value: SourceBean, pos: Int) {
                dialog.dismiss()
                ApiConfig.get().setSourceBean(value)
                homeSourceText = ApiConfig.get().getHomeSourceBean().name ?: ""
                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_HOME_SOURCE_CHANGE))
            }

            override fun getDisplay(valItem: SourceBean): String = valItem.name ?: ""
        }, null, sites, select)
        dialog.show()
    }

    private fun openDnsDialog() {
        val dohUrl = Hawk.get(HawkConfig.DOH_URL, 0)
        val dialog = SelectDialog<String>(this)
        dialog.setTip("请选择安全DNS")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<String> {
            override fun click(value: String, pos: Int) {
                dnsText = OkGoHelper.dnsHttpsList.getOrNull(pos) ?: ""
                Hawk.put(HawkConfig.DOH_URL, pos)
                OkGoHelper.reloadDns()
                IjkMediaPlayer.toggleDotPort(pos > 0)
                dialog.dismiss()
            }

            override fun getDisplay(valItem: String): String = valItem
        }, SelectDialogAdapter.stringDiff, OkGoHelper.dnsHttpsList, dohUrl)
        dialog.show()
    }

    private fun openIjkCodecDialog() {
        val ijkCodes = ApiConfig.get().getIjkCodes() ?: return
        if (ijkCodes.isEmpty()) return
        val ijkSel = Hawk.get(HawkConfig.IJK_CODEC, "硬解码")
        val defaultPos = ijkCodes.indexOfFirst { ijkSel == it.getName() }.coerceAtLeast(0)
        val dialog = SelectDialog<IJKCode>(this)
        dialog.setTip("请选择IJK解码")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<IJKCode> {
            override fun click(value: IJKCode, pos: Int) {
                value.selected(true)
                ijkCodecText = value.getName() ?: ""
                dialog.dismiss()
            }

            override fun getDisplay(valItem: IJKCode): String = valItem.getName() ?: ""
        }, null, ijkCodes, defaultPos)
        dialog.show()
    }

    private fun openScaleDialog() {
        val defaultPos = Hawk.get(HawkConfig.PLAY_SCALE, 0)
        val dialog = SelectDialog<Int>(this)
        dialog.setTip("请选择默认画面缩放")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<Int> {
            override fun click(value: Int, pos: Int) {
                Hawk.put(HawkConfig.PLAY_SCALE, value)
                scaleText = PlayerHelper.getScaleName(value)
                dialog.dismiss()
            }

            override fun getDisplay(valItem: Int): String = PlayerHelper.getScaleName(valItem)
        }, intDiff, arrayListOf(0, 1, 2, 3, 4, 5), defaultPos)
        dialog.show()
    }

    private fun openPlayerDialog() {
        val playerType = Hawk.get(HawkConfig.PLAY_TYPE, 2)
        val players = PlayerHelper.getExistPlayerTypes()
        val renders = players.indices.toList()
        val defaultPos = players.indexOf(playerType).coerceAtLeast(0)
        val dialog = SelectDialog<Int>(this)
        dialog.setTip("请选择默认播放器")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<Int> {
            override fun click(value: Int, pos: Int) {
                val thisPlayerType = players[pos]
                Hawk.put(HawkConfig.PLAY_TYPE, thisPlayerType)
                playerText = PlayerHelper.getPlayerName(thisPlayerType)
                PlayerHelper.init()
                dialog.dismiss()
            }

            override fun getDisplay(valItem: Int): String = PlayerHelper.getPlayerName(players[valItem])
        }, intDiff, renders, defaultPos)
        dialog.show()
    }

    private fun openRenderDialog() {
        val defaultPos = Hawk.get(HawkConfig.PLAY_RENDER, 0)
        val dialog = SelectDialog<Int>(this)
        dialog.setTip("请选择默认渲染方式")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<Int> {
            override fun click(value: Int, pos: Int) {
                Hawk.put(HawkConfig.PLAY_RENDER, value)
                renderText = PlayerHelper.getRenderName(value)
                PlayerHelper.init()
                dialog.dismiss()
            }

            override fun getDisplay(valItem: Int): String = PlayerHelper.getRenderName(valItem)
        }, intDiff, arrayListOf(0, 1), defaultPos)
        dialog.show()
    }

    private fun openHomeRecDialog() {
        val defaultPos = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        val dialog = SelectDialog<Int>(this)
        dialog.setTip("请选择首页列表数据")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<Int> {
            override fun click(value: Int, pos: Int) {
                Hawk.put(HawkConfig.HOME_REC, value)
                homeRecText = getHomeRecName(value)
                dialog.dismiss()
            }

            override fun getDisplay(valItem: Int): String = getHomeRecName(valItem)
        }, intDiff, arrayListOf(0, 1, 2), defaultPos)
        dialog.show()
    }

    private fun openHomeLayoutDialog() {
        val dialog = SelectDialog<String>(this)
        dialog.setTip("首页布局")
        val modes = Arrays.asList("单列列表", "多列海报")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<String> {
            override fun click(value: String, pos: Int) {
                Hawk.put(HawkConfig.HOME_REC_STYLE, pos == 1)
                homeLayoutText = value
                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_HOME_LAYOUT_CHANGED))
                dialog.dismiss()
            }

            override fun getDisplay(valItem: String): String = valItem
        }, SelectDialogAdapter.stringDiff, modes, if (Hawk.get(HawkConfig.HOME_REC_STYLE, true)) 1 else 0)
        dialog.show()
    }

    private fun openSearchViewDialog() {
        val defaultPos = Hawk.get(HawkConfig.SEARCH_VIEW, 0)
        val dialog = SelectDialog<Int>(this)
        dialog.setTip("请选择搜索视图")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<Int> {
            override fun click(value: Int, pos: Int) {
                Hawk.put(HawkConfig.SEARCH_VIEW, value)
                searchViewText = if (value == 0) "文字列表" else "缩略图"
                dialog.dismiss()
            }

            override fun getDisplay(valItem: Int): String = if (valItem == 0) "文字列表" else "缩略图"
        }, intDiff, arrayListOf(0, 1), defaultPos)
        dialog.show()
    }

    private fun openHistoryNumDialog() {
        val defaultPos = Hawk.get(HawkConfig.HISTORY_NUM, 0)
        val dialog = SelectDialog<Int>(this)
        dialog.setTip("保留历史记录数量")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<Int> {
            override fun click(value: Int, pos: Int) {
                Hawk.put(HawkConfig.HISTORY_NUM, value)
                historyNumText = HistoryHelper.getHistoryNumName(value)
                dialog.dismiss()
            }

            override fun getDisplay(valItem: Int): String = HistoryHelper.getHistoryNumName(valItem)
        }, intDiff, arrayListOf(0, 1, 2), defaultPos)
        dialog.show()
    }

    private fun openDanmuApiDialog() {
        val dialog = DanmuApiDialog(this)
        dialog.setOnListener { refreshDanmuApiText() }
        dialog.show()
    }

    private fun toggleDefaultLive() {
        val next = !Hawk.get(HawkConfig.DEFAULT_LOAD_LIVE, false)
        Hawk.put(HawkConfig.DEFAULT_LOAD_LIVE, next)
        nextEnterText = if (next) "直播" else "点播"
    }

    private fun toggleFastSearch() {
        val enable = !Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)
        Hawk.put(HawkConfig.FAST_SEARCH_MODE, enable)
        fastSearchText = if (enable) "开启" else "关闭"
    }

    private fun toggleM3u8Ad() {
        val next = !Hawk.get(HawkConfig.M3U8_PURIFY, false)
        Hawk.put(HawkConfig.M3U8_PURIFY, next)
        m3u8AdText = if (next) "开启" else "关闭"
    }

    private fun toggleDanmuOpen() {
        val open = !DanmuHelper.isOpen()
        DanmuHelper.setOpen(open)
        danmuOpenText = if (open) "开启" else "关闭"
        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, open))
    }

    private fun toggleAutoSwitchLine() {
        val next = !Hawk.get(HawkConfig.AUTO_SWITCH_LINE, true)
        Hawk.put(HawkConfig.AUTO_SWITCH_LINE, next)
        autoSwitchLineText = if (next) "开启" else "关闭"
    }

    private fun toggleParseWebView() {
        val useSystem = !Hawk.get(HawkConfig.PARSE_WEBVIEW, true)
        Hawk.put(HawkConfig.PARSE_WEBVIEW, useSystem)
        parseWebViewText = if (useSystem) "系统自带" else "XWalkView"
        if (!useSystem) {
            Toast.makeText(this, "注意: XWalkView只适用于部分低Android版本，Android5.0以上推荐使用系统自带", Toast.LENGTH_LONG).show()
            val dialog = XWalkInitDialog(this)
            dialog.setOnListener(object : XWalkInitDialog.OnListener {
                override fun onchange() {}
            })
            dialog.show()
        }
    }

    private fun toggleHistoryMerge() {
        val next = !Hawk.get(HawkConfig.HISTORY_MERGE, false)
        Hawk.put(HawkConfig.HISTORY_MERGE, next)
        historyMergeText = if (next) "开启" else "关闭"
    }

    private fun toggleShowPreview() {
        val next = !Hawk.get(HawkConfig.SHOW_PREVIEW, true)
        Hawk.put(HawkConfig.SHOW_PREVIEW, next)
        showPreviewText = if (next) "开启" else "关闭"
    }

    private fun toggleIjkCache() {
        val next = !Hawk.get(HawkConfig.IJK_CACHE_PLAY, false)
        Hawk.put(HawkConfig.IJK_CACHE_PLAY, next)
        ijkCacheText = if (next) "开启" else "关闭"
    }

    private fun toggleDebugOpen() {
        val next = !Hawk.get(HawkConfig.DEBUG_OPEN, false)
        Hawk.put(HawkConfig.DEBUG_OPEN, next)
        debugOpenText = if (next) "已打开" else "已关闭"
    }

    private fun changeRemoteWallpaper() {
        val wallpaper = ApiConfig.get().wallpaper
        if (!wallpaper.isNullOrEmpty()) {
            OkGo.get<File>(wallpaper).execute(object : FileCallback(filesDir.absolutePath, "wp") {
                override fun onSuccess(response: Response<File>) {
                    changeWallpaper(true)
                }
            })
        }
    }

    private fun resetWallpaper() {
        val wp = File(filesDir.absolutePath + "/wp")
        if (wp.exists()) wp.delete()
        changeWallpaper(true)
    }

    private fun clearCache() {
        val cacheDir = File(FileUtils.getCachePath())
        Thread {
            try {
                ApiConfig.get().clearSpiderCache()
                if (cacheDir.exists()) FileUtils.cleanDirectory(cacheDir)
                FileUtils.clearSpiderCacheFiles()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                runOnUiThread {
                    Toast.makeText(this, "缓存已清空,即将回到主页!", Toast.LENGTH_LONG).show()
                    mHandler.postDelayed({ restartApp() }, 2500)
                }
            }
        }.start()
    }

    private fun restartAppAfterConfigChanged() {
        Toast.makeText(this, "配置已切换,即将重新加载!", Toast.LENGTH_SHORT).show()
        try {
            SourceViewModel.clearRuntimeCache()
        } catch (e: Exception) {
            LOG.i("echo-clear-config-switch-cache-error:" + e.message)
        }
        mHandler.postDelayed({
            if (!isFinishing && !isDestroyed) onBackPressed()
        }, 2500)
    }

    private fun restartApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            System.exit(0)
        }
    }

    private fun openLocalConfig(live: Boolean) {
        selectLocalLive = live
        if (ScreenUtils.isTv(this)) {
            launchLocalFileBrowser(live)
            return
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, REQUEST_LOCAL_CONFIG)
        } catch (_: ActivityNotFoundException) {
            launchLocalFileBrowser(live)
        }
    }

    private fun launchLocalFileBrowser(live: Boolean) {
        val openDialog = apiDialog?.takeIf { it.isShowing }
        if (openDialog != null) {
            pendingApiState = openDialog.onSaveInstanceState()
            apiDialog = null
            openDialog.dismiss()
        }
        val localIntent = Intent(this, LocalFileScreen::class.java).apply {
            putExtra(LocalFileScreen.EXTRA_LIVE, live)
        }
        startActivityForResult(localIntent, REQUEST_LOCAL_CONFIG)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_LOCAL_CONFIG) return
        val savedState = pendingApiState
        pendingApiState = null
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) {
            savedState?.let(::showApiDialog)
            return
        }
        val api = localConfigToApi(uri)
        if (api.isEmpty()) {
            Toast.makeText(this, "读取本地配置失败", Toast.LENGTH_SHORT).show()
            savedState?.let(::showApiDialog)
            return
        }
        showApiDialog(savedState).setLocalApi(api, selectLocalLive)
    }

    private fun localConfigToApi(uri: Uri): String {
        val storageRoot = Environment.getExternalStorageDirectory().absolutePath
        val directPath = getPathFromUri(uri)
        if (!directPath.isNullOrEmpty() && directPath.startsWith(storageRoot)) {
            val directFile = File(directPath)
            if (directFile.exists() && directFile.canRead()) {
                return "clan://localhost/" + directPath.substring(storageRoot.length).replaceFirst("^/+".toRegex(), "")
            }
        }
        val path = copyUriToLocalConfig(uri)
        if (path.startsWith(storageRoot)) {
            return "clan://localhost/" + path.substring(storageRoot.length).replaceFirst("^/+".toRegex(), "")
        }
        return ""
    }

    private fun getPathFromUri(uri: Uri): String? {
        try {
            if ("file".equals(uri.scheme, ignoreCase = true)) return uri.path
            if (DocumentsContract.isDocumentUri(this, uri)) {
                val docId = DocumentsContract.getDocumentId(uri)
                if ("com.android.externalstorage.documents" == uri.authority) {
                    val split = docId.split(":")
                    if (split.size > 1 && "primary".equals(split[0], ignoreCase = true)) {
                        return Environment.getExternalStorageDirectory().absolutePath + "/" + split[1]
                    }
                }
                if ("com.android.providers.downloads.documents" == uri.authority && docId.startsWith("raw:")) {
                    return docId.substring(4)
                }
            }
        } catch (_: Throwable) {}
        return null
    }

    private fun copyUriToLocalConfig(uri: Uri): String {
        var input: InputStream? = null
        var output: FileOutputStream? = null
        return try {
            input = contentResolver.openInputStream(uri) ?: return ""
            val dir = getExternalFilesDir("config") ?: return ""
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, java.util.UUID.randomUUID().toString() + "-" + File(getDisplayName(uri)).name)
            output = FileOutputStream(file)
            val buffer = ByteArray(8192)
            var length: Int
            while (input.read(buffer).also { length = it } != -1) {
                output.write(buffer, 0, length)
            }
            file.absolutePath
        } catch (_: Throwable) {
            ""
        } finally {
            runCatching { output?.close() }
            runCatching { input?.close() }
        }
    }

    private fun getDisplayName(uri: Uri): String {
        var name = "local_config.json"
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, null, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    val displayName = cursor.getString(index)
                    if (!displayName.isNullOrEmpty()) name = displayName
                }
            }
        } catch (_: Throwable) {} finally {
            cursor?.close()
        }
        return name
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_0) {
            mHandler.removeCallbacks(mDevModeRun)
            devMode += "0"
            mHandler.postDelayed(mDevModeRun, 800)
            if (devMode.length >= 4) {
                devMode = ""
                callback?.onChange()
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onBackPressed() {
        if (currentApi == Hawk.get(HawkConfig.API_URL, "")) {
            if (homeRec != Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)) {
                jumpActivity(HomeScreen::class.java, createBundle())
            } else if (currentLiveApi != Hawk.get(HawkConfig.LIVE_API_URL, "")) {
                jumpActivity(HomeScreen::class.java, createBundle())
            }
        } else {
            AppManager.getInstance().finishActivity(HomeScreen::class.java)
            jumpActivity(HomeScreen::class.java)
            finish()
            return
        }
        super.onBackPressed()
    }

    override fun onDestroy() {
        apiDialog?.dismiss()
        EventBus.getDefault().unregister(this)
        callback = null
        super.onDestroy()
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onCloudDataChanged(event: RefreshEvent) {
        if (event.type != RefreshEvent.TYPE_CLOUD_DATA_CHANGED) return
        val keys = event.obj as? Set<*> ?: return
        if ("config:${HawkConfig.API_URL}" in keys) currentApi = Hawk.get(HawkConfig.API_URL, "")
        if ("config:${HawkConfig.LIVE_API_URL}" in keys) currentLiveApi = Hawk.get(HawkConfig.LIVE_API_URL, "")
        if ("config:${HawkConfig.HOME_REC}" in keys) homeRec = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        refreshAllState()
    }

    private fun createBundle(): Bundle = Bundle().apply { putBoolean("useCache", true) }

    private fun getHomeRecName(type: Int): String = when (type) {
        1 -> "站点推荐"
        2 -> "观看历史"
        else -> "豆瓣热播"
    }

    private val intDiff: Any? = null
}
