package com.tscanner

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfPoint
import androidx.pdf.compose.PdfViewerState
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

// Markup positions are page points from the top-left of the displayed page.

enum class MarkKind(val label: String, val glyph: Int) {
  Highlight("markup.highlight", I.marker),
  Underline("markup.underline", I.formatUnderline),
  Strike("markup.strike", I.formatStrikethrough),
}

sealed interface Mark { val page: Int; val color: Int }
data class TextMark(val kind: MarkKind, override val page: Int, val rects: List<RectF>, override val color: Int) : Mark
data class InkMark(override val page: Int, val points: List<PointF>, override val color: Int) : Mark

/** Ink colours: the usual pen set. Highlights use their own marker yellow. */
val INKS = listOf(0xFF1B1B1B.toInt(), 0xFFE53935.toInt(), 0xFF1E63D6.toInt(), 0xFF1B9E4B.toInt(), 0xFFFF5C34.toInt())
const val HIGHLIGHT = 0xFFFFD54F.toInt()
private const val INK_WIDTH = 2f // points

/** The marks not yet saved, drawn over the pages, following scroll and zoom; plus the stroke being drawn. */
@OptIn(ExperimentalPdfApi::class)
@Composable
fun MarksOverlay(state: PdfViewerState, marks: List<Mark>, live: InkMark?) {
  Canvas(Modifier.fillMaxSize()) {
    state.zoom; state.firstVisiblePageOffset // read so the marks follow scrolling and zooming
    fun at(page: Int, x: Float, y: Float) = state.pdfPointToVisibleOffset(PdfPoint(page, x, y))
    fun ink(m: InkMark) {
      val pts = m.points.mapNotNull { at(m.page, it.x, it.y) }
      if (pts.size < 2) return
      val o = at(m.page, 0f, 0f) ?: return
      val scale = ((at(m.page, 100f, 0f)?.x ?: (o.x + 100f)) - o.x) / 100f // screen pixels per page point
      val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
      drawPath(path, Color(m.color), style = Stroke(INK_WIDTH * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    for (m in marks + listOfNotNull(live)) when (m) {
      is InkMark -> ink(m)
      is TextMark -> m.rects.forEach { r ->
        val a = at(m.page, r.left, minOf(r.top, r.bottom)) ?: return@forEach
        val b = at(m.page, r.right, maxOf(r.top, r.bottom)) ?: return@forEach
        val w = 1.6.dp.toPx()
        when (m.kind) {
          MarkKind.Highlight -> drawRect(Color(m.color).copy(alpha = 0.4f), a, Size(b.x - a.x, b.y - a.y))
          MarkKind.Underline -> drawLine(Color(m.color), Offset(a.x, b.y), b, w)
          MarkKind.Strike -> drawLine(Color(m.color), Offset(a.x, (a.y + b.y) / 2), Offset(b.x, (a.y + b.y) / 2), w)
        }
      }
    }
  }
}

/** Catches pen strokes while the pen is on (the page doesn't scroll then). */
@OptIn(ExperimentalPdfApi::class)
fun Modifier.penInput(state: PdfViewerState, color: Int, onLive: (InkMark?) -> Unit, onDone: (InkMark) -> Unit): Modifier = pointerInput(color) {
  var page = -1
  val pts = ArrayList<PointF>()
  detectDragGestures(
    onDragStart = { o ->
      pts.clear()
      val p = state.visibleOffsetToPdfPoint(o)
      page = p?.pageNum ?: -1
      if (p != null) pts += PointF(p.x, p.y)
    },
    onDrag = { change, _ ->
      val p = state.visibleOffsetToPdfPoint(change.position)
      if (p != null && p.pageNum == page) {
        pts += PointF(p.x, p.y)
        onLive(InkMark(page, pts.toList(), color))
      }
    },
    onDragEnd = { if (page >= 0 && pts.size > 1) onDone(InkMark(page, pts.toList(), color)); onLive(null) },
    onDragCancel = { onLive(null) },
  )
}

/** The markup bar: the text tools (for the current selection), the pen and its colours. */
@Composable
fun MarkupBar(hasSelection: Boolean, pen: Boolean, color: Int, onMark: (MarkKind) -> Unit, onPen: () -> Unit, onColor: (Int) -> Unit) {
  Column(Modifier.background(c.panel.copy(alpha = 0.95f), androidx.compose.foundation.shape.RoundedCornerShape(Radius.card)).padding(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      MarkKind.entries.forEach { k -> IconBtn(k.glyph, 22.dp, if (hasSelection) c.onPanel else c.onPanel.copy(alpha = 0.35f), tr(k.label), enabled = hasSelection) { onMark(k) } }
      Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 24.dp).background(c.onPanel.copy(alpha = 0.2f)))
      Box(Modifier.background(if (pen) c.accent else Color.Transparent, CircleShape)) { IconBtn(I.draw, 22.dp, if (pen) c.onInk else c.onPanel, tr(if (pen) "markup.stopDrawing" else "markup.draw")) { onPen() } }
    }
    if (pen) Row(
      Modifier.padding(top = 4.dp, start = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      INKS.forEach { ink ->
        Box(
          Modifier.size(24.dp).tap(shape = CircleShape, scaleTo = 0.85f, label = tr("markup.penColour")) { onColor(ink) }.background(Color(ink), CircleShape)
            .border(if (ink == color) 2.5.dp else 1.dp, if (ink == color) c.onPanel else c.onPanel.copy(alpha = 0.3f), CircleShape),
        )
      }
    }
  }
}

internal data class SavedMarkKey(val page: Int, val id: String)

internal data class SavedMark(
  val key: SavedMarkKey, val kind: MarkKind?, val color: Int, val x: Float, val y: Float,
) {
  val label get() = kind?.label?.let(::tr) ?: tr("markup.penStroke")
}

// Versioned private dictionary on each mark stream. Page order comes from /Contents, not from the tag.
private val markTag = COSName.getPDFName("SammyI57PdfToolsMarkupV1")
private val resetTag = COSName.getPDFName("SammyI57PdfToolsMarkupResetV1")
private const val RESET_OPERATORS = "\nn\nQ\n"
private val markId = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

private fun PDPage.contentEntries(): List<Pair<COSBase, COSStream?>> =
  when (val contents = cosObject.getDictionaryObject(COSName.CONTENTS)) {
    is COSArray -> List(contents.size()) { i -> contents.get(i) to (contents.getObject(i) as? COSStream) }
    is COSStream -> listOf(cosObject.getItem(COSName.CONTENTS) to contents)
    else -> emptyList()
  }

private fun COSStream.digest(): String = createRawInputStream().use { input ->
  val digest = MessageDigest.getInstance("SHA-256")
  val buffer = ByteArray(8192)
  while (true) {
    val size = input.read(buffer)
    if (size < 0) break
    digest.update(buffer, 0, size)
  }
  digest.digest().joinToString("") { "%02x".format(it) }
}

private fun COSStream.markOn(page: Int): SavedMark? {
  val tag = getDictionaryObject(markTag) as? COSDictionary ?: return null
  val id = tag.getString("ID")?.takeIf(markId::matches) ?: return null
  val kindName = tag.getNameAsString("Kind") ?: return null
  val kind = MarkKind.entries.firstOrNull { it.name == kindName }
  if (kind == null && kindName != "Ink") return null
  val x = tag.getFloat("X", Float.NaN)
  val y = tag.getFloat("Y", Float.NaN)
  if (!x.isFinite() || !y.isFinite()) return null
  // Fail closed if another PDF editor rewrote or extended the stream and kept its tag.
  if (getDictionaryObject(COSName.FILTER) != COSName.FLATE_DECODE || getItem(COSName.DECODE_PARMS) != null) return null
  val hash = tag.getString("SHA256") ?: return null
  val actual = try { digest() } catch (_: IOException) { return null }
  if (hash != actual) return null
  return SavedMark(SavedMarkKey(page, id), kind, tag.getInt("Color"), x, y)
}

private fun COSStream.isMarkupReset(): Boolean =
  getBoolean(resetTag, false) && getItem(COSName.FILTER) == null && length == RESET_OPERATORS.length.toLong() &&
    createRawInputStream().use { it.readBytes().contentEquals(RESET_OPERATORS.toByteArray()) }

private fun List<Pair<COSBase, COSStream?>>.savedEntries(page: Int): Map<SavedMark, Int> =
  mapIndexedNotNull { index, (_, stream) -> stream?.markOn(page)?.let { it to index } }
    .groupBy { (mark, _) -> mark.key }.values.filter { it.size == 1 }.map { it.single() }.toMap()

internal fun readSavedMarks(src: File, password: String?): List<SavedMark> = PDDocument.load(src, password ?: "").use { doc ->
  doc.pages.flatMapIndexed { i, page -> page.contentEntries().savedEntries(i).keys }
}

/** Write to a separate file. Callers publish through the Files versioned replacement or adopt a new copy. */
internal fun writeMarks(src: File, password: String?, marks: List<Mark>, out: File, removals: Set<SavedMarkKey> = emptySet()) {
  require(src.canonicalFile != out.canonicalFile) { "Markup requires a separate output file." }
  PDDocument.load(src, password ?: "").use { doc ->
    doc.isAllSecurityToBeRemoved = doc.isEncrypted // the copy is saved unlocked, as every tool here does
    for ((index, keys) in removals.groupBy { it.page }) {
      check(index in 0 until doc.numberOfPages) { "Saved markup changed. Reopen this PDF to try again." }
      val page = doc.getPage(index)
      val contents = page.contentEntries()
      val positions = contents.savedEntries(index).mapKeys { (mark, _) -> mark.key }
      check(keys.all { it in positions }) { "Saved markup changed. Reopen this PDF to try again." }
      val removeIndices = keys.mapTo(HashSet()) { positions.getValue(it) }
      val remaining = COSArray()
      contents.forEachIndexed { i, (raw, _) -> if (i !in removeIndices) remaining.add(raw) }
      if (remaining.size() == 0) page.cosObject.removeItem(COSName.CONTENTS)
      else page.cosObject.setItem(COSName.CONTENTS, remaining)
    }

    val translucent = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.4f }
    for ((index, pageMarks) in marks.groupBy { it.page }) {
      val page = doc.getPage(index)
      val box = page.cropBox
      val displayToPdf = when (page.rotation) {
        90 -> Matrix(0f, 1f, 1f, 0f, box.lowerLeftX, box.lowerLeftY)
        180 -> Matrix(-1f, 0f, 0f, 1f, box.upperRightX, box.lowerLeftY)
        270 -> Matrix(0f, -1f, -1f, 0f, box.upperRightX, box.upperRightY)
        else -> Matrix(1f, 0f, 0f, -1f, box.lowerLeftX, box.upperRightY)
      }
      val additions = COSArray()
      for (m in pageMarks) {
        val anchor = when (m) {
          is InkMark -> m.points.firstOrNull()?.takeIf { m.points.size > 1 }
          is TextMark -> m.rects.firstOrNull()?.let { PointF(it.centerX(), it.centerY()) }
        } ?: continue
        // A scratch page lets PDFBox write a standalone stream without appending reset operators to it.
        val scratch = PDPage().apply { resources = page.resources }
        PDPageContentStream(doc, scratch).use { stream ->
          stream.saveGraphicsState()
          stream.transform(displayToPdf)
          val rgb = PDColor(floatArrayOf(((m.color shr 16) and 0xFF) / 255f, ((m.color shr 8) and 0xFF) / 255f, (m.color and 0xFF) / 255f), PDDeviceRGB.INSTANCE)
          when (m) {
            is InkMark -> {
              stream.setStrokingColor(rgb)
              stream.setLineWidth(INK_WIDTH)
              stream.setLineCapStyle(1)
              stream.setLineJoinStyle(1)
              stream.moveTo(m.points.first().x, m.points.first().y)
              for (i in 1 until m.points.size) stream.lineTo(m.points[i].x, m.points[i].y)
              stream.stroke()
            }
            is TextMark -> {
              if (m.kind == MarkKind.Highlight) {
                stream.setGraphicsStateParameters(translucent)
                stream.setNonStrokingColor(rgb)
                for (r in m.rects) stream.addRect(r.left, minOf(r.top, r.bottom), r.width(), kotlin.math.abs(r.height()))
                stream.fill()
              } else {
                stream.setStrokingColor(rgb)
                stream.setLineWidth(1.6f)
                stream.setLineCapStyle(0)
                for (r in m.rects) {
                  val y = if (m.kind == MarkKind.Underline) maxOf(r.top, r.bottom) else r.centerY()
                  stream.moveTo(r.left, y)
                  stream.lineTo(r.right, y)
                }
                stream.stroke()
              }
            }
          }
          stream.restoreGraphicsState()
        }
        if (page.resources == null) page.resources = scratch.resources
        val content = scratch.contentStreams.next().cosObject
        content.setItem(markTag, COSDictionary().apply {
          setString("ID", UUID.randomUUID().toString())
          setName("Kind", (m as? TextMark)?.kind?.name ?: "Ink")
          setInt("Color", m.color)
          setFloat("X", anchor.x)
          setFloat("Y", anchor.y)
          setString("SHA256", content.digest())
        })
        additions.add(content)
      }
      if (additions.size() == 0) continue
      val contents = COSArray()
      val original = page.contentEntries()
      val lastReset = original.indexOfLast { (_, stream) -> stream?.isMarkupReset() == true }
      val alreadyReset = lastReset >= 0 && original.drop(lastReset + 1).all { (_, stream) -> stream?.markOn(index) != null }
      // The pair stays after removals. Reuse it when the suffix still consists entirely of our balanced streams.
      if (!alreadyReset) contents.add(PDStream(doc, "q\n".byteInputStream()))
      original.forEach { (raw, _) -> contents.add(raw) }
      if (!alreadyReset) {
        contents.add(PDStream(doc, RESET_OPERATORS.byteInputStream()).apply { cosObject.setBoolean(resetTag, true) })
      }
      contents.addAll(additions)
      page.cosObject.setItem(COSName.CONTENTS, contents)
    }
    doc.save(out)
  }
}
