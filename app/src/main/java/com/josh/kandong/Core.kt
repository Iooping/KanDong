package com.josh.kandong

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import org.json.JSONObject

data class DictEntry(val zh: String, val pinyinNum: String, val defs: String) {
    // v0.4: cached — panel recomposes/accesses these repeatedly and
    // the old getters re-split defs + re-ran a Regex every access.
    val pinyin: String by lazy { PinyinZhuyin.pinyin(pinyinNum) }
    val zhuyin: String by lazy { PinyinZhuyin.zhuyin(pinyinNum) }
    val en: String by lazy { defs.split("/").map { it.trim() }
        .firstOrNull { it.isNotEmpty() && !it.startsWith("CL:") }.orEmpty() }
    /** Measure words from CC-CEDICT CL:個|个[ge4] notation, Traditional only. */
    val measureWords: List<String> by lazy {
        CL_REGEX.find(defs)?.groupValues?.get(1)
            ?.split(",")?.map { it.substringBefore("|").substringBefore("[").trim() }
            ?.filter { it.isNotEmpty() } ?: emptyList()
    }
    val allDefs: String by lazy { defs.split("/")
        .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("CL:") }
        .joinToString("; ") }
    companion object { private val CL_REGEX = Regex("""CL:([^/]+)""") }
}

object PinyinZhuyin {
    private val initials = listOf(
        "zh" to "ㄓ", "ch" to "ㄔ", "sh" to "ㄕ", "b" to "ㄅ", "p" to "ㄆ", "m" to "ㄇ",
        "f" to "ㄈ", "d" to "ㄉ", "t" to "ㄊ", "n" to "ㄋ", "l" to "ㄌ", "g" to "ㄍ",
        "k" to "ㄎ", "h" to "ㄏ", "j" to "ㄐ", "q" to "ㄑ", "x" to "ㄒ", "r" to "ㄖ",
        "z" to "ㄗ", "c" to "ㄘ", "s" to "ㄙ"
    )
    private val finals = mapOf(
        "a" to "ㄚ", "ai" to "ㄞ", "an" to "ㄢ", "ang" to "ㄤ", "ao" to "ㄠ", "e" to "ㄜ",
        "ei" to "ㄟ", "en" to "ㄣ", "eng" to "ㄥ", "er" to "ㄦ", "i" to "ㄧ", "ia" to "ㄧㄚ",
        "ian" to "ㄧㄢ", "iang" to "ㄧㄤ", "iao" to "ㄧㄠ", "ie" to "ㄧㄝ", "in" to "ㄧㄣ",
        "ing" to "ㄧㄥ", "iong" to "ㄩㄥ", "iu" to "ㄧㄡ", "o" to "ㄛ", "ong" to "ㄨㄥ",
        "ou" to "ㄡ", "u" to "ㄨ", "ua" to "ㄨㄚ", "uai" to "ㄨㄞ", "uan" to "ㄨㄢ",
        "uang" to "ㄨㄤ", "ue" to "ㄩㄝ", "ui" to "ㄨㄟ", "un" to "ㄨㄣ", "uo" to "ㄨㄛ",
        "ueng" to "ㄨㄥ", "v" to "ㄩ", "ve" to "ㄩㄝ", "van" to "ㄩㄢ", "vn" to "ㄩㄣ"
    )
    private val syllable = Regex("^([A-Za-z:]+)([1-5])?$")

    fun zhuyinSyllable(s: String): String {
        val m = syllable.matchEntire(s) ?: return s
        var body = m.groupValues[1].lowercase().replace("u:", "v")
        val tone = m.groupValues[2].ifEmpty { "5" }
        var init = ""
        for ((p, z) in initials) if (body.startsWith(p)) { init = z; body = body.drop(p.length); break }
        if (init.isEmpty()) {
            if (body.startsWith("y")) {
                val rest = body.drop(1)
                body = when (rest) {
                    "i", "in", "ing" -> rest; "u" -> "v"; "ue" -> "ve"; "uan" -> "van"
                    "un" -> "vn"; "ong" -> "iong"; "ou" -> "iu"
                    else -> if (rest.firstOrNull() in listOf('a', 'e', 'o')) "i$rest" else rest
                }
            } else if (body.startsWith("w")) {
                val rest = body.drop(1)
                body = when (rest) { "u" -> "u"; "ei" -> "ui"; "en" -> "un"; "eng" -> "ueng"; else -> "u$rest" }
            }
        }
        if (init in listOf("ㄐ", "ㄑ", "ㄒ") && body.startsWith("u")) body = "v" + body.drop(1)
        val fin = if (init in listOf("ㄓ", "ㄔ", "ㄕ", "ㄖ", "ㄗ", "ㄘ", "ㄙ") && body == "i") ""
            else finals[body] ?: body
        return init + fin + when (tone) { "2" -> "ˊ"; "3" -> "ˇ"; "4" -> "ˋ"; "5" -> "˙"; else -> "" }
    }
    fun zhuyin(pinyinNum: String): String =
        pinyinNum.split(" ").filter { it.isNotBlank() }.joinToString(" ") { zhuyinSyllable(it) }

