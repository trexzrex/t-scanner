package com.tscanner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The scanner flow: capture <-> review for one scan document. Opened fresh from Scan, or with an id to keep editing.
// Every change is written to disk as it happens, so a scan survives the app closing; leaving asks Save / Keep / Discard.
@Composable
fun Scanner(id: String?) {
  val nav = LocalNav.current
  val scope = rememberCoroutineScope()
  DarkSurfaceBars()
  var doc by remember { mutableStateOf(id?.let(::loadDoc) ?: newDoc()) }
  var capture by remember { mutableStateOf(id == null) }
  var retake by remember { mutableStateOf<ScanPage?>(null) }
  var draft by remember { mutableStateOf(if (id == null) latestDraft() else null) }
  var asking by remember { mutableStateOf(false) } // the leave dialog
  var saving by remember { mutableStateOf(false) }
  var recentOpen by remember { mutableStateOf(false) }
  var failure by remember { mutableStateOf("") }
  val rendering = remember { HashSet<String>() }
  val persisted = remember { mutableStateOf(id != null) }
  val left = remember { mutableStateOf(false) } // repeated taps must pop the scanner only once

  LaunchedEffect(Unit) { if (id != null) withContext(Dispatchers.IO) { cleanFiles(doc) } } // leftovers from a session that ended unsaved
  LaunchedEffect(doc) {
    // Autosave every change. Once on disk, keep saving even at 0 pages, or deleted pages would come back after a restart.
    if (doc.pages.isEmpty() && !persisted.value) return@LaunchedEffect
    val d = doc
    withContext(Dispatchers.IO) { saveDoc(d) }
    persisted.value = true
  }
  LaunchedEffect(doc) {
    // Render every shot whose settings changed since its last render.
    doc.pages.forEach { p ->
      p.shots.forEachIndexed { i, sh ->
        if (sh.rendered) return@forEachIndexed
        val docId = doc.id
        val key = "${p.id}:$i:${sh.src}:${sh.rev}"
        if (!rendering.add(key)) return@forEachIndexed
        scope.launch {
          val r = runCatching { renderShot(docId, sh) }.getOrNull()
          if (doc.id != docId || doc.pages.none { it.id == p.id && i in it.shots.indices }) deleteQuietly(r?.out)
          else doc = doc.copy(pages = doc.pages.map { q ->
            if (q.id != p.id) q else q.copy(shots = q.shots.mapIndexed { j, x ->
              when {
                j != i -> x
                x.src != sh.src || x.rev != sh.rev -> { if (r != null) deleteQuietly(r.out); x } // edited again meanwhile: drop this render
                // An unreadable photo shows and exports as the original rather than blocking Save forever.
                r == null -> x.copy(out = x.src, outW = x.width, outH = x.height, outRev = x.rev)
                else -> x.copy(out = r.out, outW = r.outW, outH = r.outH, bg = r.bg, outRev = r.outRev) // the previous render stays until cleanFiles
              }
            })
          })
          rendering.remove(key)
        }
      }
    }
  }

  var reviewPage by remember { mutableStateOf<String?>(null) }
  val back = { if (!left.value) { left.value = true; nav.back() } }
  val leave = { if (doc.isDirty() && (doc.pages.isNotEmpty() || doc.saved != null)) asking = true else back() }
  BackHandler(!asking && !recentOpen && draft == null) {
    if (capture && doc.pages.isNotEmpty()) { retake = null; capture = false } else leave()
  }

  val save: suspend () -> Unit = {
    try {
      val saved = exportPdf(doc)
      doc = saved
      back()
      saved.pdf?.let { openFile(it.path, it.name) }
    } catch (e: Exception) {
      failure = e.message ?: tr("scan.somethingWrong")
    }
  }

  Box(Modifier.fillMaxSize().background(ScanUi.bg)) {
    // Review needs pages; with none, the camera is the only useful screen.
    AnimatedContent(capture || doc.pages.isEmpty(), label = "scan", transitionSpec = {
      (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.96f)) togetherWith fadeOut(tween(160))
    }) { camera ->
      if (camera) {
        Capture(
          doc, retake, paused = draft != null || asking || recentOpen || (!capture && doc.pages.isNotEmpty()),
          onAdd = { pages ->
            reviewPage = pages.lastOrNull()?.id
            val page = pages.singleOrNull()
            doc = doc.copy(pages = if (page != null && doc.pages.any { it.id == page.id }) {
              doc.pages.map { if (it.id == page.id) page else it }
            } else doc.pages + pages)
          },
          onRecent = { recentOpen = true },
          onReview = { retake = null; capture = false },
          onClose = leave,
        )
      } else {
        Review(
          doc, { fn -> doc = fn(doc) }, onClose = leave, onSave = save,
          initialPageId = reviewPage,
          onAddMore = { retake = null; capture = true },
          onRetake = { retake = it; capture = true },
        )
      }
    }
  }

  if (recentOpen) RecentScans({ recentOpen = false }) { picked -> doc = picked; capture = false; recentOpen = false; draft = null }

  if (asking) {
    AppDialog(
      { asking = false }, if (doc.saved != null) tr("scan.saveTitleEdited") else tr("scan.saveTitle"),
      if (doc.saved != null) tr("scan.saveBodyEdited") else tr("scan.saveBody", doc.pages.size),
    ) {
      Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (doc.pages.isNotEmpty()) Btn(if (doc.driveId != null) tr("files.driveSave") else if (doc.saved != null) tr("scan.updatePdf") else tr("scan.savePdf"), Modifier.fillMaxWidth(), I.filePdfBox, busy = saving) {
          scope.launch { saving = true; save(); saving = false; asking = false }
        }
        Btn(tr("scan.keepDraft"), Modifier.fillMaxWidth(), I.contentSaveOutline, BtnKind.Secondary) { saveDoc(doc); asking = false; back() }
        Btn(if (doc.saved != null) tr("scan.discardChanges") else tr("scan.discardScan"), Modifier.fillMaxWidth(), I.deleteOutline, BtnKind.Danger) { discardChanges(doc); asking = false; back() }
        T(tr("scan.draftHint"), Type.small, c.sub, Modifier.fillMaxWidth(), align = TextAlign.Center)
      }
    }
  }
  draft?.let { d ->
    AppDialog({ draft = null }, tr("scan.unsavedTitle"), "${d.name} · ${pluralTr(d.pages.size, "word.page.one", "word.page.many")}") {
      Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn(tr("scan.continueEditing"), Modifier.fillMaxWidth(), I.fileDocumentEditOutline) { doc = d; capture = false; draft = null }
        Btn(tr("scan.startNew"), Modifier.fillMaxWidth(), I.cameraOutline, BtnKind.Secondary) { draft = null }
        Btn(if (d.saved != null) tr("scan.discardItsChanges") else tr("scan.discardIt"), Modifier.fillMaxWidth(), I.deleteOutline, BtnKind.Danger) { discardChanges(d); draft = null }
      }
    }
  }
  if (failure.isNotEmpty()) {
    AppDialog({ failure = "" }, tr("scan.saveFail"), failure) { Btn("OK", Modifier.fillMaxWidth().padding(top = 18.dp), kind = BtnKind.Secondary) { failure = "" } }
  }
}

