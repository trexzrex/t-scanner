package com.tscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class InkCleanupTest {
  @Test
  fun removesBlueAndRedBeforeGrayscaleWithoutErasingBlackPrintOrChangingSource() {
    val paper = Color.rgb(237, 237, 237)
    sample(paper, listOf(Color.rgb(24, 48, 155), Color.rgb(180, 42, 58), Color.BLACK)) { src ->
      val original = src.readBytes()
      val options = ProcessOptions(filter = "gray")
      val before = render(src, options, false)
      val after = render(src, options, true)
      assertTrue(after.first)
      assertTrue(Color.red(before.second[0]) < 220)
      assertTrue(Color.red(before.second[1]) < 220)
      assertTrue(Color.red(after.second[0]) > 230)
      assertTrue(Color.red(after.second[1]) > 230)
      assertEquals(before.second[2], after.second[2])
      assertTrue(original.contentEquals(src.readBytes()))
    }
  }

  @Test
  fun mostlyColoredPagesAreNotOfferedForCleanup() {
    sample(Color.rgb(70, 175, 75), listOf(Color.BLUE)) { src ->
      val before = render(src, ProcessOptions(), false)
      val after = render(src, ProcessOptions(), true)
      assertFalse(after.first)
      assertEquals(before.second, after.second)
    }
  }

  @Test
  fun blackAndGrayMarksAreNotOfferedForCleanup() {
    sample(Color.WHITE, listOf(Color.BLACK, Color.DKGRAY)) { src ->
      val before = render(src, ProcessOptions(), false)
      val after = render(src, ProcessOptions(), true)
      assertFalse(after.first)
      assertEquals(before.second, after.second)
    }
  }

  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

  private fun sample(paper: Int, marks: List<Int>, check: (File) -> Unit) {
    val file = File.createTempFile("ink-sample", ".png", context.cacheDir)
    val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
    try {
      bitmap.eraseColor(paper)
      val canvas = Canvas(bitmap)
      val paint = Paint()
      marks.forEachIndexed { i, color ->
        paint.color = color
        val y = 50f + i * 50f
        canvas.drawRect(32f, y - 2f, 112f, y + 3f, paint)
      }
      file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
      check(file)
    } finally {
      bitmap.recycle()
      file.delete()
    }
  }

  private fun render(src: File, options: ProcessOptions, cleanup: Boolean): Pair<Boolean, List<Int>> {
    val strokes = if (cleanup) listOf(Stroke(shape = COLORED_INK_CLEANUP)) else emptyList()
    val result = DocVision.process(context, src.path, options.copy(strokes = strokes))
    val bitmap = DocVision.load(context, result.path, 400)
    try {
      return result.inkCleaned to listOf(50, 100, 150).map { bitmap.getPixel(64, it) }
    } finally {
      bitmap.recycle()
      File(result.path).delete()
    }
  }
}
