package com.github.tvbox.osc.ui.activity

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.BounceInterpolator
import android.widget.ImageView
import android.widget.TextView
import com.chad.library.adapter.base.BaseQuickAdapter
import com.github.tvbox.osc.R
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.adapter.HistoryAdapter
import com.github.tvbox.osc.ui.dialog.ConfirmClearDialog
import com.github.tvbox.osc.util.FastClickCheckUtil
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.ScreenUtils
import com.orhanobut.hawk.Hawk
import com.owen.tvrecyclerview.widget.TvRecyclerView
import com.owen.tvrecyclerview.widget.V7GridLayoutManager
import me.jessyan.autosize.utils.AutoSizeUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.util.ArrayList

/**
 * @author pj567
 * @date :2021/1/7
 * @description:
 */
class HistoryScreen : ScreenController() {

    companion object {
        @JvmField
        var historyAdapter: HistoryAdapter? = null
    }

    private var tvDelete: ImageView? = null
    private var tvClear: ImageView? = null
    private var tvDelTip: TextView? = null
    private var mGridView: TvRecyclerView? = null
    private var delMode = false

    override fun getLayoutResID(): Int {
        return R.layout.activity_history
    }

    override fun shouldRefreshAutoSize(): Boolean {
        return true
    }

    override fun init() {
        HawkConfig.hotVodDelete = false
        initView()
        initData()
    }

    private fun toggleDelMode() {
        HawkConfig.hotVodDelete = !HawkConfig.hotVodDelete
        historyAdapter?.notifyDataSetChanged()
        delMode = !delMode
        tvDelTip?.visibility = if (delMode) View.VISIBLE else View.GONE
    }

    private fun initView() {
        EventBus.getDefault().register(this)
        val isTv = ScreenUtils.isTv(this)
        tvDelete = findViewById(R.id.tvDelete)
        tvClear = findViewById(R.id.tvClear)
        tvDelTip = findViewById(R.id.tvDelTip)
        mGridView = findViewById(R.id.mGridView)
        mGridView?.setHasFixedSize(true)
        mGridView?.layoutManager = V7GridLayoutManager(this.mContext, if (isPhonePortrait()) 1 else if (isBaseOnWidth()) 5 else 6)
        if (isTv) {
            val spacing = AutoSizeUtils.mm2px(this, 10f)
            mGridView?.setSpacingWithMargins(spacing, spacing)
            mGridView?.setSelectedItemAtCentered(true)
            tvDelete?.isFocusable = true
            tvClear?.isFocusable = true
            tvDelete?.nextFocusRightId = R.id.tvClear
            tvDelete?.nextFocusDownId = R.id.mGridView
            tvClear?.nextFocusLeftId = R.id.tvDelete
            tvClear?.nextFocusDownId = R.id.mGridView
        }
        historyAdapter = HistoryAdapter(isTv || !isPhonePortrait())
        mGridView?.adapter = historyAdapter
        val empty = TextView(this).apply {
            text = "暂无观看记录，播放影片后会显示在这里"
            setTextColor(-0x524a3b)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(24, 64, 24, 64)
        }
        historyAdapter?.emptyView = empty
        tvDelete?.setOnClickListener {
            toggleDelMode()
        }
        tvClear?.setOnClickListener {
            val dialog = ConfirmClearDialog(this, "History")
            dialog.show()
        }
        mGridView?.setOnInBorderKeyEventListener { direction, _ ->
            if (direction == View.FOCUS_UP) {
                tvDelete?.isFocusable = true
                tvClear?.isFocusable = true
                if (tvDelete?.requestFocus() == true) {
                    return@setOnInBorderKeyEventListener true
                }
            }
            false
        }
        mGridView?.setOnItemListener(object : TvRecyclerView.OnItemListener {
            override fun onItemPreSelected(parent: TvRecyclerView, itemView: View, position: Int) {
                itemView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(300).setInterpolator(BounceInterpolator()).start()
            }

            override fun onItemSelected(parent: TvRecyclerView, itemView: View, position: Int) {
                itemView.animate().scaleX(1.05f).scaleY(1.05f).setDuration(300).setInterpolator(BounceInterpolator()).start()
            }

            override fun onItemClick(parent: TvRecyclerView, itemView: View, position: Int) {}
        })
        historyAdapter?.onItemClickListener = BaseQuickAdapter.OnItemClickListener { _, view, position ->
            FastClickCheckUtil.check(view)
            if (position == -1) return@OnItemClickListener
            val vodInfo = historyAdapter?.data?.getOrNull(position) ?: return@OnItemClickListener
            if (delMode) {
                historyAdapter?.remove(position)
                RoomDataManger.deleteVodRecord(vodInfo.sourceKey, vodInfo)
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
        historyAdapter?.onItemLongClickListener = BaseQuickAdapter.OnItemLongClickListener { _, _, position ->
            val vodInfo = historyAdapter?.data?.getOrNull(position) ?: return@OnItemLongClickListener false
            val bundle = Bundle().apply {
                putString("title", vodInfo.name)
            }
            if (Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)) {
                jumpActivity(FastSearchScreen::class.java, bundle)
            } else {
                jumpActivity(SearchScreen::class.java, bundle)
            }
            true
        }
    }

    private fun initData() {
        val allVodRecord = RoomDataManger.getAllVodRecord(100)
        val vodInfoList = ArrayList<VodInfo>()
        for (vodInfo in allVodRecord) {
            if (!vodInfo.playNote.isNullOrEmpty()) {
                vodInfo.note = "上次看到" + vodInfo.playNote
            }
            vodInfoList.add(vodInfo)
        }
        historyAdapter?.setNewData(vodInfoList)
        if (vodInfoList.isEmpty() && delMode) {
            delMode = false
            HawkConfig.hotVodDelete = false
            tvDelTip?.visibility = View.GONE
        }
        if (ScreenUtils.isTv(this)) {
            if (vodInfoList.isNotEmpty()) {
                mGridView?.post { if (mGridView?.isAttachedToWindow == true) mGridView?.requestFocus() }
            } else {
                tvClear?.post { if (tvClear?.isAttachedToWindow == true) tvClear?.requestFocus() }
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_HISTORY_REFRESH) {
            initData()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }

    override fun onBackPressed() {
        if (delMode) {
            toggleDelMode()
            return
        }
        super.onBackPressed()
    }
}
