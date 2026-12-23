package com.poohkids.calcime

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class ShortcutEntry(
    val key: String,
    val text: String,
    val imageUri: String? = null,
    val colorHex: String? = null
)

object ShortcutStore {
    private const val PREFS_NAME = "keyboard_tan_shortcuts_prefs"
    private const val KEY_CUSTOM_JSON = "custom_shortcuts_json"
    private const val IMAGE_DIR_NAME = "shortcut_images"

    fun loadCustomEntries(context: Context): Map<String, ShortcutEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CUSTOM_JSON, null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            val map = LinkedHashMap<String, ShortcutEntry>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val k = rawKey.trim().lowercase()
                if (k.isEmpty()) continue
                val item = json.opt(rawKey)
                if (item is JSONObject) {
                    val text = item.optString("text", "").trim()
                    val imageUri = item.optString("imageUri", "").trim().ifEmpty { null }
                    val colorHex = item.optString("colorHex", "").trim().ifEmpty { null }
                    if (text.isNotEmpty() || imageUri != null) {
                        map[k] = ShortcutEntry(key = k, text = text, imageUri = imageUri, colorHex = colorHex)
                    }
                } else {
                    val text = item?.toString()?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        map[k] = ShortcutEntry(key = k, text = text, imageUri = null)
                    }
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun loadCustom(context: Context): Map<String, String> {
        return loadCustomEntries(context).mapValues { it.value.text }
    }

    fun saveCustomEntries(context: Context, entries: Map<String, ShortcutEntry>) {
        val json = JSONObject()
        entries.forEach { (k, entry) ->
            val key = k.trim().lowercase()
            val text = entry.text.trim()
            val img = entry.imageUri?.trim()?.ifEmpty { null }
            if (key.isNotEmpty() && (text.isNotEmpty() || img != null)) {
                val obj = JSONObject()
                obj.put("text", text)
                if (img != null) obj.put("imageUri", img)
                if (!entry.colorHex.isNullOrBlank()) obj.put("colorHex", entry.colorHex)
                json.put(key, obj)
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_JSON, json.toString())
            .apply()
    }

    fun upsertEntry(
        context: Context,
        key: String,
        text: String,
        imageUri: String? = null,
        colorHex: String? = null
    ): Map<String, ShortcutEntry> {
        val current = loadCustomEntries(context).toMutableMap()
        val k = key.trim().lowercase()
        val t = text.trim()
        val img = imageUri?.trim()?.ifEmpty { null }
        val col = colorHex?.trim()?.ifEmpty { null }
        if (k.isNotEmpty() && (t.isNotEmpty() || img != null)) {
            current[k] = ShortcutEntry(key = k, text = t, imageUri = img, colorHex = col)
            saveCustomEntries(context, current)
        }
        return current
    }

    fun delete(context: Context, key: String): Map<String, ShortcutEntry> {
        val k = key.trim().lowercase()
        val current = loadCustomEntries(context).toMutableMap()
        current.remove(k)?.imageUri?.let { path ->
            deleteLocalImageIfOwned(context, path)
        }
        saveCustomEntries(context, current)
        return current
    }

    fun getAllMergedEntries(context: Context): Map<String, ShortcutEntry> {
        return loadCustomEntries(context)
    }

    fun getAllMerged(context: Context): Map<String, String> {
        return loadCustomEntries(context).mapValues { it.value.text }
    }

    fun importImageToLocal(context: Context, sourceUri: Uri, keyHint: String): String? {
        return try {
            val dir = File(context.filesDir, IMAGE_DIR_NAME).apply { mkdirs() }
            val safeKey = keyHint.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifEmpty { "item" }
            val outFile = File(dir, "${safeKey}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        } catch (_: Exception) {
            null
        }
    }

    private fun deleteLocalImageIfOwned(context: Context, path: String) {
        try {
            val dirPath = File(context.filesDir, IMAGE_DIR_NAME).absolutePath
            val target = File(path)
            if (target.absolutePath.startsWith(dirPath) && target.exists()) {
                target.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun exportBackupJson(context: Context): String {
        val entries = loadCustomEntries(context)
        val root = JSONObject()
        root.put("app", "Keyboard Tan")
        root.put("version", 1)
        val shortcutsObj = JSONObject()
        entries.forEach { (key, entry) ->
            val obj = JSONObject()
            obj.put("text", entry.text)
            if (!entry.imageUri.isNullOrBlank()) obj.put("imageUri", entry.imageUri)
            if (!entry.colorHex.isNullOrBlank()) obj.put("colorHex", entry.colorHex)
            shortcutsObj.put(key, obj)
        }
        root.put("shortcuts", shortcutsObj)
        return root.toString(2)
    }

    fun importBackupJson(context: Context, jsonText: String): Pair<Int, Map<String, ShortcutEntry>> {
        val root = JSONObject(jsonText)
        val shortcutsObj = root.optJSONObject("shortcuts") ?: root
        val current = loadCustomEntries(context).toMutableMap()
        var importedCount = 0
        val keys = shortcutsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next().trim().lowercase()
            if (k.isEmpty()) continue
            val value = shortcutsObj.opt(k)
            when (value) {
                is JSONObject -> {
                    val text = value.optString("text", "").trim()
                    val imageUri = value.optString("imageUri", "").trim().ifEmpty { null }
                    val colorHex = value.optString("colorHex", "").trim().ifEmpty { null }
                    if (text.isNotEmpty() || imageUri != null) {
                        current[k] = ShortcutEntry(
                            key = k,
                            text = text,
                            imageUri = imageUri,
                            colorHex = colorHex
                        )
                        importedCount++
                    }
                }
                is String -> {
                    val text = value.trim()
                    if (text.isNotEmpty()) {
                        current[k] = ShortcutEntry(key = k, text = text)
                        importedCount++
                    }
                }
            }
        }
        saveCustomEntries(context, current)
        return importedCount to current
    }
}
