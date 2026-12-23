package com.poohkids.calcime

import android.content.Context
import org.json.JSONObject

object AutoCorrectionEngine {
    private const val PREFS_NAME = "keyboard_tan_auto_corr_v1"
    private const val KEY_WHITELIST = "whitelist_json"
    private const val KEY_REJECT_COUNTS = "reject_counts_json"
    private const val KEY_PERSONAL_VOCAB = "personal_vocab_json"
    private const val KEY_TYPO_PAIRS = "typo_pairs_json"
    private const val KEY_CONTEXT_PAIRS = "context_pairs_json"

    private val protectedWords = setOf(
        "ko", "k", "dc", "đc", "đx", "r", "j", "v", "nt", "ib", "oke", "okela", "t", "m",
        "à", "ừ", "ờ", "nha", "nhé", "nè", "ha", "hihi", "haha", "uhm", "um", "hả", "hử",
        "deadline", "check", "file", "bill", "ship", "ok", "test", "shop", "size", "live",
        "link", "app", "chat", "call", "order", "sale", "combo", "vip", "zalo", "facebook",
        "tiktok", "shopee", "taobao", "wechat", "alipay", "kg", "vnd", "usd", "cny", "rmb"
    )

    private val commonTypos = mapOf(
        "nhungw" to "nhưng",
        "trwuocs" to "trước",
        "dduocj" to "được",
        "khong" to "không",
        "duoc" to "được",
        "nguoi" to "người",
        "tinh" to "tình",
        "tien" to "tiền",
        "chuyen" to "chuyển",
        "khoan" to "khoản",
        "gui" to "gửi",
        "hang" to "hàng",
        "tong" to "tổng",
        "gia" to "giá",
        "can" to "cân",
        "nhe" to "nhé"
    )

    private val qwertyNeighbors = mapOf(
        'q' to "wa", 'w' to "qeas", 'e' to "wrsd", 'r' to "etdf", 't' to "ryfg",
        'y' to "tugh", 'u' to "yijh", 'i' to "uokj", 'o' to "iplk", 'p' to "ol",
        'a' to "qwsz", 's' to "wedxza", 'd' to "erfcxs", 'f' to "rtgvcd", 'g' to "tyhbvf",
        'h' to "yujnbg", 'j' to "uikmnh", 'k' to "iolmj", 'l' to "opk",
        'z' to "asx", 'x' to "zsdc", 'c' to "xdfv", 'v' to "cfgb", 'b' to "vghn",
        'n' to "bhjm", 'm' to "njk"
    )

    private val oldToneMap = mapOf(
        "oà" to "òa", "oá" to "óà".replace("à", "á"), "oả" to "ỏa", "oã" to "õa", "oạ" to "ọa",
        "oè" to "òe", "oé" to "óe", "oẻ" to "ỏe", "oẽ" to "õe", "oẹ" to "ọe",
        "uỳ" to "tùy_uỳ", "uý" to "túy_uý", "uỷ" to "tủy_uỷ", "uỹ" to "tũy_uỹ", "uỵ" to "tụy_uỵ"
    )

    fun normalizeModernTone(text: String): String {
        var out = text
        val pairs = listOf(
            "oà" to "òa", "Oà" to "Òa", "OÀ" to "ÒA",
            "oá" to "óa", "Oá" to "Óa", "OÁ" to "ÓA",
            "oả" to "ỏa", "Oả" to "Ỏa", "OẢ" to "ỎA",
            "oã" to "õa", "Oã" to "Õa", "OÃ" to "ÕA",
            "oạ" to "ọa", "Oạ" to "Ọa", "OẠ" to "ỌA",
            "oè" to "òe", "Oè" to "Òe", "OÈ" to "ÒE",
            "oé" to "óe", "Oé" to "Óe", "OÉ" to "ÓE",
            "oẻ" to "ỏe", "Oẻ" to "Ỏe", "OẺ" to "ỎE",
            "oẽ" to "õe", "Oẽ" to "Õe", "OẼ" to "ÕE",
            "oẹ" to "ọe", "Oẹ" to "Ọe", "OẸ" to "ỌE",
            "uỳ" to "tùy".drop(1), "uý" to "túy".drop(1), "uỷ" to "tủy".drop(1), "uỹ" to "tũy".drop(1), "uỵ" to "tụy".drop(1),
            "uỳ" to "ùy", "uý" to "úy", "uỷ" to "ủy", "uỹ" to "ũy", "uỵ" to "ụy",
            "Uỳ" to "Ùy", "Uý" to "Úy", "Uỷ" to "Ủy", "Uỹ" to "Ũy", "Uỵ" to "Ụy"
        )
        for ((oldV, newV) in pairs) {
            out = out.replace(oldV, newV)
        }
        return out
    }

