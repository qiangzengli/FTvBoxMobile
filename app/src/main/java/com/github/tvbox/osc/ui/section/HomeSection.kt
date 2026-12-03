package com.github.tvbox.osc.ui.section

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.animation.BounceInterpolator
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import com.chad.library.adapter.base.BaseQuickAdapter
import com.fbox.mobile.LocalVideos
import com.fbox.mobile.MobileSheets
import com.fbox.mobile.auth.MobileConfigAuth
import com.github.tvbox.osc.R
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenSection
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.activity.CollectionScreen
import com.github.tvbox.osc.ui.activity.DetailScreen
import com.github.tvbox.osc.ui.activity.FastSearchScreen
import com.github.tvbox.osc.ui.activity.HistoryScreen
import com.github.tvbox.osc.ui.activity.HomeScreen
import com.github.tvbox.osc.ui.activity.LiveScreen
import com.github.tvbox.osc.ui.activity.LocalFileScreen
import com.github.tvbox.osc.ui.activity.PushScreen
import com.github.tvbox.osc.ui.activity.SearchScreen
import com.github.tvbox.osc.ui.activity.SettingsScreen
import com.github.tvbox.osc.ui.adapter.HomeHotVodAdapter
import com.github.tvbox.osc.util.FastClickCheckUtil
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
import com.owen.tvrecyclerview.widget.TvRecyclerView
import com.owen.tvrecyclerview.widget.V7GridLayoutManager
import com.owen.tvrecyclerview.widget.V7LinearLayoutManager
import me.jessyan.autosize.utils.AutoSizeUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.ArrayList
import java.util.Calendar

/**
 * @author pj567
 * @date :2021/3/9
 * @description:
 */
