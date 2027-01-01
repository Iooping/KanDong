package com.josh.kandong

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// ---------------- History (v0.5) ----------------
// Tester feedback: "create a history for Kandong" + space-conscious UI.
// Pure logic (grouping / filtering / stats / dedupe) lives here so
// it is unit-testable without Android. Records are enriched at scan
// time (word + pinyin/zhuyin/meaning snapshot) so History renders
// instantly without waiting for the dictionary to load, and old
// v0.1-v0.4 records (text/at/source only) migrate in Store.

/** Max stored scans; oldest drop off. ~500 compact rows is plenty
 *  and keeps the JSON state file small. */
const val HISTORY_CAP = 500

/** Legacy (v0.5/v0.6) consecutive-repeat window. v0.7 supersedes
 *  it: the same characters NEVER duplicate — rescanning moves the
 *  existing entry to the top (see [insertHistory]). Kept for the
 *  legacy helper/tests. */
const val HISTORY_DEDUPE_MS = 10 * 60 * 1000L

/**
 * Identity of a history entry (v0.7, Tester feedback: "history is not
 * duplicating. Same characters should move up to the history once
 * it's selected once more"): normalized recognized text —
 * whitespace/punctuation-insensitive so OCR spacing jitter of the
 * same line is still the same entry. Word is NOT part of the key:
 * legacy records have no word snapshot, and the same line must
 * match its enriched twin.
 */
fun historyKey(text: String): String =
    text.filter { !it.isWhitespace() && it !in "，。！？、；：「」『』（）·…—,.!?;:()\"'" }
        .lowercase()

fun historyKeyOf(r: ScanRecord): String = historyKey(r.text)

enum class HistoryFilter { ALL, SAVED, VERTICAL, PHOTO }

enum class HistoryGroup(val label: String) {
    TODAY("今天 Today"), YESTERDAY("昨天 Yesterday"),
    THIS_WEEK("本週 This week"), OLDER("更早 Older")
}

data class HistoryStats(
    val total: Int, val uniqueWords: Int,
    val savedCount: Int, val activeDays: Int, val streakDays: Int
)

/** Normalize legacy source strings ("camera"/"Photo"/"Gallery photo")
 *  to live/photo/gallery. */
fun normalizeSource(raw: String): String = when {
    raw.equals("gallery", true) || raw.contains("gallery", true) -> "gallery"
    raw.equals("photo", true) || raw.contains("photo", true) -> "photo"
    else -> "live"
}

fun sourceLabel(source: String): String = when (normalizeSource(source)) {
    "photo" -> "photo"; "gallery" -> "gallery"; else -> "live"
}

fun sourceGlyph(source: String): String = when (normalizeSource(source)) {
    "photo" -> "◉"; "gallery" -> "▦"; else -> "◎"
}

/** True when [next] is a consecutive repeat of [latest]. */
fun isConsecutiveDuplicate(
    latest: ScanRecord?, text: String, at: Long
): Boolean {
    if (latest == null) return false
    if (latest.text.trim() != text.trim()) return false
    val delta = at - latest.at
    return delta in 0..HISTORY_DEDUPE_MS
}

/**
 * Insert newest-first with NO duplicates (v0.7): if the same
 * characters already exist anywhere in history, that entry moves
 * to the top with the new timestamp/source, count+1, and enriched
 * fields refreshed (new non-blank wins, old snapshot kept as
 * fallback) — instead of a second row. New text inserts at top.
 * Capped at [cap] unique entries.
 */
fun insertHistory(
    history: List<ScanRecord>, record: ScanRecord,
    cap: Int = HISTORY_CAP
): List<ScanRecord> {
    if (record.text.isBlank()) return history
    val key = historyKeyOf(record)
    val existing = history.firstOrNull { historyKeyOf(it) == key }
    val merged = if (existing == null) record else record.copy(
        word = record.word.ifBlank { existing.word },
        pinyin = record.pinyin.ifBlank { existing.pinyin },
        zhuyin = record.zhuyin.ifBlank { existing.zhuyin },
        en = record.en.ifBlank { existing.en },
        count = existing.count + 1
    )
    val rest = if (existing == null) history
        else history.filter { historyKeyOf(it) != key }
    return (listOf(merged) + rest).take(cap)
}

