package com.poohkids.calcime

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AiKeyboardHelper {
    const val DEFAULT_MODEL = "gemini-2.5-flash-lite"
    const val DEFAULT_TEMPERATURE = 0.15

    private const val SYSTEM_PROMPT =
        "Bạn là lõi xử lý ngôn ngữ của bàn phím tiếng Việt thông minh (Keyboard Tan).\n" +
        "Nhiệm vụ: Khôi phục dấu tiếng Việt, sửa lỗi gõ phím (Telex/VNI), lỗi chính tả và tối ưu câu chữ từ dữ liệu đầu vào thô của người dùng.\n" +
        "Quy tắc bắt buộc:\n" +
        "1. Chỉ trả về DUY NHẤT chuỗi văn bản kết quả cuối cùng.\n" +
        "2. Tuyệt đối KHÔNG thêm lời chào, giải thích, dấu ngoặc kép bao quanh hay định dạng Markdown.\n" +
        "3. Giữ nguyên ý nghĩa gốc, đại từ nhân xưng, từ lóng phổ biến, tên riêng, số liệu và các thuật ngữ tiếng Anh chuyên ngành.\n" +
        "4. Tự động điều chỉnh dấu câu (chấm, phẩy, hỏi) cho mạch lạc dựa trên ngữ cảnh, nhưng giữ nguyên sắc thái (thân mật hoặc trang trọng) của câu gốc.\n" +
        "5. Nếu văn bản đầu vào chỉ là ký tự vô nghĩa hoặc không thể đoán được ý định, hãy giữ nguyên văn bản gốc."

    suspend fun polishText(
        rawText: String,
        apiKey: String,
        model: String = DEFAULT_MODEL,
        temperature: Double = DEFAULT_TEMPERATURE,
        timeoutMs: Int = 1000
    ): String = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || apiKey.isBlank()) return@withContext rawText

        try {
            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
            }

            val payload = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT))
                    )
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", trimmed))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", temperature)
                        put("maxOutputTokens", 128)
                    }
                )
            }

            conn.outputStream.use { out ->
                out.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext rawText
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val root = JSONObject(body)
            val result = root
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text", "")
                ?.trim()
                ?.removeSurrounding("\"")
                ?.trim()

            if (!result.isNullOrBlank()) result else rawText
        } catch (_: Exception) {
            rawText
        }
    }
}
