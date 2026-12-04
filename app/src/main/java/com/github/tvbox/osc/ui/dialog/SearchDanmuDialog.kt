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
import com.github.tvbox.osc.api.DanmakuApi
import com.github.tvbox.osc.bean.DanmuSearchResult
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils

class SearchDanmuDialog(context: Context) : BaseDialog(context) {
    private var queryText by mutableStateOf("")
    private var results by mutableStateOf<List<DanmuSearchResult>>(emptyList())
    private var isLoading by mutableStateOf(false)
    private var danmuLoader: DanmuLoader? = null
    private var episode: String = ""

    init {
        if (context is Activity) setOwnerActivity(context)
        sheetTitle = "搜索弹幕"

        setComposeContent("dialog_search_danmu") {
            val isTv = ScreenUtils.isTv(this.context)
            val searchBtnFocus = remember { FocusRequester() }
            val firstResultFocus = remember { FocusRequester() }

            LaunchedEffect(results.size, isLoading) {
                if (isTv && !isLoading) {
                    runCatching {
                        if (results.isNotEmpty()) firstResultFocus.requestFocus()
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
                            placeholder = { Text("输入片名搜索弹幕", color = FBoxColors.TextSecondary) },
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
                            .heightIn(min = 180.dp, max = 340.dp)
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
                                text = "暂无弹幕结果",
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
                                itemsIndexed(results) { index, item ->
                                    val mod = if (index == 0) Modifier.focusRequester(firstResultFocus) else Modifier
                                    FBoxFocusableSurface(
                                        onClick = { loadDanmu(item) },
                                        modifier = mod
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = item.getName(),
                                            color = FBoxColors.TextPrimary,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                DanmakuApi.cancel()
                dismiss()
            }
        })
    }

    fun setEpisode(episode: String?) {
        this.episode = episode ?: ""
    }

    fun setSearchWord(word: String?) {
        val searchWord = word?.trim() ?: ""
        queryText = searchWord
        search(searchWord)
    }

    fun setDanmuLoader(danmuLoader: DanmuLoader?) {
        this.danmuLoader = danmuLoader
    }

    private fun search(word: String) {
        results = emptyList()
        if (word.isEmpty()) {
            Toast.makeText(context, "输入内容不能为空", Toast.LENGTH_SHORT).show()
            return
        }
        isLoading = true
        DanmakuApi.searchList(word, episode, object : DanmakuApi.SearchListCallback {
            override fun onSuccess(list: List<DanmuSearchResult>) {
                isLoading = false
                results = list
                if (list.isEmpty()) {
                    Toast.makeText(context, "未查询到匹配弹幕", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onError(message: String) {
                isLoading = false
                results = emptyList()
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun loadDanmu(result: DanmuSearchResult) {
        isLoading = true
        DanmakuApi.loadSearchResult(result, object : DanmakuApi.SearchResultCallback {
            override fun onSuccess(danmu: String) {
                isLoading = false
                danmuLoader?.loadDanmu(danmu)
                dismiss()
            }

            override fun onError(message: String) {
                isLoading = false
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        })
    }

    interface DanmuLoader {
        fun loadDanmu(danmu: String)
    }
}
