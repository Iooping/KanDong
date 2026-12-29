package com.josh.kandong

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// XueDong v0.4 harmonic palette — minimalist, geometric, sharp.
object Pal {
    val DeepBlue = Color(0xFF1B3A8F)
    val Primary = Color(0xFF2451C6)
    val Cream = Color(0xFFFAF7F1)
    val Ink = Color(0xFF17233B)
    val Muted = Color(0xFF66738C)
    val Hairline = Color(0xFFE4DCCB)
    val Amber = Color(0xFFD97706)
    val Navy = Color(0xFF0E1524)
    val NavyCard = Color(0xFF16203A)
    val PrimaryTint = Color(0xFF7AA2FF)
    val AmberDark = Color(0xFFF5B544)
    val HairlineDark = Color(0xFF26324D)
    val White = Color(0xFFFFFFFF)
}

data class Theme(
    val bg: Color, val card: Color, val ink: Color, val muted: Color,
    val hairline: Color, val primary: Color, val amber: Color, val deep: Color
)

fun themeFor(dark: Boolean) = if (dark) Theme(
    Pal.Navy, Pal.NavyCard, Color(0xFFF2EEE3), Color(0xFF9AA7C2),
    Pal.HairlineDark, Pal.PrimaryTint, Pal.AmberDark, Pal.DeepBlue
) else Theme(
    Pal.Cream, Pal.White, Pal.Ink, Pal.Muted, Pal.Hairline,
    Pal.Primary, Pal.Amber, Pal.DeepBlue
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        setContent { KanDongApp() }
    }
}

private enum class Tab { SCAN, SAVED, HISTORY }

@Composable
fun KanDongApp() {
    val context = LocalContext.current
    val store = remember { Store(context) }
    val dict = remember { Dictionary() }
    val examples = remember { Examples() }
    val converter = remember { IcuWithBundledFallbackConverter() }
    val speaker = remember { Speaker(context) }
    var dictReady by remember { mutableStateOf(false) }
    var darkOverride by remember { mutableStateOf(store.darkMode) }
    val dark = darkOverride ?: isSystemInDarkTheme()
    val th = themeFor(dark)
    var tab by remember { mutableStateOf(Tab.SCAN) }
    var savedTick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { dict.load(context.assets.open("cedict.tsv.gz")) }
            runCatching {
                examples.load(context.assets.open("examples.json")
                    .bufferedReader().readText())
            }
        }
        dictReady = dict.loaded
    }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(
            primary = Pal.PrimaryTint, background = Pal.Navy,
            surface = Pal.NavyCard, onBackground = Color(0xFFF2EEE3)
        ) else lightColorScheme(
            primary = Pal.Primary, background = Pal.Cream,
            surface = Pal.White, onBackground = Pal.Ink
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = th.bg) {
            // Edge-to-edge (targetSdk 35): keep header below the
            // status bar — v0.2 drew "KanDong 看懂" under it, cut off.
            Column(Modifier.fillMaxSize().statusBarsPadding()
                .navigationBarsPadding()) {
                Header(th, tab, { tab = it }, dark) {
                    darkOverride = !dark; store.darkMode = !dark; store.persist()
                }
                when (tab) {
                    Tab.SCAN -> ScanScreen(th, dict, examples, converter,
                        speaker, store, dictReady) { savedTick++ }
                    Tab.SAVED -> SavedScreen(th, store, speaker, savedTick) {
                        savedTick++
                    }
                    Tab.HISTORY -> HistoryScreen(th, store, speaker)
                }
            }
        }
    }
}

@Composable
private fun LogoMark(th: Theme, size: Int = 34) {
    Canvas(Modifier.size(size.dp)) {
        val u = this.size.minDimension / 6f
        drawRect(Pal.DeepBlue, Offset(0f, 0f), Size(6 * u, 6 * u))
        // scan corners (cream) + amber center dot — geometric, sharp
        val c = Pal.Cream; val w = u * 0.55f; val L = u * 1.5f
        val inset = u * 0.9f; val far = 6 * u - inset
        // TL
        drawRect(c, Offset(inset, inset), Size(L, w))
        drawRect(c, Offset(inset, inset), Size(w, L))
        // TR
        drawRect(c, Offset(far - L, inset), Size(L, w))
        drawRect(c, Offset(far - w, inset), Size(w, L))
        // BL
        drawRect(c, Offset(inset, far - w), Size(L, w))
        drawRect(c, Offset(inset, far - L), Size(w, L))
        // BR
        drawRect(c, Offset(far - L, far - w), Size(L, w))
        drawRect(c, Offset(far - w, far - L), Size(w, L))
        drawCircle(Pal.AmberDark, u * 0.62f, Offset(3 * u, 3 * u))
    }
}

