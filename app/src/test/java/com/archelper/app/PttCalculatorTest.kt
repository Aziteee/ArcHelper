package com.archelper.app

import com.archelper.app.core.ptt.PttCalculator
import org.junit.Assert.assertEquals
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
}
