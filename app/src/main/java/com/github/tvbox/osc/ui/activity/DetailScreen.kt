package com.github.tvbox.osc.ui.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.text.TextUtils
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.AbsXml
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxPosterImage
import com.github.tvbox.osc.ui.dialog.DescDialog
import com.github.tvbox.osc.ui.dialog.QuickSearchDialog
import com.github.tvbox.osc.ui.section.PlaybackSection
import com.github.tvbox.osc.util.DefaultConfig
import com.github.tvbox.osc.util.EpisodeOrder
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.LOG
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.SearchHelper
import com.github.tvbox.osc.util.SubtitleHelper
import com.github.tvbox.osc.viewmodel.SourceViewModel
import com.lzy.okgo.OkGo
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayList
import java.util.HashMap
import java.util.HashSet
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class DetailScreen : ScreenController() {

    companion object {
        private const val STATE_FULL_WINDOWS = "detail_full_windows"
        private const val DETAIL_FALLBACK_SEARCH_TAG = "detail_fallback_search"
        const val EXTRA_DETAIL_FALLBACK_CANDIDATES = "detailFallbackCandidates"
        private const val DETAIL_FALLBACK_MAX_SEARCH = 20
        private const val DETAIL_FALLBACK_SEARCH_TIMEOUT_MS = 8000L
        private const val DETAIL_FALLBACK_DETAIL_TIMEOUT_MS = 6000L
    }

    @JvmField
    var playback: PlaybackSection? = null
    private lateinit var playerContainer: FrameLayout
    private val mainHandler = Handler(Looper.getMainLooper())

    private var sourceViewModel: SourceViewModel? = null
    private var mVideo: Movie.Video? = null
    private var vodInfo: VodInfo? = null
    var vodId: String? = null
    var sourceKey: String = ""
    var firstsourceKey: String = ""
    private var fromCollect = false
    var seriesSelect = false
    private var isReverse = false
    private var preFlag = ""
    private var routeSwitchSeries: VodInfo.VodSeries? = null
    private var firstReverse = false
    private var mCheckSources: HashMap<String, String>? = null
    private var GroupCount = 30
    var showPreview: Boolean = Hawk.get(HawkConfig.SHOW_PREVIEW, true)

    var previewVodInfo: VodInfo? = null
    var fullWindows: Boolean by mutableStateOf(false)
    private var previewOrientation: Int = 0
    private var previewOrientationChanged: Boolean = false

    // Compose UI states
    private var detailLoading by mutableStateOf(true)
    private var detailEmpty by mutableStateOf(false)
    private var hasPlayList by mutableStateOf(false)
    private var titleText by mutableStateOf("")
    private var posterUrl by mutableStateOf("")
    private var siteText by mutableStateOf("")
    private var yearText by mutableStateOf("")
    private var areaText by mutableStateOf("")
    private var langText by mutableStateOf("")
    private var typeText by mutableStateOf("")
    private var actorText by mutableStateOf("")
    private var directorText by mutableStateOf("")
    private var desText by mutableStateOf("")
    private var playUrlText by mutableStateOf("")
    private var isCollected by mutableStateOf(false)
    private var reverseSortState by mutableStateOf(false)
    private var selectedFlagName by mutableStateOf("")
    private var selectedEpisodeIndex by mutableIntStateOf(0)
    private var selectedGroupIndex by mutableIntStateOf(0)
    private var qualityPosition by mutableIntStateOf(0)
    private var scrollToEpisodeTrigger by mutableIntStateOf(0)
    private val seriesFlags = mutableStateListOf<VodInfo.VodSeriesFlag>()
    private val seriesEpisodes = mutableStateListOf<VodInfo.VodSeries>()
    private val seriesGroupOptions = mutableStateListOf<String>()
    private val qualityOptions = mutableStateListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            fullWindows = savedInstanceState.getBoolean(STATE_FULL_WINDOWS, false)
        }
        super.onCreate(savedInstanceState)
    }

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): @Composable () -> Unit = {
        DetailScreenCompose()
    }

    override fun init() {
        playerContainer = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        EventBus.getDefault().register(this)
        if (showPreview) {
            ensurePlaybackSection()
        }
        initViewModel()
        detailLoading = true
        withVodConfig { initData() }
        if (fullWindows) {
            setFullPreview(true)
        }
    }

    private fun initCheckedSourcesForSearch() {
        mCheckSources = SearchHelper.getSourcesForSearch()
    }

    private var pauseRunnable: MutableList<Runnable>? = null

    private fun jumpToPlay() {
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        val list = sMap[vInfo.playFlag] ?: return
        if (list.isNotEmpty()) {
            preFlag = vInfo.playFlag ?: ""
            val safeIndex = Math.max(0, Math.min(vInfo.playIndex, list.size - 1))
            val series = list[safeIndex]
            playUrlText = series.url ?: ""
            val bundle = Bundle().apply {
                putString("sourceKey", sourceKey)
            }
            insertVod(firstsourceKey, vInfo)
            App.getInstance().vodInfo = vInfo
            if (showPreview) {
                ensurePlaybackSection()
                updatePreviewVodInfo()
                App.getInstance().vodInfo = previewVodInfo
                playback?.setData(bundle)
            } else {
                ensurePlaybackSection()
                playback?.setData(bundle)
                enterFullPreview()
            }
        }
    }

    private fun updatePreviewVodInfo() {
        val vInfo = vodInfo ?: return
        val pInfo = previewVodInfo ?: VodInfo().also { previewVodInfo = it }
        pInfo.id = vInfo.id
        pInfo.name = vInfo.name
        pInfo.pic = vInfo.pic
        pInfo.sourceKey = vInfo.sourceKey
        pInfo.playNote = vInfo.playNote
        pInfo.seriesFlags = vInfo.seriesFlags
        pInfo.seriesMap = vInfo.seriesMap
        pInfo.playerCfg = vInfo.playerCfg
        pInfo.playFlag = vInfo.playFlag
        pInfo.playIndex = vInfo.playIndex
        pInfo.reverseSort = vInfo.reverseSort
    }

    fun refreshList() {
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        val flagList = sMap[vInfo.playFlag] ?: return
        if (flagList.size <= vInfo.playIndex) {
            vInfo.playIndex = 0
        }
        var canSelect = true
        for (j in 0 until flagList.size) {
            if (flagList[j].selected) {
                canSelect = false
                break
            }
        }
        if (canSelect && vInfo.playIndex >= 0 && vInfo.playIndex < flagList.size) {
            flagList[vInfo.playIndex].selected = true
        }
        selectedFlagName = vInfo.playFlag ?: ""
        selectedEpisodeIndex = vInfo.playIndex.coerceAtLeast(0)
        seriesEpisodes.clear()
        seriesEpisodes.addAll(flagList)
        setSeriesGroupOptions()
        scrollToEpisodeTrigger++
    }

    private fun setSeriesGroupOptions() {
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        val list = sMap[vInfo.playFlag] ?: return
        val listSize = list.size
        seriesGroupOptions.clear()
        GroupCount = when {
            listSize > 400 -> 120
            listSize in 101..400 -> 60
            else -> 30
        }
        if (listSize > 1) {
            val remainedOptionSize = listSize % GroupCount
            val optionSize = listSize / GroupCount
            for (i in 0 until optionSize) {
                if (vInfo.reverseSort) {
                    seriesGroupOptions.add(
                        String.format(
                            Locale.getDefault(),
                            "%d - %d",
                            listSize - (i * GroupCount + 1) + 1,
                            listSize - (i * GroupCount + GroupCount) + 1
                        )
                    )
                } else {
                    seriesGroupOptions.add(
                        String.format(Locale.getDefault(), "%d - %d", i * GroupCount + 1, i * GroupCount + GroupCount)
                    )
                }
            }
            if (remainedOptionSize > 0) {
                if (vInfo.reverseSort) {
                    seriesGroupOptions.add(
                        String.format(
                            Locale.getDefault(),
                            "%d - %d",
                            listSize - (optionSize * GroupCount + 1) + 1,
                            listSize - (optionSize * GroupCount + remainedOptionSize) + 1
                        )
                    )
                } else {
                    seriesGroupOptions.add(
                        String.format(
                            Locale.getDefault(),
                            "%d - %d",
                            optionSize * GroupCount + 1,
                            optionSize * GroupCount + remainedOptionSize
                        )
                    )
                }
            }
            selectedGroupIndex = Math.max(0, Math.min(vInfo.playIndex / GroupCount, seriesGroupOptions.size - 1))
        }
    }

    private fun updateQualityOptions(result: JSONObject?) {
        val options = ArrayList<String>()
        try {
            val value = result?.opt("url")
            val urls = if (value is JSONArray) value else if (value is String) JSONArray(value) else null
            if (urls != null) {
                var i = 0
                while (i + 1 < urls.length()) {
                    options.add(urls.optString(i))
                    i += 2
                }
            }
        } catch (_: Throwable) {
        }
        if (qualityOptions.toList() == options) {
            qualityPosition = 0
            return
        }
        qualityOptions.clear()
        qualityOptions.addAll(options)
        qualityPosition = 0
    }

    private fun selectFlag(position: Int) {
        val newFlag = seriesFlags.getOrNull(position)?.name ?: return
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        if (vInfo.playFlag == newFlag) return

        val oldFlag = vInfo.playFlag
        val oldIndex = vInfo.playIndex
        var currentSeries = getPlayingSeries(previewVodInfo, previewVodInfo?.playFlag)
        val oldSeriesList = sMap[oldFlag]
        if (currentSeries == null && previewVodInfo == null && oldIndex >= 0 && !oldSeriesList.isNullOrEmpty()) {
            val safeOldIndex = Math.max(0, Math.min(oldIndex, oldSeriesList.size - 1))
            currentSeries = oldSeriesList[safeOldIndex]
        }
        if (currentSeries == null) currentSeries = routeSwitchSeries

        vInfo.seriesFlags?.forEach { flag ->
            flag.selected = flag.name == newFlag
        }
        if (oldSeriesList != null && oldIndex >= 0 && oldSeriesList.size > oldIndex) {
            oldSeriesList[oldIndex].selected = false
        }
        vInfo.playFlag = newFlag
        val newSeriesList = sMap[newFlag]
        if (!newSeriesList.isNullOrEmpty()) {
            vInfo.playIndex = findMatchingEpisodeIndex(currentSeries, newSeriesList)
            for (series in newSeriesList) series.selected = false
            if (vInfo.playIndex >= 0) {
                newSeriesList[vInfo.playIndex].selected = true
                routeSwitchSeries = newSeriesList[vInfo.playIndex]
            } else if (currentSeries != null) {
                routeSwitchSeries = currentSeries
            }
        }
        refreshList()
    }

    private fun selectEpisode(position: Int) {
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        val list = sMap[vInfo.playFlag] ?: return
        if (list.isEmpty() || position !in list.indices) return

        var reload = false
        for (item in list) item.selected = false
        if (vInfo.playIndex != position) {
            list[position].selected = true
            vInfo.playIndex = position
            routeSwitchSeries = list[position]
            reload = true
        }
        if (preFlag.isNotEmpty() && vInfo.playFlag != preFlag) {
            reload = true
        }
        val isCurrentPlaying = !showPreview || isCurrentPreviewPlaying(position)
        if (showPreview && !isCurrentPlaying) {
            reload = true
        }
        if (vInfo.playIndex in list.indices) {
            list[vInfo.playIndex].selected = true
        }
        selectedEpisodeIndex = vInfo.playIndex.coerceAtLeast(0)
        if (showPreview && !fullWindows && previewVodInfo != null &&
            TextUtils.equals(vInfo.playFlag, previewVodInfo?.playFlag) &&
            (playback?.player?.isPlaying() == true || isCurrentPlaying)
        ) {
            enterFullPreview()
        }
        if (!showPreview || reload) {
            jumpToPlay()
            firstReverse = false
        }
    }

    private fun toggleReverseSort() {
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        if (sMap.isEmpty()) return
        vInfo.reverseSort = !vInfo.reverseSort
        isReverse = !isReverse
        reverseSortState = isReverse
        vInfo.reverse()
        val list = sMap[vInfo.playFlag]
        if (vInfo.playIndex >= 0 && list != null) {
            vInfo.playIndex = (list.size - 1) - vInfo.playIndex
        }
        val preview = previewVodInfo
        if (preview != null && preview !== vInfo && preview.seriesMap === sMap) {
            val playingList = sMap[preview.playFlag]
            if (playingList != null && preview.playIndex in playingList.indices) {
                preview.playIndex = playingList.lastIndex - preview.playIndex
            }
            preview.reverseSort = vInfo.reverseSort
        }
        insertVod(firstsourceKey, vInfo)
        firstReverse = !firstReverse
        refreshList()
    }

    private fun toggleCollect() {
        val vInfo = vodInfo ?: return
        if (!isCollected) {
            RoomDataManger.insertVodCollect(sourceKey, vInfo)
            Toast.makeText(this@DetailScreen, "已加入收藏夹", Toast.LENGTH_SHORT).show()
            isCollected = true
        } else {
            RoomDataManger.deleteVodCollect(sourceKey, vInfo)
            Toast.makeText(this@DetailScreen, "已移除收藏夹", Toast.LENGTH_SHORT).show()
            isCollected = false
        }
    }

    private fun openQuickSearch() {
        startQuickSearch()
        val quickSearchDialog = QuickSearchDialog(this@DetailScreen)
        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH, quickSearchData))
        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH_WORD, quickSearchWord))
        quickSearchDialog.show()
        val pRunnable = pauseRunnable
        if (pRunnable != null && pRunnable.isNotEmpty()) {
            val pool = Executors.newFixedThreadPool(5)
            searchExecutorService = pool
            for (runnable in pRunnable) pool.execute(runnable)
            pRunnable.clear()
            pauseRunnable = null
        }
        quickSearchDialog.setOnDismissListener {
            try {
                searchExecutorService?.let {
                    pauseRunnable = it.shutdownNow()
                    searchExecutorService = null
                }
            } catch (th: Throwable) {
                th.printStackTrace()
            }
        }
    }

    private fun openDescDialog() {
        val dialog = DescDialog(this)
        val parts = listOfNotNull(
            titleText.takeIf { it.isNotEmpty() },
            siteText.takeIf { it.isNotEmpty() }?.let { "来源：$it" },
            yearText.takeIf { it.isNotEmpty() }?.let { "年份：$it" },
            areaText.takeIf { it.isNotEmpty() }?.let { "地区：$it" },
            langText.takeIf { it.isNotEmpty() }?.let { "语言：$it" },
            typeText.takeIf { it.isNotEmpty() }?.let { "类型：$it" },
            actorText.takeIf { it.isNotEmpty() }?.let { "演员：$it" },
            directorText.takeIf { it.isNotEmpty() }?.let { "导演：$it" },
            desText.takeIf { it.isNotEmpty() }?.let { "内容简介：$it" },
            playUrlText.takeIf { it.isNotEmpty() }?.let { "播放地址：$it" }
        )
        dialog.setDescribe(parts.joinToString("\n\n"))
        dialog.show()
    }

    private fun removeHtmlTag(info: String?): String {
        if (info.isNullOrEmpty()) return ""
        var text = info.replace(Regex("\\[a=cr:(?:\\{.*?\\}|\\[.*?\\])/](.*?)\\[/a]"), "$1")
        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString()
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(text).toString()
        }
        return text.replace(Regex("\\s"), "")
    }

    private fun initViewModel() {
        sourceViewModel = ViewModelProvider(this).get(SourceViewModel::class.java)
        sourceViewModel?.detailResult?.observe(this, Observer { absXml ->
            if (detailFallbackActive && !detailFallbackLoadingCandidate) return@Observer
            if (absXml != null && !TextUtils.isEmpty(absXml.sourceKey)
                && !TextUtils.equals(absXml.sourceKey, sourceKey)
                && !("push_fallback" == absXml.sourceKey && "push_agent" == sourceKey)
            ) {
                return@Observer
            }
            val videoList = absXml?.movie?.videoList
            if (absXml != null && videoList != null && videoList.isNotEmpty()) {
                val fallbackResult = detailFallbackLoadingCandidate
                if (detailFallbackLoadingCandidate) {
                    detailFallbackLoadingCandidate = false
                    mainHandler.removeCallbacks(detailFallbackDetailTimeout)
                }
                if (fallbackResult) {
                    val fallbackSource = ApiConfig.get().getSource(sourceKey)
                    val fallbackName = fallbackSource?.name ?: sourceKey
                    Toast.makeText(this@DetailScreen, "站点切换至$fallbackName", Toast.LENGTH_SHORT).show()
                }
                detailLoading = false
                detailEmpty = false
                if (!TextUtils.isEmpty(absXml.msg) && absXml.msg != "数据列表") {
                    resetDetailFallback()
                    Toast.makeText(this@DetailScreen, absXml.msg, Toast.LENGTH_SHORT).show()
                    detailEmpty = true
                    return@Observer
                }
                val video = videoList[0]
                mVideo = video
                video.id = vodId
                if (TextUtils.isEmpty(video.name)) video.name = vod_name
                if (TextUtils.isEmpty(video.name)) video.name = "TVBox"
                val vInfo = VodInfo()
                vodInfo = vInfo
                routeSwitchSeries = null
                if (video.pic.isNullOrEmpty() && vod_picture.isNotEmpty()) {
                    video.pic = vod_picture
                }
                vInfo.setVideo(video)
                vInfo.sourceKey = video.sourceKey
                sourceKey = video.sourceKey ?: ""

                titleText = video.name ?: ""
                posterUrl = DefaultConfig.checkReplaceProxy(video.pic ?: "") ?: ""
                val displaySource = ApiConfig.get().getSource(firstsourceKey) ?: ApiConfig.get().getSource(sourceKey)
                siteText = displaySource?.name ?: ""
                yearText = if (video.year == 0) "" else video.year.toString()
                areaText = video.area ?: ""
                langText = video.lang ?: ""
                typeText = if (firstsourceKey != sourceKey) {
                    val srcName = ApiConfig.get().getSource(sourceKey)?.name ?: ""
                    "[$srcName] 解析"
                } else {
                    video.type ?: ""
                }
                actorText = removeHtmlTag(video.actor)
                directorText = removeHtmlTag(video.director)
                desText = removeHtmlTag(video.des)

                val sMap = vInfo.seriesMap
                if (sMap != null && sMap.isNotEmpty()) {
                    hasPlayList = true
                    vInfo.restorePlayback(RoomDataManger.getVodInfo(sourceKey, vodId))
                    isReverse = vInfo.reverseSort
                    reverseSortState = isReverse

                    restoreDetailFallbackEpisode()
                    resetDetailFallback()
                    val playingSeriesList = sMap[vInfo.playFlag] ?: ArrayList()
                    vInfo.playIndex = Math.max(0, Math.min(vInfo.playIndex, playingSeriesList.size - 1))

                    val sFlags = vInfo.seriesFlags
                    seriesFlags.clear()
                    if (sFlags != null) {
                        for (flag in sFlags) {
                            flag.selected = flag.name == vInfo.playFlag
                        }
                        seriesFlags.addAll(sFlags)
                    }
                    if (playingSeriesList.isNotEmpty()) {
                        playUrlText = playingSeriesList[vInfo.playIndex].url ?: ""
                    }
                    refreshList()
                    if (showPreview) {
                        jumpToPlay()
                        toggleSubtitleTextSize()
                    }
                } else {
                    hasPlayList = false
                    seriesFlags.clear()
                    seriesEpisodes.clear()
                    seriesGroupOptions.clear()
                    handleNoPlayableDetail()
                }
            } else {
                if (detailFallbackLoadingCandidate) {
                    detailFallbackLoadingCandidate = false
                    detailFallbackDetailTimedOut = true
                    mainHandler.removeCallbacks(detailFallbackDetailTimeout)
                    loadNextDetailFallbackSource()
                    return@Observer
                }
                handleEmptyDetail(absXml)
            }
        })
        sourceViewModel?.detailFallbackSearchResult?.observe(this, Observer { absXml ->
            onDetailFallbackSearchResult(absXml)
        })
    }

    private var vod_picture = ""
    private var vod_name = ""

    private fun initData() {
        val bundle = intent?.extras ?: return
        vod_name = bundle.getString("title", "") ?: ""
        vod_picture = bundle.getString("picture", "") ?: ""
        fromCollect = bundle.getBoolean("collect", false)
        val fallbackCandidates = bundle.getSerializable(EXTRA_DETAIL_FALLBACK_CANDIDATES)
        if (fallbackCandidates is ArrayList<*>) {
            @Suppress("UNCHECKED_CAST")
            cacheDetailFallbackCandidates(vod_name, fallbackCandidates as ArrayList<Movie.Video>)
        }
        loadDetail(bundle.getString("id", null), bundle.getString("sourceKey", "") ?: "")
    }

    private fun loadDetail(vid: String?, key: String, fallback: Boolean = false) {
        if (!fallback) resetDetailFallback()
        vodId = vid
        sourceKey = key
        firstsourceKey = key
        if (vid.isNullOrEmpty() || vid.startsWith("msearch:") || ApiConfig.get().getSource(sourceKey) == null) {
            handleNoPlayableDetail()
            return
        }
        if (!fallback) {
            detailLoading = true
            detailEmpty = false
        }
        if (fallback && detailFallbackActive) {
            mainHandler.removeCallbacks(detailFallbackDetailTimeout)
            mainHandler.postDelayed(detailFallbackDetailTimeout, DETAIL_FALLBACK_DETAIL_TIMEOUT_MS)
        }
        sourceViewModel?.getDetail(sourceKey, vodId ?: "", fallback && detailFallbackActive)
        isCollected = RoomDataManger.isVodCollect(sourceKey, vodId)
    }

    private fun handleEmptyDetail(data: AbsXml?) {
        val shouldFinish = data != null && !TextUtils.isEmpty(data.msg)
        if (shouldFinish || fromCollect) {
            resetDetailFallback()
            if (shouldFinish) Toast.makeText(this, data?.msg ?: "", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        handleNoPlayableDetail()
    }

    private fun handleNoPlayableDetail() {
        if (detailFallbackActive) {
            detailFallbackLoadingCandidate = false
            loadNextDetailFallbackSource()
            return
        }
        startDetailFallback()
    }

    fun startDetailFallbackAfterLinesExhausted(): Boolean = startDetailFallback(false)

    private fun startDetailFallbackFromMenu() {
        if (!startDetailFallback(true)) {
            Toast.makeText(this, "暂无可切换的片源", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startDetailFallback(manual: Boolean): Boolean {
        val currentSource = ApiConfig.get().getSource(sourceKey)
        if (isFinishing || currentSource == null || !currentSource.isChangeable()) return false
        if (detailFallbackActive) return true
        val sMap = vodInfo?.seriesMap
        detailFallbackKeepCurrentDetail = mVideo != null && vodInfo != null && sMap != null && sMap.isNotEmpty()
        mainHandler.removeCallbacks(detailFallbackDetailTimeout)
        captureDetailFallbackEpisode()
        val video = mVideo
        if (video != null && !video.name.isNullOrEmpty()) vod_name = video.name ?: ""
        if (vod_name.isEmpty()) return false
        detailFallbackExcludedSourceKey = sourceKey
        detailFallbackTitle = vod_name.trim()
        addDetailFallbackUsedSource(sourceKey)
        if (loadDetailFallbackCache()) return true
        LOG.i("echo-detail fallback " + (if (manual) "manual" else "after lines exhausted") + ": " + vod_name)
        startDetailFallback()
        return detailFallbackActive
    }

    private fun startDetailFallback() {
        detailFallbackTitle = vod_name.trim()
        if (detailFallbackTitle.isEmpty()) {
            showDetailEmpty()
            return
        }
        for (bean in ApiConfig.get().getSourceBeanList()) {
            if (bean.isSearchable() && bean.isChangeable() &&
                !TextUtils.equals(bean.key, detailFallbackExcludedSourceKey) &&
                !isDetailFallbackSourceUsed(bean.key)
            ) {
                detailFallbackSourceOrder.add(bean.key)
            }
        }
        if (detailFallbackSourceOrder.isEmpty()) {
            if (!detailFallbackKeepCurrentDetail) showDetailEmpty()
            return
        }
        detailFallbackActive = true
        detailFallbackSearching = true
        detailFallbackSearchCollecting = true
        detailFallbackSearchTimedOut = false
        detailFallbackDetailTimedOut = false
        detailFallbackSearchTimeoutScheduled = false
        detailFallbackLoadingCandidate = false
        detailFallbackBatchIndex = 0
        detailFallbackNextSourceIndex = 0
        detailFallbackToken = "detail_fallback_" + (++detailFallbackRequestIndex)
        detailFallbackTriedKeys.add(getDetailFallbackKey(sourceKey, vodId))
        scheduleDetailFallbackSearch()
    }

    private fun captureDetailFallbackEpisode() {
        detailFallbackEpisode = null
        detailFallbackEpisodeIndex = -1
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        if (vInfo.playFlag.isNullOrEmpty()) return
        val seriesList = sMap[vInfo.playFlag]
        if (seriesList.isNullOrEmpty()) return
        detailFallbackEpisodeIndex = Math.max(0, Math.min(vInfo.playIndex, seriesList.size - 1))
        detailFallbackEpisode = seriesList[detailFallbackEpisodeIndex]
    }

    private fun restoreDetailFallbackEpisode() {
        val targetEpisode = detailFallbackEpisode ?: return
        if (detailFallbackEpisodeIndex < 0) return
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        val preferredFlag = vInfo.playFlag
        val preferredList = sMap[preferredFlag]
        var matchedIndex = findMatchingEpisodeIndex(targetEpisode, preferredList)
        if (matchedIndex >= 0) {
            vInfo.playIndex = matchedIndex
            return
        }
        vInfo.seriesFlags?.forEach { seriesFlag ->
            if (TextUtils.isEmpty(seriesFlag.name) || TextUtils.equals(preferredFlag, seriesFlag.name)) return@forEach
            val seriesList = sMap[seriesFlag.name]
            matchedIndex = findMatchingEpisodeIndex(targetEpisode, seriesList)
            if (matchedIndex >= 0) {
                vInfo.playFlag = seriesFlag.name
                vInfo.playIndex = matchedIndex
                return
            }
        }
        for (flag in sMap.keys) {
            if (TextUtils.equals(preferredFlag, flag) || containsSeriesFlag(flag)) continue
            val seriesList = sMap[flag]
            matchedIndex = findMatchingEpisodeIndex(targetEpisode, seriesList)
            if (matchedIndex >= 0) {
                vInfo.playFlag = flag
                vInfo.playIndex = matchedIndex
                return
            }
        }
        if (!preferredList.isNullOrEmpty()) {
            vInfo.playIndex = Math.max(0, Math.min(detailFallbackEpisodeIndex, preferredList.size - 1))
        }
    }

    private fun containsSeriesFlag(name: String): Boolean {
        val flags = vodInfo?.seriesFlags ?: return false
        return flags.any { TextUtils.equals(it.name, name) }
    }

    private fun onDetailFallbackSearchResult(data: AbsXml?) {
        if (!detailFallbackActive || !detailFallbackSearchCollecting || data == null || detailFallbackBatchToken != data.searchToken) {
            return
        }
        detailFallbackPendingSources.remove(data.sourceKey)
        data.movie?.videoList?.forEach { video ->
            if (TextUtils.isEmpty(video.id) || isDetailFallbackSourceUsed(video.sourceKey) ||
                detailFallbackTitle != (video.name?.trim() ?: "")
            ) return@forEach
            val candidateKey = getDetailFallbackKey(video.sourceKey, video.id)
            if (!detailFallbackTriedKeys.contains(candidateKey) && detailFallbackCandidateKeys.add(candidateKey)) {
                detailFallbackCandidates.add(video)
                cacheDetailFallbackCandidate(video)
            }
        }
        if (!detailFallbackLoadingCandidate && detailFallbackCandidates.isNotEmpty() &&
            (!detailFallbackSearchTimedOut || detailFallbackDetailTimedOut)
        ) {
            loadNextDetailFallbackSource()
        }
        if (!detailFallbackLoadingCandidate) {
            if (detailFallbackSearching) {
                scheduleDetailFallbackSearch()
            } else if (detailFallbackPendingSources.isEmpty()) {
                finishDetailFallbackSearchCollection()
            }
        }
    }

    private fun scheduleDetailFallbackSearch() {
        if (!detailFallbackActive || !detailFallbackSearching) return
        if (detailFallbackPendingSources.isNotEmpty() || detailFallbackLoadingCandidate) return
        if (detailFallbackNextSourceIndex >= detailFallbackSourceOrder.size) {
            detailFallbackSearching = false
            mainHandler.removeCallbacks(detailFallbackTimeout)
            stopDetailFallbackSearchExecutor()
            loadNextDetailFallbackSource()
            return
        }
        stopDetailFallbackSearchExecutor()
        val pool = Executors.newFixedThreadPool(DETAIL_FALLBACK_MAX_SEARCH)
        detailFallbackSearchExecutor = pool
        detailFallbackBatchToken = detailFallbackToken + "_batch_" + (++detailFallbackBatchIndex)
        val batchEnd = Math.min(detailFallbackNextSourceIndex + DETAIL_FALLBACK_MAX_SEARCH, detailFallbackSourceOrder.size)
        while (detailFallbackNextSourceIndex < batchEnd) {
            val searchKey = detailFallbackSourceOrder[detailFallbackNextSourceIndex++]
            val searchTitle = detailFallbackTitle
            val searchToken = detailFallbackBatchToken
            detailFallbackPendingSources.add(searchKey)
            pool.execute { sourceViewModel?.getDetailFallbackSearch(searchKey, searchTitle, searchToken) }
        }
        if (!detailFallbackSearchTimeoutScheduled) {
            detailFallbackSearchTimeoutScheduled = true
            mainHandler.postDelayed(detailFallbackTimeout, DETAIL_FALLBACK_SEARCH_TIMEOUT_MS)
        }
    }

    private fun finishDetailFallbackSearchOnTimeout() {
        if (!detailFallbackActive || !detailFallbackSearching) return
        detailFallbackSearchTimeoutScheduled = false
        detailFallbackSearching = false
        detailFallbackSearchTimedOut = true
        detailFallbackNextSourceIndex = detailFallbackSourceOrder.size
        if (!detailFallbackLoadingCandidate) {
            if (detailFallbackCandidates.isNotEmpty()) {
                loadNextDetailFallbackSource()
            } else {
                showDetailFallbackEmptyIfNeeded()
            }
        }
    }

    private fun loadNextDetailFallbackSource() {
        while (detailFallbackCandidates.isNotEmpty()) {
            val video = detailFallbackCandidates.removeAt(0)
            val candidateKey = getDetailFallbackKey(video.sourceKey, video.id)
            if (isDetailFallbackSourceUsed(video.sourceKey) || !detailFallbackTriedKeys.add(candidateKey)) continue
            detailFallbackLoadingCandidate = true
            detailFallbackDetailTimedOut = false
            addDetailFallbackUsedSource(video.sourceKey ?: "")
            vod_name = video.name ?: ""
            vod_picture = video.pic ?: ""
            loadDetail(video.id, video.sourceKey ?: "", true)
            return
        }
        if (detailFallbackSearching || detailFallbackSearchCollecting) {
            if (detailFallbackPendingSources.isEmpty()) {
                if (detailFallbackSearching) scheduleDetailFallbackSearch() else finishDetailFallbackSearchCollection()
            }
            return
        }
        finishDetailFallbackWithoutResult()
    }

    private fun finishDetailFallbackSearchCollection() {
        if (!detailFallbackSearchCollecting) return
        detailFallbackSearchCollecting = false
        stopDetailFallbackSearchExecutor()
        OkGo.getInstance().cancelTag(DETAIL_FALLBACK_SEARCH_TAG)
        if (!detailFallbackLoadingCandidate) finishDetailFallbackWithoutResult()
    }

    private fun showDetailFallbackEmptyIfNeeded() {
        if (!detailFallbackKeepCurrentDetail) showDetailEmpty()
    }

    private fun finishDetailFallbackWithoutResult() {
        val keepCurrentDetail = detailFallbackKeepCurrentDetail
        resetDetailFallback()
        if (!keepCurrentDetail) showDetailEmpty()
    }

    private fun finishDetailFallbackDetailOnTimeout() {
        if (!detailFallbackActive || !detailFallbackLoadingCandidate) return
        detailFallbackLoadingCandidate = false
        detailFallbackDetailTimedOut = true
        OkGo.getInstance().cancelTag("detail")
        loadNextDetailFallbackSource()
    }

    private fun getDetailFallbackKey(key: String?, id: String?): String = (key ?: "") + "|" + (id ?: "")

    private fun loadDetailFallbackCache(): Boolean {
        val cachedCandidates = detailFallbackCache[detailFallbackTitle]
        if (cachedCandidates.isNullOrEmpty()) return false
        for (video in cachedCandidates) {
            val source = ApiConfig.get().getSource(video.sourceKey ?: "")
            if (source == null || !source.isChangeable() ||
                TextUtils.equals(video.sourceKey, detailFallbackExcludedSourceKey) ||
                isDetailFallbackSourceUsed(video.sourceKey)
            ) continue
            val candidateKey = getDetailFallbackKey(video.sourceKey, video.id)
            if (detailFallbackCandidateKeys.add(candidateKey)) detailFallbackCandidates.add(video)
        }
        if (detailFallbackCandidates.isEmpty()) return false
        detailFallbackActive = true
        detailFallbackLoadingCandidate = false
        detailFallbackTriedKeys.add(getDetailFallbackKey(sourceKey, vodId))
        loadNextDetailFallbackSource()
        return true
    }

    private fun cacheDetailFallbackCandidates(title: String?, candidates: List<Movie.Video>?) {
        val t = title?.trim() ?: ""
        if (t.isEmpty() || candidates.isNullOrEmpty()) return
        val cachedCandidates = detailFallbackCache.getOrPut(t) { ArrayList() }
        for (video in candidates) {
            if (cachedCandidates.size >= DETAIL_FALLBACK_MAX_SEARCH || TextUtils.isEmpty(video.id) || t != (video.name?.trim() ?: "")) {
                continue
            }
            val candidateKey = getDetailFallbackKey(video.sourceKey, video.id)
            if (cachedCandidates.none { candidateKey == getDetailFallbackKey(it.sourceKey, it.id) }) {
                cachedCandidates.add(video)
            }
        }
    }

    private fun cacheDetailFallbackCandidate(video: Movie.Video) {
        val cachedCandidates = detailFallbackCache.getOrPut(detailFallbackTitle) { ArrayList() }
        val candidateKey = getDetailFallbackKey(video.sourceKey, video.id)
        if (cachedCandidates.none { candidateKey == getDetailFallbackKey(it.sourceKey, it.id) }) {
            cachedCandidates.add(video)
        }
    }

    private fun addDetailFallbackUsedSource(sourceKey: String?) {
        if (detailFallbackTitle.isEmpty() || sourceKey.isNullOrEmpty()) return
        detailFallbackUsedSourceKeys.getOrPut(detailFallbackTitle) { HashSet() }.add(sourceKey)
    }

    private fun isDetailFallbackSourceUsed(sourceKey: String?): Boolean {
        if (sourceKey == null) return false
        return detailFallbackUsedSourceKeys[detailFallbackTitle]?.contains(sourceKey) == true
    }

    private fun showDetailEmpty() {
        detailLoading = false
        detailEmpty = true
    }

    private fun resetDetailFallback() {
        detailFallbackActive = false
        detailFallbackSearching = false
        detailFallbackSearchCollecting = false
        detailFallbackSearchTimedOut = false
        detailFallbackDetailTimedOut = false
        detailFallbackSearchTimeoutScheduled = false
        detailFallbackKeepCurrentDetail = false
        detailFallbackLoadingCandidate = false
        detailFallbackBatchIndex = 0
        detailFallbackNextSourceIndex = 0
        detailFallbackToken = ""
        detailFallbackBatchToken = ""
        detailFallbackTitle = ""
        detailFallbackExcludedSourceKey = ""
        detailFallbackSourceOrder.clear()
        detailFallbackCandidates.clear()
        detailFallbackPendingSources.clear()
        detailFallbackCandidateKeys.clear()
        detailFallbackTriedKeys.clear()
        detailFallbackEpisode = null
        detailFallbackEpisodeIndex = -1
        mainHandler.removeCallbacks(detailFallbackTimeout)
        mainHandler.removeCallbacks(detailFallbackDetailTimeout)
        stopDetailFallbackSearchExecutor()
        OkGo.getInstance().cancelTag(DETAIL_FALLBACK_SEARCH_TAG)
    }

    private fun stopDetailFallbackSearchExecutor() {
        detailFallbackSearchExecutor?.shutdownNow()
        detailFallbackSearchExecutor = null
    }

    private var isFirstLoad = true

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        when (event.type) {
            RefreshEvent.TYPE_REFRESH -> {
                when (val obj = event.obj) {
                    is VodInfo -> syncPlayingVodInfo(obj)
                    is Int -> {
                        val vInfo = vodInfo
                        val list = vInfo?.seriesMap?.get(vInfo.playFlag)
                        if (list != null) {
                            for (item in list) item.selected = false
                            if (obj in list.indices) {
                                list[obj].selected = true
                                routeSwitchSeries = list[obj]
                            }
                        }
                        if (vInfo != null) {
                            vInfo.playIndex = obj
                            insertVod(firstsourceKey, vInfo)
                        }
                        selectedEpisodeIndex = obj.coerceAtLeast(0)
                        if (!isFirstLoad) scrollToEpisodeTrigger++
                        isFirstLoad = false
                    }
                    is JSONObject -> {
                        val vInfo = vodInfo
                        if (vInfo != null) {
                            vInfo.playerCfg = obj.toString()
                            insertVod(firstsourceKey, vInfo)
                        }
                    }
                    is String -> playUrlText = obj
                }
            }
            RefreshEvent.TYPE_PLAY_QUALITY -> updateQualityOptions(event.obj as? JSONObject)
            RefreshEvent.TYPE_QUICK_SEARCH_SELECT -> {
                val video = event.obj as? Movie.Video ?: return
                vod_name = video.name ?: ""
                vod_picture = video.pic ?: ""
                loadDetail(video.id, video.sourceKey ?: "")
            }
            RefreshEvent.TYPE_QUICK_SEARCH_WORD_CHANGE -> {
                val word = event.obj as? String ?: return
                switchSearchWord(word)
            }
            RefreshEvent.TYPE_QUICK_SEARCH_RESULT -> {
                try {
                    searchData(event.obj as? AbsXml)
                } catch (e: Exception) {
                    searchData(null)
                }
            }
        }
    }

    private var searchTitle = ""
    private var hadQuickStart = false
    private val quickSearchData = ArrayList<Movie.Video>()
    private val quickSearchWord = ArrayList<String>()
    private var searchExecutorService: ExecutorService? = null
    private var detailFallbackSearchExecutor: ExecutorService? = null
    private val detailFallbackSourceOrder = ArrayList<String>()
    private val detailFallbackCandidates = ArrayList<Movie.Video>()
    private val detailFallbackCache = HashMap<String, MutableList<Movie.Video>>()
    private val detailFallbackUsedSourceKeys = HashMap<String, MutableSet<String>>()
    private val detailFallbackPendingSources = HashSet<String>()
    private val detailFallbackCandidateKeys = HashSet<String>()
    private val detailFallbackTriedKeys = HashSet<String>()
    private var detailFallbackEpisode: VodInfo.VodSeries? = null
    private var detailFallbackEpisodeIndex = -1
    private var detailFallbackActive = false
    private var detailFallbackSearching = false
    private var detailFallbackSearchCollecting = false
    private var detailFallbackSearchTimedOut = false
    private var detailFallbackDetailTimedOut = false
    private var detailFallbackSearchTimeoutScheduled = false
    private var detailFallbackKeepCurrentDetail = false
    private var detailFallbackLoadingCandidate = false
    private var detailFallbackRequestIndex = 0
    private var detailFallbackBatchIndex = 0
    private var detailFallbackNextSourceIndex = 0
    private var detailFallbackToken = ""
    private var detailFallbackBatchToken = ""
    private var detailFallbackTitle = ""
    private var detailFallbackExcludedSourceKey = ""

    private val detailFallbackTimeout = Runnable { finishDetailFallbackSearchOnTimeout() }
    private val detailFallbackDetailTimeout = Runnable { finishDetailFallbackDetailOnTimeout() }

    private fun switchSearchWord(word: String) {
        OkGo.getInstance().cancelTag("quick_search")
        quickSearchData.clear()
        searchTitle = word
        searchResult()
    }

    private fun startQuickSearch() {
        initCheckedSourcesForSearch()
        if (hadQuickStart) return
        hadQuickStart = true
        OkGo.getInstance().cancelTag("quick_search")
        quickSearchWord.clear()
        searchTitle = mVideo?.name ?: ""
        quickSearchData.clear()
        quickSearchWord.addAll(SearchHelper.splitWords(searchTitle))
        searchResult()
    }

    private fun searchResult() {
        try {
            searchExecutorService?.shutdownNow()
            searchExecutorService = null
        } catch (th: Throwable) {
            th.printStackTrace()
        }
        val pool = Executors.newFixedThreadPool(5)
        searchExecutorService = pool
        val searchRequestList = ArrayList<SourceBean>()
        searchRequestList.addAll(ApiConfig.get().getSourceBeanList())
        ApiConfig.get().getHomeSourceBean()?.let { home ->
            searchRequestList.remove(home)
            searchRequestList.add(0, home)
        }
        for (bean in searchRequestList) {
            if (!bean.isSearchable() || !bean.isQuickSearch()) continue
            val checkSources = mCheckSources
            if (checkSources != null && !checkSources.containsKey(bean.key)) continue
            pool.execute { sourceViewModel?.getQuickSearch(bean.key, searchTitle) }
        }
    }

    private fun searchData(absXml: AbsXml?) {
        val videoList = absXml?.movie?.videoList
        if (absXml != null && videoList != null && videoList.isNotEmpty()) {
            val data = ArrayList<Movie.Video>()
            for (video in videoList) {
                if (video.sourceKey == sourceKey && video.id == vodId) continue
                data.add(video)
            }
            quickSearchData.addAll(data)
            EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH, data))
        }
    }

    private fun syncPlayingVodInfo(playingVodInfo: VodInfo?) {
        val vInfo = vodInfo ?: return
        val sMap = vInfo.seriesMap ?: return
        val newFlag = playingVodInfo?.playFlag ?: return
        if (newFlag.isEmpty() || !sMap.containsKey(newFlag)) return
        val newSeriesList = sMap[newFlag]
        if (newSeriesList.isNullOrEmpty()) return

        val playingSeries = getPlayingSeries(playingVodInfo, newFlag)
        val newIndex = findMatchingEpisodeIndex(playingSeries, newSeriesList)
        vInfo.playFlag = newFlag
        vInfo.playIndex = newIndex
        if (playingVodInfo.playerCfg != null) vInfo.playerCfg = playingVodInfo.playerCfg

        vInfo.seriesFlags?.forEach { flag -> flag.selected = flag.name == newFlag }
        for (seriesList in sMap.values) {
            seriesList?.forEach { it.selected = false }
        }
        if (newIndex in newSeriesList.indices) {
            newSeriesList[newIndex].selected = true
            routeSwitchSeries = newSeriesList[newIndex]
            playUrlText = newSeriesList[newIndex].url ?: ""
        }
        refreshList()
        insertVod(firstsourceKey, vInfo)
        isFirstLoad = false
    }

    private fun getPlayingSeries(playingVodInfo: VodInfo?, flag: String?): VodInfo.VodSeries? {
        if (playingVodInfo == null || playingVodInfo.seriesMap == null || flag.isNullOrEmpty()) return null
        val playingList = playingVodInfo.seriesMap?.get(flag)
        if (playingList.isNullOrEmpty()) return null
        val safeIndex = Math.max(0, Math.min(playingVodInfo.playIndex, playingList.size - 1))
        return playingList[safeIndex]
    }

    private fun isCurrentPreviewPlaying(position: Int): Boolean {
        val pInfo = previewVodInfo ?: return false
        val vInfo = vodInfo ?: return false
        val sMap = vInfo.seriesMap ?: return false
        val flag = vInfo.playFlag
        if (flag.isNullOrEmpty()) return false
        if (!TextUtils.equals(vInfo.playFlag, pInfo.playFlag) || pInfo.playIndex != position) return false
        val currentList = sMap[vInfo.playFlag] ?: return false
        if (position !in currentList.indices) return false
        val currentSeries = currentList[position]
        val previewSeries = getPlayingSeries(pInfo, pInfo.playFlag)
        return previewSeries != null && TextUtils.equals(currentSeries.url, previewSeries.url)
    }

    private fun findMatchingEpisodeIndex(currentSeries: VodInfo.VodSeries?, targetList: List<VodInfo.VodSeries>?): Int {
        if (targetList.isNullOrEmpty()) return -1
        if (targetList.size == 1) return 0
        if (currentSeries == null || currentSeries.name.isNullOrEmpty()) return -1
        val cName = currentSeries.name ?: ""
        val currentEpisode = extractEpisodeNumber(cName)
        var matchedIndex = -1
        var bestScore = 0
        for (i in 0 until targetList.size) {
            val score = getEpisodeMatchScore(cName, currentEpisode, targetList[i].name)
            if (score > bestScore) {
                bestScore = score
                matchedIndex = i
            }
        }
        return matchedIndex
    }

    private fun getEpisodeMatchScore(currentName: String?, currentEpisode: Int, targetName: String?): Int {
        if (currentName.isNullOrEmpty() || targetName.isNullOrEmpty()) return 0
        if (targetName.equals(currentName, ignoreCase = true)) return 100
        if (currentEpisode >= 0 && extractEpisodeNumber(targetName) == currentEpisode) return 80
        val currentLower = currentName.lowercase(Locale.ROOT)
        val targetLower = targetName.lowercase(Locale.ROOT)
        if (currentEpisode < 0 && currentName.length >= 2 && targetLower.contains(currentLower)) return 70
        if (currentEpisode < 0 && targetName.length >= 2 && currentLower.contains(targetLower)) return 60
        return 0
    }

    private fun extractEpisodeNumber(name: String?): Int {
        EpisodeOrder.key(name)?.let { return it.episode }
        if (name.isNullOrBlank()) return -1
        val text = name.replace(Regex("\\[.*?\\]|\\(.*?\\)"), "")
            .replace(Regex("\\b(19|20)\\d{2}\\b"), "")
            .lowercase(Locale.ROOT).replace(Regex("2160p|1080p|720p|480p|4k|h26[45]|x26[45]|mp4"), "")
        val match = Regex("(?i)(?:ep|第|e|[\\-\\.\\s])\\s?(\\d{1,4})").find(text)
        return match?.groupValues?.get(1)?.toIntOrNull()
            ?: text.replace(Regex("\\D+"), "").toIntOrNull() ?: -1
    }

    private fun insertVod(sourceKey: String, vodInfo: VodInfo) {
        try {
            val seriesList = vodInfo.seriesMap?.get(vodInfo.playFlag)
            vodInfo.playNote = seriesList?.get(vodInfo.playIndex)?.name ?: ""
        } catch (_: Throwable) {
            vodInfo.playNote = ""
        }
        RoomDataManger.insertVodRecord(sourceKey, vodInfo)
        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_HISTORY_REFRESH))
    }

    override fun onDestroy() {
        resetDetailFallback()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
        try {
            searchExecutorService?.shutdownNow()
            searchExecutorService = null
        } catch (th: Throwable) {
            th.printStackTrace()
        }
        OkGo.getInstance().cancelTag("fenci")
        OkGo.getInstance().cancelTag("detail")
        OkGo.getInstance().cancelTag("quick_search")
        releasePlaybackSection()
        EventBus.getDefault().unregister(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_FULL_WINDOWS, fullWindows)
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        val pf = playback
        if (fullWindows) {
            if (pf != null && pf.onBackPressed()) return
            exitFullPreview()
            return
        }
        if (showPreview && pf != null) {
            try {
                pf.setPlayTitle(false)
                pf.setExitingPreview(true)
            } catch (th: Throwable) {
                th.printStackTrace()
            }
        }
        super.onBackPressed()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!fullWindows && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && event.keyCode == KeyEvent.KEYCODE_MENU) {
            startDetailFallbackFromMenu()
            return true
        }
        val pf = playback
        if (pf != null && fullWindows && pf.dispatchKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val pf = playback
        if (event != null && pf != null && fullWindows && pf.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val pf = playback
        if (event != null && pf != null && fullWindows && pf.onKeyUp(keyCode, event)) return true
        return super.onKeyUp(keyCode, event)
    }

    fun toggleFullPreview() = setFullPreview(!fullWindows)

    fun enterFullPreview() = setFullPreview(true)

    fun exitFullPreview() {
        setFullPreview(false)
        previewOrientationChanged = false
        scrollToEpisodeTrigger++
    }

    fun setFullPreview(full: Boolean) {
        if (full) {
            previewOrientation = resources.configuration.orientation
            previewOrientationChanged = false
        }
        fullWindows = full
        setPhoneFullscreen(full)
        if (ScreenUtils.isTv(this)) {
            if (requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE &&
                requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
        } else {
            requestedOrientation = if (full) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        playback?.let { pf ->
            pf.setAutoSwitchLineEnabled(!fullWindows)
            pf.setPreviewMode(!fullWindows)
            if (!fullWindows && !showPreview) {
                pf.pauseForHidden()
            }
        }
        toggleSubtitleTextSize()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (fullWindows && newConfig.orientation != previewOrientation) {
            previewOrientation = newConfig.orientation
            previewOrientationChanged = true
        }
    }

    fun ensurePlaybackSection() {
        if (playback != null) return
        val fragment = PlaybackSection()
        playback = fragment
        val view = fragment.createView(this, playerContainer)
        playerContainer.removeAllViews()
        playerContainer.addView(view)
        fragment.setPreviewMode(!fullWindows)
    }

    fun releasePlaybackSection() {
        val fragment = playback ?: return
        fragment.destroy()
        playerContainer.removeAllViews()
        playback = null
    }

    fun toggleSubtitleTextSize() {
        var subtitleTextSize = SubtitleHelper.getTextSize(hostActivity)
        if (!fullWindows) subtitleTextSize = (subtitleTextSize * 0.6).toInt()
        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SUBTITLE_SIZE_CHANGE, subtitleTextSize))
    }

    fun getPlaybackSection(): PlaybackSection? = playback

    @Composable
    private fun DetailScreenCompose() {
        val isTv = ScreenUtils.isTv(this)
        val portrait = isPhonePortrait()
        val playFocus = remember { FocusRequester() }
        val episodeGridState = rememberLazyGridState()

        LaunchedEffect(scrollToEpisodeTrigger) {
            if (selectedEpisodeIndex in seriesEpisodes.indices) {
                runCatching { episodeGridState.scrollToItem(selectedEpisodeIndex) }
            }
        }

        LaunchedEffect(hasPlayList, fullWindows) {
            if (isTv && !fullWindows && !detailLoading) {
                runCatching { playFocus.requestFocus() }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (fullWindows) Color.Black else FBoxColors.Bg)
        ) {
            // Detail UI (hidden when fullWindows)
            if (!fullWindows) {
                if (detailLoading && titleText.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = FBoxColors.BorderFocused)
                        Text("正在加载影片详情...", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                    }
                } else if (detailEmpty && !hasPlayList && titleText.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("未获取到影片详情", color = FBoxColors.TextSecondary, fontSize = 15.sp)
                        FBoxFocusableSurface(
                            onClick = { startDetailFallbackFromMenu() },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "尝试换源",
                                color = FBoxColors.TextPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (portrait) Modifier.statusBarsPadding()
                                else Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                            ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (portrait) {
                            // Portrait: top 16:9 preview placeholder or poster header
                            if (showPreview && hasPlayList) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = titleText,
                                    color = FBoxColors.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val metaLine = listOfNotNull(
                                    siteText.takeIf { it.isNotEmpty() },
                                    yearText.takeIf { it.isNotEmpty() },
                                    areaText.takeIf { it.isNotEmpty() },
                                    typeText.takeIf { it.isNotEmpty() }
                                ).joinToString(" · ")
                                if (metaLine.isNotEmpty()) {
                                    Text(
                                        text = metaLine,
                                        color = FBoxColors.TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DetailActionRow(playFocus = playFocus)
                            }
                        } else {
                            // TV / Landscape: Left preview/poster + Right metadata & actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (showPreview && hasPlayList) {
                                    Spacer(modifier = Modifier.width(340.dp).height(192.dp))
                                } else {
                                    FBoxPosterImage(
                                        url = posterUrl,
                                        title = titleText,
                                        modifier = Modifier
                                            .width(140.dp)
                                            .height(192.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = titleText,
                                        color = FBoxColors.TextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta1 = listOfNotNull(
                                        siteText.takeIf { it.isNotEmpty() }?.let { "来源：$it" },
                                        yearText.takeIf { it.isNotEmpty() }?.let { "年份：$it" },
                                        areaText.takeIf { it.isNotEmpty() }?.let { "地区：$it" },
                                        typeText.takeIf { it.isNotEmpty() }?.let { "类型：$it" }
                                    ).joinToString("   ")
                                    if (meta1.isNotEmpty()) {
                                        Text(
                                            text = meta1,
                                            color = FBoxColors.TextSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (actorText.isNotEmpty()) {
                                        Text(
                                            text = "演员：$actorText",
                                            color = FBoxColors.TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (desText.isNotEmpty()) {
                                        Text(
                                            text = "简介：$desText",
                                            color = FBoxColors.TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    DetailActionRow(playFocus = playFocus)
                                }
                            }
                        }

                        // Play source flags + sort + episode groups + quality + episodes grid
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(if (portrait) Modifier.padding(horizontal = 14.dp) else Modifier),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!hasPlayList) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("暂无播放列表", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                                }
                            } else {
                                // Play source flags row
                                if (seriesFlags.isNotEmpty()) {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(seriesFlags, key = { idx, f -> "${f.name}_$idx" }) { idx, flag ->
                                            val isSelected = flag.name == selectedFlagName
                                            FBoxFocusableSurface(
                                                onClick = { selectFlag(idx) },
                                                selected = isSelected,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = flag.name ?: "",
                                                    color = if (isSelected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Sort order + Episode groups row
                                if (seriesGroupOptions.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FBoxFocusableSurface(
                                            onClick = { toggleReverseSort() },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (reverseSortState) "倒序" else "正序",
                                                color = FBoxColors.Accent,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                        LazyRow(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            itemsIndexed(seriesGroupOptions, key = { idx, g -> "${g}_$idx" }) { idx, group ->
                                                val isSelected = idx == selectedGroupIndex
                                                FBoxFocusableSurface(
                                                    onClick = {
                                                        selectedGroupIndex = idx
                                                        val target = (idx * GroupCount).coerceIn(0, (seriesEpisodes.size - 1).coerceAtLeast(0))
                                                        selectedEpisodeIndex = target
                                                        scrollToEpisodeTrigger++
                                                    },
                                                    selected = isSelected,
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = group,
                                                        color = if (isSelected) Color(0xFF02F8E1) else FBoxColors.TextSecondary,
                                                        fontSize = 12.sp,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quality options row
                                if (showPreview && qualityOptions.size > 1) {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(qualityOptions, key = { idx, q -> "${q}_$idx" }) { idx, q ->
                                            val isSelected = idx == qualityPosition
                                            FBoxFocusableSurface(
                                                onClick = {
                                                    val pf = playback ?: return@FBoxFocusableSurface
                                                    if (idx == qualityPosition) {
                                                        if (showPreview && !fullWindows && pf.player?.isPlaying() == true) enterFullPreview()
                                                    } else if (pf.selectQuality(idx)) {
                                                        qualityPosition = idx
                                                    }
                                                },
                                                selected = isSelected,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = q,
                                                    color = if (isSelected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Episodes grid
                                val epCols = if (portrait) 3 else 6
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(epCols),
                                    state = episodeGridState,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 20.dp)
                                ) {
                                    itemsIndexed(seriesEpisodes, key = { idx, ep -> "${ep.name}_${ep.url}_$idx" }) { idx, ep ->
                                        val isSelected = idx == selectedEpisodeIndex
                                        FBoxFocusableSurface(
                                            onClick = { selectEpisode(idx) },
                                            selected = isSelected,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(40.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = ep.name ?: "",
                                                color = if (isSelected) Color(0xFF02F8E1) else FBoxColors.TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Persistent native video player container (never detached across preview <-> fullscreen)
            val showPlayerBox = fullWindows || (showPreview && hasPlayList && !detailLoading)
            if (showPlayerBox) {
                val playerModifier = when {
                    fullWindows -> Modifier.fillMaxSize()
                    portrait -> Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                    else -> Modifier
                        .padding(start = 24.dp, top = 16.dp)
                        .width(340.dp)
                        .height(192.dp)
                        .clip(RoundedCornerShape(10.dp))
                }
                Box(modifier = playerModifier) {
                    AndroidView(
                        factory = {
                            (playerContainer.parent as? ViewGroup)?.removeView(playerContainer)
                            playerContainer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (!fullWindows) {
                        // Clickable overlay over preview box to enter fullscreen
                        FBoxFocusableSurface(
                            onClick = {
                                enterFullPreview()
                                if (firstReverse) {
                                    jumpToPlay()
                                    firstReverse = false
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            shape = if (portrait) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp),
                            normalBg = Color.Transparent,
                            focusedBg = Color(0x2200C2FF)
                        ) {}
                    }
                }
            }
        }
    }

    @Composable
    private fun DetailActionRow(playFocus: FocusRequester) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasPlayList) {
                item(key = "play") {
                    FBoxFocusableSurface(
                        onClick = {
                            if (showPreview) {
                                enterFullPreview()
                                if (firstReverse) {
                                    jumpToPlay()
                                    firstReverse = false
                                }
                            } else {
                                jumpToPlay()
                            }
                        },
                        selected = true,
                        modifier = Modifier
                            .height(38.dp)
                            .focusRequester(playFocus),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (showPreview) "全屏" else "播放",
                            color = FBoxColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
            item(key = "quick_search") {
                FBoxFocusableSurface(
                    onClick = { openQuickSearch() },
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "快速搜索",
                        color = FBoxColors.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
            item(key = "change_source") {
                FBoxFocusableSurface(
                    onClick = { startDetailFallbackFromMenu() },
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "换源",
                        color = FBoxColors.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
            item(key = "collect") {
                FBoxFocusableSurface(
                    onClick = { toggleCollect() },
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isCollected) "取消收藏" else "加入收藏",
                        color = FBoxColors.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
            item(key = "desc") {
                FBoxFocusableSurface(
                    onClick = { openDescDialog() },
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "简介",
                        color = FBoxColors.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
            if (playUrlText.isNotEmpty()) {
                item(key = "copy_url") {
                    FBoxFocusableSurface(
                        onClick = {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText(null, playUrlText))
                            Toast.makeText(this@DetailScreen, "已复制播放地址", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "复制地址",
                            color = FBoxColors.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