@Composable
private fun Header(
    th: Theme, tab: Tab, onTab: (Tab) -> Unit, dark: Boolean, onDark: () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(th.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoMark(th)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("KanDong 看懂", fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                    color = th.ink)
                Text("UNDERSTAND BY SEEING · OFFLINE", fontSize = 9.sp,
                    letterSpacing = 1.6.sp, color = th.muted)
            }
            Spacer(Modifier.weight(1f))
            Text(if (dark) "☀" else "◐", fontSize = 20.sp, color = th.primary,
                modifier = Modifier.clickable { onDark() }.padding(8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            listOf(Tab.SCAN to "掃描 Scan", Tab.SAVED to "收藏 Saved",
                Tab.HISTORY to "紀錄 History").forEach { (t, label) ->
                val sel = t == tab
                Column(
                    Modifier.weight(1f).clickable { onTab(t) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(label, fontSize = 14.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (sel) th.primary else th.muted)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp)
                        .background(if (sel) th.amber else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
    }
}

// ---------------- Scan ----------------

@Composable
private fun ScanScreen(
    th: Theme, dict: Dictionary, examples: Examples,
    converter: ScriptConverter, speaker: Speaker, store: Store,
    dictReady: Boolean, onSaved: () -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA) }

    // scan box as fractions of preview (left, top, right, bottom)
    // Calm mode: small one-line box by default (was 0.30-0.52, which
    // captured half the page and flooded the SEEN area).
    var boxL by remember { mutableFloatStateOf(0.12f) }
    var boxT by remember { mutableFloatStateOf(0.38f) }
    var boxR by remember { mutableFloatStateOf(0.88f) }
    var boxB by remember { mutableFloatStateOf(0.50f) }
    var paused by remember { mutableStateOf(false) }
    var spanLines by remember { mutableStateOf(store.spanLines) }
    var torch by remember { mutableStateOf(false) }
    var recognized by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Aim at one line") }
    var isStable by remember { mutableStateOf(false) }
    val stabilizer = remember { OcrStabilizer() }
    val gate = remember { SelectionGate() }
    var selected by remember { mutableStateOf<DictEntry?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var stillMode by remember { mutableStateOf(false) }
    var previewAspect by remember { mutableFloatStateOf(1f) }
    val verticalNow = isVerticalBox(
        floatArrayOf(boxL, boxT, boxR, boxB), previewAspect)
    val cameraRef = remember { arrayOfNulls<Camera>(1) }
    val captureRef = remember { arrayOfNulls<ImageCapture>(1) }
    val previewRef = remember { arrayOfNulls<PreviewView>(1) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun selectFirstWord(text: String) {
        selected = segmentTokens(dict, text)
            .firstOrNull { it.entry != null }?.entry
        expanded = false
    }

    // Live camera: debounced through the stabilizer. The screen only
    // changes when a result is stable (~3 frames / 600ms); blur and
    // garble frames hold the last stable text. The panel word stays
    // put unless the gate allows auto-select (first stable result,
    // "scan again", or a significant box move).
    fun applyCameraText(raw: String) {
        val trad = converter.toTraditional(raw)
        val newlyStable = stabilizer.feed(
            trad, spanLines, System.currentTimeMillis())
        if (newlyStable == null) {
            if (stabilizer.settling && !isStable) status = "Hold steady…"
            return
        }
        recognized = newlyStable
        stillMode = false
        isStable = true
        status = "穩定 stable ✓"
        if (gate.onStableText(selected != null)) selectFirstWord(newlyStable)
    }

    // Explicit capture (photo/gallery): immediate, auto-selects.
    fun applyText(raw: String, source: String) {
        val trad = cleanOcrText(converter.toTraditional(raw), spanLines)
        if (trad.isEmpty()) return
        stabilizer.forceStable(trad)
        recognized = trad
        isStable = true
        status = source
        gate.armRescan(floatArrayOf(boxL, boxT, boxR, boxB))
        if (gate.onStableText(selected != null)) selectFirstWord(trad)
    }

    fun armRescan(message: String) {
        gate.armRescan(floatArrayOf(boxL, boxT, boxR, boxB))
        stabilizer.resetCandidate()
        isStable = false
        status = message
    }

    // stable live text -> history (debounced)
    LaunchedEffect(recognized, paused) {
        if (recognized.isNotBlank() && !stillMode) {
            delay(6000)
            store.addHistory(recognized, "camera")
        }
    }

    val recognizer = remember {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    DisposableEffect(Unit) { onDispose { runCatching { recognizer.close() } } }

    fun ocrBitmap(bitmap: Bitmap, source: String) {
        stillMode = true
        status = "Reading photo…"
        // Vertical box: rotate the capture 90° CCW so a top-to-bottom
        // column becomes a left-to-right line for OCR.
        val ocrBmp = if (verticalNow) {
            val m = android.graphics.Matrix().apply { postRotate(-90f) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        } else bitmap
        recognizer.process(InputImage.fromBitmap(ocrBmp, 0))
            .addOnSuccessListener { result ->
                val lines = result.textBlocks.flatMap { it.lines }
                    .map { it.text.trim() }.filter { it.isNotEmpty() }
                val text = if (spanLines) lines.joinToString("\n")
                    else lines.firstOrNull().orEmpty()
                if (text.isBlank()) status = "No Chinese text found in photo"
                else {
                    applyText(text, source)
                    store.addHistory(converter.toTraditional(text), source)
                }
            }
            .addOnFailureListener { status = "OCR failed: ${it.message}" }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeDownsampled(context, uri) }
            if (bmp != null) ocrBitmap(bmp, "Gallery photo")
            else status = "Could not open that image"
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Camera area — minimized (v0.3): shares the remaining height
        // with the word panel instead of taking all of it, so SEEN +
        // meaning/example/usage get real room. Preview is roughly
        // 45-50% of the screen; expanding the panel shrinks it more.
        BoxWithConstraints(
            Modifier.fillMaxWidth()
                .weight(if (expanded) 0.8f else 1.1f)
                .background(Color.Black)
        ) {
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            val aspect = maxWidth.value / maxHeight.value
            if (kotlin.math.abs(previewAspect - aspect) > 0.01f)
                previewAspect = aspect
            if (hasPermission) {
                CameraPreview(
                    paused = paused, spanLines = spanLines,
                    box = floatArrayOf(boxL, boxT, boxR, boxB),
                    previewAspect = previewAspect,
                    recognizer = recognizer,
                    onText = { applyCameraText(it) },
                    onCamera = { cam, cap, pv ->
                        cameraRef[0] = cam; captureRef[0] = cap; previewRef[0] = pv
                    },
                    onError = { status = it }
                )
            } else {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Camera permission needed", color = Pal.Cream, fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("KanDong reads characters on-device only. " +
                        "Nothing leaves your phone — the app has no internet permission.",
                        color = Color(0xFFC9D2E8), fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    SharpButton(th, "Allow camera") {
                        permLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            }
            // tap outside box = focus (under the box/handles so
            // drags on the box itself are never stolen by tap focus)
            if (hasPermission) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val pv = previewRef[0]; val cam = cameraRef[0]
                        if (pv != null && cam != null) {
                            val point = pv.meteringPointFactory
                                .createPoint(offset.x, offset.y)
                            runCatching {
                                cam.cameraControl.startFocusAndMetering(
                                    FocusMeteringAction.Builder(point).build())
                            }
                        }
                    }
                })
            }
            // Scan box overlay: drag inside to move anywhere; drag any
            // corner OR edge to resize freely — any aspect ratio,
            // including a tall narrow column for vertical writing.
            if (hasPermission) {
                fun onBoxDragEnd() {
                    if (gate.onBoxMoved(floatArrayOf(boxL, boxT, boxR, boxB))) {
                        stabilizer.resetCandidate()
                        isStable = false
                        status = "Hold steady…"
                    }
                }
                fun setBox(b: FloatArray) {
                    boxL = b[0]; boxT = b[1]; boxR = b[2]; boxB = b[3]
                }
                val bx = boxL * wPx; val by = boxT * hPx
                val bw = (boxR - boxL) * wPx; val bh = (boxB - boxT) * hPx
                Box(
                    Modifier.offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                        .size(with(density) { bw.toDp() }, with(density) { bh.toDp() })
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { onBoxDragEnd() }
                            ) { change, drag ->
                                change.consume()
                                setBox(moveScanBox(
                                    floatArrayOf(boxL, boxT, boxR, boxB),
                                    drag.x / wPx, drag.y / hPx))
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val sw = 3.dp.toPx(); val L = 28.dp.toPx()
                        val col = Pal.AmberDark
                        // corners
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
                        // hairline frame + crosshair
                        drawRect(Color.White.copy(alpha = 0.35f), Offset.Zero, size,
                            style = Stroke(1.dp.toPx()))
                        val cx = size.width / 2; val cy = size.height / 2; val r = 10.dp.toPx()
                        drawLine(col, Offset(cx - r, cy), Offset(cx + r, cy), sw)
                        drawLine(col, Offset(cx, cy - r), Offset(cx, cy + r), sw)
                    }
                }
                // Free resize handles: 4 corners (44dp) + 4 edges.
                // Edge handles span the full side so a tall narrow
                // vertical box is easy to widen/narrow precisely.
                val handleDp = 44f; val edgeDp = 36f
                // edges first, corners last (corners win at overlaps)
                val handles = listOf(
                    listOf(BoxHandle.TOP.toFloat(), bx + bw / 2, by,
                        (bw / density.density).coerceAtLeast(edgeDp), edgeDp),
                    listOf(BoxHandle.BOTTOM.toFloat(), bx + bw / 2, by + bh,
                        (bw / density.density).coerceAtLeast(edgeDp), edgeDp),
                    listOf(BoxHandle.LEFT.toFloat(), bx, by + bh / 2,
                        edgeDp, (bh / density.density).coerceAtLeast(edgeDp)),
                    listOf(BoxHandle.RIGHT.toFloat(), bx + bw, by + bh / 2,
                        edgeDp, (bh / density.density).coerceAtLeast(edgeDp)),
                    listOf(BoxHandle.TOP_LEFT.toFloat(), bx, by, handleDp, handleDp),
                    listOf(BoxHandle.TOP_RIGHT.toFloat(), bx + bw, by, handleDp, handleDp),
                    listOf(BoxHandle.BOTTOM_LEFT.toFloat(), bx, by + bh, handleDp, handleDp),
                    listOf(BoxHandle.BOTTOM_RIGHT.toFloat(), bx + bw, by + bh, handleDp, handleDp)
                )
                handles.forEach { h ->
                    val handle = h[0].toInt()
                    Box(
                        Modifier.offset {
                                IntOffset(
                                    (h[1] - h[3] * density.density / 2).roundToInt(),
                                    (h[2] - h[4] * density.density / 2).roundToInt())
                            }
                            .size(h[3].dp, h[4].dp)
                            .pointerInput(handle) {
                                detectDragGestures(
                                    onDragEnd = { onBoxDragEnd() }
                                ) { change, drag ->
                                    change.consume()
                                    setBox(resizeScanBox(
                                        floatArrayOf(boxL, boxT, boxR, boxB),
                                        handle, drag.x / wPx, drag.y / hPx))
                                }
                            }
                    )
                }
            }
            // status pill
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.55f),
                        RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    if (!dictReady) "Loading dictionary…" else status,
                    color = Pal.Cream, fontSize = 12.sp)
            }
        }

        // Controls row (Pleco-like: focus / pause / span lines + torch/capture/gallery)
        Row(
            Modifier.fillMaxWidth().background(th.card)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlBtn(th, "↻", "scan again") {
                armRescan("Hold steady…")
            }
            ControlBtn(th, if (paused) "▶" else "❚❚", if (paused) "resume" else "pause",
                active = paused) {
                paused = !paused
                if (paused && recognized.isNotBlank())
                    store.addHistory(recognized, "camera")
                status = if (paused) "Paused — tap a word" else "Hold steady…"
            }
            ControlBtn(th, "⤓", if (spanLines) "span lines" else "one line",
                active = spanLines) {
                spanLines = !spanLines
                store.spanLines = spanLines; store.persist()
                if (!verticalNow) {
                    // Box height follows the mode: one line stays slim.
                    // (Never reshape a vertical column box.)
                    val center = (boxT + boxB) / 2f
                    val half = if (spanLines) 0.12f else 0.06f
                    boxT = (center - half).coerceIn(0f, 1f - 2 * half)
                    boxB = boxT + 2 * half
                }
                armRescan(if (spanLines) "Span lines — hold steady…"
                    else "One line — hold steady…")
            }
            ControlBtn(th, "↕", if (verticalNow) "直式 vertical" else "vertical",
                active = verticalNow) {
                if (verticalNow) {
                    // back to a wide slim horizontal line box
                    boxL = 0.12f; boxR = 0.88f; boxT = 0.38f; boxB = 0.50f
                    armRescan("One line — hold steady…")
                } else {
                    // tall narrow column for vertical writing; drag any
                    // corner/edge from here to fine-tune freely
                    boxL = 0.41f; boxR = 0.59f; boxT = 0.06f; boxB = 0.94f
                    armRescan("直式 vertical — hold steady…")
                }
            }
            ControlBtn(th, "⚡", "torch", active = torch) {
                val cam = cameraRef[0]
                if (cam?.cameraInfo?.hasFlashUnit() == true) {
                    torch = !torch
                    runCatching { cam.cameraControl.enableTorch(torch) }
                } else status = "No flash on this camera"
            }
            ControlBtn(th, "◉", "photo") {
                val cap = captureRef[0]
                if (cap == null) status = "Camera not ready"
                else cap.takePicture(Executors.newSingleThreadExecutor(),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val bmp = imageProxyToBitmap(image)
                            image.close()
                            if (bmp != null) ocrBitmap(bmp, "Photo")
                            else status = "Photo capture failed"
                        }
                        override fun onError(e: ImageCaptureException) {
                            status = "Photo failed: ${e.message}"
                        }
                    })
            }
            ControlBtn(th, "▦", "gallery") { galleryLauncher.launch("image/*") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))

        // Recognized text: ONE calm line, fixed height so the layout
        // never jumps; larger type, words scroll horizontally.
        run {
            val tokens = remember(recognized, dictReady) {
                if (recognized.isBlank()) emptyList()
                else segmentTokens(dict, recognized)
            }
            Column(Modifier.fillMaxWidth().background(th.bg)
                .height(86.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (verticalNow) "看見 SEEN · 直式" else "看見 SEEN",
                        fontSize = 9.sp, letterSpacing = 1.6.sp,
                        color = th.muted)
                    if (isStable && recognized.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text("✓ stable", fontSize = 10.sp, color = th.amber)
                    }
                    Spacer(Modifier.weight(1f))
                    if (recognized.isNotBlank()) {
                        Text("copy", fontSize = 12.sp, color = th.primary,
                            modifier = Modifier.clickable {
                                copyText(context, recognized)
                                Toast.makeText(context, "Copied",
                                    Toast.LENGTH_SHORT).show()
                            }.padding(4.dp))
                        Text("listen", fontSize = 12.sp, color = th.primary,
                            modifier = Modifier.clickable {
                                speaker.speak(recognized)
                            }.padding(4.dp))
                    }
                }
                if (tokens.isEmpty()) {
                    Text("—", fontSize = 26.sp, color = th.muted)
                } else {
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tokens.forEach { tok ->
                            val isSel = tok.entry != null &&
                                tok.entry.zh == selected?.zh
                            Text(
                                tok.text, fontSize = 26.sp,
                                fontWeight = if (isSel) FontWeight.SemiBold
                                    else FontWeight.Normal,
                                color = when {
                                    isSel -> Pal.White
                                    tok.entry != null -> th.ink
                                    else -> th.muted
                                },
                                modifier = Modifier
                                    .background(
                                        if (isSel) th.primary
                                        else Color.Transparent,
                                        RoundedCornerShape(4.dp))
                                    .clickable(enabled = tok.entry != null) {
                                        selected = tok.entry
                                        expanded = false
                                        gate.onManualTap()
                                    }
                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
        }

        // Real-time meaning / example / usage panel
        WordPanel(th, selected, examples, speaker, store, expanded,
            { expanded = !expanded }, onSaved,
            Modifier.weight(if (expanded) 1.6f else 1f))
    }
}

@Composable
private fun ControlBtn(
    th: Theme, glyph: String, label: String, active: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        Modifier.clickable { onClick() }.padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(glyph, fontSize = 18.sp, color = if (active) th.amber else th.ink)
        Text(label, fontSize = 9.sp, color = if (active) th.amber else th.muted)
    }
}

