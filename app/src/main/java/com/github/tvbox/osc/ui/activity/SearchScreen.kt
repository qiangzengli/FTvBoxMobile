package com.github.tvbox.osc.ui.activity

import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import com.github.catvod.crawler.JsLoader
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.AbsXml
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.event.ServerEvent
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxPosterImage
import com.github.tvbox.osc.ui.dialog.RemoteDialog
import com.github.tvbox.osc.ui.dialog.SearchCheckboxDialog
import com.github.tvbox.osc.ui.tv.QRCodeGen
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.SearchHelper
import com.github.tvbox.osc.viewmodel.SourceViewModel
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lzy.okgo.OkGo
import com.lzy.okgo.callback.AbsCallback
import com.lzy.okgo.model.Response
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SearchScreen : ScreenController() {

    companion object {
        private const val HOT_SEARCH_URL =
            "https://movie.douban.com/j/search_subjects?type=tv&tag=%E7%83%AD%E9%97%A8&sort=recommend&page_limit=20&page_start=0"
        private const val SEARCH_THREAD_COUNT = 6
        private val SEARCH_MAX_THREAD_COUNT =
            if (Build.VERSION.SDK_INT >= 35) 24 else if (Build.VERSION.SDK_INT >= 30) 18 else 12
        private const val SEARCH_NEXT_BATCH_SECONDS = 3
        private const val SEARCH_SITE_TIMEOUT_SECONDS = 15
        private val DEFAULT_HOT_WORDS = arrayOf(
            "家业", "主角", "低智商犯罪", "苏超", "书卷一梦",
            "美人余", "藏海传", "长安的荔枝", "庆余年", "凡人修仙传"
        )
        private val KEYBOARD_KEYS = listOf(
            "A", "B", "C", "D", "E", "F",
            "G", "H", "I", "J", "K", "L",
            "M", "N", "O", "P", "Q", "R",
            "S", "T", "U", "V", "W", "X",
            "Y", "Z", "1", "2", "3", "4",
            "5", "6", "7", "8", "9", "0"
        )

        private var mCheckSources: HashMap<String, String>? = null
        private var hots: ArrayList<String>? = null
        private var hotWordsRequested = false
        var hasKeyBoard: Boolean? = null
        var isSearchBack: Boolean? = null

        @JvmStatic
        fun setCheckedSourcesForSearch(checkedSources: HashMap<String, String>?) {
            mCheckSources = checkedSources
        }
    }

    var sourceViewModel: SourceViewModel? = null
    private var remoteDialog: RemoteDialog? = null
    private var mSearchCheckboxDialog: SearchCheckboxDialog? = null
    private var searchTitle = ""
    private val highMatchVods = ArrayList<Movie.Video>()
    private var showHighMatchResults = false
    private var aggregateSearchMode = false

    // Compose states
    private var queryText by mutableStateOf("")
    private var showingResults by mutableStateOf(false)
    private var searching by mutableStateOf(false)
    private var isEmpty by mutableStateOf(false)
    private var wordHeader by mutableStateOf("热门搜索")
    private val hotWords = mutableStateListOf<String>()
    private val historyWords = mutableStateListOf<String>()
    private val searchResults = mutableStateListOf<Movie.Video>()
    private var remoteAddress by mutableStateOf("")
    private var remoteQrBitmap by mutableStateOf<Bitmap?>(null)

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): @Composable () -> Unit = {
        SearchScreenCompose()
    }

    override fun init() {
        EventBus.getDefault().register(this)
        initViewModel()
        initData()
        hasKeyBoard = true
        isSearchBack = false
    }

    override fun onResume() {
        super.onResume()
        if (searchPaused) {
            resumePausedSearches()
        }
        updateSearchRemoteQr()
        applySearchWordMode()
        refreshSearchHistoryWords()
        val currentHots = hots
        if (currentHots != null && currentHots.isNotEmpty() && queryText.isEmpty()) {
            setHotWordsData(currentHots)
        }
    }

    private fun startSearch(wd: String?) {
        val keyword = wd?.trim() ?: ""
        if (keyword.isEmpty()) {
            Toast.makeText(mContext, "请输入搜索内容", Toast.LENGTH_SHORT).show()
            return
        }
        queryText = keyword
        HistoryHelper.setSearchHistory(keyword)
        refreshSearchHistoryWords()
        if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) {
            val bundle = Bundle()
            bundle.putString("title", keyword)
            jumpActivity(FastSearchScreen::class.java, bundle)
        } else {
            search(keyword)
        }
    }

    private fun resetSearchResults() {
        pauseSearchTasks()
        cancel()
        currentSearchToken = ""
        searchPaused = false
        searchTitle = ""
        folderHistory.clear()
        folderLoading = false
        searchResults.clear()
        searching = false
        isEmpty = false
        showingResults = false
        refreshSearchHistoryWords()
    }

    private fun applySearchWordMode() {
        aggregateSearchMode = Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)
        if (aggregateSearchMode) {
            showingResults = false
        }
        refreshSearchHistoryWords()
    }

    private fun restoreHotWords() {
        wordHeader = "热门搜索"
        val currentHots = hots
        if (!currentHots.isNullOrEmpty()) {
            setHotWordsData(currentHots)
        }
    }

    private fun updateSearchRemoteQr() {
        if (!ScreenUtils.isTv(this)) return
        ControlManager.get().startServer()
        val address = ControlManager.get().getAddress(false)
        remoteAddress = address
        if (address.isNotEmpty()) {
            remoteQrBitmap = QRCodeGen.generateBitmap(address, 220, 220)
        }
    }

    private fun setHotWordsData(data: List<String>) {
        hotWords.clear()
        hotWords.addAll(data)
    }

    private fun refreshSearchHistoryWords() {
        val history = HistoryHelper.getSearchHistory()
        historyWords.clear()
        historyWords.addAll(history)
    }

    private fun initViewModel() {
        sourceViewModel = ViewModelProvider(this).get(SourceViewModel::class.java)
        sourceViewModel?.listResult?.observe(this, Observer { data ->
            if (!folderLoading) return@Observer
            folderLoading = false
            searching = false
            val movie = data?.movie
            val videoList = movie?.videoList
            if (data == null || movie == null || videoList == null) {
                isEmpty = true
                return@Observer
            }
            isEmpty = videoList.isEmpty()
            searchResults.clear()
            searchResults.addAll(videoList)
        })
    }

    private fun openSearchVideo(video: Movie.Video) {
        pauseSearchTasks()
        hasKeyBoard = false
        if (TextUtils.equals("folder", video.tag)) {
            folderHistory.add(ArrayList(searchResults))
            folderLoading = true
            searching = true
            sourceViewModel?.getList(video.sourceKey ?: "", video.id ?: "")
            return
        }
        isSearchBack = true
        val bundle = Bundle().apply {
            putString("id", video.id)
            putString("sourceKey", video.sourceKey)
            putString("title", video.name)
            putString("picture", video.pic)
        }
        putDetailFallbackCandidates(bundle, video)
        jumpActivity(DetailScreen::class.java, bundle)
    }

    private fun openSearchSourceFilter() {
        val searchAbleSource = ApiConfig.get().getSearchSourceBeanList()
        if (mSearchCheckboxDialog == null) {
            mSearchCheckboxDialog = SearchCheckboxDialog(
                this@SearchScreen,
                searchAbleSource.toMutableList(),
                mCheckSources
            )
        } else if (searchAbleSource.size != mSearchCheckboxDialog?.mSourceList?.size) {
            mSearchCheckboxDialog?.mSourceList = searchAbleSource.toMutableList()
        }
        mSearchCheckboxDialog?.show()
    }

    override fun onBackPressed() {
        if (folderHistory.isNotEmpty()) {
            folderLoading = false
            searching = false
            val previous = folderHistory.removeAt(folderHistory.size - 1)
            isEmpty = previous.isEmpty()
            searchResults.clear()
            searchResults.addAll(previous)
            return
        }
        if (showingResults) {
            resetSearchResults()
            return
        }
        super.onBackPressed()
    }

    private fun loadRec(key: String) {
        OkGo.get<String>("https://tv.aiseet.atianqi.com/i-tvbin/qtv_video/search/get_search_smart_box")
            .params("format", "json")
            .params("page_num", 0)
            .params("page_size", 20)
            .params("key", key)
            .execute(object : AbsCallback<String>() {
                override fun onSuccess(response: Response<String>) {
                    try {
                        val hotsList = ArrayList<String>()
                        val result = response.body() ?: return
                        val json = Gson().fromJson(result, JsonElement::class.java)
                        val groupDataArr = json.asJsonObject
                            .get("data").asJsonObject
                            .get("search_data").asJsonObject
                            .get("vecGroupData").asJsonArray
                            .get(0).asJsonObject
                            .get("group_data").asJsonArray
                        for (groupDataElement in groupDataArr) {
                            val groupData = groupDataElement.asJsonObject
                            val keywordTxt = groupData.getAsJsonObject("dtReportInfo")
                                .getAsJsonObject("reportData")
                                .get("keyword_txt").asString
                            hotsList.add(keywordTxt.trim())
                        }
                        if (isFinishing || isDestroyed || queryText.isEmpty()) return
                        wordHeader = "猜你想搜"
                        setHotWordsData(hotsList)
                    } catch (th: Throwable) {
                        th.printStackTrace()
                    }
                }

                override fun convertResponse(response: okhttp3.Response): String {
                    return response.body()?.string() ?: ""
                }
            })
    }

    private fun useDefaultHotWords() {
        val data = ArrayList<String>()
        data.addAll(DEFAULT_HOT_WORDS)
        cacheHotWords(data)
    }

    private fun cacheHotWords(data: ArrayList<String>) {
        hots = data
        if (queryText.isEmpty()) {
            setHotWordsData(data)
        }
    }

    private fun cleanHotWord(title: String?): String {
        if (title.isNullOrEmpty()) return ""
        return title.trim().replace(Regex("[<>《》\\-]"), "").split(" ")[0]
    }

    private fun addHotWord(data: ArrayList<String>, title: String?) {
        val word = cleanHotWord(title)
        if (!TextUtils.isEmpty(word) && !data.contains(word)) {
            data.add(word)
        }
    }

    private fun initData() {
        initCheckedSourcesForSearch()
        applySearchWordMode()
        updateSearchRemoteQr()
        val intent = intent
        if (intent != null && intent.hasExtra("title")) {
            val title = intent.getStringExtra("title")
            intent.removeExtra("title")
            startSearch(title)
        }
        val currentHots = hots
        if (currentHots != null && currentHots.isNotEmpty()) {
            setHotWordsData(currentHots)
            return
        }
        if (hotWordsRequested) return
        hotWordsRequested = true
        useDefaultHotWords()
        OkGo.get<String>(HOT_SEARCH_URL)
            .headers("User-Agent", "Mozilla/5.0")
            .execute(object : AbsCallback<String>() {
                override fun onSuccess(response: Response<String>) {
                    try {
                        val data = ArrayList<String>()
                        val itemList = JsonParser.parseString(response.body() ?: "")
                            .asJsonObject.get("subjects").asJsonArray
                        for (ele in itemList) {
                            val obj = ele as JsonObject
                            if (obj.has("title")) {
                                addHotWord(data, obj.get("title").asString)
                            }
                        }
                        if (data.isEmpty()) {
                            useDefaultHotWords()
                            return
                        }
                        cacheHotWords(data)
                    } catch (th: Throwable) {
                        th.printStackTrace()
                        useDefaultHotWords()
                    }
                }

                override fun onError(response: Response<String>) {
                    super.onError(response)
                    useDefaultHotWords()
                }

                override fun convertResponse(response: okhttp3.Response): String {
                    return response.body()?.string() ?: ""
                }
            })
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun server(event: ServerEvent) {
        if (event.type == ServerEvent.SERVER_SEARCH) {
            startSearch(event.obj as? String)
        } else if (event.type == ServerEvent.SERVER_SUCCESS) {
            updateSearchRemoteQr()
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_CLOUD_DATA_CHANGED) {
            refreshSearchHistoryWords()
            if (!showingResults) applySearchWordMode()
        }
        if (event.type == RefreshEvent.TYPE_SEARCH_RESULT) {
            try {
                searchData(event.obj as? AbsXml)
            } catch (e: Exception) {
                searchData(null)
            }
        }
    }

    private fun initCheckedSourcesForSearch() {
        mCheckSources = SearchHelper.getSourcesForSearch()
    }

    private fun search(title: String) {
        cancel()
        remoteDialog?.dismiss()
        remoteDialog = null
        showingResults = true
        searching = true
        isEmpty = false
        queryText = title
        HistoryHelper.setSearchHistory(title)
        refreshSearchHistoryWords()
        this.searchTitle = title
        searchResults.clear()
        searchResult()
    }

    private var searchExecutorService: ExecutorService? = null
    private var searchTimeoutExecutor: ScheduledExecutorService? = null
    private val allRunCount = AtomicInteger(0)
    private val pendingSearchKeys: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())
    private val waitingSearchTasks: MutableList<SearchTask> = Collections.synchronizedList(ArrayList<SearchTask>())
    private val startedSearchKeys: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())
    private val releasedSearchKeys: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())
    private val searchTokenSeq = AtomicInteger(0)
    private val totalSearchCount = AtomicInteger(0)
    private var currentSearchToken = ""
    private var searchPaused = false
    private val detailFallbackSearchResults = ArrayList<Movie.Video>()
    private val folderHistory = ArrayList<List<Movie.Video>>()
    private var folderLoading = false

    private fun searchResult() {
        try {
            if (searchExecutorService != null) {
                searchExecutorService?.shutdownNow()
                searchExecutorService = null
                JsLoader.stopAll()
            }
            if (searchTimeoutExecutor != null) {
                searchTimeoutExecutor?.shutdownNow()
                searchTimeoutExecutor = null
            }
        } catch (th: Throwable) {
            th.printStackTrace()
        } finally {
            searchResults.clear()
            allRunCount.set(0)
            pendingSearchKeys.clear()
            waitingSearchTasks.clear()
            startedSearchKeys.clear()
            releasedSearchKeys.clear()
            highMatchVods.clear()
            detailFallbackSearchResults.clear()
            folderHistory.clear()
            showHighMatchResults = false
            totalSearchCount.set(0)
            currentSearchToken = searchTokenSeq.incrementAndGet().toString()
            searchPaused = false
        }
        val searchRequestList = ArrayList<SourceBean>()
        searchRequestList.addAll(ApiConfig.get().getSourceBeanList())
        val home = ApiConfig.get().getHomeSourceBean()
        if (home != null) {
            searchRequestList.remove(home)
            searchRequestList.add(0, home)
        }

        val searchTasks = ArrayList<SearchTask>()
        for (bean in searchRequestList) {
            if (!bean.isSearchable()) continue
            val checkSources = mCheckSources
            if (checkSources != null && !checkSources.containsKey(bean.key)) continue
            searchTasks.add(SearchTask(bean.key, searchTitle, currentSearchToken, isBlockingSearchSource(bean)))
        }
        if (searchTasks.isEmpty()) {
            Toast.makeText(mContext, "没有指定搜索源", Toast.LENGTH_SHORT).show()
            searching = false
            isEmpty = true
            return
        }
        for (task in searchTasks) {
            pendingSearchKeys.add(task.sourceKey)
        }
        allRunCount.set(searchTasks.size)
        totalSearchCount.set(searchTasks.size)
        searchExecutorService = createSearchExecutor()
        searchTimeoutExecutor = Executors.newSingleThreadScheduledExecutor()
        startFastSearchTasks(searchTasks)
        waitingSearchTasks.addAll(searchTasks)
        startNextSearchBatch(currentSearchToken)
    }

    private fun matchSearchResult(name: String?, searchTitle: String?): Boolean {
        if (TextUtils.isEmpty(name) || TextUtils.isEmpty(searchTitle)) return false
        return TextUtils.equals(name?.trim(), searchTitle?.trim())
    }

    private fun isHighMatchSearchResult(video: Movie.Video?): Boolean {
        return video != null && !TextUtils.isEmpty(video.name) && !TextUtils.isEmpty(searchTitle)
                && (video.name?.replace("\\s+".toRegex(), "") ?: "").startsWith(searchTitle.replace("\\s+".toRegex(), ""))
    }

    private fun shouldShowHighMatchResults(): Boolean {
        if (showHighMatchResults || searchResults.isNotEmpty()) return false
        val total = totalSearchCount.get()
        val threshold = Math.min(SEARCH_THREAD_COUNT, total)
        return threshold > 0 && total - allRunCount.get() >= threshold
    }

    private fun addSearchResults(data: List<Movie.Video>?) {
        if (data.isNullOrEmpty()) return
        searching = false
        isEmpty = false
        searchResults.addAll(data)
    }

    private fun searchData(absXml: AbsXml?) {
        if (!isCurrentSearchResult(absXml)) return
        val sourceKey = absXml?.sourceKey ?: ""
        val token = absXml?.searchToken ?: ""
        if (!markSearchFinished(sourceKey, token)) return
        releaseSearchSlotAndStartNext(sourceKey, token)
        val videoList = absXml?.movie?.videoList
        if (videoList != null && videoList.isNotEmpty()) {
            val exactData = ArrayList<Movie.Video>()
            val highData = ArrayList<Movie.Video>()
            for (video in videoList) {
                if (isHighMatchSearchResult(video)) {
                    highMatchVods.add(video)
                    highData.add(video)
                    detailFallbackSearchResults.add(video)
                }
                if (matchSearchResult(video.name, searchTitle)) {
                    exactData.add(video)
                }
            }
            if (showHighMatchResults) {
                addSearchResults(highData)
            } else if (exactData.isNotEmpty()) {
                addSearchResults(exactData)
            }
        }
        if (shouldShowHighMatchResults()) {
            showHighMatchResults = true
            addSearchResults(ArrayList(highMatchVods))
        }
        finishSearchIfDone()
    }

    private fun putDetailFallbackCandidates(bundle: Bundle?, selectedVideo: Movie.Video?) {
        if (bundle == null || selectedVideo == null || TextUtils.isEmpty(selectedVideo.name)) return
        val title = selectedVideo.name?.trim() ?: ""
        val candidates = ArrayList<Movie.Video>()
        val keys = HashSet<String>()
        for (video in detailFallbackSearchResults) {
            if (TextUtils.isEmpty(video.id) || !TextUtils.equals(title, video.name?.trim() ?: "")) continue
            val key = (video.sourceKey ?: "") + "|" + video.id
            if (keys.add(key)) {
                candidates.add(video)
                if (candidates.size >= 20) break
            }
        }
        if (candidates.isNotEmpty()) {
            bundle.putSerializable(DetailScreen.EXTRA_DETAIL_FALLBACK_CANDIDATES, candidates)
        }
    }

    private fun scheduleSearchAdvance(sourceKey: String, searchToken: String) {
        val executor = searchTimeoutExecutor ?: return
        executor.schedule({
            if (!isCurrentSearchToken(searchToken)) return@schedule
            if (isSearchPending(sourceKey, searchToken) && releaseSearchSlot(sourceKey, searchToken)) {
                startNextSearchTask(searchToken)
            }
        }, SEARCH_NEXT_BATCH_SECONDS.toLong(), TimeUnit.SECONDS)
    }

    private fun scheduleSearchTimeout(sourceKey: String, searchToken: String) {
        val executor = searchTimeoutExecutor ?: return
        executor.schedule({
            if (!isCurrentSearchToken(searchToken)) return@schedule
            if (markSearchFinished(sourceKey, searchToken)) {
                releaseSearchSlotAndStartNext(sourceKey, searchToken)
                runOnUiThread { finishSearchIfDone() }
            }
        }, SEARCH_SITE_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
    }

    private fun submitSearchTask(task: SearchTask): Boolean {
        if (!isSearchPending(task.sourceKey, task.searchToken)) return false
        val executor = searchExecutorService
        if (executor == null || executor.isShutdown) return false
        try {
            executor.execute(task)
        } catch (e: RejectedExecutionException) {
            return false
        }
        scheduleSearchAdvance(task.sourceKey, task.searchToken)
        scheduleSearchTimeout(task.sourceKey, task.searchToken)
        return true
    }

    private fun createSearchExecutor(): ExecutorService {
        return ThreadPoolExecutor(0, SEARCH_MAX_THREAD_COUNT, 30L, TimeUnit.SECONDS, SynchronousQueue<Runnable>())
    }

    private fun startNextSearchBatch(searchToken: String) {
        for (i in 0 until SEARCH_THREAD_COUNT) {
            if (!startNextSearchTask(searchToken)) return
        }
    }

    private fun startNextSearchTask(searchToken: String): Boolean {
        if (!isCurrentSearchToken(searchToken)) return false
        val task = takeNextSearchTask(searchToken) ?: return false
        if (!submitSearchTask(task)) {
            startedSearchKeys.remove(task.sourceKey)
            synchronized(waitingSearchTasks) { waitingSearchTasks.add(0, task) }
            return false
        }
        return true
    }

    private fun takeNextSearchTask(searchToken: String): SearchTask? {
        synchronized(waitingSearchTasks) {
            while (waitingSearchTasks.isNotEmpty()) {
                val task = waitingSearchTasks.removeAt(0)
                if (!isSearchPending(task.sourceKey, searchToken) || !startedSearchKeys.add(task.sourceKey)) {
                    continue
                }
                return task
            }
        }
        return null
    }

    private fun resumePausedSearches() {
        if (!searchPaused) return
        searchPaused = false
        val sourceKeys = getPendingSearchKeys()
        if (sourceKeys.isEmpty()) {
            finishSearchIfDone()
            return
        }
        currentSearchToken = searchTokenSeq.incrementAndGet().toString()
        waitingSearchTasks.clear()
        startedSearchKeys.clear()
        releasedSearchKeys.clear()
        for (sourceKey in sourceKeys) {
            val bean = ApiConfig.get().getSource(sourceKey)
            waitingSearchTasks.add(SearchTask(sourceKey, searchTitle, currentSearchToken, isBlockingSearchSource(bean)))
        }
        if (searchExecutorService == null || searchExecutorService?.isShutdown == true) {
            searchExecutorService = createSearchExecutor()
        }
        if (searchTimeoutExecutor == null || searchTimeoutExecutor?.isShutdown == true) {
            searchTimeoutExecutor = Executors.newSingleThreadScheduledExecutor()
        }
        startNextSearchBatch(currentSearchToken)
    }

    private fun pauseSearchTasks() {
        try {
            if (searchExecutorService != null) {
                searchExecutorService?.shutdownNow()
                searchExecutorService = null
                JsLoader.stopAll()
            }
            if (searchTimeoutExecutor != null) {
                searchTimeoutExecutor?.shutdownNow()
                searchTimeoutExecutor = null
            }
            searchPaused = allRunCount.get() > 0
            if (searchPaused) {
                cancel()
                currentSearchToken = ""
            }
        } catch (th: Throwable) {
            th.printStackTrace()
        }
    }

    private fun isCurrentSearchResult(absXml: AbsXml?): Boolean {
        return absXml != null && isCurrentSearchToken(absXml.searchToken)
    }

    private fun isCurrentSearchToken(searchToken: String?): Boolean {
        return !TextUtils.isEmpty(searchToken) && searchToken == currentSearchToken
    }

    private fun markSearchFinished(sourceKey: String, searchToken: String): Boolean {
        if (!isCurrentSearchToken(searchToken)) return false
        synchronized(pendingSearchKeys) {
            if (TextUtils.isEmpty(sourceKey)) return false
            if (!pendingSearchKeys.remove(sourceKey)) return false
            allRunCount.set(pendingSearchKeys.size)
            return true
        }
    }

    private fun releaseSearchSlot(sourceKey: String, searchToken: String): Boolean {
        if (!isCurrentSearchToken(searchToken) || TextUtils.isEmpty(sourceKey)) return false
        return releasedSearchKeys.add(sourceKey)
    }

    private fun releaseSearchSlotAndStartNext(sourceKey: String, searchToken: String) {
        if (releaseSearchSlot(sourceKey, searchToken)) {
            startNextSearchTask(searchToken)
        }
    }

    private fun isSearchPending(sourceKey: String, searchToken: String): Boolean {
        if (!isCurrentSearchToken(searchToken) || TextUtils.isEmpty(sourceKey)) return false
        synchronized(pendingSearchKeys) { return pendingSearchKeys.contains(sourceKey) }
    }

    private fun isBlockingSearchSource(bean: SourceBean?): Boolean {
        return bean == null || bean.getType() == 3
    }

    private fun startFastSearchTasks(tasks: List<SearchTask>) {
        for (task in tasks) {
            if (task.blocking) continue
            if (startedSearchKeys.add(task.sourceKey)) {
                submitDirectSearchTask(task)
            }
        }
    }

    private fun submitDirectSearchTask(task: SearchTask) {
        if (!isSearchPending(task.sourceKey, task.searchToken)) return
        scheduleSearchTimeout(task.sourceKey, task.searchToken)
        try {
            sourceViewModel?.getSearch(task.sourceKey, task.title, task.searchToken)
        } catch (th: Throwable) {
            th.printStackTrace()
            if (markSearchFinished(task.sourceKey, task.searchToken)) {
                finishSearchIfDone()
            }
        }
    }

    private fun getPendingSearchKeys(): List<String> {
        synchronized(pendingSearchKeys) { return ArrayList(pendingSearchKeys) }
    }

    private fun finishSearchIfDone() {
        if (allRunCount.get() > 0) return
        searchPaused = false
        searching = false
        if (searchResults.isEmpty()) {
            isEmpty = true
        }
        cancel()
        if (searchTimeoutExecutor != null) {
            searchTimeoutExecutor?.shutdownNow()
            searchTimeoutExecutor = null
        }
    }

    private inner class SearchTask(
        val sourceKey: String,
        val title: String,
        val searchToken: String,
        val blocking: Boolean
    ) : Runnable {
        override fun run() {
            if (!isSearchPending(sourceKey, searchToken)) return
            try {
                sourceViewModel?.getSearch(sourceKey, title, searchToken)
            } catch (th: Throwable) {
                th.printStackTrace()
                if (markSearchFinished(sourceKey, searchToken)) {
                    runOnUiThread { finishSearchIfDone() }
                }
            }
        }
    }

    private fun cancel() {
        OkGo.getInstance().cancelTag("search")
    }

    override fun onDestroy() {
        super.onDestroy()
        cancel()
        try {
            if (searchExecutorService != null) {
                searchExecutorService?.shutdownNow()
                searchExecutorService = null
                JsLoader.stopAll()
            }
            if (searchTimeoutExecutor != null) {
                searchTimeoutExecutor?.shutdownNow()
                searchTimeoutExecutor = null
            }
        } catch (th: Throwable) {
            th.printStackTrace()
        }
        EventBus.getDefault().unregister(this)
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun SearchScreenCompose() {
        val isTv = ScreenUtils.isTv(this)
        val keyboardController = LocalSoftwareKeyboardController.current
        val firstKeyFocus = remember { FocusRequester() }
        val inputFocus = remember { FocusRequester() }

        LaunchedEffect(isTv, showingResults) {
            if (!showingResults) {
                runCatching {
                    if (isTv) firstKeyFocus.requestFocus() else inputFocus.requestFocus()
                }
            }
        }

        val onKeyTap: (String) -> Unit = { key ->
            when (key) {
                "远程搜索" -> {
                    remoteDialog?.dismiss()
                    remoteDialog = RemoteDialog(this@SearchScreen).also { it.show() }
                }
                "删除" -> {
                    if (queryText.isNotEmpty()) {
                        val next = queryText.dropLast(1)
                        queryText = next
                        if (next.isEmpty()) {
                            if (showingResults) resetSearchResults()
                            restoreHotWords()
                        } else {
                            loadRec(next)
                        }
                    } else if (showingResults) {
                        resetSearchResults()
                    }
                }
                else -> {
                    val next = queryText + key
                    queryText = next
                    if (showingResults) showingResults = false
                    loadRec(next)
                }
            }
        }

        if (isTv) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FBoxColors.Bg)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // Left column: TV on-screen keyboard + QR push card
                Column(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FBoxFocusableSurface(
                            onClick = { onKeyTap("远程搜索") },
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .focusRequester(firstKeyFocus),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "远程搜索",
                                color = FBoxColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        FBoxFocusableSurface(
                            onClick = { onKeyTap("删除") },
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "删除",
                                color = FBoxColors.Danger,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // 6x6 A-Z, 1-9, 0 keypad
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KEYBOARD_KEYS.chunked(6).forEach { rowKeys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowKeys.forEach { k ->
                                    FBoxFocusableSurface(
                                        onClick = { onKeyTap(k) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = k,
                                            color = FBoxColors.TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // QR push card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FBoxColors.Card)
                            .border(1.dp, FBoxColors.Border, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val qr = remoteQrBitmap
                        if (qr != null && !qr.isRecycled) {
                            Image(
                                bitmap = qr.asImageBitmap(),
                                contentDescription = "远程搜索二维码",
                                modifier = Modifier
                                    .size(82.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .padding(4.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "手机扫码推送搜索",
                                color = FBoxColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = remoteAddress.ifEmpty { "远程搜索服务启动中..." },
                                color = FBoxColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Right column: Search bar + suggestions/results
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SearchTopBar(
                        isTv = true,
                        query = queryText,
                        inputFocus = inputFocus,
                        onQueryChange = { next ->
                            queryText = next
                            if (next.isEmpty()) restoreHotWords() else loadRec(next)
                        },
                        onSearch = {
                            keyboardController?.hide()
                            startSearch(queryText)
                        },
                        onClear = {
                            resetSearchResults()
                            queryText = ""
                            restoreHotWords()
                        },
                        onBack = { onBackPressed() },
                        onFilterSources = { openSearchSourceFilter() }
                    )

                    SearchMainContent(isTv = true)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FBoxColors.Bg)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SearchTopBar(
                    isTv = false,
                    query = queryText,
                    inputFocus = inputFocus,
                    onQueryChange = { next ->
                        queryText = next
                        if (next.isEmpty()) restoreHotWords() else loadRec(next)
                    },
                    onSearch = {
                        keyboardController?.hide()
                        startSearch(queryText)
                    },
                    onClear = {
                        resetSearchResults()
                        queryText = ""
                        restoreHotWords()
                    },
                    onBack = { onBackPressed() },
                    onFilterSources = { openSearchSourceFilter() }
                )

                SearchMainContent(isTv = false)
            }
        }
    }

    @Composable
    private fun SearchTopBar(
        isTv: Boolean,
        query: String,
        inputFocus: FocusRequester,
        onQueryChange: (String) -> Unit,
        onSearch: () -> Unit,
        onClear: () -> Unit,
        onBack: () -> Unit,
        onFilterSources: () -> Unit
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isTv) {
                FBoxFocusableSurface(
                    onClick = onBack,
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(text = "←", color = FBoxColors.TextPrimary, fontSize = 18.sp)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FBoxColors.Surface)
                    .border(1.dp, FBoxColors.Border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "输入片名、主演或首字母搜索",
                        color = FBoxColors.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = FBoxColors.TextPrimary,
                        fontSize = 15.sp
                    ),
                    cursorBrush = SolidColor(FBoxColors.BorderFocused),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inputFocus)
                )
            }

            if (query.isNotEmpty()) {
                FBoxFocusableSurface(
                    onClick = onClear,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "清空",
                        color = FBoxColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            FBoxFocusableSurface(
                onClick = onSearch,
                selected = true,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "搜索",
                    color = FBoxColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            FBoxFocusableSurface(
                onClick = onFilterSources,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "搜索源",
                    color = FBoxColors.TextPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun SearchMainContent(isTv: Boolean) {
        if (showingResults && !aggregateSearchMode) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    searching && searchResults.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = FBoxColors.BorderFocused)
                            Text("正在搜索...", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                        }
                    }
                    isEmpty && searchResults.isEmpty() -> {
                        Text(
                            text = "未找到相关影片",
                            color = FBoxColors.TextSecondary,
                            fontSize = 15.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    else -> {
                        val isPosterMode = Hawk.get(HawkConfig.SEARCH_VIEW, 0) != 0
                        if (!isPosterMode) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(searchResults, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { video ->
                                    SearchResultListRow(video = video, onClick = { openSearchVideo(video) })
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(if (isTv) 4 else 3),
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(searchResults, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { video ->
                                    SearchResultPosterCard(video = video, onClick = { openSearchVideo(video) })
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // History section
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "搜索历史",
                            color = FBoxColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (historyWords.isNotEmpty()) {
                            FBoxFocusableSurface(
                                onClick = {
                                    HistoryHelper.clearSearchHistory()
                                    refreshSearchHistoryWords()
                                    Toast.makeText(mContext, "已清空搜索历史", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "清空",
                                    color = FBoxColors.Danger,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (historyWords.isEmpty()) {
                        Text(
                            text = "暂无搜索历史",
                            color = FBoxColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            historyWords.forEach { word ->
                                FBoxFocusableSurface(
                                    onClick = { startSearch(word) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = word,
                                        color = FBoxColors.TextPrimary,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Hot / Suggested words section
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = wordHeader,
                        color = FBoxColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val cols = if (isTv) 3 else 2
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        hotWords.chunked(cols).forEach { rowWords ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowWords.forEach { word ->
                                    FBoxFocusableSurface(
                                        onClick = { startSearch(word) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = word,
                                            color = FBoxColors.TextPrimary,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        )
                                    }
                                }
                                repeat(cols - rowWords.size) {
                                    Spacer(modifier = Modifier.weight(1f))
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
internal fun SearchResultListRow(
    video: Movie.Video,
    onClick: () -> Unit
) {
    val sourceName = remember(video.sourceKey) {
        ApiConfig.get().getSource(video.sourceKey)?.name ?: ""
    }
    val subtitle = remember(sourceName, video.type, video.note) {
        listOfNotNull(
            sourceName.takeIf { it.isNotEmpty() },
            video.type?.takeIf { it.isNotEmpty() },
            video.note?.takeIf { it.isNotEmpty() }
        ).joinToString(" · ")
    }
    FBoxFocusableSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    color = FBoxColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SearchResultPosterCard(
    video: Movie.Video,
    onClick: () -> Unit
) {
    val sourceName = remember(video.sourceKey) {
        ApiConfig.get().getSource(video.sourceKey)?.name ?: ""
    }
    FBoxFocusableSurface(
        onClick = onClick,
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
                if (sourceName.isNotEmpty()) {
                    Text(
                        text = sourceName,
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