// ── Capture ─────────────────────────────────────────────────────────────────

private val MODES = listOf("whiteboard", "book", "doc", "slide", "text", "table", "id", "card")

private fun modeIcon(kind: String) = when (kind) {
  "whiteboard" -> 0xF1724
  "book" -> 0xF14F7
  "slide" -> 0xF0428
  "text" -> I.textRecognition
  "table" -> 0xF04EB
  "id" -> 0xF0DAB
  "card" -> 0xF0B78
  else -> I.fileDocumentOutline
}
private const val STEADY_MS = 1100L // corners must hold still this long before auto-capture fires
private const val NOT_FOUND_MS = 6000L
private fun moved(a: List<Float>, b: List<Float>) = a.indices.maxOf { abs(a[it] - b[it]) }

internal fun warningMessage(warnings: Set<ScanWarning>) = when {
  ScanWarning.BLURRY in warnings && ScanWarning.OVEREXPOSED in warnings -> tr("scan.quality.blurryAndBright")
  ScanWarning.OVEREXPOSED in warnings -> tr("scan.quality.overexposed")
  ScanWarning.UNDEREXPOSED in warnings -> tr("scan.quality.underexposed")
  ScanWarning.BLURRY in warnings -> tr("scan.quality.blurry")
  else -> ""
}

internal suspend fun scanWarnings(path: String): Set<ScanWarning> {
  return withContext(Dispatchers.Default) {
    runCatching {
      val bitmap = DocVision.load(appContext, path, 480)
      try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val luminance = IntArray(pixels.size) { i ->
          val pixel = pixels[i]
          (77 * ((pixel shr 16) and 255) + 150 * ((pixel shr 8) and 255) + 29 * (pixel and 255)) shr 8
        }
        ScanQuality.warnings(luminance, bitmap.width, bitmap.height)
      } finally {
        bitmap.recycle()
      }
    }.getOrDefault(emptySet())
  }
}

private class Tracker {
  var last: List<Float>? = null
  var shown: List<Float>? = null
  var misses = 0
  var since = 0L
  var armed = true
  var busy = false
  var seen = System.currentTimeMillis()
  var captured: List<Float>? = null
}

