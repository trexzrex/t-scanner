package com.tscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.sqrt

/** Exports one fully ruled, upright table on PDF page 1, using offline Latin OCR. Returns .xlsx bytes.
 *  A missing or unsupported grid raises [UserError]. A detected grid with blank cells keeps those cells.
 */
suspend fun exportScannedTable(path: String): ByteArray = exportTableBitmap(renderTablePage(path))

/** The same export from a photo on disk instead of a PDF page (Scan to Excel on a camera shot or gallery pick). */
suspend fun exportTableImage(path: String): ByteArray {
  if (!DocVision.ready()) fail("Table detection is unavailable on this device.")
  val bitmap = DocVision.load(appContext, path, 2400)
  try { return exportTableBitmap(bitmap) } finally { bitmap.recycle() }
}

private suspend fun exportTableBitmap(bitmap: Bitmap): ByteArray = withContext(Dispatchers.IO) {
  val cells = try {
    ensureActive()
    val grid = findRuledGrid(bitmap) ?: fail("No supported ruled table grid was found. Use a straight photo or page with visible borders around every cell.")
    ensureActive()
    grid.eraseRules(bitmap)
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    try {
      // Cancellation must not recycle the bitmap while the native OCR task still references it.
      val recognized = withContext(NonCancellable) { recognizer.process(InputImage.fromBitmap(bitmap, 0)).await() }
      ensureActive()
      grid.readCells(recognized)
    } finally { recognizer.close() }
  } finally { bitmap.recycle() }
  scannedTableXlsx(cells)
}

/** A pre-cropped table bitmap's export, for the confirm-the-area flow (CamScanner's table zone check). */
internal suspend fun exportTableRegionBitmap(bitmap: Bitmap): ByteArray = exportTableBitmap(bitmap)

/** Page 1 of a PDF, cropped to the user-confirmed region (x, y, w, h fractions of the page), exported like a table photo. */
suspend fun exportTableRegion(path: String, region: List<Float>): ByteArray = withContext(Dispatchers.IO) {
  val page = renderTablePage(path)
  val x = (region[0] * page.width).toInt().coerceIn(0, page.width - 2)
  val y = (region[1] * page.height).toInt().coerceIn(0, page.height - 2)
  val w = (region[2] * page.width).toInt().coerceIn(2, page.width - x)
  val h = (region[3] * page.height).toInt().coerceIn(2, page.height - y)
  val cropped = try { Bitmap.createBitmap(page, x, y, w, h) } finally { page.recycle() }
  exportTableBitmap(cropped)
}

private fun renderTablePage(path: String): Bitmap {
  val descriptor = ParcelFileDescriptor.open(File(pathOf(path)), ParcelFileDescriptor.MODE_READ_ONLY)
  val renderer = try { PdfRenderer(descriptor) } catch (e: Exception) {
    runCatching { descriptor.close() }
    throw e
  }
  renderer.use { pdf ->
    if (pdf.pageCount == 0) fail("This PDF has no pages.")
    pdf.openPage(0).use { page ->
      val pixels = page.width.toDouble() * page.height
      val scale = minOf(3.0, 2400.0 / maxOf(page.width, page.height), sqrt(4_000_000.0 / pixels))
      val width = (page.width * scale).toInt().coerceAtLeast(1)
      val height = (page.height * scale).toInt().coerceAtLeast(1)
      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      try {
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
      } catch (e: Throwable) {
        bitmap.recycle()
        throw e
      }
    }
  }
}

private data class Rule(val first: Int, val last: Int) {
  val center get() = (first + last) / 2
}

private class RuledGrid(private val columns: List<Rule>, private val rows: List<Rule>) {
  fun eraseRules(bitmap: Bitmap) {
    val canvas = Canvas(bitmap)
    val white = Paint().apply { color = Color.WHITE }
    for (row in rows) {
      canvas.drawRect(columns.first().first.toFloat(), row.first - 1f, columns.last().last + 1f, row.last + 2f, white)
    }
    for (col in columns) {
      canvas.drawRect(col.first - 1f, rows.first().first.toFloat(), col.last + 2f, rows.last().last + 1f, white)
    }
  }

