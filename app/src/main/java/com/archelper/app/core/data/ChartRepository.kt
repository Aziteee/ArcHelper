package com.archelper.app.core.data

import android.content.Context
import com.archelper.app.core.model.ChartDatabase
import com.archelper.app.core.model.ChartDef
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.SongEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

class ChartRepository(private val context: Context? = null) {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var dbVersion: String = ""

    @Volatile
    private var dbUpdatedAt: String = ""

    @Volatile
    private var records: List<ChartRecord> = emptyList()

    @Volatile
    private var byKey: Map<String, ChartRecord> = emptyMap()

    fun isLoaded(): Boolean = records.isNotEmpty()
    fun version(): String = dbVersion
    fun updatedAt(): String = dbUpdatedAt
    fun allCharts(): List<ChartRecord> = records

    fun findChart(songId: String, ratingClass: Int): ChartRecord? {
        return byKey["$songId#$ratingClass"]
    }

    fun loadFromJsonString(jsonText: String) {
        val db = json.decodeFromString(ChartDatabase.serializer(), jsonText)
        applyDatabase(db)
    }

    fun ensureLoaded() {
        if (isLoaded()) return
        val ctx = context ?: return
        val overrideFile = File(ctx.filesDir, OVERRIDE_FILE)
        val raw = if (overrideFile.exists() && overrideFile.length() > 1000) {
            overrideFile.readText(Charsets.UTF_8)
        } else {
            ctx.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
        loadFromJsonString(raw)
    }

    private fun applyDatabase(db: ChartDatabase) {
        val list = ArrayList<ChartRecord>(db.songs.size * 3)
        val map = HashMap<String, ChartRecord>(db.songs.size * 4)
        for (song in db.songs) {
            for (chart in song.charts) {
                val displayTitle = chart.titleOverride?.takeIf { it.isNotBlank() } ?: song.title
                val titlePool = LinkedHashSet<String>().apply {
                    add(displayTitle)
                    addAll(chart.titlesOverride)
                    add(song.title)
                    addAll(song.titles)
                }.toList()
                val displayArtist = chart.artistOverride?.takeIf { it.isNotBlank() } ?: song.artist
                val rec = ChartRecord(
                    songId = song.id,
                    idx = song.idx,
                    displayTitle = displayTitle,
                    allTitles = titlePool,
                    searchTitles = song.searchTitles,
                    displayArtist = displayArtist,
                    searchArtists = song.searchArtists,
                    set = song.set,
                    ratingClass = chart.ratingClass,
                    diff = chart.diff,
                    rating = chart.rating,
                    ratingPlus = chart.ratingPlus,
                    constant = chart.constant,
                    notes = chart.notes,
                    jacketOverride = chart.jacketOverride
                )
                list.add(rec)
                map[rec.key] = rec
            }
        }
        dbVersion = db.version
        dbUpdatedAt = db.updatedAt
        records = list
        byKey = map
    }

    suspend fun updateFromSmartRte(client: OkHttpClient): Result<Pair<String, Int>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ctx = context ?: error("Context required for online chart update")
                val songlistObj = fetchJson(client, SMART_RTE_BASE + "songlist").jsonObject
                val constantsObj = fetchJson(client, SMART_RTE_BASE + "constants.json").jsonObject
                val chartMetaObj = fetchJson(client, SMART_RTE_BASE + "chartmeta.json").jsonObject

                val compiled = compileDatabase(songlistObj, constantsObj, chartMetaObj)
                val serialized = json.encodeToString(ChartDatabase.serializer(), compiled)
                val outFile = File(ctx.filesDir, OVERRIDE_FILE)
                outFile.writeText(serialized, Charsets.UTF_8)
                applyDatabase(compiled)
                compiled.version to records.size
            }
        }

    private fun fetchJson(client: OkHttpClient, url: String): JsonElement {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ArcHelper-Android/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
            val body = resp.body?.string() ?: error("Empty response from $url")
            return json.parseToJsonElement(body)
        }
    }

    private fun compileDatabase(
        songlistObj: JsonObject,
        constantsObj: JsonObject,
        chartMetaObj: JsonObject
    ): ChartDatabase {
        val diffByClass = mapOf(0 to "PST", 1 to "PRS", 2 to "FTR", 3 to "BYD", 4 to "ETR")
        val rawSongs = songlistObj["songs"]?.jsonArray ?: JsonArray(emptyList())
        val constantsByIdx = constantsObj["songConstants"]?.jsonObject ?: JsonObject(emptyMap())
        val chartMetaByIdx = chartMetaObj["songChartInfo"]?.jsonObject ?: JsonObject(emptyMap())

        val songsOut = ArrayList<SongEntry>(rawSongs.size)
        for (el in rawSongs) {
            val s = el.jsonObject
            val idx = s["idx"]?.jsonPrimitive?.intOrNull ?: continue
            val songId = s["id"]?.jsonPrimitive?.content ?: continue
            val idxStr = idx.toString()

            val titleLoc = s["title_localized"] as? JsonObject
            val baseTitle = titleLoc?.get("en")?.jsonPrimitive?.content
                ?: titleLoc?.values?.firstOrNull()?.let { (it as? JsonPrimitive)?.content }
                ?: songId
            val titles = collectUniqueStrings(titleLoc)
            val searchTitles = collectUniqueStrings(s["search_title"] as? JsonObject)
            val searchArtists = collectUniqueStrings(s["search_artist"] as? JsonObject)
            val artist = s["artist"]?.jsonPrimitive?.content?.trim().orEmpty()
            val set = s["set"]?.jsonPrimitive?.content.orEmpty()

            val constMap = constantsByIdx[idxStr] as? JsonObject
            val metaRow = chartMetaByIdx[idxStr] as? JsonObject
            val notesMap = metaRow?.get("notes") as? JsonObject

            val diffArr = s["difficulties"] as? JsonArray ?: JsonArray(emptyList())
            val chartsOut = ArrayList<ChartDef>(diffArr.size)
            for (dEl in diffArr) {
                val d = dEl.jsonObject
                val rc = d["ratingClass"]?.jsonPrimitive?.intOrNull ?: continue
                val diffKey = if (rc == 3 && constMap?.containsKey("INS") == true) {
                    "INS"
                } else {
                    diffByClass[rc] ?: continue
                }
                val constVal = (constMap?.get(diffKey) as? JsonPrimitive)?.doubleOrNull
                    ?: if (rc == 3) {
                        (constMap?.get("BYD") as? JsonPrimitive)?.doubleOrNull
                            ?: (constMap?.get("INS") as? JsonPrimitive)?.doubleOrNull
                    } else null

                val rating = (d["rating"] as? JsonPrimitive)?.intOrNull ?: 0
                val ratingPlus = (d["ratingPlus"] as? JsonPrimitive)?.booleanOrNull ?: false
                val effectiveConst = constVal ?: (rating.toDouble() + if (ratingPlus) 0.7 else 0.0)
                val notes = (notesMap?.get(diffKey) as? JsonPrimitive)?.intOrNull
                    ?: if (rc == 3) {
                        (notesMap?.get("BYD") as? JsonPrimitive)?.intOrNull
                            ?: (notesMap?.get("INS") as? JsonPrimitive)?.intOrNull
                    } else null

                val diffTitleObj = d["title_localized"] as? JsonObject
                val titleOverride = diffTitleObj?.get("en")?.jsonPrimitive?.content
                    ?: diffTitleObj?.values?.firstOrNull()?.let { (it as? JsonPrimitive)?.content }
                val titlesOverride = collectUniqueStrings(diffTitleObj)
                val artistOverride = (d["artist"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
                val jacketOverride = (d["jacketOverride"] as? JsonPrimitive)?.booleanOrNull ?: false

                chartsOut.add(
                    ChartDef(
                        ratingClass = rc,
                        diff = diffKey,
                        rating = rating,
                        ratingPlus = ratingPlus,
                        constant = effectiveConst,
                        notes = notes,
                        titleOverride = titleOverride,
                        titlesOverride = titlesOverride,
                        artistOverride = artistOverride,
                        jacketOverride = jacketOverride
                    )
                )
            }

            songsOut.add(
                SongEntry(
                    id = songId,
                    idx = idx,
                    title = baseTitle,
                    titles = titles,
                    artist = artist,
                    searchTitles = searchTitles,
                    searchArtists = searchArtists,
                    set = set,
                    charts = chartsOut
                )
            )
        }

        return ChartDatabase(
            version = constantsObj["version"]?.jsonPrimitive?.content.orEmpty(),
            updatedAt = constantsObj["updatedAt"]?.jsonPrimitive?.content.orEmpty(),
            songs = songsOut
        )
    }

    private fun collectUniqueStrings(obj: JsonObject?): List<String> {
        if (obj == null) return emptyList()
        val seen = LinkedHashSet<String>()
        (obj["en"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }?.let { seen.add(it) }
        for ((k, v) in obj) {
            if (k.endsWith("_dialog")) continue
            when (v) {
                is JsonPrimitive -> v.content.trim().takeIf { it.isNotEmpty() }?.let { seen.add(it) }
                is JsonArray -> v.forEach { item ->
                    (item as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }?.let { seen.add(it) }
                }
                else -> Unit
            }
        }
        return seen.toList()
    }

    companion object {
        private const val ASSET_FILE = "arc_charts.json"
        private const val OVERRIDE_FILE = "arc_charts_override.json"
        private const val SMART_RTE_BASE =
            "https://raw.githubusercontent.com/SmartRTE/SmartRTE.github.io/main/json/"
    }
}
