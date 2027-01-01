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

    @Test fun stabilizerProvisionalThenConfirmSecondFrame() {
        // v0.4: provisional on frame 1 (instant display), confirm
        // on frame 2 — was 3 frames at 300ms throttle in v0.3.
        val st = OcrStabilizer()
        assertNull(st.feed("夜市很熱鬧", false, 0))
        assertEquals("夜市很熱鬧", st.provisionalText)
        assertEquals("夜市很熱鬧", st.feed("夜市很熱鬧", false, 90))
        assertEquals("", st.provisionalText)
        // same text again: no re-emit, no churn
        assertNull(st.feed("夜市很熱鬧", false, 180))
        assertEquals("夜市很熱鬧", st.stableText)
    }

    @Test fun stabilizerHoldsThroughBlurAndGarble() {
        val st = OcrStabilizer()
        repeat(2) { st.feed("我要一杯咖啡", false, it * 90L) }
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
        // one-char OCR jitter still counts toward stability and
        // confirms on the 2nd similar frame, keeping first-seen text
        assertEquals("請問捷運站在哪裡",
            st.feed("請問捷運站在那裡", false, 90))
        // time path: 2 frames held >= 250ms stabilizes
        val st2 = OcrStabilizer(requiredFrames = 3)
        assertNull(st2.feed("謝謝你", false, 0))
        assertEquals("謝謝你", st2.feed("謝謝你", false, 260))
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

    // ---- v0.4 recognition speed ----

    @Test fun adaptiveAnalysisInterval() {
        // small one-line box: fastest; span/big box: spaced
        assertEquals(80L, analysisIntervalMs(0.09f, false))
        assertEquals(120L, analysisIntervalMs(0.25f, false))
        assertEquals(180L, analysisIntervalMs(0.50f, false))
        assertEquals(180L, analysisIntervalMs(0.09f, true))
        assertTrue(analysisIntervalMs(0.09f, false) < 300L)
    }

    @Test fun sensorCropFractionsRotations() {
        val box = floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f)
        val r0 = sensorCropFractions(box, 0, 0f, 0f)
        assertEquals(0.12f, r0[0], 0.001f); assertEquals(0.50f, r0[3], 0.001f)
        // portrait phone: sensor rotated 90 CW to upright; the
        // wide slim upright box is a tall slim sensor crop
        val r90 = sensorCropFractions(box, 90, 0f, 0f)
        assertEquals(0.38f, r90[0], 0.001f); assertEquals(0.12f, r90[1], 0.001f)
        assertEquals(0.50f, r90[2], 0.001f); assertEquals(0.88f, r90[3], 0.001f)
        val r270 = sensorCropFractions(box, 270, 0f, 0f)
        assertEquals(0.50f, r270[0], 0.001f); assertEquals(0.12f, r270[1], 0.001f)
        // padding expands and clamps
        val pad = sensorCropFractions(
            floatArrayOf(0f, 0f, 1f, 1f), 0)
        assertEquals(0f, pad[0], 0.001f); assertEquals(1f, pad[2], 0.001f)
    }

    @Test fun cropPixelsNativeAndDownscaleCap() {
        // one-line box on 1280x720 sensor (portrait crop tall-slim
        // in sensor space): native res, step 1
        val c = cropPixels(floatArrayOf(0.38f, 0.12f, 0.50f, 0.88f),
            1280, 720)
        assertEquals(1, c[4])
        assertTrue(c[2] in 150..160); assertTrue(c[3] in 540..550)
        // huge frame span box: step caps long edge at 1280
        val big = cropPixels(floatArrayOf(0f, 0f, 1f, 1f), 3840, 2160)
        assertTrue(maxOf(big[2], big[3]) / big[4] <= 1280)
        assertTrue(big[4] >= 3)
    }

    @Test fun segmentCacheConsistent() {
        val d = dictOf("我\two3\tI", "看懂\tkan4 dong3\tunderstand")
        val a = d.segmentCached("我看懂")
        val b = d.segmentCached("我看懂")
        assertEquals(listOf("我", "看懂"), a.map { it.text })
        assertSame(a, b) // cached instance, no re-segmentation
    }

    // ---- v0.5 History ----

    private fun rec(text: String, at: Long, source: String = "live",
        word: String = text, pinyin: String = "", en: String = "",
        vertical: Boolean = false) =
        ScanRecord(text, at, source, word, pinyin, "", en, vertical)

    @Test fun historyNoDuplicatesMoveToTop() {
        // v0.7 Tester feedback: "history is not duplicating. Same characters
        // should move up to the history once it's selected once more"
        val t0 = 1_700_000_000_000L
        var h = insertHistory(emptyList(), rec("夜市", t0))
        h = insertHistory(h, rec("咖啡", t0 + 60_000))
        h = insertHistory(h, rec("捷運", t0 + 120_000))
        assertEquals(listOf("捷運", "咖啡", "夜市"), h.map { it.text })
        // rescan oldest: moves to top, count+1, no duplicate row
        h = insertHistory(h, rec("夜市", t0 + 180_000))
        assertEquals(3, h.size)
        assertEquals(listOf("夜市", "捷運", "咖啡"), h.map { it.text })
        assertEquals(2, h.first().count)
        assertEquals(t0 + 180_000, h.first().at)
        // OCR spacing/punctuation jitter of same line: same entry
        h = insertHistory(h, rec("夜 市。", t0 + 240_000))
        assertEquals(3, h.size)
        assertEquals(3, h.first().count)
        // enriched fields refresh, old snapshot as fallback
        var e = insertHistory(emptyList(),
            rec("熱鬧", t0, word = "熱鬧", pinyin = "rè nào", en = "lively"))
        e = insertHistory(e, rec("熱鬧", t0 + 1000, word = ""))
        assertEquals(1, e.size)
        assertEquals("熱鬧", e.first().word)
        assertEquals("lively", e.first().en)
        assertEquals(2, e.first().count)
        // cap drops oldest unique entries
        var capped = emptyList<ScanRecord>()
        for (i in 0 until 10) capped = insertHistory(
            capped, rec("字$i", t0 + i * 1000L), cap = 5)
        assertEquals(5, capped.size)
        assertEquals("字9", capped.first().text)
        assertEquals("字5", capped.last().text)
        // legacy helper still behaves
        assertTrue(isConsecutiveDuplicate(rec("夜市", t0), "夜市", t0 + 1))
        assertFalse(isConsecutiveDuplicate(
            rec("夜市", t0), "夜市", t0 + HISTORY_DEDUPE_MS + 1))
        assertEquals("夜市", historyKey(" 夜 市。"))
    }

    @Test fun historyLegacyDuplicatesMergeOnLoad() {
        val t0 = 1_700_000_000_000L
        val legacy = listOf(
            rec("夜市", t0 + 3000, word = "夜市", en = "night market"),
            rec("咖啡", t0 + 2000),
            rec("夜市", t0 + 1000, word = ""),
            rec("夜 市", t0)
        )
        val merged = mergeHistoryDuplicates(legacy)
        assertEquals(2, merged.size)
        assertEquals("夜市", merged.first().text) // newest on top
        assertEquals(3, merged.first().count)     // counts summed
        assertEquals("night market", merged.first().en)
        assertEquals(t0 + 3000, merged.first().at)
        assertEquals("咖啡", merged.last().text)
        // stats: total scans counts rescans, rows stay unique
        val st = historyStats(merged, 0, t0 + 3000,
            java.time.ZoneId.of("Asia/Taipei"))
        assertEquals(4, st.total)
    }

    @Test fun historyGroupingBuckets() {
        val zone = java.time.ZoneId.of("Asia/Taipei")
        fun at(day: String, hour: Int): Long =
            java.time.LocalDate.parse(day).atTime(hour, 0)
                .atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-30", 9)
        val rows = listOf(
            rec("今天", at("2026-12-30", 8)),
            rec("昨天", at("2026-12-29", 22)),
            rec("本週", at("2026-12-25", 12)),
            rec("更早", at("2026-12-01", 12))
        )
        val groups = groupHistory(rows, now, zone)
        assertEquals(listOf(HistoryGroup.TODAY, HistoryGroup.YESTERDAY,
            HistoryGroup.THIS_WEEK, HistoryGroup.OLDER),
            groups.map { it.first })
        assertEquals(listOf(1, 1, 1, 1), groups.map { it.second.size })
        // empty buckets omitted
        assertEquals(1, groupHistory(rows.take(1), now, zone).size)
    }

    @Test fun historyFilterAndSearch() {
        val t0 = 1_700_000_000_000L
        val rows = listOf(
            rec("夜市很熱鬧", t0, word = "熱鬧", pinyin = "rè nào",
                en = "lively"),
            rec("直式", t0 - 1000, vertical = true),
            rec("照片", t0 - 2000, source = "photo"),
            rec("相簿", t0 - 3000, source = "Gallery photo")
        )
        val saved = setOf("熱鬧")
        assertEquals(4, filterHistory(rows, HistoryFilter.ALL, "", saved).size)
        assertEquals(listOf("夜市很熱鬧"),
            filterHistory(rows, HistoryFilter.SAVED, "", saved)
                .map { it.text })
        assertEquals(listOf("直式"),
            filterHistory(rows, HistoryFilter.VERTICAL, "", saved)
                .map { it.text })
        assertEquals(2, filterHistory(rows, HistoryFilter.PHOTO, "", saved).size)
        // search: hanzi, tone-insensitive pinyin, English
        assertEquals(1, filterHistory(rows, HistoryFilter.ALL, "熱鬧", saved).size)
        assertEquals(1, filterHistory(rows, HistoryFilter.ALL, "renao", saved).size)
        assertEquals(1, filterHistory(rows, HistoryFilter.ALL, "lively", saved).size)
        assertEquals(0, filterHistory(rows, HistoryFilter.ALL, "不存在", saved).size)
        // legacy source normalization
        assertEquals("live", normalizeSource("camera"))
        assertEquals("photo", normalizeSource("Photo"))
        assertEquals("gallery", normalizeSource("Gallery photo"))
    }

    @Test fun historyStatsStreakAndUnique() {
        val zone = java.time.ZoneId.of("Asia/Taipei")
        fun at(day: String): Long = java.time.LocalDate.parse(day)
            .atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-30")
        val rows = listOf(
            rec("夜市", at("2026-12-30")),
            rec("夜市", at("2026-12-29")),
            rec("咖啡", at("2026-12-28")),
            rec("捷運", at("2026-12-20"))
        )
        val st = historyStats(rows, savedCount = 2, now = now, zone = zone)
        assertEquals(4, st.total)
        assertEquals(3, st.uniqueWords)
        assertEquals(2, st.savedCount)
        assertEquals(4, st.activeDays)
        assertEquals(3, st.streakDays)
        // streak survives before today's first scan (ends yesterday)
        val st2 = historyStats(rows.drop(1), 0, now, zone)
        assertEquals(2, st2.streakDays)
        assertEquals(0, historyStats(emptyList(), 0, now, zone).streakDays)
    }

    @Test fun seenFontAutoShrinksForLongLines() {
        assertEquals(26, seenFontSizeSp(0))
        assertEquals(26, seenFontSizeSp(12))
        // the tester screenshot line: 1我還沒沒跟父母講這件事 = 12 chars
        // wraps at full size; longer lines step down, never clip.
        assertEquals(22, seenFontSizeSp(13))
        assertEquals(22, seenFontSizeSp(20))
        assertEquals(19, seenFontSizeSp(21))
        assertEquals(19, seenFontSizeSp(34))
        assertEquals(17, seenFontSizeSp(35))
        assertEquals(17, seenFontSizeSp(80))
    }

    // ---- v0.7 accurate box + 1s cadence ----

    @Test fun fillCenterWindowAndBoxMapping() {
        // equal aspects: full frame visible, identity mapping
        val full = fillCenterVisibleWindow(0.75f, 0.75f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), full, 0.001f)
        // minimized near-square preview (aspect 1.0), upright 720p
        // portrait image (720x1280, aspect 0.5625): image is taller,
        // top/bottom cropped — visible height fraction 0.5625.
        val win = fillCenterVisibleWindow(1.0f, 0.5625f)
        assertEquals(0f, win[0], 0.001f); assertEquals(1f, win[2], 0.001f)
        assertEquals(0.21875f, win[1], 0.001f)
        assertEquals(0.78125f, win[3], 0.001f)
        // box centered in preview maps to center of image, but
        // vertically compressed into the visible window
        val box = floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f)
        val img = previewBoxToImageBox(box, 1.0f, 0.5625f)
        assertEquals(0.12f, img[0], 0.001f)
        assertEquals(0.88f, img[2], 0.001f)
        assertEquals(0.21875f + 0.38f * 0.5625f, img[1], 0.001f)
        assertEquals(0.21875f + 0.50f * 0.5625f, img[3], 0.001f)
        // round trip preview->image->preview is identity
        val back = imageBoxToPreviewBox(img, 1.0f, 0.5625f)
        for (i in 0..3) assertEquals(box[i], back[i], 0.001f)
        // wider image than preview: left/right cropped
        val win2 = fillCenterVisibleWindow(0.5f, 1.0f)
        assertEquals(0.25f, win2[0], 0.001f)
        assertEquals(0.75f, win2[2], 0.001f)
        assertEquals(0f, win2[1], 0.001f); assertEquals(1f, win2[3], 0.001f)
    }

    @Test fun accurateCropAllRotationsAndVertical() {
        // Preview square, upright image 720x1280. Default line box.
        val box = floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f)
        val img = previewBoxToImageBox(box, 1.0f, 0.5625f)
        for (rot in listOf(0, 90, 180, 270)) {
            val crop = accurateSensorCropFractions(box, 1.0f, 0.5625f, rot)
            // undo sensor rotation -> padded image box containing img
            val unpadded = rotateFractionBox(crop, rot)
            assertTrue("rot $rot left pad", unpadded[0] < img[0])
            assertTrue("rot $rot right pad", unpadded[2] > img[2])
            assertTrue("rot $rot top pad", unpadded[1] < img[1])
            assertTrue("rot $rot bottom pad", unpadded[3] > img[3])
            // pad is slight, not a different region (<3% of frame)
            assertTrue(img[0] - unpadded[0] < 0.03f)
            assertTrue(unpadded[3] - img[3] < 0.03f)
            assertTrue(crop.all { it in 0f..1f })
            assertTrue(crop[2] > crop[0] && crop[3] > crop[1])
        }
        // portrait phone (rotation 90): wide slim preview box is a
        // tall slim sensor crop, vertically centered like the box
        val c90 = accurateSensorCropFractions(box, 1.0f, 0.5625f, 90)
        assertTrue(c90[3] - c90[1] > c90[2] - c90[0]) // tall in sensor
        assertEquals(0.5f, (c90[1] + c90[3]) / 2, 0.02f)
        // vertical column box: crop contains the column, all rotations
        val col = floatArrayOf(0.41f, 0.06f, 0.59f, 0.94f)
        val colImg = previewBoxToImageBox(col, 1.0f, 0.5625f)
        for (rot in listOf(0, 90, 180, 270)) {
            val crop = accurateSensorCropFractions(col, 1.0f, 0.5625f, rot)
            val back = rotateFractionBox(crop, rot)
            assertTrue(back[0] <= colImg[0] && back[2] >= colImg[2])
            assertTrue(back[1] <= colImg[1] && back[3] >= colImg[3])
        }
        // box at preview edge: pad clamps inside frame
        val edge = accurateSensorCropFractions(
            floatArrayOf(0f, 0f, 0.5f, 0.5f), 1.0f, 0.5625f, 90)
        assertTrue(edge.all { it in 0f..1f })
    }

    @Test fun ocrLineOverlayMapsBackToBox() {
        // A line filling the whole OCR crop must map back to
        // (approx) the scan box in preview fractions — alignment
        // proof for every rotation, horizontal and vertical mode.
        val box = floatArrayOf(0.12f, 0.38f, 0.88f, 0.50f)
        for (rot in listOf(0, 90, 180, 270)) {
            val crop = accurateSensorCropFractions(box, 1.0f, 0.5625f, rot)
            val whole = ocrLineToPreviewBox(
                floatArrayOf(0f, 0f, 1f, 1f), crop, rot, rot, 1.0f, 0.5625f)
            // contains the box (pad), close to it (<4% preview)
            assertTrue("rot $rot", whole[0] <= box[0] + 0.001f)
            assertTrue("rot $rot", whole[2] >= box[2] - 0.001f)
            assertTrue("rot $rot", whole[1] <= box[1] + 0.001f)
            assertTrue("rot $rot", whole[3] >= box[3] - 0.001f)
            assertTrue(box[0] - whole[0] < 0.04f)
            assertTrue(whole[3] - box[3] < 0.04f)
            // center of crop maps to center of box
            val center = ocrLineToPreviewBox(
                floatArrayOf(0.45f, 0.45f, 0.55f, 0.55f),
                crop, rot, rot, 1.0f, 0.5625f)
            assertEquals(0.5f, (center[0] + center[2]) / 2, 0.01f)
            assertEquals(0.44f, (center[1] + center[3]) / 2, 0.01f)
        }
        // vertical mode: ocrRotation = rotation+270; a line at the
        // left of the rotated crop is the TOP of the column box
        val col = floatArrayOf(0.41f, 0.06f, 0.59f, 0.94f)
        val rot = 90; val ocrRot = (rot + 270) % 360
        val crop = accurateSensorCropFractions(col, 1.0f, 0.5625f, rot)
        val topLine = ocrLineToPreviewBox(
            floatArrayOf(0f, 0.2f, 0.25f, 0.8f),
            crop, ocrRot, rot, 1.0f, 0.5625f)
        assertTrue(topLine[3] < 0.5f) // upper half of preview
        assertTrue(topLine[0] >= col[0] - 0.04f)
        assertTrue(topLine[2] <= col[2] + 0.04f)
    }

    @Test fun displayCadenceOneSecondLatestWins() {
        val c = DisplayCadence<String>(1000L)
        // first update immediate (no blank first second)
        assertEquals("a", c.offer("a", 0))
        // fast switching inside the second: queued, latest wins,
        // intermediates never display
        assertNull(c.offer("b", 100))
        assertNull(c.offer("c", 300))
        assertNull(c.offer("d", 900))
        assertNull(c.poll(999))
        assertEquals("d", c.poll(1000))
        assertNull(c.poll(1500)) // nothing queued
        // next window measured from last applied tick
        assertNull(c.offer("e", 1500))
        assertNull(c.poll(1999))
        assertEquals("e", c.poll(2000))
        // offer exactly at/after interval applies immediately
        assertEquals("f", c.offer("f", 3000))
        // at most one display per second under a frame flood
        val flood = DisplayCadence<Int>(1000L)
        var shown = 0
        for (t in 0..5000 step 80) {
            if (flood.offer(t, t.toLong()) != null) shown++
            if (flood.poll(t.toLong()) != null) shown++
        }
        assertTrue("shown=$shown in 5s", shown in 5..7)
        // reset (scan again): next offer immediate; restartWindow
        // (photo capture) holds live updates for a full second
        c.reset(5000)
        assertEquals("g", c.offer("g", 5001))
        c.reset(6000, restartWindow = true)
        assertNull(c.offer("h", 6100))
        assertEquals("h", c.poll(7000))
    }
}
