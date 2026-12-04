package com.fbox.mobile.sync

import com.fbox.mobile.LocalVideos
import com.github.tvbox.osc.cache.Cache
import com.github.tvbox.osc.cache.CacheManager
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.cache.VodRecord
import com.github.tvbox.osc.data.AppDataBase
import com.github.tvbox.osc.data.AppDataManager
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.orhanobut.hawk.Hawk
import okhttp3.HttpUrl
import org.json.JSONObject

internal object LocalSyncData {
    private const val SEARCH_TIMES = "cloud_search_times"
    private val gson = Gson()
    private val md5 = Regex("[a-f0-9]{32}")
    private val strings = setOf(
        HawkConfig.API_URL, HawkConfig.LIVE_API_URL, HawkConfig.API_LINE_SOURCE, HawkConfig.HOME_API,
        HawkConfig.DEFAULT_PARSE, HawkConfig.IJK_CODEC, HawkConfig.DANMU_API
    )
    private val lists = setOf(HawkConfig.API_HISTORY, HawkConfig.LIVE_API_HISTORY, HawkConfig.API_LINE_LIST)
    private val booleans = setOf(
        HawkConfig.SHOW_PREVIEW, HawkConfig.PARSE_WEBVIEW, HawkConfig.HISTORY_MERGE,
        HawkConfig.LIVE_CHANNEL_REVERSE, HawkConfig.LIVE_CROSS_GROUP, HawkConfig.LIVE_SHOW_NET_SPEED,
        HawkConfig.LIVE_SHOW_RESOLUTION, HawkConfig.LIVE_SHOW_TIME, HawkConfig.FAST_SEARCH_MODE,
        HawkConfig.HOME_REC_STYLE, HawkConfig.IJK_CACHE_PLAY, HawkConfig.M3U8_PURIFY,
        HawkConfig.AUTO_SWITCH_LINE, HawkConfig.DEFAULT_LOAD_LIVE, HawkConfig.DANMU_OPEN,
        HawkConfig.DANMU_RANDOM_COLOR, "danmu_api_use_default"
    )
    private val ints = setOf(
        HawkConfig.PLAY_TYPE, HawkConfig.PLAY_RENDER, HawkConfig.PLAY_SCALE, HawkConfig.LIVE_PLAY_SCALE,
        HawkConfig.PLAY_TIME_STEP, HawkConfig.DOH_URL, HawkConfig.HOME_REC, HawkConfig.HISTORY_NUM,
        HawkConfig.SEARCH_VIEW, HawkConfig.LIVE_CONNECT_TIMEOUT, HawkConfig.SUBTITLE_TEXT_SIZE,
        HawkConfig.SUBTITLE_TIME_DELAY, HawkConfig.SUBTITLE_EXO_SCALE,
        HawkConfig.DANMU_MAX_LINE
    )
    private val floats = setOf(
        HawkConfig.DANMU_SPEED, HawkConfig.DANMU_ALPHA, HawkConfig.DANMU_SIZE_SCALE,
        HawkConfig.SUBTITLE_EXO_POSITION
    )
    private val settings = strings + lists + booleans + ints + floats + HawkConfig.SOURCES_FOR_SEARCH
    private val addresses = setOf(HawkConfig.API_URL, HawkConfig.LIVE_API_URL, HawkConfig.API_LINE_SOURCE)
    private val sourceSelections = object : TypeToken<HashMap<String, HashMap<String, String>>>() {}.type
    private val stringList = object : TypeToken<ArrayList<String>>() {}.type

    fun tracksPreference(key: String) = key in settings || key == SEARCH_TIMES

    fun searchHistory(): List<String> = searches().entries
        .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
        .take(30).map { it.key }

    fun addSearch(title: String) {
        if (title.isBlank()) return
        val saved = searches()
        val next = (saved.values.maxOrNull() ?: 0) + 1
        saved[title] = maxOf(System.currentTimeMillis(), next)
        saveSearches(saved)
    }

