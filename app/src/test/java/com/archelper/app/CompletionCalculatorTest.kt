package com.archelper.app

import com.archelper.app.core.completion.CompletionCalculator
import com.archelper.app.core.data.ChartRepository
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.CompletionSortMode
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.ptt.PttCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager

class CompletionCalculatorTest {

    private fun sampleChart(
        songId: String,
        idx: Int,
        title: String,
        diff: String = "FTR",
        ratingClass: Int = 2,
        rating: Int = 10,
        ratingPlus: Boolean = false,
        constant: Double = 10.5
    ) = ChartRecord(
        songId = songId,
        idx = idx,
        displayTitle = title,
        allTitles = listOf(title),
        searchTitles = emptyList(),
        displayArtist = "Artist",
        searchArtists = emptyList(),
        set = "base",
        ratingClass = ratingClass,
        diff = diff,
        rating = rating,
        ratingPlus = ratingPlus,
        constant = constant,
        notes = 1000
    )

    @Test
    fun buildReport_excludesZeroConstantPlaceholdersAndGroupsDescending() {
        val charts = listOf(
            sampleChart("lasteternity", 283, "Last | Eternity", diff = "PST", ratingClass = 0, rating = 0, constant = 0.0),
            sampleChart("songA", 1, "Alpha", diff = "FTR", ratingClass = 2, rating = 10, constant = 10.5),
            sampleChart("songB", 2, "Beta", diff = "BYD", ratingClass = 3, rating = 11, constant = 11.3),
            sampleChart("songC", 3, "Gamma", diff = "FTR", ratingClass = 2, rating = 8, constant = 8.5)
        )
        val report = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = null,
            upperTenths = 120,
            lowerTenths = 90
        )

