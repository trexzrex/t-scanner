package com.tscanner

import android.graphics.Bitmap
import java.io.File
import kotlin.math.roundToInt

internal val bookDividerRange = 0.2f..0.8f

internal fun bookSplitColumn(width: Int, height: Int, divider: Float): Int? {
  if (height < 1 || width <= height || !divider.isFinite()) return null
  return (width * divider.coerceIn(bookDividerRange)).roundToInt().coerceIn(1, width - 1)
}

internal data class PageArea(val x: Int, val y: Int, val width: Int, val height: Int)

// Freeze the two relative crop boxes shown on screen. Never re-detect after confirmation.
internal class BookLayout(val divider: Float, val rotation: Int, private val boxes: List<DoubleArray?>, val corners: List<Float> = fullBook) {
  fun areas(width: Int, height: Int): List<PageArea> {
    val split = (width * divider.coerceIn(bookDividerRange)).roundToInt().coerceIn(1, width - 1)
    return listOf(0 to split, split to width - split).mapIndexed { i, (start, w) ->
      val box = boxes[i]
      if (box == null || w < 2 || height < 2) PageArea(start, 0, w, height)
      else {
        val x = (box[0] * w).roundToInt().coerceIn(0, w - 2)
        val y = (box[1] * height).roundToInt().coerceIn(0, height - 2)
        PageArea(start + x, y, (box[2] * w).roundToInt().coerceIn(2, w - x),
          (box[3] * height).roundToInt().coerceIn(2, height - y))
      }
    }
  }
}

internal val fullBook = listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)

internal fun validBook(p: List<Float>): Boolean = p.size == 8 && p.all { it in 0f..1f } && (0..3).all { i ->
  val a = i * 2
  val b = (a + 2) % 8
  val c = (a + 4) % 8
  (p[b]-p[a])*(p[c+1]-p[a+1]) - (p[b+1]-p[a+1])*(p[c]-p[a]) > .035f
}

internal fun rectifyBook(source: Bitmap, corners: List<Float>): Bitmap {
  if (corners == fullBook) return source
  val p = FloatArray(8) { corners[it] * if (it % 2 == 0) source.width else source.height }
  fun distance(i: Int, j: Int) = kotlin.math.hypot(p[i]-p[j], p[i+1]-p[j+1])
  val w = maxOf(distance(0,2), distance(6,4)).roundToInt().coerceAtLeast(4)
  val h = maxOf(distance(0,6), distance(2,4)).roundToInt().coerceAtLeast(4)
  val transform = android.graphics.Matrix()
  check(transform.setPolyToPoly(p, 0, floatArrayOf(0f,0f,w.toFloat(),0f,w.toFloat(),h.toFloat(),0f,h.toFloat()), 0, 4))
  return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
    android.graphics.Canvas(it).drawBitmap(source, transform, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
  }
}

internal fun spinePosition(light: DoubleArray): Float {
  val n = light.size
  if (n < 40) return .5f
  val radius = maxOf(1, n / 100)
  fun mean(x: Int) = (x-radius..x+radius).sumOf { light[it] } / (2*radius+1)
  var best = 6.0
  var mid = .5f
  for (x in n*3/10..n*7/10) {
    val pos = x.toFloat()/n
    val score = minOf(mean(x-n/14), mean(x+n/14)) - mean(x) - kotlin.math.abs(pos-.5f)*65
    if (score > best) { best = score; mid = pos }
  }
  return mid
}

internal fun detectSpine(b: Bitmap): Float = spinePosition(DoubleArray(b.width) { x ->
  (1..45).map { y -> android.graphics.Color.green(b.getPixel(x, b.height*y/46)) }.sorted()[22].toDouble()
})

internal fun splitBookPages(docId: String, photo: Photo, layout: BookLayout, staged: MutableList<ScanPage>) {
  val raw = DocVision.rotate(DocVision.load(appContext, photo.path, 2400), layout.rotation.toFloat())
  val spread = rectifyBook(raw, layout.corners)
  if (spread !== raw) raw.recycle()
  try {
    for (area in layout.areas(spread.width, spread.height)) {
      val page = Bitmap.createBitmap(spread, area.x, area.y, area.width, area.height)
      try {
        val file = DocVision.newFile(File(appContext.cacheDir, "doc-scans"))
        try {
          file.outputStream().use { check(page.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
          // Legacy "book" pages are split at PDF export. These halves are already separate, full pages.
          val shot = makeShot(docId, Photo(file.path, page.width, page.height, null), "doc")
          staged += ScanPage(uid(), "doc", "fit", listOf(shot))
        } finally {
          deleteQuietly(file.path)
        }
      } finally {
        page.recycle()
      }
    }
  } finally {
    spread.recycle()
  }
}
