package com.poohkids.calcime

import android.content.Context
import org.json.JSONObject

object TextShortcutsAndSuggest {
    private const val PREFS_NAME = "keyboard_tan_memory_prefs"
    private const val KEY_WORD_COUNTS = "word_counts_json"
    private const val KEY_CONTEXT_PAIRS = "context_pairs_json"
    private const val KEY_SUPPRESSED_SENTENCES = "suppressed_sentences_json"

    val shortcuts: Map<String, String> = emptyMap()

    private val commonCorrections = mapOf(
        "khong" to listOf("không"),
        "duoc" to listOf("được"),
        "chi" to listOf("chị", "chỉ"),
        "oi" to listOf("ơi", "ôi"),
        "ve" to listOf("về", "vé"),
        "hang" to listOf("hàng", "hạng"),
        "gui" to listOf("gửi"),
        "tien" to listOf("tiền", "tiện"),
        "chuyen" to listOf("chuyển", "chuyện"),
        "khoan" to listOf("khoản", "khoan"),
        "tong" to listOf("tổng", "tông"),
        "gia" to listOf("giá", "già"),
        "can" to listOf("cân", "cần"),
        "em" to listOf("em", "êm"),
        "nhe" to listOf("nhé", "nhẹ"),
        "ship" to listOf("ship"),
        "size" to listOf("size"),
        "mau" to listOf("màu", "mẫu"),
        "ao" to listOf("áo", "ảo"),
        "quan" to listOf("quần", "quán"),
        "giay" to listOf("giày", "giấy")
    )

    fun recordUsage(context: Context, prevWord: String?, committedWord: String) {
        val word = committedWord.trim()
        if (word.isEmpty() || VietnameseTelexEngine.isLikelyNonVietnamese(word)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val wordCounts = loadMapInt(prefs.getString(KEY_WORD_COUNTS, null)).toMutableMap()
        val lower = word.lowercase()
        wordCounts[lower] = (wordCounts[lower] ?: 0) + 1

        val ctxPairs = loadNestedMapInt(prefs.getString(KEY_CONTEXT_PAIRS, null)).toMutableMap()
        val prev = prevWord?.trim()?.lowercase().orEmpty()
        if (prev.isNotEmpty()) {
            val inner = (ctxPairs[prev] ?: emptyMap()).toMutableMap()
            inner[lower] = (inner[lower] ?: 0) + 1
            ctxPairs[prev] = inner
        }

        prefs.edit()
            .putString(KEY_WORD_COUNTS, JSONObject(wordCounts.mapValues { it.value }).toString())
            .putString(KEY_CONTEXT_PAIRS, encodeNestedMap(ctxPairs))
            .apply()
    }

    fun isSentenceSuppressed(context: Context, sentenceKey: String): Boolean {
        val key = normalizeSentenceKey(sentenceKey)
        if (key.isEmpty()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SUPPRESSED_SENTENCES, null) ?: return false
        return try {
            val obj = JSONObject(raw)
            obj.optBoolean(key, false)
        } catch (_: Exception) {
            false
        }
    }

    fun suppressSentence(context: Context, sentenceKey: String) {
        val key = normalizeSentenceKey(sentenceKey)
        if (key.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val obj = try {
            JSONObject(prefs.getString(KEY_SUPPRESSED_SENTENCES, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        obj.put(key, true)
        prefs.edit().putString(KEY_SUPPRESSED_SENTENCES, obj.toString()).apply()
    }

    fun normalizeSentenceKey(raw: String): String {
        return raw.trim().lowercase().replace(Regex("\\s+"), " ")
    }

    fun autoCorrectWord(context: Context, prevWord: String?, word: String, sentenceKey: String): String? {
        if (isSentenceSuppressed(context, sentenceKey)) return null
        val clean = word.trim()
        if (clean.length < 2 || VietnameseTelexEngine.isLikelyNonVietnamese(clean)) return null
        val lower = clean.lowercase()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ctxPairs = loadNestedMapInt(prefs.getString(KEY_CONTEXT_PAIRS, null))
        val prev = prevWord?.trim()?.lowercase().orEmpty()
        if (prev.isNotEmpty()) {
            val candidates = ctxPairs[prev]
            if (candidates != null) {
                val best = candidates.entries
                    .filter { it.key.startsWith(lower) || lower.startsWith(it.key) }
                    .maxByOrNull { it.value }
                if (best != null && best.value >= 2 && best.key != lower) {
                    return matchCase(clean, best.key)
                }
            }
        }

        val correction = commonCorrections[lower]?.firstOrNull() ?: return null
        return if (correction.lowercase() != lower) matchCase(clean, correction) else null
    }

    fun expandShortcut(word: String): String? = null

    fun expandShortcut(context: Context, word: String): String? {
        val key = word.trim().lowercase()
        if (key.isEmpty()) return null
        return ShortcutStore.getAllMerged(context)[key]
    }

    fun getSuggestions(context: Context, prevWord: String?, currentWord: String): List<String> {
        val key = currentWord.trim().lowercase()
        if (key.isEmpty()) return emptyList()
        val results = mutableListOf<String>()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ctxPairs = loadNestedMapInt(prefs.getString(KEY_CONTEXT_PAIRS, null))
        val prev = prevWord?.trim()?.lowercase().orEmpty()
        if (prev.isNotEmpty()) {
            ctxPairs[prev]?.entries
                ?.sortedByDescending { it.value }
                ?.map { it.key }
                ?.filter { it.startsWith(key) }
                ?.forEach { results.add(it) }
        }

        val wordCounts = loadMapInt(prefs.getString(KEY_WORD_COUNTS, null))
        wordCounts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { it.startsWith(key) }
            .forEach { results.add(it) }

        commonCorrections[key]?.let { results.addAll(it) }
        return results.distinct().take(3)
    }

    private fun matchCase(original: String, replacement: String): String {
        if (original.isEmpty() || replacement.isEmpty()) return replacement
        return if (original[0].isUpperCase()) {
            replacement.replaceFirstChar { it.uppercaseChar() }
        } else {
            replacement
        }
    }

    private fun loadMapInt(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            val map = LinkedHashMap<String, Int>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = json.optInt(k, 0)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadNestedMapInt(raw: String?): Map<String, Map<String, Int>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            val out = LinkedHashMap<String, Map<String, Int>>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val innerObj = json.optJSONObject(k) ?: continue
                val innerMap = LinkedHashMap<String, Int>()
                val innerKeys = innerObj.keys()
                while (innerKeys.hasNext()) {
                    val ik = innerKeys.next()
                    innerMap[ik] = innerObj.optInt(ik, 0)
                }
                out[k] = innerMap
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun encodeNestedMap(map: Map<String, Map<String, Int>>): String {
        val root = JSONObject()
        map.forEach { (k, inner) ->
            root.put(k, JSONObject(inner))
        }
        return root.toString()
    }
}
