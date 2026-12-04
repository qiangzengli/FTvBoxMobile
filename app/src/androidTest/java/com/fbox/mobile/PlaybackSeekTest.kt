package com.fbox.mobile

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.core.content.FileProvider
import androidx.core.view.allViews
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.player.controller.VodController
import com.github.tvbox.osc.ui.activity.DetailScreen
import com.github.tvbox.osc.ui.activity.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.doikki.videoplayer.player.AbstractPlayer
import xyz.doikki.videoplayer.player.VideoView
import java.io.File

@RunWith(AndroidJUnit4::class)
class PlaybackSeekTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun timelineTracksPlaybackAndSeeksOnTapAndDrag() = withPlayer { controller, player ->
        compose.runOnIdle {
            player.position = 25_000L
            controller.showBottom()
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("00:25").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("02:00").assertIsDisplayed()
        val slider = compose.onNodeWithContentDescription("播放进度")
        slider.performTouchInput { click(center) }
        compose.runOnIdle { assertTrue(player.seeks.single() in 59_000L..61_000L) }

        slider.performTouchInput {
            swipe(center, Offset(width * 0.75f, center.y), 400)
        }
        compose.runOnIdle {
            assertEquals(2, player.seeks.size)
            assertTrue(player.seeks.last() in 85_000L..95_000L)
        }
    }

    @Test fun swipeCommitsWhenReleasedAndClearsThePreviewWhenCancelled() = withPlayer { controller, player ->
        val committedTime = "00:50 / 02:00"
        var downTime = 0L
        compose.runOnIdle {
            downTime = startSwipe(controller)
            assertTrue(player.seeks.isEmpty())
        }
        compose.onNodeWithText(committedTime).assertIsDisplayed()
        compose.runOnIdle {
            dispatchSwipeEvent(controller, downTime, 400, MotionEvent.ACTION_UP, 0.5f)
            assertEquals(listOf(50_000L), player.seeks)
        }
        waitForPreviewToDisappear(committedTime)

        val cancelledTime = "01:20 / 02:00"
        compose.runOnIdle { downTime = startSwipe(controller) }
        compose.onNodeWithText(cancelledTime).assertIsDisplayed()
        compose.runOnIdle {
            dispatchSwipeEvent(controller, downTime, 300, MotionEvent.ACTION_CANCEL, 0.5f)
            assertEquals(listOf(50_000L), player.seeks)
        }
        waitForPreviewToDisappear(cancelledTime)
    }

    @Test fun remoteSeekCommitsAndDismissesThePreview() = withPlayer { controller, player ->
        val preview = "00:30 / 02:00"
        compose.runOnIdle {
            assertTrue(controller.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)))
            assertTrue(player.seeks.isEmpty())
        }
        compose.onNodeWithText(preview).assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(controller.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT)))
            assertEquals(listOf(30_000L), player.seeks)
        }
        waitForPreviewToDisappear(preview)
    }

    @Test fun remoteSeeksThroughTheFocusedTimelineWhilePaused() = withPlayer { controller, player ->
        compose.runOnIdle {
            player.playing = false
            controller.setPlayState(VideoView.STATE_PAUSED)
            controller.showBottom()
        }
        val slider = compose.onNodeWithContentDescription("播放进度")
        slider.performSemanticsAction(SemanticsActions.RequestFocus)
        slider.assertIsFocused()
        compose.runOnIdle {
            assertTrue(controller.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)))
            assertTrue(controller.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT)))
            assertEquals(listOf(30_000L), player.seeks)
            assertTrue(!player.isPlaying())
        }
        compose.onNodeWithText("00:30").assertIsDisplayed()
        waitForPreviewToDisappear("00:30 / 02:00")
    }

    @Test fun timelineMovesTheActualVideoPosition() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val video = File.createTempFile("seek-test-", ".mp4", context.cacheDir)
        try {
            instrumentation.context.assets.open("seek-fixture.mp4").use { source ->
                video.outputStream().use { source.copyTo(it) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", video)
            ScreenScenario.launch<DetailScreen>(LocalVideos.intent(context, uri)).use { scenario ->
                lateinit var player: VideoView<*>
                compose.waitUntil(15_000) {
                    var playing = false
                    scenario.onActivity { screen ->
                        screen.getPlaybackSection()?.player?.let {
                            player = it
                            playing = it.isPlaying() && it.getDuration() > 100_000 && it.getCurrentPosition() > 0
                        }
                    }
                    playing
                }
                scenario.onActivity { screen -> screen.enterFullPreview() }
                compose.waitForIdle()
                scenario.onActivity { screen ->
                    screen.window.decorView.allViews.filterIsInstance<VodController>().first().showBottom()
                }
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("02:00").fetchSemanticsNodes().isNotEmpty()
                }
                val slider = compose.onNodeWithContentDescription("播放进度")
                slider.performTouchInput { click(center) }
                compose.waitUntil(8_000) {
                    compose.runOnIdle { player.getCurrentPosition() in 58_000L..66_000L }
                }
                slider.performTouchInput { swipe(center, Offset(width * 0.75f, center.y), 400) }
                compose.waitUntil(8_000) {
                    compose.runOnIdle { player.getCurrentPosition() in 85_000L..97_000L }
                }
            }
        } finally {
            video.delete()
        }
    }

    private fun withPlayer(test: (VodController, TestPlayer) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var player: TestPlayer
            lateinit var controller: VodController
            scenario.onActivity { activity ->
                player = TestPlayer(activity)
                controller = VodController(activity).apply {
                    setMediaPlayer(player)
                    setPlayerState(VideoView.PLAYER_FULL_SCREEN)
                    setPlayState(VideoView.STATE_PLAYING)
                }
                activity.addContentView(controller, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            }
            compose.waitForIdle()
            test(controller, player)
        }
    }

    private fun waitForPreviewToDisappear(text: String) {
        compose.waitUntil(3_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    }

    private fun startSwipe(controller: VodController): Long {
        val downTime = SystemClock.uptimeMillis() - 500
        dispatchSwipeEvent(controller, downTime, 0, MotionEvent.ACTION_DOWN, 0.25f)
        dispatchSwipeEvent(controller, downTime, 200, MotionEvent.ACTION_MOVE, 0.5f)
        return downTime
    }

    private fun dispatchSwipeEvent(controller: VodController, downTime: Long, offset: Long, action: Int, fraction: Float) {
        val event = MotionEvent.obtain(downTime, downTime + offset, action, controller.width * fraction, controller.height * 0.45f, 0)
        try {
            controller.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    private class TestPlayer(activity: MainActivity) : VideoView<AbstractPlayer>(activity) {
        var position = 20_000L
        var playing = true
        val seeks = mutableListOf<Long>()

        override fun getDuration() = 120_000L
        override fun getCurrentPosition() = position
        override fun isPlaying() = playing
        override fun seekTo(pos: Long) {
            seeks += pos
            position = pos
        }
    }
}