@Composable
private fun SharpButton(th: Theme, label: String, onClick: () -> Unit) {
    Box(
        Modifier.background(th.primary, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) { Text(label, color = Pal.White, fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun WordPanel(
    th: Theme, entry: DictEntry?, examples: Examples, speaker: Speaker,
    store: Store, expanded: Boolean, onExpand: () -> Unit, onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxWidth().background(th.card)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (entry == null) {
            Text("意思 MEANING", fontSize = 9.sp, letterSpacing = 1.6.sp,
                color = th.muted)
            Spacer(Modifier.height(6.dp))
            Text("Aim the box at Chinese characters — meaning, example and " +
                "how to use it appear here in real time.",
                fontSize = 14.sp, color = th.muted)
            return@Column
        }
        val example = remember(entry.zh, examples.loaded) {
            examples.forWord(entry)
        }
        val usage = remember(entry.zh, examples.loaded) {
            examples.usageNote(entry, example)
        }
        Row(verticalAlignment = Alignment.Top) {
            Text(entry.zh, fontSize = 34.sp, fontWeight = FontWeight.SemiBold,
                color = th.ink)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.pinyin, fontSize = 16.sp, color = th.primary)
                Text(entry.zhuyin, fontSize = 14.sp, color = th.muted)
                Text(if (expanded) entry.allDefs else entry.en,
                    fontSize = 16.sp, color = th.ink,
                    maxLines = if (expanded) 6 else 2,
                    overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("▶ listen", fontSize = 13.sp, color = th.primary,
                    modifier = Modifier.clickable { speaker.speak(entry.zh) }
                        .padding(4.dp))
                val already = store.saved.any { it.zh == entry.zh }
                Text(if (already) "★ saved" else "☆ save", fontSize = 13.sp,
                    color = if (already) th.amber else th.primary,
                    modifier = Modifier.clickable {
                        val ok = store.saveWord(SavedWord(entry.zh, entry.pinyin,
                            entry.zhuyin, entry.en,
                            example?.exampleZh.orEmpty(),
                            System.currentTimeMillis()))
                        Toast.makeText(context,
                            if (ok) "Saved ${entry.zh}" else "Already saved",
                            Toast.LENGTH_SHORT).show()
                        onSaved()
                    }.padding(4.dp))
                Text(if (expanded) "▾ less" else "▸ more", fontSize = 13.sp,
                    color = th.primary,
                    modifier = Modifier.clickable { onExpand() }.padding(4.dp))
            }
        }
        if (example != null && example.exampleZh.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("例句 EXAMPLE", fontSize = 9.sp, letterSpacing = 1.6.sp,
                        color = th.muted)
                    Text(example.exampleZh, fontSize = 18.sp, color = th.ink)
                    if (expanded && example.examplePinyin.isNotBlank())
                        Text(example.examplePinyin, fontSize = 13.sp,
                            color = th.primary)
                    Text(example.exampleEn, fontSize = 14.sp, color = th.muted,
                        maxLines = if (expanded) 4 else 1,
                        overflow = TextOverflow.Ellipsis)
                }
                Text("▶", fontSize = 18.sp, color = th.primary,
                    modifier = Modifier.clickable {
                        speaker.speak(example.exampleZh)
                    }.padding(6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("用法 HOW TO USE", fontSize = 9.sp, letterSpacing = 1.6.sp,
            color = th.muted)
        Text(usage, fontSize = 14.sp, color = th.ink,
            maxLines = if (expanded) 8 else 2, overflow = TextOverflow.Ellipsis)
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Text("Source: CC-CEDICT" +
                (example?.let { " · example: ${it.source}" } ?: "") +
                " · offline", fontSize = 11.sp, color = th.muted)
        }
    }
}

// ---------------- Camera ----------------

@Composable
private fun CameraPreview(
    paused: Boolean, spanLines: Boolean, box: FloatArray,
    previewAspect: Float,
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    onText: (String) -> Unit,
    onCamera: (Camera, ImageCapture, PreviewView) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pausedState = remember { mutableStateOf(paused) }
    pausedState.value = paused
    val spanState = remember { mutableStateOf(spanLines) }
    spanState.value = spanLines
    val boxState = remember { mutableStateOf(box) }
    boxState.value = box
    val aspectState = remember { mutableStateOf(previewAspect) }
    aspectState.value = previewAspect
    val busy = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val lastRun = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val capture = ImageCapture.Builder().build()
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(
                            ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { proxy ->
                        val now = System.currentTimeMillis()
                        if (now - lastRun.get() < 300L) {
                            proxy.close()
                        } else {
                            lastRun.set(now)
                            analyzeFrame(proxy, recognizer, busy,
                                pausedState.value, spanState.value,
                                boxState.value, aspectState.value, onText)
                        }
                    }
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, analysis, capture)
                    onCamera(camera, capture, previewView)
                }.onFailure { onError("Camera failed: ${it.message}") }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}

@androidx.camera.core.ExperimentalGetImage
private fun analyzeFrame(
    proxy: ImageProxy,
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    busy: java.util.concurrent.atomic.AtomicBoolean,
    paused: Boolean, spanLines: Boolean, box: FloatArray,
    previewAspect: Float,
    onText: (String) -> Unit
) {
    val media = proxy.image
    if (paused || media == null || !busy.compareAndSet(false, true)) {
        proxy.close(); return
    }
    // Vertical writing: tall narrow box -> rotate the frame 90° CCW
    // for OCR so a top-to-bottom column becomes a left-to-right line
    // (column top = line left; right columns become upper lines, so
    // sort-by-top gives correct right-to-left column order). The box
    // fractions are transformed into the rotated coordinate space.
    val vertical = isVerticalBox(box, previewAspect)
    val ocrBox = if (vertical) verticalOcrBox(box) else box
    val rotation = if (vertical)
        (proxy.imageInfo.rotationDegrees + 270) % 360
        else proxy.imageInfo.rotationDegrees
    val imgW = if (rotation == 90 || rotation == 270) proxy.height else proxy.width
    val imgH = if (rotation == 90 || rotation == 270) proxy.width else proxy.height
    val image = InputImage.fromMediaImage(media, rotation)
    recognizer.process(image)
        .addOnSuccessListener { result ->
            val lines = result.textBlocks.flatMap { it.lines }
            val inBox = lines.filter { line ->
                val b = line.boundingBox ?: return@filter false
                val cx = b.centerX().toFloat() / max(1, imgW)
                val cy = b.centerY().toFloat() / max(1, imgH)
                cx in ocrBox[0]..ocrBox[2] && cy in ocrBox[1]..ocrBox[3]
            }.sortedBy { it.boundingBox?.top ?: 0 }
            val chosen = when {
                inBox.isEmpty() -> emptyList()
                spanLines -> inBox
                else -> listOf(inBox.minByOrNull {
                    val b = it.boundingBox!!
                    val cy = b.centerY().toFloat() / max(1, imgH)
                    kotlin.math.abs(cy - (ocrBox[1] + ocrBox[3]) / 2f)
                }!!)
            }
            val text = chosen.joinToString("\n") { it.text.trim() }
                .trim()
            if (text.isNotEmpty()) onText(text)
        }
        .addOnCompleteListener {
            busy.set(false)
            proxy.close()
        }
}

private fun imageProxyToBitmap(proxy: ImageProxy): Bitmap? = runCatching {
    val buffer = proxy.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    val rot = proxy.imageInfo.rotationDegrees
    if (bmp != null && rot != 0) {
        val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()) }
        bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }
    bmp
}.getOrNull()

