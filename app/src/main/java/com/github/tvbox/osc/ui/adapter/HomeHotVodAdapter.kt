package com.github.tvbox.osc.ui.adapter

import android.content.res.Configuration
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.BaseViewHolder
import com.fbox.mobile.MobileSheets
import com.github.tvbox.osc.R
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.ImgUtil
import com.github.tvbox.osc.util.ScreenUtils
import com.orhanobut.hawk.Hawk
import me.jessyan.autosize.utils.AutoSizeUtils
import java.util.ArrayList

class HomeHotVodAdapter(private val style: ImgUtil.Style?, private var tvRateValue: String?) :
    BaseQuickAdapter<Movie.Video, BaseViewHolder>(R.layout.item_user_hot_vod, ArrayList()) {

    private var defaultWidth: Int = 0
    private var listMode = false

    init {
        if (style != null) {
            this.defaultWidth = ImgUtil.getStyleDefaultWidth(style)
        }
    }

    fun setListMode(value: Boolean) {
        if (listMode == value) return
        listMode = value
        notifyDataSetChanged()
    }

    override fun convert(helper: BaseViewHolder, item: Movie.Video?) {
        if (item == null) return
        val displayName = com.fbox.mobile.auth.MobileConfigAuth.title(mContext, item)
        val displayNote = com.fbox.mobile.auth.MobileConfigAuth.note(mContext, item)
        val tvDel = helper.getView<FrameLayout>(R.id.delFrameLayout)
        tvDel.visibility = if (HawkConfig.hotVodDelete) View.VISIBLE else View.GONE

        val tvRate = helper.getView<TextView>(R.id.tvRate)
        if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2) {
            val bean = ApiConfig.get().getSource(item.sourceKey)
            tvRateValue = bean?.name ?: ""
        }
        if (tvRateValue.isNullOrEmpty()) {
            tvRate.visibility = View.GONE
        } else {
            tvRate.text = tvRateValue
            tvRate.visibility = View.VISIBLE
        }

        val tvNote = helper.getView<TextView>(R.id.tvNote)
        if (displayNote.isNullOrEmpty()) {
            tvNote.visibility = View.GONE
        } else {
            tvNote.text = displayNote
            tvNote.visibility = View.VISIBLE
        }
        helper.setText(R.id.tvName, displayName)
        val ivThumb = helper.getView<ImageView>(R.id.ivThumb)

        var newWidth = ImgUtil.defaultWidth
        var newHeight = ImgUtil.defaultHeight
        if (style != null) {
            newWidth = defaultWidth
            newHeight = (newWidth / style.ratio).toInt()
        }

        val pic = item.pic?.trim() ?: ""
        if (!TextUtils.isEmpty(pic)) {
            if (ImgUtil.isBase64Image(pic)) {
                ivThumb.setImageBitmap(ImgUtil.decodeBase64ToBitmap(pic))
            } else {
                ImgUtil.load(pic, ivThumb, AutoSizeUtils.mm2px(mContext, 10f), AutoSizeUtils.mm2px(mContext, newWidth.toFloat()), AutoSizeUtils.mm2px(mContext, newHeight.toFloat()), displayName)
            }
        } else {
            ivThumb.setImageDrawable(ImgUtil.createTextDrawable(displayName))
        }

        val root = helper.itemView as LinearLayout
        val container = ivThumb.parent as ViewGroup
        val imageParams = container.layoutParams as LinearLayout.LayoutParams
        val title = helper.getView<TextView>(R.id.tvName)
        val titleParams = title.layoutParams as LinearLayout.LayoutParams
        val isTv = ScreenUtils.isTv(mContext)

        root.orientation = if (listMode) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_VERTICAL
        val padding = if (listMode) listDimension(isTv, 10f) else 0
        root.setPadding(padding, padding, padding, padding)
        imageParams.width = if (listMode) listDimension(isTv, 80f) else ViewGroup.LayoutParams.MATCH_PARENT
        imageParams.height = when {
            listMode -> listDimension(isTv, 112f)
            isTv -> AutoSizeUtils.mm2px(mContext, 280f)
            else -> MobileSheets.dp(mContext, 148f)
        }
        container.layoutParams = imageParams
        titleParams.width = if (listMode) 0 else ViewGroup.LayoutParams.MATCH_PARENT
        titleParams.height = when {
            listMode || isTv -> ViewGroup.LayoutParams.WRAP_CONTENT
            else -> MobileSheets.dp(mContext, 48f)
        }
        titleParams.weight = if (listMode) 1f else 0f
        titleParams.leftMargin = if (listMode) listDimension(isTv, 12f) else 0
        title.layoutParams = titleParams
        if (isTv) {
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, mContext.resources.getDimension(R.dimen.ts_22))
        } else {
            title.textSize = if (listMode) 16f else 14f
        }
        if (!listMode) applyStyleToImage(ivThumb, isTv)
    }

    private fun listDimension(isTv: Boolean, value: Float): Int =
        if (isTv) AutoSizeUtils.mm2px(mContext, value) else MobileSheets.dp(mContext, value)

    private fun applyStyleToImage(ivThumb: ImageView, isTv: Boolean) {
        val curStyle = style ?: return
        val container = ivThumb.parent as ViewGroup
        val params = container.layoutParams
        params.width = ViewGroup.LayoutParams.MATCH_PARENT
        val ratio = Math.max(0.2f, curStyle.ratio)
        if (!isTv && mContext.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            container.layoutParams = params
            container.post {
                if (!listMode && container.width > 0) {
                    val measured = container.layoutParams
                    val targetHeight = (container.width / ratio).toInt()
                    if (measured.height != targetHeight) {
                        measured.height = targetHeight
                        container.layoutParams = measured
                    }
                }
            }
            return
        }
        val spanCount = Math.max(1, ImgUtil.spanCountByStyle(curStyle, 5))
        val estimatedColMm = 1140f / spanCount
        params.height = AutoSizeUtils.mm2px(mContext, estimatedColMm / ratio)
        container.layoutParams = params
        container.post {
            if (!listMode && container.width > 0) {
                val measured = container.layoutParams
                val targetHeight = (container.width / ratio).toInt()
                if (measured.height != targetHeight) {
                    measured.height = targetHeight
                    container.layoutParams = measured
                }
            }
        }
    }
}