  fun readCells(text: Text): List<List<String>> {
    val cells = List(rows.size - 1) { List(columns.size - 1) { mutableListOf<CellLine>() } }
    val rowEdges = rows.map { it.center }
    val columnEdges = columns.map { it.center }
    for (block in text.textBlocks) for (line in block.lines) {
      // OCR can join words from neighboring cells into one line. Assign words before rejoining them.
      val fragments = mutableMapOf<Pair<Int, Int>, MutableList<OcrWord>>()
      for (word in line.elements) {
        val box = word.boundingBox ?: continue
        val row = cellIndex(rowEdges, box.centerY())
        val col = cellIndex(columnEdges, box.centerX())
        if (row >= 0 && col >= 0) {
          fragments.getOrPut(row to col) { mutableListOf() }.add(OcrWord(box.left, box.top, word.text))
        }
      }
      for ((cell, words) in fragments) {
        val sorted = words.sortedBy { it.left }
        cells[cell.first][cell.second].add(CellLine(sorted.first().left, words.minOf { it.top }, sorted.joinToString(" ") { it.text }))
      }
    }
    return cells.map { row -> row.map { lines -> lines.sortedWith(compareBy({ it.top }, { it.left })).joinToString("\n") { it.text } } }
  }
}

private data class OcrWord(val left: Int, val top: Int, val text: String)
private data class CellLine(val left: Int, val top: Int, val text: String)

private fun cellIndex(edges: List<Int>, center: Int): Int {
  if (center <= edges.first() || center >= edges.last()) return -1
  val hit = edges.binarySearch(center)
  return if (hit >= 0) -1 else -hit - 2
}

private fun findRuledGrid(bitmap: Bitmap): RuledGrid? {
  val width = bitmap.width
  val height = bitmap.height
  if (minOf(width, height) < 48) return null
  val mask = Mat()
  val gray = Mat()
  val opened = Mat()
  try {
    Utils.bitmapToMat(bitmap, mask)
    Imgproc.cvtColor(mask, gray, Imgproc.COLOR_RGBA2GRAY)
    mask.release() // Drop the 4-channel buffer before creating the binary mask.
    val window = (minOf(width, height) / 30).coerceIn(15, 63) or 1
    Imgproc.adaptiveThreshold(gray, mask, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV, window, 10.0)
    gray.release()

    // One scratch array and one output Mat are reused for both directions.
    val pixels = ByteArray(width * height)
    fun openRules(horizontal: Boolean) {
      val length = (if (horizontal) width else height) / 35
      val span = maxOf(15, length) or 1
      val size = if (horizontal) Size(span.toDouble(), 1.0) else Size(1.0, span.toDouble())
      val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, size)
      try { Imgproc.morphologyEx(mask, opened, Imgproc.MORPH_OPEN, kernel) }
      finally { kernel.release() }
      opened.get(0, 0, pixels)
    }

    openRules(horizontal = true)
    val rows = projectRules(pixels, width, height, horizontal = true)
    openRules(horizontal = false)
    val columns = projectRules(pixels, width, height, horizontal = false)
    if (rows.size !in 2..201 || columns.size !in 2..81 || (rows.size - 1) * (columns.size - 1) !in 2..4000) return null
    if (!completeRules(pixels, width, columns, rows, horizontal = false)) return null
    openRules(horizontal = true) // Restore the horizontal mask in the shared buffer.
    if (!completeRules(pixels, width, rows, columns, horizontal = true)) return null
    return RuledGrid(columns, rows)
  } finally {
    opened.release()
    gray.release()
    mask.release()
  }
}

private fun projectRules(pixels: ByteArray, width: Int, height: Int, horizontal: Boolean): List<Rule> {
  val counts = IntArray(if (horizontal) height else width)
  var offset = 0
  for (y in 0 until height) for (x in 0 until width) {
    if (pixels[offset++] != 0.toByte()) counts[if (horizontal) y else x]++
  }
  // 50% (not 65%): a photo of a ruled sheet has perspective, so far rules cover less of the frame.
  val minimum = maxOf(24, counts.max() * 50 / 100)
  val runs = mutableListOf<Rule>()
  var i = 0
  while (i < counts.size) {
    if (counts[i] < minimum) { i++; continue }
    val start = i++
    while (i < counts.size && counts[i] >= minimum) i++
    runs.add(Rule(start, i - 1))
  }
  // A thick or anti-aliased line often lands as two adjacent bands; one rule reads better in every step after.
  val rules = mutableListOf<Rule>()
  for (r in runs) {
    val last = rules.lastOrNull()
    if (last != null && r.first - last.last <= 8) rules[rules.size - 1] = Rule(last.first, r.last) else rules.add(r)
  }
  return rules
}

