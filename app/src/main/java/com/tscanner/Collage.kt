package com.tscanner

import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

internal enum class CollageLayout(val label: String) { Grid("Grid"), Strip("Stack"), Spotlight("Spotlight") }

internal data class CollageRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
  val width get() = right - left
  val height get() = bottom - top
}

internal fun collageTiles(layout: CollageLayout, count: Int, width: Int, height: Int, gap: Int): List<CollageRect> {
  fun row(columns: Int, top: Int, bottom: Int): List<CollageRect> {
    val space = width - (columns + 1) * gap
    return List(columns) { i ->
      val left = (i + 1) * gap + i * space / columns
      val right = (i + 1) * gap + (i + 1) * space / columns
      CollageRect(left, top, right, bottom)
    }
  }
  if (layout == CollageLayout.Spotlight) {
    val split = (height - 3 * gap) * 3 / 5 + gap
    return row(1, gap, split) + row(count - 1, split + gap, height - gap)
  }
  val columns = if (layout == CollageLayout.Strip) 1 else 2
  val rows = (count + columns - 1) / columns
  val space = height - (rows + 1) * gap
  return (0 until rows).flatMap { i ->
    val top = (i + 1) * gap + i * space / rows
    val bottom = (i + 1) * gap + (i + 1) * space / rows
    row(minOf(columns, count - i * columns), top, bottom)
  }
}

internal fun collageCrop(width: Int, height: Int, tileWidth: Int, tileHeight: Int): CollageRect {
  val ratio = tileWidth.toDouble() / tileHeight
  val w = minOf(width, (height * ratio).roundToInt()).coerceAtLeast(1)
  val h = minOf(height, (width / ratio).roundToInt()).coerceAtLeast(1)
  val x = (width - w) / 2
  val y = (height - h) / 2
  return CollageRect(x, y, x + w, y + h)
}

private const val MAX_COLLAGE_PHOTOS = 6
private enum class CollageSize(val label: String, val width: Int, val height: Int) {
  Square("Square", 1800, 1800), Portrait("Portrait", 1440, 1800), Landscape("Landscape", 1800, 1350),
}
private enum class CollageSpacing(val label: String, val pixels: Int) {
  None("None", 0), Thin("Thin", 18), Wide("Wide", 42),
}
private data class CollagePhoto(val input: Picked, val preview: Bitmap)

private fun CollageRect.androidRect() = Rect(left, top, right, bottom)

private fun BitmapCanvas.drawPhoto(photo: Bitmap, tile: CollageRect, paint: Paint) {
  val crop = collageCrop(photo.width, photo.height, tile.width, tile.height)
  drawBitmap(photo, crop.androidRect(), tile.androidRect(), paint)
}

private suspend fun saveCollage(photos: List<CollagePhoto>, tiles: List<CollageRect>, preset: CollageSize): Saved =
  withContext(Dispatchers.IO) {
    val temp = File.createTempFile("collage-", ".jpg", appContext.cacheDir)
    try {
      val bitmap = Bitmap.createBitmap(preset.width, preset.height, Bitmap.Config.ARGB_8888)
      try {
        val canvas = BitmapCanvas(bitmap)
        canvas.drawColor(LightPalette.page.toArgb())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        for ((index, photo) in photos.withIndex()) {
          ensureActive()
          val original = DocVision.load(appContext, photo.input.path, 1800)
          try { canvas.drawPhoto(original, tiles[index], paint) }
          finally { original.recycle() }
        }
        temp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
      } finally { bitmap.recycle() }
      ensureActive()
      adoptTemp(temp, "Collage", "jpg")
    } finally { temp.delete() }
  }

