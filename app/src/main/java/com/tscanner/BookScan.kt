package com.tscanner

import android.graphics.Bitmap
import java.io.File
import kotlin.math.roundToInt

internal val bookDividerRange = 0.2f..0.8f

internal fun bookSplitColumn(width: Int, height: Int, divider: Float): Int? {
  if (height < 1 || width <= height || !divider.isFinite()) return null
  return (width * divider.coerceIn(bookDividerRange)).roundToInt().coerceIn(1, width - 1)
}

/** Stages both halves for one scan update. Each has its own source so edits and retakes stay independent.
 *  `fitPage` crops each half to the detected page bounds (auto-fit to the paper), falling back to the raw half. */
internal fun splitBookPages(docId: String, photo: Photo, divider: Float, rotation: Int, staged: MutableList<ScanPage>, fitPage: Boolean = false) {
  val spread = DocVision.rotate(DocVision.load(appContext, photo.path, 2400), rotation.toFloat())
  try {
    val split = requireNotNull(bookSplitColumn(spread.width, spread.height, divider))
    for ((x, width) in listOf(0 to split, split to spread.width - split)) {
      val half = Bitmap.createBitmap(spread, x, 0, width, spread.height)
      try {
        // Auto-fit: trim each half to its page, so the near page and desk background don't ride along.
        val box = if (fitPage) runCatching { DocVision.autoCrop(half) }.getOrNull() else null
        val page = if (box != null) {
          val px = (box[0] * width).roundToInt().coerceIn(0, width - 2)
          val py = (box[1] * spread.height).roundToInt().coerceIn(0, spread.height - 2)
          val pw = (box[2] * width).roundToInt().coerceIn(2, width - px)
          val ph = (box[3] * spread.height).roundToInt().coerceIn(2, spread.height - py)
          Bitmap.createBitmap(half, px, py, pw, ph)
        } else half
        val file = DocVision.newFile(File(appContext.cacheDir, "doc-scans"))
        try {
          file.outputStream().use { check(page.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
          // Legacy "book" pages are split at PDF export. These halves are already separate, full pages.
          val shot = makeShot(docId, Photo(file.path, page.width, page.height, null), "doc")
          staged += ScanPage(uid(), "doc", "fit", listOf(shot))
        } finally {
          deleteQuietly(file.path)
        }
        if (page !== half) page.recycle()
      } finally {
        half.recycle()
      }
    }
  } finally {
    spread.recycle()
  }
}
