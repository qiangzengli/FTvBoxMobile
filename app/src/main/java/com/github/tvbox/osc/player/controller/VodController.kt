package com.github.tvbox.osc.player.controller

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.base.findScreenController
import com.github.tvbox.osc.bean.IJKCode
import com.github.tvbox.osc.bean.ParseBean
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.server.RemoteServer
import com.github.tvbox.osc.subtitle.widget.SimpleSubtitleView
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxFocusableSurface
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.ui.dialog.SelectDialog
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.LOG
import com.github.tvbox.osc.util.M3u8
import com.github.tvbox.osc.util.PlayerHelper
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.util.SubtitleHelper
import com.github.tvbox.osc.util.VideoParseRuler
import com.github.tvbox.osc.util.thunder.Jianpian
import com.github.tvbox.osc.util.thunder.Thunder
import com.google.android.exoplayer2.ui.SubtitleView
import com.lzy.okgo.OkGo
import com.lzy.okgo.callback.AbsCallback
import com.lzy.okgo.model.HttpHeaders
import com.lzy.okgo.model.Response
import com.orhanobut.hawk.Hawk
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.xwalk.core.XWalkView
import xyz.doikki.videoplayer.player.VideoView
import xyz.doikki.videoplayer.util.PlayerUtils.safeTimeMs
import xyz.doikki.videoplayer.util.PlayerUtils.stringForTime
import java.io.UnsupportedEncodingException
import java.net.MalformedURLException
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.HashMap
import java.util.Locale

class VodController(context: Context) : BaseController(context) {

    private val PORTRAIT_EPISODE_SWIPE_DP = 80f
    private val PORTRAIT_EPISODE_TITLE_SHOW_MS = 3000L
    private var portraitEpisodeSwipeTriggered = false
    private val portraitEpisodeTitleRunnable = Runnable {
        if (!bottomVisible) portraitTitleVisible = false
    }

    @JvmField
    var mSubtitleView: SimpleSubtitleView? = null
    @JvmField
    var mLyricView: SimpleSubtitleView? = null
    @JvmField
    var mExoSubtitleView: SubtitleView? = null
    @JvmField
    var myHandle: Handler? = null
    @JvmField
    var myRunnable: Runnable? = null
    @JvmField
    var myHandleSeconds = 10000
    @JvmField
    var videoPlayState = 0

    private var isClickBackBtn = false
    private var isLock by mutableStateOf(false)
    private var lockVisible by mutableStateOf(false)
    private var inPreviewMode by mutableStateOf(false)
    private var danmuAvailable by mutableStateOf(false)
    private var showParse by mutableStateOf(false)

    // Compose UI states
    private var bottomVisible by mutableStateOf(false)
    private var portraitTitleVisible by mutableStateOf(false)
    private var seekProgressText by mutableStateOf<String?>(null)
    private var speed3xVisible by mutableStateOf(false)
    private var moreDialogVisible by mutableStateOf(false)
    private var skipDialogKey by mutableStateOf<String?>(null)
    private var skipDialogTitle by mutableStateOf("")
    private var skipDialogSeconds by mutableIntStateOf(0)

    private var playTitle by mutableStateOf("")
    private var sysTimeText by mutableStateOf("")
    private var netSpeedText by mutableStateOf("")
    private var netSpeedBpsText by mutableStateOf("")
    private var videoSizeText by mutableStateOf("")
    private var sliderSeekFraction by mutableStateOf<Float?>(null)
    private var durationMs by mutableIntStateOf(0)
    private var positionMs by mutableIntStateOf(0)

    private var speedLabel by mutableStateOf("1.0x")
    private var scaleLabel by mutableStateOf("默认")
    private var playerLabel by mutableStateOf("IJK")
    private var codecLabel by mutableStateOf("硬解")
    private var skipStartLabel by mutableStateOf("片头")
    private var skipEndLabel by mutableStateOf("片尾")
    private var hasSkipTime by mutableStateOf(false)
    private var danmuEnabled by mutableStateOf(false)
    private var screenDisplayAlways by mutableStateOf(false)
    private var orientationLabel by mutableStateOf("竖屏")
    private val parseList = mutableStateListOf<ParseBean>()
    private var activeParseName by mutableStateOf("")

    private var listener: VodControlListener? = null
    private var skipEnd = true
    private var mPlayerConfig: JSONObject? = null
    private var simSlideStart = false
    private var simSeekPosition = 0
    private var lastSlideTime = 0L
    private var fromLongPress = false
    private var speedOld = 1.0f

    private val mmHandler = Handler(Looper.getMainLooper())
    private var mLongPressRunnable: Runnable? = null
    private val LONG_PRESS_DELAY = ViewConfiguration.getLongPressTimeout().toLong()
    private var isLongPressTriggered = false
    private val lockRunnable = Runnable { lockVisible = false }
    private val hideSeekProgress = Runnable { seekProgressText = null }

    private val statusTickRunnable = object : Runnable {
        @SuppressLint("SimpleDateFormat")
        override fun run() {
            sysTimeText = SimpleDateFormat("HH:mm").format(Date())
            if (hasControlWrapper()) {
                val mSpeed = mControlWrapper.getTcpSpeed()
                netSpeedText = PlayerHelper.getDisplaySpeed(mSpeed, false)
                netSpeedBpsText = PlayerHelper.getDisplaySpeedBps(mSpeed, true)
                val sizes = mControlWrapper.getVideoSize()
                if (sizes.size >= 2 && sizes[0] > 0 && sizes[1] > 0) {
                    videoSizeText = "${sizes[0]}x${sizes[1]}"
                }
            }
            mHandler.postDelayed(this, 1000)
        }
    }

