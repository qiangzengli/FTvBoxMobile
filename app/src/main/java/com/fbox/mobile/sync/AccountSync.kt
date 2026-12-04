package com.fbox.mobile.sync

import android.os.Handler
import android.os.Looper
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.OkGoHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.greenrobot.eventbus.EventBus
import org.json.JSONArray
import org.json.JSONObject
import com.orhanobut.hawk.Hawk
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import java.io.IOException

internal object AccountSync {
    data class Status(
        val session: SyncSession? = null,
        val busy: Boolean = false,
        val lastSynced: Long = 0,
        val error: String? = null
    )

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private val state = MutableStateFlow(Status())
    val status = state.asStateFlow()
    private var foreground = false
    private var queued = false
    private var applying = false
    private val upload = Runnable { syncNow() }
    private val poll = object : Runnable {
        override fun run() {
            if (foreground) {
                syncNow()
                handler.postDelayed(this, 30_000)
            }
        }
    }

    fun init() {
        state.value = Status(AccountProfiles.session)
    }

    fun foreground(active: Boolean) {
        foreground = active
        handler.removeCallbacks(poll)
        if (active) handler.post(poll) else if (AccountProfiles.session != null) syncNow()
    }

    fun changed() {
        if (AccountProfiles.session?.token.isNullOrEmpty()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { changed() }
            return
        }
        if (applying) return
        handler.removeCallbacks(upload)
        handler.postDelayed(upload, 1_500)
    }

    fun authenticate(address: String, name: String, password: String, register: Boolean, importGuest: Boolean) = action {
        val server = SyncApi.serverAddress(address)
        val next = withContext(Dispatchers.IO) { SyncApi.authenticate(server, name, password, register) }
        AccountProfiles.activate(next, importGuest)
        state.value = Status(next, busy = true)
        syncNow()
    }

    fun changePassword(old: String, replacement: String) = action {
        val session = AccountProfiles.session ?: throw SyncFailure("session_expired")
        val next = withContext(Dispatchers.IO) { SyncApi.changePassword(session, old, replacement) }
        AccountProfiles.activate(next, false)
        state.value = state.value.copy(session = next)
    }

    fun signOut() = action {
        AccountProfiles.signOut()
        state.value = Status(busy = true)
        revokePending()
    }

    fun syncNow() {
        if (queued || AccountProfiles.session?.token.isNullOrEmpty() && AccountProfiles.pendingRevocations().isEmpty()) return
        queued = true
        action {
            queued = false
            val session = AccountProfiles.session
            if (session != null && session.token.isNotEmpty()) synchronize(session)
            revokePending()
        }
    }

    private fun action(task: suspend () -> Unit) {
        scope.launch {
            mutex.withLock {
                state.value = state.value.copy(busy = true, error = null)
                try {
                    task()
                } catch (error: SyncFailure) {
                    if (error.code == "session_expired") AccountProfiles.expire()
                    state.value = state.value.copy(error = error.code)
                } catch (_: IOException) {
                    state.value = state.value.copy(error = "unreachable")
                } catch (error: Exception) {
                    android.util.Log.e("AccountSync", "Sync state could not be processed", error)
                    state.value = state.value.copy(error = "local_error")
                } finally {
                    state.value = state.value.copy(session = AccountProfiles.session, busy = false)
                }
            }
        }
    }

    private suspend fun revokePending() {
        for (session in AccountProfiles.pendingRevocations()) {
            try {
                withContext(Dispatchers.IO) { SyncApi.logout(session) }
                AccountProfiles.revoked(session)
            } catch (_: IOException) {
                // The old token is queued in private storage until the server can revoke it.
            }
        }
    }

