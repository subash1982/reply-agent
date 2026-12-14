package com.example.replyagent

import java.util.Locale

/**
 * Forgiving word search for forwarding rules: ignores capitals, spaces and punctuation,
 * and accepts small spelling differences in longer words
 * (e.g. "Kadu Hitlu", "KADUHITHALU" and "kaduhittalu" all match each other).
 */
object WordMatch {

    /** Lowercase, keeping only letters, digits and the vowel signs of scripts like Kannada. */
    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase(Locale.ROOT)) {
            val type = Character.getType(ch)
            if (Character.isLetterOrDigit(ch) ||
                type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt()
            ) sb.append(ch)
        }
        return sb.toString()
    }

    /** How many letters may differ, by word length. */
    private fun allowedTypos(length: Int) = when {
        length >= 8 -> 2
        length >= 5 -> 1
        else -> 0
    }

    /** True if [word] appears in [text], allowing a few typos for longer words. */
    fun contains(text: String, word: String): Boolean {
        val w = normalize(word)
        if (w.isEmpty()) return false
        val t = normalize(text)
        if (t.contains(w)) return true
        val k = allowedTypos(w.length)
        if (k == 0) return false
        return bestSubstringDistance(t, w) <= k
    }

    /** Smallest edit distance between [pattern] and any part of [text] (Sellers' algorithm). */
    private fun bestSubstringDistance(text: String, pattern: String): Int {
        val m = pattern.length
        var prev = IntArray(m + 1) { it }
        var best = prev[m]
        for (c in text) {
            val cur = IntArray(m + 1)
            cur[0] = 0 // a match may start anywhere in the text
            for (i in 1..m) {
                val cost = if (pattern[i - 1] == c) 0 else 1
                cur[i] = minOf(prev[i - 1] + cost, prev[i] + 1, cur[i - 1] + 1)
            }
            best = minOf(best, cur[m])
            prev = cur
        }
        return best
    }
}
