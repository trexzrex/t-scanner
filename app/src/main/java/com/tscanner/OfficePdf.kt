package com.tscanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

// Device half of the Office work: renders Office files into PDFs with PDFBox, and turns PDF pages and photos into
// PPTX slides, long images and OCR text. All of it blocks; callers run it off the main thread.
// Limits (stated in the tool descriptions): DOCX paragraphs and page breaks only — tables flatten to text lines and
// pictures are dropped; XLSX rows keep their values but lose merged cells and formatting; PPTX keeps text boxes and
// pictures in place but not shapes, charts or theme styling.

private const val A4_W = 595f
private const val A4_H = 842f
private const val MARGIN = 40f

/** Every file in a zip, by name; nested paths keep their slashes. */
internal fun unzipBytes(zip: ByteArray): Map<String, ByteArray> {
  val out = HashMap<String, ByteArray>()
  ZipInputStream(ByteArrayInputStream(zip)).use { s ->
    while (true) {
      val e = s.nextEntry ?: break
      if (!e.isDirectory) out[e.name] = s.readBytes()
      s.closeEntry()
    }
  }
  return out
}

private fun textPart(parts: Map<String, ByteArray>, name: String): String =
  parts[name]?.toString(Charsets.UTF_8) ?: ""

/** A .docx, .xlsx or .pptx as a PDF. Anything else is a [UserError] naming what this build supports. */
fun officeToPdf(bytes: ByteArray, name: String): ByteArray {
  val ext = name.substringAfterLast('.', "").lowercase()
  return when (ext) {
    "docx" -> docxToPdf(bytes)
    "xlsx" -> xlsxToPdf(bytes)
    "pptx" -> pptxToPdf(bytes)
    "md", "markdown" -> markdownToPdf(bytes.toString(Charsets.UTF_8))
    else -> fail("This build converts .docx, .xlsx, .pptx and .md files. Older .doc, .xls and .ppt files need Office first.")
  }
}

// ── Shared text layout ──────────────────────────────────────────────────────

private val HELV = PDType1Font.HELVETICA

/** Splits text into lines that fit `width` points in `font`/`size`, on spaces, like a word processor would. */
internal fun wrapLines(text: String, size: Float, width: Float): List<String> {
  val lines = mutableListOf<String>()
  for (raw in text.split('\n')) {
    val words = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) { lines.add(""); continue }
    var line = ""
    for (w in words) {
      val next = if (line.isEmpty()) w else "$line $w"
      val fits = try { HELV.getStringWidth(next) / 1000f * size <= width } catch (_: Exception) { false }
      if (fits || line.isEmpty()) line = next
      else { lines.add(line); line = w }
    }
    if (line.isNotEmpty()) lines.add(line)
  }
  return lines
}

private class PdfWriter(private val pageW: Float = A4_W, private val pageH: Float = A4_H) {
  val doc = PDDocument()
  private var cs: PDPageContentStream? = null
  private var y = 0f
  private var count = 0

  fun beginPage() {
    val page = PDPage(PDRectangle(pageW, pageH))
    doc.addPage(page)
    cs?.close()
    cs = PDPageContentStream(doc, page)
    y = pageH - MARGIN
    count++
  }

  /** Draws one wrapped line; starts a page when this one is full. Returns false if nothing fit. */
  fun line(text: String, size: Float, onNewPage: () -> Unit = {}): Boolean {
    if (cs == null) { beginPage(); onNewPage() }
    if (text.isNotEmpty()) draw(text, size, MARGIN, false)
    y -= size * 1.45f
    if (y < MARGIN) { beginPage(); onNewPage(); return false }
    return true
  }

  /** Makes sure a page is open without spending a line, for callers that position text themselves. */
  fun beginIfFull() { if (cs == null) beginPage() }

  /** Draws at an explicit x without advancing y (the caller does that). */
  fun draw(text: String, size: Float, x: Float, bold: Boolean) {
    if (cs == null) beginPage()
    cs!!.beginText()
    cs!!.setFont(if (bold) PDType1Font.HELVETICA_BOLD else HELV, size)
    cs!!.newLineAtOffset(x, y - size)
    cs!!.showText(winAnsi(text))
    cs!!.endText()
  }