class HomeSection : ScreenSection(), View.OnClickListener {
    private val localVideoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (ignored: SecurityException) {
        }
        startActivity(LocalVideos.intent(requireContext(), uri))
    }

    private var tvLive: LinearLayout? = null
    private var tvSearch: LinearLayout? = null
    private var tvSetting: LinearLayout? = null
    private var tvHistory: LinearLayout? = null
    private var tvCollect: LinearLayout? = null
    private var tvPush: LinearLayout? = null
    private var homeSourceRec: List<Movie.Video>? = null
    private var sourceViewModel: SourceViewModel? = null
    private var style: ImgUtil.Style? = null

    companion object {
        private const val REQUEST_LOCAL_VIDEO = 1001

        @JvmField
        var homeHotVodAdapter: HomeHotVodAdapter? = null

        @JvmField
        var tvHotList: TvRecyclerView? = null

        @JvmStatic
        fun newInstance(): HomeSection {
            return HomeSection()
        }

        @JvmStatic
        fun newInstance(recVod: List<Movie.Video>?): HomeSection {
            return HomeSection().setArguments(recVod)
        }
    }

    fun setArguments(recVod: List<Movie.Video>?): HomeSection {
        this.homeSourceRec = recVod
        return this
    }

    override fun onFragmentResume() {
        super.onFragmentResume()
        updateHomeLayout()
        if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2) {
            val allVodRecord = RoomDataManger.getAllVodRecord(20)
            val vodList = ArrayList<Movie.Video>()
            for (vodInfo in allVodRecord) {
                val vod = Movie.Video().apply {
                    id = vodInfo.id
                    sourceKey = vodInfo.sourceKey
                    name = vodInfo.name
                    pic = vodInfo.pic
                    if (vodInfo.playNote != null && vodInfo.playNote.isNotEmpty()) {
                        note = "上次看到" + vodInfo.playNote
                    }
                }
                vodList.add(vod)
            }
            homeHotVodAdapter?.setNewData(vodList)
        }
    }

    private fun updateHomeLayout() {
        val list = findViewById<TvRecyclerView>(R.id.tvHotList) ?: return
        val ctx = requireContext()
        val isTv = ScreenUtils.isTv(ctx)
        val multiColumn = Hawk.get(HawkConfig.HOME_REC_STYLE, false)
        val hasSourceRecStyle = style != null && Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1
        val spanCount = when {
            !multiColumn -> 1
            isTv -> {
                var count = if (isBaseOnWidth) 5 else 6
                if (hasSourceRecStyle && style?.type != "list") {
                    count = Math.max(2, ImgUtil.spanCountByStyle(style, count))
                }
                count
            }
            requireActivity().isPhonePortrait() -> {
                var count = 3
                if (hasSourceRecStyle) {
                    count = ImgUtil.spanCountByStyle(style, count).coerceIn(1, 3)
                }
                count
            }
            else -> {
                var count = if (isBaseOnWidth) 5 else 6
                if (hasSourceRecStyle) {
                    count = ImgUtil.spanCountByStyle(style, count)
                }
                count
            }
        }
        list.visibility = View.VISIBLE
        list.setHasFixedSize(false)
        val existingLayoutManager = list.layoutManager as? V7GridLayoutManager
        if (existingLayoutManager == null || existingLayoutManager.spanCount != spanCount) {
            list.layoutManager = V7GridLayoutManager(ctx, spanCount)
        }
        val padding = if (isTv) AutoSizeUtils.mm2px(ctx, 12f) else MobileSheets.dp(ctx, 8f)
        list.setPadding(padding, padding, padding, padding)
        (list.adapter as? HomeHotVodAdapter)?.setListMode(spanCount == 1)
    }

    override fun getLayoutResID(): Int {
        return R.layout.fragment_user
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val hotList: TvRecyclerView? = view.findViewById(R.id.tvHotList)
        if (hotList != null && hotList.layoutManager == null) {
            val ctx = context ?: return
            hotList.layoutManager = V7LinearLayoutManager(ctx, V7LinearLayoutManager.VERTICAL, false)
        }
    }

    private fun jumpSearch(vod: Movie.Video) {
        val ctx = context ?: return
        val newIntent = if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) {
            com.github.tvbox.osc.ui.activity.ScreenIntents.create(ctx, FastSearchScreen::class.java)
        } else {
            com.github.tvbox.osc.ui.activity.ScreenIntents.create(ctx, SearchScreen::class.java)
        }
        newIntent.putExtra("title", vod.name)
        newIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        mActivity?.startActivity(newIntent)
    }

    override fun init() {
        EventBus.getDefault().register(this)
        sourceViewModel = ViewModelProvider(this).get(SourceViewModel::class.java)
        tvLive = findViewById(R.id.tvLive)
        tvSearch = findViewById(R.id.tvSearch)
        tvSetting = findViewById(R.id.tvSetting)
        tvCollect = findViewById(R.id.tvFavorite)
        tvHistory = findViewById(R.id.tvHistory)
        tvPush = findViewById(R.id.tvPush)
        val ctx = context ?: requireContext()
        val isTv = ScreenUtils.isTv(ctx)
        val upToSortListener = View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP && event.action == KeyEvent.ACTION_DOWN) {
                (mActivity as? HomeScreen)?.focusCurrentSortTab() == true
            } else {
                false
            }
        }
        val localFiles = findViewById<View>(R.id.mobileLocal)
        for (button in listOfNotNull(tvLive, tvSearch, tvSetting, tvHistory, tvPush, tvCollect, localFiles)) {
            button.setOnClickListener(this)
            button.onFocusChangeListener = focusChangeListener
            if (isTv) {
                button.setOnKeyListener(upToSortListener)
                button.nextFocusDownId = R.id.tvHotList
            }
        }
        localFiles?.setOnClickListener {
            if (isTv) {
                openLocalVideoBrowser()
            } else {
                try {
                    localVideoPicker.launch(arrayOf("video/*"))
                } catch (_: ActivityNotFoundException) {
                    openLocalVideoBrowser()
                }
            }
        }
        tvHotList = findViewById(R.id.tvHotList)
        tvHotList?.isNestedScrollingEnabled = !isTv
        if (isTv) {
            val spacing = AutoSizeUtils.mm2px(ctx, 10f)
            tvHotList?.setSpacingWithMargins(spacing, spacing)
            tvHotList?.setSelectedItemAtCentered(true)
        }
        if (mActivity is HomeScreen) {
            (mActivity as HomeScreen).bindMobileHomeActions(findViewById(R.id.mobileHomeActionsClip))
        }
        if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1 && homeSourceRec != null) {
            style = ImgUtil.initStyle()
        }
        var tvRate = ""
        val recMode = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        if (recMode == 0) {
            tvRate = "豆瓣热播"
        } else if (recMode == 1) {
            tvRate = if (homeSourceRec != null) "站点推荐" else "豆瓣热播"
        }
        val adapter = HomeHotVodAdapter(style, tvRate)
        homeHotVodAdapter = adapter
        adapter.setOnItemClickListener { _, _, position ->
            if (ApiConfig.get().getSourceBeanList().isEmpty()) return@setOnItemClickListener
            val vod = adapter.getItem(position) ?: return@setOnItemClickListener
            val vid = vod.id
            val vaction = vod.action

            if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1 && homeSourceRec != null && vaction != null) {
                if (MobileConfigAuth.handle(this@HomeSection, vod, {
                        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_CONFIG_AUTH_CHANGED))
                    }, {
                        sourceViewModel?.action(vod.sourceKey ?: "", vaction)
                    })) return@setOnItemClickListener
                sourceViewModel?.action(vod.sourceKey ?: "", vaction)
                return@setOnItemClickListener
            }

            if (!vid.isNullOrEmpty() && (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2) && HawkConfig.hotVodDelete) {
                adapter.remove(position)
                val vodInfo = RoomDataManger.getVodInfo(vod.sourceKey, vid)
                if (vodInfo != null) {
                    RoomDataManger.deleteVodRecord(vod.sourceKey, vodInfo)
                }
                Toast.makeText(context, "已删除当前记录", Toast.LENGTH_SHORT).show()
            } else if (vid != null && vid.startsWith("msearch:")) {
                jumpSearch(vod)
            } else {
                val bundle = Bundle().apply {
                    putString("id", vid)
                    putString("sourceKey", vod.sourceKey)
                    putString("title", vod.name)
                    putString("picture", vod.pic)
                }
                jumpActivity(DetailScreen::class.java, bundle)
            }
        }

        adapter.setOnItemLongClickListener(BaseQuickAdapter.OnItemLongClickListener { _, _, position ->
            if (ApiConfig.get().getSourceBeanList().isEmpty()) return@OnItemLongClickListener false
            val vod = adapter.getItem(position) ?: return@OnItemLongClickListener false
            val vid = vod.id
            if (vid != null && vid.startsWith("msearch:")) {
                val bundle = Bundle().apply {
                    putString("id", vid)
                    putString("sourceKey", vod.sourceKey)
                    putString("title", vod.name)
                    putString("picture", vod.pic)
                }
                jumpActivity(DetailScreen::class.java, bundle)
            } else if (!vid.isNullOrEmpty() && (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2)) {
                HawkConfig.hotVodDelete = !HawkConfig.hotVodDelete
                adapter.notifyDataSetChanged()
            } else {
                val bundle = Bundle().apply {
                    putString("title", vod.name)
                }
                jumpActivity(FastSearchScreen::class.java, bundle)
            }
            true
        })

        tvHotList?.setOnItemListener(object : TvRecyclerView.OnItemListener {
            override fun onItemPreSelected(parent: TvRecyclerView, itemView: View, position: Int) {
                itemView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(300).setInterpolator(BounceInterpolator()).start()
            }

            override fun onItemSelected(parent: TvRecyclerView, itemView: View, position: Int) {
                itemView.animate().scaleX(1.05f).scaleY(1.05f).setDuration(300).setInterpolator(BounceInterpolator()).start()
            }

            override fun onItemClick(parent: TvRecyclerView, itemView: View, position: Int) {
            }
        })
        tvHotList?.adapter = adapter

        initHomeHotVod(adapter)
        sourceViewModel?.actionResult?.observe(viewLifecycleOwner, Observer { jsonObject ->
            if (jsonObject == null) return@Observer
            MobileConfigAuth.handleActionResult(this@HomeSection, jsonObject, {
                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_CONFIG_AUTH_CHANGED))
            }, refreshOnPlainMsg = false)
        })
    }

    private fun initHomeHotVod(adapter: HomeHotVodAdapter) {
        val rec = Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC)
        if (rec == 1) {
            val sourceRec = homeSourceRec
            if (sourceRec != null) {
                adapter.setNewData(sourceRec)
                return
            }
        } else if (rec == 2) {
            return
        }
        setDouBanData(adapter)
    }

    private fun setDouBanData(adapter: HomeHotVodAdapter) {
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
                    val hotMovies = loadHots(json)
                    if (hotMovies.isNotEmpty()) {
                        adapter.setNewData(hotMovies)
                        return
                    }
                }
            }
            val doubanUrl = "https://movie.douban.com/j/new_search_subjects?sort=U&range=0,10&tags=&playable=1&start=0&year_range=$year,$year"
            OkGo.get<String>(doubanUrl)
                .headers("User-Agent", UA.randomOne())
                .execute(object : AbsCallback<String>() {
                    override fun onSuccess(response: Response<String>) {
                        val netJson = response.body() ?: return
                        Hawk.put("home_hot_day", today)
                        Hawk.put("home_hot", netJson)
                        mActivity?.runOnUiThread {
                            adapter.setNewData(loadHots(netJson))
                        }
                    }

                    @Throws(Throwable::class)
                    override fun convertResponse(response: okhttp3.Response): String {
                        return response.body()?.string() ?: ""
                    }
                })
        } catch (th: Throwable) {
            th.printStackTrace()
        }
    }

    private fun loadHots(json: String): ArrayList<Movie.Video> {
        val result = ArrayList<Movie.Video>()
        try {
            val infoJson = Gson().fromJson(json, JsonObject::class.java)
            val array = infoJson.getAsJsonArray("data") ?: return result
            val limit = Math.min(array.size(), 25)
            for (i in 0 until limit) {
                val ele = array.get(i)
                val obj = ele.asJsonObject
                val vod = Movie.Video().apply {
                    name = obj.get("title").asString
                    note = obj.get("rate").asString
                    if (!note.isNullOrEmpty()) note += " 分"
                    pic = obj.get("cover").asString + "@User-Agent=" + UA.randomOne() + "@Referer=https://www.douban.com/"
                }
                result.add(vod)
            }
        } catch (th: Throwable) {
        }
        return result
    }

    private val focusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
        if (hasFocus) {
            v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(300).setInterpolator(BounceInterpolator()).start()
        } else {
            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(300).setInterpolator(BounceInterpolator()).start()
        }
    }

    private fun openLocalVideoBrowser() {
        val intent = Intent(requireContext(), LocalFileScreen::class.java)
            .putExtra(LocalFileScreen.EXTRA_VIDEO, true)
        startActivityForResult(intent, REQUEST_LOCAL_VIDEO)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_LOCAL_VIDEO || resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        startActivity(LocalVideos.intent(requireContext(), uri))
    }

    override fun onClick(v: View) {
        // takagen99: Remove Delete Mode
        HawkConfig.hotVodDelete = false
        FastClickCheckUtil.check(v)
        when (v.id) {
            R.id.tvLive -> jumpActivity(LiveScreen::class.java)
            R.id.tvSearch -> jumpActivity(SearchScreen::class.java)
            R.id.tvSetting -> jumpActivity(SettingsScreen::class.java)
            R.id.tvHistory -> jumpActivity(HistoryScreen::class.java)
            R.id.tvPush -> jumpActivity(PushScreen::class.java)
            R.id.tvFavorite -> jumpActivity(CollectionScreen::class.java)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onRefresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_HOME_LAYOUT_CHANGED) {
            updateHomeLayout()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }
}