/**
 * Merge duplicate entries already stored by older versions
 * (v0.7 load migration): one row per [historyKey], newest
 * timestamp/source wins, counts sum, enriched fields prefer the
 * newest non-blank. Result newest-first, capped.
 */
fun mergeHistoryDuplicates(
    records: List<ScanRecord>, cap: Int = HISTORY_CAP
): List<ScanRecord> {
    val byKey = LinkedHashMap<String, ScanRecord>()
    // Oldest first so newer records overwrite/merge on top.
    for (r in records.sortedBy { it.at }) {
        val key = historyKeyOf(r)
        if (key.isEmpty()) continue
        val prev = byKey[key]
        byKey[key] = if (prev == null) r else r.copy(
            word = r.word.ifBlank { prev.word },
            pinyin = r.pinyin.ifBlank { prev.pinyin },
            zhuyin = r.zhuyin.ifBlank { prev.zhuyin },
            en = r.en.ifBlank { prev.en },
            count = prev.count + r.count
        )
    }
    return byKey.values.sortedByDescending { it.at }.take(cap)
}

fun historyGroupOf(
    at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()
): HistoryGroup {
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val diff = ChronoUnit.DAYS.between(day, today)
    return when {
        diff <= 0L -> HistoryGroup.TODAY
        diff == 1L -> HistoryGroup.YESTERDAY
        diff <= 7L -> HistoryGroup.THIS_WEEK
        else -> HistoryGroup.OLDER
    }
}

/** Group newest-first records into date buckets, in bucket order,
 *  omitting empty buckets. Input order is preserved per bucket. */
fun groupHistory(
    records: List<ScanRecord>, now: Long,
    zone: ZoneId = ZoneId.systemDefault()
): List<Pair<HistoryGroup, List<ScanRecord>>> =
    HistoryGroup.values().mapNotNull { g ->
        val rows = records.filter { historyGroupOf(it.at, now, zone) == g }
        if (rows.isEmpty()) null else g to rows
    }

/** Search across text/word/pinyin (tone-insensitive)/zhuyin/meaning. */
fun historyMatches(r: ScanRecord, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (q in r.text || q in r.word || q in r.zhuyin) return true
    val lower = q.lowercase()
    if (lower in r.en.lowercase()) return true
    val nq = PinyinZhuyin.normalize(q)
    return nq.isNotEmpty() &&
        nq in PinyinZhuyin.normalize(r.pinyin)
}

fun filterHistory(
    records: List<ScanRecord>, filter: HistoryFilter,
    query: String, savedZh: Set<String>
): List<ScanRecord> = records.filter { r ->
    val byFilter = when (filter) {
        HistoryFilter.ALL -> true
        HistoryFilter.SAVED -> r.word in savedZh || r.text in savedZh
        HistoryFilter.VERTICAL -> r.vertical
        HistoryFilter.PHOTO -> normalizeSource(r.source) != "live"
    }
    byFilter && historyMatches(r, query)
}

fun historyStats(
    records: List<ScanRecord>, savedCount: Int, now: Long,
    zone: ZoneId = ZoneId.systemDefault()
): HistoryStats {
    val days = records.map {
        Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate()
    }.toSet()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    // Streak: consecutive days ending today (or yesterday, so the
    // streak does not read 0 before today's first scan).
    var cursor: LocalDate? = when {
        today in days -> today
        today.minusDays(1) in days -> today.minusDays(1)
        else -> null
    }
    var streak = 0
    while (cursor != null && cursor in days) {
        streak++; cursor = cursor.minusDays(1)
    }
    return HistoryStats(
        // v0.7: total scans counts rescans (merged count), while
        // the list itself holds one row per unique text.
        total = records.sumOf { it.count },
        uniqueWords = records.map { it.word.ifBlank { it.text } }
            .filter { it.isNotBlank() }.toSet().size,
        savedCount = savedCount,
        activeDays = days.size,
        streakDays = streak
    )
}
