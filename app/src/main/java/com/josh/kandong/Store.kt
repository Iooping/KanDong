package com.josh.kandong

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedWord(
    val zh: String, val pinyin: String, val zhuyin: String, val en: String,
    val note: String, val savedAt: Long
)

/**
 * One user-selected word (v0.5 enriched; selection-only
 * recording since v0.7 — legacy rows may be whole lines). [word]/[pinyin]/[zhuyin]/[en]
 * snapshot the first dictionary word at scan time so History
 * renders without the dictionary. Legacy v0.1-v0.4 records only
 * had text/at/source; those fields default empty and the UI
 * enriches from the dictionary when available. [source] is
 * live/photo/gallery; [vertical] marks 直式 column scans.
 */
data class ScanRecord(
    val text: String, val at: Long, val source: String,
    val word: String = "", val pinyin: String = "",
    val zhuyin: String = "", val en: String = "",
    val vertical: Boolean = false,
    /** v0.7: how many times this text was scanned. Rescans move
     *  the entry to the top and bump this instead of duplicating. */
    val count: Int = 1
) {
    /** Stable identity for lists/delete (timestamp + text). */
    val id: String get() = "$at|${text.hashCode()}"
}

/** Local persistence: saved words + scan history in app-private JSON. */
class Store(context: Context) {
    private val file = File(context.filesDir, "kandong-state.json")
    val saved = ArrayList<SavedWord>()
    val history = ArrayList<ScanRecord>()
    var spanLines = false  // calm mode v0.2: one line by default
    var calmDefaultApplied = false
    var darkMode: Boolean? = null  // null = follow system
    // v0.10 first-time demo: false until finished/skipped once.
    // Absent in older state files -> demo shows once after upgrade.
    var demoSeen = false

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
            demoSeen = root.optBoolean("demoSeen", false)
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
                    // v0.5 migration: old records lack the enriched
                    // fields; defaults keep them, nothing is dropped.
                    history.add(ScanRecord(
                        o.getString("text"), o.optLong("at"),
                        normalizeSource(o.optString("source", "live")),
                        o.optString("word"), o.optString("pinyin"),
                        o.optString("zhuyin"), o.optString("en"),
                        o.optBoolean("vertical", false),
                        o.optInt("count", 1).coerceAtLeast(1)))
                }
            }
            // v0.7 migration: older versions could store the same
            // characters many times. Merge to one row per text
            // (newest on top, counts summed) and persist the merge.
            val merged = mergeHistoryDuplicates(history)
            if (merged.size != history.size) {
                history.clear(); history.addAll(merged); persist()
            } else {
                history.clear(); history.addAll(merged)
            }
        }
    }

    fun persist() {
        runCatching {
            val root = JSONObject()
            root.put("spanLines", spanLines)
            root.put("calmDefaultApplied", calmDefaultApplied)
            darkMode?.let { root.put("darkMode", it) }
            root.put("demoSeen", demoSeen)
            root.put("saved", JSONArray().apply {
                saved.forEach { w -> put(JSONObject()
                    .put("zh", w.zh).put("pinyin", w.pinyin)
                    .put("zhuyin", w.zhuyin).put("en", w.en)
                    .put("note", w.note).put("savedAt", w.savedAt)) }
            })
            root.put("history", JSONArray().apply {
                history.take(HISTORY_CAP).forEach { h -> put(JSONObject()
                    .put("text", h.text).put("at", h.at)
                    .put("source", h.source).put("word", h.word)
                    .put("pinyin", h.pinyin).put("zhuyin", h.zhuyin)
                    .put("en", h.en).put("vertical", h.vertical)
                    .put("count", h.count)) }
            })
            file.writeText(root.toString())
        }
    }

    fun saveWord(w: SavedWord): Boolean {
        if (saved.any { it.zh == w.zh }) return false
        saved.add(0, w); persist(); return true
    }

    fun removeWord(zh: String) { saved.removeAll { it.zh == zh }; persist() }

    /**
     * Record one USER-SELECTED word (the tester correction: scanning
     * never auto-records; only tapping a scanned chip calls this,
     * re-taps included). Same characters never duplicate — the
     * existing entry moves to the top with count+1. Returns the
     * entry's new count (0 when blank) for UI feedback.
     */
    fun addHistory(
        text: String, source: String, entry: DictEntry? = null,
        vertical: Boolean = false, at: Long = System.currentTimeMillis()
    ): Int {
        val t = text.trim()
        if (t.isEmpty()) return 0
        val record = ScanRecord(
            t, at, normalizeSource(source),
            entry?.zh.orEmpty(), entry?.pinyin.orEmpty(),
            entry?.zhuyin.orEmpty(), entry?.en.orEmpty(), vertical)
        val next = insertHistory(history, record)
        history.clear(); history.addAll(next); persist()
        return history.firstOrNull()?.count ?: 0
    }

    fun deleteHistory(id: String) {
        if (history.removeAll { it.id == id }) persist()
    }

    fun clearHistory() {
        if (history.isNotEmpty()) { history.clear(); persist() }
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

    /** Export full scan history as JSON (share/copy from History). */
    fun exportHistoryJson(): String {
        val arr = JSONArray()
        history.forEach { h -> arr.put(JSONObject()
            .put("text", h.text).put("word", h.word)
            .put("pinyin", h.pinyin).put("zhuyin", h.zhuyin)
            .put("en", h.en).put("source", h.source)
            .put("vertical", h.vertical).put("at", h.at)
                .put("count", h.count)) }
        return JSONObject().put("app", "KanDong 看懂")
            .put("history", arr).toString(2)
    }
}