  /** Lowers the drawing position; opens a fresh page when this one fills up. */
  fun advance(d: Float) {
    y -= d
    if (y < MARGIN) beginPage()
  }

  fun finish(): ByteArray {
    cs?.close()
    val out = ByteArrayOutputStream()
    doc.save(out)
    doc.close()
    return out.toByteArray()
  }
}

// ── DOCX → PDF ──────────────────────────────────────────────────────────────

private fun docxToPdf(bytes: ByteArray): ByteArray {
  val parts = unzipBytes(bytes)
  val paras = docxParagraphs(textPart(parts, "word/document.xml"))
  if (paras.all { it.text.isEmpty() && !it.pageBreak }) fail("No text found in this document.")
  val w = PdfWriter()
  val size = 11f
  for (p in paras) {
    if (p.pageBreak && w.doc.numberOfPages > 0) w.line("", 1f) // an empty line opens the new page
    for (line in wrapLines(p.text, size, A4_W - 2 * MARGIN)) w.line(line, size)
  }
  return w.finish()
}

// ── XLSX → PDF ──────────────────────────────────────────────────────────────

/** A workbook's sheets by name, as read from the file (shared strings resolved). */
internal fun xlsxSheets(bytes: ByteArray): List<Pair<String, List<List<String>>>> {
  val parts = unzipBytes(bytes)
  val shared = textPart(parts, "xl/sharedStrings.xml").takeIf { it.isNotEmpty() }?.let(::xlsxSharedStrings) ?: emptyList()
  val rels = textPart(parts, "xl/_rels/workbook.xml.rels")
  return Regex("<sheet\\s[^>]*>").findAll(textPart(parts, "xl/workbook.xml")).mapNotNull { m ->
    val name = Regex("name=\"([^\"]*)\"").find(m.value)?.groupValues?.get(1) ?: return@mapNotNull null
    val rid = Regex("r:id=\"([^\"]+)\"").find(m.value)?.groupValues?.get(1) ?: return@mapNotNull null
    val target = relsTarget(rels, rid) ?: return@mapNotNull null
    val path = "xl/" + target.removePrefix("/")
    val data = parts[path] ?: return@mapNotNull null
    name.ifEmpty { "Sheet" } to xlsxSheetRows(data.toString(Charsets.UTF_8), shared)
  }.toList().ifEmpty { fail("No readable sheets in this workbook.") }
}

private fun xlsxToPdf(bytes: ByteArray): ByteArray {
  val sheets = xlsxSheets(bytes)
  val w = PdfWriter()
  val size = 10f
  for ((name, rows) in sheets) {
    val used = rows.filter { it.isNotEmpty() }
    if (used.isEmpty()) continue
    val cols = used.maxOf { it.size }.coerceAtMost(16)
    val widths: List<Int> = (0 until cols).map { c -> used.maxOf { r -> r.getOrNull(c)?.length ?: 0 }.coerceAtMost(24) }
    w.line(name, 13f)
    for (row in used) {
      val text = (0 until cols).joinToString("  ") { c ->
        val cell = row.getOrNull(c).orEmpty().replace("\n", " ")
        val cut = cell.take(widths[c])
        cut + " ".repeat(widths[c] - cut.length)
      }.trimEnd()
      w.line(text, size)
    }
    w.line("", size) // a blank line between sheets
  }
  return w.finish()
}

// ── PPTX → PDF ──────────────────────────────────────────────────────────────