// Capture modes, live edges and barcodes, flash, gallery import, and a page stack that opens review.
@Composable
private fun Capture(
  doc: ScanDoc, retake: ScanPage?, paused: Boolean, onAdd: (List<ScanPage>) -> Unit, onRecent: () -> Unit, onReview: () -> Unit, onClose: () -> Unit,
) {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  var denied by remember { mutableStateOf(false) }
  var kind by remember { mutableStateOf(retake?.kind ?: "doc") }
  val modes = rememberPagerState(initialPage = MODES.indexOf(kind).coerceAtLeast(0)) { MODES.size }
  var announce by remember { mutableStateOf(false) }
  var modeList by remember { mutableStateOf(false) }
  LaunchedEffect(kind) {
    if (announce) {
      kotlinx.coroutines.delay(760)
      announce = false
    }
  }
  var flash by remember { mutableStateOf("off") }
  var auto by remember { mutableStateOf(false) } // manual by default: the shutter fires only when tapped
  var corners by remember { mutableStateOf<List<Float>?>(null) }
  var steady by remember { mutableStateOf(false) }
  var lost by remember { mutableStateOf(false) }
  var busy by remember { mutableStateOf(false) }
  var cameraControls by remember { mutableStateOf(CameraControlState()) }
  var showCameraControls by remember { mutableStateOf(false) }
  var zoomGesture by remember { mutableStateOf(0) }
  var showZoom by remember { mutableStateOf(false) }
  LaunchedEffect(zoomGesture) {
    if (zoomGesture > 0) {
      showZoom = true
      kotlinx.coroutines.delay(1400)
      showZoom = false
    }
  }
  BackHandler(showCameraControls && !paused) { showCameraControls = false }
  var focusPoint by remember { mutableStateOf<Offset?>(null) }
  var front by remember { mutableStateOf<Shot?>(null) } // ID card: front captured, waiting for the back
  var selfie by remember { mutableStateOf(false) } // the front-facing lens instead of the back one
  var single by remember { mutableStateOf(true) } // Single: every capture goes to review; Batch keeps shooting
  val hasFrontLens = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT) }
  var barcode by remember { mutableStateOf<Pair<String, String>?>(null) }
  var spread by remember { mutableStateOf<Photo?>(null) }
  var captureError by remember { mutableStateOf("") }
  val book = kind == "book" && retake == null
  val flashFx = remember { Animatable(0f) }
  val track = remember { Tracker() }
  val detecting = kind != "whiteboard" && !book
  val camera = remember { DocCamera(context) }
  val latestPaused = remember { mutableStateOf(paused) }.apply { value = paused }
  val latestAuto = rememberUpdatedState(auto && !modeList && !showCameraControls && !showZoom && !announce && !modes.isScrollInProgress)
  val latestDetecting = remember { mutableStateOf(detecting) }.apply { value = detecting }
  val latestRetake = remember { mutableStateOf(retake) }.apply { value = retake }
  val activeSpread = spread
  LaunchedEffect(focusPoint) {
    if (focusPoint != null) {
      kotlinx.coroutines.delay(1300)
      focusPoint = null
    }
  }
  DisposableEffect(activeSpread) { onDispose { deleteQuietly(activeSpread?.path) } }
  BackHandler(!paused && (busy || activeSpread != null)) {
    if (!busy) { spread = null; captureError = "" }
  }

  // Ask once each time the camera opens; after a permanent denial the button opens Settings instead.
  LaunchedEffect(Unit) {
    if (!granted) {
      granted = runCatching { awaitResult(ActivityResultContracts.RequestPermission(), Manifest.permission.CAMERA) }.getOrDefault(false)
      denied = !granted
    }
  }
  LaunchedEffect(retake?.id) { if (retake != null) kind = retake.kind }
  LaunchedEffect(kind, retake?.id) { // reset the auto-capture tracker when the mode changes
    front = null
    corners = null
    barcode = null
    captureError = ""
    steady = false
    lost = false
    track.last = null; track.shown = null; track.misses = 0; track.since = 0; track.armed = true; track.seen = System.currentTimeMillis(); track.captured = null
  }
  camera.detecting = detecting && !paused
  camera.barcodes = kind == "doc" && !paused && retake == null
  camera.flash = if (selfie) "off" else flash // the back camera's choice comes back when you flip back

  val addPhoto: suspend (Photo, String, ScanPage?) -> Unit = { photo, as_, replacing ->
    val shot = withContext(Dispatchers.IO) { makeShot(doc.id, photo, as_) }
    if (as_ == "id" && front == null) front = shot
    else {
      onAdd(listOf(ScanPage(replacing?.id ?: uid(), as_, replacing?.size ?: "fit", if (as_ == "id" && front != null) listOf(front!!, shot) else listOf(shot))))
      front = null
      if (replacing != null) onReview()
    }
  }

  suspend fun addSpread(photo: Photo, layout: BookLayout) {
    val staged = mutableListOf<ScanPage>()
    var added = false
    try {
      withContext(Dispatchers.IO) { splitBookPages(doc.id, photo, layout, staged) }
      onAdd(staged.toList())
      added = true
    } finally {
      if (!added) staged.forEach { deleteQuietly(it.shots.single().src) }
    }
  }

  val shoot = {
    if (!track.busy && !latestPaused.value && spread == null) {
      val replacing = latestRetake.value
      val mode = replacing?.kind ?: kind
      val spreadCapture = mode == "book" && replacing == null
      track.busy = true // detection frames arriving mid-capture can't fire a second shot
      track.armed = false
      busy = true
      captureError = ""
      scope.launch {
        launch { flashFx.snapTo(1f); flashFx.animateTo(0f, tween(260)) }
        try {
          val photo = camera.takePicture(spreadCapture)
          if (spreadCapture) spread = photo
          else try {
            val warning = if (!single || mode == "id") warningMessage(scanWarnings(photo.path)) else ""
            if (warning.isNotEmpty()) Toast.makeText(context, warning, Toast.LENGTH_LONG).show()
            track.captured = photo.corners
            addPhoto(photo, mode, replacing)
            // Single mode: hand the fresh page to review right away, like the shutter of a one-page scan.
            if (single && replacing == null && front == null && mode != "book") onReview()
          } finally {
            deleteQuietly(photo.path)
          }
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          captureError = tr("scan.captureFail")
        } finally {
          track.busy = false
          busy = false
        }
      }
    }
  }
  val latestShoot by rememberUpdatedState(shoot)

  val onDetect = { found0: List<Float>? ->
    val t = track
    val now = System.currentTimeMillis()
    var found = found0?.takeIf { it.size == 8 }
    // Steady outline: ease small movements, and ride out a couple of missed frames before letting go.
    val shownNow = t.shown
    if (found != null && shownNow != null && moved(found, shownNow) < 0.05f) found = found.mapIndexed { i, v -> shownNow[i] * 0.55f + v * 0.45f }
    if (found == null && t.shown != null && ++t.misses <= 3) Unit
    else {
      t.misses = 0
      t.shown = found
      corners = found
      if (found == null) {
        t.last = null; t.since = 0; t.armed = true // page left the frame: ready for the next one
        steady = false
        lost = now - t.seen > NOT_FOUND_MS
      } else {
        t.seen = now
        lost = false
        if (t.captured?.let { moved(found, it) > 0.12f } == true) t.armed = true // a different page is in view
        if (t.last == null || moved(found, t.last!!) > 0.02f) t.since = now
        t.last = found
        steady = now - t.since > 250 && latestAuto.value && t.armed
        if (latestAuto.value && !latestPaused.value && latestDetecting.value && t.armed && now - t.since > STEADY_MS) latestShoot()
      }
    }
  }

  DisposableEffect(granted, selfie) {
    val main = ContextCompat.getMainExecutor(context)
    camera.onControlsChanged = { state -> main.execute { cameraControls = state } }
    camera.onDetect = { c -> main.execute { if (latestDetecting.value && !latestPaused.value) onDetect(c) } }
    camera.onBarcode = { text, format -> main.execute { if (camera.barcodes) barcode = text to format } }
    corners = null // the old lens's outline doesn't belong on the new one
    barcode = null
    val binding = if (granted) scope.launch { runCatching { camera.bind(owner, selfie) } } else null
    onDispose { binding?.cancel() }
  }
  DisposableEffect(Unit) { onDispose { camera.release() } }

  val importPhotos = {
    if (!track.busy && !paused) {
      track.busy = true
      busy = true
      scope.launch {
        try {
          val picked = pickImages(retake == null)
          val as_ = when {
            kind == "id" -> "card" // one gallery photo can't be both sides
            book -> "doc" // ordinary gallery import; only the shutter captures a spread
            else -> kind
          }
          var added = 0
          for (a in picked) {
            try {
              addPhoto(detectPage(a.path), as_, retake)
              added++
            } catch (e: CancellationException) {
              throw e
            } catch (_: Exception) {}
          }
          if (added > 0 && retake == null) onReview()
        } finally {
          track.busy = false
          busy = false
        }
      }
    }
    Unit
  }

  if (activeSpread != null) {
    BookSpreadReview(activeSpread, busy, captureError, onDiscard = { spread = null; captureError = "" }) { layout ->
      if (!track.busy) {
        track.busy = true
        busy = true
        captureError = ""
        scope.launch {
          try {
            addSpread(activeSpread, layout)
            spread = null
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            captureError = tr("scan.addPagesFail")
          } finally {
            track.busy = false
            busy = false
          }
        }
      }
    }
    return
  }

  // Keep a half-finished ID pair together until the back is taken or the front discarded.
  val canSwitch = !busy && front == null && retake == null && !paused
  LaunchedEffect(modes.settledPage, canSwitch) {
    if (canSwitch && !track.busy && !modes.isScrollInProgress) {
      val next = MODES[modes.settledPage]
      if (kind != next) {
        showCameraControls = false
        announce = true
        kind = next
      }
    }
  }
  val guide = when {
    book -> tr("scan.hintBook")
    !detecting -> tr("scan.hintWhiteboard")
    kind == "id" -> if (front != null) tr("scan.hintIdBack") else tr("scan.hintIdFront")
    kind == "table" -> tr("scan.hintTable")
    kind == "slide" -> tr("scan.hintSlide")
    kind == "text" -> tr("scan.hintText")
    kind == "card" -> tr("scan.hintCard")
    else -> tr("scan.hintDoc")
  }
  val status = when {
    busy -> tr("scan.busy")
    captureError.isNotEmpty() -> captureError
    !detecting || !auto || showZoom -> ""
    steady -> tr("scan.capturingSteady")
    lost -> tr("scan.notFound")
    corners != null -> tr("scan.steady")
    else -> tr("scan.looking")
  }

  if (modeList && canSwitch) AppDialog({ modeList = false }, tr("scan.allModes")) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      MODES.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth()) {
          pair.forEach { m ->
            val tint = if (kind == m) c.accent else c.ink
            Column(Modifier.weight(1f).tap {
              modeList = false
              scope.launch { modes.animateScrollToPage(MODES.indexOf(m)) }
            }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(modeIcon(m), 28.dp, tint)
              T(tr("scan.mode.$m"), Type.med, tint, Modifier.padding(top = 4.dp), align = TextAlign.Center)
            }
          }
        }
      }
    }
  }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Tap(I.close, tr("scan.close")) { if (!track.busy) { if (doc.pages.isNotEmpty()) onReview() else onClose() } }
      if (retake != null) T(tr("scan.retakePage"), Type.bold.copy(fontSize = 16.sp), ScanUi.text, Modifier.weight(1f), align = TextAlign.Center) else Spacer(Modifier.weight(1f))
      if (retake == null && doc.pages.isEmpty() && front == null) Tap(I.history, tr("scan.recentScans")) { if (!track.busy) onRecent() }
      if (doc.pages.isNotEmpty() && canSwitch) Tap(I.viewGridOutline, tr("scan.allModes")) { modeList = true }
      // Flash stays in its place whatever the lens, so nothing shifts when flipping: front lenses have no flash on most
      // phones, so there it's dimmed and off.
      val (next, glyph) = when (flash) { "off" -> "auto" to I.flashOff; "auto" -> "on" to I.flashAuto; else -> "off" to I.flash }
      Box(Modifier.graphicsLayer { alpha = if (selfie) 0.35f else 1f }) {
        Tap(if (selfie) I.flashOff else glyph, if (selfie) tr("scan.noFrontFlash") else tr("scan.flash", flash)) { if (!selfie) flash = next }
      }
      if (hasFrontLens) Tap(I.cameraFlipOutline, if (selfie) tr("scan.toBack") else tr("scan.toFront")) { if (!track.busy) selfie = !selfie }
      if (detecting) {
        val tint by animateColorAsState(if (auto) ScanUi.accent else ScanUi.text, label = "auto")
        Row(Modifier.tap(scaleTo = 0.92f) { auto = !auto }.padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(if (auto) I.cameraIris else I.gestureTap, 20.dp, tint)
          Spacer(Modifier.size(4.dp))
          T(if (auto) tr("scan.auto") else tr("scan.manual"), Type.med, tint)
        }
      }
    }

    // The preview fills all the space, cropping the 3:4 camera frame at its edges like a camera app (the photo keeps
    // the whole frame). The page outline is in fractions of that full frame, so it's mapped through the same crop.
    Box(Modifier.fillMaxWidth().weight(1f)) {
      Box(Modifier.fillMaxSize().background(ScanUi.panel)) {
        if (granted) {
          AndroidView({ camera.preview }, Modifier.fillMaxSize(), update = { camera.showWholeFrame(book) })
          Box(
            Modifier.fillMaxSize()
              .pointerInput(camera, showCameraControls, paused) {
                detectTapGestures { point ->
                  if (!latestPaused.value && !showCameraControls) {
                    focusPoint = point
                    camera.focusAt(point.x, point.y)
                  }
                }
              }
              .pointerInput(camera, showCameraControls, paused) {
                detectTransformGestures { _, _, zoom, _ ->
                  if (!latestPaused.value && !showCameraControls && abs(zoom - 1f) > 0.001f) {
                    camera.zoomBy(zoom)
                    zoomGesture++
                  }
                }
              },
          ) {
            focusPoint?.let { point ->
              Canvas(Modifier.fillMaxSize()) {
                val center = Offset(point.x, point.y)
                val radius = 27.dp.toPx()
                drawCircle(Color.White, radius, center, style = Stroke(2.dp.toPx()))
                drawCircle(ScanUi.accent, radius, center, style = Stroke(1.dp.toPx()))
                val tick = 7.dp.toPx()
                for (direction in listOf(-1f, 1f)) {
                  drawLine(Color.White, Offset(center.x + direction * (radius - tick), center.y), Offset(center.x + direction * radius, center.y), 2.dp.toPx(), StrokeCap.Round)
                  drawLine(Color.White, Offset(center.x, center.y + direction * (radius - tick)), Offset(center.x, center.y + direction * radius), 2.dp.toPx(), StrokeCap.Round)
                }
              }
            }
          }
          if (!showCameraControls && !announce && corners == null) Canvas(Modifier.fillMaxSize()) {
            val aspect = when (kind) {
              "id", "card" -> 1.586f
              "slide" -> 16f / 9f
              "whiteboard" -> 4f / 3f
              "table" -> 1.15f
              "text" -> 0.76f
              else -> return@Canvas
            }
            val w = minOf(size.width * .88f, size.height * .68f * aspect)
            val h = w / aspect
            val ink = Color.White.copy(alpha = .83f)
            val arm = minOf(w, h) * .13f
            for (x in listOf(-1f, 1f)) for (y in listOf(-1f, 1f)) {
              val p = center + Offset(x*w/2, y*h/2)
              drawLine(ink, p, p - Offset(x*arm, 0f), 2.dp.toPx(), StrokeCap.Round)
              drawLine(ink, p, p - Offset(0f, y*arm), 2.dp.toPx(), StrokeCap.Round)
            }
            if (kind == "table" || kind == "text") for (i in -1..1) {
              val row = center + Offset(0f, i*h/4)
              drawLine(ink.copy(alpha = .38f), row - Offset(w/2,0f), row + Offset(w/2,0f), 1.dp.toPx())
            }
          }
          corners?.let { cs ->
            Canvas(Modifier.fillMaxSize()) {
              val fw = max(size.width, size.height * 3 / 4) // the frame as shown, before the crop
              val fh = fw * 4 / 3
              val ox = (size.width - fw) / 2
              val oy = (size.height - fh) / 2
              val pts = (0 until 4).map { Offset(ox + cs[it * 2] * fw, oy + cs[it * 2 + 1] * fh) }
              val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
              drawPath(path, ScanUi.accentSoft)
              drawPath(path, ScanUi.accent, style = Stroke(2.5.dp.toPx()))
              pts.forEach { drawCircle(Color.White, 9.dp.toPx(), it); drawCircle(ScanUi.accent, 9.dp.toPx(), it, style = Stroke(4.dp.toPx())) }
            }
          }
          if (showZoom && !showCameraControls && !paused) {
            T(String.format(Locale.US, "%.1fx", cameraControls.zoom), Type.bold.copy(fontSize = 18.sp, lineHeight = 24.sp),
              Color.White, Modifier.align(Alignment.Center).background(ScanUi.scrim, CircleShape).padding(horizontal = 20.dp, vertical = 10.dp))
          }
          Box(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 10.dp)
            .background(if (showCameraControls) ScanUi.accent else ScanUi.scrim, CircleShape)) {
            Tap(if (showCameraControls) I.close else I.tuneVariant, if (showCameraControls) tr("scan.close") else tr("scan.cameraControls"),
              tint = if (showCameraControls) ScanUi.onAccent else Color.White) { showCameraControls = !showCameraControls }
          }
          androidx.compose.animation.AnimatedVisibility(
            visible = showCameraControls && !paused,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp),
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 4 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 4 },
          ) {
            Column(
              Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                .fillMaxWidth().background(ScanUi.scrim, RoundedCornerShape(Radius.control))
                .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
              T(tr("scan.cameraControls"), Type.bold, Color.White, Modifier.padding(bottom = 3.dp))
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(I.magnify, 18.dp, Color.White)
                T(tr("scan.zoom"), Type.med, Color.White, Modifier.weight(1f).padding(start = 8.dp))
                T(String.format(Locale.US, "%.1f×", cameraControls.zoom), Type.bold, Color.White)
              }
              if (cameraControls.maxZoom > cameraControls.minZoom) {
                Slider(
                  value = cameraControls.zoom.coerceIn(cameraControls.minZoom, cameraControls.maxZoom),
                  onValueChange = camera::setZoomRatio,
                  modifier = Modifier.semantics { contentDescription = tr("scan.zoom") },
                  valueRange = cameraControls.minZoom..cameraControls.maxZoom,
                  colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ScanUi.accent),
                )
              }
              if (cameraControls.maxExposure > cameraControls.minExposure) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(I.tuneVariant, 18.dp, Color.White)
                  T(tr("scan.exposure"), Type.med, Color.White, Modifier.weight(1f).padding(start = 8.dp))
                  val ev = cameraControls.exposure * cameraControls.exposureStep
                  T(String.format(Locale.US, "%+.1f EV", ev), Type.bold, Color.White)
                }
                Slider(
                  value = cameraControls.exposure.toFloat().coerceIn(cameraControls.minExposure.toFloat(), cameraControls.maxExposure.toFloat()),
                  onValueChange = { camera.setExposure(it.roundToInt()) },
                  modifier = Modifier.semantics { contentDescription = tr("scan.exposure") },
                  valueRange = cameraControls.minExposure.toFloat()..cameraControls.maxExposure.toFloat(),
                  colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ScanUi.accent),
                )
              }
            }
          }
        } else {
          Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(I.cameraOffOutline, 36.dp, ScanUi.dim)
            T(tr("scan.allowCamera"), Type.item, ScanUi.text, Modifier.padding(vertical = 12.dp), align = TextAlign.Center)
            T(
              if (denied) tr("scan.openSettings") else tr("scan.allowCta"), Type.bold, ScanUi.onAccent,
              Modifier.tap(shape = CircleShape) {
                if (denied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                else scope.launch { granted = runCatching { awaitResult(ActivityResultContracts.RequestPermission(), Manifest.permission.CAMERA) }.getOrDefault(false); denied = !granted }
              }.background(ScanUi.accent, CircleShape).padding(horizontal = 22.dp, vertical = 10.dp),
            )
          }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = flashFx.value }.background(Color.White))

        val statusBg by animateColorAsState(if (steady) ScanUi.accent else ScanUi.scrim, label = "status")
        val statusFg by animateColorAsState(if (steady) ScanUi.onAccent else Color.White, label = "statusText")
        androidx.compose.runtime.key(kind) {
          androidx.compose.animation.AnimatedVisibility(announce && granted && !paused && !busy && !showCameraControls && !showZoom,
            Modifier.align(Alignment.Center), enter = fadeIn(tween(130)) + scaleIn(tween(190), initialScale = .84f), exit = fadeOut(tween(170))) {
            Column(Modifier.background(ScanUi.scrim, RoundedCornerShape(20.dp)).padding(horizontal = 24.dp, vertical = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(modeIcon(kind), 52.dp, Color.White)
              T(tr("scan.mode.$kind"), Type.bold, Color.White, Modifier.padding(top = 6.dp))
            }
          }
        }
        if (granted && !showCameraControls && !paused) {
          Column(Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 72.dp, bottom = 10.dp)
            .background(ScanUi.scrim, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            T(guide, Type.med, Color.White, align = TextAlign.Center)
            if (status.isNotEmpty()) T(status, Type.small, statusFg, Modifier.padding(top = 4.dp)
              .background(statusBg, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), align = TextAlign.Center)
          }
        }

        androidx.compose.animation.AnimatedVisibility(front != null, Modifier.align(Alignment.TopCenter), enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
          Row(Modifier.padding(12.dp).fillMaxWidth().background(ScanUi.scrim, RoundedCornerShape(Radius.control)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val img = rememberBitmap(front?.src, 200)
            Box(Modifier.size(56.dp, 40.dp).clip(RoundedCornerShape(4.dp)).background(ScanUi.raised)) { if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
              T(tr("scan.frontCaptured"), Type.bold, ScanUi.text)
              T(tr("scan.nowBack"), Type.small, ScanUi.dim)
            }
            Row(Modifier.tap(enabled = !busy, shape = CircleShape) { front?.let { deleteQuietly(it.src) }; front = null }.background(ScanUi.raised, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(I.cameraRetakeOutline, 16.dp, ScanUi.text)
              Spacer(Modifier.size(5.dp))
              T(tr("scan.retake"), Type.med, ScanUi.text)
            }
          }
        }

        if (!showCameraControls && kind == "doc" && retake == null) barcode?.let { (text, format) ->
          BarcodePreview(text, format, Modifier.align(Alignment.TopCenter)) { barcode = null }
        }
      }
    }

    if (retake == null) {
      // Floating Single/Batch pill, hovering above the mode tabs like CamScanner's one-page/multi-page switch.
      if (kind in DOC_LIKE) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.Center) {
          Row(
            Modifier.background(ScanUi.scrim, CircleShape).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            listOf(true to tr("scan.single"), false to tr("scan.batch")).forEach { (on, label) ->
              val segOn = single == on
              val segColor by animateColorAsState(if (segOn) ScanUi.accent else Color.Transparent, label = "segment")
              Row(
                Modifier.tap(scaleTo = 0.94f) { single = on }
                  .background(segColor, CircleShape).padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(if (on) I.fileDocumentOutline else I.plusBoxMultipleOutline, 16.dp, if (segOn) ScanUi.onAccent else ScanUi.text)
                Spacer(Modifier.size(5.dp))
                T(label, (if (segOn) Type.bold else Type.med).copy(fontSize = 12.5.sp), if (segOn) ScanUi.onAccent else ScanUi.text)
              }
            }
          }
        }
      }
      BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
        val width = minOf(120.dp, maxWidth)
        HorizontalPager(modes, pageSize = PageSize.Fixed(width), userScrollEnabled = canSwitch,
          contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2)) { index ->
          val m = MODES[index]
          val on = index == modes.currentPage
          val color by animateColorAsState(if (on) ScanUi.accent else if (front == null) ScanUi.text else ScanUi.dim, label = "mode")
          Box(Modifier.fillMaxWidth().height(54.dp).tap(enabled = canSwitch) {
            scope.launch { modes.animateScrollToPage(index) }
          }, contentAlignment = Alignment.Center) {
            if (on) Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp).size(6.dp).background(ScanUi.accent, CircleShape))
            T(tr("scan.mode.$m"), (if (on) Type.bold else Type.med).copy(fontSize = 14.sp), color, align = TextAlign.Center)
          }
        }
      }
    }

    Row(Modifier.fillMaxWidth().height(110.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.size(78.dp).tap(enabled = !busy && front == null && !modes.isScrollInProgress, label = tr("scan.importGallery"), onClick = importPhotos),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val tint = if (front == null) ScanUi.text else ScanUi.dim
        Icon(I.imageMultipleOutline, 26.dp, tint)
        T(tr("scan.gallery"), Type.small, tint, Modifier.padding(top = 4.dp))
      }
      val inner by animateColorAsState(if (steady) ScanUi.accent else Color.White, label = "shutter")
      Box(
        Modifier.size(78.dp).tap(enabled = !busy && granted && !modes.isScrollInProgress, shape = CircleShape, scaleTo = 0.9f, label = tr("scan.capture"), onClick = shoot).border(4.dp, ScanUi.accent, CircleShape),
        contentAlignment = Alignment.Center,
      ) { if (busy) Spinner(ScanUi.accent) else Box(Modifier.size(62.dp).background(inner, CircleShape)) }
      val last = doc.pages.takeLast(3)
      Box(Modifier.size(78.dp, 70.dp).tap(enabled = !busy && front == null && (doc.pages.isNotEmpty() || canSwitch),
        label = if (doc.pages.isEmpty()) tr("scan.allModes") else tr("scan.reviewPages", doc.pages.size)) {
        if (!track.busy) { if (doc.pages.isEmpty()) modeList = true else onReview() }
      }, contentAlignment = Alignment.Center) {
        if (doc.pages.isEmpty()) Column(horizontalAlignment = Alignment.CenterHorizontally) {
          val tint = if (canSwitch) ScanUi.text else ScanUi.dim
          Icon(I.viewGridOutline, 26.dp, tint)
          T(tr("scan.modes"), Type.small, tint, Modifier.padding(top = 4.dp))
        }
        last.forEachIndexed { i, p ->
          val img = rememberBitmap(p.shots[0].out ?: p.shots[0].src, 200)
          Box(
            Modifier.size(46.dp, 60.dp).graphicsLayer { rotationZ = (i - last.size + 1) * 7f }.clip(RoundedCornerShape(4.dp)).background(ScanUi.raised)
              .border(1.5.dp, Color.White, RoundedCornerShape(4.dp)),
          ) { if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        if (doc.pages.isNotEmpty()) {
          T("${doc.pages.size}", Type.label.copy(fontSize = 12.sp), ScanUi.onAccent, Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp).background(ScanUi.accent, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp))
        }
      }
    }
  }
}

