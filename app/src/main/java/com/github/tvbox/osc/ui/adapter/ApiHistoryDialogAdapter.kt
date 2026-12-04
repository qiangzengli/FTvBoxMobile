package com.github.tvbox.osc.ui.adapter

object ApiHistoryDialogAdapter {
    interface SelectDialogInterface {
        fun click(value: String)
        fun del(value: String, data: ArrayList<String>)
    }
}
