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
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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

// Dong series design (SERIES-DESIGN.md): one token set shared with
// TingDong/XueDong — deep blue, primary blue, cream, ink, muted,
// hairline, one amber accent; dark navy. Sharp radii, flat surfaces.
object Pal {
    val DeepBlue = Color(0xFF1B3A8F)
    val Primary = Color(0xFF2451C6)
    val Cream = Color(0xFFFAF7F1)
    val Surface = Color(0xFFFFFFFF)
    val WarmTint = Color(0xFFFFF8F0)
    val Ink = Color(0xFF17233B)
    val Muted = Color(0xFF66738C)
    val Hairline = Color(0xFFE4DCCB)
    val Amber = Color(0xFFD97706)
    val Success = Color(0xFF2E7D5B)
    val Danger = Color(0xFFDC2626)
    val Navy = Color(0xFF0E1524)
    val NavyCard = Color(0xFF16203A)
    val PrimaryTint = Color(0xFF7AA2FF)
    val AmberDark = Color(0xFFF5B544)
    val InkDark = Color(0xFFF2F5FB)
    val MutedDark = Color(0xFF9AA7C2)
    val HairlineDark = Color(0xFF26324D)
    val SuccessDark = Color(0xFF7FC8A9)
    val DangerDark = Color(0xFFF87171)
}

data class Theme(
    val bg: Color, val card: Color, val warm: Color, val ink: Color,
    val muted: Color, val hairline: Color, val primary: Color,
    val onPrimary: Color, val amber: Color, val deep: Color,
    val success: Color, val danger: Color
)

// onPrimary: cream on primary blue (light); navy on the light
// primary tint (dark) — cream on #7AA2FF would not be readable.
fun themeFor(dark: Boolean) = if (dark) Theme(
    Pal.Navy, Pal.NavyCard, Pal.NavyCard, Pal.InkDark, Pal.MutedDark,
    Pal.HairlineDark, Pal.PrimaryTint, Pal.Navy, Pal.AmberDark,
    Pal.DeepBlue, Pal.SuccessDark, Pal.DangerDark
) else Theme(
    Pal.Cream, Pal.Surface, Pal.WarmTint, Pal.Ink, Pal.Muted,
    Pal.Hairline, Pal.Primary, Pal.Cream, Pal.Amber, Pal.DeepBlue,
    Pal.Success, Pal.Danger
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        setContent { KanDongApp() }
    }
}

private enum class Tab { SCAN, SAVED, HISTORY }

/** One live-camera screen update, applied on the 1s cadence.
 *  [bounds] are detected-line rectangles in preview fractions. */
private data class DisplayUpdate(
    val text: String, val stable: Boolean,
    val bounds: List<FloatArray>
)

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
    // History "Re-scan" bumps this; ScanScreen arms a fresh scan.
    var rescanSignal by remember { mutableStateOf(0) }
    // Public build (assets/public-build.json, --public only):
    // sign-up/sign-in gate first; session persists offline.
    // Owner build has no such asset and never sees auth.
    val isPublic = remember { PublicBuild.isPublic(context) }
    var session by remember {
        mutableStateOf(
            if (isPublic) SessionStore.load(context) else null)
    }
    var showAccount by remember { mutableStateOf(false) }
    var updateInfo by remember {
        mutableStateOf<UpdateCheck.UpdateInfo?>(null)
    }
    // v0.10 first-time demo: shown once until finished/skipped
    // (persisted Store.demoSeen), replayable from header "?".
    // Sample data only — camera permission is asked after it.
    // Public: demo comes after sign-in on first launch.
    var showDemo by remember {
        mutableStateOf(shouldShowDemo(store.demoSeen, false) &&
            (!isPublic || session != null))
    }

    // Public + signed in: best-effort last-active sync and an
    // online update check. Both silent offline; OCR never waits.
    LaunchedEffect(session?.uid) {
        val s = session
        if (isPublic && s != null) {
            runCatching { FirebaseAuthClient.touchLastActive(context, s) }
            updateInfo = UpdateCheck.check(context)
        }
    }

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
            primary = th.primary, onPrimary = th.onPrimary,
            background = th.bg, onBackground = th.ink,
            surface = th.card, onSurface = th.ink,
            surfaceVariant = th.card, onSurfaceVariant = th.muted,
            outline = th.hairline, tertiary = th.amber,
            secondary = th.primary, onSecondary = th.onPrimary,
            error = th.danger
        ) else lightColorScheme(
            primary = th.primary, onPrimary = th.onPrimary,
            background = th.bg, onBackground = th.ink,
            surface = th.card, onSurface = th.ink,
            surfaceVariant = th.warm, onSurfaceVariant = th.muted,
            outline = th.hairline, tertiary = th.amber,
            secondary = th.primary, onSecondary = th.onPrimary,
            error = th.danger
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = th.bg) {
            // Edge-to-edge (targetSdk 35): keep header below the
            // status bar — v0.2 drew "KanDong 看懂" under it, cut off.
            Column(Modifier.fillMaxSize().statusBarsPadding()
                .navigationBarsPadding()) {
                if (isPublic && session == null) {
                    AuthScreen(th) { signedIn ->
                        session = signedIn
                        if (shouldShowDemo(store.demoSeen, false))
                            showDemo = true
                    }
                } else if (showDemo) {
                    DemoScreen(th) {
                        store.demoSeen = true; store.persist()
                        showDemo = false
                    }
                } else {
                    Header(th, dark,
                        onDark = {
                            darkOverride = !dark
                            store.darkMode = !dark; store.persist()
                        },
                        onHelp = { showDemo = true },
                        onAccount = if (isPublic && session != null)
                            ({ showAccount = true }) else null)
                    updateInfo?.let { info ->
                        UpdateBanner(th, info) {
                            UpdateCheck.dismiss(context, info.versionCode)
                            updateInfo = null
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            Tab.SCAN -> ScanScreen(th, dict, examples,
                                converter, speaker, store, dictReady,
                                rescanSignal) {
                                savedTick++
                            }
                            Tab.HISTORY -> HistoryScreen(th, store, dict,
                                examples, speaker, dictReady, savedTick,
                                onChange = { savedTick++ },
                                onRescan = { tab = Tab.SCAN; rescanSignal++ })
                            Tab.SAVED -> SavedScreen(th, store, speaker,
                                savedTick) {
                                savedTick++
                            }
                        }
                    }
                    BottomNav(th, tab) { tab = it }
                }
            }
            if (showAccount && session != null) {
                AccountDialog(th, session!!,
                    onDismiss = { showAccount = false },
                    onSignedOut = {
                        showAccount = false
                        session = null
                        updateInfo = null
                    })
            }
        }
    }
}