@Composable
private fun BookSpreadReview(photo: Photo, busy: Boolean, error: String, onDiscard: () -> Unit, onAdd: (BookLayout) -> Unit) {
  var divider by remember(photo.path) { mutableStateOf(0.5f) }
  var rotation by remember(photo.path) { mutableStateOf(0) }
  val turned = rotation % 180 != 0
  val width = if (turned) photo.height else photo.width
  val height = if (turned) photo.width else photo.height
  val split = bookSplitColumn(width, height, divider)
  var fitPage by remember(photo.path) { mutableStateOf(true) }
  val bitmap by androidx.compose.runtime.key(photo.path, rotation) {
    produceState<android.graphics.Bitmap?>(null) {
      value = withContext(Dispatchers.IO) {
        runCatching { DocVision.rotate(DocVision.load(appContext, photo.path, 900), rotation.toFloat()) }.getOrNull()
      }
    }
  }
  val source = bitmap
  val image = remember(source) { source?.asImageBitmap() }
  var frame by remember(source, fitPage) { mutableStateOf<List<Float>?>(null) }
  LaunchedEffect(source, fitPage) {
    if (source == null || split == null) return@LaunchedEffect
    val (points, spine) = withContext(Dispatchers.Default) {
      val found = if (fitPage) runCatching { DocVision.detectBitmap(source)?.map { it.toFloat().coerceIn(0f, 1f) } }.getOrNull() else null
      val p = found?.takeIf { validBook(it) && it[2]-it[0] > .5f && it[4]-it[6] > .5f } ?: fullBook
      val flat = rectifyBook(source, p)
      try { p to detectSpine(flat) } finally { if (flat !== source) flat.recycle() }
    }
    divider = spine
    frame = points
  }
  val points = frame
  val flat by produceState<Pair<List<Float>, android.graphics.Bitmap>?>(null, source, points) {
    if (source == null || points == null) value = null else {
      kotlinx.coroutines.delay(45)
      value = points to withContext(Dispatchers.Default) { rectifyBook(source, points) }
    }
  }
  val preview = remember(flat) { flat?.second?.asImageBitmap() }
  val confirmed = points?.takeIf { it == flat?.first }?.let { BookLayout(divider, rotation, listOf(null, null), it) }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
      T(tr("scan.splitSpread"), Type.bold.copy(fontSize = 16.sp), ScanUi.text, Modifier.weight(1f))
      Row(Modifier.tap(enabled = !busy) { rotation = (rotation + 90) % 360 }.background(ScanUi.raised, CircleShape).padding(12.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(I.rotateRight, 20.dp, ScanUi.accent)
        T(tr("scan.rotateSpread"), Type.med, ScanUi.text, Modifier.padding(start = 6.dp))
      }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
      val ratio = width.toFloat() / height
      val imageWidth = minOf(maxWidth, maxHeight * ratio).coerceAtLeast(1.dp)
      Box(Modifier.size(imageWidth, imageWidth / ratio).clip(RoundedCornerShape(Radius.control)).background(ScanUi.panel)) {
        image?.let { Image(it, tr("scan.spreadImage"), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        if (points != null && split != null) Canvas(Modifier.fillMaxSize().pointerInput(source, busy, fitPage) {
          if (busy) return@pointerInput
          var selected = -1
          detectDragGestures(onDragStart = { pos ->
            val p = frame ?: return@detectDragGestures
            val handles = bookHandles(p, divider, size.width.toFloat(), size.height.toFloat())
            selected = handles.indices.minBy { (handles[it]-pos).getDistance() }
            if (selected >= 8 || (handles[selected]-pos).getDistance() > 30.dp.toPx()) selected = 8
          }) { change, delta ->
            change.consume()
            val p = frame?.toMutableList() ?: return@detectDragGestures
            if (selected == 8) {
              val touch = floatArrayOf(change.position.x/size.width, change.position.y/size.height)
              val transform = android.graphics.Matrix()
              if (transform.setPolyToPoly(p.toFloatArray(), 0, fullBook.toFloatArray(), 0, 4)) {
                transform.mapPoints(touch)
                if (touch[0].isFinite()) divider = touch[0].coerceIn(bookDividerRange)
              }
            } else if (selected >= 0) {
              val indices = if (selected < 4) listOf(selected) else listOf(selected-4, (selected-3)%4)
              for (i in indices) {
                if (selected < 4 || selected%2 == 1) p[2*i] = (p[2*i]+delta.x/size.width).coerceIn(0f,1f)
                if (selected < 4 || selected%2 == 0) p[2*i+1] = (p[2*i+1]+delta.y/size.height).coerceIn(0f,1f)
              }
              if (validBook(p)) frame = p
            }
          }
        }) {
          val h = bookHandles(points, divider, size.width, size.height)
          val top = h[9]
          val bottom = h[10]
          for (i in 0..3) drawLine(ScanUi.accent, h[i], h[(i+1)%4], 3.dp.toPx())
          drawLine(ScanUi.scrim, top, bottom, 5.dp.toPx())
          drawLine(ScanUi.accent, top, bottom, 2.dp.toPx())
          h.take(9).forEachIndexed { i, pos ->
            drawCircle(ScanUi.accent, (if (i in 4..7) 6 else 10).dp.toPx(), pos)
            drawCircle(Color.White, 3.dp.toPx(), pos)
          }
        }
      }
    }
    if (split != null) {
      T(tr("scan.pagePreview"), Type.small, ScanUi.dim, Modifier.padding(vertical = 4.dp))
      Box(Modifier.fillMaxWidth().weight(.72f).background(ScanUi.panel, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        if (confirmed != null && preview != null) {
          Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            confirmed.areas(preview.width, preview.height).forEach { area ->
              Canvas(Modifier.weight(1f).fillMaxSize()) {
                val scale = minOf(size.width / area.width, size.height / area.height)
                val w = (area.width * scale).roundToInt().coerceAtLeast(1)
                val h = (area.height * scale).roundToInt().coerceAtLeast(1)
                drawImage(preview, srcOffset = IntOffset(area.x, area.y), srcSize = IntSize(area.width, area.height),
                  dstOffset = IntOffset((size.width.toInt()-w)/2, (size.height.toInt()-h)/2), dstSize = IntSize(w, h))
              }
            }
          }
        } else Spinner(ScanUi.accent)
      }
    }
    T(
      if (error.isNotEmpty()) error else if (split == null) tr("scan.spreadFail") else tr("scan.dividerHint"),
      Type.med, ScanUi.text, Modifier.fillMaxWidth().padding(top = 12.dp), align = TextAlign.Center,
    )
    if (split != null) Slider(
      divider, { divider = it }, Modifier.fillMaxWidth().semantics { contentDescription = tr("scan.pageDivider") },
      enabled = !busy, valueRange = bookDividerRange,
      colors = SliderDefaults.colors(thumbColor = ScanUi.accent, activeTrackColor = ScanUi.accent, inactiveTrackColor = ScanUi.raised),
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
      val chipColor by animateColorAsState(if (fitPage) ScanUi.accent else ScanUi.raised, label = "fit")
      Row(
        Modifier.tap(scaleTo = 0.94f) { if (!busy) fitPage = !fitPage }
          .background(chipColor, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(if (fitPage) I.check else I.crop, 15.dp, ScanUi.onAccent)
        Spacer(Modifier.size(6.dp))
        T(tr("scan.fitToPage"), Type.med.copy(fontSize = 13.sp), ScanUi.onAccent)
      }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(
        Modifier.weight(1f).height(52.dp).tap(enabled = !busy, shape = CircleShape, onClick = onDiscard)
          .border(1.dp, ScanUi.raised, CircleShape),
        contentAlignment = Alignment.Center,
      ) { T(tr("scan.retakeSpread"), Type.button, if (busy) ScanUi.dim else ScanUi.text) }
      Box(Modifier.weight(1.35f).height(52.dp).tap(enabled = confirmed != null && !busy, shape = CircleShape) { confirmed?.let(onAdd) }
        .background(if (confirmed == null) ScanUi.raised else ScanUi.accent, CircleShape), contentAlignment = Alignment.Center) {
        if (busy) Spinner(ScanUi.onAccent) else T(tr("scan.addPages", 2), Type.button.copy(fontSize = 14.sp), if (confirmed == null) ScanUi.dim else ScanUi.onAccent, align = TextAlign.Center)
      }
    }
  }
}

private fun bookHandles(p: List<Float>, divider: Float, w: Float, h: Float): List<Offset> {
  val corners = List(4) { Offset(p[it*2]*w, p[it*2+1]*h) }
  val edges = List(4) { (corners[it]+corners[(it+1)%4])*.5f }
  val transform = android.graphics.Matrix()
  transform.setPolyToPoly(fullBook.toFloatArray(), 0, FloatArray(8) { p[it] * if (it%2 == 0) w else h }, 0, 4)
  val split = floatArrayOf(divider, .5f, divider, 0f, divider, 1f)
  transform.mapPoints(split)
  return corners + edges + List(3) { Offset(split[2*it], split[2*it+1]) }
}

@Composable
private fun BarcodePreview(text: String, format: String, modifier: Modifier, onDismiss: () -> Unit) {
  val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
  Column(modifier.padding(12.dp).fillMaxWidth().background(ScanUi.panel, RoundedCornerShape(Radius.control)).padding(horizontal = 12.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Icon(I.qrcode, 20.dp, ScanUi.accent)
      T("QR / barcode · ${format.replace('_', ' ')}", Type.bold, ScanUi.text, Modifier.weight(1f).padding(start = 8.dp))
      Tap(I.close, tr("scan.dismissBarcode"), onClick = onDismiss)
    }
    SelectionContainer(Modifier.heightIn(max = 100.dp).verticalScroll(rememberScrollState())) {
      T(text, Type.med, ScanUi.text)
    }
    T(tr("scan.copy"), Type.bold, ScanUi.accent, Modifier.tap(label = tr("scan.copyBarcode")) {
      clipboard?.setPrimaryClip(ClipData.newPlainText("Barcode", text))
    }.padding(horizontal = 8.dp, vertical = 14.dp))
  }
}

@Composable
fun Tap(glyph: Int, label: String, size: Int = 24, tint: Color = ScanUi.text, onClick: () -> Unit) {
  Box(Modifier.size(48.dp).tap(shape = CircleShape, scaleTo = 0.85f, label = label, onClick = onClick), contentAlignment = Alignment.Center) { Icon(glyph, size.dp, tint, label = label) }
}

// ── Recent scans ────────────────────────────────────────────────────────────

// Reachable from the camera's top bar: reopen a scan to keep editing, or delete it.
@Composable
private fun RecentScans(onClose: () -> Unit, onPick: (ScanDoc) -> Unit) {
  var docs by remember { mutableStateOf(listDocs()) }
  var deleting by remember { mutableStateOf<ScanDoc?>(null) }
  FullSheet(onClose, ScanUi.bg) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
      Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Tap(I.close, tr("scan.close"), onClick = onClose)
        T(tr("scan.recentTitle"), Type.bold.copy(fontSize = 16.sp), ScanUi.text, Modifier.weight(1f), align = TextAlign.Center)
        Spacer(Modifier.size(48.dp))
      }
      if (docs.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
          Icon(I.lineScan, 48.dp, ScanUi.dim)
          T(tr("scan.recentEmpty"), Type.body, ScanUi.dim, Modifier.padding(top = 12.dp), align = TextAlign.Center)
        }
      } else Column(Modifier.verticalScroll(rememberScrollState())) {
        docs.forEachIndexed { i, d ->
          Stagger(i) {
            Row(Modifier.fillMaxWidth().tap(pressed = ScanUi.panel) { onPick(d) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
              val first = d.pages.firstOrNull()?.shots?.firstOrNull()
              val img = rememberBitmap(first?.let { it.out ?: it.src }, 200)
              Box(Modifier.size(40.dp, 52.dp).clip(RoundedCornerShape(4.dp)).background(ScanUi.raised)) { if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
              Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                T(d.name, Type.item, ScanUi.text, maxLines = 1)
                T("${pluralTr(d.pages.size, "word.page.one", "word.page.many")} · ${if (d.saved == null) tr("scan.draft") else if (d.isDirty()) tr("scan.unsavedChanges") else tr("scan.saved")} · ${fmtDate(d.modified)}", Type.small, ScanUi.dim)
              }
              d.pdf?.takeIf { inFiles(pathOf(it.path)) && java.io.File(pathOf(it.path)).isFile }
                ?.let { pdf -> Tap(I.filePdfBox, tr("scan.openPdf"), 22) { openFile(pathOf(pdf.path), pdf.name) } }
              Tap(I.deleteOutline, tr("scan.deleteScan"), 22, ScanUi.dim) { deleting = d }
            }
          }
        }
      }
    }
    deleting?.let { d ->
      ConfirmDialog(tr("scan.deleteTitle"), tr("scan.deleteBody"), tr("files.delete"), danger = true, onDismiss = { deleting = null }) {
        deleteDoc(d.id)
        docs = listDocs()
      }
    }
  }
}
