package com.github.tvbox.osc.ui.activity

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Base64
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.Epginfo
import com.github.tvbox.osc.bean.LiveChannelGroup
import com.github.tvbox.osc.bean.LiveChannelItem
import com.github.tvbox.osc.bean.LivePlayerManager
import com.github.tvbox.osc.bean.LiveSettingGroup
import com.github.tvbox.osc.bean.LiveSettingItem
import com.github.tvbox.osc.player.controller.LiveController
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.dialog.LivePasswordDialog
import com.github.tvbox.osc.util.DefaultConfig
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.LOG
import com.github.tvbox.osc.util.OkGoHelper
import com.github.tvbox.osc.util.PlayerHelper
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.live.TxtSubscribe
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.lzy.okgo.OkGo
import com.lzy.okgo.callback.AbsCallback
import com.lzy.okgo.model.Response
import com.orhanobut.hawk.Hawk
import org.json.JSONArray
import org.json.JSONObject
import xyz.doikki.videoplayer.exo.ExoMediaSourceHelper
import xyz.doikki.videoplayer.player.AbstractPlayer
import xyz.doikki.videoplayer.player.VideoView
import java.io.IOException
import java.net.URLEncoder
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.HashMap
import java.util.Hashtable
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.regex.Matcher
import java.util.regex.Pattern

class LiveScreen : ScreenController() {

    companion object {
        @JvmField
        var context: Context? = null

        @JvmField
        var currentChannelGroupIndex: Int = 0

        @JvmField
        var formatDate: SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        @JvmField
        var formatDate1: SimpleDateFormat = SimpleDateFormat("MM-dd", Locale.US)

        @JvmField
        var day: String = formatDate.format(Date())

        @JvmField
        var nowday: Date = Date()

        @JvmField
        var playUrl: String? = null

        @JvmStatic
        fun getTime(startTime: String?, endTime: String?): Long {
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val eTime = runCatching { df.parse(endTime ?: "")?.time ?: 0L }.getOrDefault(0L)
            val sTime = runCatching { df.parse(startTime ?: "")?.time ?: 0L }.getOrDefault(0L)
            return (eTime - sTime) / 1000
        }
    }

    private lateinit var videoView: VideoView<AbstractPlayer>
    private val mHandler = Handler(Looper.getMainLooper())
    private val livePlayerManager = LivePlayerManager()
    private val channelGroupPasswordConfirmed = ArrayList<Int>()
    private val hsEpg = Hashtable<String, ArrayList<Epginfo>>()

    private var liveChannelGroupList: MutableList<LiveChannelGroup> = ArrayList()
    private var liveSettingGroupList: MutableList<LiveSettingGroup> = ArrayList()
    private var currentLiveChannelIndex = -1
    private var currentLiveChangeSourceTimes = 0
    private var allowLiveSwitchPlayer = true
    private var currentLiveChannelItem: LiveChannelItem? = null
    private var pendingLiveRefreshChannelName: String? = null
    private var pendingLiveRefreshSourceIndex = -1
    private var refreshingLiveChannelList = false
    private var loadingLiveConfigOnEnter = false
    private var liveConfigRequestId = 0
    private var resolutionInfoRetryCount = 0
    private var resolutionInfoPending = false
    private var isSHIYI = false
    private var catchup: JsonObject? = null
    private var epgAddress = ""
    private val DEFAULT_EPG_ADDRESS = "http://epg.51zmt.top:8000/api/diyp/?ch={name}&date={date}"
    private val CATCHUP_TOKEN_PATTERN = Pattern.compile("(\\\$?\\{[^}]*\\})")
    private val CATCHUP_TAG_PATTERN = Pattern.compile("\\{([^}]*)\\}")
    private val postTimeout = 8000L

    // Compose states
    private var liveLoading by mutableStateOf(true)
    private var liveEmpty by mutableStateOf(false)
    private var channelListVisible by mutableStateOf(false)
    private var settingDrawerVisible by mutableStateOf(false)
    private var bottomBannerVisible by mutableStateOf(false)
    private var epgListExpanded by mutableStateOf(false)

    private var topTimeText by mutableStateOf("")
    private var topNetSpeedText by mutableStateOf("")
    private var topResolutionText by mutableStateOf("")
    private var channelNumInput by mutableStateOf("")

    private var bannerChannelNum by mutableStateOf("")
    private var bannerChannelName by mutableStateOf("")
    private var bannerSourceName by mutableStateOf("")
    private var bannerCurrentEpg by mutableStateOf("当前节目：暂无节目单")
    private var bannerNextEpg by mutableStateOf("下一节目：暂无节目单")

    private val uiGroups = mutableStateListOf<LiveChannelGroup>()
    private val uiChannels = mutableStateListOf<LiveChannelItem>()
    private val uiEpgList = mutableStateListOf<Epginfo>()
    private val uiSettingGroups = mutableStateListOf<LiveSettingGroup>()
    private val uiSettingItems = mutableStateListOf<LiveSettingItem>()

    private var selectedGroupIdx by mutableIntStateOf(0)
    private var playingGroupIdx by mutableIntStateOf(-1)
    private var playingChannelIdx by mutableIntStateOf(-1)
    private var selectedSettingGroupIdx by mutableIntStateOf(0)
    private var settingRefreshTick by mutableIntStateOf(0)

    private val hideChannelListRun = Runnable {
        channelListVisible = false
        epgListExpanded = false
    }
    private val hideSettingDrawerRun = Runnable { settingDrawerVisible = false }
    private val hideBannerRun = Runnable { bottomBannerVisible = false }
    private val hideResolutionRun = Runnable { topResolutionText = "" }
    private val numericSwitchRun = Runnable {
        val num = channelNumInput.toIntOrNull()
        channelNumInput = ""
        if (num != null && num > 0) jumpToChannelNumber(num)
    }

    private val updateTimeRun = object : Runnable {
        override fun run() {
            if (Hawk.get(HawkConfig.LIVE_SHOW_TIME, false)) {
                topTimeText = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                mHandler.postDelayed(this, 1000)
            } else {
                topTimeText = ""
            }
        }
    }

