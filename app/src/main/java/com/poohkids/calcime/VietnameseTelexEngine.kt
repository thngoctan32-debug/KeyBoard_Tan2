package com.poohkids.calcime

object VietnameseTelexEngine {
    private val circumflexMap = mapOf(
        'a' to 'â', 'A' to 'Â',
        'e' to 'ê', 'E' to 'Ê',
        'o' to 'ô', 'O' to 'Ô'
    )
    private val hornMap = mapOf(
        'o' to 'ơ', 'O' to 'Ơ',
        'u' to 'ư', 'U' to 'Ư'
    )
    private val breveMap = mapOf(
        'a' to 'ă', 'A' to 'Ă'
    )
    private val undoCircumflexMap = mapOf(
        'â' to 'a', 'Â' to 'A',
        'ê' to 'e', 'Ê' to 'E',
        'ô' to 'o', 'Ô' to 'O'
    )
    private val undoHornMap = mapOf(
        'ơ' to 'o', 'Ơ' to 'O',
        'ư' to 'u', 'Ư' to 'U'
    )
    private val undoBreveMap = mapOf(
        'ă' to 'a', 'Ă' to 'A'
    )

    private val vowelTable = arrayOf(
        "aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ",
        "eéèẻẽẹ", "êếềểễệ",
        "iíìỉĩị",
        "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ",
        "uúùủũụ", "ưứừửữự",
        "yýỳỷỹỵ"
    )

    private val toneKeys = mapOf(
        's' to 1, 'f' to 2, 'r' to 3, 'x' to 4, 'j' to 5, 'z' to 0
    )

    private val englishWords = setOf(
        "ok", "okay", "ship", "size", "bill", "sale", "shop", "live", "feed", "fix",
        "check", "chat", "call", "text", "link", "app", "web", "code", "load", "sync",
        "free", "vip", "combo", "set", "box", "mini", "max", "pro", "plus", "lite",
        "zalo", "facebook", "tiktok", "shopee", "taobao", "wechat", "alipay", "order",
        "hello", "hi", "hey", "thanks", "thank", "please", "sorry", "yes", "why",
        "what", "when", "where", "who", "how", "good", "bad", "nice", "great", "price",
        "cost", "total", "item", "items", "stock", "ready", "send", "sent", "tracking",
        "refund", "return", "discount", "coupon", "weight", "color", "colour", "model",
        "deadline", "file", "test", "email", "mail", "voice", "video", "photo", "image",
        "kg", "ml", "cm", "mm", "vnd", "usd", "cny", "rmb"
    )

    private val vietnameseChars =
        "aáàảãạăắằẳẵặâấầẩẫậeéèẻẽẹêếềểễệiíìỉĩịoóòỏõọôốồổỗộơớờởỡợuúùủũụưứừửữựyýỳỷỹỵđ"

    fun isEnglishWord(word: String): Boolean {
        val clean = word.trim().lowercase()
        if (clean.isEmpty()) return false
        if (clean in englishWords) return true
        // Nếu đã có dấu tiếng Việt đặc trưng hoặc đ/Đ thì không phải tiếng Anh thuần
        if (clean.any { it in "ăâêôơưđáàảãạéèẻẽẹíìỉĩịóòỏõọúùủũụýỳỷỹỵ" }) return false
        // Phụ âm ngoại lai f, j, w, z (trừ khi đang gõ Telex w ở âm tiết Việt)
        if (clean.any { it in "fjz" } && clean.length >= 2) return true
        return false
    }

    fun isLikelyNonVietnamese(word: String): Boolean = isEnglishWord(word)