    private suspend fun synchronize(session: SyncSession) {
        handler.removeCallbacks(upload)
        val profile = session.profile
        val file = AccountProfiles.syncState(profile)
        val saved = file.readJson() ?: JSONObject()
        val baseline = saved.optJSONObject("entries") ?: JSONObject()
        saved.put("entries", baseline)
        saved.optJSONObject("pending")?.let { pending -> finishPage(profile, file, saved, baseline, pending) }
        var oversized = false
        repeat(24) {
            val current = withContext(Dispatchers.IO) { LocalSyncData.capture(profile) }
            val cursor = saved.optLong("cursor")
            val changes = JSONArray()
            val previousFlight = saved.optJSONObject("flight")
            val pullOnly = previousFlight != null || !saved.optBoolean("initialized") || saved.optBoolean("more")
            val sent = JSONObject()
            if (!pullOnly) {
                val keys = current.keys + baseline.keys().asSequence().filter { baseline.getJSONObject(it).value() != null }
                for (key in keys.sortedBy { it in current }) {
                    if (LocalSyncData.protectedSetting(key)) continue
                    val archived = baseline.optJSONObject(key)
                    val value = current[key]
                    if (archived?.value() == value) continue
                    if (value != null && value.toByteArray(Charsets.UTF_8).size > 64 * 1024) {
                        oversized = true
                        continue
                    }
                    if (changes.length() == 32) break
                    changes.put(JSONObject().put("key", key).put("base", archived?.optLong("revision") ?: 0)
                        .put("value", value ?: JSONObject.NULL))
                    sent.put(key, value ?: JSONObject.NULL)
                }
            }
            val request = JSONObject().put("cursor", cursor).put("changes", changes)
            if (changes.length() > 0) {
                saved.put("flight", sent)
                file.writeJson(saved)
            }
            val page = withContext(Dispatchers.IO) { SyncApi.sync(session, request) }
            val entries = page.getJSONArray("entries")
            val nextCursor = page.getLong("cursor")
            var revision = cursor
            val expected = JSONObject()
            for (index in 0 until entries.length()) {
                val row = entries.getJSONObject(index)
                val key = row.getString("key")
                val nextRevision = row.getLong("revision")
                check(nextRevision > revision && nextRevision <= nextCursor)
                revision = nextRevision
                val wasSent = previousFlight?.has(key) == true && previousFlight.value(key) == row.value()
                val initialValue = if (wasSent) previousFlight?.value(key) else current[key]
                expected.put(key, initialValue ?: JSONObject.NULL)
            }
            check(nextCursor >= cursor)
            val pending = JSONObject().put("page", page).put("expected", expected)
            if (entries.length() != 0 || nextCursor != cursor || pullOnly || changes.length() != 0) {
                saved.put("pending", pending)
                file.writeJson(saved)
                finishPage(profile, file, saved, baseline, pending)
            }
            if (!page.getBoolean("more") && !pullOnly && changes.length() == 0) {
                state.value = state.value.copy(lastSynced = System.currentTimeMillis(),
                    error = if (oversized) "entry_too_large" else null)
                return
            }
        }
        changed()
    }

    private fun finishPage(
        profile: String,
        file: android.util.AtomicFile,
        saved: JSONObject,
        baseline: JSONObject,
        pending: JSONObject
    ) {
        val page = pending.getJSONObject("page")
        val expected = pending.getJSONObject("expected")
        val rows = page.getJSONArray("entries")
        val current = if (rows.length() == 0) emptyMap() else LocalSyncData.capture(profile)
        val ready = linkedMapOf<String, String?>()
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            val key = row.getString("key")
            if (current[key] == expected.value(key) && current[key] != row.value()) ready[key] = row.value()
        }
        applying = true
        val applied = try {
            if (ready.isEmpty()) emptySet() else LocalSyncData.apply(profile, ready)
        } finally {
            applying = false
        }
        val after = if (applied.isEmpty()) current else LocalSyncData.capture(profile)
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            val key = row.getString("key")
            // A newer local edit stays visible and is uploaded against the received revision.
            val value = if (key in ready) after[key] else row.value()
            baseline.put(key, JSONObject().put("revision", row.getLong("revision")).put("value", value ?: JSONObject.NULL))
        }
        saved.put("cursor", page.getLong("cursor")).put("initialized", true).put("more", page.getBoolean("more"))
        saved.remove("pending")
        val flight = saved.optJSONObject("flight")
        if (flight != null) {
            for (index in 0 until rows.length()) flight.remove(rows.getJSONObject(index).getString("key"))
            if (!page.getBoolean("more") || flight.length() == 0) saved.remove("flight")
        }
        file.writeJson(saved)
        if (applied.isNotEmpty()) {
            if ("config:${HawkConfig.DOH_URL}" in applied) {
                OkGoHelper.reloadDns()
                IjkMediaPlayer.toggleDotPort(Hawk.get(HawkConfig.DOH_URL, 0) > 0)
            }
            EventBus.getDefault().post(RefreshEvent(RefreshEvent.TYPE_CLOUD_DATA_CHANGED, applied))
        }
    }

    private fun JSONObject.value(key: String = "value"): String? = if (isNull(key)) null else getString(key)
}
