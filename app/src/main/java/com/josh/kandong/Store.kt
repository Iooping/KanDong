package com.josh.kandong

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedWord(
    val zh: String, val pinyin: String, val zhuyin: String, val en: String,
    val note: String, val savedAt: Long
)

data class ScanRecord(val text: String, val at: Long, val source: String)

/** Local persistence: saved words + scan history in app-private JSON. */
class Store(context: Context) {
    private val file = File(context.filesDir, "kandong-state.json")
    val saved = ArrayList<SavedWord>()
    val history = ArrayList<ScanRecord>()
    var spanLines = false  // calm mode v0.2: one line by default
    var calmDefaultApplied = false
    var darkMode: Boolean? = null  // null = follow system

    init { load() }

    private fun load() {
        runCatching {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            calmDefaultApplied = root.optBoolean("calmDefaultApplied", false)
            // v0.2 calm migration: v0.1 defaulted span-lines ON, which
            // flooded the screen. Force one-line once; after that the
            // user's own toggle choice is respected.
            spanLines = if (calmDefaultApplied)
                root.optBoolean("spanLines", false) else false
            calmDefaultApplied = true
            if (root.has("darkMode") && !root.isNull("darkMode"))
                darkMode = root.getBoolean("darkMode")
            root.optJSONArray("saved")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    saved.add(SavedWord(o.getString("zh"), o.optString("pinyin"),
                        o.optString("zhuyin"), o.optString("en"),
                        o.optString("note"), o.optLong("savedAt")))
                }
            }
            root.optJSONArray("history")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    history.add(ScanRecord(o.getString("text"), o.optLong("at"),
                        o.optString("source", "camera")))
                }
            }
        }
    }

    fun persist() {
        runCatching {
            val root = JSONObject()
            root.put("spanLines", spanLines)
            root.put("calmDefaultApplied", calmDefaultApplied)
            darkMode?.let { root.put("darkMode", it) }
            root.put("saved", JSONArray().apply {
                saved.forEach { w -> put(JSONObject()
                    .put("zh", w.zh).put("pinyin", w.pinyin)
                    .put("zhuyin", w.zhuyin).put("en", w.en)
                    .put("note", w.note).put("savedAt", w.savedAt)) }
            })
            root.put("history", JSONArray().apply {
                history.take(200).forEach { h -> put(JSONObject()
                    .put("text", h.text).put("at", h.at).put("source", h.source)) }
            })
            file.writeText(root.toString())
        }
    }

    fun saveWord(w: SavedWord): Boolean {
        if (saved.any { it.zh == w.zh }) return false
        saved.add(0, w); persist(); return true
    }

    fun removeWord(zh: String) { saved.removeAll { it.zh == zh }; persist() }

    fun addHistory(text: String, source: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (history.firstOrNull()?.text == t) return
        history.add(0, ScanRecord(t, System.currentTimeMillis(), source))
        while (history.size > 200) history.removeAt(history.lastIndex)
        persist()
    }

    /**
     * Export saved words in XueDong custom-phrase shape
     * ({zh,pinyin,zhuyin,en,note}) so they can be imported there.
     */
    fun exportJson(): String {
        val arr = JSONArray()
        saved.forEach { w -> arr.put(JSONObject()
            .put("zh", w.zh).put("pinyin", w.pinyin).put("zhuyin", w.zhuyin)
            .put("en", w.en).put("note", w.note)) }
        return JSONObject().put("app", "KanDong 看懂")
            .put("customPhrases", arr).toString(2)
    }
}
