package com.poohkids.calcime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import org.json.JSONArray

object ClipboardManagerStore {
    private const val PREFS_NAME = "keyboard_tan_clipboard_v1"
    private const val KEY_ITEMS = "items_json"
    private const val KEY_EMOJIS = "recent_emojis_json"
    private const val MAX_ITEMS = 25

    fun captureFromSystemClipboard(context: Context): List<String> {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        return if (text.isNotEmpty()) addItem(context, text) else loadItems(context)
    }

    fun addItem(context: Context, text: String): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return loadItems(context)
        val current = loadItems(context).toMutableList()
        current.remove(clean)
        current.add(0, clean)
        while (current.size > MAX_ITEMS) {
            current.removeAt(current.lastIndex)
        }
        saveItems(context, current)
        return current
    }

    fun copyToSystemClipboard(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Keyboard Tan", text))
        addItem(context, text)
    }

    fun loadItems(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) list.add(s)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadEmojis(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_EMOJIS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) list.add(s)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordEmoji(context: Context, emoji: String): List<String> {
        val clean = emoji.trim()
        if (clean.isEmpty()) return loadEmojis(context)
        val current = loadEmojis(context).toMutableList()
        current.remove(clean)
        current.add(0, clean)
        while (current.size > 32) current.removeAt(current.lastIndex)
        val arr = JSONArray()
        current.forEach { arr.put(it) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EMOJIS, arr.toString())
            .apply()
        return current
    }

    private fun saveItems(context: Context, items: List<String>) {
        val arr = JSONArray()
        items.take(MAX_ITEMS).forEach { arr.put(it) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
