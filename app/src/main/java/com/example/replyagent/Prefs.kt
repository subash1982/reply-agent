package com.example.replyagent

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** All settings, stored privately on the phone. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("agent", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(v) = sp.edit().putString("api_key", v.trim()).apply()

    /** Optional Gemini model name. Blank = pick automatically. */
    var modelOverride: String
        get() = sp.getString("model_override", "") ?: ""
        set(v) = sp.edit().putString("model_override", v.trim()).apply()

    /** Last model that worked, tried first next time. */
    var lastModel: String
        get() = sp.getString("last_model", "") ?: ""
        set(v) = sp.edit().putString("last_model", v).apply()

    /** The model to try first. */
    val preferredModel: String?
        get() = modelOverride.ifBlank { lastModel }.ifBlank { null }

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Your style and facts the agent may use, e.g. "Casual, short. I'm at work until 6pm." */
    var instructions: String
        get() = sp.getString("instructions", DEFAULT_INSTRUCTIONS) ?: ""
        set(v) = sp.edit().putString("instructions", v).apply()

    /** Contact or group names (one per line) that get automatic replies. */
    var autoContacts: String
        get() = sp.getString("auto_contacts", "") ?: ""
        set(v) = sp.edit().putString("auto_contacts", v).apply()

    /** Words (one per line) that trigger an automatic reply from anyone. */
    var autoKeywords: String
        get() = sp.getString("auto_keywords", "") ?: ""
        set(v) = sp.edit().putString("auto_keywords", v).apply()

    /** For everyone else: show a suggested reply you can send with one tap. */
    var suggestOthers: Boolean
        get() = sp.getBoolean("suggest_others", true)
        set(v) = sp.edit().putBoolean("suggest_others", v).apply()

    var includeGroups: Boolean
        get() = sp.getBoolean("include_groups", false)
        set(v) = sp.edit().putBoolean("include_groups", v).apply()

    /** Minimum minutes between two automatic replies to the same chat. */
    var cooldownMinutes: Int
        get() = sp.getInt("cooldown_min", 2)
        set(v) = sp.edit().putInt("cooldown_min", v.coerceAtLeast(0)).apply()

    /**
     * Forwarding rules, one per line: "Chat name -> phone number : word1, word2".
     * The words part is optional; with it, only messages containing one of the words are forwarded.
     * Use "*" or "Anyone" as the chat name to match messages from every chat.
     */
    var forwardRules: String
        get() = sp.getString("forward_rules", "") ?: ""
        set(v) = sp.edit().putString("forward_rules", v).apply()

    /** Phone numbers (digits only, with country code) this message from [chat] should be forwarded to. */
    fun forwardTargets(chat: String, text: String): List<String> =
        forwardRules.split("\n").mapNotNull { line ->
            val parts = line.split("->", "=>", limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val name = parts[0].trim()
            val anyone = name == "*" || name.equals("anyone", ignoreCase = true)
            if (!anyone && !name.equals(chat.trim(), ignoreCase = true)) return@mapNotNull null
            // Number first, then the words (with or without a ":" between them).
            val right = parts[1].trim()
            val numberEnd = right.indexOfFirst { !(it.isDigit() || it == '+' || it == ' ' || it == '-') }
                .let { if (it < 0) right.length else it }
            val digits = right.substring(0, numberEnd).filter { it.isDigit() }
            if (digits.length < 7) return@mapNotNull null
            val words = right.substring(numberEnd).trimStart(':', ' ')
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
            // "Anyone" with no words would forward every message: never do that.
            if (words.isEmpty() && anyone) return@mapNotNull null
            if (words.isEmpty() || words.any { WordMatch.contains(text, it) }) digits else null
        }.let { fromRules ->
            val simple = forwardNumber.filter { it.isDigit() }
            val simpleWords = forwardWords.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }
            val simpleMatch = simple.length >= 7 && simpleWords.any { WordMatch.contains(text, it) }
            (if (simpleMatch) listOf(simple) else emptyList()) + fromRules
        }.distinct()

    /** Simple forwarding: messages from anyone containing one of these words (comma-separated)... */
    var forwardWords: String
        get() = sp.getString("forward_words", "") ?: ""
        set(v) = sp.edit().putString("forward_words", v).apply()

    /** ...go to this number (with country code). */
    var forwardNumber: String
        get() = sp.getString("forward_number", "") ?: ""
        set(v) = sp.edit().putString("forward_number", v.trim()).apply()

    /** AI replies and suggestions (Gemini). Off unless you turn them on. */
    var aiReplies: Boolean
        get() = sp.getBoolean("ai_replies", false)
        set(v) = sp.edit().putBoolean("ai_replies", v).apply()

    /** Forward matching messages automatically (needs the accessibility permission). */
    var autoForward: Boolean
        get() = sp.getBoolean("auto_forward", false)
        set(v) = sp.edit().putBoolean("auto_forward", v).apply()

    fun isAutoContact(name: String): Boolean =
        lines(autoContacts).any { it.equals(name.trim(), ignoreCase = true) }

    fun matchingKeyword(text: String): String? =
        lines(autoKeywords).firstOrNull { text.contains(it, ignoreCase = true) }

    // --- Activity log (last 40 entries) ---
    val log: List<String>
        get() = (sp.getString("log", "") ?: "").split("\n").filter { it.isNotBlank() }

    @Synchronized
    fun addLog(entry: String) {
        val time = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date())
        val line = "$time  ${entry.replace("\n", " ")}"
        val updated = (listOf(line) + log).take(40)
        sp.edit().putString("log", updated.joinToString("\n")).apply()
    }

    fun clearLog() = sp.edit().remove("log").apply()

    private fun lines(s: String) = s.split("\n", ",").map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        const val DEFAULT_INSTRUCTIONS =
            "Keep replies short, friendly and casual, like a text message. Match the language the other person writes in."
    }
}