    private val toneMarks = mapOf(
        'a' to "āáǎàa", 'e' to "ēéěèe", 'i' to "īíǐìi",
        'o' to "ōóǒòo", 'u' to "ūúǔùu", 'v' to "ǖǘǚǜü"
    )
    fun pinyinSyllable(s: String): String {
        val m = syllable.matchEntire(s) ?: return s
        val body = m.groupValues[1].replace("u:", "v").replace("U:", "V")
        val tone = m.groupValues[2].ifEmpty { "5" }.toInt()
        val low = body.lowercase()
        var idx: Int? = null
        for (v in "aeo") if (v in low) { idx = low.indexOf(v); break }
        if (idx == null) idx = when {
            "iu" in low -> low.indexOf('u'); "ui" in low -> low.indexOf('i')
            else -> low.indexOfLast { it in "iuv" }.takeIf { it >= 0 }
        }
        if (idx == null) return body.replace("v", "ü")
        var rep = toneMarks.getValue(low[idx])[tone - 1].toString()
        if (body[idx].isUpperCase()) rep = rep.uppercase()
        return (body.substring(0, idx) + rep + body.substring(idx + 1))
            .replace("v", "ü").replace("V", "Ü")
    }
    fun pinyin(pinyinNum: String): String =
        pinyinNum.split(" ").filter { it.isNotBlank() }.joinToString(" ") { pinyinSyllable(it) }

    /** Normalize for search: strip tone marks/numbers/spaces. */
    fun normalize(s: String): String {
        val map = HashMap<Char, Char>()
        toneMarks.forEach { (base, marks) -> marks.forEach { map[it] = if (base == 'v') 'u' else base } }
        return s.lowercase().map { map[it] ?: it }.joinToString("")
            .replace(Regex("[^a-z]"), "")
    }
}

class Dictionary {
    val entries = ArrayList<DictEntry>(130000)
    private val byZh = HashMap<String, DictEntry>()
    // v0.4: LRU caches — live OCR repeats the same text many times;
    // never re-segment / re-lookup unchanged text.
    private val segmentCache = object : LinkedHashMap<String, List<Token>>(
        64, 0.75f, true) {
        override fun removeEldestEntry(
            e: MutableMap.MutableEntry<String, List<Token>>) = size > 64
    }
    fun segmentCached(text: String): List<Token> =
        synchronized(segmentCache) {
            segmentCache.getOrPut(text) { segmentTokens(this, text) }
        }
    @Volatile var loaded = false

    fun load(input: InputStream) {
        BufferedReader(InputStreamReader(GZIPInputStream(input), Charsets.UTF_8)).use { r ->
            var line = r.readLine()
            while (line != null) {
                val p = line.split("\t", limit = 3)
                if (p.size == 3) {
                    val e = DictEntry(p[0], p[1], p[2]); entries.add(e)
                    if (!byZh.containsKey(e.zh)) byZh[e.zh] = e
                }
                line = r.readLine()
            }
        }
        loaded = true
    }
    fun lookup(zh: String): DictEntry? = byZh[zh]
    fun search(query: String, limit: Int = 40): List<DictEntry> {
        val q = query.trim(); if (q.isEmpty() || !loaded) return emptyList()
        val hasHan = q.any { it in '\u4e00'..'\u9fff' }
        val nq = PinyinZhuyin.normalize(q)
        val scored = ArrayList<Pair<Int, DictEntry>>()
        for (e in entries) {
            val score = when {
                hasHan && e.zh == q -> 0
                hasHan && e.zh.startsWith(q) -> 1
                hasHan && q in e.zh -> 2
                !hasHan && PinyinZhuyin.normalize(e.pinyinNum) == nq && nq.isNotEmpty() -> 1
                !hasHan && e.defs.lowercase().split("/").any { it.trim() == q.lowercase() } -> 1
                !hasHan && nq.length >= 3 && PinyinZhuyin.normalize(e.pinyinNum).startsWith(nq) -> 3
                !hasHan && q.lowercase() in e.defs.lowercase() -> 4
                else -> -1
            }
            if (score >= 0) scored.add(score to e)
            if (scored.size > 4000) break
        }
        return scored.sortedWith(compareBy({ it.first }, { it.second.zh.length }))
            .take(limit).map { it.second }
    }
    /** Greedy longest-match segmentation for tap-to-lookup. */
    fun segment(text: String): List<DictEntry> {
        val out = ArrayList<DictEntry>(); var i = 0
        while (i < text.length) {
            var hit: DictEntry? = null; var hitLen = 0
            for (j in minOf(text.length, i + 6) downTo i + 1) {
                val e = byZh[text.substring(i, j)]
                if (e != null) { hit = e; hitLen = j - i; break }
            }
            if (hit != null) { out.add(hit); i += hitLen } else i++
        }
        return out
    }
    /** Enrich a user phrase offline: pinyin/zhuyin/gloss from dictionary. */
    fun enrich(zh: String): Triple<String, String, String> {
        val clean = zh.trim().trimEnd('？', '！', '。', '?', '!')
        lookup(clean)?.let { return Triple(it.pinyin, it.zhuyin, it.en) }
        val parts = segment(clean)
        if (parts.isEmpty()) return Triple("", "", "")
        return Triple(
            parts.joinToString(" ") { it.pinyin },
            parts.joinToString(" ") { it.zhuyin },
            parts.joinToString(" · ") { it.en }
        )
    }
}


