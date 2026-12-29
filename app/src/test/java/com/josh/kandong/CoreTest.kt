package com.josh.kandong

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class CoreTest {
    private fun dictOf(vararg lines: String): Dictionary {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(lines.joinToString("\n").toByteArray()) }
        return Dictionary().apply { load(ByteArrayInputStream(baos.toByteArray())) }
    }

    @Test fun zhuyinKnown() {
        assertEquals("ㄎㄢˋ ㄉㄨㄥˇ", PinyinZhuyin.zhuyin("kan4 dong3"))
        assertEquals("ㄊㄧㄥ ㄉㄨㄥˇ", PinyinZhuyin.zhuyin("ting1 dong3"))
        assertEquals("ㄌㄩˇ ㄒㄧㄥˊ", PinyinZhuyin.zhuyin("lu:3 xing2"))
        assertEquals("kàn dǒng", PinyinZhuyin.pinyin("kan4 dong3"))
    }

    @Test fun dictionaryLookupAndMeasureWord() {
        val d = dictOf(
            "看懂\tkan4 dong3\tto understand what one is reading or watching",
            "書\tshu1\tbook; letter/CL:本[ben3]",
            "夜市\tye4 shi4\tnight market"
        )
        assertEquals("to understand what one is reading or watching",
            d.lookup("看懂")?.en)
        assertEquals(listOf("本"), d.lookup("書")?.measureWords)
        assertTrue(d.search("night").any { it.zh == "夜市" })
        assertTrue(d.search("kan4 dong3").any { it.zh == "看懂" })
    }

    @Test fun segmentationTokens() {
        val d = dictOf(
            "我\two3\tI; me", "看懂\tkan4 dong3\tto understand by reading",
            "夜市\tye4 shi4\tnight market", "熱鬧\tre4 nao5\tlively"
        )
        val tokens = segmentTokens(d, "我看懂夜市很熱鬧。")
        assertEquals(listOf("我", "看懂", "夜市", "很", "熱鬧", "。"),
            tokens.map { it.text })
        assertNotNull(tokens[1].entry)
        assertNull(tokens[3].entry)
    }

    @Test fun examplesCuratedAndCorpusFallback() {
        val ex = Examples()
        ex.load("""{"entries":[{"zh":"熱鬧","source":"curated",
            "exampleZh":"夜市很熱鬧。","examplePinyin":"Yèshì hěn rènào.",
            "exampleEn":"The night market is lively.",
            "usage":"party = 熱鬧, trip = 旅行"}],
            "corpus":[{"zh":"我要一杯咖啡。","pinyin":"Wǒ yào yì bēi kāfēi.",
            "en":"I want a coffee."}]}""")
        val d = dictOf("熱鬧\tre4 nao5\tlively", "咖啡\tka1 fei1\tcoffee",
            "量子\tliang4 zi3\tquantum")
        val curated = ex.forWord(d.lookup("熱鬧")!!)
        assertEquals("夜市很熱鬧。", curated?.exampleZh)
        assertTrue(ex.usageNote(d.lookup("熱鬧")!!, curated).contains("旅行"))
        // corpus fallback: real phrase containing the word
        val fromCorpus = ex.forWord(d.lookup("咖啡")!!)
        assertEquals("我要一杯咖啡。", fromCorpus?.exampleZh)
        assertEquals("phrasebook", fromCorpus?.source)
        // no bundled example: null, honest usage note, never faked
        assertNull(ex.forWord(d.lookup("量子")!!))
        assertTrue(ex.usageNote(d.lookup("量子")!!, null)
            .contains("No bundled example"))
    }

    @Test fun usageMeasureWordNote() {
        val ex = Examples(); ex.load("""{"entries":[],"corpus":[]}""")
        val d = dictOf("書\tshu1\tbook/CL:本[ben3]")
        val note = ex.usageNote(d.lookup("書")!!, null)
        assertTrue(note.contains("一本書"))
    }

    // ---- Calm mode v0.2 stabilization ----

    @Test fun cleanOcrStripsGarbleAndFlood() {
        // Latin/symbol noise dropped, CJK kept
        assertEquals("夜市很熱鬧", cleanOcrText("aB#夜市x很熱鬧!!", false))
        // mostly-noise line rejected entirely
        assertEquals("", cleanOcrText("abc123 xyz", false))
        assertEquals("", cleanOcrText("", false))
        // single-line mode keeps only the first line
        assertEquals("第一行", cleanOcrText("第一行\n第二行\n第三行", false))
        // span mode keeps lines but caps the flood
        val many = (1..50).joinToString("\n") { "這是第${it}行文字內容" }
        assertTrue(cleanOcrText(many, true).length <= 240)
        assertTrue(cleanOcrText("字".repeat(200), false).length <= 80)
    }

    @Test fun stabilizerRequiresThreeFrames() {
        val st = OcrStabilizer()
        assertNull(st.feed("夜市很熱鬧", false, 0))
        assertNull(st.feed("夜市很熱鬧", false, 300))
        assertEquals("夜市很熱鬧", st.feed("夜市很熱鬧", false, 600))
        // same text again: no re-emit, no churn
        assertNull(st.feed("夜市很熱鬧", false, 900))
        assertEquals("夜市很熱鬧", st.stableText)
    }

    @Test fun stabilizerHoldsThroughBlurAndGarble() {
        val st = OcrStabilizer()
        repeat(3) { st.feed("我要一杯咖啡", false, it * 300L) }
        assertEquals("我要一杯咖啡", st.stableText)
        // blur/garble frames never clear or replace the stable text
        assertNull(st.feed("", false, 1000))
        assertNull(st.feed("x#@!", false, 1300))
        assertNull(st.feed("捷運站在哪裡", false, 1600)) // 1 frame only
        assertEquals("我要一杯咖啡", st.stableText)
    }

    @Test fun stabilizerToleratesJitterAndTimePath() {
        val st = OcrStabilizer()
        assertNull(st.feed("請問捷運站在哪裡", false, 0))
        // one-char OCR jitter still counts toward stability
        assertNull(st.feed("請問捷運站在那裡", false, 300))
        assertEquals("請問捷運站在哪裡",
            st.feed("請問捷運站在哪裡", false, 600))
        // time path: 2 frames held >= 600ms stabilizes
        val st2 = OcrStabilizer()
        assertNull(st2.feed("謝謝你", false, 0))
        assertEquals("謝謝你", st2.feed("謝謝你", false, 650))
        assertTrue(textSimilarity("夜市很熱鬧", "夜市很熱鬧") == 1f)
        assertTrue(textSimilarity("夜市很熱鬧", "完全不一樣喔") < 0.85f)
    }

    @Test fun selectionGateKeepsWordPut() {
        val gate = SelectionGate()
        val box = floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f)
        gate.armRescan(box)
        assertTrue(gate.onStableText(hasSelection = false))  // first
        assertFalse(gate.onStableText(hasSelection = true))  // stays put
        assertFalse(gate.onStableText(hasSelection = true))
        // tiny box nudge does not unlock
        assertFalse(gate.onBoxMoved(
            floatArrayOf(0.14f, 0.39f, 0.90f, 0.51f)))
        assertFalse(gate.onStableText(hasSelection = true))
        // significant move arms a rescan
        assertTrue(gate.onBoxMoved(
            floatArrayOf(0.12f, 0.60f, 0.88f, 0.72f)))
        assertTrue(gate.onStableText(hasSelection = true))
        // manual tap locks again; scan-again unlocks
        gate.onManualTap()
        assertFalse(gate.onStableText(hasSelection = true))
        gate.armRescan(box)
        assertTrue(gate.onStableText(hasSelection = true))
        assertTrue(boxMovedSignificantly(box,
            floatArrayOf(0.12f, 0.50f, 0.88f, 0.62f)))
        assertFalse(boxMovedSignificantly(box, box.copyOf()))
    }

    // ---- v0.3 free box + vertical writing ----

    @Test fun resizeBoxFreeAspectAndClamps() {
        val line = floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f)
        // drag right edge far left + bottom edge far down: tall narrow
        var b = resizeScanBox(line, BoxHandle.RIGHT, -0.58f, 0f)
        b = resizeScanBox(b, BoxHandle.BOTTOM, 0f, 0.42f)
        b = resizeScanBox(b, BoxHandle.TOP, 0f, -0.30f)
        assertEquals(0.12f, b[0], 0.001f); assertEquals(0.08f, b[1], 0.001f)
        assertEquals(0.30f, b[2], 0.001f); assertEquals(0.92f, b[3], 0.001f)
        // corner drag moves both sides at once
        val c = resizeScanBox(line, BoxHandle.TOP_LEFT, 0.10f, -0.10f)
        assertEquals(0.22f, c[0], 0.001f); assertEquals(0.28f, c[1], 0.001f)
        assertEquals(0.88f, c[2], 0.001f); assertEquals(0.50f, c[3], 0.001f)
        // cannot shrink past minimums or leave the preview
        val tiny = resizeScanBox(line, BoxHandle.LEFT, 5f, 0f)
        assertEquals(MIN_BOX_WIDTH, tiny[2] - tiny[0], 0.001f)
        val huge = resizeScanBox(line, BoxHandle.BOTTOM_RIGHT, 5f, 5f)
        assertEquals(1f, huge[2], 0.001f); assertEquals(1f, huge[3], 0.001f)
        val neg = resizeScanBox(line, BoxHandle.TOP_LEFT, -5f, -5f)
        assertEquals(0f, neg[0], 0.001f); assertEquals(0f, neg[1], 0.001f)
        // move keeps size and clamps
        val m = moveScanBox(line, 5f, -5f)
        assertEquals(0.76f, m[2] - m[0], 0.001f)
        assertEquals(1f, m[2], 0.001f); assertEquals(0f, m[1], 0.001f)
    }

    @Test fun verticalBoxDetectionByPhysicalAspect() {
        val squarePreview = 1.0f // minimized v0.3 preview ~near square
        // wide slim one-line box: horizontal
        assertFalse(isVerticalBox(
            floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f), squarePreview))
        // span-lines block: still horizontal
        assertFalse(isVerticalBox(
            floatArrayOf(0.12f, 0.30f, 0.88f, 0.54f), squarePreview))
        // tall narrow column: vertical
        assertTrue(isVerticalBox(
            floatArrayOf(0.41f, 0.08f, 0.59f, 0.92f), squarePreview))
        // same fractions on a tall full-screen preview (aspect 0.5)
        // are physically narrower -> vertical sooner
        assertTrue(isVerticalBox(
            floatArrayOf(0.25f, 0.10f, 0.75f, 0.70f), 0.5f))
        assertFalse(isVerticalBox(
            floatArrayOf(0.25f, 0.10f, 0.75f, 0.70f), 1.0f))
    }

    @Test fun verticalOcrBoxTransform() {
        // right-hand column of the page becomes the TOP line after
        // 90-degree CCW rotation -> sort-by-top = right-to-left order
        val rightCol = verticalOcrBox(floatArrayOf(0.70f, 0.10f, 0.85f, 0.90f))
        val leftCol = verticalOcrBox(floatArrayOf(0.15f, 0.10f, 0.30f, 0.90f))
        assertTrue(rightCol[1] < leftCol[1])
        // column top maps to line left, bottom to line right
        assertEquals(0.10f, rightCol[0], 0.001f)
        assertEquals(0.90f, rightCol[2], 0.001f)
        assertEquals(0.15f, rightCol[1], 0.001f)
        assertEquals(0.30f, rightCol[3], 0.001f)
        // transform is its own inverse pair: applying the point map
        // (x,y)->(y,1-x) twice more returns the original box
        val b = floatArrayOf(0.41f, 0.08f, 0.59f, 0.92f)
        var t = verticalOcrBox(b)
        repeat(3) { t = verticalOcrBox(t) }
        for (i in 0..3) assertEquals(b[i], t[i], 0.001f)
    }
}
