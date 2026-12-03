package com.github.tvbox.osc.ui.adapter

import com.github.tvbox.osc.base.findScreenController
import android.graphics.Color
import android.view.View
import android.widget.TextView
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.BaseViewHolder
import com.github.tvbox.osc.R
import com.github.tvbox.osc.bean.VodInfo
import com.owen.tvrecyclerview.widget.V7GridLayoutManager
import java.util.ArrayList

class SeriesAdapter(private val mGridLayoutManager: V7GridLayoutManager) :
    BaseQuickAdapter<VodInfo.VodSeries, BaseViewHolder>(R.layout.item_series, ArrayList()) {

    override fun convert(helper: BaseViewHolder, item: VodInfo.VodSeries?) {
        if (item == null) return
        val tvSeries = helper.getView<TextView>(R.id.tvSeries)
        helper.itemView.isSelected = item.selected
        if (item.selected) {
            tvSeries.setTextColor(mContext.resources.getColor(R.color.color_02F8E1))
        } else {
            tvSeries.setTextColor(Color.WHITE)
        }
        helper.setText(R.id.tvSeries, item.name ?: "")

        val spanCount = mGridLayoutManager.spanCount.coerceAtLeast(1)
        val position = helper.layoutPosition
        val activity = helper.itemView.context.findScreenController()
        val mSeriesGroupTv = activity?.findViewById<View>(R.id.mSeriesGroupTv)
        val mGridViewQuality = activity?.findViewById<View>(R.id.mGridViewQuality)

        if (position < spanCount) {
            helper.itemView.nextFocusUpId = when {
                mGridViewQuality != null && mGridViewQuality.visibility == View.VISIBLE -> R.id.mGridViewQuality
                data.size > 1 && mSeriesGroupTv != null && mSeriesGroupTv.visibility == View.VISIBLE -> R.id.mSeriesSortTv
                else -> R.id.mGridViewFlag
            }
        } else {
            helper.itemView.nextFocusUpId = View.NO_ID
        }
    }
}
