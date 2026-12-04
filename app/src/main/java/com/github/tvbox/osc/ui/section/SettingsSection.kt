package com.github.tvbox.osc.ui.section

import com.github.tvbox.osc.ui.dialog.SearchRemoteTvDialog

object SettingsSection {
    @JvmField
    var loadingSearchRemoteTvDialog: SearchRemoteTvDialog? = null

    @JvmField
    var remoteTvHostList: List<String>? = null

    @JvmField
    var foundRemoteTv: Boolean = false
}
