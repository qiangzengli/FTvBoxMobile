package com.github.tvbox.osc.ui.activity

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import com.fbox.mobile.LocalVideos
import com.fbox.mobile.auth.MobileConfigAuth
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.AbsSortXml
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxPosterImage
import com.github.tvbox.osc.ui.dialog.GridFilterDialog
import com.github.tvbox.osc.ui.dialog.SelectDialog
import com.github.tvbox.osc.ui.dialog.TipDialog
import com.github.tvbox.osc.util.AppManager
import com.github.tvbox.osc.util.DefaultConfig
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.ImgUtil
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.UA
import com.github.tvbox.osc.viewmodel.SourceViewModel
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.lzy.okgo.OkGo
import com.lzy.okgo.callback.AbsCallback
import com.lzy.okgo.model.Response
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HomeScreen : ScreenController() {

    companion object {
        private const val LONG_PRESS_THRESHOLD = 2000L
        private const val REQUEST_LOCAL_VIDEO = 1001
        private const val REQUEST_OPEN_DOCUMENT = 1002
    }

    private data class FolderSnapshot(
        val sortId: String,
        val sortFlag: String?,
        val videos: List<Movie.Video>,
        val page: Int,
        val maxPage: Int,
        val hasMore: Boolean
    )

    private class CatalogTabState {
        val videos = mutableStateListOf<Movie.Video>()
        var page by mutableIntStateOf(1)
        var maxPage by mutableIntStateOf(1)
        var isLoaded by mutableStateOf(false)
        var isRequesting by mutableStateOf(false)
        var isEmpty by mutableStateOf(false)
        var hasMore by mutableStateOf(true)
        var hasActionItems by mutableStateOf(false)
        val folderStack = ArrayDeque<FolderSnapshot>()
    }

    private var sourceViewModel: SourceViewModel? = null
    private val mHandler = Handler(Looper.getMainLooper())
    private var mExitTime: Long = 0
    private var eventBusRegistered = false
    private var loadingSourceKey: String? = null
    private var previousHomeName: String? = null
    private var previousHomeSource: SourceBean? = null
    private var homeSortLoading = false
    private var skipNextUpdate = false
    private var dataInitOk = false
    private var jarInitOk = false
    private var searchSpiderWarmStarted = false
    private var mConfigErrorDialog: TipDialog? = null
    private var mSiteSwitchDialog: SelectDialog<SourceBean>? = null
    private var mFilterDialog: GridFilterDialog? = null
    private var menuKeyDownTime: Long = 0
    private var activeListRequestKey: String? = null
    private var homeSourceRec: List<Movie.Video>? = null

    var useCacheConfig = false

    // Compose states
    private var sourceName by mutableStateOf("FBox")
    private var sourceLoadingAnim by mutableStateOf(false)
    private var initialLoading by mutableStateOf(true)
    private var dateTimeText by mutableStateOf("")
    private val sortTabs = mutableStateListOf<MovieSort.SortData>()
    private var selectedTabIndex by mutableIntStateOf(0)
    private var filterVersion by mutableIntStateOf(0)
    private var homeLayoutVersion by mutableIntStateOf(0)
    private var hotVodDeleteMode by mutableStateOf(false)
    private val homeHotVods = mutableStateListOf<Movie.Video>()
    private var homeRecBadge by mutableStateOf("")
    private var homeRecStyle by mutableStateOf<ImgUtil.Style?>(null)
    private val catalogStates = mutableStateMapOf<String, CatalogTabState>()

    private val clockRunnable = object : Runnable {
        override fun run() {
            val timeFormat = SimpleDateFormat("yyyy/MM/dd  E  HH:mm", Locale.CHINA)
            dateTimeText = timeFormat.format(Date())
            mHandler.postDelayed(this, 1000)
        }
    }

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): @Composable () -> Unit = {
        HomeScreenCompose()
    }

    override fun init() {
        EventBus.getDefault().register(this)
        eventBusRegistered = true
        ControlManager.get().startServer()
        initViewModel()
        useCacheConfig = intent?.extras?.getBoolean("useCache", false) ?: false
        initData()
    }

    private fun initViewModel() {
        val vm = ViewModelProvider(this).get(SourceViewModel::class.java)
        sourceViewModel = vm
        vm.sortResult.observe(this, Observer { absXml ->
            if (skipNextUpdate) {
                skipNextUpdate = false
                return@Observer
            }
            if (!homeSortLoading && loadingSourceKey == null && !initialLoading) {
                return@Observer
            }
            if (absXml != null && absXml.sourceKey != null && loadingSourceKey != null && loadingSourceKey != absXml.sourceKey) {
                return@Observer
            }
            renderHomeSort(absXml)
        })
        vm.listResult.observe(this, Observer { absXml ->
            val reqKey = activeListRequestKey ?: return@Observer
            val state = catalogStates[reqKey] ?: return@Observer
            state.isRequesting = false
            val movie = absXml?.movie
            val videoList = movie?.videoList
            if (absXml != null && movie != null && videoList != null && videoList.isNotEmpty()) {
                if (state.page == 1) {
                    state.isLoaded = true
                    state.isEmpty = false
                    state.hasActionItems = videoList.any { it.action != null }
                    state.videos.clear()
                    state.videos.addAll(videoList)
                } else {
                    state.hasActionItems = state.hasActionItems || videoList.any { it.action != null }
                    state.videos.addAll(videoList)
                }
                state.page++
                state.maxPage = movie.pagecount
                state.hasMore = !(state.maxPage > 0 && state.page > state.maxPage)
            } else {
                if (state.page == 1) {
                    state.hasActionItems = false
                    state.isEmpty = true
                    state.videos.clear()
                }
                state.hasMore = false
            }
        })
        vm.actionResult.observe(this, Observer { jsonObject ->
            if (jsonObject == null) return@Observer
            MobileConfigAuth.handleActionResult(this@HomeScreen, jsonObject, {
                if (selectedTabIndex == 0) {
                    EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_CONFIG_AUTH_CHANGED))
                } else {
                    forceRefreshCurrentCatalog()
                }
            }, refreshOnPlainMsg = selectedTabIndex != 0)
        })
    }

    private fun renderHomeSort(absXml: AbsSortXml?) {
        val home = ApiConfig.get().getHomeSourceBean()
        initialLoading = false
        sourceLoadingAnim = false
        homeSortLoading = false
        loadingSourceKey = null
        previousHomeName = null
        previousHomeSource = null

        val homeKey = home?.key ?: ""
        val rawSortList = absXml?.classes?.sortList ?: ArrayList()
        val adjusted = DefaultConfig.adjustSort(homeKey, rawSortList, true)
        sortTabs.clear()
        sortTabs.addAll(adjusted)
        catalogStates.clear()
        selectedTabIndex = 0
        activeListRequestKey = null

        if (home != null && !home.name.isNullOrEmpty()) {
            sourceName = home.name
        }
        homeSourceRec = absXml?.videoList
        loadHomeRecommendations()
    }

    private fun loadHomeRecommendations() {
        val recMode = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        if (recMode == 1 && !homeSourceRec.isNullOrEmpty()) {
            homeRecStyle = ImgUtil.initStyle()
            homeRecBadge = "站点推荐"
            homeHotVods.clear()
            homeHotVods.addAll(homeSourceRec!!)
            return
        }
        homeRecStyle = null
        if (recMode == 2) {
            homeRecBadge = ""
            loadHistoryRecommendations()
            return
        }
        homeRecBadge = "豆瓣热播"
        loadDoubanRecommendations()
    }

    private fun loadHistoryRecommendations() {
        val allVodRecord = RoomDataManger.getAllVodRecord(20)
        val vodList = ArrayList<Movie.Video>()
        for (vodInfo in allVodRecord) {
            val vod = Movie.Video().apply {
                id = vodInfo.id
                sourceKey = vodInfo.sourceKey
                name = vodInfo.name
                pic = vodInfo.pic
                if (!vodInfo.playNote.isNullOrEmpty()) {
                    note = "上次看到" + vodInfo.playNote
                }
            }
            vodList.add(vod)
        }
        homeHotVods.clear()
        homeHotVods.addAll(vodList)
    }

    private fun loadDoubanRecommendations() {
        try {
            val cal = Calendar.getInstance()
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val day = cal.get(Calendar.DATE)
            val today = String.format("%d%d%d", year, month, day)
            val requestDay = Hawk.get("home_hot_day", "")
            if (requestDay == today) {
                val json = Hawk.get("home_hot", "")
                if (json.isNotEmpty()) {
                    val hotMovies = parseDoubanHots(json)
                    if (hotMovies.isNotEmpty()) {
                        homeHotVods.clear()
                        homeHotVods.addAll(hotMovies)
                        return
                    }
                }
            }
            val doubanUrl =
                "https://movie.douban.com/j/new_search_subjects?sort=U&range=0,10&tags=&playable=1&start=0&year_range=$year,$year"
            OkGo.get<String>(doubanUrl)
                .headers("User-Agent", UA.randomOne())
                .execute(object : AbsCallback<String>() {
                    override fun onSuccess(response: Response<String>) {
                        val netJson = response.body() ?: return
                        Hawk.put("home_hot_day", today)
                        Hawk.put("home_hot", netJson)
                        runOnUiThread {
                            if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) != 2) {
                                homeHotVods.clear()
                                homeHotVods.addAll(parseDoubanHots(netJson))
                            }
                        }
                    }

                    override fun convertResponse(response: okhttp3.Response): String {
                        return response.body()?.string() ?: ""
                    }
                })
        } catch (th: Throwable) {
            th.printStackTrace()
        }
    }

    private fun parseDoubanHots(json: String): ArrayList<Movie.Video> {
        val result = ArrayList<Movie.Video>()
        try {
            val infoJson = Gson().fromJson(json, JsonObject::class.java)
            val array = infoJson.getAsJsonArray("data") ?: return result
            val limit = Math.min(array.size(), 25)
            for (i in 0 until limit) {
                val obj = array.get(i).asJsonObject
                val vod = Movie.Video().apply {
                    name = obj.get("title").asString
                    note = obj.get("rate").asString
                    if (!note.isNullOrEmpty()) note += " 分"
                    pic = obj.get("cover").asString + "@User-Agent=" + UA.randomOne() + "@Referer=https://www.douban.com/"
                }
                result.add(vod)
            }
        } catch (_: Throwable) {
        }
        return result
    }

    private fun initData() {
        if (isDestroyed) return
        if (dataInitOk && jarInitOk) {
            loadHomeSort(false)
            if (!useCacheConfig && Hawk.get(HawkConfig.DEFAULT_LOAD_LIVE, false)) {
                jumpActivity(LiveScreen::class.java)
            }
            if (!useCacheConfig) warmSearchSpidersOnce()
            return
        }
        sourceLoadingAnim = true
        initialLoading = true
        if (dataInitOk && !jarInitOk) {
            val spider = ApiConfig.get().getSpider() ?: ""
            if (spider.isNotEmpty()) {
                ApiConfig.get().loadJar(useCacheConfig, spider, object : ApiConfig.LoadConfigCallback {
                    override fun success() {
                        jarInitOk = true
                        mHandler.postDelayed({ initData() }, 50)
                    }

                    override fun notice(msg: String) {
                        mHandler.post { Toast.makeText(this@HomeScreen, msg, Toast.LENGTH_SHORT).show() }
                    }

                    override fun error(msg: String) {
                        jarInitOk = true
                        dataInitOk = true
                        mHandler.postDelayed({
                            Toast.makeText(this@HomeScreen, "$msg jar load err", Toast.LENGTH_SHORT).show()
                            initData()
                        }, 50)
                    }
                })
            }
            return
        }
        ApiConfig.get().loadConfig(useCacheConfig, object : ApiConfig.LoadConfigCallback {
            override fun notice(msg: String) {
                mHandler.post { Toast.makeText(this@HomeScreen, msg, Toast.LENGTH_SHORT).show() }
            }

            override fun success() {
                dataInitOk = true
                val spider = ApiConfig.get().getSpider() ?: ""
                if (spider.isEmpty()) jarInitOk = true
                mHandler.postDelayed({ initData() }, 50)
            }

            override fun error(msg: String) {
                if (msg.equals("-1", ignoreCase = true)) {
                    mHandler.post {
                        dataInitOk = true
                        jarInitOk = true
                        initData()
                    }
                    return
                }
                mHandler.post {
                    if (isActivityUnavailable()) return@post
                    if (mConfigErrorDialog == null) {
                        mConfigErrorDialog = TipDialog(this@HomeScreen, msg, "重试", "取消", object : TipDialog.OnListener {
                            override fun left() {
                                mHandler.post {
                                    dismissConfigErrorDialog()
                                    initData()
                                }
                            }

                            override fun right() {
                                dataInitOk = true
                                jarInitOk = true
                                mHandler.post {
                                    dismissConfigErrorDialog()
                                    initData()
                                }
                            }

                            override fun cancel() {
                                dataInitOk = true
                                jarInitOk = true
                                mHandler.post {
                                    dismissConfigErrorDialog()
                                    initData()
                                }
                            }
                        })
                    }
                    if (mConfigErrorDialog?.isShowing == false) {
                        mConfigErrorDialog?.show()
                    }
                }
            }
        }, hostActivity)
    }

    private fun warmSearchSpidersOnce() {
        if (searchSpiderWarmStarted) return
        searchSpiderWarmStarted = true
        ApiConfig.get().warmSearchSpiders()
    }

    private fun loadHomeSort(keepCurrentContent: Boolean) {
        val home = ApiConfig.get().getHomeSourceBean()
        homeSortLoading = keepCurrentContent
        if (keepCurrentContent && home != null && !home.name.isNullOrEmpty()) {
            previousHomeName = sourceName
            sourceName = home.name
        }
        sourceLoadingAnim = true
        if (home == null) {
            loadingSourceKey = null
            if (!keepCurrentContent) initialLoading = true
            sourceViewModel?.getSort(null)
            return
        }
        loadingSourceKey = home.key
        if (!keepCurrentContent) initialLoading = true
        sourceViewModel?.getSort(loadingSourceKey)
    }

    private fun catalogKey(sortData: MovieSort.SortData, index: Int): String =
        "${sortData.id ?: ""}_$index"

    private fun selectTab(index: Int) {
        val sort = sortTabs.getOrNull(index) ?: return
        if (index == selectedTabIndex) {
            if (index == 0) {
                showSiteSwitch()
            } else if (!sort.filters.isNullOrEmpty()) {
                showCatalogFilter(sort)
            } else {
                forceRefreshCurrentCatalog()
            }
            return
        }
        selectedTabIndex = index
        if (index > 0) {
            ensureCatalogLoaded(sort, index)
        }
    }

    private fun ensureCatalogLoaded(sort: MovieSort.SortData, index: Int) {
        val key = catalogKey(sort, index)
        val state = catalogStates.getOrPut(key) { CatalogTabState() }
        if (!state.isRequesting && state.folderStack.isEmpty() && (!state.isLoaded || state.hasActionItems)) {
            loadCatalogPage(sort, key, reset = true)
        }
    }

    private fun forceRefreshCurrentCatalog() {
        if (selectedTabIndex <= 0) return
        val sort = sortTabs.getOrNull(selectedTabIndex) ?: return
        val key = catalogKey(sort, selectedTabIndex)
        loadCatalogPage(sort, key, reset = true)
    }

    private fun loadCatalogPage(sort: MovieSort.SortData, key: String, reset: Boolean) {
        val state = catalogStates.getOrPut(key) { CatalogTabState() }
        if (state.isRequesting) return
        if (reset) {
            state.page = 1
            state.maxPage = 1
            state.hasMore = true
            state.isEmpty = false
            state.isLoaded = false
            state.hasActionItems = false
            state.videos.clear()
        }
        if (!state.hasMore && !reset) return
        state.isRequesting = true
        activeListRequestKey = key
        sourceViewModel?.getList(sort, state.page)
    }

    private fun showCatalogFilter(sort: MovieSort.SortData) {
        val filters = sort.filters
        if (filters.isNullOrEmpty()) return
        mFilterDialog?.dismiss()
        val dialog = GridFilterDialog(this)
        dialog.setData(sort)
        dialog.setOnChanged(object : GridFilterDialog.Callback {
            override fun change() {
                filterVersion++
                forceRefreshCurrentCatalog()
            }
        })
        mFilterDialog = dialog
        dialog.show()
    }

    private fun onHomeVodClick(vod: Movie.Video) {
        if (ApiConfig.get().getSourceBeanList().isEmpty()) return
        val vid = vod.id
        val vaction = vod.action
        val recMode = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        if (recMode == 1 && homeSourceRec != null && vaction != null) {
            if (MobileConfigAuth.handle(this, vod, {
                    EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_CONFIG_AUTH_CHANGED))
                }, {
                    sourceViewModel?.action(vod.sourceKey ?: "", vaction)
                })) return
            sourceViewModel?.action(vod.sourceKey ?: "", vaction)
            return
        }
        if (!vid.isNullOrEmpty() && recMode == 2 && hotVodDeleteMode) {
            homeHotVods.remove(vod)
            val vodInfo = RoomDataManger.getVodInfo(vod.sourceKey, vid)
            if (vodInfo != null) {
                RoomDataManger.deleteVodRecord(vod.sourceKey, vodInfo)
            }
            Toast.makeText(mContext, "已删除当前记录", Toast.LENGTH_SHORT).show()
            return
        }
        if (vid != null && vid.startsWith("msearch:")) {
            jumpSearch(vod.name ?: "")
            return
        }
        val bundle = Bundle().apply {
            putString("id", vid)
            putString("sourceKey", vod.sourceKey)
            putString("title", vod.name)
            putString("picture", vod.pic)
        }
        jumpActivity(DetailScreen::class.java, bundle)
    }

    private fun onHomeVodLongClick(vod: Movie.Video) {
        if (ApiConfig.get().getSourceBeanList().isEmpty()) return
        val vid = vod.id
        val recMode = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        if (vid != null && vid.startsWith("msearch:")) {
            val bundle = Bundle().apply {
                putString("id", vid)
                putString("sourceKey", vod.sourceKey)
                putString("title", vod.name)
                putString("picture", vod.pic)
            }
            jumpActivity(DetailScreen::class.java, bundle)
        } else if (!vid.isNullOrEmpty() && recMode == 2) {
            hotVodDeleteMode = !hotVodDeleteMode
            HawkConfig.hotVodDelete = hotVodDeleteMode
        } else {
            val bundle = Bundle().apply { putString("title", vod.name) }
            jumpActivity(FastSearchScreen::class.java, bundle)
        }
    }

    private fun onCatalogVodClick(sort: MovieSort.SortData, key: String, video: Movie.Video) {
        val vid = video.id
        val skey = video.sourceKey ?: ""
        val vaction = video.action
        if (vaction != null) {
            if (MobileConfigAuth.handle(this, video, { forceRefreshCurrentCatalog() }, {
                    sourceViewModel?.action(skey, vaction)
                })) return
            sourceViewModel?.action(skey, vaction)
            return
        }
        if (video.tag == "folder" || video.tag == "cover") {
            val state = catalogStates[key] ?: return
            state.folderStack.addLast(
                FolderSnapshot(
                    sortId = sort.id ?: "",
                    sortFlag = sort.flag,
                    videos = ArrayList(state.videos),
                    page = state.page,
                    maxPage = state.maxPage,
                    hasMore = state.hasMore
                )
            )
            sort.id = vid ?: ""
            sort.flag = if (video.tag == "folder") "1" else "2"
            loadCatalogPage(sort, key, reset = true)
            return
        }
        val bundle = Bundle().apply {
            putString("id", vid)
            putString("sourceKey", skey)
            putString("title", video.name)
        }
        if (vid != null && vid.startsWith("msearch:")) {
            val flag = sort.flag
            val enableFast = flag == null || flag.length < 2 || flag[1] == '1'
            if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true) && enableFast) {
                jumpActivity(FastSearchScreen::class.java, bundle)
            } else {
                jumpActivity(SearchScreen::class.java, bundle)
            }
        } else {
            bundle.putString("picture", video.pic)
            jumpActivity(DetailScreen::class.java, bundle)
        }
    }

    private fun onCatalogVodLongClick(video: Movie.Video) {
        val vid = video.id
        val bundle = Bundle().apply {
            putString("id", vid)
            putString("sourceKey", video.sourceKey)
            putString("title", video.name)
        }
        if (vid != null && vid.startsWith("msearch:")) {
            bundle.putString("picture", video.pic)
            jumpActivity(DetailScreen::class.java, bundle)
        } else {
            jumpActivity(FastSearchScreen::class.java, bundle)
        }
    }

    private fun jumpSearch(title: String) {
        val target = if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) {
            FastSearchScreen::class.java
        } else {
            SearchScreen::class.java
        }
        val bundle = Bundle().apply { putString("title", title) }
        jumpActivity(target, bundle)
    }

    private fun openLocalVideo() {
        if (ScreenUtils.isTv(this)) {
            val intent = Intent(this, LocalFileScreen::class.java)
                .putExtra(LocalFileScreen.EXTRA_VIDEO, true)
            startActivityForResult(intent, REQUEST_LOCAL_VIDEO)
        } else {
            try {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                }
                startActivityForResult(intent, REQUEST_OPEN_DOCUMENT)
            } catch (_: ActivityNotFoundException) {
                val intent = Intent(this, LocalFileScreen::class.java)
                    .putExtra(LocalFileScreen.EXTRA_VIDEO, true)
                startActivityForResult(intent, REQUEST_LOCAL_VIDEO)
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == REQUEST_OPEN_DOCUMENT) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            }
            startActivity(LocalVideos.intent(this, uri))
        } else if (requestCode == REQUEST_LOCAL_VIDEO) {
            startActivity(LocalVideos.intent(this, uri))
        }
    }

    override fun onBackPressed() {
        if (homeSortLoading) {
            cancelHomeSortLoading()
            return
        }
        if (initialLoading) {
            refreshEmpty()
            return
        }
        if (hotVodDeleteMode) {
            hotVodDeleteMode = false
            HawkConfig.hotVodDelete = false
            return
        }
        if (selectedTabIndex > 0) {
            val sort = sortTabs.getOrNull(selectedTabIndex)
            if (sort != null) {
                val key = catalogKey(sort, selectedTabIndex)
                val state = catalogStates[key]
                if (state != null && state.folderStack.isNotEmpty()) {
                    val prev = state.folderStack.removeLast()
                    sort.id = prev.sortId
                    sort.flag = prev.sortFlag
                    state.isRequesting = false
                    state.isEmpty = prev.videos.isEmpty()
                    state.page = prev.page
                    state.maxPage = prev.maxPage
                    state.hasMore = prev.hasMore
                    state.videos.clear()
                    state.videos.addAll(prev.videos)
                    return
                }
            }
            selectedTabIndex = 0
            return
        }
        doExit()
    }

    private fun doExit() {
        if (System.currentTimeMillis() - mExitTime < 2000) {
            AppManager.getInstance().finishAllActivity()
            unregisterEventBus()
            ControlManager.get().stopServer()
            finish()
        } else {
            mExitTime = System.currentTimeMillis()
            Toast.makeText(mContext, "再按一次返回键退出应用", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        mHandler.post(clockRunnable)
        if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2 && sortTabs.isNotEmpty()) {
            loadHistoryRecommendations()
        }
    }

    override fun onPause() {
        super.onPause()
        mHandler.removeCallbacks(clockRunnable)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        when (event.type) {
            RefreshEvent.TYPE_PUSH_URL -> {
                if (ApiConfig.get().getSource("push_agent") != null) {
                    val newIntent = ScreenIntents.create(mContext, DetailScreen::class.java).apply {
                        putExtra("id", event.obj as? String)
                        putExtra("sourceKey", "push_agent")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    startActivity(newIntent)
                }
            }
            RefreshEvent.TYPE_HOME_SOURCE_CHANGE -> refreshHome(false)
            RefreshEvent.TYPE_HOME_LAYOUT_CHANGED -> homeLayoutVersion++
            RefreshEvent.TYPE_CONFIG_AUTH_CHANGED -> {
                refreshHomeSort()
            }
            RefreshEvent.TYPE_CLOUD_DATA_CHANGED -> {
                val keys = (event.obj as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: return
                if ("config:${HawkConfig.HOME_REC_STYLE}" in keys) homeLayoutVersion++
                if ("config:${HawkConfig.API_URL}" in keys) {
                    SourceViewModel.clearRuntimeCache()
                    ApiConfig.get().reloadSyncedSubscription()
                    dataInitOk = false
                    jarInitOk = false
                    useCacheConfig = true
                    initData()
                } else {
                    ApiConfig.get().applySyncedSelections(keys)
                    if ("config:${HawkConfig.HOME_API}" in keys || "config:${HawkConfig.HOME_REC}" in keys) {
                        refreshHomeSort()
                    } else if (keys.any { it.startsWith("w:") } &&
                        Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2) {
                        loadHistoryRecommendations()
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) menuKeyDownTime = System.currentTimeMillis()
                return true
            } else if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                if (System.currentTimeMillis() - menuKeyDownTime >= LONG_PRESS_THRESHOLD) {
                    jumpActivity(SettingsScreen::class.java)
                } else {
                    showSiteSwitch()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    fun showSiteSwitch() {
        if (isActivityUnavailable()) return
        val sites = ApiConfig.get().getSwitchSourceBeanList()
        if (sites.isEmpty()) return
        var select = sites.indexOf(ApiConfig.get().getHomeSourceBean())
        if (select < 0 || select >= sites.size) select = 0
        if (mSiteSwitchDialog == null) {
            mSiteSwitchDialog = SelectDialog(this@HomeScreen)
        }
        val dialog = mSiteSwitchDialog ?: return
        dialog.setTip("请选择首页数据源")
        dialog.setAdapter(
            object : SelectDialogAdapter.SelectDialogInterface<SourceBean> {
                override fun click(value: SourceBean, pos: Int) {
                    dismissSiteSwitchDialog()
                    previousHomeSource = ApiConfig.get().getHomeSourceBean()
                    ApiConfig.get().setSourceBean(value)
                    refreshHome(false)
                }

                override fun getDisplay(valItem: SourceBean): String = valItem.name ?: ""
            },
            null,
            sites,
            select
        )
        if (!dialog.isShowing) dialog.show()
    }

    private fun refreshHomeSort() {
        val home = ApiConfig.get().getHomeSourceBean()
        if (home != null) SourceViewModel.clearSortCache(home.key)
        refreshHome(false)
    }

    private fun refreshHome(restart: Boolean) {
        if (Thread.currentThread() != Looper.getMainLooper().thread) {
            mHandler.post { refreshHome(restart) }
            return
        }
        if (isActivityUnavailable()) return
        dismissHomeDialogs()
        if (!restart) {
            loadHomeSort(true)
            return
        }
        val intent = ScreenIntents.create(applicationContext, HomeScreen::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtras(Bundle().apply { putBoolean("useCache", true) })
        }
        startActivity(intent)
    }

    private fun isActivityUnavailable(): Boolean =
        isFinishing || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed)

    private fun dismissHomeDialogs() {
        dismissConfigErrorDialog()
        dismissSiteSwitchDialog()
        mFilterDialog?.dismiss()
        mFilterDialog = null
    }

    private fun dismissConfigErrorDialog() {
        mConfigErrorDialog?.let {
            if (it.isShowing) it.dismiss()
        }
        mConfigErrorDialog = null
    }

    private fun dismissSiteSwitchDialog() {
        mSiteSwitchDialog?.let {
            if (it.isShowing) it.dismiss()
        }
        mSiteSwitchDialog = null
    }

    private fun refreshEmpty() {
        skipNextUpdate = true
        initialLoading = false
        cancelHomeSortLoading()
        val homeKey = ApiConfig.get().getHomeSourceBean()?.key ?: ""
        sortTabs.clear()
        sortTabs.addAll(DefaultConfig.adjustSort(homeKey, ArrayList(), true))
        catalogStates.clear()
        selectedTabIndex = 0
        loadHomeRecommendations()
    }

    private fun cancelHomeSortLoading() {
        homeSortLoading = false
        loadingSourceKey = null
        sourceLoadingAnim = false
        previousHomeSource?.let { ApiConfig.get().setSourceBean(it) }
        if (!previousHomeName.isNullOrEmpty()) sourceName = previousHomeName!!
        previousHomeSource = null
        previousHomeName = null
    }

    private fun unregisterEventBus() {
        if (eventBusRegistered) {
            EventBus.getDefault().unregister(this)
            eventBusRegistered = false
        }
    }

    override fun onDestroy() {
        dismissHomeDialogs()
        mHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
        unregisterEventBus()
        if (isFinishing) ControlManager.get().stopServer()
    }

    @Composable
    private fun HomeScreenCompose() {
        val isTv = ScreenUtils.isTv(this)
        val firstTabFocus = remember { FocusRequester() }
        val pulseTransition = rememberInfiniteTransition(label = "sourcePulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = if (sourceLoadingAnim) 0.35f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(500),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )

        LaunchedEffect(sortTabs.size) {
            if (isTv && sortTabs.isNotEmpty()) {
                runCatching { firstTabFocus.requestFocus() }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FBoxColors.Bg)
                .then(if (isTv) Modifier.padding(horizontal = 24.dp, vertical = 14.dp) else Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar: source name + clock
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FBoxFocusableSurface(
                    onClick = {
                        if (dataInitOk && jarInitOk) showSiteSwitch() else jumpActivity(SettingsScreen::class.java)
                    },
                    onLongClick = { jumpActivity(SettingsScreen::class.java) },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .alpha(if (sourceLoadingAnim) pulseAlpha else 1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = sourceName,
                            color = FBoxColors.TextPrimary,
                            fontSize = if (isTv) 18.sp else 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "▾",
                            color = FBoxColors.Accent,
                            fontSize = 14.sp
                        )
                    }
                }

                if (isTv || !isPhonePortrait()) {
                    Text(
                        text = dateTimeText,
                        color = FBoxColors.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }
            }

            // Category tab bar
            if (sortTabs.isNotEmpty()) {
                val filterTick = filterVersion
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(sortTabs, key = { idx, item -> "${item.id}_$idx" }) { idx, sort ->
                        val isSelected = idx == selectedTabIndex
                        val hasFilters = !sort.filters.isNullOrEmpty()
                        val filterCount = remember(sort, filterTick) { sort.filterSelectCount() }
                        val label = when {
                            isSelected && hasFilters && filterCount > 0 -> "${sort.name} · 筛选($filterCount)"
                            isSelected && hasFilters -> "${sort.name} · 筛选"
                            else -> sort.name ?: ""
                        }
                        FBoxFocusableSurface(
                            onClick = { selectTab(idx) },
                            selected = isSelected,
                            modifier = Modifier
                                .height(if (isTv) 40.dp else 38.dp)
                                .then(if (idx == 0) Modifier.focusRequester(firstTabFocus) else Modifier),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) FBoxColors.TextPrimary else FBoxColors.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }

            // Main content area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    initialLoading && sortTabs.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = FBoxColors.BorderFocused)
                            Text("正在加载首页数据...", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                        }
                    }
                    else -> {
                        AnimatedContent(
                            targetState = selectedTabIndex,
                            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                            label = "homeTabContent"
                        ) { tabIdx ->
                            if (tabIdx == 0) {
                                HomeTabContent(isTv = isTv)
                            } else {
                                val sort = sortTabs.getOrNull(tabIdx)
                                if (sort != null) {
                                    CatalogTabContent(isTv = isTv, sort = sort, tabIndex = tabIdx)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun HomeTabContent(isTv: Boolean) {
        val layoutTick = homeLayoutVersion
        val multiColumn = remember(layoutTick) { Hawk.get(HawkConfig.HOME_REC_STYLE, true) }
        val cols = remember(layoutTick, isTv, homeRecStyle) {
            if (!multiColumn) 1
            else if (isTv) 5
            else if (isPhonePortrait()) 3
            else 5
        }

        val shortcuts = remember {
            listOf(
                "直播" to { jumpActivity(LiveScreen::class.java) },
                "搜索" to { jumpActivity(SearchScreen::class.java) },
                "历史" to { jumpActivity(HistoryScreen::class.java) },
                "收藏" to { jumpActivity(CollectionScreen::class.java) },
                "推送" to { jumpActivity(PushScreen::class.java) },
                "本地" to { openLocalVideo() },
                "设置" to { jumpActivity(SettingsScreen::class.java) }
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 7 shortcut buttons
            if (isTv) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    shortcuts.forEach { (title, action) ->
                        FBoxFocusableSurface(
                            onClick = {
                                hotVodDeleteMode = false
                                HawkConfig.hotVodDelete = false
                                action()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = title,
                                color = FBoxColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shortcuts, key = { it.first }) { (title, action) ->
                        FBoxFocusableSurface(
                            onClick = {
                                hotVodDeleteMode = false
                                HawkConfig.hotVodDelete = false
                                action()
                            },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = title,
                                color = FBoxColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }

            if (hotVodDeleteMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x33FF6B6B))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "删除模式：点击记录删除，按返回键退出",
                        color = FBoxColors.Danger,
                        fontSize = 12.sp
                    )
                    FBoxFocusableSurface(
                        onClick = {
                            hotVodDeleteMode = false
                            HawkConfig.hotVodDelete = false
                        },
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "完成",
                            color = FBoxColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Recommended videos
            if (homeHotVods.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无推荐内容", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                }
            } else if (cols == 1) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(homeHotVods, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { vod ->
                        HomeVideoListItem(
                            video = vod,
                            badge = homeRecBadge,
                            deleteMode = hotVodDeleteMode,
                            onClick = { onHomeVodClick(vod) },
                            onLongClick = { onHomeVodLongClick(vod) }
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(homeHotVods, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { vod ->
                        HomeVideoPosterCard(
                            video = vod,
                            badge = homeRecBadge,
                            deleteMode = hotVodDeleteMode,
                            onClick = { onHomeVodClick(vod) },
                            onLongClick = { onHomeVodLongClick(vod) }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun CatalogTabContent(isTv: Boolean, sort: MovieSort.SortData, tabIndex: Int) {
        val key = catalogKey(sort, tabIndex)
        val state = catalogStates.getOrPut(key) { CatalogTabState() }
        val isFolderMode = sort.flag?.firstOrNull() == '1'
        val cols = when {
            isFolderMode -> 1
            isTv -> 5
            isPhonePortrait() -> 3
            else -> 5
        }

        LaunchedEffect(key) {
            ensureCatalogLoaded(sort, tabIndex)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.isRequesting && state.videos.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = FBoxColors.BorderFocused)
                        Text("正在加载分类内容...", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                    }
                }
                state.isEmpty && state.videos.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("暂无内容", color = FBoxColors.TextSecondary, fontSize = 15.sp)
                        FBoxFocusableSurface(
                            onClick = { loadCatalogPage(sort, key, reset = true) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "重新加载",
                                color = FBoxColors.TextPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                cols == 1 -> {
                    val listState = rememberLazyListState()
                    val shouldLoadMore by remember {
                        derivedStateOf {
                            val total = listState.layoutInfo.totalItemsCount
                            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            total > 0 && last >= total - 3
                        }
                    }
                    LaunchedEffect(shouldLoadMore, state.videos.size) {
                        if (shouldLoadMore && state.hasMore && !state.isRequesting) {
                            loadCatalogPage(sort, key, reset = false)
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(state.videos, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { video ->
                            HomeVideoListItem(
                                video = video,
                                badge = "",
                                deleteMode = false,
                                onClick = { onCatalogVodClick(sort, key, video) },
                                onLongClick = { onCatalogVodLongClick(video) }
                            )
                        }
                        if (state.isRequesting) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = FBoxColors.BorderFocused
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    val gridState = rememberLazyGridState()
                    val shouldLoadMore by remember {
                        derivedStateOf {
                            val total = gridState.layoutInfo.totalItemsCount
                            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            total > 0 && last >= total - cols * 2
                        }
                    }
                    LaunchedEffect(shouldLoadMore, state.videos.size) {
                        if (shouldLoadMore && state.hasMore && !state.isRequesting) {
                            loadCatalogPage(sort, key, reset = false)
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(state.videos, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { video ->
                            HomeVideoPosterCard(
                                video = video,
                                badge = "",
                                deleteMode = false,
                                onClick = { onCatalogVodClick(sort, key, video) },
                                onLongClick = { onCatalogVodLongClick(video) }
                            )
                        }
                        if (state.isRequesting) {
                            item(span = { GridItemSpan(cols) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = FBoxColors.BorderFocused
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeVideoPosterCard(
    video: Movie.Video,
    badge: String,
    deleteMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    FBoxFocusableSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
            ) {
                FBoxPosterImage(
                    url = video.pic,
                    title = video.name,
                    modifier = Modifier.fillMaxSize()
                )
                if (badge.isNotEmpty()) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(FBoxColors.BadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                val note = video.note?.trim()
                if (!note.isNullOrEmpty()) {
                    Text(
                        text = note,
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(FBoxColors.BadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (deleteMode) {
                    Text(
                        text = "删除",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(FBoxColors.Danger)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = video.name ?: "",
                color = FBoxColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun HomeVideoListItem(
    video: Movie.Video,
    badge: String,
    deleteMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    FBoxFocusableSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FBoxPosterImage(
                url = video.pic,
                title = video.name,
                modifier = Modifier
                    .width(56.dp)
                    .height(74.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = video.name ?: "",
                    color = FBoxColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    badge.takeIf { it.isNotEmpty() },
                    video.note?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        color = FBoxColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (deleteMode) {
                Text(
                    text = "删除",
                    color = FBoxColors.Danger,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
    }
}
