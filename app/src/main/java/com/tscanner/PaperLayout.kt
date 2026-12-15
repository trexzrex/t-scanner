package com.tscanner

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

// All coordinates are points. Only the final drawing transform knows the screen width.
internal data class PaperStyle(val size: Float = 11f, val bold: Boolean = false, val italic: Boolean = false,
  val align: String = "left", val serif: Boolean = false, val fill: Int? = null, val color: Int = -16777216)
internal data class PaperLine(val text: String, val x: Float, val y: Float, val style: PaperStyle)
internal data class PaperBox(val x: Float, val y: Float, val w: Float, val h: Float, val fill: Int? = null, val image: ByteArray? = null)
internal class PaperPage(val width: Float, var height: Float, val title: String = "") {
  val words = mutableListOf<PaperLine>()
  val boxes = mutableListOf<PaperBox>()
}

internal class PaperMetrics(val measure: (String, PaperStyle) -> Float = { text, s -> text.length * s.size * .52f }) {
  private var budget = 4000000
  fun lines(text: String, style: PaperStyle, width: Float): List<String> {
    budget -= text.length + 1
    if (budget < 0) fail(tr("read.large"))
    val result = mutableListOf<String>()
    for (line in text.split('\n')) {
      var start = 0
      if (line.isEmpty()) result.add("")
      while (start < line.length) {
        var lo = start + 1
        var hi = minOf(start + 2048, line.length)
        while (lo < hi) {
          val mid = (lo + hi + 1) / 2
          if (measure(line.substring(start, mid), style) <= width) lo = mid else hi = mid - 1
        }
        if (lo < line.length && !line[lo].isWhitespace()) {
          val space = line.substring(start, lo).lastIndexOf(' ')
          if (space > 0) lo = start + space
        }
        if (lo < line.length && line[lo].isLowSurrogate()) lo++
        result.add(line.substring(start, lo).trimEnd())
        if (result.size > 20000) fail(tr("read.large"))
        start = lo
        while (start < line.length && line[start] == ' ') start++
      }
    }
    return result
  }

  fun place(page: PaperPage, text: String, s: PaperStyle, x: Float, y: Float, width: Float) {
    if (text.isEmpty()) return
    val extra = (width - measure(text, s)).coerceAtLeast(0f)
    val offset = when (s.align) { "center", "centerContinuous" -> extra / 2; "right", "end" -> extra; else -> 0f }
    page.words.add(PaperLine(text, x + offset, y + s.size, s))
  }
}

internal fun Attributes.attr(key: String): String? = getValue(key) ?: getValue("w:$key")
internal fun Attributes.num(key: String, default: Float) = attr(key)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: default
internal fun paperColor(rgb: String?) = rgb?.takeIf { it.length == 6 || it.length == 8 }?.takeLast(6)?.toIntOrNull(16)?.or(-16777216)

private class Paragraph {
  val text = StringBuilder()
  var style = PaperStyle(12f, serif = true)
  var left = 0f
  var right = 0f
  var first = 0f
  var before = 0f
  var after = 4f
  var leading = 1.24f
  val tabs = mutableListOf<Float>()
  var image: ByteArray? = null
  var w = 240f
  var h = 150f
  var span = 1
}