private fun completeRules(pixels: ByteArray, width: Int, rules: List<Rule>, across: List<Rule>, horizontal: Boolean): Boolean {
  // Test the side of each cell, not just the full rule: a merged cell can leave a long line with one missing segment.
  for (rule in rules) for (i in 0 until across.lastIndex) {
    val start = across[i].center
    val end = across[i + 1].center
    val span = end - start
    if (span < 8 || across[i + 1].first - across[i].last < 5) return false
    var covered = 0
    for (along in start until end) {
      for (cross in rule.first..rule.last) {
        val offset = if (horizontal) cross * width + along else along * width + cross
        if (pixels[offset] != 0.toByte()) { covered++; break }
      }
    }
    // 62% (not 80%): perspective foreshortening eats the far cells' rule coverage.
    if (covered * 100 < span * 62) return false
  }
  return true
}

private const val sheetNs = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val packageRels = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val officeRels = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

internal fun scannedTableXlsx(rows: List<List<String>>): ByteArray {
  val bytes = ByteArrayOutputStream()
  ZipOutputStream(bytes).use { zip ->
    fun write(xml: String) = zip.write(xml.toByteArray(Charsets.UTF_8))
    fun part(name: String, body: () -> Unit) {
      zip.putNextEntry(ZipEntry(name))
      write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
      body()
      zip.closeEntry()
    }
    part("[Content_Types].xml") {
      write("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
        <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
        </Types>""".trimIndent())
    }
    part("_rels/.rels") {
      write("""<Relationships xmlns="$packageRels"><Relationship Id="rId1" Type="$officeRels/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
    }
    part("xl/workbook.xml") {
      write("""<workbook xmlns="$sheetNs" xmlns:r="$officeRels"><sheets><sheet name="Table" sheetId="1" r:id="rId1"/></sheets></workbook>""")
    }
    part("xl/_rels/workbook.xml.rels") {
      write("""<Relationships xmlns="$packageRels"><Relationship Id="rId1" Type="$officeRels/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
    }
    part("xl/worksheets/sheet1.xml") {
      write("""<worksheet xmlns="$sheetNs"><sheetData>""")
      rows.forEachIndexed { index, row ->
        val number = index + 1
        write("""<row r="$number">""")
        row.forEachIndexed { column, text ->
          // Inline strings keep formulas, numeric-looking values and leading zeroes literal.
          write("""<c r="${excelColumn(column)}$number" t="inlineStr"><is><t xml:space="preserve">${xlsxText(text)}</t></is></c>""")
        }
        write("</row>")
      }
      write("</sheetData></worksheet>")
    }
  }
  return bytes.toByteArray()
}

private fun excelColumn(index: Int): String = buildString {
  var column = index + 1
  while (column > 0) {
    column--
    append('A' + column % 26)
    column /= 26
  }
}.reversed()

private val xlsxEscape = Regex("_(?=[xX][0-9a-fA-F]{4}_)")

private fun xlsxText(text: String): String {
  val clean = buildString {
    var i = 0
    val end = minOf(text.length, 32_767)
    while (i < end) {
      val ch = text[i++]
      when {
        ch.isHighSurrogate() && i < end && text[i].isLowSurrogate() -> { append(ch); append(text[i++]) }
        ch == '\t' || ch == '\n' || ch == '\r' || ch in '\u0020'..'\uD7FF' || ch in '\uE000'..'\uFFFD' -> append(ch)
      }
    }
  }
  // Excel decodes _xHHHH_ sequences even inside strings. Protect their leading underscores.
  return xlsxEscape.replace(clean, "_x005F_")
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\r", "&#13;")
}
