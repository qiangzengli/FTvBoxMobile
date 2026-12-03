package com.fbox.mobile

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.os.PersistableBundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fbox.mobile.ScreenScenario
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.base.DefaultFailureHandler
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.CoordinatesProvider
import androidx.test.espresso.action.GeneralLocation
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.pressImeActionButton
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.action.ViewActions.swipeDown
import androidx.test.espresso.action.ViewActions.swipeRight
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.hasFocus
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isSelected
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.viewpager.widget.ViewPager
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.BaseViewHolder
import com.github.tvbox.osc.R
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.LivePlayerManager
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.ui.activity.CollectionScreen
import com.github.tvbox.osc.ui.activity.DetailScreen
import com.github.tvbox.osc.ui.activity.FastSearchScreen
import com.github.tvbox.osc.ui.activity.HomeScreen
import com.github.tvbox.osc.ui.activity.HistoryScreen
import com.github.tvbox.osc.ui.activity.LiveScreen
import com.github.tvbox.osc.ui.activity.LocalFileScreen
import com.github.tvbox.osc.ui.activity.MainActivity
import com.github.tvbox.osc.ui.activity.PushScreen
import com.github.tvbox.osc.ui.activity.SearchScreen
import com.github.tvbox.osc.ui.activity.SettingsScreen
import com.github.tvbox.osc.ui.dialog.ApiDialog
import com.github.tvbox.osc.ui.dialog.BaseDialog
import com.github.tvbox.osc.ui.dialog.EpisodeDialog
import com.github.tvbox.osc.ui.dialog.GridFilterDialog
import com.github.tvbox.osc.ui.section.HomeSection
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.M3u8
import com.github.tvbox.osc.util.Proxy
import com.github.tvbox.osc.util.ScreenUtils
import com.github.tvbox.osc.viewmodel.SourceViewModel
import com.orhanobut.hawk.Hawk
import fi.iki.elonen.NanoHTTPD
import org.hamcrest.Matcher
import org.hamcrest.Matchers.not
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.doikki.videoplayer.player.VideoView
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayList
import java.util.Arrays
import java.util.LinkedHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.function.BooleanSupplier

@RunWith(AndroidJUnit4::class)
class NativeBehaviorTest {
    @get:Rule
    val preferences = HawkPreferencesCheckpoint()

    private var server: FixtureServer? = null
    private lateinit var context: Context
    private var lastHomeStatus = ""
    private val previousSettings = LinkedHashMap<String, Any>()
    private var fixtureSettingsCaptured = false
    private val fixtureSettings = arrayOf(
        HawkConfig.LIVE_API_URL, HawkConfig.API_URL, HawkConfig.HOME_API,
        HawkConfig.HOME_REC, HawkConfig.HOME_REC_STYLE, HawkConfig.DEFAULT_LOAD_LIVE
    )

    @Before
    @Throws(Exception::class)
    fun loadFixtureConfig() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        // Android 17 can stall PixelCopy while Espresso captures a failed interaction.
        // Keep the original failure report and the explicit screenshots below.
        Espresso.setFailureHandler(DefaultFailureHandler(context, false))
        InstrumentationRegistry.getInstrumentation().context.assets.open("smoke.mp4").use { input ->
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            var count: Int
            while (input.read(buffer).also { count = it } >= 0) bytes.write(buffer, 0, count)
            server = FixtureServer(bytes.toByteArray())
        }
        server?.start()
        SourceViewModel.clearRuntimeCache()
        val s = server!!
        for (key in fixtureSettings) {
            if (Hawk.contains(key)) Hawk.get<Any>(key)?.let { previousSettings[key] = it }
        }
        fixtureSettingsCaptured = true
        Hawk.put(HawkConfig.LIVE_API_URL, s.base() + "/config")
        Hawk.put(HawkConfig.API_URL, s.base() + "/config")
        Hawk.put(HawkConfig.HOME_API, "phone-fixture")
        Hawk.put(HawkConfig.HOME_REC, 1)
        Hawk.put(HawkConfig.HOME_REC_STYLE, true)
        Hawk.put(HawkConfig.DEFAULT_LOAD_LIVE, false)
        val loaded = CountDownLatch(1)
        val error = AtomicReference<String>()
        ApiConfig.get().loadConfig(false, object : ApiConfig.LoadConfigCallback {
            override fun success() {
                loaded.countDown()
            }

            override fun notice(message: String) {}

            override fun error(message: String) {
                error.set(message)
                loaded.countDown()
            }
        }, null)
        assertTrue("Config load timed out", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
    }

    @After
    fun closeServer() {
        Espresso.setFailureHandler(DefaultFailureHandler(context))
        server?.stop()
        if (!fixtureSettingsCaptured) return
        val staleFixture = previousSettings[HawkConfig.HOME_API] == "phone-fixture" &&
            (previousSettings[HawkConfig.API_URL] as? String)?.startsWith("http://127.0.0.1:") == true
        for (key in fixtureSettings) {
            val value = previousSettings[key]
            val staleSourceSetting = key == HawkConfig.API_URL || key == HawkConfig.LIVE_API_URL || key == HawkConfig.HOME_API
            if (value == null || (staleFixture && staleSourceSetting)) {
                Hawk.delete(key)
            } else {
                Hawk.put(key, value)
            }
        }
    }

    @Test
    fun hlsCleanupAndProxyKeepPlayableSegments() {
        val base = server!!.base()
        val playlist = buildString {
            append("#EXTM3U\n#EXT-X-TARGETDURATION:10\n")
            for (i in 1..20) {
                if (i == 11) {
                    append("#EXT-X-CUE-OUT:8\n#EXTINF:8,\nads/preroll.ts\n#EXT-X-CUE-IN\n")
                }
                append("#EXTINF:10,\nsegment").append(i.toString().padStart(4, '0')).append(".ts\n")
            }
            append("#EXT-X-ENDLIST\n")
        }
        for (content in listOf(playlist, playlist.trimEnd(), playlist.replace("\n", "\r\n"))) {
            val cleaned = M3u8.purify("$base/hls.m3u8", content)!!
            assertFalse(cleaned.contains("preroll.ts"))
            assertTrue(cleaned.contains("$base/segment0001.ts"))
            assertTrue(cleaned.contains("$base/segment0020.ts"))
            assertTrue(cleaned.contains("#EXT-X-ENDLIST"))
        }
        val response = Proxy.itv(mapOf("url" to "$base/hls.m3u8", "type" to "m3u8"))
        assertNotNull("The HLS proxy returned no playlist", response)
        assertEquals(200, response!![0])
        val rewritten = (response[2] as java.io.InputStream).bufferedReader().use { it.readText() }
        assertTrue(rewritten.contains("#EXT-X-ENDLIST"))
        assertFalse(rewritten.lineSequence().any { it == "segment0001.ts" })
        assertTrue(rewritten.contains("type=media"))
    }