internal fun paperWord(xml: String, rels: Map<String, String>, parts: Map<String, ByteArray>, metrics: PaperMetrics): List<PaperPage> {
  var width = 595f
  var height = 842f
  var left = 72f
  var right = 72f
  var top = 72f
  var bottom = 72f
  val blocks = mutableListOf<Pair<List<Paragraph>, List<Float>>>()
  parsePart(xml, object : DefaultHandler() {
    var p = Paragraph()
    var inText = false
    var cell = false
    var grid = mutableListOf<Float>()
    var row = mutableListOf<Paragraph>()
    override fun startElement(uri: String, local: String, q: String, a: Attributes) {
      val v = a.attr("val")
      val enabled = v != "0" && v != "false"
      when (local) {
        "pgSz" -> { width = (a.num("w",11900f)/20).coerceIn(180f,2400f); height = (a.num("h",16840f)/20).coerceIn(180f,3000f) }
        "pgMar" -> { left = a.num("left",1440f)/20; right = a.num("right",1440f)/20; top = a.num("top",1440f)/20; bottom = a.num("bottom",1440f)/20 }
        "tbl" -> grid = mutableListOf()
        "gridCol" -> grid.add(a.num("w",1440f).coerceIn(1f,50000f))
        "tr" -> row = mutableListOf()
        "tc" -> { cell = true; p = Paragraph() }
        "gridSpan" -> p.span = (v?.toIntOrNull() ?: 1).coerceIn(1,256)
        "p" -> if (!cell) p = Paragraph() else if (p.text.isNotEmpty()) p.text.append('\n')
        "jc" -> p.style = p.style.copy(align = v ?: "left")
        "ind" -> { p.left = a.num("left",a.num("start",0f))/20; p.right = a.num("right",0f)/20; p.first = (a.num("firstLine",0f)-a.num("hanging",0f))/20 }
        "spacing" -> { p.before = a.num("before",0f)/20; p.after = a.num("after",0f)/20; p.leading = (a.num("line",240f)/200).coerceIn(1.15f,3f) }
        "sz" -> p.style = p.style.copy(size = (a.num("val",24f)/2).coerceIn(5f,72f))
        "rFonts" -> a.attr("ascii")?.let { p.style = p.style.copy(serif = it.contains("Times") || it.contains("Cambria")) }
        "b" -> if (p.text.isBlank()) p.style = p.style.copy(bold = enabled)
        "i" -> if (p.text.isBlank()) p.style = p.style.copy(italic = enabled)
        "color" -> paperColor(v)?.let { p.style = p.style.copy(color = it) }
        "tab" -> if (a.attr("pos") != null) p.tabs.add(a.num("pos",0f)/20) else p.text.append('\t')
        "br", "cr" -> p.text.append(if (a.attr("type") == "page") '\u000c' else '\n')
        "pageBreakBefore" -> if (enabled && blocks.isNotEmpty()) p.text.append('\u000c')
        "t" -> inText = true
        "extent" -> { p.w = (a.num("cx",3048000f)/12700).coerceIn(1f,5000f); p.h = (a.num("cy",1905000f)/12700).coerceIn(1f,5000f) }
        "blip" -> p.image = rels[a.getValue("r:embed")]?.let(parts::get)
      }
    }
    override fun characters(ch: CharArray, start: Int, length: Int) { if (inText) p.text.append(ch,start,length) }
    override fun endElement(uri: String, local: String, q: String) {
      when (local) {
        "t" -> inText = false
        "p" -> if (!cell) blocks.add(listOf(p) to emptyList())
        "tc" -> { row.add(p); cell = false }
        "tr" -> if (row.isNotEmpty()) blocks.add(row to grid.ifEmpty { listOf(1f) })
      }
      if (blocks.size > 50000 || row.size > 256) fail(tr("read.large"))
    }
  })
  left = left.coerceIn(0f,width/3); right = right.coerceIn(0f,width/3)
  top = top.coerceIn(0f,height/3); bottom = bottom.coerceIn(0f,height/3)
  val body = width - left - right
  val pages = mutableListOf(PaperPage(width,height))
  var y = top
  fun next() {
    if (pages.size >= 3000) fail(tr("read.large"))
    pages.add(PaperPage(width,height)); y = top
  }
  fun room(h: Float) { if (y > top && y + h > height - bottom) next() }
  for ((row, grid) in blocks) {
    if (grid.isNotEmpty()) {
      val count = row.sumOf { it.span }
      val units = if (grid.size == count) grid else List(count) { 1f }
      val scale = body / units.sum()
      var col = 0
      val widths = row.map { cell -> units.subList(col,col+cell.span).sum().times(scale).also { col += cell.span } }
      val lines = row.mapIndexed { i, cell -> metrics.lines(cell.text.toString(),cell.style,widths[i]-6) }
      val h = row.indices.maxOf { lines[it].size * row[it].style.size * 1.25f } + 6
      room(h)
      pages.last().height = maxOf(pages.last().height,y+h+bottom)
      var x = left
      row.forEachIndexed { i, cell ->
        pages.last().boxes.add(PaperBox(x,y,widths[i],h))
        lines[i].forEachIndexed { j, text -> metrics.place(pages.last(),text,cell.style,x+3,y+3+j*cell.style.size*1.25f,widths[i]-6) }
        x += widths[i]
      }
      y += h
      continue
    }
    val p = row.single()
    val s = p.style
    val step = s.size * p.leading
    y += p.before.coerceIn(0f,height/3)
    p.image?.let { image ->
      val scale = minOf(1f,body/p.w,(height-top-bottom)/p.h)
      room(p.h*scale)
      pages.last().boxes.add(PaperBox(left + if (s.align == "center") (body-p.w*scale)/2 else 0f,y,p.w*scale,p.h*scale,image=image))
      y += p.h*scale
    }
    var first = true
    p.text.toString().split('\u000c').forEachIndexed { index, part ->
      if (index > 0) next()
      if (part.isEmpty() && (p.image != null || p.text.isNotEmpty())) return@forEachIndexed
      for (line in part.split('\n')) {
        var x = (p.left + if (first) p.first else 0f).coerceIn(-left,body*.9f)
        first = false
        for ((i,segment) in line.split('\t').withIndex()) {
          if (i > 0) x = p.tabs.firstOrNull { it > x } ?: ((x/36).toInt()+1)*36f
          if (x >= body-5) { y += step; x = 0f }
          val available = (body-x-p.right.coerceIn(0f,body/2)).coerceAtLeast(5f)
          metrics.lines(segment,s,available).forEachIndexed { n, text ->
            if (n > 0) { y += step; x = p.left.coerceIn(0f,body*.9f) }
            room(step)
            metrics.place(pages.last(),text,s,left+x,y,available)
            x += metrics.measure(text,s)
          }
        }
        y += step
      }
    }
    y += p.after.coerceIn(0f,height/3)
  }
  return pages
}