/** Example sentence + usage note for a word (bundled, never invented). */
data class WordExample(
    val zh: String, val source: String,
    val exampleZh: String, val examplePinyin: String, val exampleEn: String,
    val usage: String
)

class Examples {
    private val byZh = HashMap<String, WordExample>()
    private val forWordCache = HashMap<String, WordExample?>()
    private val corpus = ArrayList<Triple<String, String, String>>()
    @Volatile var loaded = false

    fun load(json: String) {
        val root = JSONObject(json)
        val entries = root.optJSONArray("entries")
        if (entries != null) for (i in 0 until entries.length()) {
            val e = entries.getJSONObject(i)
            byZh[e.getString("zh")] = WordExample(
                e.getString("zh"), e.optString("source"),
                e.optString("exampleZh"), e.optString("examplePinyin"),
                e.optString("exampleEn"), e.optString("usage"))
        }
        val corp = root.optJSONArray("corpus")
        if (corp != null) for (i in 0 until corp.length()) {
            val c = corp.getJSONObject(i)
            corpus.add(Triple(c.getString("zh"), c.optString("pinyin"),
                c.optString("en")))
        }
        loaded = true
    }

    /**
     * Best bundled example for [entry]: curated/saved entry first, then a
     * real phrase from the XueDong corpus containing the word. Null when
     * nothing bundled exists — the UI says so instead of faking one.
     */
    fun forWord(entry: DictEntry): WordExample? {
        if (forWordCache.containsKey(entry.zh)) return forWordCache[entry.zh]
        val result = forWordUncached(entry)
        forWordCache[entry.zh] = result
        return result
    }
    private fun forWordUncached(entry: DictEntry): WordExample? {
        byZh[entry.zh]?.let { if (it.exampleZh.isNotBlank()) return it }
        val hit = corpus.filter { entry.zh in it.first && it.first != entry.zh }
            .minByOrNull { it.first.length }
        if (hit != null) return WordExample(entry.zh, "phrasebook",
            hit.first, hit.second, hit.third,
            byZh[entry.zh]?.usage.orEmpty())
        return byZh[entry.zh]
    }

    /**
     * Usage/pattern note: bundled note if present, else derived honestly
     * from the CC-CEDICT gloss + measure-word data (labeled as pattern).
     */
    fun usageNote(entry: DictEntry, example: WordExample?): String {
        val parts = ArrayList<String>()
        if (entry.measureWords.isNotEmpty())
            parts.add("Measure word: " + entry.measureWords.joinToString(" / ") +
                " — e.g. 一${entry.measureWords.first()}${entry.zh}")
        example?.usage?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        if (parts.isEmpty()) {
            val gloss = entry.en.lowercase()
            parts.add(when {
                gloss.startsWith("to ") ->
                    "Pattern: verb — subject + ${entry.zh} + object. " +
                    "(No bundled example yet for this word.)"
                entry.zh.length == 1 ->
                    "Single character — tap a longer word around it for a " +
                    "fuller meaning. (No bundled example yet.)"
                else ->
                    "No bundled example yet for this word — meaning above is " +
                    "from CC-CEDICT."
            })
        }
        return parts.joinToString("\n")
    }
}

/** One segmented token of recognized text (word or single character). */
data class Token(val text: String, val entry: DictEntry?)