    fun processKey(currentWord: String, key: String): String {
        if (key.length != 1) return currentWord + key
        val ch = key[0]
        val lower = ch.lowercaseChar()

        if (currentWord.isEmpty()) return key

        val lowerWord = currentWord.lowercase()
        val hasVietnameseMark = lowerWord.any { it in "ăâêôơưđáàảãạéèẻẽẹíìỉĩịóòỏõọúùủũụýỳỷỹỵ" }

        // Nếu từ đã là tiếng Anh hoặc đang gõ tiền tố của từ tiếng Anh (ví dụ: si -> siz -> size)
        if (isEnglishWord(currentWord)) {
            return currentWord + ch
        }
        val candidateLower = lowerWord + lower
        // Chỉ bỏ qua dấu Telex khi đang gõ tiền tố tiếng Anh không mơ hồ (ví dụ: 'si' + 'z' -> 'siz' cho 'size'),
        // KHÔNG chặn các từ tiếng Việt phổ biến như 'cos' ('có'), 'cor' ('cỏ'), 'mas' ('má')...
        val isUnambiguousEnglishPrefix = !hasVietnameseMark && (
            candidateLower == "siz" ||
            candidateLower.length >= 4 && englishWords.any { it.startsWith(candidateLower) }
        )
        if (isUnambiguousEnglishPrefix) {
            return currentWord + ch
        }

        // dd -> đ (hỗ trợ cả ngay sau 'd' lẫn khi đã gõ dấu mũ/thanh như 'dôd' -> 'đô')
        if (lower == 'd') {
            if (currentWord.last().lowercaseChar() == 'd') {
                val isUpper = currentWord.last().isUpperCase()
                return currentWord.dropLast(1) + if (isUpper) 'Đ' else 'đ'
            }
            if (currentWord.length >= 2 &&
                currentWord[0].lowercaseChar() == 'd' &&
                currentWord.substring(1).all { isVowel(it) }
            ) {
                val isUpper = currentWord[0].isUpperCase()
                return (if (isUpper) "Đ" else "đ") + currentWord.substring(1)
            }
        }

        // Xử lý phím 'w': ưu tiên từ trái qua phải (ươ, ư, ơ, ă) và hỗ trợ hoàn tác (aww/oww/uww)
        if (lower == 'w') {
            // 1. Cụm uo / ưo / uơ -> ươ (hỗ trợ cả dduwowcj / DDUWOWCJ, duocw -> được, nuocw -> nước)
            for (i in 0 until currentWord.length - 1) {
                val (rawB1, t1) = splitVowel(currentWord[i])
                val (rawB2, t2) = splitVowel(currentWord[i + 1])
                val b1 = rawB1.lowercaseChar()
                val b2 = rawB2.lowercaseChar()
                val isUorUHorn = b1 == 'u' || b1 == 'ư'
                val isOorOHorn = b2 == 'o' || b2 == 'ơ'
                if (isUorUHorn && isOorOHorn && !(b1 == 'ư' && b2 == 'ơ')) {
                    val tone = if (t1 != 0) t1 else t2
                    val uChar = if (currentWord[i].isUpperCase()) 'Ư' else 'ư'
                    val oChar = if (currentWord[i + 1].isUpperCase()) 'Ơ' else 'ơ'
                    return currentWord.substring(0, i) +
                        applyTone(uChar, 0) +
                        applyTone(oChar, tone) +
                        currentWord.substring(i + 2)
                }
            }

            // 2. Nguyên âm đầu tiên từ trái sang phải có thể nhận móc/trăng (a -> ă, o -> ơ, u -> ư)
            val firstUnmarkedIdx = currentWord.indices.firstOrNull { idx ->
                val b = getBaseVowel(currentWord[idx]).lowercaseChar()
                b == 'a' || b == 'o' || b == 'u'
            }
            if (firstUnmarkedIdx != null) {
                val (base, tone) = splitVowel(currentWord[firstUnmarkedIdx])
                val target = when (base.lowercaseChar()) {
                    'a' -> breveMap[base]
                    'o', 'u' -> hornMap[base]
                    else -> null
                }
                if (target != null) {
                    return currentWord.substring(0, firstUnmarkedIdx) +
                        applyTone(target, tone) +
                        currentWord.substring(firstUnmarkedIdx + 1)
                }
            }

            // 3. Hoàn tác dấu trăng/móc nếu bấm 'w' lần nữa (aww -> aw, oww -> ow, uww -> uw)
            val firstMarkedIdx = currentWord.indices.firstOrNull { idx ->
                val b = getBaseVowel(currentWord[idx]).lowercaseChar()
                b == 'ă' || b == 'ơ' || b == 'ư'
            }
            if (firstMarkedIdx != null) {
                val (base, tone) = splitVowel(currentWord[firstMarkedIdx])
                val reverted = undoBreveMap[base] ?: undoHornMap[base]
                if (reverted != null) {
                    return currentWord.substring(0, firstMarkedIdx) +
                        applyTone(reverted, tone) +
                        currentWord.substring(firstMarkedIdx + 1) +
                        ch
                }
            }

            return currentWord + ch
        }

        // Xử lý mũ a/e/o (ưu tiên từ trái qua phải trong âm tiết) và hỗ trợ hoàn tác (aaa/eee/ooo)
        if (lower in listOf('a', 'e', 'o')) {
            val targetIdx = currentWord.indices.firstOrNull { idx ->
                getBaseVowel(currentWord[idx]).lowercaseChar() == lower
            }
            if (targetIdx != null) {
                val between = currentWord.substring(targetIdx + 1)
                val hasOtherBaseVowel = between.any { isVowel(it) && getBaseVowel(it).lowercaseChar() != lower }
                if (!hasOtherBaseVowel && between.length <= 2) {
                    val (base, tone) = splitVowel(currentWord[targetIdx])
                    val target = circumflexMap[base]
                    if (target != null) {
                        return currentWord.substring(0, targetIdx) +
                            applyTone(target, tone) +
                            between
                    }
                }
            }

            // Hoàn tác mũ nếu bấm lặp lần 3 (aaa -> aa, eee -> ee, ooo -> oo)
            val markedChar = when (lower) {
                'a' -> 'â'
                'e' -> 'ê'
                'o' -> 'ô'
                else -> null
            }
            if (markedChar != null) {
                val markedIdx = currentWord.indices.firstOrNull { idx ->
                    getBaseVowel(currentWord[idx]).lowercaseChar() == markedChar
                }
                if (markedIdx != null) {
                    val between = currentWord.substring(markedIdx + 1)
                    val hasOtherBaseVowel = between.any { isVowel(it) && getBaseVowel(it).lowercaseChar() != markedChar }
                    if (!hasOtherBaseVowel && between.length <= 2) {
                        val (base, tone) = splitVowel(currentWord[markedIdx])
                        val reverted = undoCircumflexMap[base]
                        if (reverted != null) {
                            return currentWord.substring(0, markedIdx) +
                                applyTone(reverted, tone) +
                                between +
                                ch
                        }
                    }
                }
            }
        }

        // Dấu thanh s, f, r, x, j, z: áp dụng theo phím dấu nhấn cuối cùng (truyền thống)
        val tone = toneKeys[lower]
        if (tone != null) {
            val vowelPositions = currentWord.indices.filter { isVowel(currentWord[it]) }
            if (vowelPositions.isNotEmpty()) {
                val clearedWord = buildString {
                    for (i in currentWord.indices) {
                        val c = currentWord[i]
                        if (i in vowelPositions) {
                            val (b, _) = splitVowel(c)
                            append(applyTone(b, 0))
                        } else {
                            append(c)
                        }
                    }
                }
                val oldToneOnTarget = splitVowel(currentWord[pickTonePosition(currentWord, vowelPositions)]).second
                if (oldToneOnTarget == tone && tone != 0) {
                    return clearedWord + ch
                }
                if (tone == 0) {
                    val hasAnyTone = vowelPositions.any { splitVowel(currentWord[it]).second != 0 }
                    return if (hasAnyTone || currentWord.last().lowercaseChar() == 'z') {
                        clearedWord
                    } else {
                        currentWord + ch
                    }
                }
                val targetIdx = pickTraditionalTonePosition(clearedWord, vowelPositions)
                val (base, _) = splitVowel(clearedWord[targetIdx])
                val newChar = applyTone(base, tone)
                return clearedWord.substring(0, targetIdx) +
                    newChar +
                    clearedWord.substring(targetIdx + 1)
            }
        }

        return currentWord + ch
    }

