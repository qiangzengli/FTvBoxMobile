package com.github.tvbox.osc.ui.adapter

import android.content.res.Configuration
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.BaseViewHolder
import com.github.tvbox.osc.R
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.util.ScreenUtils
import java.util.ArrayList

class SortAdapter : BaseQuickAdapter<MovieSort.SortData, BaseViewHolder>(R.layout.item_home_sort, ArrayList()) {
    private var selectedPosition = 0

    fun setSelectedPosition(position: Int) {
        val previous = selectedPosition
        selectedPosition = position
        if (previous >= 0) notifyItemChanged(previous)
        if (position >= 0 && position != previous) notifyItemChanged(position)
    }

    override fun convert(helper: BaseViewHolder, item: MovieSort.SortData?) {
        if (item == null) return
        val titleView = helper.getView<TextView>(R.id.tvTitle)
        titleView.text = item.name ?: ""
        val selected = helper.adapterPosition == selectedPosition
        helper.itemView.isSelected = selected
        val hasFilters = item.filters != null && item.filters.isNotEmpty()
        val hasSelectedFilters = hasFilters && item.filterSelectCount() > 0
        helper.getView<View>(R.id.tvFilter).visibility =
            if (selected && hasFilters && !hasSelectedFilters) View.VISIBLE else View.GONE
        helper.getView<View>(R.id.tvFilterColor).visibility =
            if (selected && hasSelectedFilters) View.VISIBLE else View.GONE
        val ctx = helper.itemView.context
        val isPortraitPhone =
            ctx.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT && !ScreenUtils.isTv(ctx)
        if (!isPortraitPhone) {
            titleView.paint.isFakeBoldText = selected
            titleView.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (selected) R.color.color_FFFFFF else R.color.color_BBFFFFFF
                )
            )
            helper.itemView.scaleX = if (selected) 1.1f else 1.0f
            helper.itemView.scaleY = if (selected) 1.1f else 1.0f
        }
    }
}
