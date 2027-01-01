package com.josh.kandong

import org.junit.Assert.*
import org.junit.Test

class DemoTest {

    @Test fun demoHasFourStepsInOrder() {
        assertEquals(4, DEMO_STEP_COUNT)
        assertEquals(4, DEMO_STEPS.size)
        // 1 box, 2 tap-for-meaning, 3 selection-only history,
        // 4 vertical + 1s refresh
        assertTrue(DEMO_STEPS[0].title.contains("scan box"))
        assertTrue(DEMO_STEPS[1].title.contains("Tap a word"))
        assertTrue(DEMO_STEPS[2].title.contains("History"))
        assertTrue(DEMO_STEPS[2].body.contains("Scanning alone adds nothing"))
        assertTrue(DEMO_STEPS[3].title.contains("Vertical"))
        assertTrue(DEMO_STEPS[3].body.contains("once"))
        DEMO_STEPS.forEach {
            assertTrue(it.title.isNotBlank())
            assertTrue(it.body.isNotBlank())
        }
    }

    @Test fun demoSampleWordsMatchSampleLine() {
        assertEquals("夜市很熱鬧", DEMO_SAMPLE_LINE)
        assertEquals(DEMO_SAMPLE_LINE,
            DEMO_SAMPLE_WORDS.joinToString("") { it.zh })
        val night = DEMO_SAMPLE_WORDS[0]
        assertEquals("yè shì", night.pinyin)
        assertEquals("night market", night.en)
        val lively = DEMO_SAMPLE_WORDS[2]
        assertTrue(lively.pinyin.startsWith("rè"))
        assertEquals("lively", lively.en)
        DEMO_SAMPLE_WORDS.forEach {
            assertTrue(it.zhuyin.isNotBlank())
            assertTrue(it.en.isNotBlank())
        }
    }

    @Test fun demoNavigationClamps() {
        assertEquals(1, demoNextStep(0))
        assertEquals(3, demoNextStep(2))
        assertEquals(3, demoNextStep(3))  // Next on last stays; UI shows Done
        assertEquals(0, demoPrevStep(0))
        assertEquals(1, demoPrevStep(2))
        assertFalse(demoIsLastStep(2))
        assertTrue(demoIsLastStep(3))
    }

    @Test fun demoShownOnceUnlessReplayed() {
        assertTrue(shouldShowDemo(demoSeen = false, replayRequested = false))
        assertFalse(shouldShowDemo(demoSeen = true, replayRequested = false))
        assertTrue(shouldShowDemo(demoSeen = true, replayRequested = true))
        assertTrue(shouldShowDemo(demoSeen = false, replayRequested = true))
    }

    @Test fun demoBoxAdjustmentDetection() {
        assertFalse(demoBoxAdjusted(DEMO_BOX_START.copyOf()))
        // tiny jitter does not count as trying it
        val jitter = DEMO_BOX_START.copyOf()
        jitter[0] += 0.01f
        assertFalse(demoBoxAdjusted(jitter))
        // real move (same helper the demo drag uses) counts
        val moved = moveScanBox(DEMO_BOX_START.copyOf(), 0.05f, 0f)
        assertTrue(demoBoxAdjusted(moved))
        // real corner resize counts
        val resized = resizeScanBox(DEMO_BOX_START.copyOf(),
            BoxHandle.BOTTOM_RIGHT, -0.1f, 0.05f)
        assertTrue(demoBoxAdjusted(resized))
    }

    @Test fun demoHistorySelectionOnlySemantics() {
        val night = DEMO_SAMPLE_WORDS[0]
        val lively = DEMO_SAMPLE_WORDS[2]
        // nothing tapped -> empty, like scanning without selecting
        var history = emptyList<ScanRecord>()
        assertTrue(history.isEmpty())
        // tap adds that word only
        history = demoHistoryTap(history, night, at = 1000)
        assertEquals(1, history.size)
        assertEquals("夜市", history[0].word)
        assertEquals(1, history[0].count)
        assertEquals("night market", history[0].en)
        // tap another word: newest on top
        history = demoHistoryTap(history, lively, at = 2000)
        assertEquals(listOf("熱鬧", "夜市"), history.map { it.word })
        // re-tap the older word: moves to top, count+1, no duplicate
        history = demoHistoryTap(history, night, at = 3000)
        assertEquals(2, history.size)
        assertEquals("夜市", history[0].word)
        assertEquals(2, history[0].count)
        assertEquals("熱鬧", history[1].word)
    }
}
