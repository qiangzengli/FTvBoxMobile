package com.github.tvbox.osc.ui.dialog

import android.content.Context
import android.widget.TextView
import com.github.tvbox.osc.R
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.ui.activity.CollectionScreen
import com.github.tvbox.osc.ui.activity.HistoryScreen
import com.github.tvbox.osc.util.ScreenUtils
import java.util.ArrayList

class ConfirmClearDialog(context: Context, type: String?) : BaseDialog(context) {

    init {
        setContentView(R.layout.dialog_confirm)
        setCanceledOnTouchOutside(true)
        val tvYes = findViewById<TextView>(R.id.btnConfirm)
        val tvNo = findViewById<TextView>(R.id.btnCancel)
        findViewById<TextView>(R.id.confirmation).text =
            if ("Collect" == type) "清空全部收藏？此操作无法撤销。" else "清空全部观看记录？此操作无法撤销。"

        tvYes.setOnClickListener {
            if ("Collect" == type) {
                val vodInfoList: List<VodCollect> = ArrayList()
                CollectionScreen.collectAdapter?.setNewData(vodInfoList)
                CollectionScreen.collectAdapter?.notifyDataSetChanged()
                RoomDataManger.deleteVodCollectAll()
            } else if ("History" == type) {
                val vodInfoList: List<VodInfo> = ArrayList()
                HistoryScreen.historyAdapter?.setNewData(vodInfoList)
                HistoryScreen.historyAdapter?.notifyDataSetChanged()
                RoomDataManger.deleteVodRecordAll()
            }
            dismiss()
        }
        tvNo.setOnClickListener {
            dismiss()
        }
        if (ScreenUtils.isTv(context)) {
            tvNo.post { tvNo.requestFocus() }
        }
    }
}
