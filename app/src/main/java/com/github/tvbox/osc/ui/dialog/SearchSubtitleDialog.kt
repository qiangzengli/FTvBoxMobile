package com.github.tvbox.osc.ui.dialog

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import com.github.tvbox.osc.bean.Subtitle
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.viewmodel.SubtitleViewModel

class SearchSubtitleDialog(private val mContext: Context) : BaseDialog(mContext) {

    private var queryText by mutableStateOf("")
    private var results by mutableStateOf<List<Subtitle>>(emptyList())
    private var isLoading by mutableStateOf(false)
    private var canLoadMore by mutableStateOf(false)

    private var mSubtitleLoader: SubtitleLoader? = null
    private var subtitleViewModel: SubtitleViewModel? = null
    private var page = 1
    private val maxPage = 5
    private var searchWord = ""
    private var zipSubtitles: MutableList<Subtitle> = ArrayList()
    private var isSearchPage = true

    init {
        if (mContext is Activity) setOwnerActivity(mContext)
        sheetTitle = "搜索字幕"

        setComposeContent("dialog_search_subtitle") {
            val isTv = ScreenUtils.isTv(this.context)
            val searchBtnFocus = remember { FocusRequester() }
            val firstItemFocus = remember { FocusRequester() }

            LaunchedEffect(results.size, isLoading) {
                if (isTv && !isLoading) {
                    runCatching {
                        if (results.isNotEmpty()) firstItemFocus.requestFocus()
                        else searchBtnFocus.requestFocus()
                    }
                }
            }

            FBoxTheme {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = queryText,
                            onValueChange = { queryText = it },
                            singleLine = true,
                            placeholder = { Text("输入片名搜索字幕", color = FBoxColors.TextSecondary) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { search(queryText.trim()) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = FBoxColors.Surface,
                                unfocusedContainerColor = FBoxColors.Surface,
                                focusedBorderColor = FBoxColors.BorderFocused,
                                unfocusedBorderColor = FBoxColors.Border,
                                cursorColor = FBoxColors.Accent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        FBoxFocusableSurface(
                            onClick = { search(queryText.trim()) },
                            normalBg = FBoxColors.SurfaceSelected,
                            modifier = Modifier
                                .width(76.dp)
                                .height(54.dp)
                                .focusRequester(searchBtnFocus)
                        ) {
                            Text("搜索", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 360.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = FBoxColors.Accent,
                                strokeWidth = 3.dp,
                                modifier = Modifier
                                    .size(32.dp)
                                    .align(Alignment.Center)
                            )
                        } else if (results.isEmpty()) {
                            Text(
                                text = "暂无字幕结果",
                                color = FBoxColors.TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(results) { index, subtitle ->
                                    val mod = if (index == 0) Modifier.focusRequester(firstItemFocus) else Modifier
                                    FBoxFocusableSurface(
                                        onClick = { onSubtitleClick(subtitle) },
                                        modifier = mod
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = subtitle.getName() ?: "",
                                            color = FBoxColors.TextPrimary,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                                if (canLoadMore && isSearchPage) {
                                    item {
                                        FBoxFocusableSurface(
                                            onClick = {
                                                if (results.isNotEmpty() && results[0].getIsZip()) {
                                                    subtitleViewModel?.searchResult(searchWord, page)
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                        ) {
                                            Text("加载更多", color = FBoxColors.Accent, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        initViewModel()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isSearchPage) {
                    isSearchPage = true
                    isLoading = false
                    results = zipSubtitles.toList()
                    canLoadMore = page <= maxPage
                    return
                }
                dismiss()
            }
        })
    }

    private fun onSubtitleClick(subtitle: Subtitle) {
        if (mSubtitleLoader == null) return
        if (subtitle.getIsZip()) {
            isSearchPage = false
            isLoading = true
            subtitleViewModel?.getSearchResultSubtitleUrls(subtitle)
        } else {
            loadSubtitle(subtitle)
            dismiss()
        }
    }

    fun setSearchWord(wd: String) {
        var cleanWd = wd.replace(Regex("(?:（|\\(|\\[|【|\\.mp4|\\.mkv|\\.avi|\\.MP4|\\.MKV|\\.AVI)"), "")
        cleanWd = cleanWd.replace(Regex("(?:：|\\:|）|\\)|\\]|】|\\.)"), " ")
        cleanWd = cleanWd.take(36).trim()
        queryText = cleanWd
        search(cleanWd)
    }

    fun search(wd: String) {
        isSearchPage = true
        results = emptyList()
        canLoadMore = false
        if (wd.isNotEmpty()) {
            isLoading = true
            searchWord = wd
            page = 1
            subtitleViewModel?.searchResult(wd, page)
        } else {
            Toast.makeText(context, "输入内容不能为空", Toast.LENGTH_SHORT).show()
        }
    }

    private fun initViewModel() {
        val vm = ViewModelProvider(mContext as ViewModelStoreOwner)[SubtitleViewModel::class.java]
        subtitleViewModel = vm
        vm.searchResult.observe(mContext as LifecycleOwner, Observer { subtitleData ->
            if (subtitleData == null) return@Observer
            val data = subtitleData.getSubtitleList()
            isLoading = false
            if (data == null) {
                Toast.makeText(context, "未查询到匹配字幕", Toast.LENGTH_SHORT).show()
                return@Observer
            }
            if (data.isNotEmpty()) {
                if (subtitleData.getIsZip() == true) {
                    if (subtitleData.getIsNew() == true) {
                        zipSubtitles = ArrayList(data)
                        results = zipSubtitles.toList()
                    } else {
                        zipSubtitles.addAll(data)
                        results = zipSubtitles.toList()
                    }
                    page++
                    canLoadMore = page <= maxPage
                } else {
                    results = data.toList()
                    canLoadMore = false
                }
            } else {
                canLoadMore = false
            }
        })
    }

    private fun loadSubtitle(subtitle: Subtitle) {
        val loader = mSubtitleLoader ?: return
        subtitleViewModel?.getSubtitleUrl(subtitle, loader)
    }

    fun setSubtitleLoader(subtitleLoader: SubtitleLoader?) {
        mSubtitleLoader = subtitleLoader
    }

    interface SubtitleLoader {
        fun loadSubtitle(subtitle: Subtitle)
    }
}
