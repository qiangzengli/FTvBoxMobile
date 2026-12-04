package com.github.tvbox.osc.ui.adapter

object SelectDialogAdapter {
    interface SelectDialogInterface<T> {
        fun click(value: T, pos: Int)
        fun getDisplay(valItem: T): String
    }

    @JvmField
    val stringDiff: Any = Any()
}
