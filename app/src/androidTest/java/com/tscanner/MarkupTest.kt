package com.tscanner

import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

// Viewer markup must survive a reopen even when the renderer skips annotations.
@RunWith(AndroidJUnit4::class)
class MarkupTest {
  @Before
  fun setUp() {
    appContext = InstrumentationRegistry.getInstrumentation().targetContext
    PDFBoxResourceLoader.init(appContext)
  }

  @Test
  fun marksAppearInPageContentAfterReopening() {
    val src = File(appContext.cacheDir, "markup-src.pdf")
    val out = File(appContext.cacheDir, "markup-out.pdf")
    val box = PDRectangle(30f, 50f, 320f, 240f)
    try {
      PDDocument().use { doc ->
        doc.addPage(PDPage(PDRectangle.A4).apply { cropBox = box; rotation = 90 })
        doc.save(src)
      }
      writeMarks(
        src, null,
        listOf(
          TextMark(MarkKind.Highlight, 0, listOf(RectF(100f, 100f, 180f, 120f)), HIGHLIGHT),
          TextMark(MarkKind.Underline, 0, listOf(RectF(100f, 140f, 180f, 160f)), INKS[1]),
          TextMark(MarkKind.Strike, 0, listOf(RectF(100f, 180f, 180f, 200f)), INKS[1]),
          InkMark(0, listOf(PointF(20f, 40f), PointF(80f, 40f)), INKS[2]),
        ),
        out,
      )
      PDDocument.load(out).use { doc ->
        val parser = PDFStreamParser(doc.getPage(0)).apply { parse() }
        val operators = parser.tokens.filterIsInstance<Operator>().map { it.name }
        assertTrue("Marks must be drawn in the page itself", "f" in operators)
        assertEquals(3, operators.count { it == "S" })
      }
      PdfRenderer(ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
        renderer.openPage(0).use { page ->
          val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
          try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            assertTrue(Color.blue(bitmap.getPixel(50, 40)) > Color.red(bitmap.getPixel(50, 40)))
            assertTrue(Color.red(bitmap.getPixel(140, 110)) > Color.blue(bitmap.getPixel(140, 110)))
            assertTrue(Color.red(bitmap.getPixel(140, 160)) > Color.blue(bitmap.getPixel(140, 160)))
            assertTrue(Color.red(bitmap.getPixel(140, 190)) > Color.blue(bitmap.getPixel(140, 190)))
            assertEquals(Color.WHITE, bitmap.getPixel(5, 5))
          } finally { bitmap.recycle() }
        }
      }
    } finally { src.delete(); out.delete() }
  }

  @Test
  fun removeFirstSavedMarkKeepsOtherMarksAndOriginalPageContent() {
    val src = File.createTempFile("markup-original-", ".pdf", appContext.cacheDir)
    val saved = File.createTempFile("markup-saved-", ".pdf", appContext.cacheDir)
    val edited = File.createTempFile("markup-edited-", ".pdf", appContext.cacheDir)
    val later = File.createTempFile("markup-later-", ".pdf", appContext.cacheDir)
    val cleared = File.createTempFile("markup-cleared-", ".pdf", appContext.cacheDir)
    try {
      PDDocument().use { doc ->
        val page = PDPage(PDRectangle(200f, 200f))
        doc.addPage(page)
        doc.addPage(PDPage(PDRectangle(200f, 200f)))
        PDPageContentStream(doc, page).use { stream ->
          stream.beginText(); stream.setFont(PDType1Font.HELVETICA, 12f)
          stream.newLineAtOffset(10f, 180f); stream.showText("Original text"); stream.endText()
          stream.setNonStrokingColor(0f, 1f, 0f)
          stream.addRect(10f, 30f, 30f, 20f); stream.fill() // untagged artwork, like legacy flattened marks
          stream.transform(Matrix.getTranslateInstance(100f, 100f)) // don't leave a fresh graphics state
        }
        page.annotations.add(PDAnnotationText().apply {
          rectangle = PDRectangle(150f, 10f, 20f, 20f)
          contents = "Existing comment"
        })
        doc.save(src)
      }
      assertTrue(readSavedMarks(src, null).isEmpty())
      writeMarks(src, null, listOf(
        InkMark(0, listOf(PointF(20f, 80f), PointF(80f, 80f)), INKS[1]),
        InkMark(0, listOf(PointF(20f, 110f), PointF(80f, 110f)), INKS[2]),
        TextMark(MarkKind.Highlight, 1, listOf(RectF(40f, 50f, 80f, 60f)), HIGHLIGHT),
      ), saved)
      val ids = readSavedMarks(saved, null).map { it.key }
      assertEquals(listOf(0, 0, 1), ids.map { it.page })
      assertEquals(3, ids.distinct().size)
      assertTrue(Color.red(pixel(saved, 50, 80)) > Color.blue(pixel(saved, 50, 80)))

      writeMarks(saved, null, emptyList(), edited, setOf(ids.first()))
      assertEquals(ids.drop(1), readSavedMarks(edited, null).map { it.key })
      assertEquals(Color.WHITE, pixel(edited, 50, 80))
      assertEquals(pixel(saved, 50, 110), pixel(edited, 50, 110))
      assertTrue(Color.blue(pixel(edited, 50, 110)) > Color.red(pixel(edited, 50, 110)))
      assertEquals(ids, readSavedMarks(saved, null).map { it.key }) // source untouched by writer

      writeMarks(edited, null, listOf(
        InkMark(0, listOf(PointF(20f, 130f), PointF(80f, 130f)), INKS[1]),
      ), later)
      val laterIds = readSavedMarks(later, null).map { it.key }
      assertEquals(ids[1], laterIds.first())
      assertEquals(ids.last(), laterIds.last())
      writeMarks(later, null, emptyList(), cleared, laterIds.toSet())
      assertTrue(readSavedMarks(cleared, null).isEmpty())
      assertEquals(Color.WHITE, pixel(cleared, 50, 110))
      assertEquals(Color.WHITE, pixel(cleared, 50, 130))
      assertEquals(Color.GREEN, pixel(cleared, 20, 160))
      PDDocument.load(cleared).use { doc ->
        assertEquals("Original text", PDFTextStripper().getText(doc).trim())
        assertEquals("Existing comment", doc.getPage(0).annotations.single().contents)
      }
    } finally { listOf(src, saved, edited, later, cleared).forEach { it.delete() } }
  }

  @Test
  fun changedTaggedStreamIsNotOfferedForRemovalAndStaleRemovalFails() {
    val src = File.createTempFile("markup-blank-", ".pdf", appContext.cacheDir)
    val saved = File.createTempFile("markup-tagged-", ".pdf", appContext.cacheDir)
    val changed = File.createTempFile("markup-changed-", ".pdf", appContext.cacheDir)
    val out = File.createTempFile("markup-rejected-", ".pdf", appContext.cacheDir)
    try {
      PDDocument().use { doc -> doc.addPage(PDPage()); doc.save(src) }
      writeMarks(src, null, listOf(InkMark(0, listOf(PointF(20f, 30f), PointF(60f, 30f)), INKS[0])), saved)
      val key = readSavedMarks(saved, null).single().key
      PDDocument.load(saved).use { doc ->
        doc.getPage(0).contentStreams.asSequence().last().createOutputStream(COSName.FLATE_DECODE).use {
          it.write("0 0 20 20 re f\n".toByteArray()) // external edit retains the stream dictionary
        }
        doc.save(changed)
      }
      assertTrue(readSavedMarks(changed, null).isEmpty())
      assertFalse(runCatching { writeMarks(changed, null, emptyList(), out, setOf(key)) }.isSuccess)
      assertEquals(0L, out.length())
    } finally { listOf(src, saved, changed, out).forEach { it.delete() } }
  }

  @Test
  fun savedMarkupRemovalCanBeRestoredFromFileHistory() {
    val blank = File.createTempFile("markup-blank-", ".pdf", appContext.cacheDir)
    val saved = File(rootFolder(), "markup-history-${UUID.randomUUID()}.pdf")
    val edited = File.createTempFile("markup-edited-", ".pdf", appContext.cacheDir)
    try {
      PDDocument().use { doc -> doc.addPage(PDPage()); doc.save(blank) }
      writeMarks(blank, null, listOf(InkMark(0, listOf(PointF(20f, 30f), PointF(60f, 30f)), INKS[0])), saved)
      val mark = readSavedMarks(saved, null).single()
      writeMarks(saved, null, emptyList(), edited, setOf(mark.key))
      FileRecovery.replace(saved, edited)
      assertTrue(readSavedMarks(saved, null).isEmpty())
      FileRecovery.restoreVersion(saved, FileRecovery.versions(saved).single())
      assertEquals(mark, readSavedMarks(saved, null).single())
    } finally {
      blank.delete()
      edited.delete()
      if (saved.exists()) {
        FileRecovery.trash(saved)
        FileRecovery.listDeleted().first { it.relative == saved.name }.entry.deleteRecursively()
      }
    }
  }

  private fun pixel(file: File, x: Int, y: Int): Int =
    PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
      renderer.openPage(0).use { page ->
        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        try {
          bitmap.eraseColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap.getPixel(x, y)
        } finally { bitmap.recycle() }
      }
    }
}