/** Segment recognized text into tappable words; unknown chars stay single. */
fun segmentTokens(dict: Dictionary, text: String): List<Token> {
    val out = ArrayList<Token>()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c.isWhitespace() || c in "，。！？、；：「」『』（）,.!?;:()\"'") {
            out.add(Token(c.toString(), null)); i++; continue
        }
        var hit: DictEntry? = null; var hitLen = 0
        for (j in minOf(text.length, i + 6) downTo i + 1) {
            val e = dict.lookup(text.substring(i, j))
            if (e != null) { hit = e; hitLen = j - i; break }
        }
        if (hit != null) { out.add(Token(hit.zh, hit)); i += hitLen }
        else { out.add(Token(c.toString(), null)); i++ }
    }
    return out
}

// ---------------- Calm-mode OCR stabilization (v0.2) ----------------
// Tester feedback on v0.1: "its like over stimulating" — whole-page OCR flooding
// the SEEN area, panel changing every frame. These pure helpers make
// recognition calm: clean garble, require stability before display,
// and keep the selected word put until the user asks for a rescan.

private fun isCjk(c: Char): Boolean =
    c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿'

private val MULTI_SPACE = Regex(" +")
private val OCR_PUNCT = "，。！？、；：「」『』（）·…—"

/**
 * Strip OCR noise: keep CJK characters, common punctuation and digits;
 * drop Latin/other-script garble and symbols. Lines with too little
 * CJK (mostly noise) are rejected entirely. Single-line mode keeps
 * only the first surviving line; output is length-capped so the SEEN
 * area can never flood.
 */
fun cleanOcrText(raw: String, spanLines: Boolean): String {
    val lines = raw.lines().map { line ->
        line.filter { isCjk(it) || it in OCR_PUNCT || it.isDigit() || it == ' ' }
            .replace(MULTI_SPACE, " ").trim()
            .trim(' ', '，', '、', '；', '：')
    }.filter { line ->
        val cjk = line.count { isCjk(it) }
        val nonSpace = line.count { it != ' ' }
        cjk >= 1 && nonSpace > 0 && cjk.toFloat() / nonSpace >= 0.6f
    }
    val kept = if (spanLines) lines else lines.take(1)
    val joined = kept.joinToString("\n")
    val cap = if (spanLines) 240 else 80
    return if (joined.length <= cap) joined else joined.substring(0, cap)
}

/** Similarity 0..1 via Levenshtein distance (OCR jitter tolerance). */
fun textSimilarity(a: String, b: String): Float {
    if (a == b) return 1f
    if (a.isEmpty() || b.isEmpty()) return 0f
    val dp = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = dp[0]; dp[0] = i
        for (j in 1..b.length) {
            val tmp = dp[j]
            dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1,
                prev + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = tmp
        }
    }
    return 1f - dp[b.length].toFloat() / maxOf(a.length, b.length)
}

/**
 * Debounces live OCR (v0.4 fast path). Tester feedback: recognition "takes a
 * lot of time" — v0.3 waited for 3 frames at a 300ms throttle
 * (~0.9-1.5s after aiming) before showing anything. Now:
 *  - the FIRST clean candidate is exposed immediately as
 *    [provisionalText] so the UI can show it in a lighter style and
 *    pre-select its first word within one OCR pass;
 *  - confirmation needs only a 2nd similar frame (similarity
 *    >= 0.85), or holding [stableMs] across >= 2 frames — with the
 *    adaptive ~80-180ms analysis interval that is typically one
 *    extra frame, not two;
 *  - empty/garbled frames are ignored and the last stable result
 *    is held through motion blur — calm anti-jitter is kept: the
 *    stable text/panel never churn per frame, provisional only
 *    replaces provisional until confirmed.
 */
