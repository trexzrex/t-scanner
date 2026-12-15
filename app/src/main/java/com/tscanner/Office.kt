package com.tscanner

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Clean-room Office support, written and read as plain OOXML with no Office library and no Android code, so the unit
// tests run on the JVM. Device-side rendering (PDF composition, image decoding) lives in OfficePdf.kt.

/** One PowerPoint slide: a picture the size of the PDF page it came from, in points. */
internal class PptxSlide(val widthPt: Float, val heightPt: Float, val jpeg: ByteArray)

private const val EMU_PT = 12700f

private fun emu(pt: Float) = (pt * EMU_PT).toLong()

// Same escaping Pdf.kt uses for its Word export: valid XML text, WinAnsi-hostile control chars dropped.
internal fun xesc(s: String) = buildString {
  for (ch in s) when (ch) {
    '&' -> append("&amp;")
    '<' -> append("&lt;")
    '>' -> append("&gt;")
    '"' -> append("&quot;")
    else -> if (ch == '\t' || (ch >= ' ' && ch != '￾' && ch != '￿')) append(ch)
  }
}

// ── Writing ─────────────────────────────────────────────────────────────────

/** A .pptx with one full-slide picture per slide. Slides keep their page's own aspect, like scanned pages do. */
internal fun slidesToPptx(slides: List<PptxSlide>): ByteArray {
  if (slides.isEmpty()) fail("Nothing to put in the presentation.")
  val bytes = ByteArrayOutputStream()
  ZipOutputStream(bytes).use { zip ->
    fun part(name: String, body: () -> String) {
      zip.putNextEntry(ZipEntry(name))
      zip.write(body().toByteArray(Charsets.UTF_8))
      zip.closeEntry()
    }
    fun media(n: Int, jpeg: ByteArray) {
      zip.putNextEntry(ZipEntry("ppt/media/image$n.jpeg"))
      zip.write(jpeg)
      zip.closeEntry()
    }

    val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    val (w, h) = slides[0].let { emu(it.widthPt) to emu(it.heightPt) }

    part("[Content_Types].xml") {
      """$head<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>" +
        "<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>" +
        "<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>" +
        "<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>" +
        "<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>" +
        slides.indices.joinToString("") { i ->
          "<Override PartName=\"/ppt/slides/slide${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>"
        } + "</Types>"
    }
    part("_rels/.rels") {
      """$head<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"ppt/presentation.xml\"/>" +
        "</Relationships>"
    }
    part("ppt/presentation.xml") {
      """$head<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""" +
        "<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst>" +
        "<p:sldIdLst>" + slides.indices.joinToString("") { i -> "<p:sldId id=\"${256 + i}\" r:id=\"rId${i + 2}\"/>" } + "</p:sldIdLst>" +
        """<p:sldSz cx="$w" cy="$h"/><p:notesSz cx="$h" cy="$w"/></p:presentation>"""
    }
    part("ppt/_rels/presentation.xml.rels") {
      """$head<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>" +
        slides.indices.joinToString("") { i ->
          "<Relationship Id=\"rId${i + 2}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide${i + 1}.xml\"/>"
        } + "</Relationships>"
    }
    part("ppt/slideMasters/slideMaster1.xml") {
      """$head<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""" +
        "<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>" +
        "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>" +
        "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>"
    }
    part("ppt/slideMasters/_rels/slideMaster1.xml.rels") {
      """$head<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"../theme/theme1.xml\"/>" +
        "</Relationships>"
    }
    part("ppt/slideLayouts/slideLayout1.xml") {
      """$head<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">""" +
        "<p:cSld name=\"Blank\"><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"
    }
    part("ppt/slideLayouts/_rels/slideLayout1.xml.rels") {
      """$head<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/>" +
        "</Relationships>"
    }
    part("ppt/theme/theme1.xml") { themeXml(head) }
    slides.forEachIndexed { i, slide ->
      val n = i + 1
      // Letterbox a page of another shape into the slide, centred: pictures never stretch.
      val k = minOf(w / emu(slide.widthPt).toFloat(), h / emu(slide.heightPt).toFloat())
      val pw = (emu(slide.widthPt) * k).toLong()
      val ph = (emu(slide.heightPt) * k).toLong()
      val ox = (w - pw) / 2
      val oy = (h - ph) / 2
      part("ppt/slides/slide$n.xml") {
        """$head<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""" +
          "<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>" +
          "<p:pic><p:nvPicPr><p:cNvPr id=\"2\" name=\"Page $n\"/><p:cNvPicPr/></p:nvPicPr>" +
          "<p:blipFill><a:blip r:embed=\"rId1\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>" +
          "<p:spPr><a:xfrm><a:off x=\"$ox\" y=\"$oy\"/><a:ext cx=\"$pw\" cy=\"$ph\"/></a:xfrm>" +
          "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr></p:pic>" +
          "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"
      }
      part("ppt/slides/_rels/slide$n.xml.rels") {
        """$head<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
          "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/image$n.jpeg\"/>" +
          "</Relationships>"
      }
      media(n, slide.jpeg)
    }
  }
  return bytes.toByteArray()
}

