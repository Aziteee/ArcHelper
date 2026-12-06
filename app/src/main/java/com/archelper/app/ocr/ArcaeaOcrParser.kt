package com.archelper.app.ocr

import com.archelper.app.core.model.ParsedOcrFields

object ArcaeaOcrParser {

    private val SCORE_REGEX = Regex("""(?<![+\-\d.])(\d{1,2}['’,\s.]?\d{3}['’,\s.]?\d{3})(?!\d)""")
    private val DELTA_REGEX = Regex("""([+-]\d{2}['’,\s.]?\d{3}['’,\s.]?\d{3})""")
    private val PURE_INLINE = Regex("""(?i)\bPURE\b\D{0,8}(\d{1,5})""")
    private val FAR_INLINE = Regex("""(?i)\bFAR\b\D{0,8}(\d{1,5})""")
    private val LOST_INLINE = Regex("""(?i)\bLOST\b\D{0,8}(\d{1,5})""")
    private val POTENTIAL_REGEX = Regex("""\b(\d{1,2}\.\d{2,3})\b""")
    private val LEVEL_REGEX = Regex("""^\s*(\d{1,2})\s*(\+)?\s*$""")

    private val NOISE_EXACT = setOf(
        "结果", "同步", "残片", "记忆源点", "返回", "分享", "重试",
        "result", "sync", "potential", "keep", "keep-", "-keep-",
        "track complete", "track lost", "full recall", "pure memory",
        "high score", "new best", "pure", "far", "lost", "reward",
        "fragments", "memories", "retry", "share", "back",
        "pm", "ex+", "ex", "aa", "a", "b", "c", "d",
        "past", "present", "future", "beyond", "eternal", "inscribed",
        "搭档"
    )

    fun parse(rawText: String): ParsedOcrFields {
        val lines = rawText
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val joinedUpper = rawText.uppercase()

        // 1. Difficulty & Level
        var diffIdx = -1
        var difficulty: String? = null
        for ((i, line) in lines.withIndex()) {
            val detected = detectDifficulty(line)
            if (detected != null) {
                difficulty = detected
                diffIdx = i
                break
            }
        }

        var level: Int? = null
        var levelPlus = false
        if (diffIdx >= 0) {
            val searchRange = ((diffIdx - 2).coerceAtLeast(0))..((diffIdx + 2).coerceAtMost(lines.lastIndex))
            for (i in searchRange) {
                if (i == diffIdx) continue
                val m = LEVEL_REGEX.matchEntire(lines[i])
                if (m != null) {
                    val lv = m.groupValues[1].toIntOrNull()
                    if (lv != null && lv in 1..12) {
                        level = lv
                        levelPlus = m.groupValues[2] == "+"
                        break
                    }
                }
            }
            // Also check inline like "FUTURE 10+" or "10 FUTURE"
            if (level == null) {
                val inlineNum = Regex("""\b(\d{1,2})(\+)?\b""").find(lines[diffIdx])
                if (inlineNum != null) {
                    val lv = inlineNum.groupValues[1].toIntOrNull()
                    if (lv != null && lv in 1..12) {
                        level = lv
                        levelPlus = inlineNum.groupValues[2] == "+"
                    }
                }
            }
        }

        // 2. Score, High Score, Score Delta
        val highScoreMarkerIdx = lines.indexOfFirst {
            it.contains("HIGH SCORE", ignoreCase = true) || it.contains("NEW BEST", ignoreCase = true)
        }

        var score: Int? = null
        var highScore: Int? = null
        var scoreDelta: String? = null

        for ((i, line) in lines.withIndex()) {
            val deltaM = DELTA_REGEX.find(line)
            if (deltaM != null && scoreDelta == null) {
                scoreDelta = deltaM.groupValues[1]
            }
            if (line.trimStart().startsWith("-") || line.trimStart().startsWith("+")) continue

            val m = SCORE_REGEX.find(line) ?: continue
            val digits = m.groupValues[1].filter { it.isDigit() }
            val value = digits.toIntOrNull() ?: continue
            if (value !in 100_000..10_010_000) continue

            if (highScoreMarkerIdx >= 0 && i > highScoreMarkerIdx) {
                if (highScore == null) highScore = value
            } else {
                if (score == null) score = value
            }
        }
        if (score == null && highScore != null) {
            score = highScore
        }

        // 3. PURE / FAR / LOST
        val pure = extractCount(lines, "PURE", PURE_INLINE)
        val far = extractCount(lines, "FAR", FAR_INLINE)
        val lost = extractCount(lines, "LOST", LOST_INLINE)
        val totalNotes = if (pure != null && far != null && lost != null) pure + far + lost else null

        // 4. Clear Status
        val isClear = when {
            joinedUpper.contains("TRACK LOST") -> false
            joinedUpper.contains("TRACK COMPLETE") ||
                joinedUpper.contains("FULL RECALL") ||
                joinedUpper.contains("PURE MEMORY") ||
                rawText.contains("通关") -> true
            score != null -> score >= 7_000_000
            else -> true
        }

        // 5. Player potential (for display context)
        var playerPotential: String? = null
        val potIdx = lines.indexOfFirst { it.contains("POTENTIAL", ignoreCase = true) }
        if (potIdx >= 0) {
            val potRange = potIdx..((potIdx + 2).coerceAtMost(lines.lastIndex))
            for (i in potRange) {
                val pm = POTENTIAL_REGEX.find(lines[i])
                if (pm != null) {
                    playerPotential = pm.groupValues[1]
                    break
                }
            }
        }

        // 6. Song Title & Artist Candidate Lines
        // Filter out all known UI/chrome lines while preserving order and deduplicating
        val cleanCandidates = ArrayList<String>()
        val seenNorm = HashSet<String>()
        val pttAnchorIdx = lines.indexOfFirst {
            it.contains("POTENTIAL", ignoreCase = true) ||
                it.contains("KEEP", ignoreCase = true) ||
                it.contains("记忆源点") ||
                it.contains("MEMORIES", ignoreCase = true)
        }

        lines.forEachIndexed { idx, line ->
            if (isNoiseLine(line, idx, lines, pttAnchorIdx, playerPotential)) return@forEachIndexed
            val norm = line.lowercase()
            if (seenNorm.add(norm)) {
                cleanCandidates.add(line)
            }
        }

        // Heuristic split: in Arcaea layout, the top pair right before difficulty (or jacket) has Title then Artist
        val titleCandidates = ArrayList<String>()
        val artistCandidates = ArrayList<String>()
        cleanCandidates.forEachIndexed { idx, cand ->
            if (idx % 2 == 0) {
                titleCandidates.add(cand)
            } else {
                artistCandidates.add(cand)
            }
        }
        // Always include all clean lines in generalCandidates so SongMatcher evaluates every line
        return ParsedOcrFields(
            rawText = rawText,
            score = score,
            highScore = highScore,
            scoreDelta = scoreDelta,
            difficulty = difficulty,
            level = level,
            levelPlus = levelPlus,
            pure = pure,
            far = far,
            lost = lost,
            totalNotes = totalNotes,
            isClear = isClear,
            playerPotential = playerPotential,
            titleCandidates = titleCandidates,
            artistCandidates = artistCandidates,
            generalCandidates = cleanCandidates
        )
    }