class OcrStabilizer(
    private val requiredFrames: Int = 2,
    private val stableMs: Long = 250
) {
    var stableText: String = ""
        private set
    /** Latest unconfirmed candidate ("" when none / already stable). */
    var provisionalText: String = ""
        private set
    private var candidate: String = ""
    private var candidateCount: Int = 0
    private var candidateSince: Long = 0L

    /** True while a not-yet-stable candidate is being held steady. */
    val settling: Boolean
        get() = candidate.isNotEmpty() && candidate != stableText

    /**
     * Feed one raw OCR frame. Returns the newly stabilized text when
     * it changes, or null. Read [provisionalText] after feeding for
     * the instant (unconfirmed) result.
     */
    fun feed(raw: String, spanLines: Boolean, nowMs: Long): String? {
        val cleaned = cleanOcrText(raw, spanLines)
        if (cleaned.isEmpty()) return null  // blur/garble: hold last
        if (cleaned == stableText) {
            candidate = ""; candidateCount = 0; provisionalText = ""
            return null
        }
        if (candidate.isNotEmpty() &&
            textSimilarity(cleaned, candidate) >= 0.85f) {
            candidateCount++
            // Prefer the most common exact form: keep first-seen text.
        } else {
            candidate = cleaned; candidateCount = 1; candidateSince = nowMs
        }
        provisionalText = candidate
        val heldLongEnough = candidateCount >= 2 &&
            nowMs - candidateSince >= stableMs
        if (candidateCount >= requiredFrames || heldLongEnough) {
            stableText = candidate
            candidate = ""; candidateCount = 0; provisionalText = ""
            return stableText
        }
        return null
    }

    /** Explicit capture (photo/gallery): accept immediately. */
    fun forceStable(text: String): String {
        stableText = text; candidate = ""; candidateCount = 0
        provisionalText = ""
        return stableText
    }

    /** Box moved / mode changed: forget the pending candidate only. */
    fun resetCandidate() {
        candidate = ""; candidateCount = 0; provisionalText = ""
    }
}

/** True when the scan box moved/resized enough to mean "new target". */
fun boxMovedSignificantly(
    a: FloatArray, b: FloatArray, threshold: Float = 0.08f
): Boolean {
    if (a.size != 4 || b.size != 4) return true
    return (0..3).any { kotlin.math.abs(a[it] - b[it]) >= threshold }
}

/**
 * Keeps the selected word put. Auto-select is allowed only for the
 * first stable result (or after the user taps "scan again" / moves the
 * box significantly); manual word taps lock the panel. New stable SEEN
 * text alone never changes the panel.
 */
class SelectionGate {
    var locked: Boolean = false
        private set
    private var anchorBox: FloatArray? = null

    /** Call when new stable text arrives; true = may auto-select. */
    fun onStableText(hasSelection: Boolean): Boolean {
        if (!locked || !hasSelection) { locked = true; return true }
        return false
    }

    fun onManualTap() { locked = true }

    /** v0.4: may a provisional result pre-select a word (no lock)? */
    fun canAutoSelect(hasSelection: Boolean): Boolean =
        !locked || !hasSelection

    /** "Scan again" / mode change: next stable result may auto-select. */
    fun armRescan(box: FloatArray) {
        locked = false; anchorBox = box.copyOf()
    }

    /**
     * Call after a box drag/resize ends. Returns true (and arms a
     * rescan) only when the move was significant.
     */
    fun onBoxMoved(box: FloatArray): Boolean {
        val anchor = anchorBox
        if (anchor == null) { anchorBox = box.copyOf(); return false }
        if (!boxMovedSignificantly(anchor, box)) return false
        armRescan(box)
        return true
    }
}

// ---------------- Free scan-box geometry + vertical text (v0.3) ----------------
// Tester feedback: "the focus should be adjustable freely so vertical writing can
// also be scanned." The box may take any aspect ratio — wide slim for a
// horizontal line, tall narrow for a top-to-bottom column （直式）.

/** Handle ids for [resizeScanBox]: corners, then edges. */
object BoxHandle {
    const val TOP_LEFT = 0; const val TOP_RIGHT = 1
    const val BOTTOM_LEFT = 2; const val BOTTOM_RIGHT = 3
    const val TOP = 4; const val BOTTOM = 5
    const val LEFT = 6; const val RIGHT = 7
}

/** Smallest box the user can shrink to (fractions of the preview). */
const val MIN_BOX_WIDTH = 0.06f
const val MIN_BOX_HEIGHT = 0.04f

/**
 * Resize [box] (left, top, right, bottom fractions) by dragging
 * [handle] by ([dx], [dy]) fractions. Any aspect ratio is allowed —
 * no coupling between width and height — clamped inside the preview
 * with only the tiny minimums above, so a tall narrow column box for
 * vertical writing is just as reachable as a wide slim line box.
 */
fun resizeScanBox(
    box: FloatArray, handle: Int, dx: Float, dy: Float
): FloatArray {
    var l = box[0]; var t = box[1]; var r = box[2]; var b = box[3]
    val movesLeft = handle == BoxHandle.TOP_LEFT ||
        handle == BoxHandle.BOTTOM_LEFT || handle == BoxHandle.LEFT
    val movesRight = handle == BoxHandle.TOP_RIGHT ||
        handle == BoxHandle.BOTTOM_RIGHT || handle == BoxHandle.RIGHT
    val movesTop = handle == BoxHandle.TOP_LEFT ||
        handle == BoxHandle.TOP_RIGHT || handle == BoxHandle.TOP
    val movesBottom = handle == BoxHandle.BOTTOM_LEFT ||
        handle == BoxHandle.BOTTOM_RIGHT || handle == BoxHandle.BOTTOM
    if (movesLeft) l = (l + dx).coerceIn(0f, r - MIN_BOX_WIDTH)
    if (movesRight) r = (r + dx).coerceIn(l + MIN_BOX_WIDTH, 1f)
    if (movesTop) t = (t + dy).coerceIn(0f, b - MIN_BOX_HEIGHT)
    if (movesBottom) b = (b + dy).coerceIn(t + MIN_BOX_HEIGHT, 1f)
    return floatArrayOf(l, t, r, b)
}

