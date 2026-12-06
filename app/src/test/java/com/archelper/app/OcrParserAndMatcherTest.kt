package com.archelper.app

import com.archelper.app.core.data.ChartRepository
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ocr.ArcaeaOcrParser
import com.archelper.app.ocr.SongMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OcrParserAndMatcherTest {

    private fun loadRepo(): ChartRepository {
        val file = File("app/src/main/assets/arc_charts.json").let {
            if (it.exists()) it else File("../app/src/main/assets/arc_charts.json")
        }
        return ChartRepository(null).apply { loadFromJsonString(file.readText(Charsets.UTF_8)) }
    }

    @Test
    fun sampleDeepSeekOcrOutput_matchesSeclusionFutureAndComputesExactPtt() {
        val realDeepSeekText = """
            结果

            同步

            Hhhd

            POTENTIAL

            12.286

            KEEP-

            残片

            1513

            记忆源点

            120

            Seclusio

            Laur feat. Senzai

            10

            FUTURE

            MAX RECALL 270

            Seclusio

            Laur feat. Senzai

            09'837'577

            HIGH SCORE

            09'899'421

            -00061844

            EX

            PURE

            1105

            FAR

            17

            LOST

            10

            返回

            分享

            REWARD

            通关18

            搭档3

            搭档

            x1.9

            FRAGMENTS

            39

            重试
        """.trimIndent()

        val parsed = ArcaeaOcrParser.parse(realDeepSeekText)
        assertEquals(9_837_577, parsed.score)
        assertEquals(9_899_421, parsed.highScore)
        assertEquals("FTR", parsed.difficulty)
        assertEquals(10, parsed.level)
        assertFalse(parsed.levelPlus)
        assertEquals(1105, parsed.pure)
        assertEquals(17, parsed.far)
        assertEquals(10, parsed.lost)
        assertEquals(1132, parsed.totalNotes)
        assertTrue(parsed.isClear)

        val repo = loadRepo()
        val candidates = SongMatcher.match(parsed, repo.allCharts())
        assertTrue(candidates.isNotEmpty())
        val top = candidates.first()
        assertEquals("seclusion", top.chart.songId)
        assertEquals("FTR", top.chart.diff)
        assertEquals(10.6, top.chart.constant, 1e-6)

        val ptt = PttCalculator.calculatePlayPotential(
            parsed.score!!,
            top.chart.constant,
            parsed.isClear
        )
        assertEquals(11.987885, ptt, 1e-6)
    }

    @Test
    fun heavilyOccludedPrefixTitle_andDifficultyOverride_matchesCorrectly() {
        val repo = loadRepo()

        // Partner covers right half of "PRAGMATISM -RESURRECTION-" and artist
        val occludedResurrection = """
            RESULT
            PRAGMATISM -RESUR
            Laur
            11
            BEYOND
            09'912'000
            TRACK COMPLETE
            PURE 1320
            FAR 8
            LOST 2
        """.trimIndent()

        val parsed1 = ArcaeaOcrParser.parse(occludedResurrection)
        assertEquals(9_912_000, parsed1.score)
        assertEquals("BYD", parsed1.difficulty)
        assertEquals(11, parsed1.level)
        assertTrue(parsed1.isClear)

        val top1 = SongMatcher.match(parsed1, repo.allCharts()).firstOrNull()
        assertNotNull(top1)
        assertEquals("pragmatism", top1!!.chart.songId)
        assertEquals("BYD", top1.chart.diff)

        // Track Lost case with short prefix "Secl"
        val trackLostSample = """
            Secl
            Laur
            FUTURE
            10
            TRACK LOST
            08'900'000
            PURE 900
            FAR 120
            LOST 112
        """.trimIndent()
        val parsed2 = ArcaeaOcrParser.parse(trackLostSample)
        assertFalse(parsed2.isClear)
        assertEquals(1132, parsed2.totalNotes)
        val top2 = SongMatcher.match(parsed2, repo.allCharts()).first()
        assertEquals("seclusion", top2.chart.songId)
        assertEquals("FTR", top2.chart.diff)
    }
}
