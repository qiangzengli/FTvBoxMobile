package com.fbox.mobile.sync

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import com.github.tvbox.osc.BuildConfig
import com.orhanobut.hawk.ProfileHawk
import com.orhanobut.hawk.Storage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class SyncSession(val server: String, val id: String, val username: String, val token: String) {
    val profile: String = syncHash("$server/$id")

    fun json() = JSONObject().put("server", server).put("id", id)
        .put("username", username).put("token", SessionTokens.encrypt(token, "$server/$id"))

    companion object {
        fun from(json: JSONObject) = SyncSession(
            json.getString("server"), json.getString("id"), json.getString("username"),
            SessionTokens.decrypt(json.getString("token"), json.getString("server") + "/" + json.getString("id"))
        )
    }
}

private object SessionTokens {
    private const val ALIAS = "fbox-cloud-session"
    private const val WRAPPING = "AES/GCM/NoPadding"

    private fun key(create: Boolean): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    fun encrypt(token: String, identity: String): String {
        if (token.isEmpty()) return ""
        val cipher = Cipher.getInstance(WRAPPING)
        cipher.init(Cipher.ENCRYPT_MODE, checkNotNull(key(true)))
        cipher.updateAAD(identity.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun decrypt(value: String, identity: String): String {
        if (value.isEmpty()) return ""
        return runCatching {
            val secret = key(false) ?: return ""
            val encoded = Base64.decode(value, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(WRAPPING)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, encoded, 0, 12))
            cipher.updateAAD(identity.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(encoded, 12, encoded.size - 12), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

internal object AccountProfiles {
    private lateinit var context: Context
    private lateinit var stateFile: AtomicFile
    private lateinit var directory: File
    private var storedServer = ""
    private var revocations = emptyList<SyncSession>()
    private val localProfile = ThreadLocal<String>()
    @Volatile var session: SyncSession? = null
        private set
    val profile: String get() = session?.profile.orEmpty()
    val server: String get() = session?.server ?: storedServer.ifBlank { BuildConfig.FBOX_SYNC_URL }
    var beforeSwitch: () -> Unit = {}
    var afterSwitch: () -> Unit = {}

    fun init(app: Context) {
        context = app
        directory = File(app.noBackupFilesDir, "account-sync").apply { mkdirs() }
        stateFile = AtomicFile(File(directory, "session.json"))
        val json = stateFile.readJson()
        session = json?.optJSONObject("session")?.let(SyncSession::from)
        storedServer = json?.optString("server").orEmpty()
        val pending = json?.optJSONArray("revocations") ?: JSONArray()
        revocations = (0 until pending.length()).map { SyncSession.from(pending.getJSONObject(it)) }
            .filter { it.token.isNotEmpty() }
    }

    fun syncState(profile: String) = AtomicFile(File(directory, "$profile.json"))

    fun preferences(profile: String = localProfile.get() ?: this.profile): SharedPreferences =
        context.getSharedPreferences(if (profile.isEmpty()) "Hawk2" else "Hawk2_$profile", Context.MODE_PRIVATE)

    fun cryptoPreferences(profile: String = localProfile.get() ?: this.profile): SharedPreferences =
        context.getSharedPreferences(if (profile.isEmpty()) "crypto.KEY_256" else "crypto.KEY_256_$profile", Context.MODE_PRIVATE)

    fun initializeHawk() {
        ProfileHawk.initialize(context, storage(), object : ProfileHawk.Profile {
            override fun current() = localProfile.get() ?: profile

            override fun context(profile: String): Context =
                object : ContextWrapper(context) {
                    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                        if (name == "crypto.KEY_256") cryptoPreferences(profile) else super.getSharedPreferences(name, mode)
                }
        })
    }

    fun <T> withPreferences(profile: String, action: () -> T): T {
        val previous = localProfile.get()
        localProfile.set(profile)
        return try {
            action()
        } finally {
            localProfile.set(previous)
        }
    }

    fun storage() = object : Storage {
        override fun <T> put(key: String, value: T): Boolean {
            val prefs = preferences()
            val result = prefs.edit().putString(key, value.toString()).commit()
            if (result && LocalSyncData.tracksPreference(key)) AccountSync.changed()
            return result
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T> get(key: String): T? = preferences().getString(key, null) as T?

        override fun delete(key: String): Boolean {
            val result = preferences().edit().remove(key).commit()
            if (result && LocalSyncData.tracksPreference(key)) AccountSync.changed()
            return result
        }

        override fun contains(key: String): Boolean = preferences().contains(key)

        override fun deleteAll(): Boolean = preferences().edit().clear().commit().also {
            if (it) AccountSync.changed()
        }

        override fun count(): Long = preferences().all.size.toLong()
    }

    fun activate(next: SyncSession, importGuest: Boolean) {
        val old = session
        if (old?.profile == next.profile) {
            persist(next, next.server, revocations)
            return
        }
        val prefs = preferences(next.profile)
        if (!prefs.contains("cloud_profile_created")) {
            if (importGuest) LocalSyncData.importGuest(next.profile)
            check(prefs.edit().putBoolean("cloud_profile_created", true).commit())
        }
        beforeSwitch()
        val pending = if (old != null && old.token.isNotEmpty()) revocations + old else revocations
        try {
            persist(next, next.server, pending)
        } finally {
            afterSwitch()
        }
    }

    fun expire() {
        val old = session ?: return
        persist(old.copy(token = ""), old.server, revocations)
    }

    fun signOut() {
        val old = session ?: return
        beforeSwitch()
        val pending = if (old.token.isNotEmpty()) revocations + old else revocations
        try {
            persist(null, old.server, pending)
        } finally {
            afterSwitch()
        }
    }

    fun pendingRevocations(): List<SyncSession> = revocations

    fun revoked(session: SyncSession) {
        persist(this.session, server, revocations - session)
    }

    private fun persist(next: SyncSession?, server: String, pending: List<SyncSession>) {
        val json = JSONObject().put("session", next?.json()).put("server", server)
            .put("revocations", JSONArray(pending.map { it.json() }))
        stateFile.writeJson(json)
        storedServer = server
        revocations = pending
        session = next
    }
}

internal fun syncHash(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    val hex = "0123456789abcdef"
    return buildString(digest.size * 2) {
        digest.forEach {
            append(hex[(it.toInt() and 0xff) shr 4])
            append(hex[it.toInt() and 0x0f])
        }
    }
}

internal fun AtomicFile.readJson(): JSONObject? = try {
    JSONObject(String(readFully(), Charsets.UTF_8))
} catch (error: java.io.FileNotFoundException) {
    if (baseFile.exists()) throw error
    null
}

internal fun AtomicFile.writeJson(json: JSONObject) {
    val output = startWrite()
    try {
        output.write(json.toString().toByteArray(Charsets.UTF_8))
        finishWrite(output)
    } catch (error: Exception) {
        failWrite(output)
        throw error
    }
}