    private val updateNetSpeedRun = object : Runnable {
        override fun run() {
            if (Hawk.get(HawkConfig.LIVE_SHOW_NET_SPEED, false)) {
                topNetSpeedText = PlayerHelper.getDisplaySpeed(videoView.getTcpSpeed(), true)
                mHandler.postDelayed(this, 1000)
            } else {
                topNetSpeedText = ""
            }
        }
    }

    private val updateResolutionRun = object : Runnable {
        override fun run() {
            if (!resolutionInfoPending) return
            val sizes = videoView.getVideoSize()
            if (sizes.size >= 2 && sizes[0] > 0 && sizes[1] > 0) {
                resolutionInfoPending = false
                topResolutionText = "${sizes[0]}x${sizes[1]}"
                mHandler.removeCallbacks(hideResolutionRun)
                if (!Hawk.get(HawkConfig.LIVE_SHOW_RESOLUTION, false)) {
                    mHandler.postDelayed(hideResolutionRun, 3000)
                }
            } else if (++resolutionInfoRetryCount <= 10) {
                mHandler.postDelayed(this, 300)
            } else {
                resolutionInfoPending = false
            }
        }
    }

    private val connectTimeoutChangeSourceRun = Runnable {
        if (switchLivePlayerAndReplay()) return@Runnable
        currentLiveChangeSourceTimes++
        val curItem = currentLiveChannelItem
        if (curItem != null && curItem.getSourceNum() == currentLiveChangeSourceTimes) {
            currentLiveChangeSourceTimes = 0
            val next = getNextChannel(if (Hawk.get(HawkConfig.LIVE_CHANNEL_REVERSE, false)) -1 else 1)
            playChannel(next[0], next[1], false)
        } else {
            playNextSource()
        }
    }

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): @Composable () -> Unit = {
        LiveScreenCompose()
    }

    override fun init() {
        context = this
        videoView = VideoView<AbstractPlayer>(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        initVideoView()
        initLiveSettingGroupList()
        withVodConfig { initLiveChannelList() }
    }

    private fun initVideoView() {
        val controller = LiveController(this)
        controller.setListener(object : LiveController.LiveControlListener {
            override fun singleTap(): Boolean {
                toggleChannelList()
                return true
            }

            override fun longPress() {
                showSettingDrawer()
            }

            override fun playStateChanged(playState: Int) {
                mHandler.removeCallbacks(connectTimeoutChangeSourceRun)
                when (playState) {
                    VideoView.STATE_PREPARED, VideoView.STATE_BUFFERED, VideoView.STATE_PLAYING -> {
                        if (resolutionInfoPending) {
                            resolutionInfoRetryCount = 0
                            mHandler.removeCallbacks(updateResolutionRun)
                            mHandler.post(updateResolutionRun)
                        }
                        currentLiveChangeSourceTimes = 0
                        allowLiveSwitchPlayer = true
                    }
                    VideoView.STATE_ERROR, VideoView.STATE_PLAYBACK_COMPLETED -> {
                        mHandler.postDelayed(connectTimeoutChangeSourceRun, 3500)
                    }
                    VideoView.STATE_PREPARING, VideoView.STATE_BUFFERING -> {
                        mHandler.postDelayed(
                            connectTimeoutChangeSourceRun,
                            (Hawk.get(HawkConfig.LIVE_CONNECT_TIMEOUT, 1) + 1) * 5000L
                        )
                    }
                }
            }

            override fun changeSource(direction: Int) {
                if (direction > 0) playNextSource() else playPreSource()
            }
        })
        controller.setCanChangePosition(false)
        controller.setEnableInNormal(true)
        controller.setGestureEnabled(true)
        controller.setDoubleTapTogglePlayEnabled(false)
        videoView.setVideoController(controller)
        videoView.setProgressManager(null)
    }

    private fun initLiveObj() {
        val liveGroups = Hawk.get(HawkConfig.LIVE_GROUP_LIST, JsonArray())
        val idx = ApiConfig.getLiveGroupIndex()
        if (liveGroups == null || idx < 0 || idx >= liveGroups.size()) return
        val livesObj = liveGroups.get(idx).asJsonObject
        epgAddress = DefaultConfig.safeJsonString(livesObj, "epg", "")
        if (livesObj.has("catchup") && livesObj.get("catchup").isJsonObject) {
            catchup = livesObj.getAsJsonObject("catchup")
        }
        val type = DefaultConfig.safeJsonString(livesObj, "type", "")
        if (type == "3") {
            var pyJar = ""
            if (livesObj.has("jar")) {
                pyJar = livesObj.get("jar").asString
            } else if (livesObj.has("api")) {
                pyJar = livesObj.get("api").asString
                val ext = if (livesObj.has("ext") && (livesObj.get("ext").isJsonObject || livesObj.get("ext").isJsonArray)) {
                    livesObj.get("ext").toString()
                } else {
                    DefaultConfig.safeJsonString(livesObj, "ext", "")
                }
                if (ext.isNotEmpty()) pyJar = "$pyJar?extend=$ext"
            }
            ApiConfig.get().setLiveJar(pyJar)
        }
    }

    private fun initLiveChannelList() {
        if (ApiConfig.get().shouldReloadLiveConfig()) {
            loadLiveConfigOnEnter()
            return
        }
        val list = ApiConfig.get().getChannelGroupList()
        if (list.isEmpty()) {
            loadLiveConfigOnEnter()
            return
        }
        initLiveObj()
        if (list.size == 1 && (list[0].getGroupName() ?: "").startsWith("http://127.0.0.1")) {
            loadProxyLives(list[0].getGroupName() ?: "")
        } else {
            applyLiveChannelGroups(list)
        }
    }

    private fun loadLiveConfigOnEnter() {
        if (loadingLiveConfigOnEnter) return
        loadingLiveConfigOnEnter = true
        liveLoading = true
        ApiConfig.get().loadLiveConfig(true, object : ApiConfig.LoadConfigCallback {
            override fun success() {
                mHandler.post {
                    loadingLiveConfigOnEnter = false
                    initLiveChannelList()
                    initLiveSettingGroupList()
                }
            }

            override fun error(msg: String) {
                mHandler.post {
                    loadingLiveConfigOnEnter = false
                    setEmptyLiveChannelList()
                }
            }

            override fun notice(msg: String) {
                mHandler.post { Toast.makeText(this@LiveScreen, msg, Toast.LENGTH_SHORT).show() }
            }
        })
    }

    fun loadProxyLives(url: String) {
        var proxyUrl = url
        try {
            val extParam = Uri.parse(proxyUrl).getQueryParameter("ext")
            if (extParam != null) {
                proxyUrl = String(Base64.decode(extParam, Base64.DEFAULT or Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
            }
        } catch (_: Throwable) {
            if (!proxyUrl.startsWith("http://127.0.0.1")) {
                setEmptyLiveChannelList()
                return
            }
        }
        val lower = proxyUrl.trim().lowercase(Locale.US)
        if (!(lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("rtsp://") ||
                lower.startsWith("rtmp://") || lower.startsWith("rtp://"))
        ) {
            setEmptyLiveChannelList()
            return
        }
        if (!refreshingLiveChannelList) liveLoading = true
        if (proxyUrl.contains(".py") || proxyUrl.contains(".js")) {
            val finalUrl = proxyUrl
            Executors.newSingleThreadExecutor().execute {
                val executor = Executors.newSingleThreadExecutor()
                val future: Future<String> = executor.submit(Callable {
                    ApiConfig.get().getLiveCSP(finalUrl).liveContent(finalUrl)
                })
                var sortJson: String? = null
                try {
                    sortJson = future.get(ApiConfig.get().getLiveConnectTimeoutSeconds().toLong(), TimeUnit.SECONDS)
                } catch (_: Throwable) {
                    future.cancel(true)
                } finally {
                    if (sortJson.isNullOrEmpty()) {
                        mHandler.post { setEmptyLiveChannelList() }
                    } else {
                        val livesArray = TxtSubscribe.parseToJsonArray(sortJson)
                        ApiConfig.get().loadLives(livesArray)
                        val list = ApiConfig.get().getChannelGroupList()
                        if (list.isEmpty()) {
                            mHandler.post { setEmptyLiveChannelList() }
                        } else {
                            mHandler.post { applyLiveChannelGroups(ArrayList(list)) }
                        }
                    }
                    runCatching { executor.shutdown() }
                }
            }
        } else {
            OkGo.get<String>(proxyUrl).execute(object : AbsCallback<String>() {
                override fun convertResponse(response: okhttp3.Response): String = response.body()?.string() ?: ""

                override fun onSuccess(response: Response<String>) {
                    val livesArray = TxtSubscribe.parseToJsonArray(response.body())
                    ApiConfig.get().loadLives(livesArray)
                    val list = ApiConfig.get().getChannelGroupList()
                    if (list.isEmpty()) setEmptyLiveChannelList() else applyLiveChannelGroups(ArrayList(list))
                }

                override fun onError(response: Response<String>) {
                    setEmptyLiveChannelList()
                }
            })
        }
    }

    private fun applyLiveChannelGroups(groups: List<LiveChannelGroup>) {
        liveChannelGroupList.clear()
        liveChannelGroupList.addAll(groups)
        uiGroups.clear()
        uiGroups.addAll(groups)
        liveLoading = false
        liveEmpty = groups.isEmpty()
        initLiveState()
    }

    private fun setEmptyLiveChannelList(releasePlayer: Boolean = true) {
        if (releasePlayer) videoView.release()
        liveChannelGroupList.clear()
        uiGroups.clear()
        uiChannels.clear()
        currentLiveChannelItem = null
        currentLiveChannelIndex = -1
        playingGroupIdx = -1
        playingChannelIdx = -1
        liveLoading = false
        liveEmpty = true
    }

    private fun initLiveState() {
        refreshingLiveChannelList = false
        val lastChannelName = pendingLiveRefreshChannelName ?: Hawk.get(HawkConfig.LIVE_CHANNEL, "")
        val sourceIndex = pendingLiveRefreshSourceIndex
        pendingLiveRefreshChannelName = null
        pendingLiveRefreshSourceIndex = -1

        var lastGroupIdx = -1
        var lastChanIdx = -1
        var lastItem: LiveChannelItem? = null
        for (group in liveChannelGroupList) {
            val channels = group.getLiveChannels() ?: continue
            for (item in channels) {
                if (item.getChannelName() == lastChannelName) {
                    lastGroupIdx = group.getGroupIndex()
                    lastChanIdx = item.getChannelIndex()
                    lastItem = item
                    break
                }
            }
            if (lastGroupIdx != -1) break
        }
        if (lastGroupIdx == -1) {
            val cctv1 = getFirstChannelByName("CCTV1")
            if (cctv1 != null) {
                lastGroupIdx = cctv1[0]
                lastChanIdx = cctv1[1]
            } else {
                lastGroupIdx = getFirstNoPasswordChannelGroup().coerceAtLeast(0)
                lastChanIdx = 0
            }
        }
        if (lastItem != null && sourceIndex >= 0 && lastItem.getSourceNum() > 0) {
            lastItem.setSourceIndex(Math.min(sourceIndex, lastItem.getSourceNum() - 1))
        }

        livePlayerManager.init(videoView)
        showTime()
        showNetSpeed()
        channelListVisible = false
        settingDrawerVisible = false
        currentLiveChannelIndex = -1
        selectGroupAndPlay(lastGroupIdx, lastChanIdx)
    }

    private fun selectGroup(groupIndex: Int) {
        if (groupIndex !in liveChannelGroupList.indices) return
        if (isNeedInputPassword(groupIndex)) {
            showPasswordDialog(groupIndex, -1)
            return
        }
        selectedGroupIdx = groupIndex
        uiChannels.clear()
        uiChannels.addAll(getLiveChannels(groupIndex))
        resetChannelListHideTimer()
    }

    private fun selectGroupAndPlay(groupIndex: Int, channelIndex: Int) {
        if (groupIndex !in liveChannelGroupList.indices) return
        if (isNeedInputPassword(groupIndex)) {
            showPasswordDialog(groupIndex, channelIndex)
            return
        }
        selectedGroupIdx = groupIndex
        uiChannels.clear()
        uiChannels.addAll(getLiveChannels(groupIndex))
        if (channelIndex >= 0) {
            playChannel(groupIndex, channelIndex, false)
        }
    }

    private fun showPasswordDialog(groupIndex: Int, liveChannelIndex: Int) {
        val group = liveChannelGroupList.getOrNull(groupIndex) ?: return
        val dialog = LivePasswordDialog(this)
        dialog.setOnListener(object : LivePasswordDialog.OnListener {
            override fun onChange(password: String) {
                if (password == group.getGroupPassword()) {
                    channelGroupPasswordConfirmed.add(groupIndex)
                    selectedGroupIdx = groupIndex
                    uiChannels.clear()
                    uiChannels.addAll(getLiveChannels(groupIndex))
                    if (liveChannelIndex >= 0) playChannel(groupIndex, liveChannelIndex, false)
                } else {
                    Toast.makeText(this@LiveScreen, "密码错误", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onCancel() {}
        })
        dialog.show()
    }

    private fun isNeedInputPassword(groupIndex: Int): Boolean {
        val group = liveChannelGroupList.getOrNull(groupIndex) ?: return false
        return !group.getGroupPassword().isNullOrEmpty() && !channelGroupPasswordConfirmed.contains(groupIndex)
    }

    private fun getLiveChannels(groupIndex: Int): ArrayList<LiveChannelItem> =
        liveChannelGroupList.getOrNull(groupIndex)?.getLiveChannels() ?: ArrayList()

    private fun getFirstChannelByName(keyword: String): Array<Int>? {
        for (group in liveChannelGroupList) {
            val channels = group.getLiveChannels() ?: continue
            for (ch in channels) {
                if ((ch.getChannelName() ?: "").contains(keyword, ignoreCase = true)) {
                    return arrayOf(group.getGroupIndex(), ch.getChannelIndex())
                }
            }
        }
        return null
    }

    private fun getFirstNoPasswordChannelGroup(): Int {
        for (group in liveChannelGroupList) {
            if (group.getGroupPassword().isNullOrEmpty() && !group.getLiveChannels().isNullOrEmpty()) {
                return group.getGroupIndex()
            }
        }
        return 0
    }

    private fun getNextChannel(direction: Int): Array<Int> {
        val crossGroup = Hawk.get(HawkConfig.LIVE_CROSS_GROUP, false)
        val groupChannels = getLiveChannels(currentChannelGroupIndex)
        if (groupChannels.isEmpty()) return arrayOf(0, 0)
        var nextGroup = currentChannelGroupIndex
        var nextChannel = currentLiveChannelIndex + direction
        if (nextChannel >= groupChannels.size) {
            if (crossGroup && liveChannelGroupList.size > 1) {
                nextGroup = (currentChannelGroupIndex + 1) % liveChannelGroupList.size
                nextChannel = 0
            } else {
                nextChannel = 0
            }
        } else if (nextChannel < 0) {
            if (crossGroup && liveChannelGroupList.size > 1) {
                nextGroup = (currentChannelGroupIndex - 1 + liveChannelGroupList.size) % liveChannelGroupList.size
                nextChannel = (getLiveChannels(nextGroup).size - 1).coerceAtLeast(0)
            } else {
                nextChannel = groupChannels.size - 1
            }
        }
        return arrayOf(nextGroup, nextChannel)
    }

    private fun jumpToChannelNumber(number: Int) {
        for (group in liveChannelGroupList) {
            val channels = group.getLiveChannels() ?: continue
            for (ch in channels) {
                if (ch.getChannelNum() == number) {
                    selectGroupAndPlay(group.getGroupIndex(), ch.getChannelIndex())
                    return
                }
            }
        }
        Toast.makeText(this, "未找到频道 $number", Toast.LENGTH_SHORT).show()
    }

    private fun liveChannelHeader(): HashMap<String, String>? {
        val currentItem = currentLiveChannelItem
        val header = HashMap<String, String>()
        Hawk.get<HashMap<String, String>?>(HawkConfig.LIVE_WEB_HEADER, null)?.let { header.putAll(it) }
        currentItem?.getHeaders()?.let { header.putAll(it) }
        val chFormat = currentItem?.getChannelFormat()
        if (!chFormat.isNullOrEmpty()) header[ExoMediaSourceHelper.HEADER_FORMAT] = chFormat
        return if (header.isEmpty()) null else header
    }

    private fun playChannel(channelGroupIndex: Int, liveChannelIndex: Int, changeSource: Boolean): Boolean {
        val curItem = currentLiveChannelItem
        if ((channelGroupIndex == currentChannelGroupIndex && liveChannelIndex == currentLiveChannelIndex && !changeSource) ||
            (changeSource && curItem != null && curItem.getSourceNum() == 1)
        ) {
            return true
        }
        val groupChannels = getLiveChannels(channelGroupIndex)
        if (groupChannels.isEmpty() || liveChannelIndex !in groupChannels.indices) return false
        val previousLivePlayerType = livePlayerManager.getLivePlayerType()
        allowLiveSwitchPlayer = true
        if (!changeSource) {
            currentChannelGroupIndex = channelGroupIndex
            currentLiveChannelIndex = liveChannelIndex
            currentLiveChannelItem = groupChannels[liveChannelIndex]
            playingGroupIdx = channelGroupIndex
            playingChannelIdx = liveChannelIndex
            Hawk.put(HawkConfig.LIVE_CHANNEL, currentLiveChannelItem?.getChannelName())
        }
        isSHIYI = false
        val item = currentLiveChannelItem ?: return false
        bannerChannelNum = item.getChannelNum().toString()
        bannerChannelName = item.getChannelName() ?: ""
        bannerSourceName = if (item.getSourceNum() > 1) {
            "线路 ${item.getSourceIndex() + 1}/${item.getSourceNum()}"
        } else {
            item.getSourceName() ?: ""
        }
        showBottomBanner()

        val liveUrl = item.getUrl() ?: ""
        val reusePlayer = videoView.getCurrentPlayState() != VideoView.STATE_IDLE &&
            previousLivePlayerType == livePlayerManager.getLivePlayerType()
        if (reusePlayer) {
            videoView.setUrl(liveUrl, liveChannelHeader())
            videoView.replay(true)
        } else {
            videoView.release()
            videoView.setUrl(liveUrl, liveChannelHeader())
            videoView.start()
        }
        resolutionInfoPending = true
        resolutionInfoRetryCount = 0
        mHandler.removeCallbacks(updateResolutionRun)
        mHandler.postDelayed(updateResolutionRun, 300)
        loadEpgForCurrentChannel()
        return true
    }

    private fun showBottomBanner() {
        bottomBannerVisible = true
        mHandler.removeCallbacks(hideBannerRun)
        mHandler.postDelayed(hideBannerRun, 5000)
    }

    private fun switchLivePlayerAndReplay(): Boolean {
        if (!allowLiveSwitchPlayer || currentLiveChannelItem == null) return false
        mHandler.removeCallbacks(connectTimeoutChangeSourceRun)
        videoView.release()
        if (!livePlayerManager.switchLivePlayer(videoView)) {
            allowLiveSwitchPlayer = false
            return false
        }
        allowLiveSwitchPlayer = false
        val retryUrl = if (isSHIYI && !playUrl.isNullOrEmpty()) playUrl!! else currentLiveChannelItem?.getUrl() ?: ""
        videoView.setUrl(retryUrl, liveChannelHeader())
        videoView.start()
        return true
    }

    private fun playNext() {
        if (currentLiveChannelItem == null) return
        val dir = if (Hawk.get(HawkConfig.LIVE_CHANNEL_REVERSE, false)) -1 else 1
        val next = getNextChannel(dir)
        playChannel(next[0], next[1], false)
    }

    private fun playPrevious() {
        if (currentLiveChannelItem == null) return
        val dir = if (Hawk.get(HawkConfig.LIVE_CHANNEL_REVERSE, false)) 1 else -1
        val next = getNextChannel(dir)
        playChannel(next[0], next[1], false)
    }

    fun playPreSource() {
        val cur = currentLiveChannelItem ?: return
        cur.preSource()
        playChannel(currentChannelGroupIndex, currentLiveChannelIndex, true)
    }

    fun playNextSource() {
        val cur = currentLiveChannelItem ?: return
        cur.nextSource()
        playChannel(currentChannelGroupIndex, currentLiveChannelIndex, true)
    }

    // EPG loading
    private fun loadEpgForCurrentChannel() {
        val ch = currentLiveChannelItem ?: return
        val chName = ch.getChannelName() ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val cacheKey = "${chName}_$today"
        hsEpg[cacheKey]?.let { cached ->
            applyEpgList(cached)
            return
        }
        val addr = epgAddress.ifEmpty { Hawk.get(HawkConfig.EPG_URL, "").ifEmpty { DEFAULT_EPG_ADDRESS } }
        val url = addr.replace("{name}", runCatching { URLEncoder.encode(chName, "UTF-8") }.getOrDefault(chName))
            .replace("{date}", today)
        val req = okhttp3.Request.Builder().url(url).build()
        OkGoHelper.getDefaultClient()?.newCall(req)?.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                mHandler.post {
                    if (currentLiveChannelItem?.getChannelName() == chName) {
                        bannerCurrentEpg = "当前节目：暂无节目单"
                        bannerNextEpg = "下一节目：暂无节目单"
                        uiEpgList.clear()
                    }
                }
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val body = runCatching { response.body()?.string() ?: "" }.getOrDefault("")
                val parsed = parseJsonEpg(body, Date())
                if (parsed.isNotEmpty()) hsEpg[cacheKey] = parsed
                mHandler.post {
                    if (currentLiveChannelItem?.getChannelName() == chName) {
                        applyEpgList(parsed)
                    }
                }
            }
        })
    }

    private fun parseJsonEpg(response: String, date: Date): ArrayList<Epginfo> {
        val list = ArrayList<Epginfo>()
        try {
            val obj = JSONObject(response)
            val arr: JSONArray = obj.optJSONArray("epg_data") ?: obj.optJSONArray("data") ?: return list
            val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val datePrefix = df.format(date)
            val fullDf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title", "").trim()
                val startStr = item.optString("start", "").trim()
                val endStr = item.optString("end", "").trim()
                if (title.isEmpty() || startStr.isEmpty() || endStr.isEmpty()) continue
                val sDate = runCatching { fullDf.parse("$datePrefix $startStr") }.getOrNull() ?: continue
                val eDate = runCatching { fullDf.parse("$datePrefix $endStr") }.getOrNull() ?: continue
                list.add(Epginfo(date, title, date, startStr, endStr, i))
            }
        } catch (_: Throwable) {
        }
        return list
    }

    private fun applyEpgList(list: List<Epginfo>) {
        uiEpgList.clear()
        uiEpgList.addAll(list)
        if (list.isEmpty()) {
            bannerCurrentEpg = "当前节目：暂无节目单"
            bannerNextEpg = "下一节目：暂无节目单"
            return
        }
        val now = Date()
        val curIdx = list.indexOfFirst { it.startdateTime != null && it.enddateTime != null && !now.before(it.startdateTime) && !now.after(it.enddateTime) }
        if (curIdx >= 0) {
            val cur = list[curIdx]
            bannerCurrentEpg = "正在播放：${cur.start ?: ""} ${cur.title ?: ""}"
            val next = list.getOrNull(curIdx + 1)
            bannerNextEpg = if (next != null) "即将播放：${next.start ?: ""} ${next.title ?: ""}" else "下一节目：暂无"
        } else {
            bannerCurrentEpg = "当前节目：${list.first().title ?: "暂无"}"
            bannerNextEpg = "下一节目：${list.getOrNull(1)?.title ?: "暂无"}"
        }
    }

    // Settings drawer
    private fun initLiveSettingGroupList() {
        liveSettingGroupList = ApiConfig.get().getLiveSettingGroupList().toMutableList()
        if (liveSettingGroupList.size < 7) return
        liveSettingGroupList[3].getLiveSettingItems()?.getOrNull(Hawk.get(HawkConfig.LIVE_CONNECT_TIMEOUT, 1))?.setItemSelected(true)
        liveSettingGroupList[4].getLiveSettingItems()?.let { g4 ->
            g4.getOrNull(0)?.setItemSelected(Hawk.get(HawkConfig.LIVE_SHOW_TIME, false))
            g4.getOrNull(1)?.setItemSelected(Hawk.get(HawkConfig.LIVE_SHOW_NET_SPEED, false))
            g4.getOrNull(2)?.setItemSelected(Hawk.get(HawkConfig.LIVE_CHANNEL_REVERSE, false))
            g4.getOrNull(3)?.setItemSelected(Hawk.get(HawkConfig.LIVE_CROSS_GROUP, false))
        }
        val liveGroupIdx = ApiConfig.getLiveGroupIndex()
        liveSettingGroupList[5].getLiveSettingItems()?.getOrNull(liveGroupIdx)?.setItemSelected(true)
    }

    private fun loadCurrentSourceList() {
        if (liveSettingGroupList.isEmpty()) return
        val items = ArrayList<LiveSettingItem>()
        currentLiveChannelItem?.getChannelSourceNames()?.forEachIndexed { idx, name ->
            items.add(LiveSettingItem().apply {
                setItemIndex(idx)
                setItemName(name)
                setItemSelected(idx == currentLiveChannelItem?.getSourceIndex())
            })
        }
        liveSettingGroupList[0].setLiveSettingItems(items)
    }

    private fun showSettingDrawer() {
        channelListVisible = false
        if (liveSettingGroupList.isEmpty()) initLiveSettingGroupList()
        ApiConfig.get().refreshLiveApiHistoryItems()
        loadCurrentSourceList()
        val hasChannel = currentLiveChannelItem != null
        val visible = liveSettingGroupList.filter { hasChannel || it.getGroupIndex() !in 0..2 }
        if (visible.isEmpty()) {
            Toast.makeText(this, "请先配置直播源", Toast.LENGTH_SHORT).show()
            return
        }
        uiSettingGroups.clear()
        uiSettingGroups.addAll(visible)
        val defaultIdx = 0
        selectSettingGroup(defaultIdx)
        settingDrawerVisible = true
        resetSettingDrawerHideTimer()
    }

    private fun selectSettingGroup(visibleIndex: Int) {
        val group = uiSettingGroups.getOrNull(visibleIndex) ?: return
        selectedSettingGroupIdx = visibleIndex
        uiSettingItems.clear()
        uiSettingItems.addAll(group.getLiveSettingItems() ?: emptyList())
        resetSettingDrawerHideTimer()
    }

    private fun clickSettingItem(position: Int) {
        val group = uiSettingGroups.getOrNull(selectedSettingGroupIdx) ?: return
        val groupIdx = group.getGroupIndex()
        val items = group.getLiveSettingItems() ?: return
        if (position !in items.indices) return

        when (groupIdx) {
            0 -> { // 线路切换
                val cur = currentLiveChannelItem ?: return
                if (position >= cur.getSourceNum()) return
                items.forEachIndexed { i, it -> it.setItemSelected(i == position) }
                cur.setSourceIndex(position)
                playChannel(currentChannelGroupIndex, currentLiveChannelIndex, true)
            }
            1 -> { // 画面比例
                items.forEachIndexed { i, it -> it.setItemSelected(i == position) }
                livePlayerManager.changeLivePlayerScale(videoView, position)
            }
            2 -> { // 播放解码
                items.forEachIndexed { i, it -> it.setItemSelected(i == position) }
                videoView.release()
                livePlayerManager.changeLivePlayerType(videoView, position)
                videoView.setUrl(currentLiveChannelItem?.getUrl() ?: "", liveChannelHeader())
                videoView.start()
            }
            3 -> { // 超时换源
                items.forEachIndexed { i, it -> it.setItemSelected(i == position) }
                Hawk.put(HawkConfig.LIVE_CONNECT_TIMEOUT, position)
            }
            4 -> { // 偏好设置
                val selected = when (position) {
                    0 -> (!Hawk.get(HawkConfig.LIVE_SHOW_TIME, false)).also { Hawk.put(HawkConfig.LIVE_SHOW_TIME, it); showTime() }
                    1 -> (!Hawk.get(HawkConfig.LIVE_SHOW_NET_SPEED, false)).also { Hawk.put(HawkConfig.LIVE_SHOW_NET_SPEED, it); showNetSpeed() }
                    2 -> (!Hawk.get(HawkConfig.LIVE_CHANNEL_REVERSE, false)).also { Hawk.put(HawkConfig.LIVE_CHANNEL_REVERSE, it) }
                    3 -> (!Hawk.get(HawkConfig.LIVE_CROSS_GROUP, false)).also { Hawk.put(HawkConfig.LIVE_CROSS_GROUP, it) }
                    else -> false
                }
                items[position].setItemSelected(selected)
            }
            5 -> { // 多源切换
                if (position == ApiConfig.getLiveGroupIndex()) return
                val curName = currentLiveChannelItem?.getChannelName() ?: Hawk.get(HawkConfig.LIVE_CHANNEL, "")
                val curSrc = currentLiveChannelItem?.getSourceIndex() ?: -1
                val liveGroups = Hawk.get(HawkConfig.LIVE_GROUP_LIST, JsonArray())
                if (liveGroups == null || position >= liveGroups.size()) return
                liveConfigRequestId++
                items.forEachIndexed { i, it -> it.setItemSelected(i == position) }
                ApiConfig.setLiveGroupIndex(position)
                ApiConfig.get().loadLiveApi(liveGroups.get(position).asJsonObject)
                if (ApiConfig.get().getChannelGroupList().isEmpty()) {
                    setEmptyLiveChannelList(true)
                    return
                }
                refreshLiveChannelListAndPlay(curName, curSrc)
            }
            6 -> { // 配置切换
                val history = Hawk.get(HawkConfig.LIVE_API_HISTORY, ArrayList<String>())
                val value = history.getOrNull(position) ?: return
                val oldApi = Hawk.get(HawkConfig.LIVE_API_URL, "")
                if (value == oldApi) return
                val curName = currentLiveChannelItem?.getChannelName() ?: Hawk.get(HawkConfig.LIVE_CHANNEL, "")
                val curSrc = currentLiveChannelItem?.getSourceIndex() ?: -1
                val reqId = ++liveConfigRequestId
                Hawk.put(HawkConfig.LIVE_API_URL, value)
                HistoryHelper.setLiveApiHistory(value)
                ApiConfig.get().refreshLiveApiHistoryItems()
                ApiConfig.get().loadLiveConfig(false, object : ApiConfig.LoadConfigCallback {
                    override fun success() {
                        mHandler.post {
                            if (reqId != liveConfigRequestId || isFinishing) return@post
                            refreshLiveChannelListAndPlay(curName, curSrc)
                        }
                    }

                    override fun error(msg: String) {
                        mHandler.post {
                            if (reqId != liveConfigRequestId || isFinishing) return@post
                            setEmptyLiveChannelList(true)
                            Toast.makeText(this@LiveScreen, msg, Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun notice(msg: String) {
                        mHandler.post { Toast.makeText(this@LiveScreen, msg, Toast.LENGTH_SHORT).show() }
                    }
                })
            }
        }
        settingRefreshTick++
        resetSettingDrawerHideTimer()
    }

    private fun refreshLiveChannelListAndPlay(channelName: String, sourceIndex: Int) {
        refreshingLiveChannelList = true
        pendingLiveRefreshChannelName = channelName
        pendingLiveRefreshSourceIndex = sourceIndex
        currentLiveChangeSourceTimes = 0
        allowLiveSwitchPlayer = true
        channelGroupPasswordConfirmed.clear()
        channelListVisible = false
        settingDrawerVisible = false
        initLiveChannelList()
        initLiveSettingGroupList()
    }

    private fun toggleChannelList() {
        if (channelListVisible) {
            channelListVisible = false
            epgListExpanded = false
        } else {
            settingDrawerVisible = false
            if (playingGroupIdx in liveChannelGroupList.indices) {
                selectedGroupIdx = playingGroupIdx
                uiChannels.clear()
                uiChannels.addAll(getLiveChannels(playingGroupIdx))
            }
            channelListVisible = true
            resetChannelListHideTimer()
        }
    }

    private fun resetChannelListHideTimer() {
        mHandler.removeCallbacks(hideChannelListRun)
        mHandler.postDelayed(hideChannelListRun, postTimeout)
    }

    private fun resetSettingDrawerHideTimer() {
        mHandler.removeCallbacks(hideSettingDrawerRun)
        mHandler.postDelayed(hideSettingDrawerRun, postTimeout)
    }

    fun showTime() {
        mHandler.removeCallbacks(updateTimeRun)
        if (Hawk.get(HawkConfig.LIVE_SHOW_TIME, false)) mHandler.post(updateTimeRun) else topTimeText = ""
    }

    private fun showNetSpeed() {
        mHandler.removeCallbacks(updateNetSpeedRun)
        if (Hawk.get(HawkConfig.LIVE_SHOW_NET_SPEED, false)) mHandler.post(updateNetSpeedRun) else topNetSpeedText = ""
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val keyCode = event.keyCode
            if (keyCode == KeyEvent.KEYCODE_MENU && event.repeatCount == 0) {
                if (settingDrawerVisible) settingDrawerVisible = false else showSettingDrawer()
                return true
            }
            if (!channelListVisible && !settingDrawerVisible) {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                        playPrevious(); return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        playNext(); return true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        playPreSource(); return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        playNextSource(); return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (event.repeatCount == 0) toggleChannelList()
                        return true
                    }
                    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                        val digit = keyCode - KeyEvent.KEYCODE_0
                        if (channelNumInput.length < 4) channelNumInput += digit.toString()
                        mHandler.removeCallbacks(numericSwitchRun)
                        mHandler.postDelayed(numericSwitchRun, 2000)
                        return true
                    }
                }
            } else {
                if (channelListVisible) resetChannelListHideTimer()
                if (settingDrawerVisible) resetSettingDrawerHideTimer()
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onBackPressed() {
        if (settingDrawerVisible) {
            settingDrawerVisible = false
            return
        }
        if (channelListVisible) {
            channelListVisible = false
            epgListExpanded = false
            return
        }
        super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        if (ApiConfig.get().shouldReloadLiveConfig() && !loadingLiveConfigOnEnter) {
            withVodConfig { initLiveChannelList() }
        }
        videoView.resume()
    }

    override fun onPause() {
        super.onPause()
        videoView.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        mHandler.removeCallbacksAndMessages(null)
        videoView.release()
    }

    @Composable
    private fun LiveScreenCompose() {
        val isTv = ScreenUtils.isTv(this)
        val channelListState = rememberLazyListState()
        val groupListState = rememberLazyListState()
        val firstChannelFocus = remember { FocusRequester() }
        val firstSettingFocus = remember { FocusRequester() }

        LaunchedEffect(channelListVisible) {
            if (channelListVisible) {
                if (selectedGroupIdx in uiGroups.indices) runCatching { groupListState.scrollToItem(selectedGroupIdx) }
                if (playingChannelIdx in uiChannels.indices) runCatching { channelListState.scrollToItem(playingChannelIdx) }
                if (isTv) runCatching { firstChannelFocus.requestFocus() }
            }
        }
        LaunchedEffect(settingDrawerVisible) {
            if (settingDrawerVisible && isTv) {
                runCatching { firstSettingFocus.requestFocus() }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Native video surface
            AndroidView(
                factory = {
                    (videoView.parent as? ViewGroup)?.removeView(videoView)
                    videoView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Loading / Empty state
            if (liveLoading) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = FBoxColors.BorderFocused)
                    Text("正在加载直播频道...", color = Color.White, fontSize = 15.sp)
                }
            } else if (liveEmpty) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(FBoxColors.Card)
                        .border(1.dp, FBoxColors.Border, RoundedCornerShape(14.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("暂无可用直播源", color = FBoxColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FBoxFocusableSurface(
                            onClick = { finish() },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "返回",
                                color = FBoxColors.TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                        FBoxFocusableSurface(
                            onClick = { showSettingDrawer() },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "打开直播设置",
                                color = FBoxColors.TextPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Mobile top-left back button when drawers are closed
            AnimatedVisibility(
                visible = !isTv && !channelListVisible && !settingDrawerVisible,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(14.dp)
            ) {
                FBoxFocusableSurface(
                    onClick = { onBackPressed() },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "← 返回",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Top-right status pill (time / speed / resolution)
            if (topTimeText.isNotEmpty() || topNetSpeedText.isNotEmpty() || topResolutionText.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (topResolutionText.isNotEmpty()) Text(topResolutionText, color = FBoxColors.Accent, fontSize = 12.sp)
                    if (topNetSpeedText.isNotEmpty()) Text(topNetSpeedText, color = Color.White, fontSize = 12.sp)
                    if (topTimeText.isNotEmpty()) Text(topTimeText, color = Color.White, fontSize = 12.sp)
                }
            }

            // Numeric channel input overlay
            AnimatedVisibility(
                visible = channelNumInput.isNotEmpty(),
                enter = fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.88f),
                exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 28.dp)
            ) {
                Text(
                    text = channelNumInput,
                    color = Color(0xFF02F8E1),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xBB000000))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }

            // Bottom EPG Info Banner (with high-contrast channel badge)
            AnimatedVisibility(
                visible = bottomBannerVisible && !channelListVisible && !settingDrawerVisible && bannerChannelName.isNotEmpty(),
                enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(180)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60D1118))))
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // High-contrast TV channel number badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(FBoxColors.SurfaceSelected)
                            .border(1.dp, FBoxColors.BorderFocused, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (bannerChannelNum.isNotEmpty()) "CH $bannerChannelNum" else "LIVE",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = bannerChannelName,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (bannerSourceName.isNotEmpty()) {
                                Text(
                                    text = bannerSourceName,
                                    color = FBoxColors.Accent,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x33AEC6FF))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(bannerCurrentEpg, color = FBoxColors.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bannerNextEpg, color = FBoxColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Mobile quick buttons when drawers are closed
            AnimatedVisibility(
                visible = !isTv && !channelListVisible && !settingDrawerVisible && !liveLoading,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FBoxFocusableSurface(onClick = { toggleChannelList() }, shape = RoundedCornerShape(8.dp)) {
                        Text("频道", color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                    FBoxFocusableSurface(onClick = { playNextSource() }, shape = RoundedCornerShape(8.dp)) {
                        Text("换源", color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                    FBoxFocusableSurface(onClick = { showSettingDrawer() }, shape = RoundedCornerShape(8.dp)) {
                        Text("设置", color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }

            // Left Channel List Drawer
            AnimatedVisibility(
                visible = channelListVisible,
                enter = slideInHorizontally(tween(240)) { -it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(tween(200)) { -it } + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(Color(0xE810141D))
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Column 1: Groups
                    LazyColumn(
                        state = groupListState,
                        modifier = Modifier
                            .width(if (isTv) 160.dp else 120.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(uiGroups, key = { idx, g -> "${g.getGroupName()}_$idx" }) { idx, group ->
                            val selected = idx == selectedGroupIdx
                            FBoxFocusableSurface(
                                onClick = { selectGroup(idx) },
                                selected = selected,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = group.getGroupName() ?: "",
                                    color = if (selected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    // Column 2: Channels
                    LazyColumn(
                        state = channelListState,
                        modifier = Modifier
                            .width(if (isTv) 230.dp else 180.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(uiChannels, key = { idx, ch -> "${ch.getChannelName()}_$idx" }) { idx, ch ->
                            val isPlaying = selectedGroupIdx == playingGroupIdx && idx == playingChannelIdx
                            FBoxFocusableSurface(
                                onClick = {
                                    playChannel(selectedGroupIdx, idx, false)
                                    resetChannelListHideTimer()
                                },
                                selected = isPlaying,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (idx == 0) Modifier.focusRequester(firstChannelFocus) else Modifier),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = ch.getChannelNum().toString(),
                                        color = FBoxColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = ch.getChannelName() ?: "",
                                        color = if (isPlaying) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Optional Column 3: Today's EPG
                    if (uiEpgList.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .width(if (isTv) 220.dp else 160.dp)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            itemsIndexed(uiEpgList, key = { idx, e -> "${e.start}_${e.title}_$idx" }) { _, epg ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(FBoxColors.Surface)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "${epg.start ?: ""} - ${epg.end ?: ""}",
                                        color = FBoxColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = epg.title ?: "",
                                        color = FBoxColors.TextPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Right Settings Drawer
            AnimatedVisibility(
                visible = settingDrawerVisible,
                enter = slideInHorizontally(tween(240)) { it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
            ) {
                val tick = settingRefreshTick
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(Color(0xE810141D))
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Column 1: Setting Groups
                    LazyColumn(
                        modifier = Modifier
                            .width(130.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(uiSettingGroups, key = { idx, g -> "${g.getGroupName()}_$idx" }) { idx, group ->
                            val selected = idx == selectedSettingGroupIdx
                            FBoxFocusableSurface(
                                onClick = { selectSettingGroup(idx) },
                                selected = selected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (idx == 0) Modifier.focusRequester(firstSettingFocus) else Modifier),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = group.getGroupName() ?: "",
                                    color = if (selected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    // Column 2: Setting Items
                    LazyColumn(
                        modifier = Modifier
                            .width(200.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(uiSettingItems, key = { idx, it -> "${it.getItemName()}_${idx}_$tick" }) { idx, item ->
                            val selected = item.isItemSelected()
                            FBoxFocusableSurface(
                                onClick = { clickSettingItem(idx) },
                                selected = selected,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = item.getItemName() ?: "",
                                    color = if (selected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
