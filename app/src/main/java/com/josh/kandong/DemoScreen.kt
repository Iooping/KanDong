package com.josh.kandong

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// First-time demo (v0.10): 4 hands-on steps with sample data, no
// camera. Shown once (Store.demoSeen), skippable, replayable from
// the header "?". Series styling: cream/navy, sharp radii, one
// amber accent, single screen per step, no scrolling.
@Composable
fun DemoScreen(th: Theme, onFinish: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    // Step state lives here so going back a step keeps the user's
    // adjustments/selections instead of resetting the exercise.
    var boxL by remember { mutableFloatStateOf(DEMO_BOX_START[0]) }
    var boxT by remember { mutableFloatStateOf(DEMO_BOX_START[1]) }
    var boxR by remember { mutableFloatStateOf(DEMO_BOX_START[2]) }
    var boxB by remember { mutableFloatStateOf(DEMO_BOX_START[3]) }
    var meaningWord by remember { mutableStateOf<DictEntry?>(null) }
    var demoHistory by remember { mutableStateOf<List<ScanRecord>>(emptyList()) }
    var lastTapped by remember { mutableStateOf<String?>(null) }
    var verticalSample by remember { mutableStateOf(true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(th, 30)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("示範 Demo", fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold, color = th.ink,
                    maxLines = 1, softWrap = false)
                Text("Sample text only — no camera needed.",
                    fontSize = 12.sp, color = th.muted,
                    maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis)
            }
            Text("Step ${step + 1} of $DEMO_STEP_COUNT",
                fontSize = 12.sp, color = th.muted,
                maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height(12.dp))
        Text(DEMO_STEPS[step].title, fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold, color = th.ink)
        Spacer(Modifier.height(4.dp))
        Text(DEMO_STEPS[step].body, fontSize = 14.sp, color = th.muted,
            modifier = Modifier.heightIn(min = 58.dp))
        Spacer(Modifier.height(12.dp))

        // Interactive stage: fixed share of the screen per step.
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .background(th.card, RoundedCornerShape(8.dp))
                .border(1.dp, th.hairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            when (step) {
                0 -> DemoBoxStage(th,
                    floatArrayOf(boxL, boxT, boxR, boxB)) { b ->
                    boxL = b[0]; boxT = b[1]; boxR = b[2]; boxB = b[3]
                }
                1 -> DemoMeaningStage(th, meaningWord) { meaningWord = it }
                2 -> DemoHistoryStage(th, demoHistory, lastTapped) { word ->
                    demoHistory = demoHistoryTap(
                        demoHistory, word, System.currentTimeMillis())
                    lastTapped = word.zh
                }
                else -> DemoVerticalStage(th, verticalSample) {
                    verticalSample = it
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            DemoButton(th, "Skip", primary = false,
                modifier = Modifier.width(88.dp).fillMaxHeight()) { onFinish() }
            // Progress dots (sharp squares per series design);
            // tapping a dot jumps to that step.
            Row(Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                repeat(DEMO_STEP_COUNT) { i ->
                    Box(
                        Modifier.size(28.dp).clickable { step = i },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(if (i == step) 10.dp else 8.dp)
                            .background(
                                if (i == step) th.amber else th.hairline,
                                RoundedCornerShape(2.dp)))
                    }
                }
            }
            DemoButton(th,
                if (demoIsLastStep(step)) "Done" else "Next",
                primary = true,
                modifier = Modifier.width(104.dp).fillMaxHeight()) {
                if (demoIsLastStep(step)) onFinish()
                else step = demoNextStep(step)
            }
        }
    }
}

@Composable
private fun DemoButton(
    th: Theme, label: String, primary: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Box(
        modifier
            .background(if (primary) th.primary else th.bg,
                RoundedCornerShape(6.dp))
            .border(1.dp, if (primary) th.primary else th.hairline,
                RoundedCornerShape(6.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 15.sp, maxLines = 1, softWrap = false,
            fontWeight = if (primary) FontWeight.SemiBold
                else FontWeight.Normal,
            color = if (primary) th.onPrimary else th.primary)
    }
}

@Composable
private fun DemoFeedback(th: Theme, done: Boolean, text: String) {
    Text(text, fontSize = 13.sp, maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = if (done) th.success else th.muted,
        modifier = Modifier.heightIn(min = 34.dp).padding(top = 10.dp))
}

// Step 1: drag the sample box / its corners over sample lines.
// Same geometry helpers as the real scan box (moveScanBox /
// resizeScanBox), so the gesture the user learns is the real one.
@Composable
private fun DemoBoxStage(
    th: Theme, box: FloatArray, onBox: (FloatArray) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Pal.Navy)
        ) {
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Text("我要一杯咖啡", fontSize = 24.sp,
                    color = Pal.MutedDark, letterSpacing = 4.sp,
                    maxLines = 1, softWrap = false)
                Text(DEMO_SAMPLE_LINE, fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold, color = Pal.Cream,
                    letterSpacing = 4.sp, maxLines = 1, softWrap = false)
                Text("捷運站在哪裡", fontSize = 24.sp,
                    color = Pal.MutedDark, letterSpacing = 4.sp,
                    maxLines = 1, softWrap = false)
            }
            val bx = box[0] * wPx; val by = box[1] * hPx
            val bw = (box[2] - box[0]) * wPx
            val bh = (box[3] - box[1]) * hPx
            Box(
                Modifier.offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                    .size(with(density) { bw.toDp() },
                        with(density) { bh.toDp() })
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            onBox(moveScanBox(box,
                                drag.x / wPx, drag.y / hPx))
                        }
                    }
            ) { ScanCorners() }
            // Corner handles (44dp), drawn last so they win overlaps.
            val corners = listOf(
                BoxHandle.TOP_LEFT to (bx to by),
                BoxHandle.TOP_RIGHT to (bx + bw to by),
                BoxHandle.BOTTOM_LEFT to (bx to by + bh),
                BoxHandle.BOTTOM_RIGHT to (bx + bw to by + bh)
            )
            corners.forEach { (handle, pos) ->
                Box(
                    Modifier.offset {
                            IntOffset(
                                (pos.first - 22 * density.density).roundToInt(),
                                (pos.second - 22 * density.density).roundToInt())
                        }
                        .size(44.dp)
                        .pointerInput(handle) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                onBox(resizeScanBox(box, handle,
                                    drag.x / wPx, drag.y / hPx))
                            }
                        }
                )
            }
        }
        val adjusted = demoBoxAdjusted(box)
        DemoFeedback(th, adjusted,
            if (adjusted) "✓ That's it — the scan screen box moves " +
                "and resizes the same way."
            else "Try it: drag the box, or drag a corner to resize.")
    }
}

