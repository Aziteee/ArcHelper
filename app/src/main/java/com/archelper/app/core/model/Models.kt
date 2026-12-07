package com.archelper.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ChartDatabase(
    val version: String = "",
    val updatedAt: String = "",
    val songs: List<SongEntry> = emptyList()
)

@Serializable
data class SongEntry(
    val id: String,
    val idx: Int = 0,
    val title: String,
    val titles: List<String> = emptyList(),
    val artist: String = "",
    val searchTitles: List<String> = emptyList(),
    val searchArtists: List<String> = emptyList(),
    val set: String = "",
    val charts: List<ChartDef> = emptyList()
)

@Serializable
data class ChartDef(
    val ratingClass: Int,
    val diff: String,
    val rating: Int = 0,
    val ratingPlus: Boolean = false,
    val constant: Double = 0.0,
    val notes: Int? = null,
    val titleOverride: String? = null,
    val titlesOverride: List<String> = emptyList(),
    val artistOverride: String? = null,
    val jacketOverride: Boolean = false
)

data class ChartRecord(
    val songId: String,
    val idx: Int,
    val displayTitle: String,
    val allTitles: List<String>,
    val searchTitles: List<String>,
    val displayArtist: String,
    val searchArtists: List<String>,
    val set: String,
    val ratingClass: Int,
    val diff: String,
    val rating: Int,
    val ratingPlus: Boolean,
    val constant: Double,
    val notes: Int?,
    val jacketOverride: Boolean = false
) {
    val key: String get() = "$songId#$ratingClass"
    val levelLabel: String get() = if (ratingPlus) "$rating+" else "$rating"
    val jacketFileName: String
        get() = if (jacketOverride) "${songId}_${ratingClass}.jpg" else "${songId}.jpg"
    val jacketUrl: String
        get() = "https://cdn.jsdelivr.net/gh/SmartRTE/SmartRTE.github.io@main/Processed_Illustration/$jacketFileName"
    val jacketFallbackUrl: String
        get() = "https://smartrte.github.io/Processed_Illustration/$jacketFileName"
}

data class RawScoreRow(
    val songId: String,
    val songDifficulty: Int,
    val score: Int,
    val perfectCount: Int,
    val shinyPerfectCount: Int,
    val nearCount: Int,
    val missCount: Int,
    val date: Long,
    val health: Int,
    val clearType: Int
)

enum class ClearStatus(val label: String, val shortLabel: String, val isCleared: Boolean) {
    TRACK_LOST("Track Lost", "TL", false),
    NORMAL_CLEAR("Normal Clear", "NC", true),
    FULL_RECALL("Full Recall", "FR", true),
    PURE_MEMORY("Pure Memory", "PM", true),
    EASY_CLEAR("Easy Clear", "EC", true),
    HARD_CLEAR("Hard Clear", "HC", true);

    companion object {
        fun fromCode(code: Int, score: Int = 0): ClearStatus = when (code) {
            0 -> TRACK_LOST
            1 -> NORMAL_CLEAR
            2 -> FULL_RECALL
            3 -> PURE_MEMORY
            4 -> EASY_CLEAR
            5 -> HARD_CLEAR
            else -> if (score >= 7_000_000) NORMAL_CLEAR else TRACK_LOST
        }
    }
}

data class ScoredChart(
    val chart: ChartRecord,
    val score: Int,
    val perfect: Int,
    val shinyPerfect: Int,
    val far: Int,
    val lost: Int,
    val clearStatus: ClearStatus,
    val grade: String,
    val playPotential: Double,
    val date: Long,
    val isLocalOverride: Boolean = false
)

@Serializable
data class LocalScoreRecord(
    val songId: String,
    val ratingClass: Int,
    val score: Int,
    val perfect: Int = 0,
    val shinyPerfect: Int = 0,
    val far: Int = 0,
    val lost: Int = 0,
    val clearType: Int,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val key: String get() = "$songId#$ratingClass"

    fun toRawScoreRow(): RawScoreRow = RawScoreRow(
        songId = songId,
        songDifficulty = ratingClass,
        score = score,
        perfectCount = perfect,
        shinyPerfectCount = shinyPerfect,
        nearCount = far,
        missCount = lost,
        date = updatedAtMillis,
        health = if (clearType == ClearStatus.TRACK_LOST.ordinal) -1 else 100,
        clearType = clearType
    )
}