// A minimal but complete theme: PowerPoint refuses a presentation whose master's theme part is missing, and readers
// read the format scheme's three lists eagerly.
private fun themeXml(head: String) = buildString {
  append(head)
  append("<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"T-Scanner\">")
  append("<a:themeElements><a:clrScheme name=\"Office\"><a:dk1><a:srgbClr val=\"000000\"/></a:dk1><a:lt1><a:srgbClr val=\"FFFFFF\"/></a:lt1>")
  append("<a:dk2><a:srgbClr val=\"44546A\"/></a:dk2><a:lt2><a:srgbClr val=\"E7E6E6\"/></a:lt2>")
  listOf("4472C4", "ED7D31", "A5A5A5", "FFC000", "5B9BD5", "70AD47").forEachIndexed { i, v -> append("<a:accent${i + 1}><a:srgbClr val=\"$v\"/></a:accent${i + 1}>") }
  append("<a:hlink><a:srgbClr val=\"0563C1\"/></a:hlink><a:folHlink><a:srgbClr val=\"954F72\"/></a:folHlink></a:clrScheme>")
  append("<a:fontScheme name=\"Office\"><a:majorFont><a:latin typeface=\"Calibri Light\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont>")
  append("<a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme>")
  append("<a:fmtScheme name=\"Office\">")
  fun fills() = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
  fun lns() = (1..3).joinToString("") { i -> "<a:ln w=\"${6350 * i}\" cap=\"flat\" cmpd=\"sng\" algn=\"ctr\">${fills()}<a:prstDash val=\"solid\"/></a:ln>" }
  append("<a:fillStyleLst>${fills()}<a:solidFill><a:schemeClr val=\"phClr\"><a:tint val=\"60000\"/></a:schemeClr></a:solidFill><a:solidFill><a:schemeClr val=\"phClr\"><a:shade val=\"40000\"/></a:schemeClr></a:solidFill></a:fillStyleLst>")
  append("<a:lnStyleLst>${lns()}</a:lnStyleLst>")
  fun effect(i: Int) = "<a:effectStyle><a:effectLst>${if (i == 3) "<a:outerShdw blurRad=\"57150\" dist=\"19050\" dir=\"5400000\" algn=\"ctr\" rotWithShape=\"0\"><a:srgbClr val=\"000000\"><a:alpha val=\"63000\"/></a:srgbClr></a:outerShdw>" else ""}</a:effectLst></a:effectStyle>"
  append((1..3).joinToString("") { effect(it) })
  fun bgFill() = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
  append("<a:bgFillStyleLst>${bgFill()}<a:solidFill><a:schemeClr val=\"phClr\"><a:tint val=\"95000\"/></a:schemeClr></a:solidFill><a:solidFill><a:schemeClr val=\"phClr\"><a:shade val=\"95000\"/></a:schemeClr></a:solidFill></a:bgFillStyleLst>")
  append("</a:fmtScheme></a:themeElements></a:theme>")
}