    @Test
    fun livePlayerAcceptsLegacyStringPreferences() {
        Hawk.put(HawkConfig.PLAY_TYPE, 2)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for (stored in listOf("2", 2, "invalid")) {
                Hawk.put(HawkConfig.LIVE_PLAY_TYPE, stored)
                val video = VideoView<xyz.doikki.videoplayer.player.AbstractPlayer>(context)
                try {
                    val manager = LivePlayerManager()
                    manager.init(video)
                    assertEquals(2, manager.getLivePlayerType())
                    assertEquals(2, Hawk.get<Any>(HawkConfig.LIVE_PLAY_TYPE))
                } finally {
                    video.release()
                }
            }
        }
    }

    @Test
    fun detailAndSearchRestoreSourcesBeforeLoadingAfterProcessDeath() {
        val s = server!!
        val clear = ApiConfig::class.java.getDeclaredMethod("resetConfigData").apply { isAccessible = true }
        InstrumentationRegistry.getInstrumentation().runOnMainSync { clear.invoke(ApiConfig.get()) }
        val detailIntent = Intent(context, DetailScreen::class.java)
            .putExtra("id", s.itemId()).putExtra("sourceKey", "phone-fixture")
            .putExtra("title", "手机播放测试")
        try {
            ScreenScenario.launch<DetailScreen>(detailIntent).use { detail ->
                await(BooleanSupplier {
                    val ready = booleanArrayOf(false)
                    detail.onActivity { activity ->
                        ready[0] = activity.requireViewById<VideoView<*>>(R.id.mVideoView)?.getDuration()?.let { it > 0 } == true
                    }
                    ready[0]
                })
                assertNotNull(ApiConfig.get().getSource("phone-fixture"))
            }
            InstrumentationRegistry.getInstrumentation().runOnMainSync { clear.invoke(ApiConfig.get()) }
            val searchIntent = Intent(context, FastSearchScreen::class.java).putExtra("title", "手机播放测试")
            ScreenScenario.launch<FastSearchScreen>(searchIntent).use { search ->
                await(BooleanSupplier {
                    val ready = booleanArrayOf(false)
                    search.onActivity { activity ->
                        val grid = activity.requireViewById<RecyclerView>(R.id.mGridView)
                        ready[0] = grid?.adapter?.itemCount?.let { it > 0 } == true
                    }
                    ready[0]
                })
            }
        } finally {
            RoomDataManger.getVodInfo("phone-fixture", s.itemId())?.let {
                RoomDataManger.deleteVodRecord("phone-fixture", it)
            }
        }
    }

    @Test
    fun historyRestoresSourcesAndResumesTheRecordedEpisode() {
        val s = server!!
        s.episodeCount = 3
        val record = VodInfo().apply {
            id = s.itemId()
            sourceKey = "phone-fixture"
            name = "恢复历史测试"
            playFlag = "direct"
            playIndex = 1
            playNote = "第2集"
        }
        RoomDataManger.insertVodRecord("phone-fixture", record)
        val clear = ApiConfig::class.java.getDeclaredMethod("resetConfigData").apply { isAccessible = true }
        InstrumentationRegistry.getInstrumentation().runOnMainSync { clear.invoke(ApiConfig.get()) }
        val resumed = AtomicReference<DetailScreen>()
        try {
            ScreenScenario.launch(HistoryScreen::class.java).use {
                onView(withText("恢复历史测试")).perform(click())
                await(BooleanSupplier {
                    val ready = booleanArrayOf(false)
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        for (host in ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
                            val activity = (host as? com.github.tvbox.osc.ui.activity.MainActivity)?.currentScreen ?: continue
                            if (activity is DetailScreen) {
                                resumed.set(activity)
                                ready[0] = activity.requireViewById<VideoView<*>>(R.id.mVideoView)?.getDuration()?.let { it > 0 } == true
                            }
                        }
                    }
                    ready[0]
                })
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    val info = RoomDataManger.getVodInfo("phone-fixture", s.itemId())!!
                    assertEquals("direct", info.playFlag)
                    assertEquals(1, info.playIndex)
                    val title = resumed.get().requireViewById<TextView>(R.id.tv_info_name1).text.toString()
                    assertTrue("The player resumed the wrong episode: $title", title.contains("第2集"))
                }
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { resumed.get()?.finish() }
            RoomDataManger.deleteVodRecord("phone-fixture", record)
        }
    }

    @Test
    fun mixedEpisodeNamesSortAndResumeTheRecordedVideo() {
        val s = server!!
        val expected = (1..45).map { if (it in 10..19) "普通话版($it)" else "$it(普通话版)" }
        s.episodeNames = (10..19).map { "普通话版($it)" } + (1..45).map { "$it(普通话版)" }
        val record = VodInfo().apply {
            id = s.itemId()
            sourceKey = "phone-fixture"
            name = "混合集名续播测试"
            playFlag = "direct"
            playIndex = 19
            playNote = "10(普通话版)" // This alias will be removed in favor of 普通话版(10).
        }
        val preview = Hawk.get(HawkConfig.SHOW_PREVIEW, true)
        Hawk.put(HawkConfig.SHOW_PREVIEW, true)
        RoomDataManger.insertVodRecord("phone-fixture", record)
        try {
            val intent = Intent(context, DetailScreen::class.java)
                .putExtra("id", s.itemId()).putExtra("sourceKey", "phone-fixture")
                .putExtra("title", "混合集名续播测试")
            ScreenScenario.launch<DetailScreen>(intent).use { detail ->
                await(BooleanSupplier {
                    val prepared = booleanArrayOf(false)
                    detail.onActivity { activity ->
                        val player = activity.requireViewById<VideoView<*>>(R.id.mVideoView)
                        prepared[0] = player?.getDuration()?.let { it > 0 } == true
                        if (prepared[0]) player.pause()
                    }
                    prepared[0]
                })
                detail.onActivity { activity ->
                    val list = activity.requireViewById<RecyclerView>(R.id.mGridView)
                    val adapter = list.adapter as BaseQuickAdapter<*, *>
                    assertEquals(expected, adapter.data.map { (it as VodInfo.VodSeries).name })
                    val saved = RoomDataManger.getVodInfo("phone-fixture", s.itemId())!!
                    assertEquals(9, saved.playIndex)
                    assertEquals("普通话版(10)", saved.playNote)
                    val title = activity.requireViewById<TextView>(R.id.tv_info_name1).text.toString()
                    assertTrue("History resumed a different video: $title", title.contains("普通话版(10)"))
                }
                if (ScreenUtils.isTv(context)) {
                    onView(withId(R.id.mSeriesSortTv)).check(matches(isDisplayed()))
                } else {
                    onView(withId(R.id.mSeriesSortTv)).perform(scrollTo())
                }
                screenshot("mixed-episode-order")
                detail.onActivity { activity ->
                    activity.requireViewById<View>(R.id.mSeriesSortTv).performClick()
                    val adapter = activity.requireViewById<RecyclerView>(R.id.mGridView).adapter as BaseQuickAdapter<*, *>
                    assertEquals(expected.reversed(), adapter.data.map { (it as VodInfo.VodSeries).name })
                    assertEquals("普通话版(10)", (adapter.data[35] as VodInfo.VodSeries).name)
                    assertTrue("Reversing the list must keep episode 10 selected; selected=" +
                        adapter.data.filter { (it as VodInfo.VodSeries).selected }.map { (it as VodInfo.VodSeries).name },
                        (adapter.data[35] as VodInfo.VodSeries).selected)
                    val playing = com.github.tvbox.osc.base.App.getInstance().vodInfo!!
                    assertEquals("Preview must keep the same video after reversing", "普通话版(10)",
                        playing.seriesMap!![playing.playFlag]!![playing.playIndex].name)
                    val saved = RoomDataManger.getVodInfo("phone-fixture", s.itemId())!!
                    assertTrue(saved.reverseSort)
                    assertEquals(35, saved.playIndex)
                    assertEquals("普通话版(10)", saved.playNote)
                }
            }
        } finally {
            RoomDataManger.deleteVodRecord("phone-fixture", record)
            Hawk.put(HawkConfig.SHOW_PREVIEW, preview)
        }
    }

    @Test
    fun skipTimesUseCurrentAndRemainingPlaybackWithOneTap() {
        val isTv = ScreenUtils.isTv(context)
        val config = JSONObject("""{"pl":2,"sc":0,"sp":1,"st":0,"et":0,"ijk":""}""")
        val position = longArrayOf(42_000)
        val duration = longArrayOf(100_000)
        val controller = AtomicReference<com.github.tvbox.osc.player.controller.VodController>()
        ScreenScenario.launch(PushScreen::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val player = object : xyz.doikki.videoplayer.controller.MediaPlayerControl by
                    VideoView<xyz.doikki.videoplayer.player.AbstractPlayer>(activity) {
                    override fun getCurrentPosition() = position[0]
                    override fun getDuration() = duration[0]
                }
                controller.set(com.github.tvbox.osc.player.controller.VodController(activity).apply {
                    setMediaPlayer(player)
                    setPlayerConfig(config)
                    findViewById<View>(R.id.play_time_start).performClick()
                })
            }
            onView(withContentDescription("使用当前进度 · 00:42")).inRoot(isDialog())
                .check(matches(isDisplayed()))
            screenshot("skip-intro-current")
            scenario.onActivity { position[0] = 47_000 }
            onView(withContentDescription("使用当前进度 · 00:42")).inRoot(isDialog()).perform(click())
            scenario.onActivity {
                assertEquals("Save the time displayed when the dialog opened", 42, config.getInt("st"))
                val start = controller.get().findViewById<TextView>(R.id.play_time_start)
                if (isTv) {
                    assertEquals("00:42", start.text.toString())
                } else {
                    assertTrue(start.contentDescription.toString().contains("00:42"))
                }
                controller.get().findViewById<View>(R.id.play_time_start).performLongClick()
                position[0] = 80_000
                controller.get().findViewById<View>(R.id.play_time_end).performClick()
            }
            onView(withContentDescription("使用剩余时间 · 00:20")).inRoot(isDialog())
                .check(matches(isDisplayed()))
            screenshot("skip-outro-remaining")
            onView(withContentDescription("使用剩余时间 · 00:20")).inRoot(isDialog()).perform(click())
            scenario.onActivity {
                assertEquals(20, config.getInt("et"))
                position[0] = 90_000
                controller.get().findViewById<View>(R.id.play_time_start).performClick()
            }
            SystemClock.sleep(500) // The bottom sheet's window animation is not tracked by Espresso.
            onView(withContentDescription("使用当前进度 · 01:30")).inRoot(isDialog()).perform(click())
            scenario.onActivity { assertEquals("Do not allow intro and outro to cover the entire video", 0, config.getInt("st")) }
            onView(withText("片头和片尾总时长必须小于视频时长")).inRoot(isDialog())
                .check(matches(isDisplayed()))
            screenshot("skip-invalid-combined")
            if (isTv) {
                Espresso.pressBack()
            } else {
                onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())
            }
            scenario.onActivity {
                duration[0] = 0
                controller.get().findViewById<View>(R.id.play_time_end).performClick()
            }
            SystemClock.sleep(500)
            onView(withContentDescription("使用剩余时间 · 暂不可用")).inRoot(isDialog())
                .check(matches(not(androidx.test.espresso.matcher.ViewMatchers.isEnabled())))
            onView(withContentDescription("片尾时长（秒）")).inRoot(isDialog()).perform(replaceText("5"))
            onView(withContentDescription("保存片尾时长")).inRoot(isDialog()).perform(click())
            scenario.onActivity { assertEquals("Manual entry remains available for unknown duration", 5, config.getInt("et")) }
        }
    }

    @Test
    fun playbackMenuKeepsButtonsAlignedWithoutClipping() {
        ScreenScenario.launch(PushScreen::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = LayoutInflater.from(activity).inflate(R.layout.player_vod_control_view, null)
                var previousClicks = 0
                root.findViewById<View>(R.id.play_pre).setOnClickListener { previousClicks++ }
                MobilePlayerControls.install(root)
                root.findViewById<View>(R.id.bottom_container).visibility = View.VISIBLE
                val group = root.findViewById<LinearLayout>(R.id.play_btn_group)
                assertEquals(10, group.childCount)
                for (widthDp in listOf(360f, 960f)) {
                    root.measure(
                        View.MeasureSpec.makeMeasureSpec(MobileSheets.dp(activity, widthDp), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(MobileSheets.dp(activity, 300f), View.MeasureSpec.EXACTLY)
                    )
                    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                    val first = group.getChildAt(0)
                    for (i in 0 until group.childCount) {
                        val button = group.getChildAt(i) as TextView
                        val label = "${button.contentDescription} at ${widthDp}dp"
                        assertEquals("$label top", first.top, button.top)
                        assertEquals("$label bottom", first.bottom, button.bottom)
                        assertTrue("$label is clipped", button.top >= 0 && button.bottom <= group.height)
                        assertEquals("$label compact width", MobileSheets.dp(activity, 48f), button.width)
                        assertTrue("$label touch height", button.height >= MobileSheets.dp(activity, 48f))
                        assertNotNull("$label icon", button.compoundDrawablesRelative[1])
                        assertTrue("$label accessible name", !button.contentDescription.isNullOrBlank())
                        val caption = button.transformationMethod.getTransformation(button.text, button).toString()
                        assertTrue("$label visible caption", caption.isNotBlank())
                        assertTrue("$label caption is clipped", button.paint.measureText(caption) <= button.width - button.paddingLeft - button.paddingRight)
                        val textLayout = button.layout!!
                        val captionTop = button.baseline - textLayout.getLineBaseline(0)
                        val iconBottom = button.paddingTop + button.compoundDrawablesRelative[1]!!.bounds.height()
                        assertTrue("$label icon and text must stay close",
                            kotlin.math.abs(captionTop - iconBottom - MobileSheets.dp(activity, 2f)) <= 1)
                        val contentCenter = (button.paddingTop + captionTop + textLayout.height) / 2f
                        assertTrue("$label icon and text must be centered together",
                            kotlin.math.abs(contentCenter - button.height / 2f) <= MobileSheets.dp(activity, 1f))
                    }
                }
                root.findViewById<View>(R.id.play_pre).performClick()
                assertEquals(1, previousClicks)
                val speed = root.findViewById<TextView>(R.id.play_speed)
                speed.text = "1.5x"
                assertTrue(speed.contentDescription.toString().contains("1.5x"))
                assertEquals("1.5x", speed.text.toString())
                assertEquals("1.5×", speed.transformationMethod.getTransformation(speed.text, speed).toString())
                val icons = (0 until group.childCount).map { group.getChildAt(it).getTag(R.id.mobile_action_icon_bound) }
                assertEquals("Different player actions must have distinct icons", icons.size, icons.toSet().size)
                for (id in listOf(R.id.danmu_setting, R.id.play_cast, R.id.danmu_search_ui, R.id.play_time_start, R.id.play_time_end)) {
                    assertTrue("Shortcut missing: $id", root.findViewById<View>(id).parent === group)
                }
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun webpageAndMediaUseDifferentPlaybackPaths() {
        val s = server!!
        assertEquals(1, playback(s.base() + "/watch").getInt("parse"))
        assertEquals(0, playback(s.base() + "/video.mp4").getInt("parse"))
    }

    @Test
    @Throws(Exception::class)
    fun homeAndSettingsFitPortraitAndKeepConfigurationControls() {
        ScreenScenario.launch(HomeScreen::class.java).use { home ->
            await(BooleanSupplier { ApiConfig.get().getHomeSourceBean() != null })
            SystemClock.sleep(1000)
            home.onActivity { activity ->
                assertEquals(Configuration.ORIENTATION_PORTRAIT, activity.resources.configuration.orientation)
                assertNotNull(activity.requireViewById(R.id.mViewPager))
                assertTrue(activity.requireViewById<View>(R.id.tvName).width > 0)
            }
            screenshot("home")
        }
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            SystemClock.sleep(500)
            settings.onActivity { activity ->
                val api = activity.requireViewById<View>(R.id.llApi)
                assertNotNull(api)
                assertTrue(api.width <= activity.window.decorView.width)
                assertNotNull(activity.requireViewById(R.id.llApiHistory))
            }
            screenshot("settings")
        }
    }

    @Test
    @Throws(Exception::class)
    fun categorySelectionFollowsTapAndSwipe() {
        ScreenScenario.launch(HomeScreen::class.java).use { home ->
            await(BooleanSupplier { homeShows(home, "手机测试源", "手机播放测试") })
            onView(withText("电影")).perform(click())
            home.onActivity { activity ->
                val pager = activity.requireViewById<ViewPager>(R.id.mViewPager)
                assertEquals(1, pager.currentItem)
                val tabs = activity.requireViewById<RecyclerView>(R.id.mGridView)
                assertTrue(tabs.findViewHolderForAdapterPosition(1)!!.itemView.isSelected)
            }
            screenshot("category")
            onView(withId(R.id.mViewPager)).perform(onVisibleView(swipeRight()))
            home.onActivity { activity ->
                val pager = activity.requireViewById<ViewPager>(R.id.mViewPager)
                assertEquals(0, pager.currentItem)
                val tabs = activity.requireViewById<RecyclerView>(R.id.mGridView)
                assertTrue(tabs.findViewHolderForAdapterPosition(0)!!.itemView.isSelected)
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun homeHeaderFoldsAndRevealsWithVerticalContentScroll() {
        for (grid in booleanArrayOf(true, false)) {
            Hawk.put(HawkConfig.HOME_REC_STYLE, grid)
            ScreenScenario.launch(HomeScreen::class.java).use { home ->
                await(BooleanSupplier { homeShows(home, "手机测试源", "手机播放测试") })
                home.onActivity {
                    val videos = ArrayList<Movie.Video>()
                    for (i in 0 until 60) {
                        val video = Movie.Video()
                        video.id = "scroll-$i"
                        video.name = "滚动影片 $i"
                        video.pic = ""
                        video.sourceKey = "phone-fixture"
                        videos.add(video)
                    }
                    HomeSection.homeHotVodAdapter?.setNewData(videos)
                }
                val sourcePosition = IntArray(2)
                home.onActivity { activity -> activity.requireViewById<View>(R.id.tvName).getLocationOnScreen(sourcePosition) }
                onView(withId(R.id.tvHotList)).perform(swipeVisible(true, Swipe.FAST))
                onView(withId(R.id.tvHotList)).perform(swipeVisible(true, Swipe.FAST))
                home.onActivity { activity ->
                    val shortcuts = activity.requireViewById<View>(R.id.mobileHomeActionsClip)
                    assertFalse("Shortcut row must fold out of the viewport", shortcuts.getGlobalVisibleRect(Rect()))
                    val categories = activity.requireViewById<View>(R.id.mGridView)
                    assertFalse("Category row must fold out of the viewport", categories.getGlobalVisibleRect(Rect()))
                    val pager = activity.requireViewById<View>(R.id.mViewPager)
                    assertEquals("Collapsed content fills the space below the source", 0, pager.top)
                    val current = IntArray(2)
                    activity.requireViewById<View>(R.id.tvName).getLocationOnScreen(current)
                    assertArrayEquals("Source switch stays pinned", sourcePosition, current)
                }
                screenshot(if (grid) "home-folded-grid" else "home-folded-list")
                onView(withId(R.id.tvHotList)).perform(swipeVisible(false, Swipe.FAST))
                home.onActivity { activity ->
                    assertTrue(activity.requireViewById<View>(R.id.mobileHomeActionsClip).height > 0)
                    assertTrue((activity.requireViewById<View>(R.id.mGridView).parent as View).height > 0)
                }
                onView(withId(R.id.tvHistory)).check(matches(isDisplayed()))
                screenshot(if (grid) "home-revealed-grid" else "home-revealed-list")
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun homeFoldGestureKeepsTheListViewportStable() {
        for (grid in booleanArrayOf(true, false)) {
            Hawk.put(HawkConfig.HOME_REC_STYLE, grid)
            ScreenScenario.launch(HomeScreen::class.java).use { home ->
                await(BooleanSupplier { homeShows(home, "手机测试源", "手机播放测试") })
                home.onActivity {
                    val catalog = ArrayList<Movie.Video>()
                    for (i in 0 until 120) {
                        val item = Movie.Video()
                        item.id = "stable$i"
                        item.name = "稳定滚动 $i"
                        catalog.add(item)
                    }
                    HomeSection.homeHotVodAdapter?.setNewData(catalog)
                }
                SystemClock.sleep(700)
                val measuredHeight = intArrayOf(0)
                val resizedFrames = intArrayOf(0)
                val frames = intArrayOf(0)
                val listener = ViewTreeObserver.OnPreDrawListener {
                    val height = HomeSection.tvHotList?.measuredHeight ?: 0
                    if (measuredHeight[0] != 0 && height != measuredHeight[0]) resizedFrames[0]++
                    measuredHeight[0] = height
                    frames[0]++
                    true
                }
                home.onActivity { HomeSection.tvHotList?.viewTreeObserver?.addOnPreDrawListener(listener) }
                onView(withId(R.id.tvHotList)).perform(swipeVisible(true))
                onView(withId(R.id.tvHotList)).perform(swipeVisible(false))
                home.onActivity { HomeSection.tvHotList?.viewTreeObserver?.removeOnPreDrawListener(listener) }
                assertTrue("The gesture must render several frames", frames[0] > 3)
                assertEquals("Folding must not repeatedly resize the list and move touch coordinates", 0, resizedFrames[0])
                screenshot(if (grid) "home-stable-grid" else "home-stable-list")
            }
        }
    }

    private fun swipeVisible(upward: Boolean): ViewAction {
        return swipeVisible(upward, Swipe.SLOW)
    }

    private fun swipeVisible(upward: Boolean, speed: Swipe): ViewAction {
        val start = CoordinatesProvider { view ->
            val r = Rect()
            view.getGlobalVisibleRect(r)
            floatArrayOf(r.centerX().toFloat(), if (upward) r.bottom - r.height() * .1f else r.top + r.height() * .1f)
        }
        val end = CoordinatesProvider { view ->
            val r = Rect()
            view.getGlobalVisibleRect(r)
            floatArrayOf(r.centerX().toFloat(), if (upward) r.top + r.height() * .1f else r.bottom - r.height() * .1f)
        }
        val gesture = GeneralSwipeAction(speed, start, end, Press.FINGER)
        return onVisibleView(gesture)
    }

    private fun onVisibleView(gesture: ViewAction): ViewAction {
        return object : ViewAction {
            override fun getConstraints(): Matcher<View> {
                return isDisplayed()
            }

            override fun getDescription(): String {
                return "swipe within the visible list viewport"
            }

            override fun perform(ui: UiController, view: View) {
                gesture.perform(ui, view)
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun phoneSearchHistoryAndHotWordsUseFullScrollableArea() {
        val oldMode = Hawk.get(HawkConfig.FAST_SEARCH_MODE, true)
        val history = ArrayList<String>()
        for (i in 0 until 20) history.add("搜索历史条目 $i")
        history.add("很长的搜索词也应当完整布局而不能撑出手机屏幕边界的测试条目")
        Hawk.put(HawkConfig.SEARCH_HISTORY, history)
        try {
            for (aggregate in booleanArrayOf(true, false)) {
                Hawk.put(HawkConfig.FAST_SEARCH_MODE, aggregate)
                ScreenScenario.launch(SearchScreen::class.java).use { search ->
                    onView(withText("搜索历史条目 0")).check(matches(isDisplayed()))
                    onView(withId(R.id.tvClear)).check(matches(not(isDisplayed())))
                    onView(withId(R.id.etSearch)).perform(replaceText("手机播放测试"), closeSoftKeyboard())
                    onView(withId(R.id.tvClear)).perform(click())
                    onView(withId(R.id.etSearch)).check(matches(withText("")))
                    await(BooleanSupplier {
                        val loaded = booleanArrayOf(false)
                        search.onActivity { activity ->
                            val hot = activity.requireViewById<RecyclerView>(R.id.mGridViewWord)
                            loaded[0] = (hot.adapter?.itemCount ?: 0) > 0
                        }
                        loaded[0]
                    })
                    search.onActivity { activity ->
                        val scroll = activity.requireViewById<NestedScrollView>(R.id.mobileSearchSuggestions)
                        assertTrue(scroll.height > activity.window.decorView.height / 2)
                        scroll.fullScroll(View.FOCUS_DOWN)
                    }
                    SystemClock.sleep(400)
                    search.onActivity { activity ->
                        val hot = activity.requireViewById<RecyclerView>(R.id.mGridViewWord)
                        val last = hot.findViewHolderForAdapterPosition(hot.adapter!!.itemCount - 1)
                        assertNotNull(last)
                        val visible = Rect()
                        assertTrue(last!!.itemView.getGlobalVisibleRect(visible))
                        assertEquals("Last hot word must be reachable in full", last.itemView.height, visible.height())
                    }
                    screenshot(if (aggregate) "search-scroll-aggregate" else "search-scroll-normal")
                    onView(withId(R.id.mobileSearchSuggestions)).perform(swipeDown())
                    search.onActivity { activity ->
                        activity.requireViewById<NestedScrollView>(R.id.mobileSearchSuggestions).scrollTo(0, 0)
                    }
                    SystemClock.sleep(500) // Let the previous swipe finish before tapping the history button.
                    onView(withId(R.id.tvHistoryClear)).perform(scrollTo(), click())
                    assertEquals("Search history must clear", 0, Hawk.get(HawkConfig.SEARCH_HISTORY, ArrayList<String>()).size)
                    onView(withId(R.id.mobileSearchHistoryEmpty)).check(matches(isDisplayed()))
                    Hawk.put(HawkConfig.SEARCH_HISTORY, history)
                }
            }
        } finally {
            Hawk.put(HawkConfig.FAST_SEARCH_MODE, oldMode)
        }
    }

    @Test
    @Throws(Exception::class)
    fun normalSearchResultsReplaceSuggestionsAndBackRestoresHistory() {
        Hawk.put(HawkConfig.FAST_SEARCH_MODE, false)
        ScreenScenario.launch(SearchScreen::class.java).use { search ->
            onView(withId(R.id.etSearch)).perform(replaceText("手机播放测试"), pressImeActionButton())
            await(BooleanSupplier {
                val loaded = booleanArrayOf(false)
                search.onActivity { activity ->
                    val list = activity.requireViewById<RecyclerView>(R.id.mGridView)
                    loaded[0] = list.isShown && (list.adapter?.itemCount ?: 0) > 0
                }
                loaded[0]
            })
            onView(withId(R.id.mobileSearchSuggestions)).check(matches(not(isDisplayed())))
            onView(withId(R.id.mobileSearchResults)).check(matches(isDisplayed()))
            screenshot("search-normal-results")
            androidx.test.espresso.Espresso.pressBack()
            onView(withId(R.id.mobileSearchSuggestions)).check(matches(isDisplayed()))
            onView(withId(R.id.mobileSearchResults)).check(matches(not(isDisplayed())))
        }
        Hawk.put(HawkConfig.FAST_SEARCH_MODE, true)
    }

    @Test
    @Throws(Exception::class)
    fun homeLayoutSettingKeepsBothModesVerticallyScrollable() {
        val isTv = ScreenUtils.isTv(context)
        ScreenScenario.launch(HomeScreen::class.java).use { home ->
            await(BooleanSupplier { homeShows(home, "手机测试源", "手机播放测试") })
            for (mode in arrayOf("单列列表", "多列海报")) {
                home.onActivity { activity -> activity.startActivity(Intent(activity, SettingsScreen::class.java)) }
                await(BooleanSupplier {
                    val resumed = booleanArrayOf(false)
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        resumed[0] = ActivityLifecycleMonitorRegistry.getInstance()
                            .getActivitiesInStage(Stage.RESUMED).mapNotNull { (it as? com.github.tvbox.osc.ui.activity.MainActivity)?.currentScreen }.any { it is SettingsScreen && it.hasWindowFocus() }
                    }
                    resumed[0]
                })
                onView(withId(R.id.llHomeRecStyle)).perform(scrollTo(), click())
                try {
                    onView(withText(mode)).inRoot(isDialog()).check(matches(isDisplayed()))
                    SystemClock.sleep(350) // Wait for the phone sheet to finish entering before tapping its row.
                    onView(withText(mode)).inRoot(isDialog()).perform(click())
                } catch (error: RuntimeException) {
                    throw AssertionError("Home layout dialog did not show for $mode", error)
                }
                assertEquals(mode, mode == "多列海报", Hawk.get(HawkConfig.HOME_REC_STYLE, true))
                androidx.test.espresso.Espresso.pressBack()
                await(BooleanSupplier {
                    var resumed = false
                    home.onActivity { resumed = it.hostActivity.currentScreen === it }
                    resumed
                })
                val catalog = ArrayList<Movie.Video>()
                for (i in 1..20) {
                    val item = Movie.Video()
                    item.id = "list-$i"
                    item.name = "列表影片$i"
                    item.pic = ""
                    item.sourceKey = "phone-fixture"
                    catalog.add(item)
                }
                home.onActivity { activity ->
                    HomeSection.homeHotVodAdapter?.setNewData(catalog)
                    val list = activity.requireViewById<RecyclerView>(R.id.tvHotList)
                    val manager = list.layoutManager as GridLayoutManager
                    if (mode == "单列列表") {
                        assertEquals(1, manager.spanCount)
                    } else if (isTv) {
                        assertTrue("TV poster mode must use multiple columns", manager.spanCount > 1)
                    } else {
                        assertEquals(3, manager.spanCount)
                    }
                    assertTrue(manager.canScrollVertically())
                    assertFalse(manager.canScrollHorizontally())
                    list.scrollToPosition(19)
                }
                SystemClock.sleep(400)
                onView(withId(R.id.tvHotList)).perform(swipeVisible(true))
                onView(withText("列表影片20")).check(matches(isDisplayed()))
                screenshot(if ("单列列表" == mode) "home-list-mode" else "home-grid-mode")
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun phoneConfigurationPasteKeepsSeparateVodAndLiveAddresses() {
        val saved = AtomicReference<String>()
        val s = server!!
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            settings.onActivity { activity ->
                val dialog = ApiDialog(activity)
                dialog.setOnListener(object : ApiDialog.OnListener {
                    override fun onchange(api: String) {
                        saved.set(api)
                    }

                    override fun onLocalConfig(live: Boolean) {}
                })
                dialog.show()
                val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(clipboardFixture("config", s.base() + "/config2"))
            }
            SystemClock.sleep(500) // Window animations are not part of Espresso idling.
            onView(withId(R.id.mobilePasteApi)).inRoot(isDialog()).perform(click())
            onView(withId(R.id.input)).inRoot(isDialog()).check(matches(withText(s.base() + "/config2")))
            settings.onActivity { activity ->
                val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(clipboardFixture("live", s.base() + "/live.txt"))
            }
            onView(withId(R.id.mobilePasteLive)).inRoot(isDialog()).perform(scrollTo(), click())
            onView(withId(R.id.inputLive)).inRoot(isDialog()).check(matches(withText(s.base() + "/live.txt")))
            onView(withId(R.id.ivQRCode)).inRoot(isDialog()).check(matches(not(isDisplayed())))
            screenshot("configuration-paste")
            onView(withId(R.id.inputConfirm)).inRoot(isDialog()).perform(click())
            assertEquals(s.base() + "/config2", saved.get())
            assertEquals(s.base() + "/live.txt", Hawk.get<Any>(HawkConfig.LIVE_API_URL))
        }
    }

    private fun clipboardFixture(label: String, value: String): ClipData =
        ClipData.newPlainText(label, value).apply {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                // The copied value acts as pre-existing clipboard data in emulator tests.
                description.extras = PersistableBundle().apply {
                    putBoolean("com.android.systemui.SUPPRESS_CLIPBOARD_OVERLAY", true)
                }
            }
        }

    @Test
    fun tvLocalConfigCancelRestoresSubscriptionDraft() {
        assumeTrue(ScreenUtils.isTv(context))
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            onView(withId(R.id.llApi)).perform(click())
            onView(withId(R.id.input)).inRoot(isDialog()).perform(replaceText("https://example.com/vod.json"))
            onView(withId(R.id.inputLive)).inRoot(isDialog()).perform(replaceText("https://example.com/live.m3u"))
            onView(withId(R.id.inputSubmit)).inRoot(isDialog()).perform(click())
            await(BooleanSupplier {
                var pickerVisible = false
                settings.onActivity { pickerVisible = it.hostActivity.currentScreen is LocalFileScreen }
                pickerVisible
            })
            await(BooleanSupplier {
                var returned = false
                settings.onActivity {
                    val picker = it.hostActivity.currentScreen as? LocalFileScreen
                    if (picker != null) picker.onBackPressed() else returned = true
                }
                returned
            })
            onView(withId(R.id.input)).inRoot(isDialog()).check(matches(withText("https://example.com/vod.json")))
            onView(withId(R.id.inputLive)).inRoot(isDialog()).check(matches(withText("https://example.com/live.m3u")))
        }
    }

    @Test
    @Throws(Exception::class)
    fun linkPlaybackAcceptsPastedPhoneInput() {
        val playbackActivity = AtomicReference<com.github.tvbox.osc.base.ScreenController>()
        val s = server!!
        try {
            ScreenScenario.launch(PushScreen::class.java).use { push ->
                push.onActivity { activity ->
                    val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("video", s.base() + "/video.mp4"))
                }
                onView(withId(R.id.pushLocal)).perform(click())
                onView(withId(R.id.mobileLinkInput)).check(matches(withText(s.base() + "/video.mp4")))
                onView(withId(R.id.mobilePlayLink)).perform(click())
                await(BooleanSupplier {
                    val ready = booleanArrayOf(false)
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        for (host in ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
                            val activity = (host as? com.github.tvbox.osc.ui.activity.MainActivity)?.currentScreen ?: continue
                            if (activity is DetailScreen) {
                                playbackActivity.set(activity)
                                val player = activity.requireViewById<VideoView<*>>(R.id.mVideoView)
                                ready[0] = player != null && player.getDuration() > 0
                            }
                        }
                    }
                    ready[0]
                })
                assertTrue(s.videoRequests > 0)
            }
        } finally {
            if (playbackActivity.get() != null) {
                InstrumentationRegistry.getInstrumentation().runOnMainSync { playbackActivity.get().finish() }
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun configurationSheetSupportsPhoneKeyboard() {
        ScreenScenario.launch(SettingsScreen::class.java).use {
            onView(withId(R.id.llApi)).perform(click())
            onView(withId(R.id.input)).inRoot(isDialog()).check { view, error ->
                if (error != null) throw error
                assertTrue("Address input is too narrow", view.width >= MobileSheets.dp(context, 180f))
            }.perform(click())
            onView(withId(R.id.inputConfirm)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withId(R.id.input)).inRoot(isDialog()).perform(pressImeActionButton())
            onView(withId(R.id.inputLive)).inRoot(isDialog()).check(matches(hasFocus()))
            screenshot("configuration-keyboard")
            onView(withId(R.id.input)).inRoot(isDialog()).perform(closeSoftKeyboard())
            onView(withId(R.id.inputConfirm)).inRoot(isDialog()).check(matches(isDisplayed()))
            screenshot("configuration-form")
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())
        }
    }

    @Test
    @Throws(Exception::class)
    fun localDocumentUriDecodesWithoutSubscriptionParser() {
        val s = server!!
        val video = File(context.cacheDir, "local-smoke-" + s.listeningPort + ".mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("smoke.mp4").use { `in` ->
            FileOutputStream(video).use { `out` ->
                val buffer = ByteArray(8192)
                var read: Int
                while (`in`.read(buffer).also { read = it } != -1) `out`.write(buffer, 0, read)
            }
        }
        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", video)
        try {
            ScreenScenario.launch<DetailScreen>(LocalVideos.intent(context, uri)).use { detail ->
                await(BooleanSupplier {
                    val prepared = booleanArrayOf(false)
                    detail.onActivity { activity ->
                        val player = activity.requireViewById<VideoView<*>>(R.id.mVideoView)
                        prepared[0] = player != null && player.getDuration() > 0 && player.getCurrentPosition() > 0
                    }
                    prepared[0]
                })
                detail.moveToState(Lifecycle.State.CREATED)
                detail.onActivity { activity ->
                    assertFalse("Video must pause while the host is in the background",
                        activity.requireViewById<VideoView<*>>(R.id.mVideoView).isPlaying())
                }
                detail.moveToState(Lifecycle.State.RESUMED)
                await(BooleanSupplier {
                    var playing = false
                    detail.onActivity { playing = it.requireViewById<VideoView<*>>(R.id.mVideoView).isPlaying() }
                    playing
                })
                assertEquals(0, s.videoRequests)
                screenshot("local-video")
            }
        } finally {
            video.delete()
        }
    }

    @Test
    @Throws(Exception::class)
    fun phoneSearchUsesSystemInputAndFavoritesRemainAvailable() {
        ScreenScenario.launch(SearchScreen::class.java).use { search ->
            SystemClock.sleep(500)
            search.onActivity { activity ->
                val input = activity.requireViewById<EditText>(R.id.etSearch)
                assertTrue(input.showSoftInputOnFocus)
                assertEquals(View.GONE, activity.requireViewById<View>(R.id.keyBoardRoot).visibility)
                input.setText("手机播放测试")
                assertNotNull(activity.requireViewById(R.id.tvSearchCheckboxBtn))
            }
            screenshot("search")
        }
        val vod = VodInfo()
        vod.id = "fixture"
        vod.sourceKey = "phone-fixture"
        vod.name = "手机播放测试"
        vod.pic = ""
        RoomDataManger.insertVodCollect(vod.sourceKey, vod)
        try {
            ScreenScenario.launch(CollectionScreen::class.java).use { collect ->
                SystemClock.sleep(500)
                collect.onActivity { activity -> assertNotNull(activity.requireViewById(R.id.mGridView)) }
                screenshot("favorites")
            }
        } finally {
            RoomDataManger.deleteVodCollect(vod.sourceKey, vod)
        }
    }

    @Test
    @Throws(Exception::class)
    fun aggregatedSearchHonorsListAndPosterPreferences() {
        val isTv = ScreenUtils.isTv(context)
        for (mode in intArrayOf(0, 1)) {
            Hawk.put(HawkConfig.SEARCH_VIEW, mode)
            val intent = Intent(context, FastSearchScreen::class.java).putExtra("title", "手机播放测试")
            ScreenScenario.launch<FastSearchScreen>(intent).use { search ->
                await(BooleanSupplier {
                    val loaded = booleanArrayOf(false)
                    search.onActivity { activity ->
                        val list = activity.requireViewById<RecyclerView>(R.id.mGridView)
                        loaded[0] = (list.adapter?.itemCount ?: 0) > 0
                    }
                    loaded[0]
                })
                search.onActivity { activity ->
                    for (id in intArrayOf(R.id.mGridView, R.id.mGridViewFilter)) {
                        val list = activity.requireViewById<RecyclerView>(id)
                        val manager = list.layoutManager as GridLayoutManager
                        assertEquals(if (mode == 0) 1 else if (isTv) 4 else 3, manager.spanCount)
                        assertTrue(manager.canScrollVertically())
                        assertFalse(manager.canScrollHorizontally())
                    }
                }
                search.onActivity { activity ->
                    val sources = activity.requireViewById<RecyclerView>(R.id.mGridViewWord)
                    val manager = sources.layoutManager as LinearLayoutManager
                    if (isTv) {
                        assertEquals(RecyclerView.VERTICAL, manager.orientation)
                        assertTrue("The source sidebar must leave room for results",
                            sources.width < activity.requireViewById<View>(R.id.mGridView).width / 2)
                    } else {
                        assertEquals(RecyclerView.HORIZONTAL, manager.orientation)
                        assertTrue("Source chips must leave room for other sources",
                            sources.getChildAt(0).width < sources.width * .75f)
                    }
                    assertNotNull(activity.requireViewById(R.id.mobileSearchBack))
                }
                screenshot(if (mode == 0) "search-results-list" else "search-results-posters")
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun nativePlayerExtractsVideoFromHtmlAndDecodesIt() {
        val s = server!!
        val intent = Intent(context, DetailScreen::class.java)
            .putExtra("id", s.itemId())
            .putExtra("sourceKey", "phone-fixture")
            .putExtra("title", "手机播放测试")
        ScreenScenario.launch<DetailScreen>(intent).use { detail ->
            val player = AtomicReference<VideoView<*>>()
            await(BooleanSupplier {
                detail.onActivity { activity -> player.set(activity.requireViewById(R.id.mVideoView)) }
                player.get() != null
            })
            await(BooleanSupplier {
                val prepared = booleanArrayOf(false)
                detail.onActivity { prepared[0] = player.get().getDuration() > 0 }
                prepared[0]
            })
            if (!InstrumentationRegistry.getArguments().containsKey("externalPlaybackUrl")) {
                assertTrue("The native parser did not request the video", s.videoRequests > 0)
            }
            if (ScreenUtils.isTv(context)) {
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                detail.onActivity { assertTrue(it.requireViewById<View>(R.id.previewPlayerBlock).requestFocusFromTouch()) }
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                await(BooleanSupplier {
                    var fullscreen = false
                    detail.onActivity { fullscreen = it.fullscreen }
                    fullscreen
                })
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_MENU)
                onView(withText("第1集")).inRoot(isDialog()).check(matches(isDisplayed()))
                Espresso.pressBack()
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                onView(withId(R.id.zimu_select)).perform(click())
                onView(withId(R.id.subtitleSizePlus)).inRoot(isDialog()).check(matches(isDisplayed()))
                Espresso.pressBack()
                return
            }
            screenshot("detail")
            detail.onActivity { activity -> activity.requireViewById<View>(R.id.tvPlay).performClick() }
            await(BooleanSupplier {
                val landscape = booleanArrayOf(false)
                detail.onActivity { activity -> landscape[0] = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
                landscape[0]
            })
            screenshot("playback")
            onView(withId(R.id.mVideoView)).perform(click())
            screenshot("player-controls")
            onView(withId(R.id.play_more)).perform(click())
            screenshot("player-more")
            onView(withContentDescription("字幕设置")).inRoot(isDialog()).perform(scrollTo(), click())
            onView(withId(R.id.subtitleSizePlus)).inRoot(isDialog()).check(matches(isDisplayed()))
            screenshot("player-subtitle")
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())
            onView(withId(R.id.mVideoView)).perform(click())
            SystemClock.sleep(500)
            onView(withId(R.id.play_episode)).perform(click())
            onView(withText("第1集")).inRoot(isDialog()).check(matches(isDisplayed()))
            screenshot("player-episodes")
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())

            detail.onActivity { it.requireViewById<View>(R.id.danmu_setting).performClick() }
            onView(withId(R.id.danmuSearch)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())
            detail.onActivity { it.requireViewById<View>(R.id.danmu_search_ui).performClick() }
            onView(withId(R.id.input)).inRoot(isDialog()).check(matches(withText("手机播放测试")))
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())
            detail.onActivity { it.requireViewById<View>(R.id.play_cast).performClick() }
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).check(matches(isDisplayed())).perform(click())
            for ((id, title) in listOf(R.id.play_time_start to "片头", R.id.play_time_end to "片尾")) {
                detail.onActivity { it.requireViewById<View>(id).performClick() }
                SystemClock.sleep(500)
                // The one-second fixture can exercise saving zero. The skip-time test covers positive values.
                onView(withContentDescription("${title}时长（秒）")).inRoot(isDialog()).perform(replaceText("0"))
                onView(withContentDescription("保存${title}时长")).inRoot(isDialog()).perform(click())
                onView(withContentDescription("${title}时长（秒）")).check(doesNotExist())
            }
            detail.onActivity { activity -> activity.onBackPressed() }
            await(BooleanSupplier {
                val portrait = booleanArrayOf(false)
                detail.onActivity { activity -> portrait[0] = activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
                portrait[0]
            })
            detail.onActivity { activity -> assertTrue(activity.requireViewById<View>(R.id.mGridViewFlag).isShown) }
            screenshot("playback-return")
        }
    }

    @Test
    @Throws(Exception::class)
    fun selectingSourceRefreshesHomeRecommendations() {
        // Leave catalog pages outside the ViewPager's offscreen limit.
        server!!.categoryCount = 8
        ScreenScenario.launch(HomeScreen::class.java).use { home ->
            await(BooleanSupplier { homeShows(home, "手机测试源", "手机播放测试") })
            home.onActivity { activity -> activity.requireViewById<View>(R.id.tvName).performClick() }
            screenshot("source-dialog")
            onView(withText("第二测试源")).inRoot(isDialog()).perform(click())
            await(BooleanSupplier { homeShows(home, "第二测试源", "第二线路内容") })
            screenshot("source-switched")
        }
    }

    @Test
    @Throws(Exception::class)
    fun switchingConfigurationLineAutomaticallyReloadsHome() {
        val s = server!!
        Hawk.put(HawkConfig.API_LINE_SOURCE, s.base() + "/collection")
        Hawk.put(
            HawkConfig.API_LINE_LIST, ArrayList(
                Arrays.asList(
                    HistoryHelper.buildApiLine("第一配置", s.base() + "/config"),
                    HistoryHelper.buildApiLine("第二配置", s.base() + "/config2")
                )
            )
        )
        val newHome = AtomicReference<HomeScreen>()
        try {
            ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
                settings.onActivity { activity -> activity.requireViewById<View>(R.id.llApiLine).performClick() }
                onView(withText("第二配置")).inRoot(isDialog()).perform(click())
                await(BooleanSupplier {
                    val ready = booleanArrayOf(false)
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        for (host in ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
                            val activity = (host as? com.github.tvbox.osc.ui.activity.MainActivity)?.currentScreen ?: continue
                            if (activity is HomeScreen) {
                                newHome.set(activity)
                                val adapter = HomeSection.homeHotVodAdapter
                                ready[0] = adapter != null && adapter.data.any { vod -> "第二线路内容" == vod.name }
                            }
                        }
                    }
                    ready[0]
                })
                assertEquals(s.base() + "/config2", Hawk.get<Any>(HawkConfig.API_URL))
                screenshot("config-switched")
            }
        } finally {
            if (newHome.get() != null) InstrumentationRegistry.getInstrumentation().runOnMainSync { newHome.get().finish() }
            HistoryHelper.clearApiLineList()
        }
    }

    @Test
    @Throws(Exception::class)
    fun liveTvLoadsChannelAndDecodesVideo() {
        Hawk.put(HawkConfig.EPG_URL, server!!.base() + "/epg")
        ScreenScenario.launch(LiveScreen::class.java).use { live ->
            await(BooleanSupplier {
                val playing = booleanArrayOf(false)
                live.onActivity { activity ->
                    val video = activity.requireViewById<VideoView<*>>(R.id.mVideoView)
                    playing[0] = video != null && video.getDuration() > 0
                }
                playing[0]
            })
            live.onActivity { activity -> assertEquals(Configuration.ORIENTATION_LANDSCAPE, activity.resources.configuration.orientation) }
            screenshot("live")
            onView(withText("频道")).perform(click())
            screenshot("live-channels")
            onView(withId(R.id.tvChannelName)).check(matches(isDisplayed()))
            await(BooleanSupplier {
                var visible = false
                live.onActivity { visible = it.requireViewById<View>(R.id.divLoadEpg).isShown }
                visible
            })
            onView(withId(R.id.divLoadEpg)).perform(click())
            onView(withId(R.id.lv_epg)).check(matches(isDisplayed()))
            onView(withText("设置")).perform(click())
            screenshot("live-settings")
            onView(withId(R.id.tvRightSettingLayout)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun tvRemoteControlsWorkWithOneLiveGroup() {
        assumeTrue(ScreenUtils.isTv(context))
        Hawk.put(HawkConfig.LIVE_CROSS_GROUP, true)
        Hawk.put(HawkConfig.EPG_URL, server!!.base() + "/epg")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ScreenScenario.launch(LiveScreen::class.java).use { live ->
            await(BooleanSupplier {
                var playing = false
                live.onActivity { playing = it.requireViewById<VideoView<*>>(R.id.mVideoView).getDuration() > 0 }
                playing
            })
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            await(BooleanSupplier {
                var visible = false
                live.onActivity {
                    visible = it.requireViewById<View>(R.id.divLoadEpg).isShown &&
                        it.requireViewById<View>(R.id.mChannelGridView).hasFocus()
                }
                visible
            })
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
            await(BooleanSupplier {
                var focused = false
                live.onActivity { focused = it.requireViewById<View>(R.id.lv_epg).hasFocus() }
                focused
            })
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
            await(BooleanSupplier {
                var focused = false
                live.onActivity { focused = it.requireViewById<View>(R.id.mChannelGridView).hasFocus() }
                focused
            })
            Espresso.pressBack()
            await(BooleanSupplier {
                var closed = false
                live.onActivity { closed = !it.requireViewById<View>(R.id.tvLeftChannnelListLayout).isShown }
                closed
            })
            val downTime = SystemClock.uptimeMillis()
            instrumentation.sendKeySync(KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
            try {
                await(BooleanSupplier {
                    var visible = false
                    live.onActivity { visible = it.requireViewById<View>(R.id.tvRightSettingLayout).isShown }
                    visible
                })
            } finally {
                instrumentation.sendKeySync(
                    KeyEvent(downTime, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0)
                )
            }
            onView(withId(R.id.tvRightSettingLayout)).check(matches(isDisplayed()))
            onView(withId(R.id.tvLeftChannnelListLayout)).check(matches(not(isDisplayed())))
        }
    }

    @Test
    fun tvHomeShortcutsOpenWithTheRemote() {
        assumeTrue(ScreenUtils.isTv(context))
        val shortcuts = listOf(
            R.id.tvSearch to SearchScreen::class.java,
            R.id.tvHistory to HistoryScreen::class.java,
            R.id.tvFavorite to CollectionScreen::class.java,
            R.id.tvPush to PushScreen::class.java,
            R.id.tvSetting to SettingsScreen::class.java,
            R.id.tvLive to LiveScreen::class.java
        )
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ScreenScenario.launch(HomeScreen::class.java).use { home ->
            for ((id, destination) in shortcuts) {
                await(BooleanSupplier {
                    var focused = false
                    home.onActivity {
                        val button = it.findViewById<View>(id)
                        focused = button?.isShown == true && button.requestFocusFromTouch()
                    }
                    focused
                })
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                await(BooleanSupplier {
                    var visible = false
                    home.onActivity { visible = destination.isInstance(it.hostActivity.currentScreen) }
                    visible
                })
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                await(BooleanSupplier {
                    var returned = false
                    home.onActivity { returned = it.hostActivity.currentScreen === it }
                    returned
                })
            }
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun tvLocalVideoPickerStartsPlayback() {
        assumeTrue(ScreenUtils.isTv(context))
        val directory = File(Environment.getExternalStorageDirectory(), "TVBox")
        check(directory.isDirectory || directory.mkdirs()) { "The test needs storage access to create a video fixture" }
        val video = File.createTempFile("fbox-test-video-", ".mp4", directory)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        try {
            instrumentation.context.assets.open("smoke.mp4").use { input ->
                video.outputStream().use { input.copyTo(it) }
            }
            ScreenScenario.launch(HomeScreen::class.java).use { home ->
                await(BooleanSupplier {
                    var focused = false
                    home.onActivity {
                        val local = it.requireViewById<View>(R.id.mobileLocal)
                        focused = local.isShown && local.requestFocusFromTouch()
                    }
                    focused
                })
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                await(BooleanSupplier {
                    var pickerVisible = false
                    home.onActivity { pickerVisible = it.hostActivity.currentScreen is LocalFileScreen }
                    pickerVisible
                })
                onView(withText("选择本地视频")).check(matches(isDisplayed()))
                onView(withText(video.name)).perform(click())
                await(BooleanSupplier {
                    var playing = false
                    home.onActivity {
                        val detail = it.hostActivity.currentScreen as? DetailScreen
                        playing = (detail?.findViewById<VideoView<*>>(R.id.mVideoView)?.getDuration() ?: 0) > 0
                    }
                    playing
                })
            }
        } finally {
            video.delete()
            val uri = Uri.fromFile(video).toString()
            RoomDataManger.getVodInfo(LocalVideos.SOURCE, uri)?.let {
                RoomDataManger.deleteVodRecord(LocalVideos.SOURCE, it)
            }
        }
    }

    @Test
    fun tvVodControlsAdvanceAnEpisodeAndReturnToPreview() {
        assumeTrue(ScreenUtils.isTv(context))
        Hawk.put(HawkConfig.SHOW_PREVIEW, true)
        val fixture = server!!
        fixture.episodeCount = 3
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intent = Intent(context, DetailScreen::class.java)
            .putExtra("id", fixture.itemId()).putExtra("sourceKey", "phone-fixture")
        try {
            ScreenScenario.launch<DetailScreen>(intent).use { detail ->
                await(BooleanSupplier {
                    var ready = false
                    detail.onActivity {
                        val playing = (it.findViewById<VideoView<*>>(R.id.mVideoView)?.getDuration() ?: 0) > 0
                        ready = playing && it.requireViewById<View>(R.id.previewPlayerBlock).requestFocusFromTouch()
                    }
                    ready
                })
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                await(BooleanSupplier {
                    var fullscreen = false
                    detail.onActivity { fullscreen = it.fullscreen }
                    fullscreen
                })
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                onView(withId(R.id.play_next)).check(matches(hasFocus()))
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                await(BooleanSupplier {
                    RoomDataManger.getVodInfo("phone-fixture", fixture.itemId())?.playIndex == 1
                })
                detail.onActivity {
                    assertEquals(Configuration.ORIENTATION_LANDSCAPE, it.resources.configuration.orientation)
                }
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                var stillFullscreen = false
                await(BooleanSupplier {
                    var controlsHidden = false
                    detail.onActivity {
                        stillFullscreen = it.fullscreen
                        controlsHidden = it.findViewById<View>(R.id.bottom_container)?.isShown != true
                    }
                    controlsHidden
                })
                if (stillFullscreen) instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                await(BooleanSupplier {
                    var preview = false
                    detail.onActivity { preview = !it.fullscreen }
                    preview
                })
            }
        } finally {
            RoomDataManger.getVodInfo("phone-fixture", fixture.itemId())?.let {
                RoomDataManger.deleteVodRecord("phone-fixture", it)
            }
        }
    }

    @Test
    fun liveStartupReturnsToDeviceHomeLayout() {
        val isTv = ScreenUtils.isTv(context)
        val homeOrientation = if (isTv) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
        Hawk.put(HawkConfig.DEFAULT_LOAD_LIVE, true)
        val homeResponse = CountDownLatch(1)
        server!!.homeResponse = homeResponse
        val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            try {
                await(BooleanSupplier {
                    var landscapeLive = false
                    scenario.onActivity { host ->
                        landscapeLive = host.currentScreen is LiveScreen &&
                            host.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    }
                    landscapeLive
                })
                homeResponse.countDown()
                await(BooleanSupplier {
                    var recommendationsLoaded = false
                    scenario.onActivity { host ->
                        val home = host.findScreen(HomeScreen::class.java)!!
                        recommendationsLoaded = ViewModelProvider(home)[SourceViewModel::class.java]
                            .sortResult.value?.videoList?.isNotEmpty() == true
                    }
                    recommendationsLoaded
                })
                Espresso.pressBack()
                await(BooleanSupplier {
                    var homeVisible = false
                    scenario.onActivity { host ->
                        val home = host.currentScreen as? HomeScreen
                        homeVisible = host.resources.configuration.orientation == homeOrientation &&
                            home?.findViewById<RecyclerView>(R.id.tvHotList)?.childCount?.let { it > 0 } == true
                    }
                    homeVisible
                })
                val shortcuts = if (isTv) R.id.tvUserHome else R.id.mobileHomeActionsClip
                onView(withId(shortcuts)).check(matches(isDisplayed()))
            } finally {
                homeResponse.countDown()
            }
        }
    }

    private fun homeShows(home: ScreenScenario<HomeScreen>, source: String, title: String): Boolean {
        val matches = booleanArrayOf(false)
        home.onActivity { activity ->
            val label = activity.requireViewById<TextView>(R.id.tvName)
            val adapter = HomeSection.homeHotVodAdapter
            lastHomeStatus = "home label=${label.text}, selected=${ApiConfig.get().getHomeSourceBean()?.name}, " +
                "recommendation mode=${Hawk.get(HawkConfig.HOME_REC, -1)}, " +
                "items=${adapter?.data?.size}, first=${adapter?.data?.firstOrNull()?.name}"
            matches[0] = source.contentEquals(label.text) && adapter != null && adapter.data.any { vod -> title == vod.name }
        }
        return matches[0]
    }


    @Test
    @Throws(Exception::class)
    fun phoneDialogsKeepFieldsAndActionsWithinScreen() {
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            val layouts = arrayOf(
                "dialog_backup", "dialog_search_subtitle", "dialog_remote", "dialog_checkbox_search",
                "dialog_search_remotetv", "dialog_quick_search", "dialog_tip", "dialog_episode",
                "dialog_confirm", "dialog_api", "dialog_cast", "dialog_subtitle", "dialog_about",
                "dialog_danmu_api", "dialog_desc", "dialog_api_history", "dialog_danmu_setting",
                "dialog_search_danmu", "dialog_select", "dialog_xwalk", "dialog_live_password",
                "dialog_grid_filter"
            )
            for (layout in layouts) {
                val shown = AtomicReference<BaseDialog>()
                settings.onActivity { activity ->
                    val dialog = BaseDialog(activity)
                    dialog.setContentView(context.resources.getIdentifier(layout, "layout", context.packageName))
                    dialog.show()
                    shown.set(dialog)
                }
                SystemClock.sleep(150)
                settings.onActivity { activity ->
                    val decor = shown.get().window!!.decorView as ViewGroup
                    assertTrue(layout, decor.width <= activity.window.decorView.width)
                    assertContainedHorizontally(decor, layout, false)
                    if (layout == "dialog_danmu_setting") {
                        assertEquals("搜索在线弹幕 ›", shown.get().findViewById<TextView>(R.id.danmuSearch).text)
                    } else if (layout == "dialog_subtitle") {
                        assertEquals("本地字幕", shown.get().findViewById<TextView>(R.id.selectLocal).text)
                    }
                }
                screenshot(layout)
                settings.onActivity { shown.get().dismiss() }
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun phoneSheetsKeepLongEpisodeListsAndFiltersUsable() {
        val s = server!!
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            val episodes = ArrayList<VodInfo.VodSeries>()
            for (i in 1..120) episodes.add(VodInfo.VodSeries("第" + i + "集", s.base() + "/video.mp4"))
            val episodeDialog = AtomicReference<EpisodeDialog>()
            val selected = AtomicInteger(-1)
            settings.onActivity { activity ->
                val dialog = EpisodeDialog(activity, "共 120 集", episodes, 119) { selected.set(it) }
                episodeDialog.set(dialog)
                dialog.show()
            }
            SystemClock.sleep(800)
            settings.onActivity { activity ->
                val decor = episodeDialog.get().window!!.decorView
                assertTrue("Episode dialog must leave room above the sheet", decor.height < activity.window.decorView.height)
            }
            onView(withText("第120集")).inRoot(isDialog()).check(matches(isDisplayed()))
            screenshot("episodes-long-list")
            onView(withText("第120集")).inRoot(isDialog()).perform(click())
            assertEquals(119, selected.get())

            val category = MovieSort.SortData("movie", "电影")
            val filter = MovieSort.SortFilter()
            filter.key = "year"
            filter.name = "年份"
            filter.values = LinkedHashMap<String, String>().apply {
                put("2026", "2026")
                put("2025", "2025")
            }
            category.filters.add(filter)
            val changed = booleanArrayOf(false)
            val filterDialog = AtomicReference<GridFilterDialog>()
            settings.onActivity { activity ->
                val dialog = GridFilterDialog(activity)
                dialog.setData(category)
                dialog.setOnDismiss { changed[0] = true }
                dialog.show()
                filterDialog.set(dialog)
            }
            SystemClock.sleep(350)
            onView(withText("2026")).inRoot(isDialog()).perform(click())
            assertEquals("2026", category.filterSelect["year"])
            screenshot("filter-selection")
            onView(withContentDescription("关闭弹窗")).inRoot(isDialog()).perform(click())
            await(BooleanSupplier { !filterDialog.get().isShowing })
            await(BooleanSupplier { changed[0] })
            assertEquals("2026", category.filterSelect["year"])
        }
    }

    @Test
    @Throws(Exception::class)
    fun cancelAndSwipeDismissNeverClearFavorites() {
        val s = server!!
        val vod = VodInfo()
        vod.id = s.itemId()
        vod.name = "保留的收藏"
        vod.sourceKey = "phone-fixture"
        RoomDataManger.insertVodCollect(vod.sourceKey, vod)
        try {
            ScreenScenario.launch(CollectionScreen::class.java).use { collect ->
                collect.onActivity { activity -> activity.requireViewById<View>(R.id.tvClear).performClick() }
                SystemClock.sleep(500) // Wait for the entrance animation before tapping the moving action.
                onView(withText("取消")).inRoot(isDialog()).perform(click())
                SystemClock.sleep(500)
                onView(withContentDescription("关闭弹窗")).check(doesNotExist())
                assertTrue(RoomDataManger.isVodCollect(vod.sourceKey, vod.id))
                collect.onActivity { activity -> activity.requireViewById<View>(R.id.tvClear).performClick() }
                screenshot("confirm-clear")
                onView(withContentDescription("下滑关闭弹窗")).inRoot(isDialog()).perform(
                    GeneralSwipeAction(
                        Swipe.SLOW,
                        GeneralLocation.CENTER,
                        { view ->
                            val location = IntArray(2)
                            view.getLocationOnScreen(location)
                            floatArrayOf(location[0] + view.width / 2f, (location[1] + MobileSheets.dp(view.context, 100f)).toFloat())
                        },
                        Press.FINGER
                    )
                )
                SystemClock.sleep(500) // Wait for the sheet dismissal animation to remove its window.
                onView(withContentDescription("关闭弹窗")).check(doesNotExist())
                assertTrue(RoomDataManger.isVodCollect(vod.sourceKey, vod.id))
            }
        } finally {
            RoomDataManger.deleteVodCollect(vod.sourceKey, vod)
        }
    }

    private fun assertContainedHorizontally(view: View, layout: String, horizontalScroller: Boolean) {
        val scrolling = horizontalScroller || view is HorizontalScrollView || view is RecyclerView
        val visible = Rect()
        if (!scrolling && view is TextView && view.visibility == View.VISIBLE &&
            view.getGlobalVisibleRect(visible) && visible.height() > 4
        ) {
            assertTrue(
                "$layout: field clipped horizontally: ${view.text}",
                visible.width() + 3 >= view.width
            )
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                assertContainedHorizontally(view.getChildAt(i), layout, scrolling)
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun phoneUtilityScreensOpenAndExposeTouchActions() {
        ScreenScenario.launch(PushScreen::class.java).use { push ->
            push.onActivity { activity -> assertTrue(activity.requireViewById<View>(R.id.pushLocal).hasOnClickListeners()) }
            screenshot("push")
        }
        ScreenScenario.launch(LocalFileScreen::class.java).use { local ->
            local.onActivity { activity -> assertNotNull(activity.requireViewById(R.id.fileList)) }
            screenshot("local-files")
        }
    }

    @Test
    @Throws(Exception::class)
    fun searchNavigationUsesTheInputRowWithoutAnotherTitleBar() {
        ScreenScenario.launch(SearchScreen::class.java).use { search ->
            onView(withId(R.id.mobileSearchBack)).check(matches(isDisplayed()))
            search.onActivity { activity ->
                val back = activity.requireViewById<View>(R.id.mobileSearchBack)
                val input = activity.requireViewById<View>(R.id.etSearch)
                val backAt = IntArray(2)
                val inputAt = IntArray(2)
                back.getLocationOnScreen(backAt)
                input.getLocationOnScreen(inputAt)
                assertTrue(Math.abs(backAt[1] - inputAt[1]) < MobileSheets.dp(activity, 8f))
                assertTrue("Search input should be at the top of the page", inputAt[1] < MobileSheets.dp(activity, 64f))
            }
            screenshot("audit-search-inline-navigation")
            onView(withId(R.id.mobileSearchBack)).perform(click())
            // Activity teardown completes asynchronously after the click/transition.
            await(BooleanSupplier { search.state == Lifecycle.State.DESTROYED })
        }
    }

    @Test
    @Throws(Exception::class)
    fun populatedDialogListsExposeTheLastRowWithoutClippedFields() {
        val cases = arrayOf(
            intArrayOf(R.layout.dialog_search_subtitle, R.id.mGridView, R.layout.item_search_subtitle_result, R.id.subtitleName),
            intArrayOf(R.layout.dialog_search_danmu, R.id.mGridView, R.layout.item_search_danmu_result, R.id.danmuName),
            intArrayOf(R.layout.dialog_quick_search, R.id.mGridView, R.layout.item_quick_search_lite, R.id.tvName),
            intArrayOf(R.layout.dialog_backup, R.id.list, R.layout.item_dialog_backup, R.id.tvName),
            intArrayOf(R.layout.dialog_select, R.id.list, R.layout.item_dialog_select, R.id.tvName),
            intArrayOf(R.layout.dialog_api_history, R.id.list, R.layout.item_dialog_api_history, R.id.tvName),
            intArrayOf(R.layout.dialog_cast, R.id.list, R.layout.item_cast_device, R.id.tvDeviceName),
            intArrayOf(R.layout.dialog_checkbox_search, R.id.mGridView, R.layout.item_dialog_checkbox_search, R.id.oneSearchSource)
        )
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            for (spec in cases) {
                val shown = AtomicReference<BaseDialog>()
                val name = context.resources.getResourceEntryName(spec[0])
                settings.onActivity { activity ->
                    val dialog = BaseDialog(activity)
                    dialog.setContentView(spec[0])
                    val list = dialog.findViewById<RecyclerView>(spec[1])
                    list.layoutManager = LinearLayoutManager(activity)
                    val data = ArrayList<String>()
                    for (i in 1..40) data.add("第" + i + "项 · 很长的影片及文件名称用于检查手机上的文字边界")
                    list.adapter = object : BaseQuickAdapter<String, BaseViewHolder>(spec[2], data) {
                        override fun convert(holder: BaseViewHolder, value: String) {
                            holder.setText(spec[3], value)
                        }
                    }
                    val spinner = dialog.findViewById<View>(R.id.progressBar)
                    spinner?.visibility = View.GONE
                    val scanning = dialog.findViewById<View>(R.id.tvScanning)
                    scanning?.visibility = View.GONE
                    dialog.show()
                    shown.set(dialog)
                }
                SystemClock.sleep(250)
                settings.onActivity { activity ->
                    val list = shown.get().findViewById<RecyclerView>(spec[1])
                    assertTrue("$name has no useful list viewport", list.height >= MobileSheets.dp(activity, 48f))
                    list.scrollToPosition(39)
                }
                SystemClock.sleep(250)
                settings.onActivity {
                    val list = shown.get().findViewById<RecyclerView>(spec[1])
                    val last = list.findViewHolderForAdapterPosition(39)
                    assertNotNull(name, last)
                    last!!.itemView.requestRectangleOnScreen(Rect(0, 0, last.itemView.width, last.itemView.height), true)
                }
                SystemClock.sleep(200)
                try {
                    settings.onActivity {
                        val list = shown.get().findViewById<RecyclerView>(spec[1])
                        val row = list.findViewHolderForAdapterPosition(39)!!.itemView
                        val visible = Rect()
                        assertTrue(name, row.getGlobalVisibleRect(visible))
                        assertEquals("$name last row is cut off", row.height, visible.height())
                        assertContainedHorizontally(row, name, false)
                    }
                } finally {
                    screenshot("audit-filled-$name")
                    settings.onActivity { shown.get().dismiss() }
                }
            }
        }
    }

    @Test
    @Throws(Exception::class)
    fun filterOptionsWrapAndRestoreTheSelectionWithoutStaleViews() {
        val category = MovieSort.SortData("movie", "电影")
        val filter = MovieSort.SortFilter()
        filter.key = "area"
        filter.name = "地区"
        filter.values = LinkedHashMap<String, String>().apply {
            for (i in 1..36) put("地区选项$i", "area$i")
        }
        category.filters.add(filter)
        category.filterSelect["area"] = "area1"
        ScreenScenario.launch(SettingsScreen::class.java).use { settings ->
            val shown = AtomicReference<GridFilterDialog>()
            settings.onActivity { activity ->
                val dialog = GridFilterDialog(activity)
                dialog.setData(category)
                dialog.show()
                shown.set(dialog)
            }
            // Espresso does not wait for the window animation before calculating tap coordinates.
            SystemClock.sleep(500)
            onView(withText("地区选项1")).inRoot(isDialog()).check(matches(isSelected())).perform(click())
            assertFalse(category.filterSelect.containsKey("area"))
            settings.onActivity {
                val options = shown.get().findViewById<RecyclerView>(R.id.mFilterKv)
                assertFalse(options.layoutManager!!.canScrollHorizontally())
                val last = options.findViewHolderForAdapterPosition(35)!!.itemView
                last.requestRectangleOnScreen(Rect(0, 0, last.width, last.height), true)
            }
            onView(withText("地区选项36")).inRoot(isDialog()).perform(click())
            assertEquals("area36", category.filterSelect["area"])
            screenshot("audit-filter-options")
            settings.onActivity { shown.get().dismiss() }
        }
    }

    @Test
    @Throws(Exception::class)
    fun detailControlsAndLongEpisodeListsRemainReachableBelowPreview() {
        val s = server!!
        s.episodeCount = 120
        val preview = Hawk.get(HawkConfig.SHOW_PREVIEW, true)
        Hawk.put(HawkConfig.SHOW_PREVIEW, false)
        val intent = Intent(context, DetailScreen::class.java)
            .putExtra("id", s.itemId())
            .putExtra("sourceKey", "phone-fixture")
            .putExtra("title", "手机播放测试")
        try {
            ScreenScenario.launch<DetailScreen>(intent).use { detail ->
                await(BooleanSupplier {
                    val loaded = booleanArrayOf(false)
                    detail.onActivity { activity ->
                        val list = activity.requireViewById<RecyclerView>(R.id.mGridView)
                        loaded[0] = list.adapter != null && list.adapter!!.itemCount == 120
                    }
                    loaded[0]
                })
                onView(withId(R.id.tvCollect)).perform(scrollTo()).check(matches(isDisplayed()))
                onView(withId(R.id.mSeriesSortTv)).perform(scrollTo()).check(matches(isDisplayed()))
                detail.onActivity { activity ->
                    val groups = activity.requireViewById<RecyclerView>(R.id.mSeriesGroupView)
                    assertTrue("Episode group hit targets must not be clipped", groups.height >= MobileSheets.dp(activity, 48f))
                    val scroll = activity.requireViewById<NestedScrollView>(R.id.mobileDetailScroll)
                    scroll.fullScroll(View.FOCUS_DOWN)
                    activity.requireViewById<RecyclerView>(R.id.mGridView).scrollToPosition(119)
                }
                SystemClock.sleep(500)
                detail.onActivity { activity ->
                    val list = activity.requireViewById<RecyclerView>(R.id.mGridView)
                    val last = list.findViewHolderForAdapterPosition(119)!!.itemView
                    last.requestRectangleOnScreen(Rect(0, 0, last.width, last.height), true)
                }
                onView(withText("第120集")).check(matches(isCompletelyDisplayed()))
                screenshot("audit-detail-long-episodes")
            }
        } finally {
            Hawk.put(HawkConfig.SHOW_PREVIEW, preview)
        }
    }

    @Throws(Exception::class)
    @Test
    fun singleHostPreservesSearchStateAndDestroysPoppedScreen() {
        val intent = com.github.tvbox.osc.ui.activity.ScreenIntents.create(context, SearchScreen::class.java)
        androidx.test.core.app.ActivityScenario.launch<com.github.tvbox.osc.ui.activity.MainActivity>(intent).use { scenario ->
            val search = AtomicReference<SearchScreen>()
            val settings = AtomicReference<SettingsScreen>()
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { ready = it.currentScreen is SearchScreen }
                ready
            })
            scenario.onActivity { host ->
                search.set(host.currentScreen as SearchScreen)
                search.get().requireViewById<EditText>(R.id.etSearch).setText("导航状态测试")
                val nextIntent = com.github.tvbox.osc.ui.activity.ScreenIntents.create(host, SettingsScreen::class.java)
                host.intent = nextIntent
                host.openScreenIntent(nextIntent)
            }
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { host ->
                    ready = host.currentScreen is SettingsScreen
                    if (ready) settings.set(host.currentScreen as SettingsScreen)
                }
                ready
            })
            scenario.onActivity { host ->
                org.junit.Assert.assertSame(search.get().hostActivity, settings.get().hostActivity)
                assertNotNull(settings.get().findViewById<View>(R.id.llApi))
                host.currentScreen!!.onBackPressed()
            }
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { ready = it.currentScreen === search.get() && settings.get().isDestroyed }
                ready
            })
            scenario.onActivity {
                assertEquals("导航状态测试", search.get().requireViewById<EditText>(R.id.etSearch).text.toString())
                assertEquals(Lifecycle.State.DESTROYED, settings.get().lifecycle.currentState)
            }
            scenario.recreate()
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { host ->
                    val restored = host.currentScreen as? SearchScreen
                    ready = restored?.requireViewById<EditText>(R.id.etSearch)?.text?.toString() == "导航状态测试"
                }
                ready
            })
        }
    }

    @Test
    fun singleHostTabsAndConfigurationDialogSurviveRecreation() {
        val intent = com.github.tvbox.osc.ui.activity.ScreenIntents.create(context, HomeScreen::class.java)
        androidx.test.core.app.ActivityScenario.launch<com.github.tvbox.osc.ui.activity.MainActivity>(intent).use { scenario ->
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { ready = it.currentScreen is HomeScreen }
                ready
            })
            scenario.onActivity { it.navigate("search", tab = true) }
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { ready = it.currentScreen is SearchScreen }
                ready
            })
            scenario.onActivity {
                it.currentScreen!!.requireViewById<EditText>(R.id.etSearch).setText("标签恢复测试")
                it.navigate("setting", tab = true)
            }
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { ready = it.currentScreen is SettingsScreen }
                ready
            })
            scenario.onActivity { it.navigate("search", tab = true) }
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity {
                    ready = (it.currentScreen as? SearchScreen)
                        ?.requireViewById<EditText>(R.id.etSearch)?.text?.toString() == "标签恢复测试"
                }
                ready
            })
            scenario.onActivity { it.navigate("setting", tab = true) }
            await(BooleanSupplier {
                var ready = false
                scenario.onActivity { ready = it.currentScreen is SettingsScreen }
                ready
            })
            onView(withId(R.id.llApi)).perform(click())
            onView(withId(R.id.inputLive)).inRoot(isDialog())
                .perform(replaceText("配置草稿恢复测试"), closeSoftKeyboard())
            scenario.recreate()
            onView(withId(R.id.inputLive)).inRoot(isDialog())
                .check(matches(withText("配置草稿恢复测试")))
            onView(withId(R.id.mobileCancelApi)).inRoot(isDialog()).perform(click())
        }
    }

    private fun playback(url: String): JSONObject {
        val result = AtomicReference<JSONObject>()
        val latch = CountDownLatch(1)
        val model = SourceViewModel()
        val observer = Observer<JSONObject?> { value ->
            if (value != null) result.set(value)
            latch.countDown()
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            model.playResult.observeForever(observer)
            model.getPlay("phone-fixture", "test", "progress", url, "subtitle")
        }
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS))
            assertNotNull(result.get())
            return result.get()
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { model.playResult.removeObserver(observer) }
        }
    }

    @Throws(Exception::class)
    private fun await(condition: BooleanSupplier) {
        val end = SystemClock.elapsedRealtime() + 30000
        while (SystemClock.elapsedRealtime() < end) {
            if (condition.asBoolean) return
            SystemClock.sleep(100)
        }
        fail("Native operation did not finish within 30 seconds. $lastHomeStatus")
    }

    @Throws(Exception::class)
    private fun screenshot(name: String) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        SystemClock.sleep(600) // Let window and rotation animations reach the captured frame.
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        FileOutputStream(File(context.cacheDir, "native-$name.png")).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        bitmap.recycle()
    }

    private class FixtureServer(private val video: ByteArray) : NanoHTTPD("127.0.0.1", 0) {
        @Volatile
        var videoRequests: Int = 0

        @Volatile
        var episodeCount: Int = 1

        @Volatile
        var categoryCount: Int = 1

        @Volatile
        var homeResponse: CountDownLatch? = null

        @Volatile
        var episodeNames: List<String>? = null

        private fun episodes(url: String): String {
            val names = episodeNames ?: (1..episodeCount).map { "第" + it + "集" }
            return names.joinToString("#") { it + "$" + url }
        }

        fun base(): String {
            return "http://127.0.0.1:$listeningPort"
        }

        fun itemId(): String {
            return "fixture-$listeningPort"
        }

        override fun serve(session: IHTTPSession): Response {
            val b = base()
            val webpage = InstrumentationRegistry.getArguments().getString("externalPlaybackUrl", "$b/watch")
            return when (session.uri) {
                "/config", "/config2" -> newFixedLengthResponse(
                    Response.Status.OK,
                    "application/json",
                    "{\"sites\":[{\"key\":\"phone-fixture\",\"name\":\"手机测试源\",\"type\":1,\"api\":\"" + b + (if (session.uri == "/config2") "/second" else "/api") + "\"},{\"key\":\"phone-second\",\"name\":\"第二测试源\",\"type\":1,\"api\":\"" + b + "/second\"}],\"lives\":[{\"name\":\"手机直播\",\"type\":0,\"playerType\":\"2\",\"url\":\"" + b + "/live.txt\"}]}"
                )
                "/hls.m3u8" -> newFixedLengthResponse(
                    Response.Status.OK, "application/vnd.apple.mpegurl",
                    "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nsegment0001.ts\n#EXT-X-ENDLIST\n"
                )
                "/live.txt" -> newFixedLengthResponse(
                    Response.Status.OK,
                    "text/plain",
                    "测试分组,#genre#\n测试频道,$b/video.mp4"
                )
                "/epg" -> newFixedLengthResponse(
                    Response.Status.OK,
                    "application/json",
                    """{"epg_data":[{"title":"测试节目一","start":"00:00","end":"12:00"},{"title":"测试节目二","start":"12:00","end":"00:00"}]}"""
                )
                "/watch" -> newFixedLengthResponse(
                    Response.Status.OK,
                    "text/html",
                    "<!doctype html><html><body><video autoplay muted playsinline src='$b/video.mp4'></video></body></html>"
                )
                "/video.mp4" -> {
                    videoRequests++
                    val range = session.headers["range"]
                    var start = 0
                    if (range != null && range.startsWith("bytes=")) {
                        start = range.substring(6).split("-")[0].toInt()
                    }
                    start = Math.min(start, video.size - 1)
                    val response = newFixedLengthResponse(
                        if (range == null) Response.Status.OK else Response.Status.PARTIAL_CONTENT,
                        "video/mp4",
                        ByteArrayInputStream(video, start, video.size - start),
                        (video.size - start).toLong()
                    )
                    response.addHeader("Accept-Ranges", "bytes")
                    if (range != null) response.addHeader("Content-Range", "bytes " + start + "-" + (video.size - 1) + "/" + video.size)
                    response
                }
                else -> {
                    if (session.uri == "/api") homeResponse?.await(10, TimeUnit.SECONDS)
                    val categories = (1..categoryCount).joinToString(",") { id ->
                        val name = if (id == 1) "电影" else "分类$id"
                        """{"type_id":"$id","type_name":"$name"}"""
                    }
                    newFixedLengthResponse(
                        Response.Status.OK,
                        "application/json",
                        "{\"class\":[$categories],\"page\":1,\"pagecount\":1,\"list\":[{\"vod_id\":\"" + itemId() + "\",\"vod_name\":\"" + (if (session.uri == "/second") "第二线路内容" else "手机播放测试") + "\",\"vod_pic\":\"\",\"vod_play_from\":\"web\$\$\$direct\",\"vod_play_url\":\"" + episodes(webpage) + "$$$" + episodes("$b/video.mp4") + "\"}]}"
                    )
                }
            }
        }
    }
}
