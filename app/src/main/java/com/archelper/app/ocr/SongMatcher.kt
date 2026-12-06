package com.archelper.app.ocr

import com.archelper.app.core.model.ChartMatchCandidate
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ParsedOcrFields
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object SongMatcher {

    fun match(
        parsed: ParsedOcrFields,
        charts: List<ChartRecord>,
        limit: Int = 5
    ): List<ChartMatchCandidate> {
        if (charts.isEmpty()) return emptyList()

        val candidateLines = parsed.generalCandidates
            .map { it.trim() }
            .filter { it.length >= 2 }

        val scored = ArrayList<ChartMatchCandidate>(charts.size)

        for (chart in charts) {
            var score = 0.0
            val reasons = ArrayList<String>(4)

            // 1. Title similarity (best candidate line against all localized titles & searchTitles)
            var bestTitleSim = 0.0
            var bestTitleLineIdx = -1
            var matchedPrefix = false

            val titleTargets = (chart.allTitles + chart.searchTitles).distinct()
            for ((idx, line) in candidateLines.withIndex()) {
                for (target in titleTargets) {
                    val (sim, isPrefix) = prefixAwareSimilarity(line, target)
                    if (sim > bestTitleSim) {
                        bestTitleSim = sim
                        bestTitleLineIdx = idx
                        matchedPrefix = isPrefix
                    }
                }
            }

            if (bestTitleSim > 0.35) {
                score += bestTitleSim * 100.0
                if (bestTitleSim >= 0.85) {
                    reasons.add(if (matchedPrefix) "曲名前缀高度匹配" else "曲名高度匹配")
                } else if (bestTitleSim >= 0.55) {
                    reasons.add("曲名模糊匹配")
                }
            }

            // 2. Artist similarity (prefer lines other than bestTitleLineIdx, though allow any)
            var bestArtistSim = 0.0
            val artistTargets = (listOf(chart.displayArtist) + chart.searchArtists)
                .filter { it.isNotBlank() }
                .distinct()
            for ((idx, line) in candidateLines.withIndex()) {
                if (idx == bestTitleLineIdx && candidateLines.size > 1) continue
                for (target in artistTargets) {
                    val (sim, _) = prefixAwareSimilarity(line, target)
                    if (sim > bestArtistSim) {
                        bestArtistSim = sim
                    }
                }
            }
            if (bestArtistSim > 0.40) {
                score += bestArtistSim * 45.0
                if (bestArtistSim >= 0.70) {
                    reasons.add("曲师匹配")
                }
            }

            // 3. Difficulty constraint
            val ocrDiff = parsed.difficulty
            if (ocrDiff != null) {
                val matchesDiff = chart.diff == ocrDiff ||
                    (ocrDiff == "BYD" && chart.diff == "INS") ||
                    (ocrDiff == "INS" && chart.diff == "BYD")
                if (matchesDiff) {
                    score += 35.0
                    reasons.add("难度 ${chart.diff}")
                } else {
                    score -= 55.0
                }
            }

            // 4. Level constraint
            val ocrLevel = parsed.level
            if (ocrLevel != null && chart.rating > 0) {
                if (chart.rating == ocrLevel && chart.ratingPlus == parsed.levelPlus) {
                    score += 20.0
                    reasons.add("等级 ${chart.levelLabel}")
                } else if (chart.rating == ocrLevel) {
                    score += 14.0
                    reasons.add("等级 ${chart.rating}")
                } else if (abs(chart.rating - ocrLevel) == 1) {
                    score -= 12.0
                } else {
                    score -= 32.0
                }
            }

            // 5. Total Note Count constraint (PURE + FAR + LOST)
            val ocrNotes = parsed.totalNotes
            val chartNotes = chart.notes
            if (ocrNotes != null && chartNotes != null && chartNotes > 0) {
                val diff = abs(ocrNotes - chartNotes)
                when {
                    diff == 0 -> {
                        score += 45.0
                        reasons.add("物量精确匹配 ($chartNotes)")
                    }
                    diff <= 2 -> {
                        score += 18.0
                        reasons.add("物量接近 ($chartNotes)")
                    }
                    diff > 20 -> {
                        score -= 25.0
                    }
                }
            }

            if (score > 20.0) {
                scored.add(
                    ChartMatchCandidate(
                        chart = chart,
                        rawScore = score,
                        confidencePercent = 0,
                        reasons = reasons
                    )
                )
            }
        }

        val top = scored
            .sortedWith(
                compareByDescending<ChartMatchCandidate> { it.rawScore }
                    .thenByDescending { it.chart.constant }
            )
            .take(limit)

        if (top.isEmpty()) return emptyList()

        // Theoretical max is roughly 100 + 45 + 35 + 20 + 45 = 245 (or smaller when some signals absent)
        val possibleMax = 100.0 +
            (if (candidateLines.size > 1) 45.0 else 0.0) +
            (if (parsed.difficulty != null) 35.0 else 0.0) +
            (if (parsed.level != null) 20.0 else 0.0) +
            (if (parsed.totalNotes != null) 45.0 else 0.0)

        return top.map { cand ->
            val pct = ((cand.rawScore / possibleMax) * 100.0).roundToInt().coerceIn(5, 99)
            cand.copy(confidencePercent = pct)
        }
    }

    /**
     * Prefix-aware similarity designed for partner-occluded Arcaea result screenshots
     * where the right side of the song title or artist is cut off.
     *
     * Returns (similarity in 0.0..1.0, matchedViaPrefix).
     */
    fun prefixAwareSimilarity(ocrRaw: String, targetRaw: String): Pair<Double, Boolean> {
        val ocr = normalizeLoose(ocrRaw)
        val target = normalizeLoose(targetRaw)
        if (ocr.isEmpty() || target.isEmpty()) return 0.0 to false

        if (ocr == target) return 1.0 to false

        // Exact prefix match (e.g. "seclusio" vs "seclusion", "secl" vs "seclusion")
        if (ocr.length >= 3 && target.startsWith(ocr)) {
            val ratio = ocr.length.toDouble() / target.length.toDouble()
            return (0.88 + 0.11 * min(1.0, ratio)) to true
        }

        // Handle OCR adding 1 trailing artifact character or dropping a middle char near the cut
        // Compare `ocr` against prefix windows of `target` around `ocr.length`
        var bestPrefixWindow = 0.0
        if (ocr.length >= 4 && target.length >= ocr.length - 1) {
            val minLen = max(2, ocr.length - 1)
            val maxLen = min(target.length, ocr.length + 2)
            for (len in minLen..maxLen) {
                val prefix = target.substring(0, len)
                val dist = levenshtein(ocr, prefix)
                val sim = 1.0 - dist.toDouble() / max(ocr.length, prefix.length).toDouble()
                if (sim > bestPrefixWindow) {
                    bestPrefixWindow = sim
                }
            }
            // Slight discount vs exact full-string match, scaled by how much of target is covered
            val coverage = min(1.0, ocr.length.toDouble() / target.length.toDouble())
            bestPrefixWindow *= (0.86 + 0.12 * coverage)
        }

        // Substring containment (e.g. OCR missed a leading symbol)
        var containSim = 0.0
        if (ocr.length >= 4 && target.contains(ocr)) {
            val ratio = ocr.length.toDouble() / target.length.toDouble()
            containSim = 0.72 + 0.22 * ratio
        } else if (target.length >= 4 && ocr.contains(target)) {
            containSim = 0.85
        }

        // Full Levenshtein similarity
        val fullDist = levenshtein(ocr, target)
        val fullSim = 1.0 - fullDist.toDouble() / max(ocr.length, target.length).toDouble()

        val best = maxOf(bestPrefixWindow, containSim, fullSim)
        val viaPrefix = best == bestPrefixWindow && bestPrefixWindow > fullSim
        return best.coerceIn(0.0, 1.0) to viaPrefix
    }

    fun normalizeLoose(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            when {
                ch.isLetterOrDigit() -> sb.append(ch.lowercaseChar())
                // Keep CJK / Kana / Hangul characters
                Character.UnicodeScript.of(ch.code) in setOf(
                    Character.UnicodeScript.HAN,
                    Character.UnicodeScript.HIRAGANA,
                    Character.UnicodeScript.KATAKANA,
                    Character.UnicodeScript.HANGUL
                ) -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
