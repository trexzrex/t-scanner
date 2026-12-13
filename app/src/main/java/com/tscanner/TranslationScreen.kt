package com.tscanner

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

private const val TEXT_LIMIT = 20_000

private suspend fun extractTranslationText(path: String, pdf: Boolean): String = withContext(Dispatchers.IO) {
  val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  suspend fun read(bitmap: Bitmap): String = try {
    withContext(NonCancellable) { recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text }
  } finally {
    bitmap.recycle()
  }
  try {
    if (!pdf) return@withContext read(DocVision.load(appContext, path, 1500))
    val file = File(pathOf(path))
    PDDocument.load(file).use { doc ->
      if (doc.numberOfPages > 10) fail("Choose a PDF with up to 10 pages. Split larger files first.")
      val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
      val pdfRenderer = try { PdfRenderer(fd) } catch (e: Exception) {
        runCatching { fd.close() }
        throw e
      }
      pdfRenderer.use { renderer ->
        val stripper = PDFTextStripper().apply { sortByPosition = true }
        (0 until minOf(renderer.pageCount, doc.numberOfPages)).map { i ->
          ensureActive()
          stripper.startPage = i + 1
          stripper.endPage = i + 1
          val text = stripper.getText(doc).trim()
          val count = realChars(text)
          if (count > 0 && (count >= 300 || !hasScanImage(doc.getPage(i).resources))) text else renderer.openPage(i).use { page ->
            val scale = minOf(3f, 2200f / maxOf(page.width, page.height))
            val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            try {
              bitmap.eraseColor(Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            } catch (e: Throwable) {
              bitmap.recycle()
              throw e
            }
            read(bitmap).ifBlank { if (count > 0) text else "" }
          }
        }.filter { it.isNotBlank() }.joinToString("\n\n")
      }
    }
  } finally {
    recognizer.close()
  }
}

@Composable
fun TranslationScreen() {
  val nav = LocalNav.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var original by rememberSaveable { mutableStateOf("") }
  var translated by rememberSaveable { mutableStateOf("") }
  var message by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }

  fun importText(pdf: Boolean) {
    scope.launch {
      if (busy) return@launch
      busy = true
      try {
        val file = (if (pdf) pickPdfs(false) else pickImages(false)).firstOrNull() ?: return@launch
        val text = extractTranslationText(file.path, pdf)
        message = when {
          text.isBlank() -> "No readable text found. Existing text was kept."
          text.length > TEXT_LIMIT -> "Text exceeds $TEXT_LIMIT characters. Choose fewer pages. Existing text was kept."
          else -> {
            original = text
            translated = ""
            ""
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: UserError) {
        message = e.message.orEmpty()
      } catch (_: Exception) {
        message = "Could not read text. For a locked PDF, unlock it first."
      } catch (_: OutOfMemoryError) {
        message = "File too large. Try a smaller copy."
      } finally {
        busy = false
      }
    }
  }

  Screen(bottom = 32.dp) {
    BackBar("Tools") { nav.back() }
    LargeTitle("Translate Text", "Read text on this phone. Opening a translation app shares the original text with that app. Paste its result here to compare.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Btn("Read PDF", Modifier.weight(1f), kind = BtnKind.Secondary, enabled = !busy) { importText(true) }
      Btn("Read photo", Modifier.weight(1f), kind = BtnKind.Secondary, enabled = !busy) { importText(false) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TranslationPanel("Original", original, { original = it }, !busy, Modifier.weight(1f))
      TranslationPanel("Translation", translated, { translated = it }, !busy, Modifier.weight(1f))
    }
    Btn("Open translation app", Modifier.fillMaxWidth().padding(top = 12.dp), busy = busy, enabled = original.isNotBlank() && !busy) {
      val intent = Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT, original)
      try {
        context.startActivity(intent)
        message = "Copy the result from the translation app, then paste it in Translation. Its offline support depends on that app."
      } catch (_: ActivityNotFoundException) {
        message = "No compatible translation app. Copy the original to use in another app, then paste the result here."
      } catch (_: SecurityException) {
        message = "Could not open the translation app. You can copy the original instead."
      }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Btn("Copy original", Modifier.weight(1f), kind = BtnKind.Secondary, enabled = original.isNotBlank() && !busy) {
        copyToolText(context, "Original text", original)
      }
      Btn("Copy result", Modifier.weight(1f), kind = BtnKind.Secondary, enabled = translated.isNotBlank() && !busy) {
        copyToolText(context, "Translation", translated)
      }
    }
    if (message.isNotEmpty()) T(message, Type.body, c.sub, Modifier.padding(top = 12.dp))
  }
}

@Composable
private fun TranslationPanel(label: String, text: String, onChange: (String) -> Unit, enabled: Boolean, modifier: Modifier) {
  val shape = RoundedCornerShape(Radius.control)
  Column(modifier.background(c.surface, shape).border(1.dp, c.line, shape).padding(12.dp)) {
    T(label, Type.label, c.sub, Modifier.padding(bottom = 8.dp))
    BasicTextField(
      value = text,
      onValueChange = { if (it.length <= TEXT_LIMIT) onChange(it) },
      enabled = enabled,
      textStyle = Type.body.copy(color = c.ink),
      cursorBrush = SolidColor(c.accent),
      modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp).semantics { contentDescription = label },
      minLines = 5,
      maxLines = 12,
    )
  }
}