data class B50Report(
    val overallPotential: Double,
    val formattedPotential: String,
    val b50Average: Double,
    val b10Average: Double,
    val b50Floor: Double,
    val b10Floor: Double,
    val b50Ceiling: Double = 0.0,
    val b50Spread: Double = 0.0,
    val best50: List<ScoredChart>,
    val overflow: List<ScoredChart>,
    val allScores: List<ScoredChart>,
    val totalCount: Int,
    val pmCount: Int,
    val frCount: Int,
    val exPlusCount: Int,
    val exCount: Int,
    val unmatchedCount: Int,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

data class ParsedOcrFields(
    val rawText: String,
    val score: Int? = null,
    val highScore: Int? = null,
    val scoreDelta: String? = null,
    val difficulty: String? = null,
    val level: Int? = null,
    val levelPlus: Boolean = false,
    val pure: Int? = null,
    val far: Int? = null,
    val lost: Int? = null,
    val totalNotes: Int? = null,
    val isClear: Boolean = true,
    val playerPotential: String? = null,
    val titleCandidates: List<String> = emptyList(),
    val artistCandidates: List<String> = emptyList(),
    val generalCandidates: List<String> = emptyList()
)

data class ChartMatchCandidate(
    val chart: ChartRecord,
    val rawScore: Double,
    val confidencePercent: Int,
    val reasons: List<String>
)

data class B50Impact(
    val oldOverallPotential: Double,
    val newOverallPotential: Double,
    val delta: Double,
    val newRank: Int?
)

data class OcrAnalysisResult(
    val imagePath: String,
    val parsed: ParsedOcrFields,
    val candidates: List<ChartMatchCandidate>,
    val selectedChart: ChartRecord?,
    val effectiveScore: Int,
    val effectiveIsClear: Boolean,
    val playPotential: Double?,
    val grade: String,
    val b50Impact: B50Impact?
)

enum class CompletionSortMode(val label: String) {
    SCORE_DESC("成绩优先"),
    SONG_ORDER("曲目序"),
    UNPLAYED_FIRST("未打优先")
}

data class CompletionEntry(
    val chart: ChartRecord,
    val scored: ScoredChart?
) {
    val hasRecord: Boolean get() = scored != null

    val isPm: Boolean
        get() = scored != null &&
            (scored.clearStatus == ClearStatus.PURE_MEMORY ||
                scored.score >= 10_000_000 ||
                scored.grade == "PM")

    val isTheoretical: Boolean
        get() = isPm && scored != null && scored.perfect > 0 && scored.shinyPerfect == scored.perfect

    val isFullRecall: Boolean
        get() = scored != null && scored.clearStatus == ClearStatus.FULL_RECALL

    val isCleared: Boolean
        get() = scored != null && scored.clearStatus.isCleared

    val effectiveGrade: String
        get() = when {
            scored == null -> "--"
            isPm -> "PM"
            else -> scored.grade
        }
}

data class CompletionStats(
    val totalCount: Int = 0,
    val playedCount: Int = 0,
    val clearedCount: Int = 0,
    val theoreticalCount: Int = 0,
    val pmCount: Int = 0,
    val frCount: Int = 0,
    val exPlusCount: Int = 0,
    val exCount: Int = 0,
    val aaCount: Int = 0,
    val aCount: Int = 0,
    val bCount: Int = 0,
    val cCount: Int = 0,
    val dCount: Int = 0,
    val unplayedCount: Int = 0
) {
    val completionRatio: Float
        get() = if (totalCount > 0) playedCount.toFloat() / totalCount else 0f

    val clearRatio: Float
        get() = if (totalCount > 0) clearedCount.toFloat() / totalCount else 0f

    val exPlusOrAboveCount: Int
        get() = pmCount + exPlusCount
}

data class ConstantSection(
    val constantTenths: Int,
    val constantLabel: String,
    val levelLabel: String,
    val stats: CompletionStats,
    val visibleEntries: List<CompletionEntry>
)

data class CompletionReport(
    val sections: List<ConstantSection>,
    val overallStats: CompletionStats,
    val rangeUpperTenths: Int,
    val rangeLowerTenths: Int,
    val availableConstantsTenths: List<Int>,
    val totalMatchingCharts: Int,
    val totalVisibleCharts: Int,
    val hasScores: Boolean,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
enum class HistorySource(val label: String) {
    INITIAL("初始存档"),
    ST3_IMPORT("ST3 导入"),
    LOCAL_EDIT("本地修改"),
    MANUAL("手动记录"),
    DB_UPDATE("定数更新")
}

@Serializable
data class PttHistoryRecord(
    val id: String,
    val timestampMillis: Long,
    val overallPotential: Double,
    val b50Average: Double,
    val b10Average: Double,
    val b50Floor: Double = 0.0,
    val b10Floor: Double = 0.0,
    val source: HistorySource = HistorySource.ST3_IMPORT,
    val note: String = ""
)

@Serializable
data class ScoreHistoryRecord(
    val id: String,
    val songId: String,
    val ratingClass: Int,
    val score: Int,
    val perfect: Int = 0,
    val shinyPerfect: Int = 0,
    val far: Int = 0,
    val lost: Int = 0,
    val clearType: Int,
    val playPotential: Double = 0.0,
    val timestampMillis: Long,
    val source: HistorySource = HistorySource.ST3_IMPORT,
    val note: String = ""
) {
    val chartKey: String get() = "$songId#$ratingClass"
}
