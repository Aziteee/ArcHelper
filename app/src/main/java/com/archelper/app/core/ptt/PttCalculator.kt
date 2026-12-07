package com.archelper.app.core.ptt

import com.archelper.app.core.model.B50Impact
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.LocalScoreRecord
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.model.ScoredChart
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round

object PttCalculator {

    /**
     * Arcaea v7.x Play Potential formula:
     *   scoreFactor:
     *     score >= 10,000,000 -> 2.0
     *     score >=  9,800,000 -> 1.0 + (score - 9,800,000) / 200,000.0
     *     score <   9,800,000 -> (score - 9,500,000) / 300,000.0
     *   base = max(0.0, constant + scoreFactor)
     *   playPotential = base + (0.2 if Track Complete else 0.0)
     */
    fun calculatePlayPotential(score: Int, constant: Double, isClear: Boolean): Double {
        if (constant <= 0.0 || score <= 0) return 0.0
        val scoreFactor = when {
            score >= 10_000_000 -> 2.0
            score >= 9_800_000 -> 1.0 + (score - 9_800_000) / 200_000.0
            else -> (score - 9_500_000) / 300_000.0
        }
        val base = max(0.0, constant + scoreFactor)
        val total = base + if (isClear) 0.2 else 0.0
        return round(total * 1e9) / 1e9
    }

    fun gradeForScore(score: Int, far: Int = -1, lost: Int = -1, perfect: Int = -1): String {
        if (score >= 10_000_000 || (far == 0 && lost == 0 && perfect != 0 && score >= 9_900_000)) return "PM"
        return when {
            score >= 9_900_000 -> "EX+"
            score >= 9_800_000 -> "EX"
            score >= 9_500_000 -> "AA"
            score >= 9_200_000 -> "A"
            score >= 8_900_000 -> "B"
            score >= 8_600_000 -> "C"
            else -> "D"
        }
    }

    fun floorTruncate(value: Double, decimals: Int = 3): String {
        var multiplier = 1.0
        repeat(decimals) { multiplier *= 10.0 }
        val eps = abs(value) * multiplier * 1e-12 + 1e-9
        val truncated = floor(value * multiplier + eps) / multiplier
        return String.format(Locale.US, "%.${decimals}f", truncated)
    }

    fun formatScore(score: Int): String {
        val padded = score.coerceAtLeast(0).toString().padStart(8, '0')
        return if (padded.length > 6) {
            val prefix = padded.substring(0, padded.length - 6)
            val mid = padded.substring(padded.length - 6, padded.length - 3)
            val tail = padded.substring(padded.length - 3)
            "$prefix'$mid'$tail"
        } else {
            padded
        }
    }

    fun normalizeDateMillis(rawDate: Long): Long {
        if (rawDate < 1_000L) return 0L
        return when {
            rawDate >= 100_000_000_000L -> rawDate
            rawDate >= 100_000_000L -> rawDate * 1_000L
            rawDate >= 100_000L -> rawDate * 1_000_000L
            else -> rawDate * 1_000_000_000L
        }
    }