    private fun pickTonePosition(word: String, positions: List<Int>): Int =
        pickTraditionalTonePosition(word, positions)

    private fun pickTraditionalTonePosition(word: String, positions: List<Int>): Int {
        if (positions.size == 1) return positions[0]

        val special = positions.lastOrNull {
            val c = word[it].lowercaseChar()
            c in "âấầẩẫậêếềểễệôốồổỗộăắằẳẵặơớờởỡợưứừửữự"
        }
        if (special != null) return special

        val filtered = positions.filterNot { idx ->
            val prev = if (idx > 0) word[idx - 1].lowercaseChar() else ' '
            val cur = getBaseVowel(word[idx]).lowercaseChar()
            (prev == 'q' && cur == 'u') || (prev == 'g' && cur == 'i' && positions.size > 1)
        }
        val active = if (filtered.isNotEmpty()) filtered else positions
        if (active.size == 1) return active[0]

        val hasTrailingConsonant = active.last() + 1 < word.length && !isVowel(word[active.last() + 1])
        val firstBase = getBaseVowel(word[active[0]]).lowercaseChar()
        val secondBase = getBaseVowel(word[active[1]]).lowercaseChar()

        if (hasTrailingConsonant) {
            return if (active.size >= 3) active[1] else active[active.size - 1]
        }

        if ((firstBase == 'o' && secondBase in listOf('a', 'e')) ||
            (firstBase == 'u' && secondBase == 'y')
        ) {
            return active[1]
        }

        return active[0]
    }

    private fun isVowel(c: Char): Boolean {
        val lc = c.lowercaseChar()
        return vowelTable.any { lc in it }
    }

    private fun getBaseVowel(c: Char): Char {
        val isUpper = c.isUpperCase()
        val lc = c.lowercaseChar()
        for (row in vowelTable) {
            if (lc in row) {
                return if (isUpper) row[0].uppercaseChar() else row[0]
            }
        }
        return c
    }

    private fun splitVowel(c: Char): Pair<Char, Int> {
        val isUpper = c.isUpperCase()
        val lc = c.lowercaseChar()
        for (row in vowelTable) {
            val idx = row.indexOf(lc)
            if (idx >= 0) {
                val base = if (isUpper) row[0].uppercaseChar() else row[0]
                return base to idx
            }
        }
        return c to 0
    }

    private fun applyTone(base: Char, tone: Int): Char {
        val isUpper = base.isUpperCase()
        val lc = base.lowercaseChar()
        for (row in vowelTable) {
            if (row[0] == lc) {
                val res = row[tone.coerceIn(0, 5)]
                return if (isUpper) res.uppercaseChar() else res
            }
        }
        return base
    }
}