private fun decodeDownsampled(context: Context, uri: Uri): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, opts)
    }
}.getOrNull()

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE)
        as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("KanDong", text))
}

// ---------------- Saved / History ----------------

@Composable
private fun SavedScreen(
    th: Theme, store: Store, speaker: Speaker, tick: Int, onChange: () -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("${store.saved.size} saved words", fontSize = 15.sp,
                color = th.muted)
            Spacer(Modifier.weight(1f))
            Text("export JSON", fontSize = 13.sp, color = th.primary,
                modifier = Modifier.clickable {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_TEXT, store.exportJson())
                        putExtra(Intent.EXTRA_SUBJECT, "KanDong saved words")
                    }
                    context.startActivity(Intent.createChooser(send, "Export"))
                }.padding(6.dp))
            Text("copy", fontSize = 13.sp, color = th.primary,
                modifier = Modifier.clickable {
                    copyText(context, store.exportJson())
                    Toast.makeText(context, "Export copied", Toast.LENGTH_SHORT).show()
                }.padding(6.dp))
        }
        if (store.saved.isEmpty()) {
            Text("No saved words yet. Scan a character and tap ☆ save.",
                color = th.muted, fontSize = 15.sp)
        }
        LazyColumn {
            items(store.saved.toList(), key = { it.zh }) { w ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(w.zh, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                            color = th.ink)
                        Text("${w.pinyin} · ${w.zhuyin}", fontSize = 13.sp,
                            color = th.primary)
                        Text(w.en, fontSize = 14.sp, color = th.ink)
                        if (w.note.isNotBlank())
                            Text(w.note, fontSize = 13.sp, color = th.muted)
                    }
                    Text("▶", fontSize = 18.sp, color = th.primary,
                        modifier = Modifier.clickable { speaker.speak(w.zh) }
                            .padding(8.dp))
                    Text("✕", fontSize = 16.sp, color = th.muted,
                        modifier = Modifier.clickable {
                            store.removeWord(w.zh); onChange()
                        }.padding(8.dp))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
            }
        }
        CrashLogRow(th)
    }
}