    fun clearSearches() = saveSearches(emptyMap())

    private fun searches(): MutableMap<String, Long> {
        val raw = Hawk.get(SEARCH_TIMES, "")
        if (raw.isEmpty()) {
            val old = Hawk.get(HawkConfig.SEARCH_HISTORY, arrayListOf<String>())
            return old.distinct().asReversed().withIndex().associateTo(linkedMapOf()) { it.value to it.index + 1L }
        }
        val data = JSONObject(raw)
        return data.keys().asSequence().associateWithTo(linkedMapOf()) { data.getLong(it) }
    }

    private fun saveSearches(value: Map<String, Long>) {
        check(Hawk.put(SEARCH_TIMES, JSONObject(value).toString()))
    }

    fun importGuest(profile: String) {
        val values = capture("")
        val existing = capture(profile)
        apply(profile, values.filterKeys { it !in existing })
        val deviceSettings = AccountProfiles.withPreferences("") {
            settings.filter { it in addresses || it in lists || it == HawkConfig.SOURCES_FOR_SEARCH }
                .mapNotNull { key -> Hawk.get<Any>(key)?.let { key to it } }.toMap()
        }
        AccountProfiles.withPreferences(profile) {
            deviceSettings.forEach { (key, value) -> check(Hawk.put(key, value)) }
        }
        val guest = AppDataManager.get("")
        val local = AppDataManager.get(profile)
        local.runInTransaction {
            for (row in guest.getVodRecordDao().getAll(Int.MAX_VALUE)) {
                if (portableVod(row.sourceKey.orEmpty(), row.vodId.orEmpty())) continue
                val dao = local.getVodRecordDao()
                if (dao.getVodRecord(row.sourceKey, row.vodId) == null) {
                    row.id = 0
                    dao.insert(row)
                }
            }
            for (row in guest.getVodCollectDao().getAll()) {
                if (portableVod(row.sourceKey.orEmpty(), row.vodId.orEmpty())) continue
                val dao = local.getVodCollectDao()
                if (dao.getVodCollect(row.sourceKey, row.vodId) == null) {
                    row.id = 0
                    dao.insert(row)
                }
            }
            for (row in guest.getCacheDao().getLocalProgress()) local.getCacheDao().save(row)
        }
    }

    fun capture(profile: String): Map<String, String> = AccountProfiles.withPreferences(profile) {
        val db = AppDataManager.get(profile)
        val result = linkedMapOf<String, String>()
        settings.forEach { name ->
            settingValue(name)?.let { result["config:$name"] = it.toString() }
        }
        db.getVodRecordDao().getAll(Int.MAX_VALUE).forEach { item ->
            val id = item.vodId ?: return@forEach
            val source = item.sourceKey ?: return@forEach
            if (!portableVod(source, id)) return@forEach
            val info = runCatching { JsonParser.parseString(item.dataJson).asJsonObject }.getOrNull() ?: return@forEach
            if (info.get("name")?.let { !it.isJsonNull } != true) return@forEach
            val json = vodJson(source, id, item.updateTime).apply { add("data", info) }
            result.getOrPut(vodKey("w", source, id)) { json.toString() }
        }
        db.getVodCollectDao().getAll().forEach { item ->
            val source = item.sourceKey ?: return@forEach
            val id = item.vodId ?: return@forEach
            if (!portableVod(source, id)) return@forEach
            val json = vodJson(source, id, item.updateTime).apply {
                addProperty("name", item.name)
                addProperty("pic", item.pic)
            }
            result.getOrPut(vodKey("c", source, id)) { json.toString() }
        }
        searches().forEach { (title, time) ->
            result["s:${syncHash(title)}"] = JsonObject().apply {
                addProperty("title", title)
                addProperty("time", time)
            }.toString()
        }
        db.getCacheDao().getProgressCandidates().forEach { cache ->
            if (!md5.matches(cache.key)) return@forEach
            val data = cache.data ?: return@forEach
            val progress = CacheManager.toObject(data) as? Number ?: return@forEach
            result["p:${cache.key}"] = progress.toLong().toString()
        }
        result
    }

