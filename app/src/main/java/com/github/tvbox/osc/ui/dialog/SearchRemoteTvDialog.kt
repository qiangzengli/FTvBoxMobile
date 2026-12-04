package com.github.tvbox.osc.ui.dialog

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.recyclerview.widget.DiffUtil
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.player.thirdparty.RemoteTVBox
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.ui.section.SettingsSection
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class SearchRemoteTvDialog(context: Context) : BaseDialog(context) {

    private var isLoading by mutableStateOf(true)
    private var isEmpty by mutableStateOf(false)

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refresh(event: RefreshEvent) {
        if (event.type == RefreshEvent.TYPE_SETTING_SEARCH_TV) {
            showRemoteTvDialog(SettingsSection.foundRemoteTv)
        }
    }

    init {
        sheetTitle = "搜索设备"
        setComposeContent("dialog_search_remotetv") {
            FBoxTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = FBoxColors.Accent,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("正在搜索附近 TVBox 设备...", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                        }
                    } else if (isEmpty) {
                        Text("未找到附近 TVBox 设备", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().register(this)
        }
    }

    override fun onStop() {
        if (EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().unregister(this)
        }
        super.onStop()
    }

    fun setTip(tip: String?) {
        sheetTitle = tip
        showLoading()
    }

    private fun showRemoteTvDialog(found: Boolean) {
        if (!found) {
            SettingsSection.loadingSearchRemoteTvDialog?.showEmpty()
            Toast.makeText(context, "未找到附近TVBox", Toast.LENGTH_SHORT).show()
            return
        }
        SettingsSection.loadingSearchRemoteTvDialog?.dismiss()
        val hosts = SettingsSection.remoteTvHostList ?: return
        if (hosts.isNotEmpty()) {
            RemoteTVBox.setAvalible(hosts[0])
        }
        val dialog = SelectDialog<String>(context)
        dialog.setTip("附近TVBox")
        dialog.setAdapter(object : SelectDialogAdapter.SelectDialogInterface<String> {
            override fun click(value: String, pos: Int) {
                RemoteTVBox.setAvalible(value)
                Toast.makeText(context, "设置成功", Toast.LENGTH_SHORT).show()
            }

            override fun getDisplay(valStr: String): String = valStr
        }, object : DiffUtil.ItemCallback<String>() {
            override fun areItemsTheSame(oldItem: String, newItem: String): Boolean = oldItem == newItem
            override fun areContentsTheSame(oldItem: String, newItem: String): Boolean = oldItem == newItem
        }, hosts, 0)
        dialog.show()
    }

    fun showLoading() {
        isLoading = true
        isEmpty = false
    }

    fun showEmpty() {
        isLoading = false
        isEmpty = true
    }

    fun showSuccess() {
        isLoading = false
        isEmpty = false
    }
}
