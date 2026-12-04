package com.github.tvbox.osc.ui.activity

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.compose.HistoryScreen as ComposeHistoryScreen
import com.github.tvbox.osc.ui.compose.LibraryVodCardItem
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.ScreenUtils
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class HistoryScreen : ScreenController() {

    private var records by mutableStateOf<List<VodInfo>>(emptyList())
    private var delMode by mutableStateOf(false)
    private var showClearConfirm by mutableStateOf(false)

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): (@Composable () -> Unit) = {
        val isTv = ScreenUtils.isTv(this)
        val items = records.mapIndexed { idx, item ->
            LibraryVodCardItem(
                key = "${idx}_${item.sourceKey}_${item.id}",
                title = item.name ?: "",
                pic = item.pic,
                sourceName = ApiConfig.get().getSource(item.sourceKey)?.name ?: "搜",
                note = item.note
            )
        }
        ComposeHistoryScreen(
            items = items,
            isGrid = isTv || !isPhonePortrait(),
            isTv = isTv,
            delMode = delMode,
            showClearConfirm = showClearConfirm,
            onToggleDelMode = ::toggleDelMode,
            onRequestClearAll = { showClearConfirm = true },
            onConfirmClearAll = {
                RoomDataManger.deleteVodRecordAll()
                records = emptyList()
                delMode = false
                HawkConfig.hotVodDelete = false
            },
            onDismissClearConfirm = { showClearConfirm = false },
            onItemClick = ::onCardClick,
            onItemLongClick = ::onCardLongClick
        )
    }

    override fun init() {
        HawkConfig.hotVodDelete = false
        EventBus.getDefault().register(this)
        initData()
    }

    private fun toggleDelMode() {
        delMode = !delMode
        HawkConfig.hotVodDelete = delMode
    }

    private fun onCardClick(position: Int) {
        val vodInfo = records.getOrNull(position) ?: return
        if (delMode) {
            RoomDataManger.deleteVodRecord(vodInfo.sourceKey, vodInfo)
            records = records.toMutableList().apply { removeAt(position) }
            if (records.isEmpty()) {
                delMode = false
                HawkConfig.hotVodDelete = false
            }
        } else {
            val bundle = Bundle().apply {
                putString("id", vodInfo.id)
                putString("sourceKey", vodInfo.sourceKey)
            }
            withVodConfig {
                val sourceBean = ApiConfig.get().getSource(vodInfo.sourceKey)
                bundle.putString("title", vodInfo.name)
                if (sourceBean != null) {
                    bundle.putString("picture", vodInfo.pic)
                    jumpActivity(DetailScreen::class.java, bundle)
                } else if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) {
                    jumpActivity(FastSearchScreen::class.java, bundle)
                } else {
                    jumpActivity(SearchScreen::class.java, bundle)
                }
            }
        }
    }

    private fun onCardLongClick(position: Int) {
        val vodInfo = records.getOrNull(position) ?: return
        val bundle = Bundle().apply {
            putString("title", vodInfo.name)
        }
        if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) {
            jumpActivity(FastSearchScreen::class.java, bundle)
        } else {
            jumpActivity(SearchScreen::class.java, bundle)
        }
    }

    private fun initData() {
        val list = RoomDataManger.getAllVodRecord(100).map { vodInfo ->
            if (!vodInfo.playNote.isNullOrEmpty()) {
                vodInfo.note = "上次看到" + vodInfo.playNote
            }
            vodInfo
        }
        records = list
        if (list.isEmpty() && delMode) {
            delMode = false
            HawkConfig.hotVodDelete = false
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_HISTORY_REFRESH || event.type == RefreshEvent.TYPE_CLOUD_DATA_CHANGED) {
            initData()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }

    override fun onBackPressed() {
        if (showClearConfirm) {
            showClearConfirm = false
            return
        }
        if (delMode) {
            toggleDelMode()
            return
        }
        super.onBackPressed()
    }
}
