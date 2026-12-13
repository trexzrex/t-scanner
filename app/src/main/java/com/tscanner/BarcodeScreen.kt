package com.tscanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun decodeBarcode(width: Int, height: Int, pixels: IntArray): Result? {
  fun read(source: RGBLuminanceSource): Result? = try {
    MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true))
  } catch (_: ReaderException) {
    null
  }
  read(RGBLuminanceSource(width, height, pixels))?.let { return it }
  // RGBLuminanceSource cannot rotate itself. Linear codes may run vertically in an imported photo.
  val turned = IntArray(pixels.size)
  for (y in 0 until height) for (x in 0 until width) turned[x * height + height - 1 - y] = pixels[y * width + x]
  return read(RGBLuminanceSource(height, width, turned))
}

internal fun copyToolText(context: Context, label: String, text: String) {
  context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
  if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

@Composable
fun BarcodeScreen() {
  val nav = LocalNav.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  var result by remember { mutableStateOf<Result?>(null) }
  var message by remember { mutableStateOf("") }
  Screen(bottom = 32.dp) {
    BackBar("Tools") { nav.back() }
    LargeTitle("QR & Barcode", "Read a code from a photo or point the live document scanner at it.")
    Btn("Open scanner", Modifier.fillMaxWidth(), kind = BtnKind.Secondary, enabled = !busy) { nav.scan() }
    Btn("Choose image", Modifier.fillMaxWidth().padding(top = 8.dp), busy = busy, enabled = !busy) {
      scope.launch {
        busy = true
        try {
          val picked = pickImages(false).firstOrNull() ?: return@launch
          result = null
          message = ""
          result = withContext(Dispatchers.IO) {
            val image = DocVision.load(context, picked.path, 1600)
            try {
              val pixels = IntArray(image.width * image.height)
              image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
              decodeBarcode(image.width, image.height, pixels)
            } finally {
              image.recycle()
            }
          }
          if (result == null) message = "No readable code found. Try a sharper image with the full code visible."
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          message = "Could not read this image."
        } catch (_: OutOfMemoryError) {
          message = "Image too large. Try a smaller copy."
        } finally {
          busy = false
        }
      }
    }
    if (message.isNotEmpty()) T(message, Type.body, c.sub, Modifier.padding(top = 14.dp))
    result?.let { code ->
      T(code.barcodeFormat.name.replace('_', ' '), Type.label, c.sub, Modifier.padding(top = 18.dp))
      SelectionContainer { T(code.text, Type.body, c.ink, Modifier.padding(vertical = 8.dp)) }
      Btn("Copy result", Modifier.fillMaxWidth(), kind = BtnKind.Secondary) {
        copyToolText(context, "Barcode", code.text)
      }
    }
  }
}