/** Move [box] by ([dx], [dy]) fractions, keeping size, clamped inside. */
fun moveScanBox(box: FloatArray, dx: Float, dy: Float): FloatArray {
    val w = box[2] - box[0]; val h = box[3] - box[1]
    val l = (box[0] + dx).coerceIn(0f, 1f - w)
    val t = (box[1] + dy).coerceIn(0f, 1f - h)
    return floatArrayOf(l, t, l + w, t + h)
}

/**
 * Physical width/height ratio of [box] on a preview whose own
 * width/height ratio is [previewAspect]. Fractions alone mislead:
 * the same fraction box is a different shape on a tall preview than
 * on the minimized (near-square) v0.3 preview.
 */
fun boxPhysicalAspect(box: FloatArray, previewAspect: Float): Float {
    val w = (box[2] - box[0]) * previewAspect
    val h = box[3] - box[1]
    return if (h <= 0f) Float.MAX_VALUE else w / h
}

/**
 * True when the box is a tall narrow column — vertical writing
 * (top-to-bottom). Threshold: physical height at least 1.5x width,
 * so ordinary span-lines blocks stay horizontal while a column box
 * (e.g. 0.18 wide x 0.84 tall) is unambiguously vertical.
 */
fun isVerticalBox(box: FloatArray, previewAspect: Float): Boolean =
    boxPhysicalAspect(box, previewAspect) <= 1f / 1.5f

/**
 * Box fractions transformed into the coordinate space ML Kit sees
 * when the frame is rotated 90 degrees counter-clockwise for OCR
 * (rotationDegrees + 270): a top-to-bottom column becomes a normal
 * left-to-right line (column top -> line left), and right-hand
 * columns become upper lines, so sorting lines by top yields the
 * correct right-to-left column reading order. Mapping for a point:
 * x' = y, y' = 1 - x.
 */
fun verticalOcrBox(box: FloatArray): FloatArray =
    floatArrayOf(box[1], 1f - box[2], box[3], 1f - box[0])

// ---------------- Recognition speed (v0.4) ----------------
// Tester feedback: "看懂 takes a lot of time to recognize the character".
// v0.3 budget after aiming: up to 300ms throttle wait + full-frame
// OCR + 2 more throttled frames for stabilization. v0.4: adaptive
// interval, crop-to-box OCR (Y-plane only), provisional on frame 1,
// confirm on frame 2.

/**
 * Adaptive analysis interval: small one-line boxes OCR fast, so run
 * often; big span-lines boxes cost more per pass, so space them.
 * The analyzer also never overlaps passes and CameraX
 * KEEP_ONLY_LATEST drops stale frames, so this is a floor, not a
 * queue. [boxArea] is the scan-box area as a fraction of preview.
 */
fun analysisIntervalMs(boxArea: Float, spanLines: Boolean): Long = when {
    spanLines || boxArea > 0.35f -> 180L
    boxArea > 0.18f -> 120L
    else -> 80L
}

/**
 * Scan-box fractions (upright preview space) -> crop fractions in
 * the camera sensor bitmap, given [rotationDegrees] (clockwise
 * rotation needed to make the sensor image upright). Inverse of
 * the upright rotation for each quarter turn. A small pad is added
 * first (preview FILL_CENTER vs analysis aspect mismatch, and
 * characters touching the box edge OCR poorly).
 */
fun sensorCropFractions(
    box: FloatArray, rotationDegrees: Int,
    padX: Float = 0.03f, padY: Float = 0.05f
): FloatArray {
    val l = (box[0] - padX).coerceIn(0f, 1f)
    val t = (box[1] - padY).coerceIn(0f, 1f)
    val r = (box[2] + padX).coerceIn(0f, 1f)
    val b = (box[3] + padY).coerceIn(0f, 1f)
    return when (((rotationDegrees % 360) + 360) % 360) {
        90 -> floatArrayOf(t, 1f - r, b, 1f - l)
        180 -> floatArrayOf(1f - r, 1f - b, 1f - l, 1f - t)
        270 -> floatArrayOf(1f - b, l, 1f - t, r)
        else -> floatArrayOf(l, t, r, b)
    }
}