    fun formatRelativeTime(rawDate: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val dateMillis = normalizeDateMillis(rawDate)
        if (dateMillis <= 0L) return ""
        val diffSeconds = ((nowMillis - dateMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 60L -> "${diffSeconds}s"
            diffSeconds < 3600L -> "${diffSeconds / 60L}m"
            diffSeconds < 86_400L -> "${diffSeconds / 3600L}h"
            else -> "${diffSeconds / 86_400L}d"
        }
    }

    data class MergedScoresResult(
        val rows: List<RawScoreRow>,
        val overriddenKeys: Set<String>,
        val updatedLocalRecords: List<LocalScoreRecord>,
        val hasLocalUpdates: Boolean
    )

    fun mergeWithLocalOverrides(
        rawRows: List<RawScoreRow>,
        localRecords: List<LocalScoreRecord>
    ): MergedScoresResult {
        // Deduplicate ST3 rows by (songId, songDifficulty) keeping best score & best clear status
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

        if (localRecords.isEmpty()) {
            return MergedScoresResult(
                rows = deduped.values.toList(),
                overriddenKeys = emptySet(),
                updatedLocalRecords = emptyList(),
                hasLocalUpdates = false
            )
        }

        val merged = LinkedHashMap<String, RawScoreRow>(deduped)
        val overriddenKeys = HashSet<String>(localRecords.size)
        val updatedLocals = ArrayList<LocalScoreRecord>(localRecords.size)
        var hasUpdates = false

        for (local in localRecords) {
            val key = local.key
            val st3Row = deduped[key]
            when {
                st3Row == null -> {
                    merged[key] = local.toRawScoreRow()
                    overriddenKeys.add(key)
                    updatedLocals.add(local)
                }
                st3Row.score < local.score -> {
                    merged[key] = local.toRawScoreRow()
                    overriddenKeys.add(key)
                    updatedLocals.add(local)
                }
                st3Row.score > local.score -> {
                    // ST3 has a strictly higher score: ST3 wins and overwrites the recorded local value
                    merged[key] = st3Row
                    updatedLocals.add(
                        LocalScoreRecord(
                            songId = st3Row.songId,
                            ratingClass = st3Row.songDifficulty,
                            score = st3Row.score,
                            perfect = st3Row.perfectCount,
                            shinyPerfect = st3Row.shinyPerfectCount,
                            far = st3Row.nearCount,
                            lost = st3Row.missCount,
                            clearType = st3Row.clearType,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                    hasUpdates = true
                }
                else -> {
                    // Equal score: if local had no P/F/L details and ST3 does, enrich from ST3; otherwise keep local
                    if (local.perfect == 0 && st3Row.perfectCount > 0) {
                        val combinedClear = maxOf(st3Row.clearType, local.clearType)
                        merged[key] = st3Row.copy(clearType = combinedClear)
                        updatedLocals.add(
                            LocalScoreRecord(
                                songId = st3Row.songId,
                                ratingClass = st3Row.songDifficulty,
                                score = st3Row.score,
                                perfect = st3Row.perfectCount,
                                shinyPerfect = st3Row.shinyPerfectCount,
                                far = st3Row.nearCount,
                                lost = st3Row.missCount,
                                clearType = combinedClear,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        )
                        hasUpdates = true
                    } else {
                        merged[key] = local.toRawScoreRow()
                        overriddenKeys.add(key)
                        updatedLocals.add(local)
                    }
                }
            }
        }

        return MergedScoresResult(
            rows = merged.values.toList(),
            overriddenKeys = overriddenKeys,
            updatedLocalRecords = updatedLocals,
            hasLocalUpdates = hasUpdates
        )
    }

    fun buildB50Report(
        rawRows: List<RawScoreRow>,
        localRecords: List<LocalScoreRecord> = emptyList(),
        chartLookup: (songId: String, ratingClass: Int) -> ChartRecord?
    ): B50Report {
        val merged = mergeWithLocalOverrides(rawRows, localRecords)
        return buildReportFromMerged(merged, chartLookup)
    }

    fun buildReportFromMerged(
        merged: MergedScoresResult,
        chartLookup: (songId: String, ratingClass: Int) -> ChartRecord?
    ): B50Report {
        var unmatched = 0
        val scored = ArrayList<ScoredChart>(merged.rows.size)
        for (row in merged.rows) {
            val chart = chartLookup(row.songId, row.songDifficulty)
            if (chart == null) {
                unmatched++
                continue
            }
            val clearStatus = ClearStatus.fromCode(row.clearType, row.score)
            val ptt = calculatePlayPotential(row.score, chart.constant, clearStatus.isCleared)
            val grade = gradeForScore(row.score, row.nearCount, row.missCount, row.perfectCount)
            scored.add(
                ScoredChart(
                    chart = chart,
                    score = row.score,
                    perfect = row.perfectCount,
                    shinyPerfect = row.shinyPerfectCount,
                    far = row.nearCount,
                    lost = row.missCount,
                    clearStatus = clearStatus,
                    grade = grade,
                    playPotential = ptt,
                    date = row.date,
                    isLocalOverride = chart.key in merged.overriddenKeys
                )
            )
        }

        val sorted = scored.sortedWith(
            compareByDescending<ScoredChart> { it.playPotential }
                .thenByDescending { it.score }
                .thenByDescending { it.chart.constant }
        )

        val best50 = sorted.take(50)
        val overflow = if (sorted.size > 50) sorted.subList(50, minOf(sorted.size, 60)) else emptyList()
        val best10 = sorted.take(10)

        val b50Sum = best50.sumOf { it.playPotential }
        val b10Sum = best10.sumOf { it.playPotential }

        val overall = (b50Sum + b10Sum) / 60.0
        val b50Avg = if (best50.isNotEmpty()) b50Sum / 50.0 else 0.0
        val b10Avg = if (best10.isNotEmpty()) b10Sum / 10.0 else 0.0
        val b50Floor = best50.lastOrNull()?.playPotential ?: 0.0
        val b10Floor = best10.lastOrNull()?.playPotential ?: 0.0
        val b50Ceiling = best50.firstOrNull()?.playPotential ?: 0.0
        val b50Spread = if (best50.isNotEmpty()) (b50Ceiling - b50Floor).coerceAtLeast(0.0) else 0.0

        return B50Report(
            overallPotential = overall,
            formattedPotential = floorTruncate(overall, 3),
            b50Average = b50Avg,
            b10Average = b10Avg,
            b50Floor = b50Floor,
            b10Floor = b10Floor,
            b50Ceiling = b50Ceiling,
            b50Spread = b50Spread,
            best50 = best50,
            overflow = overflow,
            allScores = sorted,
            totalCount = sorted.size,
            pmCount = sorted.count { it.clearStatus == ClearStatus.PURE_MEMORY || it.score >= 10_000_000 },
            frCount = sorted.count { it.clearStatus == ClearStatus.FULL_RECALL },
            exPlusCount = sorted.count { it.score in 9_900_000..9_999_999 },
            exCount = sorted.count { it.score in 9_800_000..9_899_999 },
            unmatchedCount = unmatched
        )
    }

    fun simulateB50Impact(
        currentReport: B50Report?,
        chart: ChartRecord,
        newPlayPotential: Double,
        newScore: Int
    ): B50Impact? {
        if (currentReport == null) return null
        val updated = currentReport.allScores.toMutableList()
        val existingIdx = updated.indexOfFirst { it.chart.key == chart.key }
        val newEntry = ScoredChart(
            chart = chart,
            score = newScore,
            perfect = 0,
            shinyPerfect = 0,
            far = 0,
            lost = 0,
            clearStatus = if (newScore >= 7_000_000) ClearStatus.NORMAL_CLEAR else ClearStatus.TRACK_LOST,
            grade = gradeForScore(newScore),
            playPotential = newPlayPotential,
            date = System.currentTimeMillis()
        )
        if (existingIdx >= 0) {
            if (newPlayPotential <= updated[existingIdx].playPotential) {
                return B50Impact(
                    oldOverallPotential = currentReport.overallPotential,
                    newOverallPotential = currentReport.overallPotential,
                    delta = 0.0,
                    newRank = existingIdx + 1
                )
            }
            updated[existingIdx] = newEntry
        } else {
            updated.add(newEntry)
        }
        val resorted = updated.sortedWith(
            compareByDescending<ScoredChart> { it.playPotential }
                .thenByDescending { it.score }
        )
        val b50Sum = resorted.take(50).sumOf { it.playPotential }
        val b10Sum = resorted.take(10).sumOf { it.playPotential }
        val newOverall = (b50Sum + b10Sum) / 60.0
        val rank = resorted.indexOfFirst { it.chart.key == chart.key }.let { if (it >= 0) it + 1 else null }
        return B50Impact(
            oldOverallPotential = currentReport.overallPotential,
            newOverallPotential = newOverall,
            delta = newOverall - currentReport.overallPotential,
            newRank = rank
        )
    }
}