@Composable
internal fun LogoMark(th: Theme, size: Int = 34) {
    Canvas(Modifier.size(size.dp)) {
        // Exact launcher-icon geometry on the 108 grid, scaled:
        // field radius 12, glyph central 54 (27 padding), 6 stroke,
        // 18 arms, one sharp 12 amber square accent (no round dot).
        val u = this.size.minDimension / 108f
        drawRoundRect(Pal.DeepBlue, Offset(0f, 0f),
            Size(108 * u, 108 * u), CornerRadius(12 * u, 12 * u))
        val c = Pal.Cream; val w = 6 * u; val L = 18 * u
        val inset = 27 * u; val far = 81 * u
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
        drawRect(Pal.AmberDark, Offset(48 * u, 48 * u),
            Size(12 * u, 12 * u))
    }
}

@Composable
private fun Header(
    th: Theme, dark: Boolean, onDark: () -> Unit, onHelp: () -> Unit,
    onAccount: (() -> Unit)? = null
) {
    // v0.5 space rule: one compact row (was title block + top tabs).
    // Navigation moved to the bottom bar, thumb-reachable.
    Column(Modifier.fillMaxWidth()
        .background(if (dark) Pal.NavyCard else Pal.DeepBlue)) {
        Row(
            Modifier.fillMaxWidth().height(52.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoMark(th, 30)
            Spacer(Modifier.width(12.dp))
            Text("KanDong 看懂", fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (dark) Pal.InkDark else Pal.Cream,
                maxLines = 1, softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Text("OFFLINE", fontSize = 9.sp, letterSpacing = 1.6.sp,
                color = Pal.MutedDark, maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            // Public build: account (sign out / delete).
            if (onAccount != null) {
                Text("◉", fontSize = 20.sp,
                    color = if (dark) Pal.InkDark else Pal.Cream,
                    modifier = Modifier.clickable { onAccount() }
                        .padding(8.dp))
            }
            // Help: replay the first-time demo (v0.10).
            Text("?", fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                color = if (dark) Pal.InkDark else Pal.Cream,
                modifier = Modifier.clickable { onHelp() }.padding(8.dp))
            Text(if (dark) "☀" else "◐", fontSize = 20.sp,
                color = if (dark) Pal.InkDark else Pal.Cream,
                modifier = Modifier.clickable { onDark() }.padding(8.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp)
            .background(if (dark) th.hairline else Pal.Primary))
    }
}

@Composable
private fun BottomNav(th: Theme, tab: Tab, onTab: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(th.card)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
        Row(Modifier.fillMaxWidth().height(58.dp)) {
            listOf(Tab.SCAN to ("◎" to "掃描 Scan"),
                Tab.HISTORY to ("↺" to "紀錄 History"),
                Tab.SAVED to ("★" to "收藏 Saved")).forEach { (t, gl) ->
                val sel = t == tab
                Column(
                    Modifier.weight(1f).fillMaxSize()
                        .clickable { onTab(t) }
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.width(36.dp).height(4.dp)
                        .background(if (sel) th.amber
                            else Color.Transparent))
                    Text(gl.first, fontSize = 18.sp,
                        color = if (sel) th.primary else th.muted)
                    Text(gl.second, fontSize = 11.sp, maxLines = 1,
                        softWrap = false,
                        fontWeight = if (sel) FontWeight.SemiBold
                            else FontWeight.Normal,
                        color = if (sel) th.primary else th.muted)
                }
            }
        }
    }
}

// ---------------- Scan ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScanScreen(
    th: Theme, dict: Dictionary, examples: Examples,
    converter: ScriptConverter, speaker: Speaker, store: Store,
    dictReady: Boolean, rescanSignal: Int, onSaved: () -> Unit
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
    // v0.4: first clean OCR candidate, shown lighter immediately
    // while the stabilizer confirms it on the next frame.
    var provisional by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Aim at one line") }
    var isStable by remember { mutableStateOf(false) }
    val stabilizer = remember { OcrStabilizer() }
    val gate = remember { SelectionGate() }
    // v0.7 1-second display cadence (Tester feedback: refresh "every 1 second
    // not every instant ... switching very fast"). OCR/stabilizer
    // run fast internally; SEEN/panel/overlay change at most 1x/s.
    val cadence = remember { DisplayCadence<DisplayUpdate>(1000L) }
    // History is selection-only (the tester correction): scanning never
    // auto-records; only tapping a word chip adds/moves it in
    // History. [lastSource] tags where the shown text came from;
    // [historyFeedback] is the subtle "added" confirmation.
    var lastSource by remember { mutableStateOf("live") }
    var historyFeedback by remember { mutableStateOf("") }
    var detectedBounds by remember { mutableStateOf<List<FloatArray>>(emptyList()) }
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

    fun firstEntry(text: String): DictEntry? =
        dict.segmentCached(text).firstOrNull { it.entry != null }?.entry

    fun selectFirstWord(text: String) {
        selected = firstEntry(text)
        expanded = false
    }

    // Selection-only History: called ONLY from a user tap on a
    // scanned word chip (auto-selected first word does NOT count
    // until tapped). Re-tapping the same word moves its entry to
    // the top with count+1 (Store dedupe), never a duplicate.
    fun recordSelection(entry: DictEntry) {
        val count = store.addHistory(entry.zh, lastSource, entry,
            vertical = verticalNow)
        historyFeedback = if (count > 1)
            "已加入紀錄 ✓ ${entry.zh} ×$count"
        else "已加入紀錄 ✓ ${entry.zh}"
        status = historyFeedback
    }

    // Apply one display update to the screen (called at most once
    // per second for live camera — see cadence below). Display
    // only: scanning/auto-select never writes History.
    fun applyDisplay(u: DisplayUpdate) {
        detectedBounds = u.bounds
        if (u.stable) {
            if (u.text != recognized) recognized = u.text
            provisional = ""
            stillMode = false
            isStable = true
            status = "穩定 stable ✓"
            lastSource = "live"
            historyFeedback = ""
            if (gate.onStableText(selected != null))
                selectFirstWord(u.text)
        } else {
            provisional = u.text
            isStable = false
            status = "辨認中 recognizing…"
            if (gate.canAutoSelect(selected != null))
                selectFirstWord(u.text)
        }
    }

    // Live camera: stabilizer runs per OCR frame, but the SCREEN
    // refreshes on a 1-second cadence — latest result wins, the
    // last shown result holds between ticks, no fast switching.
    fun applyCameraText(raw: String, bounds: List<FloatArray>) {
        val trad = converter.toTraditional(raw)
        val newlyStable = stabilizer.feed(
            trad, spanLines, System.currentTimeMillis())
        val update = if (newlyStable != null) {
            DisplayUpdate(newlyStable, stable = true, bounds = bounds)
        } else {
            val prov = stabilizer.provisionalText
            if (prov.isEmpty()) return  // blur/garble: hold last shown
            DisplayUpdate(prov, stable = false, bounds = bounds)
        }
        // Don't re-queue what is already on screen.
        if (!update.stable && update.text == provisional) return
        if (update.stable && update.text == recognized &&
            provisional.isEmpty()) return
        cadence.offer(update, System.currentTimeMillis())
            ?.let { applyDisplay(it) }
    }

    // Cadence tick: apply the queued latest update once per second.
    LaunchedEffect(Unit) {
        while (true) {
            delay(100)
            cadence.poll(System.currentTimeMillis())
                ?.let { applyDisplay(it) }
        }
    }

    // Explicit capture (photo/gallery): immediate, auto-selects.
    fun applyText(raw: String, source: String) {
        val trad = cleanOcrText(converter.toTraditional(raw), spanLines)
        if (trad.isEmpty()) return
        stabilizer.forceStable(trad)
        // Explicit capture is a user action: show immediately, then
        // hold live updates for the cadence window.
        cadence.reset(System.currentTimeMillis(), restartWindow = true)
        detectedBounds = emptyList()
        lastSource = source
        historyFeedback = ""
        recognized = trad
        provisional = ""
        isStable = true
        status = source
        gate.armRescan(floatArrayOf(boxL, boxT, boxR, boxB))
        // Auto-select for display only — History waits for a tap.
        if (gate.onStableText(selected != null)) selectFirstWord(trad)
    }

    fun armRescan(message: String) {
        gate.armRescan(floatArrayOf(boxL, boxT, boxR, boxB))
        stabilizer.resetCandidate()
        cadence.reset(System.currentTimeMillis())
        detectedBounds = emptyList()
        historyFeedback = ""
        provisional = ""
        isStable = false
        status = message
    }

    // History "Re-scan": arm a fresh scan when arriving from there.
    LaunchedEffect(rescanSignal) {
        if (rescanSignal > 0) armRescan("Hold steady…")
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
                else applyText(text, source)
            }
            .addOnFailureListener { status = "OCR failed: ${it.message}" }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeDownsampled(context, uri) }
            if (bmp != null) ocrBitmap(bmp, "gallery")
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
                .background(Pal.Navy)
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
                    onText = { text, bounds -> applyCameraText(text, bounds) },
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
                        color = Pal.MutedDark, fontSize = 14.sp)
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
                        cadence.reset(System.currentTimeMillis())
                        detectedBounds = emptyList()
                        historyFeedback = ""
                        provisional = ""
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
                        drawRect(Pal.Cream.copy(alpha = 0.35f), Offset.Zero, size,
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
            // Detected-line overlay (v0.7): thin rectangles where
            // OCR actually found text, mapped back through crop +
            // FILL_CENTER window — visual proof the focus box and
            // the recognized region align. Updates on the same
            // 1-second cadence as SEEN, so it never flickers.
            if (hasPermission && detectedBounds.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) {
                    detectedBounds.forEach { b ->
                        val l = b[0] * size.width; val t = b[1] * size.height
                        val r = b[2] * size.width; val bot = b[3] * size.height
                        if (r > l && bot > t) {
                            drawRect(Pal.PrimaryTint.copy(alpha = 0.16f),
                                Offset(l, t), Size(r - l, bot - t))
                            drawRect(Pal.PrimaryTint.copy(alpha = 0.85f),
                                Offset(l, t), Size(r - l, bot - t),
                                style = Stroke(1.5.dp.toPx()))
                        }
                    }
                }
            }
            // status pill
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp)
                    .widthIn(max = 300.dp)
                    .background(Pal.Navy.copy(alpha = 0.78f),
                        RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (provisional.isNotEmpty() && !isStable) {
                        LinearProgressIndicator(
                            Modifier.width(24.dp).height(4.dp),
                            color = Pal.AmberDark,
                            trackColor = Pal.HairlineDark,
                            strokeCap = StrokeCap.Square)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        if (!dictReady) "Loading dictionary…" else status,
                        color = Pal.Cream, fontSize = 12.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Controls row (Pleco-like: focus / pause / span lines + torch/capture/gallery)
        Row(
            Modifier.fillMaxWidth().background(th.card)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // weight(1f) each via ControlBtn modifier below
            ControlBtn(th, "↻", "scan again") {
                armRescan("Hold steady…")
            }
            ControlBtn(th, if (paused) "▶" else "❚❚", if (paused) "resume" else "pause",
                active = paused) {
                paused = !paused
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
                            if (bmp != null) ocrBitmap(bmp, "photo")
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

        // Recognized text (v0.8): SEEN is ONE line that scrolls
        // SIDEWAYS (Tester feedback: wrapping pushed other elements around).
        // Fixed height so panel/camera never move; font sizes are
        // exactly the v0.6/v0.7 scale (Tester feedback: size is OK, unchanged).
        // Fade edges + chevron show more content; the selected
        // chip auto-scrolls into view.
        run {
            val seenText = if (provisional.isNotEmpty() &&
                provisional != recognized) provisional else recognized
            val seenProvisional = seenText == provisional &&
                provisional != recognized
            val tokens = remember(seenText, dictReady) {
                if (seenText.isBlank()) emptyList()
                else dict.segmentCached(seenText)
            }
            Column(Modifier.fillMaxWidth().background(th.bg)
                .height(78.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (verticalNow) "看見 SEEN · 直式" else "看見 SEEN",
                        fontSize = 9.sp, letterSpacing = 1.6.sp,
                        color = th.muted, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (seenProvisional) {
                        Spacer(Modifier.width(8.dp))
                        Text("辨認中…", fontSize = 10.sp, color = th.muted,
                            maxLines = 1, softWrap = false)
                    } else if (historyFeedback.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(historyFeedback, fontSize = 10.sp,
                            color = th.success, maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis)
                    } else if (isStable && recognized.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text("✓ stable · tap a word for 紀錄",
                            fontSize = 10.sp, color = th.success,
                            maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.weight(1f))
                    if (recognized.isNotBlank()) {
                        Text("copy", fontSize = 12.sp, color = th.primary,
                            maxLines = 1, softWrap = false,
                            modifier = Modifier.clickable {
                                copyText(context, recognized)
                                Toast.makeText(context, "Copied",
                                    Toast.LENGTH_SHORT).show()
                            }.padding(4.dp))
                        Text("listen", fontSize = 12.sp, color = th.primary,
                            maxLines = 1, softWrap = false,
                            modifier = Modifier.clickable {
                                speaker.speak(recognized)
                            }.padding(4.dp))
                    }
                }
                if (tokens.isEmpty()) {
                    Text("—", fontSize = 26.sp, color = th.muted)
                } else {
                    // Font scale unchanged from v0.6/v0.7 (the tester OK'd).
                    val seenFont = seenFontSizeSp(
                        tokens.sumOf { it.text.length }).sp
                    val seenScroll = rememberScrollState()
                    val chipBring = remember {
                        mutableMapOf<Int, BringIntoViewRequester>() }
                    val selIdx = tokens.indexOfFirst {
                        it.entry != null && it.entry.zh == selected?.zh
                    }
                    // Keep selected chip visible: scroll sideways
                    // only (layout height never changes).
                    LaunchedEffect(selIdx, seenText) {
                        if (selIdx >= 0) {
                            kotlinx.coroutines.delay(60)
                            chipBring[selIdx]?.bringIntoView()
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(42.dp)) {
                        Row(
                            Modifier.fillMaxSize()
                                .horizontalScroll(seenScroll)
                                .padding(end = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tokens.forEachIndexed { idx, tok ->
                                val isSel = tok.entry != null &&
                                    tok.entry.zh == selected?.zh
                                Text(
                                    tok.text, fontSize = seenFont,
                                    maxLines = 1, softWrap = false,
                                    fontWeight = if (isSel) FontWeight.SemiBold
                                        else FontWeight.Normal,
                                    color = when {
                                        isSel -> th.onPrimary
                                        seenProvisional -> th.muted
                                        tok.entry != null -> th.ink
                                        else -> th.muted
                                    },
                                    modifier = Modifier
                                        .bringIntoViewRequester(
                                            chipBring.getOrPut(idx) {
                                                BringIntoViewRequester() })
                                        .background(
                                            if (isSel) th.primary
                                            else Color.Transparent,
                                            RoundedCornerShape(6.dp))
                                        .clickable(enabled = tok.entry != null) {
                                            // User selection = History.
                                            selected = tok.entry
                                            expanded = false
                                            gate.onManualTap()
                                            tok.entry?.let { recordSelection(it) }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 3.dp)
                                )
                            }
                        }
                        // Fade-edge affordances (only when scrollable
                        // in that direction) + chevron hint.
                        if (seenScroll.value > 0) {
                            Box(Modifier.align(Alignment.CenterStart)
                                .width(28.dp).fillMaxHeight()
                                .background(Brush.horizontalGradient(
                                    listOf(th.bg, Color.Transparent))))
                        }
                        if (seenScroll.maxValue > 0 &&
                            seenScroll.value < seenScroll.maxValue) {
                            Box(Modifier.align(Alignment.CenterEnd)
                                .width(28.dp).fillMaxHeight()
                                .background(Brush.horizontalGradient(
                                    listOf(Color.Transparent, th.bg))),
                                contentAlignment = Alignment.CenterEnd) {
                                Text("›", fontSize = 20.sp, color = th.muted)
                            }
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
private fun RowScope.ControlBtn(
    th: Theme, glyph: String, label: String, active: Boolean = false,
    onClick: () -> Unit
) {
    // Series toggle: equal weight, 46dp, selected = primary fill +
    // onPrimary text (amber stays the scan-box accent only).
    Column(
        Modifier.weight(1f).height(46.dp)
            .background(if (active) th.primary else Color.Transparent,
                RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(glyph, fontSize = 18.sp,
            color = if (active) th.onPrimary else th.ink)
        Text(label, fontSize = 9.sp, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis,
            color = if (active) th.onPrimary else th.muted)
    }
}

@Composable
private fun SharpButton(th: Theme, label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(48.dp)
            .background(th.primary, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = th.onPrimary, fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold, maxLines = 1,
        softWrap = false) }
}

@Composable
private fun WordPanel(
    th: Theme, entry: DictEntry?, examples: Examples, speaker: Speaker,
    store: Store, expanded: Boolean, onExpand: () -> Unit, onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxWidth().background(th.warm)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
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
            // Long headwords wrap inside a capped width instead of
            // squeezing the pinyin/meaning column off-screen.
            Text(entry.zh,
                fontSize = if (entry.zh.length > 4) 24.sp else 32.sp,
                fontWeight = FontWeight.SemiBold, color = th.ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 168.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.pinyin, fontSize = 16.sp, color = th.primary,
                    maxLines = if (expanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis)
                Text(entry.zhuyin, fontSize = 14.sp, color = th.primary,
                    maxLines = if (expanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis)
                Text(if (expanded) entry.allDefs else entry.en,
                    fontSize = 16.sp, color = th.ink,
                    maxLines = if (expanded) 6 else 2,
                    overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("▶ listen", fontSize = 13.sp, color = th.primary,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.clickable { speaker.speak(entry.zh) }
                        .padding(4.dp))
                val already = store.saved.any { it.zh == entry.zh }
                Text(if (already) "★ saved" else "☆ save", fontSize = 13.sp,
                    maxLines = 1, softWrap = false,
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
                    maxLines = 1, softWrap = false,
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
                    Text(example.exampleZh, fontSize = 18.sp, color = th.ink,
                        maxLines = if (expanded) 4 else 2,
                        overflow = TextOverflow.Ellipsis)
                    if (expanded && example.examplePinyin.isNotBlank())
                        Text(example.examplePinyin, fontSize = 13.sp,
                            color = th.primary, maxLines = 3,
                            overflow = TextOverflow.Ellipsis)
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
    onText: (String, List<FloatArray>) -> Unit,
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
                        // v0.4: cap analysis at 720p — plenty for a
                        // one-line box, far fewer pixels to OCR than
                        // the device default. KEEP_ONLY_LATEST drops
                        // stale frames; only the newest is processed.
                        .setResolutionSelector(ResolutionSelector.Builder()
                            .setResolutionStrategy(ResolutionStrategy(
                                android.util.Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                            .build())
                        .build()
                    analysis.setAnalyzer(executor) { proxy ->
                        val now = System.currentTimeMillis()
                        val b = boxState.value
                        val interval = analysisIntervalMs(
                            (b[2] - b[0]) * (b[3] - b[1]),
                            spanState.value)
                        if (now - lastRun.get() < interval) {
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
    onText: (String, List<FloatArray>) -> Unit
) {
    val media = proxy.image
    if (paused || media == null || !busy.compareAndSet(false, true)) {
        proxy.close(); return
    }
    // Vertical writing: tall narrow box -> rotate 90° CCW for OCR so
    // a top-to-bottom column becomes a left-to-right line.
    val vertical = isVerticalBox(box, previewAspect)
    val rotation = proxy.imageInfo.rotationDegrees
    val ocrRotation = if (vertical) (rotation + 270) % 360 else rotation
    // v0.7 accurate focus box: the visible preview is a FILL_CENTER
    // center-crop of the upright image, so box fractions must go
    // through the visible window before sensor mapping — v0.4-v0.6
    // skipped that and the crop drifted from the box on screen.
    val uprightW = if (rotation % 180 == 0) proxy.width else proxy.height
    val uprightH = if (rotation % 180 == 0) proxy.height else proxy.width
    val imageAspect = uprightW.toFloat() / max(1, uprightH)
    val cropSensor = accurateSensorCropFractions(
        box, previewAspect, imageAspect, rotation)
    // Crop-first OCR from the Y plane only (v0.4 speed), now exact.
    val cropped = runCatching { cropYPlane(proxy, cropSensor) }
        .getOrNull()
    val image = if (cropped != null)
        InputImage.fromBitmap(cropped, ocrRotation)
    else InputImage.fromMediaImage(media, ocrRotation)
    val effectiveCrop = if (cropped != null) cropSensor
        else floatArrayOf(0f, 0f, 1f, 1f)
    // ML Kit boxes are in the rotated OCR image space.
    val ocrW = if (ocrRotation % 180 == 0)
        (cropped?.width ?: proxy.width)
    else (cropped?.height ?: proxy.height)
    val ocrH = if (ocrRotation % 180 == 0)
        (cropped?.height ?: proxy.height)
    else (cropped?.width ?: proxy.width)
    recognizer.process(image)
        .addOnSuccessListener { result ->
            val lines = result.textBlocks.flatMap { it.lines }
                .filter { it.text.isNotBlank() }
                .sortedBy { it.boundingBox?.top ?: 0 }
            val chosen = when {
                lines.isEmpty() -> emptyList()
                spanLines || cropped == null -> lines
                else -> listOf(lines.minByOrNull {
                    val b = it.boundingBox
                    if (b == null) Float.MAX_VALUE
                    else kotlin.math.abs(
                        b.centerY().toFloat() / max(1, ocrH) - 0.5f)
                }!!)
            }
            val text = chosen.joinToString("\n") { it.text.trim() }.trim()
            if (text.isNotEmpty()) {
                val bounds = chosen.mapNotNull { line ->
                    line.boundingBox?.let { b ->
                        ocrLineToPreviewBox(
                            floatArrayOf(
                                b.left.toFloat() / max(1, ocrW),
                                b.top.toFloat() / max(1, ocrH),
                                b.right.toFloat() / max(1, ocrW),
                                b.bottom.toFloat() / max(1, ocrH)),
                            effectiveCrop, ocrRotation, rotation,
                            previewAspect, imageAspect)
                    }
                }
                onText(text, bounds)
            }
        }
        .addOnCompleteListener {
            busy.set(false)
            proxy.close()
        }
}

/**
 * Grayscale bitmap of just the scan-box region, straight from the
 * YUV_420_888 Y plane (no chroma conversion, no full-frame copy).
 * [fractions] are exact sensor-space crop fractions from
 * [accurateSensorCropFractions] (preview FILL_CENTER window aware).
 * Downscale step caps the long edge at 1280px. Null -> caller
 * falls back to full-frame OCR.
 */
private fun cropYPlane(
    proxy: ImageProxy, fractions: FloatArray
): Bitmap? {
    if (proxy.format != android.graphics.ImageFormat.YUV_420_888)
        return null
    val plane = proxy.planes.firstOrNull() ?: return null
    val (left, top, w, h, step) = cropPixels(
        fractions, proxy.width, proxy.height)
    val outW = (w + step - 1) / step
    val outH = (h + step - 1) / step
    if (outW < 8 || outH < 8) return null
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val pixels = IntArray(outW * outH)
    var o = 0
    for (y in 0 until outH) {
        var idx = (top + y * step) * rowStride + left * pixelStride
        for (x in 0 until outW) {
            val lum = buffer.get(idx).toInt() and 0xFF
            pixels[o++] = (0xFF shl 24) or (lum shl 16) or
                (lum shl 8) or lum
            idx += step * pixelStride
        }
    }
    return Bitmap.createBitmap(pixels, outW, outH,
        Bitmap.Config.ARGB_8888)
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

// ---------------- Saved / History (v0.5) ----------------
// Space rule: compact stat strip, search + filter chips, one-open
// date accordions, compact rows, inline detail — no long scrolling
// through expanded cards.

@Composable
private fun StatStrip(th: Theme, stats: List<Pair<String, String>>) {
    Row(
        Modifier.fillMaxWidth().background(th.card,
            RoundedCornerShape(6.dp))
            .border(1.dp, th.hairline, RoundedCornerShape(6.dp))
            .padding(vertical = 12.dp)
    ) {
        stats.forEach { (value, label) ->
            Column(Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = th.ink, maxLines = 1, softWrap = false)
                Text(label, fontSize = 10.sp, color = th.muted,
                    maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SearchField(
    th: Theme, query: String, hint: String, onQuery: (String) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().height(46.dp)
            .background(th.card, RoundedCornerShape(6.dp))
            .border(1.dp, th.hairline, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", fontSize = 18.sp, color = th.muted)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(hint, fontSize = 14.sp, color = th.muted,
                maxLines = 1, softWrap = false)
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = th.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(th.primary),
                modifier = Modifier.fillMaxWidth())
        }
        if (query.isNotEmpty()) Text("✕", fontSize = 15.sp, color = th.muted,
            modifier = Modifier.clickable { onQuery("") }.padding(6.dp))
    }
}

@Composable
internal fun FilterChips(
    th: Theme, labels: List<String>, selected: Int, onSelect: (Int) -> Unit
) {
    // Series segment: hairline container, selected = primary fill.
    Row(Modifier.fillMaxWidth().height(46.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(th.card)
        .border(1.dp, th.hairline, RoundedCornerShape(6.dp))) {
        labels.forEachIndexed { i, label ->
            val sel = i == selected
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight()
                .background(th.hairline))
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (sel) th.primary
                        else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 13.sp, maxLines = 1, softWrap = false,
                    fontWeight = if (sel) FontWeight.SemiBold
                        else FontWeight.Normal,
                    color = if (sel) th.onPrimary else th.muted)
            }
        }
    }
}

private data class RowAction(
    val label: String, val primary: Boolean = false,
    val danger: Boolean = false, val onClick: () -> Unit
)

@Composable
private fun ActionRow(th: Theme, actions: List<RowAction>) {
    // Series buttons: 46dp, equal weight, single line; delete /
    // remove actions use the danger token, never amber.
    Row(Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEach { action ->
            Box(
                Modifier.weight(1f).height(46.dp)
                    .background(
                        if (action.primary) th.primary else th.bg,
                        RoundedCornerShape(6.dp))
                    .border(1.dp,
                        if (action.primary) th.primary else th.hairline,
                        RoundedCornerShape(6.dp))
                    .clickable { action.onClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(action.label, fontSize = 13.sp, maxLines = 1,
                    softWrap = false,
                    fontWeight = if (action.primary) FontWeight.SemiBold
                        else FontWeight.Normal,
                    color = when {
                        action.primary -> th.onPrimary
                        action.danger -> th.danger
                        else -> th.primary
                    })
            }
        }
    }
}

private fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    context.startActivity(Intent.createChooser(send, subject))
}

@Composable
private fun SavedScreen(
    th: Theme, store: Store, speaker: Speaker, tick: Int, onChange: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var openZh by remember { mutableStateOf<String?>(null) }
    val rows = remember(tick, query) {
        val q = query.trim()
        store.saved.filter {
            q.isEmpty() || q in it.zh || q in it.zhuyin ||
                q.lowercase() in it.en.lowercase() ||
                PinyinZhuyin.normalize(q).let { n ->
                    n.isNotEmpty() && n in PinyinZhuyin.normalize(it.pinyin)
                }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        StatStrip(th, listOf(
            "${store.saved.size}" to "收藏 saved",
            "${store.history.size}" to "紀錄 scans",
            "${store.saved.count { w ->
                store.history.any { it.word == w.zh } }}" to "scanned"
        ))
        Spacer(Modifier.height(12.dp))
        SearchField(th, query, "Search saved — 字 / pinyin / English") {
            query = it
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("${rows.size} shown", fontSize = 12.sp, color = th.muted,
                maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            Text("export JSON", fontSize = 13.sp, color = th.primary,
                maxLines = 1, softWrap = false,
                modifier = Modifier.clickable {
                    shareText(context, "KanDong saved words", store.exportJson())
                }.padding(6.dp))
            Text("copy", fontSize = 13.sp, color = th.primary,
                maxLines = 1, softWrap = false,
                modifier = Modifier.clickable {
                    copyText(context, store.exportJson())
                    Toast.makeText(context, "Export copied",
                        Toast.LENGTH_SHORT).show()
                }.padding(6.dp))
        }
        if (rows.isEmpty()) {
            Text(if (store.saved.isEmpty())
                "No saved words yet. Scan a character and tap ☆ save."
                else "Nothing matches “$query”.",
                color = th.muted, fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 12.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            items(rows, key = { it.zh }) { w ->
                val open = openZh == w.zh
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { openZh = if (open) null else w.zh }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(w.zh, fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold, color = th.ink,
                            maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${w.pinyin} · ${w.zhuyin}", fontSize = 12.sp,
                                color = th.primary, maxLines = 1,
                                softWrap = false, overflow = TextOverflow.Ellipsis)
                            Text(w.en, fontSize = 13.sp, color = th.ink,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (open) "▾" else "▸", fontSize = 16.sp,
                            color = th.muted,
                            modifier = Modifier.padding(6.dp))
                    }
                    if (open) {
                        if (w.note.isNotBlank()) Text(w.note, fontSize = 14.sp,
                            color = th.muted,
                            modifier = Modifier.padding(bottom = 8.dp))
                        ActionRow(th, listOf(
                            RowAction("▶ Listen", primary = true) {
                                speaker.speak(w.zh) },
                            RowAction("Copy") {
                                copyText(context, w.zh)
                                Toast.makeText(context, "Copied",
                                    Toast.LENGTH_SHORT).show()
                            },
                            RowAction("✕ Remove", danger = true) {
                                store.removeWord(w.zh); openZh = null
                                onChange()
                            }
                        ))
                        Spacer(Modifier.height(12.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp)
                        .background(th.hairline))
                }
            }
        }
        CrashLogRow(th)
    }
}

@Composable
private fun HistoryScreen(
    th: Theme, store: Store, dict: Dictionary, examples: Examples,
    speaker: Speaker, dictReady: Boolean, tick: Int,
    onChange: () -> Unit, onRescan: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var openGroup by remember { mutableStateOf<HistoryGroup?>(null) }
    var groupTouched by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val now = remember(tick) { System.currentTimeMillis() }
    val savedZh = remember(tick) { store.saved.map { it.zh }.toSet() }
    val stats = remember(tick) {
        historyStats(store.history, store.saved.size, now)
    }
    val groups = remember(tick, query, filter) {
        groupHistory(
            filterHistory(store.history, filter, query, savedZh), now)
    }
    // Default: first non-empty group open; user taps take over.
    val effectiveOpen = if (groupTouched) openGroup
        else groups.firstOrNull()?.first

    if (confirmClear) {
        AlertDialog(
            shape = RoundedCornerShape(12.dp),
            containerColor = th.card,
            titleContentColor = th.ink,
            textContentColor = th.muted,
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("Delete all ${store.history.size} scan records " +
                "on this phone? Saved words stay.") },
            confirmButton = {
                Text("Clear", color = th.danger,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        store.clearHistory(); confirmClear = false
                        openId = null; onChange()
                    }.padding(10.dp))
            },
            dismissButton = {
                Text("Cancel", color = th.primary,
                    modifier = Modifier.clickable { confirmClear = false }
                        .padding(10.dp))
            }
        )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        StatStrip(th, listOf(
            "${stats.total}" to "紀錄 scans",
            "${stats.uniqueWords}" to "生字 words",
            "${stats.savedCount}" to "收藏 saved",
            (if (stats.streakDays > 0) "${stats.streakDays}天" else "—")
                to "streak"
        ))
        Spacer(Modifier.height(12.dp))
        SearchField(th, query, "Search history — 字 / pinyin / English") {
            query = it
        }
        Spacer(Modifier.height(12.dp))
        FilterChips(th,
            listOf("全部 All", "★ Saved", "↕ Vertical", "◉ Photo"),
            filter.ordinal) { filter = HistoryFilter.values()[it] }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("${groups.sumOf { it.second.size }} shown · " +
                "${stats.activeDays} active days",
                fontSize = 12.sp, color = th.muted,
                maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            Text("export", fontSize = 13.sp, color = th.primary,
                maxLines = 1, softWrap = false,
                modifier = Modifier.clickable {
                    shareText(context, "KanDong history",
                        store.exportHistoryJson())
                }.padding(6.dp))
            Text("clear", fontSize = 13.sp, color = th.danger,
                maxLines = 1, softWrap = false,
                modifier = Modifier.clickable {
                    if (store.history.isNotEmpty()) confirmClear = true
                }.padding(6.dp))
        }
        if (groups.isEmpty()) {
            Text(if (store.history.isEmpty())
                "No history yet. Tap a scanned word to add it " +
                    "here — scanning alone does not record."
                else "Nothing matches this search/filter.",
                color = th.muted, fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 12.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            groups.forEach { (group, rows) ->
                val groupOpen = effectiveOpen == group
                item(key = "g-${group.name}") {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                groupTouched = true
                                openGroup = if (groupOpen) null else group
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(group.label, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, color = th.ink,
                            maxLines = 1, softWrap = false)
                        Spacer(Modifier.width(8.dp))
                        Text("${rows.size}", fontSize = 12.sp, color = th.muted)
                        Spacer(Modifier.weight(1f))
                        Text(if (groupOpen) "▾" else "▸", fontSize = 16.sp,
                            color = th.muted)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp)
                        .background(th.hairline))
                }
                if (groupOpen) {
                    items(rows, key = { it.id }) { h ->
                        HistoryRow(th, h, dict, examples, speaker, store,
                            dictReady, h.id == openId,
                            onToggle = {
                                openId = if (openId == h.id) null else h.id
                            },
                            onChange = onChange, onRescan = onRescan)
                    }
                }
            }
        }
        CrashLogRow(th)
    }
}

@Composable
private fun HistoryRow(
    th: Theme, h: ScanRecord, dict: Dictionary, examples: Examples,
    speaker: Speaker, store: Store, dictReady: Boolean, open: Boolean,
    onToggle: () -> Unit, onChange: () -> Unit, onRescan: () -> Unit
) {
    val context = LocalContext.current
    // Enrich legacy records (no snapshot) from the dictionary.
    val entry = remember(h.id, dictReady) {
        val zh = h.word.ifBlank { h.text }
        dict.lookup(zh) ?: dict.segmentCached(h.text)
            .firstOrNull { it.entry != null }?.entry
    }
    val word = h.word.ifBlank { entry?.zh ?: h.text }
    val pinyin = h.pinyin.ifBlank { entry?.pinyin.orEmpty() }
    val zhuyin = h.zhuyin.ifBlank { entry?.zhuyin.orEmpty() }
    val meaning = h.en.ifBlank { entry?.en.orEmpty() }
    val isSaved = store.saved.any { it.zh == word }
    val time = remember(h.at) {
        java.text.SimpleDateFormat("h:mm a", java.util.Locale.US)
            .format(java.util.Date(h.at))
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { onToggle() }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Source icon tile (no thumbnails are stored — offline,
            // nothing leaves the phone, storage stays tiny).
            Box(
                Modifier.size(40.dp)
                    .background(th.warm, RoundedCornerShape(6.dp))
                    .border(1.dp, th.hairline, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(sourceGlyph(h.source), fontSize = 17.sp,
                    color = th.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(word, fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold, color = th.ink,
                        maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (h.count > 1) Text(" ×${h.count}", fontSize = 13.sp,
                        color = th.muted, maxLines = 1, softWrap = false)
                    if (isSaved) Text(" ★", fontSize = 14.sp, color = th.amber)
                    if (h.vertical) Text(" ↕", fontSize = 14.sp,
                        color = th.primary)
                }
                Text(
                    listOf(pinyin, zhuyin, meaning)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                        .ifBlank { h.text },
                    fontSize = 12.sp, color = th.muted, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                if (h.text != word) Text(h.text, fontSize = 12.sp,
                    color = th.muted, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(time, fontSize = 12.sp, color = th.muted,
                    maxLines = 1, softWrap = false)
                Text(sourceLabel(h.source), fontSize = 11.sp, color = th.muted,
                    maxLines = 1, softWrap = false)
            }
            Text(if (open) "▾" else "▸", fontSize = 16.sp, color = th.muted,
                modifier = Modifier.padding(start = 6.dp))
        }
        if (open) {
            val example = remember(word, examples.loaded) {
                entry?.let { examples.forWord(it) }
            }
            Column(
                Modifier.fillMaxWidth()
                    .background(th.card, RoundedCornerShape(6.dp))
                    .border(1.dp, th.hairline, RoundedCornerShape(6.dp))
                    .padding(12.dp)
            ) {
                if (meaning.isNotBlank()) Text(
                    entry?.allDefs?.ifBlank { meaning } ?: meaning,
                    fontSize = 15.sp, color = th.ink)
                if (example != null && example.exampleZh.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("例句 EXAMPLE", fontSize = 9.sp,
                        letterSpacing = 1.6.sp, color = th.muted)
                    Text(example.exampleZh, fontSize = 17.sp, color = th.ink)
                    if (example.exampleEn.isNotBlank()) Text(
                        example.exampleEn, fontSize = 13.sp, color = th.muted)
                }
                if (entry != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("用法 HOW TO USE", fontSize = 9.sp,
                        letterSpacing = 1.6.sp, color = th.muted)
                    Text(examples.usageNote(entry, example),
                        fontSize = 13.sp, color = th.ink)
                }
                Spacer(Modifier.height(12.dp))
                ActionRow(th, listOf(
                    RowAction("▶ Listen", primary = true) {
                        speaker.speak(word) },
                    RowAction(if (isSaved) "★ Saved" else "☆ Save") {
                        if (isSaved) store.removeWord(word)
                        else store.saveWord(SavedWord(word, pinyin, zhuyin,
                            meaning, example?.exampleZh.orEmpty(),
                            System.currentTimeMillis()))
                        onChange()
                    },
                    RowAction("Copy") {
                        copyText(context, h.text)
                        Toast.makeText(context, "Copied",
                            Toast.LENGTH_SHORT).show()
                    },
                    RowAction("↻ Re-scan") { onRescan() },
                    RowAction("✕ Delete", danger = true) {
                        store.deleteHistory(h.id); onChange()
                    }
                ))
            }
            Spacer(Modifier.height(12.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
    }
}

@Composable
private fun CrashLogRow(th: Theme) {
    val context = LocalContext.current
    val log = remember { CrashLog.read(context) }
    if (log == null) return
    var show by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row {
            Text("Last crash log saved", fontSize = 13.sp, color = th.danger)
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