    init {
        mHandlerCallback = HandlerCallback { msg ->
            when (msg.what) {
                1002 -> showBottomControls()
                1003 -> {
                    bottomVisible = false
                    sliderSeekFraction = null
                    portraitTitleVisible = false
                    moreDialogVisible = false
                    if (videoPlayState == VideoView.STATE_PAUSED) showPauseRoot() else hidePauseRoot()
                    mHandler.removeCallbacks(lockRunnable)
                    lockVisible = false
                }
                1004 -> {
                    if (isInPlaybackState()) {
                        try {
                            val speed = (mPlayerConfig?.getDouble("sp") ?: 1.0).toFloat()
                            mControlWrapper.setSpeed(speed)
                        } catch (e: JSONException) {
                            e.printStackTrace()
                        }
                    } else {
                        mHandler.sendEmptyMessageDelayed(1004, 100)
                    }
                }
            }
        }
        setupVodOverlayViews()
    }

    override fun getLayoutId(): Int = 0

    override fun initView() {
        super.initView()
    }

    private fun setupVodOverlayViews() {
        // Native subtitle views behind the Compose overlay
        val subParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = (24 * resources.displayMetrics.density).toInt()
        }
        mSubtitleView = SimpleSubtitleView(context).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            visibility = GONE
        }
        mLyricView = SimpleSubtitleView(context).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            visibility = GONE
        }
        mExoSubtitleView = SubtitleView(context).apply {
            visibility = GONE
        }
        addView(mExoSubtitleView, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(mSubtitleView, subParams)
        addView(mLyricView, subParams)

        initSubtitleInfo()
        screenDisplayAlways = Hawk.get(HawkConfig.SCREEN_DISPLAY, GONE) == VISIBLE
        danmuEnabled = Hawk.get(HawkConfig.DANMU_OPEN, true)
        initLandscapePortraitBtnInfo()

        parseList.clear()
        parseList.addAll(ApiConfig.get().getParseBeanList())
        activeParseName = ApiConfig.get().getDefaultParse()?.getName() ?: ""

        myHandle = Handler(Looper.getMainLooper())
        myRunnable = Runnable { hideBottom() }

        val composeView = ComposeView(context).apply {
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setContent {
                val baseDensity = LocalDensity.current
                val effectiveDensity = if (ScreenUtils.isTv(context)) {
                    Density(baseDensity.density, baseDensity.fontScale * ScreenUtils.TV_FONT_SCALE)
                } else {
                    baseDensity
                }
                CompositionLocalProvider(LocalDensity provides effectiveDensity) {
                    FBoxTheme {
                        VodOverlayCompose()
                    }
                }
            }
        }
        addView(composeView)
    }

    override fun onDown(e: MotionEvent): Boolean {
        portraitEpisodeSwipeTriggered = false
        return super.onDown(e)
    }

    override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
        if (isLock) return true
        if (isPortraitEpisodeSwipe(e1, e2)) {
            if (!portraitEpisodeSwipeTriggered && Math.abs(e2.y - (e1?.y ?: 0f)) >= portraitEpisodeSwipeThreshold()) {
                portraitEpisodeSwipeTriggered = true
                if (e2.y < (e1?.y ?: 0f)) listener?.playNext(false) else listener?.playPre()
                showPortraitEpisodeTitle()
            }
            return true
        }
        return super.onScroll(e1, e2, distanceX, distanceY)
    }

    private fun isPortraitEpisodeSwipe(e1: MotionEvent?, e2: MotionEvent?): Boolean {
        if (e1 == null || e2 == null || !canHandleGesture(e1)) return false
        if (resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return false
        return Math.abs(e2.y - e1.y) > Math.abs(e2.x - e1.x)
    }

    private fun portraitEpisodeSwipeThreshold(): Float =
        resources.displayMetrics.density * PORTRAIT_EPISODE_SWIPE_DP

    private fun showPortraitEpisodeTitle() {
        if (bottomVisible) return
        mHandler.removeCallbacks(portraitEpisodeTitleRunnable)
        portraitTitleVisible = true
        mHandler.postDelayed(portraitEpisodeTitleRunnable, PORTRAIT_EPISODE_TITLE_SHOW_MS)
    }

    private fun showLockView() {
        if (inPreviewMode || resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT || ScreenUtils.isTv(context)) {
            if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) isLock = false
            mHandler.removeCallbacks(lockRunnable)
            lockVisible = false
            return
        }
        lockVisible = true
        mHandler.removeCallbacks(lockRunnable)
        if (isLock) {
            mHandler.postDelayed(lockRunnable, 3000)
        }
    }

    fun setPreviewMode(previewMode: Boolean) {
        this.inPreviewMode = previewMode
        mHandler.removeCallbacks(lockRunnable)
        lockVisible = false
        if (previewMode) {
            sliderSeekFraction = null
            bottomVisible = false
        }
    }

    private fun dialogContext(): Context =
        context.findScreenController() ?: mActivity ?: context

    private fun showSkipTimeDialog(key: String, title: String) {
        myHandle?.removeCallbacks(myRunnable!!)
        skipDialogKey = key
        skipDialogTitle = title
        skipDialogSeconds = mPlayerConfig?.optInt(key, 0) ?: 0
    }

    private fun saveSkipTime(key: String, seconds: Int) {
        val safe = seconds.coerceAtLeast(0)
        try {
            mPlayerConfig?.put(key, safe)
            updatePlayerCfgView()
            listener?.updatePlayerCfg()
        } catch (e: JSONException) {
            e.printStackTrace()
        }
        skipDialogKey = null
        resetAutoHideTimer()
    }

    private fun showScaleDialog() {
        val scaleOptions = arrayListOf(0, 1, 2, 3, 4, 5)
        val currentScale = mPlayerConfig?.optInt("sc", 0) ?: 0
        val dialog = SelectDialog<Int>(dialogContext())
        dialog.setTip("选择画面缩放")
        dialog.setAdapter(
            object : SelectDialogAdapter.SelectDialogInterface<Int> {
                override fun click(value: Int, pos: Int) {
                    dialog.dismiss()
                    try {
                        mPlayerConfig?.put("sc", value)
                        updatePlayerCfgView()
                        listener?.updatePlayerCfg()
                        mControlWrapper?.setScreenScaleType(value)
                    } catch (e: JSONException) {
                        e.printStackTrace()
                    }
                }

                override fun getDisplay(value: Int): String = PlayerHelper.getScaleName(value)
            },
            null,
            scaleOptions,
            scaleOptions.indexOf(currentScale).coerceAtLeast(0)
        )
        dialog.show()
    }

    private fun showSpeedDialog() {
        val speedOptions = arrayListOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        val currentSpeed = (mPlayerConfig?.optDouble("sp", 1.0) ?: 1.0).toFloat()
        val dialog = SelectDialog<Float>(dialogContext())
        dialog.setTip("选择播放倍速")
        dialog.setAdapter(
            object : SelectDialogAdapter.SelectDialogInterface<Float> {
                override fun click(value: Float, pos: Int) {
                    dialog.dismiss()
                    try {
                        mPlayerConfig?.put("sp", value.toDouble())
                        updatePlayerCfgView()
                        listener?.updatePlayerCfg()
                        mControlWrapper?.setSpeed(value)
                    } catch (e: JSONException) {
                        e.printStackTrace()
                    }
                }

                override fun getDisplay(value: Float): String = String.format(Locale.US, "%.2fx", value).replace(".00x", ".0x")
            },
            null,
            speedOptions,
            speedOptions.indexOfFirst { Math.abs(it - currentSpeed) < 0.05f }.coerceAtLeast(2)
        )
        dialog.show()
    }

    private fun showPlayerTypeDialog() {
        val types = arrayListOf(0, 1, 2)
        val current = mPlayerConfig?.optInt("pl", 1) ?: 1
        val dialog = SelectDialog<Int>(dialogContext())
        dialog.setTip("选择播放器内核")
        dialog.setAdapter(
            object : SelectDialogAdapter.SelectDialogInterface<Int> {
                override fun click(value: Int, pos: Int) {
                    dialog.dismiss()
                    try {
                        mPlayerConfig?.put("pl", value)
                        updatePlayerCfgView()
                        listener?.updatePlayerCfg()
                        listener?.replay(false)
                    } catch (e: JSONException) {
                        e.printStackTrace()
                    }
                }

                override fun getDisplay(value: Int): String = PlayerHelper.getPlayerName(value)
            },
            null,
            types,
            types.indexOf(current).coerceAtLeast(0)
        )
        dialog.show()
    }

    private fun cycleIjkCodec() {
        val codes: List<IJKCode> = ApiConfig.get().getIjkCodes().orEmpty()
        if (codes.isEmpty()) return
        val current = mPlayerConfig?.optString("ijk", "") ?: ""
        val idx = codes.indexOfFirst { it.getName() == current }
        val next = codes[(idx + 1) % codes.size]
        try {
            mPlayerConfig?.put("ijk", next.getName())
            updatePlayerCfgView()
            listener?.updatePlayerCfg()
            listener?.replay(false)
        } catch (e: JSONException) {
            e.printStackTrace()
        }
    }

    fun initLandscapePortraitBtnInfo() {
        orientationLabel = if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) "横屏" else "竖屏"
    }

    fun setLandscapePortrait() {
        val act = mActivity ?: return
        act.requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        initLandscapePortraitBtnInfo()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        initLandscapePortraitBtnInfo()
    }

    fun initSubtitleInfo() {
        val textSize = SubtitleHelper.getTextSize(mActivity)
        mSubtitleView?.setTextSize(textSize.toFloat())
        mLyricView?.setTextSize(textSize.toFloat())
    }

    fun showParse(userJxList: Boolean) {
        showParse = userJxList
        if (userJxList) {
            parseList.clear()
            parseList.addAll(ApiConfig.get().getParseBeanList())
            activeParseName = ApiConfig.get().getDefaultParse()?.getName() ?: ""
        }
    }

    fun setPlayerConfig(playerCfg: JSONObject?) {
        this.mPlayerConfig = playerCfg
        updatePlayerCfgView()
    }

    fun updatePlayerCfgView() {
        val cfg = mPlayerConfig ?: return
        try {
            val playerType = cfg.optInt("pl", 1)
            playerLabel = getPlayerShortName(playerType)
            val scale = cfg.optInt("sc", 0)
            scaleLabel = PlayerHelper.getScaleName(scale)
            val speed = cfg.optDouble("sp", 1.0).toFloat()
            speedLabel = String.format(Locale.US, "%.2fx", speed).replace(".00x", ".0x")
            codecLabel = getCodecShortName(cfg.optString("ijk", ""))
            val st = cfg.optInt("st", 0)
            val et = cfg.optInt("et", 0)
            skipStartLabel = if (st > 0) "片头 ${stringForTime(st * 1000)}" else "片头"
            skipEndLabel = if (et > 0) "片尾 ${stringForTime(et * 1000)}" else "片尾"
            hasSkipTime = st > 0 || et > 0
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getPlayerShortName(playerType: Int): String = when (playerType) {
        0 -> "系统"
        1 -> "IJK"
        2 -> "EXO"
        else -> PlayerHelper.getPlayerName(playerType)
    }

    private fun getCodecShortName(codecName: String?): String = when {
        codecName.isNullOrEmpty() -> "默认"
        codecName.contains("硬") -> "硬解"
        codecName.contains("软") -> "软解"
        else -> codecName
    }

    fun setTitle(playTitleInfo: String?) {
        playTitle = playTitleInfo ?: ""
    }

    fun setUrlTitle(playTitleInfo: String?) {
        if (!playTitleInfo.isNullOrEmpty() && playTitle.isEmpty()) {
            playTitle = playTitleInfo
        }
    }

    fun resetSpeed() {
        skipEnd = true
        mHandler.sendEmptyMessage(1004)
    }

    fun setHasDanmu(hasDanmu: Boolean) {
        this.danmuAvailable = hasDanmu
        updateDanmuBtn()
    }

    fun updateDanmuBtn() {
        danmuEnabled = Hawk.get(HawkConfig.DANMU_OPEN, true)
    }

    fun updateDanmuSearchUiBtn() {
        // Always available in unified bar
    }

    interface VodControlListener {
        fun playNext(rmProgress: Boolean)
        fun playPre()
        fun showEpisodeDialog()
        fun prepared()
        fun changeParse(pb: ParseBean)
        fun updatePlayerCfg()
        fun replay(replay: Boolean)
        fun errReplay()
        fun selectSubtitle()
        fun selectAudioTrack()
        fun selectVideoTrack()
        fun showDanmuSetting()
        fun toggleDanmu(): Boolean
        fun searchDanmuUi(longClick: Boolean)
        fun startPlayUrl(url: String, headers: HashMap<String, String>?)
        fun onM3u8ProxyUrl(proxyUrl: String, sourceUrl: String)
        fun clickCast()
        fun setAllowSwitchPlayer(isAllow: Boolean)
    }

    fun setListener(listener: VodControlListener?) {
        this.listener = listener
    }

    private fun resetAutoHideTimer() {
        myHandle?.removeCallbacks(myRunnable!!)
        myHandle?.postDelayed(myRunnable!!, myHandleSeconds.toLong())
    }

    override fun setProgress(duration: Int, position: Int) {
        super.setProgress(duration, position)
        durationMs = duration
        positionMs = position

        // Skip end check
        val et = mPlayerConfig?.optInt("et", 0) ?: 0
        if (sliderSeekFraction == null && et > 0 && duration > 0 && skipEnd &&
            duration - position <= et * 1000L && position > 5000
        ) {
            skipEnd = false
            listener?.playNext(true)
        }
    }

    override fun seekToPosition(position: Int) {
        val duration = safeTimeMs(mControlWrapper.getDuration())
        if (duration <= 0) return
        val target = position.coerceIn(0, duration)
        super.seekToPosition(target)
        durationMs = duration
        positionMs = target
        pauseTimeText = "${stringForTime(target)} / ${stringForTime(duration)}"
        startProgress()
    }

    private fun tvSlideStop(resumePlayback: Boolean = true) {
        if (!simSlideStart) return
        simSlideStart = false
        seekToPosition(simSeekPosition)
        if (resumePlayback && !mControlWrapper.isPlaying()) mControlWrapper.start()
        onSeekGestureFinished(cancelled = false)
    }

    private fun tvSlideStart(dir: Int) {
        val duration = safeTimeMs(mControlWrapper.getDuration())
        if (duration <= 0) return
        if (!simSlideStart) {
            simSlideStart = true
            simSeekPosition = safeTimeMs(mControlWrapper.getCurrentPosition())
        }
        val now = System.currentTimeMillis()
        val step = if (now - lastSlideTime < 250) 15000 else 10000
        lastSlideTime = now
        simSeekPosition = (simSeekPosition.toLong() + dir * step).coerceIn(0L, duration.toLong()).toInt()
        updateSeekUI(safeTimeMs(mControlWrapper.getCurrentPosition()), simSeekPosition, duration)
    }

    private fun handleTimelineKey(event: KeyEvent): Boolean {
        if (!isInPlaybackState()) return false
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            else -> return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> tvSlideStart(direction)
            KeyEvent.ACTION_UP -> tvSlideStop(resumePlayback = false)
            else -> return false
        }
        resetAutoHideTimer()
        return true
    }

    override fun updateSeekUI(curr: Int, seekTo: Int, duration: Int) {
        mHandler.removeCallbacks(hideSeekProgress)
        seekProgressText = "${stringForTime(seekTo)} / ${stringForTime(duration)}"
    }

    override fun onSeekGestureFinished(cancelled: Boolean) {
        mHandler.removeCallbacks(hideSeekProgress)
        if (cancelled) hideSeekProgress.run() else mHandler.postDelayed(hideSeekProgress, 600)
    }

    override fun onPlayStateChanged(playState: Int) {
        super.onPlayStateChanged(playState)
        videoPlayState = playState
        when (playState) {
            VideoView.STATE_PREPARED -> {
                startProgress()
                listener?.prepared()
                val st = mPlayerConfig?.optInt("st", 0) ?: 0
                if (st > 0 && mControlWrapper.getCurrentPosition() < st * 1000L) {
                    mControlWrapper.seekTo(st * 1000L)
                }
                mHandler.sendEmptyMessage(1004)
            }
            VideoView.STATE_PLAYING, VideoView.STATE_PAUSED, VideoView.STATE_BUFFERED -> startProgress()
            VideoView.STATE_PLAYBACK_COMPLETED -> {
                resetSeekControls()
                listener?.playNext(true)
            }
            VideoView.STATE_IDLE, VideoView.STATE_PREPARING, VideoView.STATE_ERROR,
            VideoView.STATE_START_ABORT -> resetSeekControls()
        }
    }

    private fun resetSeekControls() {
        stopProgress()
        sliderSeekFraction = null
        durationMs = 0
        positionMs = 0
        simSlideStart = false
        onSeekGestureFinished(cancelled = true)
    }

    fun isBottomVisible(): Boolean = bottomVisible

    private fun showBottomControls() {
        if (inPreviewMode) return
        bottomVisible = true
        portraitTitleVisible = false
        hidePauseRoot()
        startProgress()
        showLockView()
        resetAutoHideTimer()
    }

    fun showBottom() {
        mHandler.removeMessages(1003)
        mHandler.sendEmptyMessage(1002)
    }

    fun showUpBottom() {
        showBottom()
    }

    fun hideBottom() {
        mHandler.removeMessages(1002)
        mHandler.sendEmptyMessage(1003)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        myHandle?.removeCallbacks(myRunnable!!)
        if (super.onKeyEvent(event)) return true
        val keyCode = event.keyCode
        val action = event.action
        if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && keyCode == KeyEvent.KEYCODE_MENU) {
            listener?.showEpisodeDialog()
            hideBottom()
            return true
        }
        if (bottomVisible) {
            resetAutoHideTimer()
            return super.dispatchKeyEvent(event)
        }
        if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && videoPlayState == VideoView.STATE_ERROR &&
            (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        ) {
            showBottom()
            return true
        }
        val isInPlayback = isInPlaybackState()
        if (action == KeyEvent.ACTION_DOWN) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    if (isInPlayback) {
                        val dir = if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) 1 else -1
                        tvSlideStart(dir)
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (isInPlayback) {
                        if (event.repeatCount == 0) togglePlay()
                        return true
                    }
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if (isInPlayback) {
                        if (!mControlWrapper.isPlaying()) mControlWrapper.start()
                        return true
                    }
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (isInPlayback) {
                        if (mControlWrapper.isPlaying()) mControlWrapper.pause()
                        return true
                    }
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> if (event.repeatCount == 0) {
                    listener?.playNext(false); return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> if (event.repeatCount == 0) {
                    listener?.playPre(); return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (!bottomVisible) {
                        showBottom()
                        return true
                    }
                }
            }
        } else if (action == KeyEvent.ACTION_UP) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
            ) {
                if (isInPlayback) {
                    tvSlideStop()
                    return true
                }
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            ) {
                if (isInPlayback) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun speedPlayStart() {
        fromLongPress = true
        try {
            speedOld = (mPlayerConfig?.optDouble("sp", 1.0) ?: 1.0).toFloat()
            mPlayerConfig?.put("sp", 3.0)
            updatePlayerCfgView()
            listener?.updatePlayerCfg()
            mControlWrapper?.setSpeed(3.0f)
            speed3xVisible = true
        } catch (f: JSONException) {
            f.printStackTrace()
        }
    }

    private fun speedPlayEnd() {
        if (!fromLongPress) return
        fromLongPress = false
        try {
            mPlayerConfig?.put("sp", speedOld.toDouble())
            updatePlayerCfgView()
            listener?.updatePlayerCfg()
            mControlWrapper?.setSpeed(speedOld)
        } catch (f: JSONException) {
            f.printStackTrace()
        }
        speed3xVisible = false
    }

    override fun onLongPress(e: MotionEvent) {
        if (!isLock && videoPlayState != VideoView.STATE_PAUSED) {
            speedPlayStart()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            speedPlayEnd()
            if (isLock && e.actionMasked == MotionEvent.ACTION_UP) {
                showLockView()
                return true
            }
        }
        if (isLock) return true
        return super.onTouchEvent(e)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (bottomVisible) return super.onKeyDown(keyCode, event)
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && event.repeatCount == 0) {
            isLongPressTriggered = false
            mLongPressRunnable = Runnable {
                speedPlayStart()
                isLongPressTriggered = true
            }
            mmHandler.postDelayed(mLongPressRunnable!!, LONG_PRESS_DELAY)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            mLongPressRunnable?.let {
                mmHandler.removeCallbacks(it)
                mLongPressRunnable = null
            }
            if (isLongPressTriggered) {
                speedPlayEnd()
            } else if (!bottomVisible) {
                showUpBottom()
            } else {
                return super.onKeyUp(keyCode, event)
            }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        if (isLock) {
            showLockView()
            return true
        }
        myHandle?.removeCallbacks(myRunnable!!)
        if (!bottomVisible) showBottom() else hideBottom()
        return true
    }

    override fun onBackPressed(): Boolean {
        if (skipDialogKey != null) {
            skipDialogKey = null
            return true
        }
        if (moreDialogVisible) {
            moreDialogVisible = false
            return true
        }
        if (isClickBackBtn) {
            isClickBackBtn = false
            if (bottomVisible) hideBottom()
            return false
        }
        if (super.onBackPressed()) return true
        if (bottomVisible) {
            hideBottom()
            return true
        }
        return false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        mHandler.post(statusTickRunnable)
        if (isInPlaybackState()) startProgress()
    }

    override fun onDetachedFromWindow() {
        resetSeekControls()
        super.onDetachedFromWindow()
        mHandler.removeCallbacks(statusTickRunnable)
        myHandle?.let { handler -> myRunnable?.let(handler::removeCallbacks) }
        mHandler.removeCallbacks(lockRunnable)
        mHandler.removeCallbacks(portraitEpisodeTitleRunnable)
    }

    fun getWebPlayUrlIfNeeded(webPlayUrl: String?): String? {
        if (webPlayUrl != null && !webPlayUrl.contains("127.0.0.1:9978") && webPlayUrl.contains(".m3u8")) {
            try {
                val urlEncode = URLEncoder.encode(webPlayUrl, "UTF-8")
                return ControlManager.get().getAddress(true) + "proxy?go=bom&url=" + urlEncode
            } catch (e: UnsupportedEncodingException) {
                e.printStackTrace()
            }
        }
        return webPlayUrl
    }

    fun encodeUrl(url: String?): String? = try {
        if (url == null) null else URLEncoder.encode(url, "UTF-8")
    } catch (_: Exception) {
        url
    }

    fun switchPlayer(): Boolean {
        try {
            val playerType = mPlayerConfig?.getInt("pl") ?: 0
            val pType = if (playerType == 1) 2 else if (playerType == 2) 1 else playerType
            if (pType != playerType) {
                mPlayerConfig?.put("pl", pType)
                updatePlayerCfgView()
                listener?.updatePlayerCfg()
            } else {
                return true
            }
        } catch (e: Exception) {
            LOG.i("echo-switchPlayer error: " + e.message)
            return true
        }
        return false
    }

    fun playM3u8(url: String, headers: HashMap<String, String>?) {
        if (url.contains("url=")) {
            listener?.startPlayUrl(url, headers)
            return
        }
        OkGo.getInstance().cancelTag("m3u8-1")
        OkGo.getInstance().cancelTag("m3u8-2")
        val okGoHeaders = HttpHeaders()
        headers?.forEach { (k, v) -> okGoHeaders.put(k, v) }
        OkGo.get<String>(url)
            .tag("m3u8-1")
            .headers(okGoHeaders)
            .execute(object : AbsCallback<String>() {
                override fun onSuccess(response: Response<String>) {
                    val content = response.body() ?: ""
                    if (!content.startsWith("#EXTM3U")) {
                        listener?.startPlayUrl(url, headers)
                        return
                    }
                    val forwardUrl = extractForwardUrl(url, content)
                    if (forwardUrl.isEmpty()) {
                        processM3u8Content(url, content, headers)
                    } else {
                        fetchAndProcessForwardUrl(forwardUrl, headers, okGoHeaders, url)
                    }
                }

                override fun convertResponse(response: okhttp3.Response): String =
                    response.body()?.string() ?: ""

                override fun onError(response: Response<String>) {
                    super.onError(response)
                    listener?.startPlayUrl(url, headers)
                }
            })
    }

    private fun extractForwardUrl(baseUrl: String, content: String): String {
        val lines = content.split("\r?\n".toRegex(), limit = 50).toTypedArray()
        for (i in lines.indices) {
            if (lines[i].trim().startsWith("#EXT-X-STREAM-INF")) {
                for (j in i + 1 until lines.size) {
                    val targetLine = lines[j].trim()
                    if (targetLine.isEmpty()) continue
                    if (!targetLine.startsWith("#") && (targetLine.endsWith(".m3u8") || targetLine.contains(".m3u8?"))) {
                        return resolveForwardUrl(baseUrl, targetLine)
                    }
                }
            }
        }
        return ""
    }

    private fun processM3u8Content(url: String, content: String, headers: HashMap<String, String>?) {
        val basePath = url.substring(0, url.lastIndexOf('/') + 1)
        RemoteServer.m3u8Content = M3u8.purify(basePath, content)
        if (RemoteServer.m3u8Content == null || M3u8.currentAdCount == 0) {
            listener?.startPlayUrl(url, headers)
        } else {
            val proxyUrl = ControlManager.get().getAddress(true) + "proxyM3u8"
            listener?.onM3u8ProxyUrl(proxyUrl, url)
            listener?.startPlayUrl(proxyUrl, headers)
            Toast.makeText(context, "已移除视频广告 " + M3u8.currentAdCount + " 条", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchAndProcessForwardUrl(
        forwardUrl: String,
        headers: HashMap<String, String>?,
        okGoHeaders: HttpHeaders,
        fallbackUrl: String
    ) {
        OkGo.get<String>(forwardUrl)
            .tag("m3u8-2")
            .headers(okGoHeaders)
            .execute(object : AbsCallback<String>() {
                override fun onSuccess(response: Response<String>) {
                    processM3u8Content(forwardUrl, response.body() ?: "", headers)
                }

                override fun convertResponse(response: okhttp3.Response): String =
                    response.body()?.string() ?: ""

                override fun onError(response: Response<String>) {
                    super.onError(response)
                    listener?.startPlayUrl(fallbackUrl, headers)
                }
            })
    }

    private fun resolveForwardUrl(baseUrl: String, line: String): String = try {
        URL(URL(baseUrl), line).toString()
    } catch (_: MalformedURLException) {
        line
    }

    fun firstUrlByArray(url: String): String {
        var result = url
        try {
            val urlArray = JSONArray(url)
            for (i in 0 until urlArray.length()) {
                val item = urlArray.getString(i)
                if (item.contains("http")) {
                    result = item
                    break
                }
            }
        } catch (_: JSONException) {
        }
        return result
    }

    fun evaluateScript(sourceBean: SourceBean, url: String, web_view: WebView?, xWalk_view: XWalkView?) {
        var clickSelector = sourceBean.clickSelector.trim()
        clickSelector = if (clickSelector.isEmpty()) VideoParseRuler.getHostScript(url) else clickSelector
        if (clickSelector.isNotEmpty()) {
            val js = if (clickSelector.contains(";") && !clickSelector.endsWith(";")) {
                val parts = clickSelector.split(";".toRegex(), limit = 2).toTypedArray()
                if (!url.contains(parts[0])) return
                parts[1].trim()
            } else {
                clickSelector.trim()
            }
            if (web_view != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    web_view.evaluateJavascript(js, null)
                } else {
                    web_view.loadUrl("javascript:$js")
                }
            }
            xWalk_view?.evaluateJavascript(js, null)
        }
    }

    fun stopOther() {
        Thunder.stop(false)
        Jianpian.finish()
        App.getInstance().setDashData(null)
    }

    @Composable
    private fun VodOverlayCompose() {
        val isTv = ScreenUtils.isTv(context)
        val firstActionFocus = remember { FocusRequester() }

        LaunchedEffect(bottomVisible) {
            if (bottomVisible && isTv) {
                runCatching { firstActionFocus.requestFocus() }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Top bar (when bottom menu, portrait swipe title, or pause is active)
            AnimatedVisibility(
                visible = !inPreviewMode && (bottomVisible || portraitTitleVisible || pauseVisible),
                enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(160)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(ComposeColor(0xCC000000), ComposeColor.Transparent)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isTv && bottomVisible) {
                        FBoxFocusableSurface(
                            onClick = {
                                if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
                                    setLandscapePortrait()
                                    hideBottom()
                                } else {
                                    isClickBackBtn = true
                                    @Suppress("DEPRECATION")
                                    mActivity?.onBackPressed()
                                }
                            },
                            modifier = Modifier.size(36.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("←", color = ComposeColor.White, fontSize = 16.sp)
                        }
                    }
                    Text(
                        text = playTitle,
                        color = ComposeColor.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (videoSizeText.isNotEmpty()) {
                        Text(videoSizeText, color = FBoxColors.Accent, fontSize = 12.sp)
                    }
                    if (netSpeedBpsText.isNotEmpty()) {
                        Text(netSpeedBpsText, color = FBoxColors.TextSecondary, fontSize = 12.sp)
                    }
                    if (sysTimeText.isNotEmpty()) {
                        Text(sysTimeText, color = ComposeColor.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (!inPreviewMode && !(bottomVisible || portraitTitleVisible || pauseVisible) && screenDisplayAlways) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ComposeColor(0x88000000))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (netSpeedBpsText.isNotEmpty()) {
                        Text(netSpeedBpsText, color = ComposeColor.White, fontSize = 11.sp)
                    }
                    if (sysTimeText.isNotEmpty()) {
                        Text(sysTimeText, color = ComposeColor.White, fontSize = 11.sp)
                    }
                }
            }

            // Center indicators
            if (loadingVisible) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = FBoxColors.BorderFocused)
                    if (netSpeedText.isNotEmpty()) {
                        Text(netSpeedText, color = ComposeColor.White, fontSize = 12.sp)
                    }
                }
            }

            AnimatedVisibility(
                visible = !inPreviewMode && pauseVisible && !bottomVisible && seekProgressText == null,
                enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
                exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.94f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ComposeColor(0xB3000000))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("已暂停", color = ComposeColor.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (pauseTimeText.isNotEmpty()) {
                        Text(pauseTimeText, color = FBoxColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            }

            AnimatedVisibility(
                visible = speed3xVisible,
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.9f),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 54.dp)
            ) {
                Text(
                    text = "3.0x 倍速播放中",
                    color = ComposeColor.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ComposeColor(0xB3000000))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            AnimatedVisibility(
                visible = seekProgressText != null,
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.92f),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = seekProgressText.orEmpty(),
                    color = ComposeColor.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ComposeColor(0xB3000000))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }

            AnimatedVisibility(
                visible = slideInfoVisible && slideInfoText.isNotEmpty(),
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.92f),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = slideInfoText,
                    color = ComposeColor.White,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ComposeColor(0xB3000000))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }

            if (lockVisible && !isTv && !inPreviewMode) {
                FBoxFocusableSurface(
                    onClick = {
                        isLock = !isLock
                        if (isLock) hideBottom()
                        showLockView()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 18.dp)
                        .size(44.dp),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text(if (isLock) "🔒" else "🔓", fontSize = 18.sp)
                }
            }

            // Unified Bottom Control Panel (TV + Mobile)
            AnimatedVisibility(
                visible = bottomVisible && !inPreviewMode,
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(180)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(ComposeColor.Transparent, ComposeColor(0xE60D1118))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Optional Parse line selector
                    if (showParse && parseList.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(parseList, key = { it.getName() ?: it.getUrl() ?: "" }) { pb ->
                                val selected = pb.getName() == activeParseName
                                FBoxFocusableSurface(
                                    onClick = {
                                        ApiConfig.get().setDefaultParse(pb)
                                        activeParseName = pb.getName() ?: ""
                                        listener?.changeParse(pb)
                                        hideBottom()
                                    },
                                    selected = selected,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = pb.getName() ?: "解析",
                                        color = if (selected) ComposeColor(0xFF02F8E1) else FBoxColors.TextPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Progress bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val seekFraction = sliderSeekFraction
                        val displayedPosition = if (seekFraction == null) positionMs else
                            (durationMs * seekFraction.toDouble()).toInt()
                        val progress = if (durationMs > 0) {
                            seekFraction ?: (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Text(stringForTime(displayedPosition), color = ComposeColor.White, fontSize = 12.sp)
                        Slider(
                            value = progress,
                            enabled = durationMs > 0,
                            onValueChange = { fraction ->
                                sliderSeekFraction = fraction
                                myHandle?.removeCallbacks(myRunnable!!)
                            },
                            onValueChangeFinished = {
                                val fraction = sliderSeekFraction
                                sliderSeekFraction = null
                                if (fraction != null && durationMs > 0) {
                                    seekToPosition((durationMs * fraction.toDouble()).toInt())
                                }
                                resetAutoHideTimer()
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = FBoxColors.BorderFocused,
                                activeTrackColor = FBoxColors.BorderFocused,
                                inactiveTrackColor = ComposeColor(0x44FFFFFF)
                            ),
                            modifier = Modifier.weight(1f)
                                .semantics { contentDescription = "播放进度" }
                                .onPreviewKeyEvent { handleTimelineKey(it.nativeKeyEvent) }
                        )
                        Text(stringForTime(durationMs), color = FBoxColors.TextSecondary, fontSize = 12.sp)
                    }

                    // Unified action chips
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        item(key = "pre") {
                            ControlChip("上集", modifier = Modifier.focusRequester(firstActionFocus)) {
                                listener?.playPre()
                                hideBottom()
                            }
                        }
                        item(key = "next") {
                            ControlChip("下集") {
                                listener?.playNext(false)
                                hideBottom()
                            }
                        }
                        item(key = "episode") {
                            ControlChip("选集") {
                                hideBottom()
                                listener?.showEpisodeDialog()
                            }
                        }
                        item(key = "speed") {
                            ControlChip("倍速 $speedLabel") {
                                resetAutoHideTimer()
                                showSpeedDialog()
                            }
                        }
                        item(key = "danmu") {
                            ControlChip(
                                label = if (danmuEnabled) "弹幕 开" else "弹幕 关",
                                selected = danmuEnabled,
                                onLongClick = {
                                    hideBottom()
                                    listener?.showDanmuSetting()
                                }
                            ) {
                                danmuEnabled = listener?.toggleDanmu() ?: !danmuEnabled
                                resetAutoHideTimer()
                            }
                        }
                        item(key = "cast") {
                            ControlChip("投屏") {
                                hideBottom()
                                listener?.clickCast()
                            }
                        }
                        item(key = "search_danmu") {
                            ControlChip(
                                label = "搜弹幕",
                                onLongClick = {
                                    hideBottom()
                                    listener?.searchDanmuUi(true)
                                }
                            ) {
                                hideBottom()
                                listener?.searchDanmuUi(false)
                            }
                        }
                        item(key = "skip_start") {
                            ControlChip(skipStartLabel) {
                                showSkipTimeDialog("st", "设置片头跳过时间")
                            }
                        }
                        item(key = "skip_end") {
                            ControlChip(skipEndLabel) {
                                showSkipTimeDialog("et", "设置片尾跳过时间")
                            }
                        }
                        item(key = "more") {
                            ControlChip("更多") {
                                myHandle?.removeCallbacks(myRunnable!!)
                                moreDialogVisible = true
                            }
                        }
                    }
                }
            }

            // 3x3 More Playback Settings Modal
            if (moreDialogVisible) {
                MoreSettingsDialog(
                    isTv = isTv,
                    onDismiss = {
                        moreDialogVisible = false
                        resetAutoHideTimer()
                    }
                )
            }

            // Skip time Modal
            val activeSkipKey = skipDialogKey
            if (activeSkipKey != null) {
                SkipTimeDialog(
                    title = skipDialogTitle,
                    seconds = skipDialogSeconds,
                    onAdjust = { delta -> skipDialogSeconds = (skipDialogSeconds + delta).coerceAtLeast(0) },
                    onUseCurrent = {
                        val curSec = if (activeSkipKey == "st") {
                            positionMs / 1000
                        } else {
                            (durationMs - positionMs).coerceAtLeast(0) / 1000
                        }
                        skipDialogSeconds = curSec.coerceAtLeast(0)
                    },
                    onClear = { skipDialogSeconds = 0 },
                    onConfirm = { saveSkipTime(activeSkipKey, skipDialogSeconds) },
                    onDismiss = {
                        skipDialogKey = null
                        resetAutoHideTimer()
                    }
                )
            }
        }
    }

    @Composable
    private fun ControlChip(
        label: String,
        modifier: Modifier = Modifier,
        selected: Boolean = false,
        onLongClick: (() -> Unit)? = null,
        onClick: () -> Unit
    ) {
        FBoxFocusableSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            selected = selected,
            modifier = modifier.height(36.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = label,
                color = if (selected) ComposeColor(0xFF02F8E1) else FBoxColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }

    @Composable
    private fun MoreSettingsDialog(isTv: Boolean, onDismiss: () -> Unit) {
        val tiles: List<Pair<String, () -> Unit>> = listOf(
            "重试" to { onDismiss(); hideBottom(); listener?.errReplay(); Unit },
            "刷新" to { onDismiss(); hideBottom(); listener?.replay(false); Unit },
            "画面 $scaleLabel" to { onDismiss(); showScaleDialog() },
            "内核 $playerLabel" to { onDismiss(); showPlayerTypeDialog() },
            "解码 $codecLabel" to { onDismiss(); cycleIjkCodec() },
            "字幕" to { onDismiss(); hideBottom(); listener?.selectSubtitle(); Unit },
            "音轨" to { onDismiss(); hideBottom(); listener?.selectAudioTrack(); Unit },
            "画质" to { onDismiss(); hideBottom(); listener?.selectVideoTrack(); Unit },
            if (isTv) {
                (if (screenDisplayAlways) "常显 开" else "常显 关") to {
                    screenDisplayAlways = !screenDisplayAlways
                    Hawk.put(HawkConfig.SCREEN_DISPLAY, if (screenDisplayAlways) VISIBLE else GONE)
                    Unit
                }
            } else {
                orientationLabel to { onDismiss(); setLandscapePortrait() }
            }
        )
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 480.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(FBoxColors.Card)
                    .border(1.dp, FBoxColors.Border, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "播放设置",
                    color = FBoxColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                tiles.chunked(3).forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTiles.forEach { (label, action) ->
                            FBoxFocusableSurface(
                                onClick = action,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = FBoxColors.TextPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (hasSkipTime) {
                    FBoxFocusableSurface(
                        onClick = {
                            try {
                                mPlayerConfig?.put("st", 0)
                                mPlayerConfig?.put("et", 0)
                                updatePlayerCfgView()
                                listener?.updatePlayerCfg()
                            } catch (_: JSONException) {
                            }
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("重置片头片尾", color = FBoxColors.Danger, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    @Composable
    private fun SkipTimeDialog(
        title: String,
        seconds: Int,
        onAdjust: (Int) -> Unit,
        onUseCurrent: () -> Unit,
        onClear: () -> Unit,
        onConfirm: () -> Unit,
        onDismiss: () -> Unit
    ) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 440.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(FBoxColors.Card)
                    .border(1.dp, FBoxColors.Border, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(title, color = FBoxColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "当前设置：${stringForTime(seconds * 1000)} (${seconds}秒)",
                    color = FBoxColors.Accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(-15 to "-15s", -5 to "-5s", 5 to "+5s", 15 to "+15s").forEach { (delta, lbl) ->
                        FBoxFocusableSurface(
                            onClick = { onAdjust(delta) },
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(lbl, color = FBoxColors.TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FBoxFocusableSurface(
                        onClick = onUseCurrent,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("使用当前进度", color = FBoxColors.TextPrimary, fontSize = 13.sp)
                    }
                    FBoxFocusableSurface(
                        onClick = onClear,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("归零", color = FBoxColors.Danger, fontSize = 13.sp)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FBoxFocusableSurface(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("取消", color = FBoxColors.TextSecondary, fontSize = 14.sp)
                    }
                    FBoxFocusableSurface(
                        onClick = onConfirm,
                        selected = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("确定", color = FBoxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
