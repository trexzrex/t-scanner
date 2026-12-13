package com.tscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlin.math.roundToInt

@Serializable
private data class PhotoSize(val width: Double, val height: Double) {
  private fun mm(value: Double) = if (value == value.toInt().toDouble()) value.toInt().toString() else value.toString()
  val label get() = "${mm(width)} × ${mm(height)} mm"
  val pixels get() = (width * 300 / 25.4).roundToInt() to (height * 300 / 25.4).roundToInt()
}

private val photoSizes by lazy {
  appContext.assets.open("id-photo-sizes.json").bufferedReader().use { json.decodeFromString<List<PhotoSize>>(it.readText()) }
}

private fun savePhoto(bitmap: Bitmap, size: PhotoSize): Saved {
  val temp = File.createTempFile("portrait-", ".jpg", appContext.cacheDir)
  try {
    temp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
    ExifInterface(temp.path).apply {
      setAttribute("XResolution", "300/1")
      setAttribute("YResolution", "300/1")
      setAttribute("ResolutionUnit", "2") // inches
      saveAttributes()
    }
    return adoptTemp(temp, "ID Photo ${size.label}", "jpg")
  } finally {
    temp.delete()
  }
}

private fun cropPhoto(source: Bitmap, size: PhotoSize, x: Float, y: Float, zoom: Float): Bitmap {
  val (width, height) = size.pixels
  val ratio = width.toFloat() / height
  val cropWidth = (minOf(source.width.toFloat(), source.height * ratio) / zoom).roundToInt().coerceIn(1, source.width)
  val cropHeight = (cropWidth / ratio).roundToInt().coerceIn(1, source.height)
  val left = (x * source.width - cropWidth / 2f).roundToInt().coerceIn(0, source.width - cropWidth)
  val top = (y * source.height - cropHeight / 2f).roundToInt().coerceIn(0, source.height - cropHeight)
  return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { out ->
    val canvas = Canvas(out)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawBitmap(source, Rect(left, top, left + cropWidth, top + cropHeight), Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
  }
}

@Composable
internal fun IdPhotoScreen() {
  val nav = LocalNav.current
  val scope = rememberCoroutineScope()
  var source by remember { mutableStateOf<Bitmap?>(null) }
  var preset by remember { mutableStateOf(photoSizes[2]) }
  var x by remember { mutableStateOf(.5f) }
  var y by remember { mutableStateOf(.5f) }
  var zoom by remember { mutableStateOf(1f) }
  var busy by remember { mutableStateOf(false) }
  var message by remember { mutableStateOf("") }
  var saved by remember { mutableStateOf<Saved?>(null) }
  val image = source
  val crop = remember(image, preset, x, y, zoom) { image?.let { cropPhoto(it, preset, x, y, zoom) } }

  Screen(bottom = 40.dp) {
    BackBar("Tools") { nav.back() }
    LargeTitle("ID Photo", "Crop a portrait to a print size. Check your issuing authority’s photo rules before submitting.")
    val pinned = "idPhoto" in Pins.ids
    Btn(if (pinned) "Unpin from Tools" else "Pin to Tools", icon = if (pinned) I.pin else I.pinOutline, kind = BtnKind.Secondary) {
      Pins.toggle("idPhoto")
    }
    Btn(if (image == null) "Choose portrait" else "Choose another portrait", Modifier.fillMaxWidth().padding(top = 12.dp), I.imageOutline, BtnKind.Secondary, busy = busy) {
      if (!busy) scope.launch {
        busy = true
        message = ""
        try {
          val picked = pickImages(false).firstOrNull() ?: return@launch
          val bitmap = withContext(Dispatchers.IO) { DocVision.load(appContext, picked.path, 1800) }
          source = bitmap
          saved = null
          x = .5f; y = .5f; zoom = 1f
          val detector = FaceDetection.getClient()
          try {
            val faces = detector.process(InputImage.fromBitmap(bitmap, 0)).await()
            val face = faces.singleOrNull()?.boundingBox
            if (face == null) message = "Adjust the crop manually. One face is needed for auto-centering."
            else {
              x = (face.exactCenterX() / bitmap.width).coerceIn(0f, 1f)
              y = ((face.exactCenterY() + face.height() * .15f) / bitmap.height).coerceIn(0f, 1f)
            }
          } finally { detector.close() }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Couldn’t load the portrait or detect a face. If a preview is shown, adjust it manually." }
        finally { busy = false }
      }
    }

    if (crop != null) {
      ChipRow(photoSizes.map { it to it.label }, preset, Modifier.padding(vertical = 12.dp)) { preset = it; saved = null }
      Image(crop.asImageBitmap(), "Photo crop preview", Modifier.fillMaxWidth().heightIn(max = 300.dp))
      val (w, h) = preset.pixels
      T("$w × $h px · sized for printing at 300 dpi", Type.small, c.sub)
      T("Zoom", Type.label)
      Slider(zoom, { zoom = it; saved = null }, valueRange = 1f..4f, enabled = !busy)
      T("Horizontal position", Type.label)
      Slider(x, { x = it; saved = null }, enabled = !busy)
      T("Vertical position", Type.label)
      Slider(y, { y = it; saved = null }, enabled = !busy)
      Btn("Save JPEG", Modifier.fillMaxWidth(), enabled = !busy) {
        if (!busy) scope.launch {
          busy = true
          message = ""
          val size = preset
          try {
            saved = withContext(Dispatchers.IO) {
              savePhoto(crop, size)
            }
          } catch (e: CancellationException) { throw e }
          catch (_: Exception) { message = "Couldn’t save the JPEG." }
          finally { busy = false }
        }
      }
    }
    if (message.isNotEmpty()) T(message, Type.small, c.sub, Modifier.padding(top = 8.dp))
    saved?.let { photo -> MenuRow(I.shareVariantOutline, "Share saved JPEG", photo.name) { share(photo.path, photo.name) } }
  }
}
