package com.fbox.mobile.sync

import com.github.tvbox.osc.BuildConfig
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

internal class SyncFailure(val code: String) : IOException(code)

internal object SyncApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val json = MediaType.parse("application/json; charset=utf-8")
    private val usernameRegex = Regex("[a-z0-9][a-z0-9_.-]{2,31}")
    private val idRegex = Regex("[a-f0-9]{32}")
    private val tokenRegex = Regex("[a-f0-9]{64}")

    fun serverAddress(input: String): String {
        val address = HttpUrl.parse(input.trim()) ?: throw SyncFailure("invalid_server")
        val debugLocal = BuildConfig.DEBUG && address.host() in setOf("127.0.0.1", "localhost", "::1", "10.0.2.2")
        if ((!address.isHttps && !debugLocal) || address.username().isNotEmpty() ||
            address.password().isNotEmpty() || address.query() != null || address.fragment() != null) {
            throw SyncFailure("invalid_server")
        }
        return address.toString().trimEnd('/')
    }

    fun authenticate(server: String, name: String, password: String, register: Boolean): SyncSession {
        val username = name.trim().lowercase(Locale.ROOT)
        if (!usernameRegex.matches(username)) throw SyncFailure("invalid_username")
        if (register) checkNewPassword(password)
        if (password.isEmpty() || password.toByteArray(Charsets.UTF_8).size > 256) throw SyncFailure("invalid_password")
        val body = JSONObject().put("username", username).put("password", password)
        val path = if (register) "/v1/auth/register" else "/v1/auth/login"
        return readSession(server, post(server, path, body))
    }

    fun changePassword(session: SyncSession, old: String, replacement: String): SyncSession {
        if (old.isEmpty()) throw SyncFailure("incorrect_password")
        checkNewPassword(replacement)
        val body = JSONObject().put("password", old).put("new_password", replacement)
        return readSession(session.server, post(session.server, "/v1/account/password", body, session.token))
            .also { if (it.id != session.id) throw SyncFailure("invalid_response") }
    }

    fun logout(session: SyncSession) {
        post(session.server, "/v1/auth/logout", JSONObject(), session.token)
    }

    fun sync(session: SyncSession, body: JSONObject): JSONObject =
        post(session.server, "/v1/sync", body, session.token)

    private fun checkNewPassword(password: String) {
        if (password.codePointCount(0, password.length) < 8 || password.toByteArray(Charsets.UTF_8).size > 256) {
            throw SyncFailure("invalid_password")
        }
    }

    private fun readSession(server: String, response: JSONObject): SyncSession {
        val id = response.optString("id")
        val token = response.optString("token")
        val username = response.optString("username")
        if (!idRegex.matches(id) || !tokenRegex.matches(token) || !usernameRegex.matches(username)) {
            throw SyncFailure("invalid_response")
        }
        return SyncSession(server, id, username, token)
    }

    private fun post(server: String, path: String, body: JSONObject, token: String = ""): JSONObject {
        val request = Request.Builder().url(server + path)
            .post(RequestBody.create(json, body.toString())).header("Accept", "application/json")
        if (token.isNotEmpty()) request.header("Authorization", "Bearer $token")
        client.newCall(request.build()).execute().use { response ->
            val source = response.body()?.source() ?: throw SyncFailure("invalid_response")
            if (source.request(12L * 1024 * 1024 + 1)) throw SyncFailure("invalid_response")
            val result = runCatching { JSONObject(source.readUtf8()) }.getOrNull()
            if (!response.isSuccessful) {
                throw SyncFailure(result?.optString("error")?.takeIf(String::isNotEmpty) ?: "server_error")
            }
            return result ?: throw SyncFailure("invalid_response")
        }
    }
}