@Composable
private fun CollagePreview(photos: List<CollagePhoto>, tiles: List<CollageRect>, preset: CollageSize) {
  val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
  val placeholder = c.lineStrong
  Box(
    Modifier.fillMaxWidth().background(c.sunken, RoundedCornerShape(Radius.group)).padding(14.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(
      Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(preset.width.toFloat() / preset.height)
        .background(if (photos.isEmpty()) c.surface else LightPalette.page)
        .semantics { contentDescription = if (photos.isEmpty()) "Example collage layout" else "Collage preview" },
    ) {
      val sx = size.width / preset.width
      val sy = size.height / preset.height
      if (photos.isEmpty()) {
        for (tile in tiles) {
          drawRect(placeholder, Offset(tile.left * sx, tile.top * sy), Size(tile.width * sx, tile.height * sy))
        }
      } else {
        drawIntoCanvas { canvas ->
          canvas.nativeCanvas.apply {
            save()
            scale(sx, sy)
            for ((index, photo) in photos.withIndex()) drawPhoto(photo.preview, tiles[index], paint)
            restore()
          }
        }
      }
    }
  }
}

@Composable
fun CollageScreen() {
  val nav = LocalNav.current
  val scope = rememberCoroutineScope()
  var photos by remember { mutableStateOf(emptyList<CollagePhoto>()) }
  var layout by remember { mutableStateOf(CollageLayout.Grid) }
  var preset by remember { mutableStateOf(CollageSize.Square) }
  var spacing by remember { mutableStateOf(CollageSpacing.Thin) }
  var loading by remember { mutableStateOf(false) }
  var saving by remember { mutableStateOf(false) }
  var message by remember { mutableStateOf("") }
  var saved by remember { mutableStateOf<Saved?>(null) }
  val busy = loading || saving
  val tiles = remember(photos.size, layout, preset, spacing) {
    collageTiles(layout, if (photos.isEmpty()) 3 else photos.size, preset.width, preset.height, spacing.pixels)
  }

  Screen(bottom = 40.dp) {
    BackBar("Tools") { nav.back() }
    LargeTitle("Photo Collage", "Arrange 2–6 photos and save them as one JPEG.")
    CollagePreview(photos, tiles, preset)
    Btn(
      if (photos.isEmpty()) "Choose photos" else "Change photos (${photos.size})",
      Modifier.fillMaxWidth().padding(top = 12.dp), I.imageOutline, BtnKind.Secondary,
      enabled = !busy, busy = loading,
    ) {
      if (!busy) scope.launch {
        loading = true
        message = ""
        try {
          val picked = pickImages(true, MAX_COLLAGE_PHOTOS)
          if (picked.isEmpty()) return@launch
          if (picked.size !in 2..MAX_COLLAGE_PHOTOS) {
            message = "Choose between 2 and $MAX_COLLAGE_PHOTOS photos."
            return@launch
          }
          photos = withContext(Dispatchers.IO) {
            picked.map { input ->
              ensureActive()
              CollagePhoto(input, DocVision.load(appContext, input.path, 640))
            }
          }
          saved = null
        } catch (e: CancellationException) { throw e }
        catch (e: UserError) { message = e.message.orEmpty() }
        catch (_: Exception) { message = "Couldn’t read one or more photos. Try choosing them again." }
        finally { loading = false }
      }
    }

    if (photos.isNotEmpty()) {
      GroupLabel("Layout")
      ChipRow(CollageLayout.entries.map { it to it.label }, layout) { if (!busy) { layout = it; saved = null } }
      GroupLabel("Canvas shape")
      ChipRow(CollageSize.entries.map { it to it.label }, preset) { if (!busy) { preset = it; saved = null } }
      GroupLabel("White spacing")
      ChipRow(CollageSpacing.entries.map { it to it.label }, spacing) { if (!busy) { spacing = it; saved = null } }
      T("${preset.width} × ${preset.height} px", Type.small, c.sub, Modifier.padding(top = 12.dp))
      Btn("Save JPEG", Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !busy, busy = saving) {
        if (!busy) scope.launch {
          saving = true
          message = ""
          saved = null
          try { saved = saveCollage(photos, tiles, preset) }
          catch (e: CancellationException) { throw e }
          catch (_: Exception) { message = "Couldn’t save the collage. Try again." }
          finally { saving = false }
        }
      }
    }
    if (message.isNotEmpty()) T(message, Type.small, c.sub, Modifier.padding(top = 8.dp))
    saved?.let { file ->
      T("Saved to Files", Type.small, c.sub, Modifier.padding(top = 12.dp))
      MenuRow(I.shareVariantOutline, "Share saved JPEG", file.name) { share(file.path, file.name) }
    }
  }
}
