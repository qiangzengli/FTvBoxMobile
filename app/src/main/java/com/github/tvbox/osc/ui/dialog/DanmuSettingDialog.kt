package com.github.tvbox.osc.ui.dialog

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.ScreenUtils
import org.greenrobot.eventbus.EventBus
import kotlin.math.roundToInt

class DanmuSettingDialog(context: Context) : BaseDialog(context) {
    private var danmuSearchListener: DanmuSearchListener? = null

    private var randomColor by mutableStateOf(DanmuHelper.useRandomColor())
    private var speed by mutableFloatStateOf(DanmuHelper.getSpeed())
    private var sizeLevel by mutableIntStateOf((DanmuHelper.getSizeScale() * 10f).roundToInt())
    private var maxLine by mutableIntStateOf(DanmuHelper.getMaxLine())
    private var alphaPercent by mutableIntStateOf((DanmuHelper.getAlpha() * 100f).roundToInt())

    init {
        sheetTitle = "弹幕设置"
        val speeds = listOf(2.4f to "超慢", 1.8f to "慢", 1.5f to "适中", 1.0f to "快")

        setComposeContent("dialog_danmu_setting") {
            val isTv = ScreenUtils.isTv(this.context)
            val firstFocus = remember { FocusRequester() }
            LaunchedEffect(isTv) {
                if (isTv) runCatching { firstFocus.requestFocus() }
            }

            FBoxTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Online danmu search
                    FBoxFocusableSurface(
                        onClick = {
                            val listener = danmuSearchListener ?: return@FBoxFocusableSurface
                            dismiss()
                            listener.openSearchDanmuDialog()
                        },
                        normalBg = FBoxColors.SurfaceSelected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .focusRequester(firstFocus)
                    ) {
                        Text("搜索在线弹幕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    // Color
                    Column {
                        Text("弹幕颜色", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(false to "默认", true to "随机").forEach { (value, label) ->
                                FBoxFocusableSurface(
                                    onClick = {
                                        randomColor = value
                                        DanmuHelper.setRandomColor(value)
                                        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, true))
                                    },
                                    selected = randomColor == value,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Text(label, color = Color.White, fontSize = 14.sp)
                                }
                            }
                        }
                    }

                    // Speed
                    Column {
                        Text("弹幕速度", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            speeds.forEach { (value, label) ->
                                FBoxFocusableSurface(
                                    onClick = {
                                        speed = value
                                        DanmuHelper.setSpeed(value)
                                        EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                                    },
                                    selected = speed == value,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Text(label, color = Color.White, fontSize = 14.sp)
                                }
                            }
                        }
                    }

                    // Size
                    StepperRow(
                        label = "弹幕大小",
                        valueText = "${sizeLevel}档",
                        onMinus = {
                            if (sizeLevel > 6) {
                                sizeLevel -= 1
                                DanmuHelper.setSizeScale(sizeLevel / 10f)
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                            }
                        },
                        onPlus = {
                            if (sizeLevel < 20) {
                                sizeLevel += 1
                                DanmuHelper.setSizeScale(sizeLevel / 10f)
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                            }
                        }
                    )

                    // Lines
                    StepperRow(
                        label = "最大行数",
                        valueText = "${maxLine}行",
                        onMinus = {
                            if (maxLine > 1) {
                                maxLine -= 1
                                DanmuHelper.setMaxLine(maxLine)
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                            }
                        },
                        onPlus = {
                            if (maxLine < 15) {
                                maxLine += 1
                                DanmuHelper.setMaxLine(maxLine)
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                            }
                        }
                    )

                    // Alpha
                    StepperRow(
                        label = "透明度",
                        valueText = "$alphaPercent%",
                        onMinus = {
                            if (alphaPercent > 10) {
                                alphaPercent -= 10
                                DanmuHelper.setAlpha(alphaPercent / 100f)
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                            }
                        },
                        onPlus = {
                            if (alphaPercent < 100) {
                                alphaPercent += 10
                                DanmuHelper.setAlpha(alphaPercent / 100f)
                                EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, false))
                            }
                        }
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun StepperRow(
        label: String,
        valueText: String,
        onMinus: () -> Unit,
        onPlus: () -> Unit
    ) {
        Column {
            Text(label, color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FBoxFocusableSurface(
                    onClick = onMinus,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text("－", color = FBoxColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = valueText,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(72.dp)
                )
                FBoxFocusableSurface(
                    onClick = onPlus,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text("＋", color = FBoxColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    fun setDanmuSearchListener(danmuSearchListener: DanmuSearchListener?) {
        this.danmuSearchListener = danmuSearchListener
    }

    interface DanmuSearchListener {
        fun openSearchDanmuDialog()
    }
}
