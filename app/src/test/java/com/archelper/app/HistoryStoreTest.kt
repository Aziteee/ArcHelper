package com.archelper.app

import com.archelper.app.core.data.HistoryStore
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.HistorySource
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.ptt.PttCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleChart(id: String = "grievouslady", constant: Double = 11.2): ChartRecord =
        ChartRecord(
            songId = id,
            idx = 1,
            displayTitle = "Grievous Lady",
            allTitles = listOf("Grievous Lady"),
            searchTitles = emptyList(),
            displayArtist = "Team Grimoire vs Laur",
            searchArtists = emptyList(),
            set = "vs",
            ratingClass = 2,
            diff = "FTR",
            rating = 11,
            ratingPlus = false,
            constant = constant,
            notes = 1450
        )

    @Test
    fun pttHistory_recordsChanges_skipsDuplicates_andPersists() {
        val dir = tempFolder.newFolder("hist1")
        val store = HistoryStore(dir)
        val chart = sampleChart()
        val charts = mapOf(chart.key to chart)

        val report1 = PttCalculator.buildB50Report(
            rawRows = listOf(
                RawScoreRow(
                    songId = chart.songId,
                    songDifficulty = 2,
                    score = 9_800_000,
                    perfectCount = 1400,
                    shinyPerfectCount = 1200,
                    nearCount = 40,
                    missCount = 10,
                    date = 1_740_000L,
                    health = 100,
                    clearType = ClearStatus.NORMAL_CLEAR.ordinal
                )
            )
        ) { sid, rc -> charts["$sid#$rc"] }

        val first = store.recordPttSnapshot(report1, HistorySource.ST3_IMPORT, note = "First", timestampMillis = 1000L)
        assertNotNull(first)

        // Identical report without force should be skipped
        val dup = store.recordPttSnapshot(report1, HistorySource.ST3_IMPORT, note = "Dup", timestampMillis = 2000L)
        assertNull(dup)
        assertEquals(1, store.pttHistoryCount())

        // Improved score changes overall PTT -> recorded
        val report2 = PttCalculator.buildB50Report(
            rawRows = listOf(
                RawScoreRow(
                    songId = chart.songId,
                    songDifficulty = 2,
                    score = 9_920_000,
                    perfectCount = 1440,
                    shinyPerfectCount = 1350,
                    nearCount = 10,
                    missCount = 0,
                    date = 1_740_100L,
                    health = 100,
                    clearType = ClearStatus.HARD_CLEAR.ordinal
                )
            )
        ) { sid, rc -> charts["$sid#$rc"] }

        val second = store.recordPttSnapshot(report2, HistorySource.ST3_IMPORT, note = "Second", timestampMillis = 3000L)
        assertNotNull(second)

        // Reload from disk in a new HistoryStore instance
        val reloaded = HistoryStore(dir)
        val list = reloaded.getPttHistory()
        assertEquals(2, list.size)
        assertEquals(report1.overallPotential, list[0].overallPotential, 1e-6)
        assertEquals(report2.overallPotential, list[1].overallPotential, 1e-6)

        assertTrue(reloaded.deletePttRecord(list[0].id))
        assertEquals(1, HistoryStore(dir).pttHistoryCount())
    }

    @Test
    fun scoreHistory_syncsSt3Improvements_andManualEntries() {
        val dir = tempFolder.newFolder("hist2")
        val store = HistoryStore(dir)
        val chart = sampleChart()
        val charts = mapOf(chart.key to chart)

        val row1 = RawScoreRow(
            songId = chart.songId,
            songDifficulty = 2,
            score = 9_750_000,
            perfectCount = 1380,
            shinyPerfectCount = 1100,
            nearCount = 50,
            missCount = 20,
            date = 1_740_000L, // normalizes to 1_740_000_000_000L
            health = 100,
            clearType = ClearStatus.NORMAL_CLEAR.ordinal
        )
        val report1 = PttCalculator.buildB50Report(listOf(row1)) { sid, rc -> charts["$sid#$rc"] }

        // Startup non-explicit load seeds baseline
        assertTrue(
            store.syncFromSt3AndReport(
                rawRows = listOf(row1),
                report = report1,
                isExplicitImport = false,
                importedAtMillis = 1_750_000_000_000L
            ) { sid, rc -> charts["$sid#$rc"] }
        )
        assertEquals(1, store.getChartHistory(chart.key).size)
        assertEquals(1_740_000_000_000L, store.getChartHistory(chart.key)[0].timestampMillis)

        // Re-importing the exact same ST3 does not add a duplicate
        assertFalse(
            store.syncFromSt3AndReport(
                rawRows = listOf(row1),
                report = report1,
                isExplicitImport = true,
                importedAtMillis = 1_750_000_100_000L
            ) { sid, rc -> charts["$sid#$rc"] }
        )
        assertEquals(1, store.getChartHistory(chart.key).size)

        // Manual non-PB run recorded explicitly
        store.recordChartScore(
            chart = chart,
            score = 9_720_000,
            clearStatus = ClearStatus.NORMAL_CLEAR,
            source = HistorySource.MANUAL,
            note = "练习局",
            timestampMillis = 1_745_000_000_000L,
            updateInPlaceIfSameScore = false
        )
        assertEquals(2, store.getChartHistory(chart.key).size)

        // New ST3 with improved score appends a 3rd entry
        val row2 = row1.copy(score = 9_880_000, date = 1_748_000L, clearType = ClearStatus.FULL_RECALL.ordinal)
        val report2 = PttCalculator.buildB50Report(listOf(row2)) { sid, rc -> charts["$sid#$rc"] }
        assertTrue(
            store.syncFromSt3AndReport(
                rawRows = listOf(row2),
                report = report2,
                isExplicitImport = true,
                importedAtMillis = 1_750_000_200_000L
            ) { sid, rc -> charts["$sid#$rc"] }
        )

        val reloadedHistory = HistoryStore(dir).getChartHistory(chart.key)
        assertEquals(3, reloadedHistory.size)
        assertEquals(listOf(9_750_000, 9_720_000, 9_880_000), reloadedHistory.map { it.score })
    }

    @Test
    fun scoreHistory_preservesZeroTimestampWhenArchiveHasNoDate() {
        val dir = tempFolder.newFolder("hist3")
        val store = HistoryStore(dir)
        val chart = sampleChart(id = "fairytale", constant = 9.0)
        val charts = mapOf(chart.key to chart)

        val rowNoDate = RawScoreRow(
            songId = chart.songId,
            songDifficulty = 2,
            score = 9_923_976,
            perfectCount = 800,
            shinyPerfectCount = 700,
            nearCount = 5,
            missCount = 0,
            date = 0L,
            health = 100,
            clearType = ClearStatus.FULL_RECALL.ordinal
        )
        val report = PttCalculator.buildB50Report(listOf(rowNoDate)) { sid, rc -> charts["$sid#$rc"] }

        assertTrue(
            store.syncFromSt3AndReport(
                rawRows = listOf(rowNoDate),
                report = report,
                isExplicitImport = false,
                importedAtMillis = 1_796_630_700_000L
            ) { sid, rc -> charts["$sid#$rc"] }
        )
        val entries = store.getChartHistory(chart.key)
        assertEquals(1, entries.size)
        assertEquals(0L, entries[0].timestampMillis)

        // When archive later gets a real play timestamp for an updated score, both coexist in order
        val rowWithDate = rowNoDate.copy(score = 9_950_000, date = 1_796_473_346L)
        val report2 = PttCalculator.buildB50Report(listOf(rowWithDate)) { sid, rc -> charts["$sid#$rc"] }
        assertTrue(
            store.syncFromSt3AndReport(
                rawRows = listOf(rowWithDate),
                report = report2,
                isExplicitImport = true,
                importedAtMillis = 1_796_630_800_000L
            ) { sid, rc -> charts["$sid#$rc"] }
        )
        val entries2 = HistoryStore(dir).getChartHistory(chart.key)
        assertEquals(2, entries2.size)
        assertEquals(0L, entries2[0].timestampMillis)
        assertEquals(1_796_473_346_000L, entries2[1].timestampMillis)
    }
}
