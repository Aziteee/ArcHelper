package com.archelper.app

import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.LocalScoreRecord
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.ptt.PttCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PttCalculatorTest {

    @Test
    fun playPotential_pm_exPlus_ex_aa_trackLost() {
        // PM (10,000,000+) on CC 10.6 + Track Complete (+0.2) => 10.6 + 2.0 + 0.2 = 12.8
        assertEquals(12.8, PttCalculator.calculatePlayPotential(10_000_500, 10.6, isClear = true), 1e-6)

        // EX+ (9,900,000) on CC 10.0 + Clear => 10.0 + 1.5 + 0.2 = 11.7
        assertEquals(11.7, PttCalculator.calculatePlayPotential(9_900_000, 10.0, isClear = true), 1e-6)

        // EX (9,837,577) on Seclusion FTR CC 10.6 + Clear => 10.6 + 1.0 + 37577/200000 + 0.2 = 11.987885
        assertEquals(11.987885, PttCalculator.calculatePlayPotential(9_837_577, 10.6, isClear = true), 1e-6)

        // AA (9,500,000) on CC 9.0 + Clear => 9.0 + 0.0 + 0.2 = 9.2
        assertEquals(9.2, PttCalculator.calculatePlayPotential(9_500_000, 9.0, isClear = true), 1e-6)

        // Track Lost (clear = false) at 9,800,000 on CC 10.0 => 10.0 + 1.0 + 0.0 = 11.0
        assertEquals(11.0, PttCalculator.calculatePlayPotential(9_800_000, 10.0, isClear = false), 1e-6)

        // Very low score clamps base at 0.0
        assertEquals(0.0, PttCalculator.calculatePlayPotential(5_000_000, 8.0, isClear = false), 1e-6)
    }

    @Test
    fun floorTruncate_handlesFloatingPointEpsilon() {
        // 9.7 + 2.0 + 0.2 in IEEE-754 can be 11.899999999999999
        val ptt = PttCalculator.calculatePlayPotential(10_000_000, 9.7, isClear = true)
        assertEquals("11.900", PttCalculator.floorTruncate(ptt, 3))
        assertEquals("12.312", PttCalculator.floorTruncate(12.312975, 3))
    }

    @Test
    fun gradeAndScoreFormatting() {
        assertEquals("PM", PttCalculator.gradeForScore(10_000_123, 0, 0))
        assertEquals("EX+", PttCalculator.gradeForScore(9_900_000, 0, 0, perfect = 0))
        assertEquals("EX+", PttCalculator.gradeForScore(9_900_000, 5, 0))
        assertEquals("EX", PttCalculator.gradeForScore(9_837_577, 17, 10))
        assertEquals("AA", PttCalculator.gradeForScore(9_600_000))
        assertEquals("09'837'577", PttCalculator.formatScore(9_837_577))
        assertEquals("10'000'543", PttCalculator.formatScore(10_000_543))
        assertEquals("12.5116", PttCalculator.floorTruncate(12.51162, 4))
    }

    @Test
    fun formatRelativeTime_formatsSecondsMillisAndArcaeaBuckets() {
        val now = 1_800_000_000_000L
        assertEquals("", PttCalculator.formatRelativeTime(0L, now))
        assertEquals("", PttCalculator.formatRelativeTime(1L, now))
        assertEquals("45s", PttCalculator.formatRelativeTime(1_800_000_000L - 45L, now))
        assertEquals("12m", PttCalculator.formatRelativeTime(1_800_000_000L - 12L * 60L, now))
        assertEquals("5h", PttCalculator.formatRelativeTime(1_800_000_000L - 5L * 3600L, now))
        assertEquals("5d", PttCalculator.formatRelativeTime(1_800_000_000L - 5L * 86_400L, now))
        assertEquals("65d", PttCalculator.formatRelativeTime(now - 65L * 86_400_000L, now))
        assertEquals("400d", PttCalculator.formatRelativeTime(1_800_000_000L - 400L * 86_400L, now))
        assertEquals("598d", PttCalculator.formatRelativeTime(1744792L, 1_796_536_474_000L))
        assertEquals("619d", PttCalculator.formatRelativeTime(1743L, 1_796_536_474_000L))
    }

    @Test
    fun mergeWithLocalOverrides_keepsHigherLocalAndOverwritesWhenSt3Exceeds() {
        val chartA = ChartRecord(
            songId = "songA", idx = 1, displayTitle = "Song A",
            allTitles = listOf("Song A"), searchTitles = emptyList(),
            displayArtist = "Artist", searchArtists = emptyList(),
            set = "base", ratingClass = 2, diff = "FTR",
            rating = 10, ratingPlus = false, constant = 10.5, notes = 1000
        )
        val chartB = chartA.copy(songId = "songB", idx = 2, displayTitle = "Song B", allTitles = listOf("Song B"))
        val chartC = chartA.copy(songId = "songC", idx = 3, displayTitle = "Song C", allTitles = listOf("Song C"))
        val charts = listOf(chartA, chartB, chartC).associateBy { it.key }

        val localRecords = listOf(
            // A: local 9.95M > ST3 9.85M -> keep local
            LocalScoreRecord("songA", 2, score = 9_950_000, clearType = ClearStatus.HARD_CLEAR.ordinal, updatedAtMillis = 5000L),
            // B: local 9.80M < ST3 9.96M -> ST3 overwrites local
            LocalScoreRecord("songB", 2, score = 9_800_000, clearType = ClearStatus.NORMAL_CLEAR.ordinal, updatedAtMillis = 5000L),
            // C: not present in ST3 -> keep local
            LocalScoreRecord("songC", 2, score = 9_900_000, clearType = ClearStatus.FULL_RECALL.ordinal, updatedAtMillis = 5000L)
        )

        val st3Rows = listOf(
            RawScoreRow("songA", 2, 9_850_000, 900, 800, 10, 5, 1000L, 100, ClearStatus.NORMAL_CLEAR.ordinal),
            RawScoreRow("songB", 2, 9_960_000, 985, 920, 4, 1, 2000L, 100, ClearStatus.HARD_CLEAR.ordinal)
        )

        val merged = PttCalculator.mergeWithLocalOverrides(st3Rows, localRecords)
        assertTrue(merged.hasLocalUpdates)
        assertEquals(setOf("songA#2", "songC#2"), merged.overriddenKeys)

        val updatedB = merged.updatedLocalRecords.first { it.songId == "songB" }
        assertEquals(9_960_000, updatedB.score)
        assertEquals(985, updatedB.perfect)
        assertEquals(ClearStatus.HARD_CLEAR.ordinal, updatedB.clearType)

        val report = PttCalculator.buildReportFromMerged(merged) { sid, rc -> charts["$sid#$rc"] }
        val scoredA = report.allScores.first { it.chart.songId == "songA" }
        val scoredB = report.allScores.first { it.chart.songId == "songB" }
        val scoredC = report.allScores.first { it.chart.songId == "songC" }

        assertEquals(9_950_000, scoredA.score)
        assertTrue(scoredA.isLocalOverride)
        assertEquals(9_960_000, scoredB.score)
        assertFalse(scoredB.isLocalOverride)
        assertEquals(9_900_000, scoredC.score)
        assertTrue(scoredC.isLocalOverride)

        // If a later older ST3 has songB = 9.70M (< overwritten 9.96M), 9.96M is preserved!
        val olderSt3 = listOf(
            RawScoreRow("songB", 2, 9_700_000, 850, 700, 20, 10, 1500L, 100, ClearStatus.NORMAL_CLEAR.ordinal)
        )
        val mergedAfterOlder = PttCalculator.mergeWithLocalOverrides(olderSt3, merged.updatedLocalRecords)
        val reportAfterOlder = PttCalculator.buildReportFromMerged(mergedAfterOlder) { sid, rc -> charts["$sid#$rc"] }
        val preservedB = reportAfterOlder.allScores.first { it.chart.songId == "songB" }
        assertEquals(9_960_000, preservedB.score)
        assertTrue(preservedB.isLocalOverride)
    }
}