@Composable
private fun HistoryScreen(th: Theme, store: Store, speaker: Speaker) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("${store.history.size} scans", fontSize = 15.sp, color = th.muted,
            modifier = Modifier.padding(vertical = 12.dp))
        if (store.history.isEmpty())
            Text("No scans yet. Recognized text is saved here on this phone only.",
                color = th.muted, fontSize = 15.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(store.history.toList(), key = { it.at }) { h ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(h.text, fontSize = 19.sp, color = th.ink)
                        Text(h.source + " · " + java.text.SimpleDateFormat(
                            "MMM d, h:mm a", java.util.Locale.US)
                            .format(java.util.Date(h.at)),
                            fontSize = 12.sp, color = th.muted)
                    }
                    Text("▶", fontSize = 18.sp, color = th.primary,
                        modifier = Modifier.clickable { speaker.speak(h.text) }
                            .padding(8.dp))
                    Text("copy", fontSize = 13.sp, color = th.primary,
                        modifier = Modifier.clickable {
                            copyText(context, h.text)
                            Toast.makeText(context, "Copied",
                                Toast.LENGTH_SHORT).show()
                        }.padding(8.dp))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
            }
        }
        CrashLogRow(th)
    }
}

@Composable
private fun CrashLogRow(th: Theme) {
    val context = LocalContext.current
    val log = remember { CrashLog.read(context) }
    if (log == null) return
    var show by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row {
            Text("Last crash log saved", fontSize = 13.sp, color = th.amber)
            Spacer(Modifier.weight(1f))
            Text(if (show) "hide" else "view", fontSize = 13.sp,
                color = th.primary,
                modifier = Modifier.clickable { show = !show }.padding(4.dp))
            Text("share", fontSize = 13.sp, color = th.primary,
                modifier = Modifier.clickable {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, log)
                        putExtra(Intent.EXTRA_SUBJECT, "KanDong crash log")
                    }
                    context.startActivity(Intent.createChooser(send, "Share crash log"))
                }.padding(4.dp))
            Text("clear", fontSize = 13.sp, color = th.primary,
                modifier = Modifier.clickable { CrashLog.clear(context) }
                    .padding(4.dp))
        }
        if (show) Text(log, fontSize = 11.sp, color = th.muted,
            modifier = Modifier.heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()))
    }
}