private fun pptxToPdf(bytes: ByteArray): ByteArray {
  val parts = unzipBytes(bytes)
  val pres = textPart(parts, "ppt/presentation.xml")
  val (slideW, slideH) = pptxSlideSize(pres)
  val slideRels = Regex("r:id=\"rId(\\d+)\"").findAll(
    Regex("<p:sldIdLst>(.*?)</p:sldIdLst>", RegexOption.DOT_MATCHES_ALL).find(pres)?.groupValues?.get(1) ?: ""
  ).mapNotNull { m ->
    val rid = "rId${m.groupValues[1]}"
    relsTarget(textPart(parts, "ppt/_rels/presentation.xml.rels"), rid) ?: return@mapNotNull null
    "ppt/" + relsTarget(textPart(parts, "ppt/_rels/presentation.xml.rels"), rid)!!.removePrefix("/")
  }.toList()
  if (slideRels.isEmpty()) fail("No slides found in this presentation.")
  val doc = PDDocument()
  try {
    for (path in slideRels) {
      val page = PDPage(PDRectangle(slideW, slideH))
      doc.addPage(page)
      val slideName = path.substringAfterLast('/')
      val slideXml = textPart(parts, "ppt/slides/$slideName")
      val relsXml = textPart(parts, "ppt/slides/_rels/$slideName.rels")
      PDPageContentStream(doc, page).use { cs ->
        for (s in pptxSlideShapes(slideXml)) {
          if (s.imageRel != null) {
            val target = relsTarget(relsXml, s.imageRel) ?: continue
            val media = parts["ppt/" + target.removePrefix("/").removePrefix("../")] // "../media/x" from slides/
              ?: parts["ppt/" + target.removePrefix("/")]
              ?: continue
            val img = imageXObject(doc, media) ?: continue
            cs.drawImage(img, s.x, slideH - s.y - s.h, s.w, s.h) // PowerPoint's y grows down; the PDF's grows up
          } else if (s.text != null) {
            val size = (if (s.h > 0) (s.h / maxOf(1, s.text.count { it == '\n' } + 1)) * 0.8f else 14f).coerceIn(8f, 32f)
            var y = slideH - s.y - size
            for (line in wrapLines(s.text, size, s.w.coerceAtLeast(60f))) {
              if (y < 0f) break
              cs.beginText()
              cs.setFont(HELV, size)
              cs.newLineAtOffset(s.x, y)
              cs.showText(winAnsi(line))
              cs.endText()
              y -= size * 1.35f
            }
          }
        }
      }
    }
    val out = ByteArrayOutputStream()
    doc.save(out)
    return out.toByteArray()
  } finally {
    doc.close()
  }
}

private fun imageXObject(doc: PDDocument, bytes: ByteArray) = when {
  bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> runCatching { JPEGFactory.createFromByteArray(doc, bytes) }.getOrNull()
  else -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()?.let { bmp ->
    try { LosslessFactory.createFromImage(doc, bmp) } finally { bmp.recycle() }
  }
}

// ── PDF → PPTX / long image ─────────────────────────────────────────────────

private fun renderPages(pdfFile: File, maxWidth: Int, sink: (index: Int, widthPt: Float, heightPt: Float, jpeg: ByteArray) -> Unit) {
  PdfRenderer(ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
    for (i in 0 until r.pageCount) r.openPage(i).use { p ->
      val width = minOf(p.width * 2, maxWidth).coerceAtLeast(1)
      val height = (p.height * width.toFloat() / p.width).toInt().coerceAtLeast(1)
      val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      try {
        bmp.eraseColor(Color.WHITE)
        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
        sink(i, p.width.toFloat(), p.height.toFloat(), out.toByteArray())
      } finally {
        bmp.recycle()
      }
    }
  }
}

/** Every PDF page as one full-slide picture. Slides keep their page's shape, letterboxed into the first page's shape. */
fun pdfToPptx(bytes: ByteArray): ByteArray {
  val tmp = File(appContext.cacheDir, "ppt-src-${System.currentTimeMillis()}.pdf")
  try {
    tmp.writeBytes(bytes)
    val slides = mutableListOf<PptxSlide>()
    renderPages(tmp, 1600) { _, w, h, jpeg -> slides.add(PptxSlide(w, h, jpeg)) }
    return slidesToPptx(slides)
  } finally {
    tmp.delete()
  }
}