/**
 * Pixel crop rect (left, top, width, height) for [fractions] of a
 * [imgW]x[imgH] frame, clamped, with a sampling [step] so the
 * cropped OCR image's long edge stays <= [maxLongEdge] (native res
 * for normal one-line boxes; only huge span boxes downscale).
 * Returns intArrayOf(left, top, width, height, step).
 */
fun cropPixels(
    fractions: FloatArray, imgW: Int, imgH: Int,
    maxLongEdge: Int = 1280
): IntArray {
    val left = (fractions[0] * imgW).toInt().coerceIn(0, imgW - 1)
    val top = (fractions[1] * imgH).toInt().coerceIn(0, imgH - 1)
    val right = (fractions[2] * imgW).toInt().coerceIn(left + 1, imgW)
    val bottom = (fractions[3] * imgH).toInt().coerceIn(top + 1, imgH)
    val w = right - left; val h = bottom - top
    var step = 1
    while (maxOf(w, h) / step > maxLongEdge) step++
    return intArrayOf(left, top, w, h, step)
}

// ---------------- Accurate focus box + 1s cadence (v0.7) ----------------
// Tester feedback: "make sure that the focus box is accurate" + realtime
// characters "refresh every 1 second not every instant ... switching
// very fast" (messy).
//
// Why the box was inaccurate: PreviewView is FILL_CENTER — the
// visible preview is a CENTER CROP of the upright camera image
// whenever preview aspect != image aspect (the minimized preview is
// near-square, analysis is 720p). v0.4-v0.6 treated box fractions of
// the preview as fractions of the whole image, so the OCR crop was
// systematically offset/scaled vs the box the user saw. The mapping
// below goes preview -> visible window of upright image -> sensor.

/**
 * Fraction window (l,t,r,b) of the upright camera image actually
 * visible in a FILL_CENTER preview. [previewAspect] and
 * [imageAspect] are width/height. Equal aspects -> full frame.
 * Wider image than preview -> left/right cropped; taller image ->
 * top/bottom cropped. Always centered (FILL_CENTER).
 */
fun fillCenterVisibleWindow(
    previewAspect: Float, imageAspect: Float
): FloatArray {
    if (previewAspect <= 0f || imageAspect <= 0f)
        return floatArrayOf(0f, 0f, 1f, 1f)
    return if (imageAspect > previewAspect) {
        val w = previewAspect / imageAspect
        val l = (1f - w) / 2f
        floatArrayOf(l, 0f, l + w, 1f)
    } else {
        val h = imageAspect / previewAspect
        val t = (1f - h) / 2f
        floatArrayOf(0f, t, 1f, t + h)
    }
}

/** Box in preview fractions -> box in upright-image fractions. */
fun previewBoxToImageBox(
    box: FloatArray, previewAspect: Float, imageAspect: Float
): FloatArray {
    val win = fillCenterVisibleWindow(previewAspect, imageAspect)
    return floatArrayOf(
        win[0] + box[0] * (win[2] - win[0]),
        win[1] + box[1] * (win[3] - win[1]),
        win[0] + box[2] * (win[2] - win[0]),
        win[1] + box[3] * (win[3] - win[1])
    )
}

/** Inverse of [previewBoxToImageBox] (for the detected-line overlay). */
fun imageBoxToPreviewBox(
    box: FloatArray, previewAspect: Float, imageAspect: Float
): FloatArray {
    val win = fillCenterVisibleWindow(previewAspect, imageAspect)
    val w = win[2] - win[0]; val h = win[3] - win[1]
    return floatArrayOf(
        (box[0] - win[0]) / w, (box[1] - win[1]) / h,
        (box[2] - win[0]) / w, (box[3] - win[1]) / h
    )
}

/**
 * Rotate a fraction point (x,y) clockwise by [degrees] (quarter
 * turns) — the point map for an image rotated CW. Sensor->upright
 * uses rotationDegrees; upright->sensor uses its inverse.
 */
fun rotateFractionPoint(x: Float, y: Float, degrees: Int): FloatArray =
    when (((degrees % 360) + 360) % 360) {
        90 -> floatArrayOf(1f - y, x)
        180 -> floatArrayOf(1f - x, 1f - y)
        270 -> floatArrayOf(y, 1f - x)
        else -> floatArrayOf(x, y)
    }

