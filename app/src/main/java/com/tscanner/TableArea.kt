package com.tscanner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// Drag with the always-available pointer scope API: reports the drag as fractions of the measured box.
private fun dragFracs(onDrag: (Float, Float) -> Unit) = Modifier.pointerInput(Unit) {
  awaitPointerEventScope {
    while (true) {
      val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
      down.consume()
      while (true) {
        val e = awaitPointerEvent()
        val ch = e.changes.firstOrNull() ?: continue
        val dx = ch.position.x - ch.previousPosition.x
        val dy = ch.position.y - ch.previousPosition.y
        ch.consume()
        onDrag(dx / size.width.coerceAtLeast(1), dy / size.height.coerceAtLeast(1))
        if (!ch.pressed) break
      }
    }
  }
}

// CamScanner's confirm-the-table-area step: the user drags a rectangle over the page, and only the ruled grid
// inside it is read. The rectangle is kept in fractions of the image, so it maps to any rendered size.

@Composable
fun TableAreaEditor(pdfPath: String, onCancel: () -> Unit, onConfirm: (List<Float>) -> Unit) {
  var thumb by remember { mutableStateOf<Thumb?>(null) }
  androidx.compose.runtime.LaunchedEffect(pdfPath) {
    thumb = withContext(Dispatchers.IO) { renderPage(pdfPath, 0, 1400) }
  }
  // Region as fractions: x, y, w, h of the page image.
  var region by remember { mutableStateOf(listOf(0.05f, 0.05f, 0.9f, 0.9f)) }
  var boxSize by remember { mutableStateOf(IntSize.Zero) }

  Column(Modifier.fillMaxSize().background(ScanUi.bg).statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Tap(I.close, "Cancel", onClick = onCancel)
      T("Confirm table area", Type.bold.copy(fontSize = 16.sp), ScanUi.text, Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
      Spacer(Modifier.size(48.dp))
    }
    T("Drag the handles around the table with visible borders. Only the area inside is read.", Type.small, ScanUi.dim, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
    Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
      val t = thumb
      if (t == null) {
        Spinner(ScanUi.accent)
      } else {
        val bmp = rememberBitmap(t.path, 1400)
        Box(
          Modifier
            .onSizeChanged { boxSize = it }
            .background(Color.White, RoundedCornerShape(2.dp)),
        ) {
          if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
          Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .then(dragFracs { dx, dy ->
              region = listOf(
                (region[0] + dx).coerceIn(0f, 0.95f),
                (region[1] + dy).coerceIn(0f, 0.95f),
                region[2].coerceIn(0.05f, 1f - region[0]),
                region[3].coerceIn(0.05f, 1f - region[1]),
              )
            })) {
            val w = size.width
            val h = size.height
            val l = region[0] * w
            val tp = region[1] * h
            val r = l + region[2] * w
            val b = tp + region[3] * h
            // Dim everything outside the chosen area, like a photo cropper.
            drawRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset.Zero, size = this.size)
            drawRect(Color.Transparent, topLeft = Offset(l, tp), size = androidx.compose.ui.geometry.Size(r - l, b - tp), blendMode = BlendMode.Clear)
            drawRect(ScanUi.accent, topLeft = Offset(l, tp), size = androidx.compose.ui.geometry.Size(r - l, b - tp), style = Stroke(2.dp.toPx()))
            val handle = 5.dp.toPx()
            for (corner in listOf(Offset(l, tp), Offset(r, tp), Offset(l, b), Offset(r, b))) {
              drawCircle(Color.White, handle, corner)
              drawCircle(ScanUi.accent, handle, corner, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
          }
          // Corner resize handles, positioned exactly on the drawn rectangle corners (not the layout
          // corners — dragging at the visible handles was dead before this fix).
          val handlePx = with(LocalDensity.current) { 22.dp.toPx() }
          fun at(x: Float, y: Float) = Modifier
            .offset { IntOffset((x - handlePx).roundToInt(), (y - handlePx).roundToInt()) }
            .size(44.dp)
          Box(
            at(region[0] * boxSize.width, region[1] * boxSize.height)
              .then(dragFracs { dx, dy ->
                val right = region[0] + region[2]
                val bottom = region[1] + region[3]
                val left = (region[0] + dx).coerceIn(0f, right - 0.05f)
                val top = (region[1] + dy).coerceIn(0f, bottom - 0.05f)
                region = listOf(left, top, right - left, bottom - top)
              }),
          )
          Box(
            at((region[0] + region[2]) * boxSize.width, (region[1] + region[3]) * boxSize.height)
              .then(dragFracs { dx, dy ->
                val w2 = (region[2] + dx).coerceIn(0.05f, 1f - region[0])
                val h2 = (region[3] + dy).coerceIn(0.05f, 1f - region[1])
                region = listOf(region[0], region[1], w2, h2)
              }),
          )
        }
      }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Btn("Cancel", Modifier.weight(1f), I.close, BtnKind.Secondary, height = 46.dp, onClick = onCancel)
      Btn("Read table", Modifier.weight(1f), I.fileExcelOutline, height = 46.dp) { onConfirm(region) }
    }
  }
}