    private fun detectDifficulty(line: String): String? {
        val u = line.uppercase().trim()
        return when {
            u == "PAST" || u.startsWith("PAST ") || u == "PST" -> "PST"
            u == "PRESENT" || u.startsWith("PRESENT ") || u == "PRS" -> "PRS"
            u == "FUTURE" || u.startsWith("FUTURE ") || u == "FTR" || u.startsWith("FUTUR") -> "FTR"
            u == "BEYOND" || u.startsWith("BEYOND ") || u == "BYD" || u.startsWith("BEYON") -> "BYD"
            u == "ETERNAL" || u.startsWith("ETERNAL ") || u == "ETR" -> "ETR"
            u == "INSCRIBED" || u.startsWith("INSCRIBED ") || u == "INS" -> "INS"
            else -> null
        }
    }

    private fun extractCount(lines: List<String>, label: String, inlineRegex: Regex): Int? {
        for ((i, line) in lines.withIndex()) {
            val m = inlineRegex.find(line)
            if (m != null) {
                return m.groupValues[1].toIntOrNull()
            }
            if (line.equals(label, ignoreCase = true) && i + 1 < lines.size) {
                val nextNum = lines[i + 1].trim().takeWhile { it.isDigit() }.toIntOrNull()
                if (nextNum != null) return nextNum
            }
        }
        return null
    }

    private fun isNoiseLine(
        line: String,
        idx: Int,
        lines: List<String>,
        pttAnchorIdx: Int,
        playerPotential: String?
    ): Boolean {
        val lower = line.lowercase().trim()
        if (lower in NOISE_EXACT) return true
        if (detectDifficulty(line) != null) return true
        if (lower.startsWith("max recall")) return true
        if (lower.startsWith("high score")) return true
        if (lower.startsWith("track complete") || lower.startsWith("track lost")) return true
        if (lower.startsWith("通关") || lower.startsWith("搭档")) return true
        if (lower.matches(Regex("""^x\d+(\.\d+)?$"""))) return true
        if (lower.matches(Regex("""^[+-]?\d{1,8}$"""))) return true
        if (lower.matches(Regex("""^\d{1,2}\+$"""))) return true
        if (SCORE_REGEX.matches(line) || DELTA_REGEX.matches(line)) return true
        if (playerPotential != null && line.contains(playerPotential)) return true
        if (lower.startsWith("pure") || lower.startsWith("far") || lower.startsWith("lost")) return true

        // Player nickname usually sits right above/around POTENTIAL at top bar
        if (pttAnchorIdx in 0..8 && idx <= pttAnchorIdx + 3 && idx >= pttAnchorIdx - 2) {
            if (lower.matches(Regex("""^[a-z0-9_.\-]{2,16}$""")) && idx < pttAnchorIdx) {
                return true
            }
        }
        // Adjacent to 残片/记忆源点/FRAGMENTS/MEMORIES
        if (idx > 0) {
            val prev = lines[idx - 1].lowercase()
            if (prev in setOf("残片", "记忆源点", "fragments", "memories", "potential", "high score")) {
                if (lower.all { it.isDigit() || it == '.' || it == '\'' || it == '-' || it == '+' }) {
                    return true
                }
            }
        }
        return line.length < 2
    }
}