    fun splitGluedWords(text: String): String {
        // Ví dụ: đangở -> đang ở (chữ thường liền sau nguyên âm có dấu không nằm trong âm tiết chuẩn)
        return text.replace(Regex("([aáàảãạăắằẳẵặâấầẩẫậeéèẻẽẹêếềểễệiíìỉĩịoóòỏõọôốồổỗộơớờởỡợuúùủũụưứừửữựyýỳỷỹỵ])(ở|ờ|ỡ|ử|ữ|đ)([a-zA-Zàáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]*)")) { m ->
            val left = m.groupValues[1]
            val rightStart = m.groupValues[2]
            val rest = m.groupValues[3]
            if (left.lowercase() in setOf("a", "e", "i", "o", "u", "y") && rightStart == "đ") {
                m.value
            } else {
                "$left $rightStart$rest"
            }
        }
    }

    fun isProtectedToken(token: String, isMidSentenceCapitalized: Boolean): Boolean {
        val lower = token.trim().lowercase()
        if (lower.isEmpty()) return true
        if (lower in protectedWords) return true
        if (isMidSentenceCapitalized) return true
        if (token.any { it.isDigit() }) return true
        return false
    }

    fun recordRejection(context: Context, originalWord: String) {
        val key = originalWord.trim().lowercase()
        if (key.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val counts = loadIntMap(prefs.getString(KEY_REJECT_COUNTS, null)).toMutableMap()
        val next = (counts[key] ?: 0) + 1
        counts[key] = next

        val whitelist = loadIntMap(prefs.getString(KEY_WHITELIST, null)).toMutableMap()
        if (next >= 1) {
            whitelist[key] = 1
        }
        prefs.edit()
            .putString(KEY_REJECT_COUNTS, JSONObject(counts).toString())
            .putString(KEY_WHITELIST, JSONObject(whitelist).toString())
            .apply()
    }

    fun isWhitelisted(context: Context, word: String): Boolean {
        val key = word.trim().lowercase()
        if (key.isEmpty()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val whitelist = loadIntMap(prefs.getString(KEY_WHITELIST, null))
        return whitelist.containsKey(key)
    }

    fun recordPersonalHabit(context: Context, prevWord: String?, word: String) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        val lower = clean.lowercase()
        if (lower in protectedWords) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val vocab = loadIntMap(prefs.getString(KEY_PERSONAL_VOCAB, null)).toMutableMap()
        vocab[lower] = (vocab[lower] ?: 0) + 1

        val ctxMap = loadNestedIntMap(prefs.getString(KEY_CONTEXT_PAIRS, null)).toMutableMap()
        val prev = prevWord?.trim()?.lowercase().orEmpty()
        if (prev.isNotEmpty()) {
            val inner = (ctxMap[prev] ?: emptyMap()).toMutableMap()
            inner[lower] = (inner[lower] ?: 0) + 1
            ctxMap[prev] = inner
        }

        prefs.edit()
            .putString(KEY_PERSONAL_VOCAB, JSONObject(vocab).toString())
            .putString(KEY_CONTEXT_PAIRS, encodeNested(ctxMap))
            .apply()
    }

    fun recordTypoPair(context: Context, wrong: String, fixed: String) {
        val w = wrong.trim().lowercase()
        val f = fixed.trim().lowercase()
        if (w.isEmpty() || f.isEmpty() || w == f) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pairs = loadNestedIntMap(prefs.getString(KEY_TYPO_PAIRS, null)).toMutableMap()
        val inner = (pairs[w] ?: emptyMap()).toMutableMap()
        inner[f] = (inner[f] ?: 0) + 1
        pairs[w] = inner
        prefs.edit().putString(KEY_TYPO_PAIRS, encodeNested(pairs)).apply()
    }

    fun autoCorrectToken(
        context: Context,
        prevWord: String?,
        rawWord: String,
        isAtSentenceStart: Boolean
    ): String {
        val trimmed = rawWord.trim()
        if (trimmed.length < 2) return normalizeModernTone(rawWord)

        val isMidSentenceCap = !isAtSentenceStart && trimmed[0].isUpperCase()
        if (isProtectedToken(trimmed, isMidSentenceCap)) {
            return normalizeModernTone(rawWord)
        }
        if (isWhitelisted(context, trimmed)) {
            return normalizeModernTone(rawWord)
        }

        val lower = trimmed.lowercase()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // 1. Ưu tiên thói quen sửa lỗi cá nhân (confidence cao)
        val typoPairs = loadNestedIntMap(prefs.getString(KEY_TYPO_PAIRS, null))
        val learnedFix = typoPairs[lower]?.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key
        if (learnedFix != null && learnedFix != lower) {
            return matchCase(trimmed, normalizeModernTone(learnedFix))
        }

        // 2. Sửa typo phổ biến / Telex trượt dấu
        val commonFix = commonTypos[lower]
        if (commonFix != null && commonFix != lower) {
            return matchCase(trimmed, normalizeModernTone(commonFix))
        }

        // 3. Context bigram từ lịch sử người dùng
        val ctxMap = loadNestedIntMap(prefs.getString(KEY_CONTEXT_PAIRS, null))
        val prev = prevWord?.trim()?.lowercase().orEmpty()
        if (prev.isNotEmpty()) {
            val bestCtx = ctxMap[prev]?.entries
                ?.filter { it.value >= 3 && (it.key.startsWith(lower) || isAdjacentTypo(lower, it.key)) }
                ?.maxByOrNull { it.value }
            if (bestCtx != null && bestCtx.key != lower) {
                return matchCase(trimmed, normalizeModernTone(bestCtx.key))
            }
        }

        return normalizeModernTone(rawWord)
    }

    fun processSentence(
        context: Context,
        rawText: String,
        isAtSentenceStart: Boolean = true
    ): String {
        val gluedFixed = splitGluedWords(rawText)
        val normalized = normalizeModernTone(gluedFixed)
        val tokens = normalized.split(" ")
        var prev: String? = null
        return tokens.mapIndexed { idx, token ->
            val atStart = isAtSentenceStart && idx == 0
            val fixed = autoCorrectToken(context, prev, token, atStart)
            if (fixed.isNotBlank()) prev = fixed
            fixed
        }.joinToString(" ")
    }

    private fun isAdjacentTypo(a: String, b: String): Boolean {
        if (a.length != b.length || a.length < 2) return false
        var diffs = 0
        for (i in a.indices) {
            if (a[i] != b[i]) {
                diffs++
                if (diffs > 1) return false
                val neighbors = qwertyNeighbors[a[i].lowercaseChar()] ?: return false
                if (b[i].lowercaseChar() !in neighbors) return false
            }
        }
        return diffs == 1
    }

    private fun matchCase(source: String, target: String): String {
        if (source.isEmpty() || target.isEmpty()) return target
        return if (source[0].isUpperCase()) {
            target.replaceFirstChar { it.uppercaseChar() }
        } else {
            target
        }
    }

    private fun loadIntMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optInt(k, 0)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadNestedIntMap(raw: String?): Map<String, Map<String, Int>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, Map<String, Int>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val inner = obj.optJSONObject(k) ?: continue
                val map = LinkedHashMap<String, Int>()
                val ikeys = inner.keys()
                while (ikeys.hasNext()) {
                    val ik = ikeys.next()
                    map[ik] = inner.optInt(ik, 0)
                }
                out[k] = map
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun encodeNested(map: Map<String, Map<String, Int>>): String {
        val root = JSONObject()
        map.forEach { (k, inner) -> root.put(k, JSONObject(inner)) }
        return root.toString()
    }
}