/** Rotate a fraction box clockwise by [degrees] (quarter turns). */
fun rotateFractionBox(box: FloatArray, degrees: Int): FloatArray {
    val a = rotateFractionPoint(box[0], box[1], degrees)
    val b = rotateFractionPoint(box[2], box[3], degrees)
    return floatArrayOf(
        minOf(a[0], b[0]), minOf(a[1], b[1]),
        maxOf(a[0], b[0]), maxOf(a[1], b[1]))
}

/**
 * Exact sensor crop fractions for the visible scan [box]:
 * preview fractions -> upright-image fractions (FILL_CENTER window)
 * -> padded slightly beyond the box (edge characters OCR poorly
 * when clipped; pad is proportional to box size, min ~1% of frame)
 * -> sensor fractions for [rotationDegrees]. [imageAspect] is the
 * UPRIGHT analysis image aspect (w/h after rotation).
 */
fun accurateSensorCropFractions(
    box: FloatArray, previewAspect: Float, imageAspect: Float,
    rotationDegrees: Int
): FloatArray {
    val img = previewBoxToImageBox(box, previewAspect, imageAspect)
    val padX = maxOf(0.008f, (img[2] - img[0]) * 0.03f)
    val padY = maxOf(0.012f, (img[3] - img[1]) * 0.10f)
    return sensorCropFractions(img, rotationDegrees, padX, padY)
}

/**
 * Map an ML Kit line bounding box back to preview fractions for the
 * detected-line overlay (proves box/crop alignment on screen).
 * [line] is fractions of the OCR image ML Kit saw (the cropped
 * bitmap rotated by [ocrRotation]); [cropSensor] is the crop in
 * sensor fractions; [rotationDegrees] is sensor->upright.
 * Chain: OCR crop -> sensor crop -> sensor frame -> upright frame
 * -> preview (FILL_CENTER window inverse).
 */
fun ocrLineToPreviewBox(
    line: FloatArray, cropSensor: FloatArray, ocrRotation: Int,
    rotationDegrees: Int, previewAspect: Float, imageAspect: Float
): FloatArray {
    // ML Kit coords are the crop rotated CW by ocrRotation; undo it.
    val inCrop = rotateFractionBox(line, 360 - ocrRotation)
    val sensor = floatArrayOf(
        cropSensor[0] + inCrop[0] * (cropSensor[2] - cropSensor[0]),
        cropSensor[1] + inCrop[1] * (cropSensor[3] - cropSensor[1]),
        cropSensor[0] + inCrop[2] * (cropSensor[2] - cropSensor[0]),
        cropSensor[1] + inCrop[3] * (cropSensor[3] - cropSensor[1])
    )
    val upright = rotateFractionBox(sensor, rotationDegrees)
    return imageBoxToPreviewBox(upright, previewAspect, imageAspect)
}

/**
 * 1-second display cadence (Tester feedback: refresh "every 1 second not every
 * instant"). OCR/stabilization still run fast internally; the
 * SCREEN updates at most once per [intervalMs]. First update shows
 * immediately (no blank first second), then latest-wins queue:
 * offers inside the window replace the pending value and only the
 * newest is applied at the next tick — intermediate flicker never
 * reaches the screen. User actions (photo/gallery/scan-again) call
 * [reset] + apply directly, bypassing the cadence.
 */
class DisplayCadence<T>(private val intervalMs: Long = 1000L) {
    private var lastAppliedMs: Long? = null
    private var pending: T? = null

    /** Offer a new display value. Returns it when due now, else
     *  queues it (latest wins) and returns null. */
    fun offer(value: T, nowMs: Long): T? {
        val last = lastAppliedMs
        if (last == null || nowMs - last >= intervalMs) {
            lastAppliedMs = nowMs; pending = null
            return value
        }
        pending = value
        return null
    }

    /** Tick: returns the queued value once the interval elapsed. */
    fun poll(nowMs: Long): T? {
        val p = pending ?: return null
        val last = lastAppliedMs
        if (last != null && nowMs - last < intervalMs) return null
        pending = null; lastAppliedMs = nowMs
        return p
    }

    val hasPending: Boolean get() = pending != null

    /** Drop queued value; next offer may apply after [nowMs] +
     *  interval if [restartWindow], else immediately. */
    fun reset(nowMs: Long, restartWindow: Boolean = false) {
        pending = null
        lastAppliedMs = if (restartWindow) nowMs else null
    }
}

/**
 * v0.6 SEEN auto-shrink: font size (sp) for the recognized-line
 * chips by total character count. Short lines stay large; long
 * lines step down so FlowRow wraps them within the padding in
 * ~3 lines instead of clipping at the screen edges.
 */
fun seenFontSizeSp(charCount: Int): Int = when {
    charCount <= 12 -> 26
    charCount <= 20 -> 22
    charCount <= 34 -> 19
    else -> 17
}