/** A text-only .docx: one paragraph per line, A4 with 2 cm margins. */
internal fun textToDocx(paragraphs: List<String>): ByteArray {
  val bytes = ByteArrayOutputStream()
  ZipOutputStream(bytes).use { zip ->
    fun write(xml: String) = zip.write(xml.toByteArray(Charsets.UTF_8))
    fun part(name: String, body: () -> String) {
      zip.putNextEntry(ZipEntry(name))
      write(body())
      zip.closeEntry()
    }
    val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    part("[Content_Types].xml") {
      "$head<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>"
    }
    part("_rels/.rels") {
      "$head<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"
    }
    part("word/_rels/document.xml.rels") {
      "$head<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"/>"
    }
    part("word/document.xml") {
      val body = paragraphs.joinToString("") { p ->
        "<w:p><w:r><w:t xml:space=\"preserve\">${xesc(p)}</w:t></w:r></w:p>"
      }
      "$head<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body" +
        "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" " +
        "w:header=\"0\" w:footer=\"0\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>"
    }
  }
  return bytes.toByteArray()
}

// ── Reading ─────────────────────────────────────────────────────────────────

internal fun xmlUnescape(s: String): String {
  if (!s.contains('&')) return s
  return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
    .replace(Regex("&#x([0-9a-fA-F]+);")) { Character.toChars(it.groupValues[1].toInt(16)).concatToString() }
    .replace(Regex("&#(\\d+);")) { Character.toChars(it.groupValues[1].toInt()).concatToString() }
    .replace("&amp;", "&")
}

/** A document's paragraphs, in order, with the flag of a page break inside. Tables flatten to their cell paragraphs. */
internal fun docxParagraphs(documentXml: String): List<DocxPara> {
  val paras = mutableListOf<DocxPara>()
  // Both <w:p>…</w:p> and self-closing <w:p/>: splitting on one misses the other.
  val block = Regex("<w:p(?:\\s[^>]*)?>.*?</w:p>|<w:p(?:\\s[^>]*)?/>", RegexOption.DOT_MATCHES_ALL)
  for (m in block.findAll(documentXml)) {
    val p = m.value.replace(Regex("<w:tab\\b[^>]*/?>"), "<w:t> </w:t>") // tabs become spaces, like Word's layout suggests
    val text = Regex("<w:t(?:\\s[^>]*)?>(.*?)</w:t>", RegexOption.DOT_MATCHES_ALL).findAll(p)
      .joinToString("") { xmlUnescape(it.groupValues[1]) }
      .replace(Regex("<[^>]*>"), "") // an unbalanced tag a reader tolerated: keep the text around it
    paras.add(DocxPara(text, Regex("<w:br[^>]*w:type=\"page\"").containsMatchIn(p)))
  }
  return paras
}

internal class DocxPara(val text: String, val pageBreak: Boolean = false)