    fun protectedSetting(key: String): Boolean {
        val name = key.removePrefix("config:")
        return name in addresses && Hawk.contains(name) && !portableAddress(Hawk.get(name, ""))
    }

    fun apply(profile: String, changes: Map<String, String?>): Set<String> =
        AccountProfiles.withPreferences(profile) {
            val db = AppDataManager.get(profile)
            val applied = linkedSetOf<String>()
            val search = searches()
            var searchChanged = false
            val watches = db.getVodRecordDao().getAll(Int.MAX_VALUE)
                .groupBy { vodKey("w", it.sourceKey.orEmpty(), it.vodId.orEmpty()) }
            val favorites = db.getVodCollectDao().getAll()
                .groupBy { vodKey("c", it.sourceKey.orEmpty(), it.vodId.orEmpty()) }
            db.runInTransaction {
                changes.forEach { (key, value) ->
                    val json = value?.let(JsonParser::parseString)
                    val success = when (key.substringBefore(':')) {
                        "w" -> writeWatch(db, key, json, watches[key].orEmpty())
                        "c" -> writeFavorite(db, key, json, favorites[key].orEmpty())
                        "p" -> writeProgress(db, key.substringAfter(':'), json)
                        "s" -> {
                            val changed = writeSearch(search, key, json)
                            searchChanged = searchChanged || changed
                            changed
                        }
                        else -> false
                    }
                    if (success) applied += key
                }
            }
            if (searchChanged) saveSearches(search)
            changes.forEach { (key, value) ->
                if (key.startsWith("config:") && !protectedSetting(key) &&
                    writeSetting(key.substringAfter(':'), value)) applied += key
            }
            applied
        }

    private fun vodJson(source: String, id: String, time: Long) = JsonObject().apply {
        addProperty("source", source)
        addProperty("id", id)
        addProperty("time", time)
    }

    private fun vodKey(kind: String, source: String, id: String) = "$kind:${syncHash("$source\u0000$id")}"

    private fun portableVod(source: String, id: String): Boolean =
        source != LocalVideos.SOURCE && !id.startsWith("content:", true) && !id.startsWith("file:", true)

    private fun vodIdentity(key: String, json: JsonElement): Pair<String, String>? = runCatching {
        val data = json.asJsonObject
        val source = data.get("source").asString
        val id = data.get("id").asString
        require(portableVod(source, id) && vodKey(key.substringBefore(':'), source, id) == key)
        source to id
    }.getOrNull()

    private fun writeWatch(db: AppDataBase, key: String, json: JsonElement?, rows: List<VodRecord>): Boolean {
        val dao = db.getVodRecordDao()
        if (json == null) {
            rows.forEach(dao::delete)
            return true
        }
        val (source, id) = vodIdentity(key, json) ?: return false
        val item = runCatching {
            val data = json.asJsonObject
            val info = data.getAsJsonObject("data")
            require(info.get("name").asString.isNotBlank())
            VodRecord().apply {
                this.id = rows.firstOrNull()?.id ?: 0
                sourceKey = source
                vodId = id
                updateTime = data.get("time").asLong
                dataJson = info.toString()
            }
        }.getOrNull() ?: return false
        dao.insert(item)
        rows.drop(1).forEach(dao::delete)
        return true
    }

    private fun writeFavorite(db: AppDataBase, key: String, json: JsonElement?, rows: List<VodCollect>): Boolean {
        val dao = db.getVodCollectDao()
        if (json == null) {
            rows.forEach(dao::delete)
            return true
        }
        val (source, id) = vodIdentity(key, json) ?: return false
        val item = runCatching {
            val data = json.asJsonObject
            VodCollect().apply {
                this.id = rows.firstOrNull()?.id ?: 0
                sourceKey = source
                vodId = id
                updateTime = data.get("time").asLong
                name = data.get("name")?.takeUnless { it.isJsonNull }?.asString
                pic = data.get("pic")?.takeUnless { it.isJsonNull }?.asString
            }
        }.getOrNull() ?: return false
        dao.insert(item)
        rows.drop(1).forEach(dao::delete)
        return true
    }

