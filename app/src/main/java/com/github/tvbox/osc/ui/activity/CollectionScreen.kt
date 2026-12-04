package com.github.tvbox.osc.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.compose.CollectScreen as ComposeCollectScreen
import com.github.tvbox.osc.ui.compose.LibraryVodCardItem
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.ScreenUtils
import com.orhanobut.hawk.Hawk
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class CollectionScreen : ScreenController() {

    private var records by mutableStateOf<List<VodCollect>>(emptyList())
    private var delMode by mutableStateOf(false)
    private var showClearConfirm by mutableStateOf(false)

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): (@Composable () -> Unit) = {
        val isTv = ScreenUtils.isTv(this)
        val items = records.map { item ->
            LibraryVodCardItem(
                key = "${item.id}_${item.sourceKey}_${item.vodId}",
                title = item.name ?: "",
                pic = item.pic,
                sourceName = ApiConfig.get().getSource(item.sourceKey)?.name ?: ""
            )
        }
        ComposeCollectScreen(
            items = items,
            isGrid = isTv || !isPhonePortrait(),
            isTv = isTv,
            delMode = delMode,
            showClearConfirm = showClearConfirm,
            onToggleDelMode = ::toggleDelMode,
            onRequestClearAll = { showClearConfirm = true },
            onConfirmClearAll = {
                RoomDataManger.deleteVodCollectAll()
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
            RoomDataManger.deleteVodCollect(vodInfo.id)
            records = records.toMutableList().apply { removeAt(position) }
            if (records.isEmpty()) {
                delMode = false
                HawkConfig.hotVodDelete = false
            }
        } else {
            if (ApiConfig.get().getSource(vodInfo.sourceKey) != null) {
                val bundle = Bundle().apply {
                    putString("id", vodInfo.vodId)
                    putString("sourceKey", vodInfo.sourceKey)
                    putString("title", vodInfo.name)
                    putString("picture", vodInfo.pic)
                    putBoolean("collect", true)
                }
                jumpActivity(DetailScreen::class.java, bundle)
            } else {
                val newIntent = ScreenIntents.create(mContext, SearchScreen::class.java).apply {
                    putExtra("title", vodInfo.name)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                startActivity(newIntent)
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
        val list = RoomDataManger.getAllVodCollect().toList()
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
