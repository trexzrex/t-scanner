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
internal class BookLayout(val divider: Float, val rotation: Int, private val boxes: List<DoubleArray?>) {
  fun areas(width: Int, height: Int): List<PageArea> {
    val split = requireNotNull(bookSplitColumn(width, height, divider))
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

internal fun previewBook(spread: Bitmap, divider: Float, rotation: Int, fit: Boolean): BookLayout {
  val raw = BookLayout(divider, rotation, listOf(null, null))
  if (!fit) return raw
  val boxes = raw.areas(spread.width, spread.height).map { area ->
    val half = Bitmap.createBitmap(spread, area.x, 0, area.width, area.height)
    try { runCatching { DocVision.autoCrop(half) }.getOrNull() } finally { half.recycle() }
  }
  return BookLayout(divider, rotation, boxes)
}

internal fun splitBookPages(docId: String, photo: Photo, layout: BookLayout, staged: MutableList<ScanPage>) {
  val spread = DocVision.rotate(DocVision.load(appContext, photo.path, 2400), layout.rotation.toFloat())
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
