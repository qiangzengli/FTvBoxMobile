package com.github.tvbox.osc.ui.dialog

import android.app.Activity
import android.content.Context
import android.widget.Toast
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
import androidx.compose.runtime.mutableDoubleStateOf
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
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.SubtitleHelper

class SubtitleDialog(context: Context) : BaseDialog(context) {

    private var hasInternal by mutableStateOf(false)
    private var isExoInternal by mutableStateOf(false)
    private var textSize by mutableIntStateOf(24)
    private var exoScale by mutableIntStateOf(100)
    private var exoPosition by mutableFloatStateOf(0f)
    private var delaySeconds by mutableDoubleStateOf(0.0)

    private var mSearchSubtitleListener: SearchSubtitleListener? = null
    private var mLocalFileChooserListener: LocalFileChooserListener? = null
    private var mSubtitleViewListener: SubtitleViewListener? = null

    init {
        if (context is Activity) setOwnerActivity(context)
        sheetTitle = "字幕设置"
        textSize = SubtitleHelper.getTextSize(ownerActivity)
        exoScale = SubtitleHelper.getExoSubtitleScale()
        exoPosition = SubtitleHelper.getExoSubtitlePosition()
        val timeDelay = SubtitleHelper.getTimeDelay()
        delaySeconds = if (timeDelay != 0) timeDelay.toDouble() / 1000.0 else 0.0

        setComposeContent("dialog_subtitle") {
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
                    // Subtitle source
                    Column {
                        Text("字幕来源", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hasInternal) {
                                FBoxFocusableSurface(
                                    onClick = {
                                        dismiss()
                                        mSubtitleViewListener?.selectInternalSubtitle()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .focusRequester(firstFocus)
                                ) {
                                    Text("内置字幕", color = FBoxColors.TextPrimary, fontSize = 14.sp)
                                }
                            }
                            FBoxFocusableSurface(
                                onClick = {
                                    dismiss()
                                    mLocalFileChooserListener?.openLocalFileChooserDialog()
                                },
                                modifier = (if (!hasInternal) Modifier.focusRequester(firstFocus) else Modifier)
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("本地字幕", color = FBoxColors.TextPrimary, fontSize = 14.sp)
                            }
                            FBoxFocusableSurface(
                                onClick = {
                                    dismiss()
                                    mSearchSubtitleListener?.openSearchSubtitleDialog()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("在线搜索", color = FBoxColors.TextPrimary, fontSize = 14.sp)
                            }
                        }
                    }

                    // Size
                    Column {
                        Text("字号大小", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FBoxFocusableSurface(
                                onClick = {
                                    if (isExoInternal) {
                                        exoScale = (exoScale - 5).coerceAtLeast(50)
                                        SubtitleHelper.setExoSubtitleScale(exoScale)
                                        mSubtitleViewListener?.setSubtitleScale(exoScale)
                                    } else {
                                        textSize = (textSize - 2).coerceAtLeast(12)
                                        SubtitleHelper.setTextSize(textSize)
                                        mSubtitleViewListener?.setTextSize(textSize)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("－", color = FBoxColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = if (isExoInternal) "$exoScale%" else textSize.toString(),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(72.dp)
                            )
                            FBoxFocusableSurface(
                                onClick = {
                                    if (isExoInternal) {
                                        exoScale = (exoScale + 5).coerceAtMost(200)
                                        SubtitleHelper.setExoSubtitleScale(exoScale)
                                        mSubtitleViewListener?.setSubtitleScale(exoScale)
                                    } else {
                                        textSize = (textSize + 2).coerceAtMost(60)
                                        SubtitleHelper.setTextSize(textSize)
                                        mSubtitleViewListener?.setTextSize(textSize)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("＋", color = FBoxColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Style / Position
                    Column {
                        Text("样式与位置", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FBoxFocusableSurface(
                                onClick = {
                                    if (isExoInternal) {
                                        exoPosition = (exoPosition + 0.5f).coerceAtMost(80f)
                                        SubtitleHelper.setExoSubtitlePosition(exoPosition)
                                        mSubtitleViewListener?.moveSubtitle(exoPosition)
                                    } else {
                                        dismiss()
                                        mSubtitleViewListener?.setTextStyle(0)
                                        Toast.makeText(this@SubtitleDialog.context, "设置样式成功", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = if (isExoInternal) "字幕上移" else "字幕样式一",
                                    color = FBoxColors.TextPrimary,
                                    fontSize = 14.sp
                                )
                            }
                            if (isExoInternal) {
                                Text(
                                    text = if (exoPosition == 0f) "0" else "$exoPosition%",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(64.dp)
                                )
                            }
                            FBoxFocusableSurface(
                                onClick = {
                                    if (isExoInternal) {
                                        exoPosition = (exoPosition - 0.5f).coerceAtLeast(-80f)
                                        SubtitleHelper.setExoSubtitlePosition(exoPosition)
                                        mSubtitleViewListener?.moveSubtitle(exoPosition)
                                    } else {
                                        dismiss()
                                        mSubtitleViewListener?.setTextStyle(1)
                                        Toast.makeText(this@SubtitleDialog.context, "设置样式成功", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = if (isExoInternal) "字幕下移" else "字幕样式二",
                                    color = if (isExoInternal) FBoxColors.TextPrimary else Color(0xFFFFB6C1),
                                    fontSize = 14.sp,
                                    fontWeight = if (isExoInternal) FontWeight.Normal else FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Time delay
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("字幕延时", color = FBoxColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isExoInternal) "字幕延时对内置字幕有效" else "字幕延时仅对外挂字幕有效",
                                color = FBoxColors.TextSecondary.copy(alpha = 0.75f),
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FBoxFocusableSurface(
                                onClick = {
                                    delaySeconds -= 0.5
                                    SubtitleHelper.setTimeDelay((delaySeconds * 1000).toInt())
                                    mSubtitleViewListener?.setSubtitleDelay(-500)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("提前 0.5s", color = FBoxColors.Accent, fontSize = 14.sp)
                            }
                            Text(
                                text = if (delaySeconds == 0.0) "0" else delaySeconds.toString(),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(72.dp)
                            )
                            FBoxFocusableSurface(
                                onClick = {
                                    delaySeconds += 0.5
                                    SubtitleHelper.setTimeDelay((delaySeconds * 1000).toInt())
                                    mSubtitleViewListener?.setSubtitleDelay(500)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("推迟 0.5s", color = FBoxColors.Accent, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    fun setHasInternalSubtitle(visible: Boolean) {
        hasInternal = visible
    }

    fun setExoInternalSubtitle(exoInternalSubtitle: Boolean) {
        isExoInternal = exoInternalSubtitle
        exoScale = SubtitleHelper.getExoSubtitleScale()
        exoPosition = SubtitleHelper.getExoSubtitlePosition()
        textSize = SubtitleHelper.getTextSize(ownerActivity)
    }

    fun setLocalFileChooserListener(localFileChooserListener: LocalFileChooserListener?) {
        mLocalFileChooserListener = localFileChooserListener
    }

    interface LocalFileChooserListener {
        fun openLocalFileChooserDialog()
    }

    fun setSearchSubtitleListener(searchSubtitleListener: SearchSubtitleListener?) {
        mSearchSubtitleListener = searchSubtitleListener
    }

    interface SearchSubtitleListener {
        fun openSearchSubtitleDialog()
    }

    fun setSubtitleViewListener(subtitleViewListener: SubtitleViewListener?) {
        mSubtitleViewListener = subtitleViewListener
    }

    interface SubtitleViewListener {
        fun setTextSize(size: Int)
        fun setSubtitleDelay(milliseconds: Int)
        fun selectInternalSubtitle()
        fun setTextStyle(style: Int)
        fun setSubtitleScale(scale: Int)
        fun moveSubtitle(offset: Float)
    }
}
