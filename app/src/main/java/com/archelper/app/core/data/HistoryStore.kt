package com.archelper.app.core.data

import android.content.Context
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.HistorySource
import com.archelper.app.core.model.PttHistoryRecord
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.model.ScoreHistoryRecord
import com.archelper.app.core.ptt.PttCalculator
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.abs

/**
 * Persists PTT history and per-chart score history in app private storage.
 */
class HistoryStore(private val baseDir: File) {

    constructor(context: Context) : this(context.filesDir)

    private val pttFile = File(baseDir, PTT_HISTORY_FILE)
    private val scoreFile = File(baseDir, SCORE_HISTORY_FILE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val pttListSerializer = ListSerializer(PttHistoryRecord.serializer())
    private val scoreMapSerializer = MapSerializer(
        String.serializer(),
        ListSerializer(ScoreHistoryRecord.serializer())
    )

    @Volatile
    private var pttCache: MutableList<PttHistoryRecord>? = null

    @Volatile
    private var scoreCache: LinkedHashMap<String, MutableList<ScoreHistoryRecord>>? = null

    @Synchronized
    fun getPttHistory(): List<PttHistoryRecord> = ensurePttList().toList()

    @Synchronized
    fun pttHistoryCount(): Int = ensurePttList().size

    @Synchronized
    fun recordPttSnapshot(
        report: B50Report,
        source: HistorySource,
        note: String = "",
        timestampMillis: Long = System.currentTimeMillis(),
        force: Boolean = false
    ): PttHistoryRecord? {
        if (report.totalCount == 0 && !force) return null
        val list = ensurePttList()
        val last = list.lastOrNull()
        if (!force && last != null) {
            val samePtt = abs(report.overallPotential - last.overallPotential) < 1e-6 &&
                abs(report.b50Average - last.b50Average) < 1e-6 &&
                abs(report.b10Average - last.b10Average) < 1e-6
            if (samePtt) return null
        }
        val entry = PttHistoryRecord(
            id = UUID.randomUUID().toString(),
            timestampMillis = timestampMillis,
            overallPotential = report.overallPotential,
            b50Average = report.b50Average,
            b10Average = report.b10Average,
            b50Floor = report.b50Floor,
            b10Floor = report.b10Floor,
            source = source,
            note = note.trim()
        )
        list.add(entry)
        list.sortBy { it.timestampMillis }
        persistJson(pttFile, pttListSerializer, list)
        return entry
    }

    @Synchronized
    fun addManualPttRecord(
        overallPotential: Double,
        b50Average: Double = overallPotential,
        b10Average: Double = overallPotential,
        note: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ): PttHistoryRecord {
        val list = ensurePttList()
        val entry = PttHistoryRecord(
            id = UUID.randomUUID().toString(),
            timestampMillis = timestampMillis,
            overallPotential = overallPotential.coerceAtLeast(0.0),
            b50Average = b50Average.coerceAtLeast(0.0),
            b10Average = b10Average.coerceAtLeast(0.0),
            source = HistorySource.MANUAL,
            note = note.trim()
        )
        list.add(entry)
        list.sortBy { it.timestampMillis }
        persistJson(pttFile, pttListSerializer, list)
        return entry
    }

    @Synchronized
    fun deletePttRecord(id: String): Boolean {
        val list = ensurePttList()
        val removed = list.removeAll { it.id == id }
        if (removed) {
            persistJson(pttFile, pttListSerializer, list)
        }
        return removed
    }

    @Synchronized
    fun clearPttHistory() {
        pttCache = mutableListOf()
        if (pttFile.exists()) pttFile.delete()
    }

    @Synchronized
    fun getChartHistory(chartKey: String): List<ScoreHistoryRecord> =
        ensureScoreMap()[chartKey]?.toList().orEmpty()

    @Synchronized
    fun getAllChartHistories(): Map<String, List<ScoreHistoryRecord>> =
        ensureScoreMap().mapValues { it.value.toList() }

    @Synchronized
    fun totalScoreHistoryCount(): Int = ensureScoreMap().values.sumOf { it.size }

    @Synchronized
    fun trackedChartCount(): Int = ensureScoreMap().count { it.value.isNotEmpty() }

    @Synchronized
    fun syncFromSt3AndReport(
        rawRows: List<RawScoreRow>,
        report: B50Report,
        isExplicitImport: Boolean,
        importedAtMillis: Long = System.currentTimeMillis(),
        chartLookup: (songId: String, ratingClass: Int) -> ChartRecord?
    ): Boolean {
        val map = ensureScoreMap()
        var modified = false

        if (isExplicitImport && rawRows.isNotEmpty()) {
            // Deduplicate ST3 rows per chart keeping max score & max clearType
            val deduped = LinkedHashMap<String, RawScoreRow>()
            for (row in rawRows) {
                val key = "${row.songId}#${row.songDifficulty}"
                val existing = deduped[key]
                if (existing == null) {
                    deduped[key] = row
                } else {
                    val bestScore = maxOf(existing.score, row.score)
                    val useRow = row.score >= existing.score
                    val bestClear = maxOf(existing.clearType, row.clearType)
                    deduped[key] = (if (useRow) row else existing).copy(
                        score = bestScore,
                        clearType = bestClear
                    )
                }
            }

            for (row in deduped.values) {
                val chart = chartLookup(row.songId, row.songDifficulty) ?: continue
                val clearStatus = ClearStatus.fromCode(row.clearType, row.score)
                val list = map.getOrPut(chart.key) { mutableListOf() }
                val lastOverall = list.lastOrNull()
                val lastSt3 = list.lastOrNull {
                    it.source == HistorySource.ST3_IMPORT || it.source == HistorySource.INITIAL
                }
                val shouldRecord = when {
                    lastOverall == null -> true
                    lastSt3 == null ->
                        row.score != lastOverall.score || clearStatus.ordinal != lastOverall.clearType
                    else ->
                        (row.score != lastSt3.score || clearStatus.ordinal != lastSt3.clearType) &&
                            (row.score != lastOverall.score || clearStatus.ordinal != lastOverall.clearType)
                }
                val matchingExisting = list.lastOrNull {
                    (it.source == HistorySource.ST3_IMPORT || it.source == HistorySource.INITIAL) &&
                        it.score == row.score &&
                        it.clearType == clearStatus.ordinal
                }
                val normalizedDate = PttCalculator.normalizeDateMillis(row.date)

                if (matchingExisting != null && matchingExisting.timestampMillis != normalizedDate) {
                    val idx = list.indexOf(matchingExisting)
                    if (idx >= 0) {
                        list[idx] = matchingExisting.copy(timestampMillis = normalizedDate)
                        list.sortBy { it.timestampMillis }
                        modified = true
                    }
                }

                if (shouldRecord) {
                    val ptt = PttCalculator.calculatePlayPotential(
                        score = row.score,
                        constant = chart.constant,
                        isClear = clearStatus.isCleared
                    )
                    list.add(
                        ScoreHistoryRecord(
                            id = UUID.randomUUID().toString(),
                            songId = chart.songId,
                            ratingClass = chart.ratingClass,
                            score = row.score,
                            perfect = row.perfectCount,
                            shinyPerfect = row.shinyPerfectCount,
                            far = row.nearCount,
                            lost = row.missCount,
                            clearType = clearStatus.ordinal,
                            playPotential = ptt,
                            timestampMillis = normalizedDate,
                            source = HistorySource.ST3_IMPORT
                        )
                    )
                    list.sortBy { it.timestampMillis }
                    modified = true
                }
            }
        } else if (rawRows.isNotEmpty()) {
            // Even on startup non-explicit load, align any existing ST3/INITIAL entry's timestamp to archive play time
            for (row in rawRows) {
                val key = "${row.songId}#${row.songDifficulty}"
                val list = map[key] ?: continue
                val clearStatus = ClearStatus.fromCode(row.clearType, row.score)
                val normalizedDate = PttCalculator.normalizeDateMillis(row.date)
                val matchingExisting = list.lastOrNull {
                    (it.source == HistorySource.ST3_IMPORT || it.source == HistorySource.INITIAL) &&
                        it.score == row.score &&
                        it.clearType == clearStatus.ordinal
                }
                if (matchingExisting != null && matchingExisting.timestampMillis != normalizedDate) {
                    val idx = list.indexOf(matchingExisting)
                    if (idx >= 0) {
                        list[idx] = matchingExisting.copy(timestampMillis = normalizedDate)
                        list.sortBy { it.timestampMillis }
                        modified = true
                    }
                }
            }
        }

        // Seed baseline entries for any chart currently in the report that has no history yet
        for (scored in report.allScores) {
            val list = map[scored.chart.key]
            if (list.isNullOrEmpty()) {
                val normalizedDate = PttCalculator.normalizeDateMillis(scored.date)
                val ts = if (scored.isLocalOverride && normalizedDate <= 0L) importedAtMillis else normalizedDate
                val seeded = ScoreHistoryRecord(
                    id = UUID.randomUUID().toString(),
                    songId = scored.chart.songId,
                    ratingClass = scored.chart.ratingClass,
                    score = scored.score,
                    perfect = scored.perfect,
                    shinyPerfect = scored.shinyPerfect,
                    far = scored.far,
                    lost = scored.lost,
                    clearType = scored.clearStatus.ordinal,
                    playPotential = scored.playPotential,
                    timestampMillis = ts,
                    source = if (scored.isLocalOverride) HistorySource.LOCAL_EDIT else HistorySource.INITIAL
                )
                map[scored.chart.key] = mutableListOf(seeded)
                modified = true
            }
        }

        if (modified) {
            persistScoreMap(map)
        }
        return modified
    }

    @Synchronized
    fun recordChartScore(
        chart: ChartRecord,
        score: Int,
        clearStatus: ClearStatus,
        perfect: Int = 0,
        shinyPerfect: Int = 0,
        far: Int = 0,
        lost: Int = 0,
        source: HistorySource = HistorySource.LOCAL_EDIT,
        note: String = "",
        timestampMillis: Long = System.currentTimeMillis(),
        updateInPlaceIfSameScore: Boolean = true
    ): ScoreHistoryRecord {
        val map = ensureScoreMap()
        val list = map.getOrPut(chart.key) { mutableListOf() }
        val clampedScore = score.coerceIn(0, 10_050_000)
        val cleanPure = perfect.coerceAtLeast(0)
        val cleanShiny = shinyPerfect.coerceIn(0, cleanPure)
        val cleanFar = far.coerceAtLeast(0)
        val cleanLost = lost.coerceAtLeast(0)
        val ptt = PttCalculator.calculatePlayPotential(
            score = clampedScore,
            constant = chart.constant,
            isClear = clearStatus.isCleared
        )

        val last = list.lastOrNull()
        if (updateInPlaceIfSameScore &&
            last != null &&
            last.score == clampedScore &&
            last.clearType == clearStatus.ordinal
        ) {
            val updated = last.copy(
                perfect = if (cleanPure > 0) cleanPure else last.perfect,
                shinyPerfect = if (cleanPure > 0) cleanShiny else last.shinyPerfect,
                far = if (cleanPure > 0 || cleanFar > 0 || cleanLost > 0) cleanFar else last.far,
                lost = if (cleanPure > 0 || cleanFar > 0 || cleanLost > 0) cleanLost else last.lost,
                playPotential = ptt,
                note = note.trim().ifEmpty { last.note }
            )
            list[list.lastIndex] = updated
            persistScoreMap(map)
            return updated
        }

        val entry = ScoreHistoryRecord(
            id = UUID.randomUUID().toString(),
            songId = chart.songId,
            ratingClass = chart.ratingClass,
            score = clampedScore,
            perfect = cleanPure,
            shinyPerfect = cleanShiny,
            far = cleanFar,
            lost = cleanLost,
            clearType = clearStatus.ordinal,
            playPotential = ptt,
            timestampMillis = timestampMillis,
            source = source,
            note = note.trim()
        )
        list.add(entry)
        list.sortBy { it.timestampMillis }
        persistScoreMap(map)
        return entry
    }

    @Synchronized
    fun deleteChartScoreRecord(chartKey: String, recordId: String): Boolean {
        val map = ensureScoreMap()
        val list = map[chartKey] ?: return false
        val removed = list.removeAll { it.id == recordId }
        if (removed) {
            if (list.isEmpty()) map.remove(chartKey)
            persistScoreMap(map)
        }
        return removed
    }

    @Synchronized
    fun clearChartScoreHistory(chartKey: String) {
        val map = ensureScoreMap()
        if (map.remove(chartKey) != null) {
            persistScoreMap(map)
        }
    }

    @Synchronized
    fun clearAllScoreHistory() {
        scoreCache = LinkedHashMap()
        if (scoreFile.exists()) scoreFile.delete()
    }

    private fun ensurePttList(): MutableList<PttHistoryRecord> {
        pttCache?.let { return it }
        val loaded = if (pttFile.exists() && pttFile.length() > 0L) {
            runCatching {
                json.decodeFromString(pttListSerializer, pttFile.readText(Charsets.UTF_8))
                    .sortedBy { it.timestampMillis }
                    .toMutableList()
            }.getOrElse { mutableListOf() }
        } else {
            mutableListOf()
        }
        pttCache = loaded
        return loaded
    }

    private fun ensureScoreMap(): LinkedHashMap<String, MutableList<ScoreHistoryRecord>> {
        scoreCache?.let { return it }
        val loaded = if (scoreFile.exists() && scoreFile.length() > 0L) {
            runCatching {
                val decoded = json.decodeFromString(scoreMapSerializer, scoreFile.readText(Charsets.UTF_8))
                LinkedHashMap<String, MutableList<ScoreHistoryRecord>>(decoded.size).apply {
                    for ((key, value) in decoded) {
                        if (value.isNotEmpty()) {
                            this[key] = value.sortedBy { it.timestampMillis }.toMutableList()
                        }
                    }
                }
            }.getOrElse { LinkedHashMap() }
        } else {
            LinkedHashMap()
        }
        scoreCache = loaded
        return loaded
    }

    private fun persistScoreMap(map: Map<String, MutableList<ScoreHistoryRecord>>) {
        val cleaned = map.filterValues { it.isNotEmpty() }.mapValues { it.value.toList() }
        persistJson(scoreFile, scoreMapSerializer, cleaned)
    }

    private fun <T> persistJson(file: File, serializer: KSerializer<T>, data: T) {
        val isEmpty = when (data) {
            is Collection<*> -> data.isEmpty()
            is Map<*, *> -> data.isEmpty()
            else -> false
        }
        if (isEmpty) {
            if (file.exists()) file.delete()
            return
        }
        baseDir.mkdirs()
        val text = json.encodeToString(serializer, data)
        val tmp = File(baseDir, "${file.name}.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val PTT_HISTORY_FILE = "ptt_history.json"
        private const val SCORE_HISTORY_FILE = "score_history.json"
    }
}