/** All pages stitched into one tall JPEG, top to bottom, at a shared width. */
fun pdfToLongImage(bytes: ByteArray, gap: Int = 12): ByteArray {
  val tmp = File(appContext.cacheDir, "long-src-${System.currentTimeMillis()}.pdf")
  try {
    tmp.writeBytes(bytes)
    val jpegs = mutableListOf<ByteArray>()
    renderPages(tmp, 1600) { _, _, _, jpeg -> jpegs.add(jpeg) }
    if (jpegs.isEmpty()) fail("This PDF has no pages.")
    val decoded = jpegs.map { j -> BitmapFactory.decodeByteArray(j, 0, j.size) }
    try {
      val widths = decoded.map { it.width }
      val heights = decoded.map { it.height }
      val plan = longImageLayout(widths.zip(heights), cap = 1600)
      val total = plan.sumOf { it.second } + gap * (decoded.size - 1)
      val canvas = Bitmap.createBitmap(plan[0].first, total.coerceAtMost(20_000), Bitmap.Config.ARGB_8888)
      canvas.eraseColor(Color.WHITE)
      val c = Canvas(canvas)
      var y = 0
      decoded.forEachIndexed { i, bmp ->
        val (tw, th) = plan[i]
        val scaled = if (bmp.width == tw && bmp.height == th) bmp
        else Bitmap.createScaledBitmap(bmp, tw, th, true)
        c.drawBitmap(scaled, 0f, y.toFloat(), null)
        if (scaled !== bmp) scaled.recycle()
        y += th + gap
      }
      try {
        val out = ByteArrayOutputStream()
        canvas.compress(Bitmap.CompressFormat.JPEG, 88, out)
        return out.toByteArray()
      } finally {
        canvas.recycle()
      }
    } finally {
      decoded.forEach { it.recycle() }
    }
  } finally {
    tmp.delete()
  }
}

// ── Markdown → PDF ──────────────────────────────────────────────────────────

/** A markdown file as an A4 PDF: headings, lists, quoted lines and code, wrapped and paginated. */
fun markdownToPdf(md: String): ByteArray {
  val blocks = mdBlocks(md)
  val w = PdfWriter()
  for (b in blocks) {
    val bodyWidth = A4_W - 2 * MARGIN - if (b.text.startsWith("    ")) 12f else 0f
    val lines = wrapLines(b.text, b.size, bodyWidth)
    if (b.bold) w.line("", b.size * 0.5f) // a little air above headings
    for (line in lines) {
      val indent = if (b.text.startsWith("    ")) 12f else 0f
      if (line.isNotEmpty()) {
        w.beginIfFull()
        w.draw(line, b.size, MARGIN + indent, b.bold)
        w.advance(b.size * 1.45f)
      } else {
        w.line("", b.size * 0.8f)
      }
    }
    if (b.bold) w.line("", b.size * 0.3f)
  }
  return w.finish()
}

// ── Photos → text / Word / PPT ──────────────────────────────────────────────

private const val MAX_IMAGES = 40

internal data class OcrReading(val text: String, val confidence: Float) {
  val count = realChars(text)
  fun bestWith(retry: OcrReading): OcrReading = when {
    retry.count == 0 -> this
    count == 0 -> retry
    retry.count < count * .90 -> this
    retry.confidence > confidence + .025f -> retry
    retry.count > count * 1.12 && retry.confidence >= confidence - .015f -> retry
    else -> this
  }
}

private suspend fun com.google.mlkit.vision.text.TextRecognizer.readPrint(source: Bitmap): String = withContext(Dispatchers.Default) {
  suspend fun read(image: Bitmap) = withContext(NonCancellable) {
    val result = process(InputImage.fromBitmap(image, 0)).await()
    val lines = result.textBlocks.flatMap { it.lines }
    val weight = lines.sumOf { it.text.length }.coerceAtLeast(1)
    OcrReading(result.text, lines.sumOf { it.confidence.toDouble() * it.text.length }.toFloat() / weight)
  }
  val original = read(source)
  ensureActive()
  if (original.count >= 40 && original.confidence >= .93f) return@withContext original.text
  val pixels = source.width.toLong() * source.height
  val runtime = Runtime.getRuntime()
  if (pixels > 6_500_000 || runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory() < pixels * 12) return@withContext original.text
  try {
    val enhanced = DocVision.ocrContrast(source)
    try { original.bestWith(read(enhanced)).text } finally { enhanced.recycle() }
  } catch (e: kotlinx.coroutines.CancellationException) {
    throw e
  } catch (_: Exception) {
    original.text
  }
}

