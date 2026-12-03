package com.github.tvbox.osc.ui.dialog

import android.content.Context
import android.os.Bundle
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import com.github.tvbox.osc.R
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter
import com.github.tvbox.osc.util.ScreenUtils
import com.owen.tvrecyclerview.widget.TvRecyclerView

class SelectDialog<T : Any> : BaseDialog {

    @JvmOverloads
    constructor(context: Context, resId: Int = R.layout.dialog_select) : super(context) {
        setContentView(resId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    fun setTip(tip: String?) {
        sheetTitle = tip
        findViewById<TextView>(R.id.title)?.text = tip
    }

    fun setAdapter(
        sourceBeanSelectDialogInterface: SelectDialogAdapter.SelectDialogInterface<T>?,
        sourceBeanItemCallback: DiffUtil.ItemCallback<T>?,
        data: List<T>?,
        select: Int
    ) {
        val selectIdx = if (select >= 0) select else 0
        val adapter = SelectDialogAdapter<T>(sourceBeanSelectDialogInterface, sourceBeanItemCallback)
        adapter.setData(data, select)
        val tvRecyclerView = findViewById<TvRecyclerView>(R.id.list)
        tvRecyclerView.adapter = adapter
        tvRecyclerView.selectedPosition = select
        if (select in 0 until 10) {
            tvRecyclerView.setSelection(select)
        }
        val isTv = ScreenUtils.isTv(context)
        tvRecyclerView.post {
            if (selectIdx >= 10) {
                if (isTv) {
                    tvRecyclerView.scrollToPosition(selectIdx)
                    tvRecyclerView.setSelection(selectIdx)
                } else {
                    tvRecyclerView.smoothScrollToPosition(selectIdx)
                    tvRecyclerView.setSelectionWithSmooth(selectIdx)
                }
            }
            if (isTv) {
                tvRecyclerView.postDelayed({
                    val target = tvRecyclerView.layoutManager?.findViewByPosition(selectIdx)
                    if (target != null) {
                        target.requestFocus()
                    } else {
                        tvRecyclerView.requestFocus()
                    }
                }, 40)
            }
        }
    }
}
