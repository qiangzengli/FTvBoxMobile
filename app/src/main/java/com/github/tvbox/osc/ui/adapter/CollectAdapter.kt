package com.github.tvbox.osc.ui.adapter

import android.text.TextUtils
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.BaseViewHolder
import com.github.tvbox.osc.R
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.ImgUtil
import me.jessyan.autosize.utils.AutoSizeUtils
import java.util.ArrayList

class CollectAdapter @JvmOverloads constructor(useGridLayout: Boolean = false) :
    BaseQuickAdapter<VodCollect, BaseViewHolder>(
        if (useGridLayout) R.layout.item_grid else R.layout.item_library_mobile,
        ArrayList()
    ) {

    override fun convert(helper: BaseViewHolder, item: VodCollect?) {
        if (item == null) return
        val tvDel = helper.getView<FrameLayout>(R.id.delFrameLayout)
        tvDel.visibility = if (HawkConfig.hotVodDelete) View.VISIBLE else View.GONE

        helper.setGone(R.id.tvLang, false)
        helper.setGone(R.id.tvArea, false)
        helper.setGone(R.id.tvNote, false)
        helper.setGone(R.id.tvActor, false)
        helper.setText(R.id.tvName, item.name ?: "")
        val tvYear = helper.getView<TextView>(R.id.tvYear)
        val source = ApiConfig.get().getSource(item.sourceKey)
        val sourceName = source?.name ?: ""
        tvYear.text = sourceName
        tvYear.visibility = if (sourceName.isEmpty()) View.GONE else View.VISIBLE

        val ivThumb = helper.getView<ImageView>(R.id.ivThumb)
        if (!TextUtils.isEmpty(item.pic)) {
            ImgUtil.load(
                item.pic,
                ivThumb,
                AutoSizeUtils.mm2px(mContext, 10f),
                AutoSizeUtils.mm2px(mContext, ImgUtil.defaultWidth.toFloat()),
                AutoSizeUtils.mm2px(mContext, ImgUtil.defaultHeight.toFloat()),
                item.name
            )
        } else {
            ivThumb.setImageDrawable(ImgUtil.createTextDrawable(item.name))
        }
    }
}
