package com.josh.kandong

// ---------------- First-time demo (v0.10) ----------------
// Interactive walkthrough shown once on first launch, replayable
// from the header "?" (help). Hands-on with sample data only: no
// camera, no dictionary load, and nothing here touches the real
// Store — demo History is a throwaway list (see [demoHistoryTap]).
// Copy is kept plain and accurate: every claim matches how the
// scan screen actually behaves (free box, SEEN chips,
// selection-only History, 直式 vertical, 1-second refresh).

data class DemoStep(val title: String, val body: String)

val DEMO_STEPS = listOf(
    DemoStep(
        "Adjust the scan box",
        "Only text inside the box is read. Drag inside the box to " +
            "move it, and drag a corner to resize it. On the scan " +
            "screen the edges resize too."
    ),
    DemoStep(
        "Tap a word for its meaning",
        "Recognized text appears in the 看見 SEEN line as word " +
            "chips. Tap a chip to see that word's meaning below."
    ),
    DemoStep(
        "History records only what you tap",
        "Scanning alone adds nothing to 紀錄 History. Tapping a " +
            "word chip adds that word, and tapping it again moves " +
            "it to the top instead of duplicating it."
    ),
    DemoStep(
        "Vertical text, steady results",
        "For top-to-bottom writing, tap ↕ vertical on the scan " +
            "screen (or drag the box tall and narrow) and the " +
            "column is read in order. Results refresh about once " +
            "a second, so the panel stays steady while you aim."
    )
)

val DEMO_STEP_COUNT: Int get() = DEMO_STEPS.size

/** Sample line used across the demo: 夜市很熱鬧 (night market). */
const val DEMO_SAMPLE_LINE = "夜市很熱鬧"

/** Sample SEEN chips for [DEMO_SAMPLE_LINE], real dictionary data. */
val DEMO_SAMPLE_WORDS = listOf(
    DictEntry("夜市", "ye4 shi4", "night market"),
    DictEntry("很", "hen3", "very; quite"),
    DictEntry("熱鬧", "re4 nao5", "lively/bustling")
)

/** Show on first launch (seen flag unset) or when replayed from help. */
fun shouldShowDemo(demoSeen: Boolean, replayRequested: Boolean): Boolean =
    replayRequested || !demoSeen

fun demoNextStep(step: Int): Int =
    (step + 1).coerceAtMost(DEMO_STEP_COUNT - 1)

fun demoPrevStep(step: Int): Int = (step - 1).coerceAtLeast(0)

fun demoIsLastStep(step: Int): Boolean = step >= DEMO_STEP_COUNT - 1

/** Starting sample box (fractions) for step 1, over the sample line. */
val DEMO_BOX_START = floatArrayOf(0.12f, 0.38f, 0.88f, 0.62f)

/** True once the user has actually moved/resized the sample box. */
fun demoBoxAdjusted(box: FloatArray): Boolean =
    box.indices.any { kotlin.math.abs(box[it] - DEMO_BOX_START[it]) > 0.02f }

/**
 * One tap on a sample chip in step 3. Uses the real History insert
 * rule ([insertHistory]: move-to-top, count+1, never duplicate)
 * on a demo-only list — the user's real History is never touched.
 */
fun demoHistoryTap(
    demoHistory: List<ScanRecord>, word: DictEntry, at: Long
): List<ScanRecord> = insertHistory(
    demoHistory,
    ScanRecord(word.zh, at, "live", word.zh, word.pinyin,
        word.zhuyin, word.en)
)
