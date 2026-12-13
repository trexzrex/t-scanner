package com.tscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.w3c.dom.Element
import java.io.File
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(AndroidJUnit4::class)
class TableExportTest {
  @Test
  fun rasterGridExportsTextIntoItsOriginalCells() = runBlocking {
    withScan(grid = true) { file ->
      assertEquals(mapOf("A1" to "APPLE", "B1" to "BREAD", "A2" to "", "B2" to "0017"), cells(exportScannedTable(file.path)))
    }
  }

  @Test
  fun borderAroundTextIsNotATable() = runBlocking {
    withScan(grid = false) { file ->
      val error = runCatching { exportScannedTable(file.path) }.exceptionOrNull()
      assertTrue("Expected a user-facing grid error, got $error", error is UserError)
      assertTrue(error?.message.orEmpty().contains("grid", ignoreCase = true))
    }
  }

  @Test
  fun workbookWritesFormulaLikeAndXmlSensitiveTextLiterally() {
    val entries = parts(scannedTableXlsx(listOf(listOf("=1+1", " <&>\u0001😀 _x0041_ "))))
    assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml"), entries.keys)
    val sheet = parseSheet(entries)
    assertEquals(0, sheet.getElementsByTagName("f").length)
    assertEquals(mapOf("A1" to "=1+1", "B1" to " <&>😀 _x005F_x0041_ "), cells(sheet))
  }

  private suspend fun withScan(grid: Boolean, block: suspend (File) -> Unit) {
    val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    val file = File.createTempFile("table-export-", ".pdf", cache)
    val bitmap = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
    try {
      bitmap.eraseColor(Color.WHITE)
      val canvas = Canvas(bitmap)
      val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 5f; textSize = 52f }
      for (x in if (grid) listOf(96f, 440f, 900f) else listOf(96f, 900f)) canvas.drawLine(x, 120f, x, 540f, ink)
      for (y in if (grid) listOf(120f, 300f, 540f) else listOf(120f, 540f)) canvas.drawLine(96f, y, 900f, y, ink)
      canvas.drawText("APPLE", 138f, 225f, ink)
      canvas.drawText("BREAD", 530f, 225f, ink)
      canvas.drawText("0017", 530f, 425f, ink)
      val pdf = PdfDocument()
      try {
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(600, 400, 1).create())
        page.canvas.drawBitmap(bitmap, null, Rect(0, 0, 600, 400), null)
        pdf.finishPage(page)
        file.outputStream().use { pdf.writeTo(it) }
      } finally { pdf.close() }
      block(file)
    } finally {
      bitmap.recycle()
      file.delete()
    }
  }

  private fun parts(bytes: ByteArray): Map<String, ByteArray> = buildMap {
    ZipInputStream(bytes.inputStream()).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        put(entry.name, zip.readBytes())
      }
    }
  }

  private fun parseSheet(parts: Map<String, ByteArray>): Element =
    DocumentBuilderFactory.newInstance().newDocumentBuilder()
      .parse(parts.getValue("xl/worksheets/sheet1.xml").inputStream()).documentElement

  private fun cells(bytes: ByteArray) = cells(parseSheet(parts(bytes)))

  private fun cells(sheet: Element): Map<String, String> = buildMap {
    val cells = sheet.getElementsByTagName("c")
    for (i in 0 until cells.length) {
      val cell = cells.item(i) as Element
      assertEquals("inlineStr", cell.getAttribute("t"))
      put(cell.getAttribute("r"), cell.textContent)
    }
  }
}