/** Amber scan corners + hairline frame, same as the scan screen. */
@Composable
private fun ScanCorners() {
    Canvas(Modifier.fillMaxSize()) {
        val sw = 3.dp.toPx(); val L = 28.dp.toPx()
        val col = Pal.AmberDark
        drawLine(col, Offset(0f, 0f), Offset(L, 0f), sw)
        drawLine(col, Offset(0f, 0f), Offset(0f, L), sw)
        drawLine(col, Offset(size.width - L, 0f), Offset(size.width, 0f), sw)
        drawLine(col, Offset(size.width, 0f), Offset(size.width, L), sw)
        drawLine(col, Offset(0f, size.height), Offset(L, size.height), sw)
        drawLine(col, Offset(0f, size.height - L), Offset(0f, size.height), sw)
        drawLine(col, Offset(size.width - L, size.height),
            Offset(size.width, size.height), sw)
        drawLine(col, Offset(size.width, size.height - L),
            Offset(size.width, size.height), sw)
        drawRect(Pal.Cream.copy(alpha = 0.35f), Offset.Zero, size,
            style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun DemoSeenChips(
    th: Theme, selectedZh: String?, onTap: (DictEntry) -> Unit
) {
    Text("看見 SEEN", fontSize = 9.sp, letterSpacing = 1.6.sp,
        color = th.muted, maxLines = 1, softWrap = false)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        DEMO_SAMPLE_WORDS.forEach { word ->
            val sel = word.zh == selectedZh
            Text(word.zh, fontSize = 26.sp, maxLines = 1, softWrap = false,
                fontWeight = if (sel) FontWeight.SemiBold
                    else FontWeight.Normal,
                color = if (sel) th.onPrimary else th.ink,
                modifier = Modifier
                    .background(if (sel) th.primary else Color.Transparent,
                        RoundedCornerShape(6.dp))
                    .clickable { onTap(word) }
                    .padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
}

// Step 2: tap a sample SEEN chip, meaning appears below.
@Composable
private fun DemoMeaningStage(
    th: Theme, selected: DictEntry?, onTap: (DictEntry) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        DemoSeenChips(th, selected?.zh, onTap)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
        Spacer(Modifier.height(12.dp))
        if (selected == null) {
            Text("Tap one of the words above.", fontSize = 14.sp,
                color = th.muted)
        } else {
            Row(verticalAlignment = Alignment.Top) {
                Text(selected.zh, fontSize = 32.sp,
                    fontWeight = FontWeight.SemiBold, color = th.ink,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.widthIn(max = 168.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(selected.pinyin, fontSize = 16.sp,
                        color = th.primary, maxLines = 1, softWrap = false)
                    Text(selected.zhuyin, fontSize = 14.sp,
                        color = th.primary, maxLines = 1, softWrap = false)
                    Text(selected.en, fontSize = 16.sp, color = th.ink)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("On the scan screen, an example sentence and a usage " +
            "note appear under the meaning.",
            fontSize = 12.sp, color = th.muted)
    }
}

// Step 3: tapping a chip adds it to a demo-only History list;
// scanning (here: just looking at the line) adds nothing.
@Composable
private fun DemoHistoryStage(
    th: Theme, demoHistory: List<ScanRecord>, lastTapped: String?,
    onTap: (DictEntry) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        DemoSeenChips(th, lastTapped, onTap)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("紀錄 HISTORY", fontSize = 9.sp, letterSpacing = 1.6.sp,
                color = th.muted, maxLines = 1, softWrap = false)
            if (lastTapped != null) {
                Spacer(Modifier.width(8.dp))
                val count = demoHistory.firstOrNull()
                    ?.takeIf { it.word == lastTapped }?.count ?: 1
                Text(
                    if (count > 1) "已加入紀錄 ✓ $lastTapped ×$count"
                    else "已加入紀錄 ✓ $lastTapped",
                    fontSize = 11.sp, color = th.success,
                    maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (demoHistory.isEmpty()) {
            Text("Empty. The line above was only shown, not tapped — " +
                "tap a word to add it here.",
                fontSize = 14.sp, color = th.muted)
        } else {
            demoHistory.forEach { record ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(record.word, fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold, color = th.ink,
                        maxLines = 1, softWrap = false)
                    if (record.count > 1) Text(" ×${record.count}",
                        fontSize = 13.sp, color = th.muted,
                        maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(10.dp))
                    Text("${record.pinyin} · ${record.en}",
                        fontSize = 12.sp, color = th.muted,
                        maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f))
                }
                Box(Modifier.fillMaxWidth().height(1.dp)
                    .background(th.hairline))
            }
            Spacer(Modifier.height(8.dp))
            Text("Tap the same word again: it moves to the top " +
                "with ×2, never a second row.",
                fontSize = 12.sp, color = th.muted)
        }
        Spacer(Modifier.weight(1f))
        Text("Demo only — your real History is not changed.",
            fontSize = 12.sp, color = th.muted)
    }
}

// Step 4: vertical column sample + a once-a-second refresh ticker.
@Composable
private fun DemoVerticalStage(
    th: Theme, vertical: Boolean, onVertical: (Boolean) -> Unit
) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { delay(1000); tick++ }
    }
    Column(Modifier.fillMaxSize()) {
        FilterChips(th, listOf("橫式 Horizontal", "直式 Vertical"),
            if (vertical) 1 else 0) { onVertical(it == 1) }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().height(196.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Pal.Navy),
            contentAlignment = Alignment.Center
        ) {
            if (vertical) {
                Box(Modifier.size(64.dp, 176.dp)) {
                    ScanCorners()
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        DEMO_SAMPLE_LINE.forEach { ch ->
                            Text(ch.toString(), fontSize = 22.sp,
                                color = Pal.Cream,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1, softWrap = false)
                        }
                    }
                }
            } else {
                Box(Modifier.size(248.dp, 58.dp)) {
                    ScanCorners()
                    Text(DEMO_SAMPLE_LINE, fontSize = 24.sp,
                        color = Pal.Cream,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 4.sp,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.align(Alignment.Center))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Live cadence, demonstrated: the shown word changes at
        // most once per second and holds steady in between.
        Row(
            Modifier.fillMaxWidth()
                .background(th.warm, RoundedCornerShape(6.dp))
                .border(1.dp, th.hairline, RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("穩定 stable ✓", fontSize = 12.sp, color = th.success,
                maxLines = 1, softWrap = false)
            Spacer(Modifier.width(12.dp))
            Text(DEMO_SAMPLE_WORDS[tick % DEMO_SAMPLE_WORDS.size].zh,
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                color = th.ink, maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            Text("refreshes 1× / second", fontSize = 12.sp,
                color = th.muted, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.weight(1f))
        Text("Photo and gallery results appear right away; live " +
            "results hold steady between refreshes.",
            fontSize = 12.sp, color = th.muted)
    }
}
