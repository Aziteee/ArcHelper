package com.archelper.app.core.completion

import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.CompletionEntry
import com.archelper.app.core.model.CompletionReport
import com.archelper.app.core.model.CompletionSortMode
import com.archelper.app.core.model.CompletionStats
import com.archelper.app.core.model.ConstantSection
import com.archelper.app.core.model.ScoredChart
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Builds constant-grouped completion tables from the full chart catalog and parsed ST3 scores.
 */
object CompletionCalculator {

    const val DEFAULT_UPPER_TENTHS = 120
    const val DEFAULT_LOWER_TENTHS = 90

    fun constantToTenths(constant: Double): Int = (constant * 10.0).roundToInt()

    fun formatConstantTenths(tenths: Int): String =
        String.format(Locale.US, "%.1f", tenths / 10.0)

    fun buildReport(
        allCharts: List<ChartRecord>,
        b50Report: B50Report?,
        upperTenths: Int = DEFAULT_UPPER_TENTHS,
        lowerTenths: Int = DEFAULT_LOWER_TENTHS,
        hideUnplayed: Boolean = false,
        difficultyFilter: String? = null,
        searchQuery: String = "",
        sortMode: CompletionSortMode = CompletionSortMode.SCORE_DESC
    ): CompletionReport {
        val validCharts = allCharts.filter { it.constant > 0.0 }
        val availableConstants = validCharts
            .map { constantToTenths(it.constant) }
            .distinct()
            .sortedDescending()

        val effectiveUpper = maxOf(upperTenths, lowerTenths)
        val effectiveLower = minOf(upperTenths, lowerTenths)
        val normalizedDiff = difficultyFilter?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val normalizedQuery = searchQuery.trim().lowercase(Locale.US)

        val scoreByKey: Map<String, ScoredChart> =
            b50Report?.allScores?.associateBy { it.chart.key }.orEmpty()

        val matchedEntries = ArrayList<Pair<Int, CompletionEntry>>(validCharts.size)
        for (chart in validCharts) {
            val tenths = constantToTenths(chart.constant)
            if (tenths !in effectiveLower..effectiveUpper) continue
            if (normalizedDiff != null && !chart.diff.equals(normalizedDiff, ignoreCase = true)) continue
            if (normalizedQuery.isNotEmpty() && !matchesSearchQuery(chart, normalizedQuery)) continue
            matchedEntries.add(tenths to CompletionEntry(chart = chart, scored = scoreByKey[chart.key]))
        }

        val grouped = matchedEntries
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })
            .toSortedMap(compareByDescending { it })

        val sections = ArrayList<ConstantSection>(grouped.size)
        val allRangeEntries = ArrayList<CompletionEntry>(matchedEntries.size)

        for ((tenths, tierEntries) in grouped) {
            allRangeEntries.addAll(tierEntries)
            val tierStats = computeStats(tierEntries)
            val filteredEntries = if (hideUnplayed) {
                tierEntries.filter { it.hasRecord }
            } else {
                tierEntries
            }
            if (filteredEntries.isEmpty()) continue

            val sortedEntries = sortEntries(filteredEntries, sortMode)
            val dominantLevel = dominantLevelLabel(tierEntries, tenths)
            sections.add(
                ConstantSection(
                    constantTenths = tenths,
                    constantLabel = formatConstantTenths(tenths),
                    levelLabel = dominantLevel,
                    stats = tierStats,
                    visibleEntries = sortedEntries
                )
            )
        }

        val overallStats = computeStats(allRangeEntries)
        return CompletionReport(
            sections = sections,
            overallStats = overallStats,
            rangeUpperTenths = effectiveUpper,
            rangeLowerTenths = effectiveLower,
            availableConstantsTenths = availableConstants,
            totalMatchingCharts = allRangeEntries.size,
            totalVisibleCharts = sections.sumOf { it.visibleEntries.size },
            hasScores = b50Report != null
        )
    }

    fun computeStats(entries: List<CompletionEntry>): CompletionStats {
        var played = 0
        var cleared = 0
        var theoretical = 0
        var pm = 0
        var fr = 0
        var exPlus = 0
        var ex = 0
        var aa = 0
        var a = 0
        var b = 0
        var c = 0
        var d = 0

        for (entry in entries) {
            val scored = entry.scored ?: continue
            played++
            if (entry.isCleared) cleared++
            if (entry.isTheoretical) theoretical++
            if (entry.isFullRecall) fr++

            if (entry.isPm) {
                pm++
            } else {
                when {
                    scored.score >= 9_900_000 -> exPlus++
                    scored.score >= 9_800_000 -> ex++
                    scored.score >= 9_500_000 -> aa++
                    scored.score >= 9_200_000 -> a++
                    scored.score >= 8_900_000 -> b++
                    scored.score >= 8_600_000 -> c++
                    else -> d++
                }
            }
        }

        return CompletionStats(
            totalCount = entries.size,
            playedCount = played,
            clearedCount = cleared,
            theoreticalCount = theoretical,
            pmCount = pm,
            frCount = fr,
            exPlusCount = exPlus,
            exCount = ex,
            aaCount = aa,
            aCount = a,
            bCount = b,
            cCount = c,
            dCount = d,
            unplayedCount = entries.size - played
        )
    }

    private fun sortEntries(
        entries: List<CompletionEntry>,
        sortMode: CompletionSortMode
    ): List<CompletionEntry> = when (sortMode) {
        CompletionSortMode.SCORE_DESC -> entries.sortedWith(
            compareByDescending<CompletionEntry> { it.hasRecord }
                .thenByDescending { it.scored?.playPotential ?: -1.0 }
                .thenByDescending { it.scored?.score ?: -1 }
                .thenBy { it.chart.idx }
                .thenByDescending { it.chart.ratingClass }
        )
        CompletionSortMode.SONG_ORDER -> entries.sortedWith(
            compareBy<CompletionEntry> { it.chart.idx }
                .thenByDescending { it.chart.ratingClass }
        )
        CompletionSortMode.UNPLAYED_FIRST -> entries.sortedWith(
            compareBy<CompletionEntry> { it.hasRecord }
                .thenBy { it.scored?.score ?: -1 }
                .thenBy { it.chart.idx }
                .thenByDescending { it.chart.ratingClass }
        )
    }

    private fun dominantLevelLabel(entries: List<CompletionEntry>, fallbackTenths: Int): String {
        val counts = entries.groupingBy { it.chart.levelLabel }.eachCount()
        val top = counts.maxByOrNull { it.value }?.key
        if (!top.isNullOrBlank()) return top
        val major = fallbackTenths / 10
        val minor = fallbackTenths % 10
        return if (minor >= 7 && major in 7..11) "${major}+" else "$major"
    }

    private fun matchesSearchQuery(chart: ChartRecord, queryLower: String): Boolean {
        return chart.displayTitle.lowercase(Locale.US).contains(queryLower) ||
            chart.allTitles.any { it.lowercase(Locale.US).contains(queryLower) } ||
            chart.searchTitles.any { it.lowercase(Locale.US).contains(queryLower) } ||
            chart.displayArtist.lowercase(Locale.US).contains(queryLower) ||
            chart.searchArtists.any { it.lowercase(Locale.US).contains(queryLower) } ||
            chart.songId.lowercase(Locale.US).contains(queryLower) ||
            chart.diff.lowercase(Locale.US) == queryLower
    }
}