    private fun writeProgress(db: AppDataBase, key: String, json: JsonElement?): Boolean {
        if (!md5.matches(key)) return false
        val dao = db.getCacheDao()
        val item = Cache().apply { this.key = key }
        if (json == null) {
            dao.delete(item)
        } else {
            val position = runCatching { json.asLong }.getOrNull()?.takeIf { it >= 0 } ?: return false
            item.data = CacheManager.toByteArray(position)
            dao.save(item)
        }
        return true
    }

    private fun writeSearch(search: MutableMap<String, Long>, key: String, json: JsonElement?): Boolean {
        if (json == null) {
            return search.keys.removeAll { "s:${syncHash(it)}" == key }
        }
        val item = runCatching {
            val data = json.asJsonObject
            data.get("title").asString to data.get("time").asLong
        }.getOrNull() ?: return false
        if ("s:${syncHash(item.first)}" != key || item.first.isBlank() || item.second !in 1..253402300799999L) return false
        search[item.first] = item.second
        return true
    }

    private fun settingValue(name: String): JsonElement? {
        if (protectedSetting("config:$name")) return null
        val local = Hawk.get<Any>(name) ?: return null
        val data = if (name in lists) {
            (local as? List<*>)?.filterIsInstance<String>()?.filter { value ->
                portableAddress(if (name == HawkConfig.API_LINE_LIST) HistoryHelper.getApiLineUrl(value) else value)
            } ?: return null
        } else if (name == HawkConfig.SOURCES_FOR_SEARCH) {
            (local as? Map<*, *>)?.filterKeys { it is String && portableAddress(it) } ?: return null
        } else local
        return gson.toJsonTree(data)
    }

    private fun writeSetting(name: String, value: String?): Boolean {
        if (name !in settings) return false
        if (value == null) {
            check(Hawk.delete(name))
            return true
        }
        val data = runCatching {
            val json = JsonParser.parseString(value)
            when (name) {
                in strings -> json.asString.takeIf { name !in addresses || portableAddress(it) }
                in booleans -> json.asJsonPrimitive.takeIf { it.isBoolean }?.asBoolean
                in ints -> json.asInt
                in floats -> json.asFloat.takeIf { it.isFinite() }
                in lists -> {
                    val items: ArrayList<String> = gson.fromJson(json, stringList)
                    val local = Hawk.get(name, arrayListOf<String>())
                    val nonPortable = local.filterNot {
                        portableAddress(if (name == HawkConfig.API_LINE_LIST) HistoryHelper.getApiLineUrl(it) else it)
                    }
                    ArrayList((items.filter {
                        portableAddress(if (name == HawkConfig.API_LINE_LIST) HistoryHelper.getApiLineUrl(it) else it)
                    } + nonPortable).distinct())
                }
                else -> {
                    val received: HashMap<String, HashMap<String, String>> = gson.fromJson(json, sourceSelections)
                    val saved = Hawk.get(name, hashMapOf<String, HashMap<String, String>>())
                    HashMap(received.filterKeys(::portableAddress) + saved.filterKeys { !portableAddress(it) })
                }
            }
        }.getOrNull() ?: return false
        check(Hawk.put(name, data))
        return true
    }

    private fun portableAddress(value: String): Boolean {
        val address = value.trim().substringBefore(";pk;")
        if (address.isEmpty()) return true
        if (address.startsWith("/") || address.contains('\\')) return false
        val url = if (address.contains("://")) address else "http://$address"
        return HttpUrl.parse(url) != null
    }
}
