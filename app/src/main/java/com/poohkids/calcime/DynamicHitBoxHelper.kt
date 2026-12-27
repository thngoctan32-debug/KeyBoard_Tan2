package com.poohkids.calcime

/**
 * Bộ hỗ trợ mở rộng ranh giới chạm động (iOS-style dynamic hit-box).
 * Khi người dùng chạm gần mép/khe giữa 2 phím, cộng thêm một lượng bias nhẹ
 * cho các phím có xác suất xuất hiện tiếp theo cao trong tiếng Việt / Telex.
 */
object DynamicHitBoxHelper {
    private val initialConsonants = setOf("h", "c", "k", "t", "m", "n", "d", "g", "l", "b", "s", "v", "p", "r")
    private val vowels = setOf("a", "e", "i", "o", "u", "y")
    private val telexToneKeys = setOf("s", "f", "r", "x", "j", "w")
    private val telexCircumflexKeys = setOf("a", "e", "o")

    /**
     * Trả về tập ký tự nên được ưu tiên nhẹ ở vùng biên dựa trên từ đang gõ.
     */
    fun getLikelyNextKeys(currentWord: String): Set<String> {
        val clean = currentWord.trim().lowercase()
        if (clean.isEmpty()) return initialConsonants

        val last = clean.last()
        val baseSet = mutableSetOf<String>()

        // Nếu ký tự cuối là phụ âm -> ưu tiên nguyên âm đi kèm
        if (last.toString() in initialConsonants || last in setOf('q', 'x')) {
            baseSet.addAll(vowels)
        }

        // Nếu đã có nguyên âm trong từ -> ưu tiên nhẹ phím dấu Telex và âm đôi
        val hasVowel = clean.any { it in "aăâeêioôơuưyáàảãạắằẳẵặấầẩẫậéèẻẽẹếềểễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ" }
        if (hasVowel) {
            baseSet.addAll(telexToneKeys)
            baseSet.addAll(telexCircumflexKeys)
            baseSet.addAll(setOf("n", "g", "m", "c", "t", "p", "h", "i", "u"))
        }

        // Trường hợp phụ âm đầu đặc biệt
        if (clean.endsWith("q")) baseSet.add("u")
        if (clean.endsWith("g")) baseSet.addAll(setOf("i", "h", "a", "o", "u", "e"))
        if (clean.endsWith("c") || clean.endsWith("n") || clean.endsWith("t") || clean.endsWith("p")) {
            baseSet.add("h")
        }

        return baseSet
    }

    /**
     * Hệ số nhân khoảng cách hiệu dụng (nhỏ hơn 1.0 = mở rộng vùng chạm ngầm).
     * Chỉ dùng mức nhẹ (0.88f) khi bật chế độ vùng biên để không "cướp" phím khi bấm trúng tâm.
     */
    fun getDistanceMultiplier(currentWord: String, candidateKey: String, enabled: Boolean): Float {
        if (!enabled) return 1.0f
        val k = candidateKey.lowercase()
        return if (k in getLikelyNextKeys(currentWord)) 0.88f else 1.0f
    }
}
