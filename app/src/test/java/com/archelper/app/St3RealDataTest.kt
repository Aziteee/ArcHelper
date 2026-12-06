package com.archelper.app

import com.archelper.app.core.data.ChartRepository
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.ptt.PttCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager

class St3RealDataTest {

    private fun findProjectFile(relative: String): File? {
        val direct = File(relative)
        if (direct.exists()) return direct
        val parent = File("..", relative)
        if (parent.exists()) return parent
        return null
    }

    @Test
    fun realSt3_parsesAllChartsAndMatchesExpectedB50() {
        val chartsJson = findProjectFile("app/src/main/assets/arc_charts.json")
            ?.readText(Charsets.UTF_8)
            ?: error("Cannot locate arc_charts.json")
        val repo = ChartRepository(null)
        repo.loadFromJsonString(chartsJson)
        assertTrue("Expected >= 500 songs loaded", repo.allCharts().size > 1500)

        val st3File = findProjectFile("st3")
        assumeTrue("Local st3 sample not present; skipping fixture test", st3File != null)
        val resolvedSt3 = st3File ?: return
        val rows = ArrayList<RawScoreRow>()
        DriverManager.getConnection("jdbc:sqlite:${resolvedSt3.absolutePath}").use { conn ->
            conn.createStatement().use { stmt ->
                val rs = stmt.executeQuery(
                    """
                    SELECT
                        s.songId,
                        s.songDifficulty,
                        s.score,
                        s.perfectCount,
                        s.shinyPerfectCount,
                        s.nearCount,
                        s.missCount,
                        s.date,
                        s.health,
                        COALESCE(c.clearType, CASE WHEN s.score >= 7000000 THEN 1 ELSE 0 END) AS clearType
                    FROM scores s
                    LEFT JOIN cleartypes c
                        ON s.songId = c.songId AND s.songDifficulty = c.songDifficulty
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

        assertEquals(333, rows.size)

        val report = PttCalculator.buildB50Report(rows) { sid, rc ->
            repo.findChart(sid, rc)
        }
        assertEquals(0, report.unmatchedCount)
        assertEquals(333, report.totalCount)
        assertEquals(50, report.best50.size)
        assertEquals("12.312", report.formattedPotential)
        assertEquals(report.b50Ceiling - report.b50Floor, report.b50Spread, 1e-9)
        assertTrue(report.b50Spread > 0.5)
        assertEquals("viciousheroism", report.best50.first().chart.songId)
        assertEquals("BYD", report.best50.first().chart.diff)
        assertEquals("Vicious [ANTi] Heroism", report.best50.first().chart.displayTitle)
    }
}