        assertEquals(2, report.sections.size)
        assertEquals("11.3", report.sections[0].constantLabel)
        assertEquals("10.5", report.sections[1].constantLabel)
        assertEquals(2, report.totalMatchingCharts)
        assertFalse(report.hasScores)
        assertEquals(0, report.overallStats.playedCount)
        assertEquals(2, report.overallStats.unplayedCount)
    }

    @Test
    fun buildReport_mergesScoresAndPreservesDenominatorWhenHidingUnplayed() {
        val charts = listOf(
            sampleChart("s1", 1, "Theory Song", constant = 10.8, ratingPlus = true),
            sampleChart("s2", 2, "FR EX+ Song", constant = 10.8, ratingPlus = true),
            sampleChart("s3", 3, "Unplayed Song", constant = 10.8, ratingPlus = true),
            sampleChart("s4", 4, "Unplayed 10.7", constant = 10.7, ratingPlus = true)
        )
        val rawRows = listOf(
            RawScoreRow("s1", 2, 10_001_000, 1000, 1000, 0, 0, 1000L, 100, ClearStatus.PURE_MEMORY.ordinal),
            RawScoreRow("s2", 2, 9_920_000, 990, 800, 10, 0, 1001L, 100, ClearStatus.FULL_RECALL.ordinal)
        )
        val b50 = PttCalculator.buildB50Report(rawRows) { sid, rc ->
            charts.firstOrNull { it.songId == sid && it.ratingClass == rc }
        }

        val fullReport = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = b50,
            upperTenths = 120,
            lowerTenths = 90,
            hideUnplayed = false
        )
        assertEquals(2, fullReport.sections.size)
        val sec108 = fullReport.sections[0]
        assertEquals(3, sec108.stats.totalCount)
        assertEquals(2, sec108.stats.playedCount)
        assertEquals(1, sec108.stats.pmCount)
        assertEquals(1, sec108.stats.theoreticalCount)
        assertEquals(1, sec108.stats.frCount)
        assertEquals(1, sec108.stats.exPlusCount)
        assertEquals(1, sec108.stats.unplayedCount)
        assertTrue(sec108.visibleEntries[0].isTheoretical)
        assertFalse(sec108.visibleEntries[2].hasRecord)

        // Hide unplayed keeps denominator totalCount = 3 in 10.8 and omits 10.7 which has 0 played
        val hiddenReport = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = b50,
            upperTenths = 120,
            lowerTenths = 90,
            hideUnplayed = true
        )
        assertEquals(1, hiddenReport.sections.size)
        assertEquals("10.8", hiddenReport.sections[0].constantLabel)
        assertEquals(2, hiddenReport.sections[0].visibleEntries.size)
        assertEquals(3, hiddenReport.sections[0].stats.totalCount)
        assertEquals(4, hiddenReport.overallStats.totalCount)
        assertEquals(2, hiddenReport.overallStats.playedCount)
    }

    @Test
    fun buildReport_respectsSortModesAndSearchAndDifficultyFilters() {
        val charts = listOf(
            sampleChart("a", 10, "A FirstIdx", diff = "FTR", ratingClass = 2, constant = 10.2),
            sampleChart("b", 5, "B LowIdx", diff = "BYD", ratingClass = 3, constant = 10.2),
            sampleChart("c", 20, "C HighScore", diff = "FTR", ratingClass = 2, constant = 10.2)
        )
        val rawRows = listOf(
            RawScoreRow("a", 2, 9_700_000, 900, 700, 10, 5, 1000L, 100, ClearStatus.NORMAL_CLEAR.ordinal),
            RawScoreRow("c", 2, 9_950_000, 980, 900, 5, 1, 1000L, 100, ClearStatus.HARD_CLEAR.ordinal)
        )
        val b50 = PttCalculator.buildB50Report(rawRows) { sid, rc ->
            charts.firstOrNull { it.songId == sid && it.ratingClass == rc }
        }

        val scoreDesc = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = b50,
            sortMode = CompletionSortMode.SCORE_DESC
        )
        assertEquals(listOf("c", "a", "b"), scoreDesc.sections.first().visibleEntries.map { it.chart.songId })

        val songOrder = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = b50,
            sortMode = CompletionSortMode.SONG_ORDER
        )
        assertEquals(listOf("b", "a", "c"), songOrder.sections.first().visibleEntries.map { it.chart.songId })

        val unplayedFirst = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = b50,
            sortMode = CompletionSortMode.UNPLAYED_FIRST
        )
        assertEquals(listOf("b", "a", "c"), unplayedFirst.sections.first().visibleEntries.map { it.chart.songId })

        val bydOnly = CompletionCalculator.buildReport(
            allCharts = charts,
            b50Report = b50,
            difficultyFilter = "BYD"
        )
        assertEquals(1, bydOnly.totalMatchingCharts)
        assertEquals("b", bydOnly.sections.first().visibleEntries.first().chart.songId)
    }

    @Test
    fun realCatalogAndSt3_buildsCompleteTableWithConsistentCounts() {
        val chartsFile = File("app/src/main/assets/arc_charts.json").takeIf { it.exists() }
            ?: File("../app/src/main/assets/arc_charts.json").takeIf { it.exists() }
            ?: error("Cannot locate arc_charts.json")
        val repo = ChartRepository(null)
        repo.loadFromJsonString(chartsFile.readText(Charsets.UTF_8))

        val st3File = File("st3").takeIf { it.exists() } ?: File("../st3").takeIf { it.exists() }
        assumeTrue("Local st3 sample not present; skipping fixture test", st3File != null)
        val resolvedSt3 = st3File ?: return

        val rows = ArrayList<RawScoreRow>()
        DriverManager.getConnection("jdbc:sqlite:${resolvedSt3.absolutePath}").use { conn ->
            conn.createStatement().use { stmt ->
                val rs = stmt.executeQuery(
                    """
                    SELECT s.songId, s.songDifficulty, s.score, s.perfectCount, s.shinyPerfectCount,
                           s.nearCount, s.missCount, s.date, s.health,
                           COALESCE(c.clearType, CASE WHEN s.score >= 7000000 THEN 1 ELSE 0 END) AS clearType
                    FROM scores s
                    LEFT JOIN cleartypes c ON s.songId = c.songId AND s.songDifficulty = c.songDifficulty
                    """.trimIndent()
                )
                while (rs.next()) {
                    rows.add(
                        RawScoreRow(
                            songId = rs.getString(1),
                            songDifficulty = rs.getInt(2),
                            score = rs.getInt(3),
                            perfectCount = rs.getInt(4),
                            shinyPerfectCount = rs.getInt(5),
                            nearCount = rs.getInt(6),
                            missCount = rs.getInt(7),
                            date = rs.getLong(8),
                            health = rs.getInt(9),
                            clearType = rs.getInt(10)
                        )
                    )
                }
            }
        }

        val b50 = PttCalculator.buildB50Report(rows) { sid, rc -> repo.findChart(sid, rc) }
        val completion = CompletionCalculator.buildReport(
            allCharts = repo.allCharts(),
            b50Report = b50,
            upperTenths = 120,
            lowerTenths = 90
        )

        assertTrue(completion.sections.isNotEmpty())
        assertEquals("12.0", completion.sections.first().constantLabel)
        assertEquals("9.0", completion.sections.last().constantLabel)
        assertEquals(completion.totalMatchingCharts, completion.overallStats.totalCount)
        assertTrue(completion.overallStats.playedCount > 0)
        // Verify invariant across every section: sum of mutually exclusive grade buckets == playedCount
        for (sec in completion.sections) {
            val s = sec.stats
            val bucketSum = s.pmCount + s.exPlusCount + s.exCount + s.aaCount + s.aCount + s.bCount + s.cCount + s.dCount
            assertEquals("Grade bucket sum mismatch in ${sec.constantLabel}", s.playedCount, bucketSum)
            assertEquals(s.totalCount, s.playedCount + s.unplayedCount)
        }
    }
}