/** Reads every photo with on-device OCR and joins the pages with blank lines. */
suspend fun imagesToText(paths: List<String>): String = withContext(Dispatchers.IO) {
  if (paths.size > MAX_IMAGES) fail("Choose at most $MAX_IMAGES photos.")
  val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  try {
    paths.mapIndexed { i, path ->
      ensureActive()
      val bmp = DocVision.load(appContext, pathOf(path), 1800)
      try {
        recognizer.readPrint(bmp)
      } finally {
        bmp.recycle()
      }
    }.filter { it.isNotBlank() }.joinToString("\n\n")
  } finally {
    recognizer.close()
  }
}

/** Photos' text as paragraphs in a text-only .docx. */
suspend fun imagesToDocx(paths: List<String>): ByteArray {
  val text = imagesToText(paths)
  if (text.isBlank()) fail("No text could be read. Handwritten or blurry photos may not be readable.")
  return textToDocx(text.split("\n\n").flatMap { it.split('\n') }.map { it.trim() }.filter { it.isNotEmpty() })
}

/** Photos as pictures, one per slide, at up to 1600 px on the long side. */
fun imagesToPptx(paths: List<String>): ByteArray {
  if (paths.isEmpty()) fail("Choose at least one photo.")
  if (paths.size > MAX_IMAGES) fail("Choose at most $MAX_IMAGES photos.")
  val slides = paths.map { path ->
    val bytes = recompressJpeg(File(pathOf(path)).readBytes(), 88, 1600) ?: fail("A photo could not be read: ${File(path).name}")
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    PptxSlide(bounds.outWidth.toFloat(), bounds.outHeight.toFloat(), bytes)
  }
  return slidesToPptx(slides)
}

// ── Scan exports (Review → Export) ──────────────────────────────────────────

/** Every page's text: real text where the page has it, on-device OCR where it doesn't. */
suspend fun pdfText(path: String, checkCancelled: () -> Unit = {}): String = withContext(Dispatchers.IO) {
  val doc = PDDocument.load(File(pathOf(path)))
  val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  try {
    val stripper = PDFTextStripper().apply { sortByPosition = true }
    val pages = minOf(doc.numberOfPages, 60)
    (0 until pages).map { i ->
      ensureActive()
      checkCancelled()
      stripper.startPage = i + 1
      stripper.endPage = i + 1
      val text = stripper.getText(doc).trim()
      if (realChars(text) >= 50 || (realChars(text) > 0 && !hasScanImage(doc.getPage(i).resources))) text
      else {
        val bmp = PdfRenderer(ParcelFileDescriptor.open(File(pathOf(path)), ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
          renderer.openPage(i).use { page ->
            val scale = minOf(2100f / page.width, 3000f / page.height)
            Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
              it.eraseColor(Color.WHITE)
              page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
          }
        }
        try { recognizer.readPrint(bmp).ifBlank { text } } finally { bmp.recycle() }
      }
    }.filter { it.isNotBlank() }.joinToString("\n\n")
  } finally {
    recognizer.close()
    doc.close()
  }
}

/** Review → Export: converts the scan's saved PDF and moves the result into Files. */
suspend fun exportScan(pdf: PdfRef, kind: String): Saved {
  val base = pdf.name.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
  val tmp = when (kind) {
    "text" -> {
      val text = pdfText(pdf.path)
      if (text.isBlank()) fail("No text could be read on these pages.")
      File.createTempFile("export-", ".txt", appContext.cacheDir).apply { writeText(text) }
    }
    "word" -> pdfToDocx(pdf.path)
    "long" -> File.createTempFile("export-", ".jpg", appContext.cacheDir).apply { writeBytes(pdfToLongImage(File(pdf.path).readBytes())) }
    "jpeg" -> pdfToJpeg(pdf.path)
    "ppt" -> File.createTempFile("export-", ".pptx", appContext.cacheDir).apply { writeBytes(pdfToPptx(File(pdf.path).readBytes())) }
    "excel" -> return saveBytes(base, "xlsx", exportScannedTable(pdf.path))
    else -> fail("Unknown export.")
  }
  try {
    return synchronized(FileRecovery) { adoptTemp(tmp, base, tmp.extension) }
  } finally {
    tmp.delete()
  }
}