/** The shared-strings table: every <si>, with rich-text runs joined. */
internal fun xlsxSharedStrings(xml: String): List<String> =
  Regex("<si(?:\\s[^>]*)?>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { si ->
    Regex("<t(?:\\s[^>]*)?>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(si.groupValues[1])
      .joinToString("") { xmlUnescape(it.groupValues[1]) }
  }.toList()

internal fun columnOf(ref: String): Int {
  var n = 0
  for (ch in ref) {
    if (ch !in 'A'..'Z') break
    n = n * 26 + (ch - 'A' + 1)
  }
  return n - 1
}

/** A worksheet's rows as text: shared strings, inline strings, numbers and formula results; gaps become "" cells. */
internal fun xlsxSheetRows(sheetXml: String, sharedStrings: List<String>): List<List<String>> {
  data class Cell(val col: Int, val text: String)

  val rows = sortedMapOf<Int, MutableList<Cell>>()
  val rowRe = Regex("<row(?:\\s[^>]*)?>.*?</row>|<row(?:\\s[^>]*)?/>", RegexOption.DOT_MATCHES_ALL)
  val cellRe = Regex("<c(?:\\s[^>]*)?>.*?</c>|<c(?:\\s[^>]*)?/>", RegexOption.DOT_MATCHES_ALL)
  for (row in rowRe.findAll(sheetXml)) {
    val n = Regex("r=\"(\\d+)\"").find(row.value)?.groupValues?.get(1)?.toIntOrNull() ?: (rows.size + 1)
    if (n !in 1..100000) fail(tr("read.large"))
    val cells = rows.getOrPut(n) { mutableListOf() }
    for (cell in cellRe.findAll(row.value)) {
      val c = cell.value
      val ref = Regex("r=\"([A-Z]+)\\d+\"").find(c)?.groupValues?.get(1)
      val type = Regex("t=\"(\\w+)\"").find(c)?.groupValues?.get(1)
      val text = when (type) {
        "inlineStr" -> Regex("<t(?:\\s[^>]*)?>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(c)
          .joinToString("") { xmlUnescape(it.groupValues[1]) }
        "b" -> if (Regex("<v>(.*?)</v>").find(c)?.groupValues?.get(1) == "1") "TRUE" else "FALSE"
        else -> {
          val v = Regex("<v(?:\\s[^>]*)?>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(c)?.groupValues?.get(1)
          if (v == null) "" else if (type == "s") sharedStrings.getOrNull(v.trim().toIntOrNull() ?: -1).orEmpty() else xmlUnescape(v)
        }
      }
      if (ref != null && ref.length > 3) fail(tr("read.large"))
      val col = if (ref != null) columnOf(ref) else cells.size
      if (col !in 0..16383) fail(tr("read.large"))
      cells.add(Cell(col, text))
    }
  }
  if (rows.isEmpty()) return emptyList()
  var budget = 1000000
  return (1..rows.keys.last()).map { n ->
    val line = rows[n] ?: return@map emptyList<String>() // a missing row stays missing, like the sheet shows it
    val byCol = line.associate { it.col to it.text }
    val width = (byCol.keys.maxOrNull() ?: -1) + 1
    budget -= width
    if (budget < 0) fail(tr("read.large"))
    val full = (0 until width).map { byCol[it] ?: "" }
    full.dropLastWhile { it.isEmpty() } // Excel's trailing blanks carry nothing: don't hand them on
  }
}

/** The presentation's slide size in points. */
internal fun pptxSlideSize(presentationXml: String): Pair<Float, Float> {
  val m = Regex("<p:sldSz\\s+cx=\"(\\d+)\"\\s+cy=\"(\\d+)\"").find(presentationXml)
    ?: fail("This PowerPoint file has no slide size we can read.")
  return m.groupValues[1].toFloat() / EMU_PT to m.groupValues[2].toFloat() / EMU_PT
}

/** One text box or picture on a slide, positioned in points. A group's children are not followed. */
internal class PptxShape(val x: Float, val y: Float, val w: Float, val h: Float, val text: String?, val imageRel: String?)

internal fun pptxSlideShapes(slideXml: String): List<PptxShape> {
  val shapes = mutableListOf<PptxShape>()
  val block = Regex("<p:(sp|pic)(?:\\s[^>]*)?>.*?</p:\\1>", RegexOption.DOT_MATCHES_ALL)
  for (m in block.findAll(slideXml)) {
    val b = m.value
    val off = Regex("<a:off\\s+x=\"(-?\\d+)\"\\s+y=\"(-?\\d+)\"").find(b)
    val ext = Regex("<a:ext\\s+cx=\"(\\d+)\"\\s+cy=\"(\\d+)\"").find(b)
    val x = (off?.groupValues?.get(1)?.toFloatOrNull() ?: 0f) / EMU_PT
    val y = (off?.groupValues?.get(2)?.toFloatOrNull() ?: 0f) / EMU_PT
    val w = (ext?.groupValues?.get(1)?.toFloatOrNull() ?: 0f) / EMU_PT
    val h = (ext?.groupValues?.get(2)?.toFloatOrNull() ?: 0f) / EMU_PT
    if (m.groupValues[1] == "pic") {
      val rel = Regex("<a:blip[^>]*r:embed=\"([^\"]+)\"").find(b)?.groupValues?.get(1) ?: continue
      shapes.add(PptxShape(x, y, w, h, null, rel))
    } else {
      val text = Regex("<a:p(?:\\s[^>]*)?>(.*?)</a:p>", RegexOption.DOT_MATCHES_ALL).findAll(b)
        .map { p -> Regex("<a:t(?:\\s[^>]*)?>(.*?)</a:t>", RegexOption.DOT_MATCHES_ALL).findAll(p.groupValues[1]).joinToString("") { xmlUnescape(it.groupValues[1]) } }
        .filter { it.isNotEmpty() }.joinToString("\n")
      shapes.add(PptxShape(x, y, w, h, text.ifEmpty { null }, null))
    }
  }
  return shapes
}

/** A relationship's Target exactly as the file states it (often "../media/..."). */
internal fun relsTarget(relsXml: String, rid: String): String? =
  Regex("<Relationship[^>]*Id=\"$rid\"[^>]*>").find(relsXml)?.value?.let { Regex("Target=\"([^\"]+)\"").find(it)?.groupValues?.get(1) }

/** Long-image layout: every page scaled to one width, the widest page's width capped at `cap` px. */
internal fun longImageLayout(pages: List<Pair<Int, Int>>, cap: Int): List<Pair<Int, Int>> {
  if (pages.isEmpty()) return emptyList()
  val target = minOf(pages.maxOf { it.first }, cap)
  return pages.map { (w, h) -> target to ((h.toLong() * target / w).toInt().coerceAtLeast(1)) }
}

// ── Markdown ────────────────────────────────────────────────────────────────

/** One rendered markdown block: its plain text, font size in points and weight. */
internal class MdBlock(val text: String, val size: Float, val bold: Boolean) {
  override fun equals(other: Any?) = other is MdBlock && other.text == text && other.size == size && other.bold == bold
  override fun hashCode() = text.hashCode() * 31 + size.hashCode()
  override fun toString() = "MdBlock($text, $size, $bold)"
}

/** A markdown document's blocks in order: headings, list items, code lines and paragraphs. Inline markup is stripped. */
internal fun mdBlocks(md: String): List<MdBlock> {
  if (md.isBlank()) fail("This file has no readable Markdown text.")
  val blocks = mutableListOf<MdBlock>()
  var inCode = false
  for (raw in md.lines()) {
    val line = raw.trimEnd()
    if (line.trim().startsWith("```")) { inCode = !inCode; continue }
    if (inCode) {
      blocks.add(MdBlock(line, 9.5f, false))
      continue
    }
    val t = line.trim()
    when {
      t.isEmpty() -> {}
      t.startsWith("#") -> {
        val level = t.takeWhile { it == '#' }.length.coerceIn(1, 4)
        blocks.add(MdBlock(mdInline(t.dropWhile { it == '#' }.trim()), (24f - (level - 1) * 4f), true))
      }
      t.startsWith("- ") || t.startsWith("* ") || t.startsWith("+ ") -> blocks.add(MdBlock("• " + mdInline(t.drop(2).trim()), 11f, false))
      Regex("""^\d+[.)]\s""").containsMatchIn(t) -> blocks.add(MdBlock(mdInline(t), 11f, false))
      t.startsWith(">") -> blocks.add(MdBlock(mdInline(t.trimStart('>', ' ')).let { "    $it" }, 11f, false))
      else -> blocks.add(MdBlock(mdInline(t), 11f, false))
    }
  }
  if (blocks.isEmpty()) fail("This file has no readable Markdown text.")
  return blocks
}

/** Strips markdown inline markup: bold, italics, code spans, images and links (link text kept). */
internal fun mdInline(s: String): String = s
  .replace(Regex("""!\[([^\]]*)]\([^)]*\)"""), "$1")
  .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
  .replace(Regex("""\*\*([^*]+)\*\*|__([^_]+)__"""), "$1$2")
  .replace(Regex("""\*([^*]+)\*|_([^_]+)_"""), "$1$2")
  .replace(Regex("`([^`]+)`"), "$1")
  .replace(Regex("""~~([^~]+)~~"""), "$1")
