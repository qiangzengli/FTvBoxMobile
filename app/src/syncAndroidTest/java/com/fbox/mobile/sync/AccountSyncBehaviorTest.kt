package com.fbox.mobile.sync

import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.CacheManager
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.ui.activity.SettingsScreen
import com.github.tvbox.osc.ui.activity.MainActivity
import com.github.tvbox.osc.ui.activity.ScreenIntents
import com.github.tvbox.osc.ui.section.PlaybackSection
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.orhanobut.hawk.Hawk
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run the methods in the documented order on two disconnected app installations. */
@RunWith(AndroidJUnit4::class)
class AccountSyncBehaviorTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val args get() = InstrumentationRegistry.getArguments()
    private val address get() = checkNotNull(args.getString("fboxSyncServer"))
    private val username get() = checkNotNull(args.getString("fboxSyncUser"))
    private val password = "fixture-password"
    private val catalog = "cloud-test-source"
    private val movie = "fixture-42"
    private val episodeKey = "${catalog}${movie}主线路3第4集"
    private val progressKey get() = com.github.tvbox.osc.util.MD5.string2MD5(episodeKey)
    private val word = "跨设备同步测试"
    private val offlineWord = "离线补传测试"

    @Test fun accountPageHidesServerAfterLoginAndSync() {
        val fixtureUsername = "ui-fixture"
        val server = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response {
                val files = mutableMapOf<String, String>()
                session.parseBody(files)
                val body = when (session.uri) {
                    "/v1/auth/login" -> JSONObject()
                        .put("id", "1".repeat(32)).put("token", "2".repeat(64)).put("username", fixtureUsername)
                        .toString()
                    "/v1/sync" -> {
                        val request = JSONObject(files.getValue("postData"))
                        var cursor = request.getLong("cursor")
                        val changes = request.getJSONArray("changes")
                        val entries = JSONArray()
                        for (index in 0 until changes.length()) {
                            val change = changes.getJSONObject(index)
                            entries.put(JSONObject().put("key", change.getString("key"))
                                .put("revision", ++cursor).put("value", change.get("value")))
                        }
                        JSONObject().put("cursor", cursor).put("more", false).put("entries", entries).toString()
                    }
                    "/v1/auth/logout" -> "{}"
                    else -> return newFixedLengthResponse(Response.Status.NOT_FOUND, "application/json", "{}")
                }
                return newFixedLengthResponse(Response.Status.OK, "application/json", body)
            }
        }
        server.start()
        val fixtureAddress = "http://127.0.0.1:${server.listeningPort}"
        try {
            val intent = ScreenIntents.create(instrumentation.targetContext, AccountScreen::class.java)
            ActivityScenario.launch<MainActivity>(intent).use {
                compose.onNodeWithText("同步服务器地址").performTextReplacement(fixtureAddress)
                compose.onNodeWithText("用户名").performTextReplacement(fixtureUsername)
                compose.onNodeWithText("密码").performTextReplacement(password)
                compose.onNodeWithText("密码").performImeAction()
                waitForSync()
                compose.onNodeWithText(fixtureUsername).assertIsDisplayed()
                compose.onNodeWithText("立即同步").assertIsDisplayed()
                compose.onNodeWithText(fixtureAddress).assertDoesNotExist()
            }
        } finally {
            onMain { if (AccountProfiles.session?.username == fixtureUsername) AccountSync.signOut() }
            try {
                waitUntil { AccountSync.status.value.session?.username != fixtureUsername && !AccountSync.status.value.busy }
            } finally {
                server.stop()
            }
        }
    }

    @Test fun producerImportsGuestAndUploads() = withServer {
        onMain {
            assertNull(AccountProfiles.session)
            val info = VodInfo().apply {
                id = movie
                name = "跨设备连续剧"
                playFlag = "主线路"
                playIndex = 3
                playNote = "第4集"
            }
            HistoryHelper.setSearchHistory(word)
            RoomDataManger.insertVodRecord(catalog, info)
            RoomDataManger.insertVodCollect(catalog, info)
            CacheManager.save(progressKey, 53_250L)
            Hawk.put(HawkConfig.SEARCH_VIEW, 1)
            Hawk.put(HawkConfig.LIVE_API_URL, "example.com/fixture-live.m3u")
            val local = VodInfo().apply {
                id = "content://fbox.fixture/local-video"
                name = "本机视频"
            }
            RoomDataManger.insertVodRecord(com.fbox.mobile.LocalVideos.SOURCE, local)
        }
        ActivityScenario.launch<MainActivity>(ScreenIntents.create(instrumentation.targetContext, SettingsScreen::class.java)).use {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("账号与同步").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("账号与同步").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("同步服务器地址").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("同步服务器地址").assertIsDisplayed()
            compose.onNodeWithText("注册账号").performClick()
            compose.onNodeWithText("同步服务器地址").performTextReplacement(address)
            compose.onNodeWithText("用户名").performTextReplacement(username)
            compose.onNodeWithText("密码").performTextReplacement(password)
            compose.onNodeWithText("确认密码").performTextReplacement("invalid-confirmation")
            compose.onNodeWithText("确认密码").performImeAction()
            compose.onNodeWithText("两次输入的密码不一致").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("确认密码").performTextReplacement(password)
            compose.onNodeWithText("确认密码").performImeAction()
            waitForSync()
            compose.onNodeWithText("立即同步").assertIsDisplayed()
            compose.onNodeWithText(address).assertDoesNotExist()
            onMain {
                assertData()
                assertTrue(RoomDataManger.getAllVodRecord(100).any { it.sourceKey == com.fbox.mobile.LocalVideos.SOURCE })
            }
        }
    }

    @Test fun secondDeviceDownloadsThenDeletes() = withServer {
        onMain {
            assertNull(AccountProfiles.session)
            assertTrue(HistoryHelper.getSearchHistory().isEmpty())
            AccountSync.authenticate(address, username, password, register = false, importGuest = false)
        }
        waitForSync()
        onMain {
            assertData()
            assertFalse(RoomDataManger.getAllVodRecord(100).any { it.sourceKey == com.fbox.mobile.LocalVideos.SOURCE })
            HistoryHelper.clearSearchHistory()
            RoomDataManger.deleteVodRecordAll()
            RoomDataManger.deleteVodCollectAll()
            CacheManager.delete(progressKey, 0)
            AccountSync.syncNow()
        }
        waitForSync()
        onMain {
            assertTrue(HistoryHelper.getSearchHistory().isEmpty())
            assertNull(RoomDataManger.getVodInfo(catalog, movie))
        }
    }

    @Test fun producerDownloadsDeletesAndKeepsOfflineEdit() = withServer {
        onMain {
            assertEquals(username, AccountProfiles.session?.username)
            HistoryHelper.setSearchHistory(offlineWord)
            AccountSync.syncNow()
        }
        waitUntil { AccountSync.status.value.error == "unreachable" }
        onMain {
            assertTrue(offlineWord in HistoryHelper.getSearchHistory())
            assertTrue(word in HistoryHelper.getSearchHistory())
        }
    }

    @Test fun producerRecoversAndSwitchesToGuest() = withServer {
        onMain { AccountSync.syncNow() }
        waitForSync()
        onMain {
            assertEquals(listOf(offlineWord), HistoryHelper.getSearchHistory())
            assertNull(RoomDataManger.getVodInfo(catalog, movie))
            assertFalse(RoomDataManger.isVodCollect(catalog, movie))
            assertNull(CacheManager.getCache(progressKey))
            AccountSync.signOut()
        }
        waitUntil { AccountSync.status.value.session == null && !AccountSync.status.value.busy }
        onMain {
            assertEquals(listOf(word), HistoryHelper.getSearchHistory())
            assertTrue(RoomDataManger.isVodCollect(catalog, movie))
            AccountSync.authenticate(address, "other-" + syncHash(username).take(12), password,
                register = true, importGuest = false)
        }
        waitForSync()
        onMain {
            assertTrue(HistoryHelper.getSearchHistory().isEmpty())
            assertFalse(RoomDataManger.isVodCollect(catalog, movie))
            assertEquals(0, Hawk.get(HawkConfig.SEARCH_VIEW, 0))
            AccountSync.signOut()
        }
        waitUntil { AccountSync.status.value.session == null && !AccountSync.status.value.busy }
        onMain { AccountSync.authenticate(address, username, password, register = false, importGuest = false) }
        waitForSync()
        onMain {
            assertEquals(listOf(offlineWord), HistoryHelper.getSearchHistory())
            assertFalse(RoomDataManger.isVodCollect(catalog, movie))
        }
    }

    @Test fun secondDeviceReceivesOfflineEditAndPasswordRevocation() = withServer {
        onMain { AccountSync.syncNow() }
        waitForSync()
        var previousToken = ""
        onMain {
            assertEquals(listOf(offlineWord), HistoryHelper.getSearchHistory())
            previousToken = checkNotNull(AccountProfiles.session).token
            AccountSync.changePassword(password, "new-fixture-password")
        }
        waitUntil {
            val status = AccountSync.status.value
            val token = status.session?.token
            !token.isNullOrBlank() && token != previousToken && !status.busy
        }
        onMain { assertNull(AccountSync.status.value.error) }
        val rejected = runCatching { SyncApi.authenticate(address, username, password, false) }.exceptionOrNull()
        assertEquals("invalid_credentials", (rejected as? SyncFailure)?.code)
        assertEquals(username, SyncApi.authenticate(address, username, "new-fixture-password", false).username)
    }

    @Test fun producerReauthenticatesAfterPasswordChange() = withServer {
        onMain { AccountSync.syncNow() }
        waitUntil {
            val status = AccountSync.status.value
            status.session?.token == "" && status.error == "session_expired" && !status.busy
        }
        onMain {
            assertEquals(listOf(offlineWord), HistoryHelper.getSearchHistory())
            AccountSync.authenticate(address, username, "new-fixture-password", register = false, importGuest = false)
        }
        waitForSync()
        onMain {
            assertEquals(username, AccountProfiles.session?.username)
            assertEquals(listOf(offlineWord), HistoryHelper.getSearchHistory())
        }
    }

    private fun assertData() {
        assertEquals(listOf(word), HistoryHelper.getSearchHistory())
        val watch = checkNotNull(RoomDataManger.getVodInfo(catalog, movie))
        assertEquals("第4集", watch.playNote)
        assertEquals(3, watch.playIndex)
        assertTrue(RoomDataManger.isVodCollect(catalog, movie))
        assertEquals(53_250L, CacheManager.getCache(progressKey))
        assertEquals(53_250L, PlaybackSection().getSavedProgress(episodeKey))
        assertEquals(1, Hawk.get(HawkConfig.SEARCH_VIEW, 0))
        assertEquals("example.com/fixture-live.m3u", Hawk.get(HawkConfig.LIVE_API_URL, ""))
    }

    private fun withServer(block: () -> Unit) {
        assumeTrue(args.containsKey("fboxSyncServer") && args.containsKey("fboxSyncUser"))
        block()
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun waitForSync() = waitUntil {
        val status = AccountSync.status.value
        status.lastSynced > 0 && !status.busy && status.error == null
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 30_000
        while (!condition() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
        assertTrue("Sync did not reach the expected state (${AccountSync.status.value.error})", condition())
    }
}
