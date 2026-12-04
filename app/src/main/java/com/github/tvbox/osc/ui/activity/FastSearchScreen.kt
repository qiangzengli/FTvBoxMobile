package com.github.tvbox.osc.ui.activity

import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.text.TextUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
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
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.SearchHelper
import com.github.tvbox.osc.viewmodel.SourceViewModel
import com.lzy.okgo.OkGo
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashSet
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class FastSearchScreen : ScreenController() {

    companion object {
        private const val SEARCH_THREAD_COUNT = 6
        private val SEARCH_MAX_THREAD_COUNT =
            if (Build.VERSION.SDK_INT >= 35) 24 else if (Build.VERSION.SDK_INT >= 30) 18 else 12
        private const val SEARCH_PUMP_SECONDS = 2
        private const val SEARCH_NEXT_BATCH_SECONDS = 3
        private const val SEARCH_SITE_TIMEOUT_SECONDS = 15
        private const val SEARCH_ALL_NAME = "全部"
    }

    var sourceViewModel: SourceViewModel? = null
    private var searchTitle = ""
    private var spNames: HashMap<String, String>? = null
    private var searchFilterKey = ""
    private var resultVods: HashMap<String, ArrayList<Movie.Video>>? = null
    private val highMatchVods = ArrayList<Movie.Video>()
    private var showHighMatchResults = false
    private val quickSearchWord = ArrayList<String>()
    private val wordListNames = HashSet<String>()
    private var mCheckSources: HashMap<String, String>? = null

    // Compose states
    private var statusFirstLine by mutableStateOf("准备搜索")
    private var statusSecondLine by mutableStateOf("结果 0")
    private var searching by mutableStateOf(true)
    private var isEmpty by mutableStateOf(false)
    private var selectedWordName by mutableStateOf(SEARCH_ALL_NAME)
    private var isFilterMode by mutableStateOf(false)
    private val sourceTabs = mutableStateListOf<String>()
    private val splitWords = mutableStateListOf<String>()
    private val mainResults = mutableStateListOf<Movie.Video>()
    private val filteredResults = mutableStateListOf<Movie.Video>()

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): @Composable () -> Unit = {
        FastSearchScreenCompose()
    }

    override fun init() {
        spNames = HashMap()
        resultVods = HashMap()
        EventBus.getDefault().register(this)
        initViewModel()
        initData()
    }

    override fun onResume() {
        super.onResume()
        if (searchPaused) {
            resumePausedSearches()
        }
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
            if (folderFilterMode) {
                isFilterMode = true
                filteredResults.clear()
                filteredResults.addAll(videoList)
            } else {
                isFilterMode = false
                mainResults.clear()
                mainResults.addAll(videoList)
            }
        })
    }

    private fun openSearchVideo(video: Movie.Video, filterMode: Boolean) {
        pauseSearchTasks()
        if (TextUtils.equals("folder", video.tag)) {
            val list = if (filterMode) ArrayList(filteredResults) else ArrayList(mainResults)
            folderHistory.add(list)
            folderHistoryFilter.add(filterMode)
            folderHistorySiteKeys.add(getSelectedSearchSiteKey())
            folderFilterMode = filterMode
            folderLoading = true
            searching = true
            sourceViewModel?.getList(video.sourceKey ?: "", video.id ?: "")
            return
        }
        val bundle = Bundle().apply {
            putString("id", video.id)
            putString("sourceKey", video.sourceKey)
            putString("title", video.name)
            putString("picture", video.pic)
        }
        putDetailFallbackCandidates(bundle, video)
        jumpActivity(DetailScreen::class.java, bundle)
    }

    override fun onBackPressed() {
        if (folderHistory.isNotEmpty()) {
            val currentSiteKey = getSelectedSearchSiteKey()
            val folderSiteKey = folderHistorySiteKeys[folderHistorySiteKeys.size - 1]
            if (!TextUtils.equals(currentSiteKey, folderSiteKey)) {
                folderLoading = false
                folderHistory.clear()
                folderHistoryFilter.clear()
                folderHistorySiteKeys.clear()
                super.onBackPressed()
                return
            }
            folderLoading = false
            searching = false
            val previous = folderHistory.removeAt(folderHistory.size - 1)
            val filterMode = folderHistoryFilter.removeAt(folderHistoryFilter.size - 1)
            folderHistorySiteKeys.removeAt(folderHistorySiteKeys.size - 1)
            folderFilterMode = filterMode
            isEmpty = previous.isEmpty()
            if (filterMode) {
                isFilterMode = true
                filteredResults.clear()
                filteredResults.addAll(previous)
            } else {
                isFilterMode = false
                mainResults.clear()
                mainResults.addAll(previous)
            }
            return
        }
        super.onBackPressed()
    }

    private fun getSelectedSearchSiteKey(): String {
        if (TextUtils.isEmpty(selectedWordName) || TextUtils.equals(selectedWordName, SEARCH_ALL_NAME)) {
            return SEARCH_ALL_NAME
        }
        val key = spNames?.get(selectedWordName)
        return if (TextUtils.isEmpty(key)) selectedWordName else (key ?: "")
    }

    private fun filterResult(spName: String?) {
        if (spName.isNullOrEmpty()) return
        selectedWordName = spName
        if (TextUtils.equals(spName, SEARCH_ALL_NAME)) {
            isFilterMode = false
            searchFilterKey = ""
            return
        }
        isFilterMode = true
        val key = spNames?.get(spName)
        if (key.isNullOrEmpty()) return
        if (TextUtils.equals(searchFilterKey, key)) return
        searchFilterKey = key
        val list = resultVods?.get(key) ?: ArrayList()
        filteredResults.clear()
        filteredResults.addAll(list)
    }

    private fun selectWord(spName: String?) {
        if (spName.isNullOrEmpty() || TextUtils.equals(selectedWordName, spName)) return
        filterResult(spName)
    }

    private fun setWordListData(data: List<String>) {
        wordListNames.clear()
        wordListNames.addAll(data)
        sourceTabs.clear()
        sourceTabs.addAll(data)
    }

    private fun addWordListDataIfAbsent(name: String?) {
        if (name.isNullOrEmpty() || !wordListNames.add(name)) return
        if (!sourceTabs.contains(name)) {
            sourceTabs.add(name)
        }
    }

    private fun fenci() {
        if (quickSearchWord.isNotEmpty()) return
        quickSearchWord.addAll(SearchHelper.splitWords(searchTitle))
        val words = ArrayList(LinkedHashSet(quickSearchWord))
        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH_WORD, words))
    }

    private fun initData() {
        searching = true
        withVodConfig { startInitialSearch() }
    }

    private fun startInitialSearch() {
        initCheckedSourcesForSearch()
        val intent = intent
        if (intent != null && intent.hasExtra("title")) {
            val title = intent.getStringExtra("title") ?: ""
            searching = true
            search(title)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun server(event: ServerEvent) {
        if (event.type == ServerEvent.SERVER_SEARCH) {
            val title = event.obj as? String ?: ""
            searching = true
            search(title)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_SEARCH_RESULT) {
            try {
                searchData(event.obj as? AbsXml)
            } catch (e: Exception) {
                searchData(null)
            }
        } else if (event.type == RefreshEvent.TYPE_QUICK_SEARCH_WORD) {
            @Suppress("UNCHECKED_CAST")
            val data = event.obj as? List<String>
            if (data != null) {
                splitWords.clear()
                splitWords.addAll(data)
            }
        }
        updateSearchStatus()
    }

    private fun initCheckedSourcesForSearch() {
        mCheckSources = SearchHelper.getSourcesForSearch()
    }

    private fun search(title: String) {
        cancel()
        searching = true
        isEmpty = false
        this.searchTitle = title
        quickSearchWord.clear()
        fenci()
        mainResults.clear()
        filteredResults.clear()
        selectedWordName = ""
        filterResult(SEARCH_ALL_NAME)
        resultVods?.clear()
        highMatchVods.clear()
        showHighMatchResults = false
        searchFilterKey = ""
        isFilterMode = false
        spNames?.clear()
        totalSearchCount.set(0)
        timedOutSearchCount.set(0)
        updateSearchStatus()

        HistoryHelper.setSearchHistory(title)
        searchResult()
    }

    private var searchExecutorService: ExecutorService? = null
    private var searchTimeoutExecutor: ScheduledExecutorService? = null
    private val allRunCount = AtomicInteger(0)
    private val pendingSearchKeys: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())
    private val waitingSearchTasks: MutableList<SearchTask> = Collections.synchronizedList(ArrayList<SearchTask>())
    private val startedSearchKeys: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())
    private val releasedSearchKeys: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())
    private var startedSearchCountOffset = 0
    private val searchTokenSeq = AtomicInteger(0)
    private val totalSearchCount = AtomicInteger(0)
    private val timedOutSearchCount = AtomicInteger(0)
    private var currentSearchToken = ""
    private var searchPaused = false
    private val detailFallbackSearchResults = ArrayList<Movie.Video>()
    private var folderFilterMode = false
    private val folderHistory = ArrayList<List<Movie.Video>>()
    private val folderHistoryFilter = ArrayList<Boolean>()
    private val folderHistorySiteKeys = ArrayList<String>()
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
            mainResults.clear()
            filteredResults.clear()
            allRunCount.set(0)
            pendingSearchKeys.clear()
            waitingSearchTasks.clear()
            startedSearchKeys.clear()
            releasedSearchKeys.clear()
            startedSearchCountOffset = 0
            currentSearchToken = searchTokenSeq.incrementAndGet().toString()
            searchPaused = false
            totalSearchCount.set(0)
            timedOutSearchCount.set(0)
            detailFallbackSearchResults.clear()
            folderHistory.clear()
            folderHistoryFilter.clear()
            folderHistorySiteKeys.clear()
            updateSearchStatus()
        }
        val searchRequestList = ArrayList<SourceBean>()
        searchRequestList.addAll(ApiConfig.get().getSourceBeanList())
        val home = ApiConfig.get().getHomeSourceBean()
        if (home != null) {
            searchRequestList.remove(home)
            searchRequestList.add(0, home)
        }

        val fastSearchTasks = ArrayList<SearchTask>()
        val blockingSearchTasks = ArrayList<SearchTask>()
        val hots = ArrayList<String>()
        hots.add(SEARCH_ALL_NAME)
        setWordListData(hots)

        for (bean in searchRequestList) {
            if (!bean.isSearchable()) continue
            val checkSources = mCheckSources
            if (checkSources != null && !checkSources.containsKey(bean.key)) continue
            val task = SearchTask(bean.key, searchTitle, currentSearchToken, isBlockingSearchSource(bean))
            if (task.blocking) {
                blockingSearchTasks.add(task)
            } else {
                fastSearchTasks.add(task)
            }
            spNames?.put(bean.name, bean.key)
        }
        val searchTasks = ArrayList<SearchTask>()
        searchTasks.addAll(fastSearchTasks)
        searchTasks.addAll(blockingSearchTasks)

        if (searchTasks.isEmpty()) {
            searching = false
            isEmpty = true
            setSearchStatusText("无搜索源", "结果 0")
            return
        }
        for (task in searchTasks) {
            pendingSearchKeys.add(task.sourceKey)
        }
        allRunCount.set(searchTasks.size)
        totalSearchCount.set(searchTasks.size)
        updateSearchStatus()
        searchExecutorService = createSearchExecutor()
        searchTimeoutExecutor = Executors.newSingleThreadScheduledExecutor()
        waitingSearchTasks.addAll(searchTasks)
        startNextSearchBatch(currentSearchToken)
        startSearchPump(currentSearchToken)
        updateSearchStatus()
    }

    private fun addWordAdapterIfNeed(key: String): String {
        return try {
            var name = ""
            val namesMap = spNames
            if (namesMap != null) {
                for (n in namesMap.keys) {
                    if (TextUtils.equals(namesMap[n], key)) {
                        name = n
                    }
                }
            }
            if (TextUtils.isEmpty(name)) return key
            addWordListDataIfAbsent(name)
            key
        } catch (e: Exception) {
            key
        }
    }

    private fun matchSearchResult(name: String?, searchTitle: String?): Boolean {
        if (TextUtils.isEmpty(name) || TextUtils.isEmpty(searchTitle)) return false
        val title = searchTitle?.trim() ?: ""
        val arr = title.split("\\s+".toRegex())
        var matchNum = 0
        for (one in arr) {
            if (name?.contains(one) == true) matchNum++
        }
        return matchNum == arr.size
    }

    private fun isExactSearchResult(video: Movie.Video?): Boolean {
        return video != null && !TextUtils.isEmpty(video.name) && !TextUtils.isEmpty(searchTitle)
                && TextUtils.equals(video.name?.trim(), searchTitle.trim())
    }

    private fun isHighMatchSearchResult(video: Movie.Video?): Boolean {
        return video != null && !TextUtils.isEmpty(video.name) && !TextUtils.isEmpty(searchTitle)
                && (video.name?.replace("\\s+".toRegex(), "") ?: "").startsWith(searchTitle.replace("\\s+".toRegex(), ""))
    }

    private fun shouldShowHighMatchResults(): Boolean {
        if (showHighMatchResults || mainResults.isNotEmpty()) return false
        val total = totalSearchCount.get()
        val threshold = Math.min(SEARCH_THREAD_COUNT, total)
        return threshold > 0 && total - allRunCount.get() >= threshold
    }

    private fun addMainSearchResults(data: List<Movie.Video>?) {
        if (data.isNullOrEmpty()) return
        searching = false
        isEmpty = false
        mainResults.addAll(data)
    }

    private fun searchData(absXml: AbsXml?) {
        if (!isCurrentSearchResult(absXml)) return
        val sourceKey = absXml?.sourceKey ?: ""
        val token = absXml?.searchToken ?: ""
        if (!markSearchFinished(sourceKey, token)) return
        releaseSearchSlotAndStartNext(sourceKey, token)
        var lastSourceKey = ""
        val exactData = ArrayList<Movie.Video>()
        val highData = ArrayList<Movie.Video>()

        val videoList = absXml?.movie?.videoList
        if (videoList != null && videoList.isNotEmpty()) {
            for (video in videoList) {
                if (!matchSearchResult(video.name, searchTitle)) continue
                detailFallbackSearchResults.add(video)
                val vods = resultVods
                if (vods != null) {
                    val key = video.sourceKey ?: ""
                    if (!vods.containsKey(key)) {
                        vods[key] = ArrayList()
                    }
                    vods[key]?.add(video)
                    if (isFilterMode && TextUtils.equals(searchFilterKey, key)) {
                        filteredResults.add(video)
                    }
                }
                if (isHighMatchSearchResult(video)) {
                    highMatchVods.add(video)
                    highData.add(video)
                }
                if (isExactSearchResult(video)) {
                    exactData.add(video)
                }
                if (!TextUtils.equals(video.sourceKey, lastSourceKey)) {
                    lastSourceKey = addWordAdapterIfNeed(video.sourceKey ?: "")
                }
            }
        }

        if (showHighMatchResults) {
            addMainSearchResults(highData)
        } else if (exactData.isNotEmpty()) {
            addMainSearchResults(exactData)
        } else if (shouldShowHighMatchResults()) {
            showHighMatchResults = true
            addMainSearchResults(ArrayList(highMatchVods))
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

    private fun startSearchPump(searchToken: String) {
        val executor = searchTimeoutExecutor ?: return
        executor.scheduleWithFixedDelay({
            try {
                if (!isCurrentSearchToken(searchToken) || allRunCount.get() <= 0) return@scheduleWithFixedDelay
                if (getWaitingSearchCount() > 0) {
                    startNextSearchBatch(searchToken)
                    updateSearchStatusOnUiThread()
                }
            } catch (th: Throwable) {
                th.printStackTrace()
            }
        }, SEARCH_PUMP_SECONDS.toLong(), SEARCH_PUMP_SECONDS.toLong(), TimeUnit.SECONDS)
    }

    private fun updateSearchStatusOnUiThread() {
        runOnUiThread { updateSearchStatus() }
    }

    private fun scheduleSearchTimeout(sourceKey: String, searchToken: String) {
        val executor = searchTimeoutExecutor ?: return
        executor.schedule({
            if (!isCurrentSearchToken(searchToken)) return@schedule
            if (markSearchFinished(sourceKey, searchToken)) {
                timedOutSearchCount.incrementAndGet()
                releaseSearchSlotAndStartNext(sourceKey, searchToken)
                runOnUiThread {
                    updateSearchStatus()
                    finishSearchIfDone()
                }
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
        updateSearchStatusOnUiThread()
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
        startedSearchCountOffset = Math.max(0, totalSearchCount.get() - allRunCount.get())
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
        startSearchPump(currentSearchToken)
        updateSearchStatus()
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
            updateSearchStatus()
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

    private fun getPendingSearchKeys(): List<String> {
        synchronized(pendingSearchKeys) { return ArrayList(pendingSearchKeys) }
    }

    private fun getWaitingSearchCount(): Int {
        synchronized(waitingSearchTasks) { return waitingSearchTasks.size }
    }

    private fun finishSearchIfDone() {
        if (allRunCount.get() > 0) return
        searchPaused = false
        searching = false
        updateSearchStatus()
        if (mainResults.isEmpty() && (resultVods?.isEmpty() != false)) {
            isEmpty = true
        }
        cancel()
        if (searchTimeoutExecutor != null) {
            searchTimeoutExecutor?.shutdownNow()
            searchTimeoutExecutor = null
        }
    }

    private fun getStartedSearchCount(): Int {
        synchronized(startedSearchKeys) {
            return startedSearchCountOffset + startedSearchKeys.size
        }
    }

    private fun updateSearchStatus() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            updateSearchStatusOnUiThread()
            return
        }
        val total = totalSearchCount.get()
        val pending = allRunCount.get()
        val finished = Math.max(0, total - pending)
        val started = Math.min(total, getStartedSearchCount())
        val results = mainResults.size
        val timeouts = timedOutSearchCount.get()

        val firstLine: String
        var secondLine: String
        if (total <= 0) {
            firstLine = "准备搜索"
            secondLine = "结果 0"
        } else if (searchPaused && pending > 0) {
            firstLine = "已暂停 $finished/$total"
            secondLine = "结果 $results · 待 $pending"
        } else if (pending <= 0) {
            firstLine = "搜索完成 $results"
            secondLine = "源 $total/$total"
            if (timeouts > 0) secondLine += " · 超时 $timeouts"
        } else if (started >= total) {
            firstLine = if (finished > 0) "等慢源 $pending" else "等待返回 $pending"
            secondLine = "结果 $results · 完成 $finished/$total"
        } else {
            firstLine = "搜源 $started/$total"
            secondLine = "结果 $results · 待 $pending"
        }
        setSearchStatusText(firstLine, secondLine)
    }

    private fun setSearchStatusText(firstLine: String, secondLine: String) {
        statusFirstLine = firstLine
        statusSecondLine = secondLine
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
                    runOnUiThread {
                        updateSearchStatus()
                        finishSearchIfDone()
                    }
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

    @Composable
    private fun FastSearchScreenCompose() {
        val isTv = ScreenUtils.isTv(this)
        val firstTabFocus = remember { FocusRequester() }

        LaunchedEffect(sourceTabs.size) {
            if (isTv && sourceTabs.isNotEmpty()) {
                runCatching { firstTabFocus.requestFocus() }
            }
        }

        val activeList = if (isFilterMode) filteredResults else mainResults

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FBoxColors.Bg)
                .then(if (isTv) Modifier.padding(20.dp) else Modifier.statusBarsPadding().padding(14.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Back (mobile) + status + fenci split words
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isTv) {
                    FBoxFocusableSurface(
                        onClick = { onBackPressed() },
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(text = "←", color = FBoxColors.TextPrimary, fontSize = 18.sp)
                    }
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(FBoxColors.Card)
                        .border(1.dp, FBoxColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = statusFirstLine,
                        color = FBoxColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = statusSecondLine,
                        color = FBoxColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }

                if (splitWords.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(splitWords, key = { it }) { word ->
                            FBoxFocusableSurface(
                                onClick = { search(word) },
                                selected = word == searchTitle,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = word,
                                    color = FBoxColors.TextPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isTv) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left vertical source filter sidebar
                    LazyColumn(
                        modifier = Modifier
                            .width(190.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(sourceTabs.size, key = { idx -> sourceTabs[idx] }) { idx ->
                            val name = sourceTabs[idx]
                            FBoxFocusableSurface(
                                onClick = { selectWord(name) },
                                selected = name == selectedWordName,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .then(if (idx == 0) Modifier.focusRequester(firstTabFocus) else Modifier),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = name,
                                    color = FBoxColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (name == selectedWordName) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }
                    }

                    // Right results area
                    FastSearchResultsPane(
                        isTv = true,
                        results = activeList,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                // Mobile horizontal source chip strip
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sourceTabs, key = { it }) { name ->
                        FBoxFocusableSurface(
                            onClick = { selectWord(name) },
                            selected = name == selectedWordName,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = name,
                                color = FBoxColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (name == selectedWordName) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                FastSearchResultsPane(
                    isTv = false,
                    results = activeList,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }

    @Composable
    private fun FastSearchResultsPane(
        isTv: Boolean,
        results: List<Movie.Video>,
        modifier: Modifier = Modifier
    ) {
        Box(modifier = modifier) {
            when {
                searching && results.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = FBoxColors.BorderFocused)
                        Text("正在聚合搜索...", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                    }
                }
                isEmpty && results.isEmpty() -> {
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
                            items(results, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { video ->
                                SearchResultListRow(
                                    video = video,
                                    onClick = { openSearchVideo(video, isFilterMode) }
                                )
                            }
                        }
                    } else {
                        val cols = if (isTv) 4 else if (isPhonePortrait()) 3 else 4
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(cols),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(results, key = { "${it.sourceKey}|${it.id}|${it.name}" }) { video ->
                                SearchResultPosterCard(
                                    video = video,
                                    onClick = { openSearchVideo(video, isFilterMode) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
