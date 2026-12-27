package com.poohkids.calcime

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object TypingTelemetryLogger {
    private const val FILE_NAME = "typing_telemetry_log.jsonl"
    private const val MAX_LINES = 5000
    private const val WINDOW_MS = 7L * 24L * 60L * 60L * 1000L

    fun recordEvent(
        context: Context,
        eventType: String,
        rawInput: String = "",
        committedOutput: String = "",
        prevWord: String? = null,
        extra: Map<String, Any?> = emptyMap()
    ) {
        try {
            val now = System.currentTimeMillis()
            val obj = JSONObject().apply {
                put("ts", now)
                put("event", eventType)
                put("raw", rawInput.take(64))
                put("out", committedOutput.take(64))
                if (!prevWord.isNullOrBlank()) put("prev", prevWord.take(32))
                for ((k, v) in extra) {
                    put(k, v ?: JSONObject.NULL)
                }
            }
            val file = logFile(context)
            file.parentFile?.mkdirs()
            file.appendText(obj.toString() + "\n")
            trimIfNeeded(file, now)
        } catch (_: Throwable) {
        }
    }

    fun exportSummaryJson(context: Context): String {
        val file = logFile(context)
        if (!file.exists()) {
            return JSONObject().apply {
                put("generated_at", System.currentTimeMillis())
                put("window_days", 7)
                put("total_events", 0)
                put("counts_by_event", JSONObject())
                put("top_corrections", JSONArray())
                put("top_rejections", JSONArray())
            }.toString(2)
        }
        val now = System.currentTimeMillis()
        val counts = mutableMapOf<String, Int>()
        val corrections = mutableMapOf<String, Int>()
        val rejections = mutableMapOf<String, Int>()
        var total = 0

        file.readLines().forEach { line ->
            if (line.isBlank()) return@forEach
            try {
                val obj = JSONObject(line)
                val ts = obj.optLong("ts", 0L)
                if (now - ts > WINDOW_MS) return@forEach
                total++
                val ev = obj.optString("event", "unknown")
                counts[ev] = (counts[ev] ?: 0) + 1
                val raw = obj.optString("raw", "")
                val out = obj.optString("out", "")
                if (ev == "autocorrect" && raw.isNotBlank() && out.isNotBlank() && raw != out) {
                    val key = "$raw -> $out"
                    corrections[key] = (corrections[key] ?: 0) + 1
                }
                if (ev == "backspace_reject" && raw.isNotBlank()) {
                    rejections[raw] = (rejections[raw] ?: 0) + 1
                }
            } catch (_: Throwable) {
            }
        }

        val countsObj = JSONObject()
        counts.entries.sortedByDescending { it.value }.forEach { countsObj.put(it.key, it.value) }

        fun topArray(map: Map<String, Int>): JSONArray {
            val arr = JSONArray()
            map.entries.sortedByDescending { it.value }.take(30).forEach { (k, v) ->
                arr.put(JSONObject().put("item", k).put("count", v))
            }
            return arr
        }

        return JSONObject().apply {
            put("generated_at", now)
            put("window_days", 7)
            put("total_events", total)
            put("counts_by_event", countsObj)
            put("top_corrections", topArray(corrections))
            put("top_rejections", topArray(rejections))
        }.toString(2)
    }

    fun writeExportFile(context: Context): File? {
        return try {
            val outDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "telemetry")
            outDir.mkdirs()
            val outFile = File(outDir, "keyboard_tan_7d_summary.json")
            outFile.writeText(exportSummaryJson(context))
            outFile
        } catch (_: Throwable) {
            null
        }
    }

    fun clearLogs(context: Context) {
        try {
            val file = logFile(context)
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }

    private fun logFile(context: Context): File = File(context.filesDir, FILE_NAME)

    private fun trimIfNeeded(file: File, now: Long) {
        val lines = file.readLines()
        if (lines.size <= MAX_LINES) return
        val kept = lines.filter { line ->
            try {
                val ts = JSONObject(line).optLong("ts", now)
                now - ts <= WINDOW_MS
            } catch (_: Throwable) {
                false
            }
        }.takeLast(MAX_LINES)
        file.writeText(kept.joinToString("\n") + if (kept.isNotEmpty()) "\n" else "")
    }
}
