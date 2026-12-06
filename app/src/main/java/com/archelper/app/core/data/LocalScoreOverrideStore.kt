package com.archelper.app.core.data

import android.content.Context
import com.archelper.app.core.model.LocalScoreRecord
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Persists user-edited chart scores locally in app private storage so higher manual scores
 * survive lower ST3 imports and get superseded when a newer ST3 contains a higher score.
 */
class LocalScoreOverrideStore(context: Context) {

    private val file = File(context.filesDir, OVERRIDES_FILE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val listSerializer = ListSerializer(LocalScoreRecord.serializer())

    @Volatile
    private var cache: LinkedHashMap<String, LocalScoreRecord>? = null

    @Synchronized
    fun getAll(): List<LocalScoreRecord> = ensureMap().values.toList()

    @Synchronized
    fun get(chartKey: String): LocalScoreRecord? = ensureMap()[chartKey]

    @Synchronized
    fun count(): Int = ensureMap().size

    @Synchronized
    fun upsert(record: LocalScoreRecord) {
        val map = ensureMap()
        map[record.key] = record
        persistLocked(map)
    }

    @Synchronized
    fun replaceAll(records: List<LocalScoreRecord>) {
        val map = LinkedHashMap<String, LocalScoreRecord>(records.size)
        for (record in records) {
            map[record.key] = record
        }
        cache = map
        persistLocked(map)
    }

    @Synchronized
    fun remove(chartKey: String) {
        val map = ensureMap()
        if (map.remove(chartKey) != null) {
            persistLocked(map)
        }
    }

    @Synchronized
    fun clearAll() {
        cache = LinkedHashMap()
        if (file.exists()) {
            file.delete()
        }
    }

    private fun ensureMap(): LinkedHashMap<String, LocalScoreRecord> {
        cache?.let { return it }
        val loaded = if (file.exists() && file.length() > 0L) {
            runCatching {
                val list = json.decodeFromString(listSerializer, file.readText(Charsets.UTF_8))
                LinkedHashMap<String, LocalScoreRecord>(list.size).apply {
                    for (item in list) {
                        this[item.key] = item
                    }
                }
            }.getOrElse { LinkedHashMap() }
        } else {
            LinkedHashMap()
        }
        cache = loaded
        return loaded
    }

    private fun persistLocked(map: Map<String, LocalScoreRecord>) {
        val list = map.values.toList()
        if (list.isEmpty()) {
            if (file.exists()) file.delete()
            return
        }
        val text = json.encodeToString(listSerializer, list)
        val tmp = File(file.parentFile, "$OVERRIDES_FILE.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val OVERRIDES_FILE = "local_score_overrides.json"
    }
}
