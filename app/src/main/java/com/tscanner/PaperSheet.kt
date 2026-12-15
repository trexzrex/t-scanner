package com.tscanner

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

internal fun sheetStyles(xml: String): List<PaperStyle> {
  val fonts = mutableListOf<PaperStyle>()
  val fills = mutableListOf<Int?>()
  val styles = mutableListOf<PaperStyle>()
  parsePart(xml, object : DefaultHandler() {
    var cell = false
    var style = PaperStyle()
    var fill: Int? = null
    override fun startElement(uri: String, local: String, q: String, a: Attributes) {
      when (local) {
        "font" -> style = PaperStyle()
        "sz" -> style = style.copy(size = a.num("val",11f).coerceIn(5f,72f))
        "b" -> style = style.copy(bold = a.attr("val") != "0")
        "i" -> style = style.copy(italic = true)
        "color" -> style = style.copy(color = paperColor(a.attr("rgb")) ?: -16777216)
        "fill" -> fill = null
        "fgColor" -> fill = paperColor(a.attr("rgb"))
        "cellXfs" -> cell = true
        "xf" -> if (cell) style = (fonts.getOrNull(a.num("fontId",0f).toInt()) ?: PaperStyle()).copy(fill = fills.getOrNull(a.num("fillId",0f).toInt()))
        "alignment" -> style = style.copy(align = a.attr("horizontal") ?: "left")
      }
    }
    override fun endElement(uri: String, local: String, q: String) {
      when (local) {
        "font" -> fonts.add(style)
        "fill" -> fills.add(fill)
        "xf" -> if (cell) styles.add(style)
        "cellXfs" -> cell = false
      }
    }
  })
  return styles
}

internal fun paperSheet(title: String, xml: String, shared: List<String>, styles: List<PaperStyle>, metrics: PaperMetrics): List<PaperPage> {
  data class Cell(val text: String, val style: PaperStyle)
  data class Span(val lastRow: Int, val lastCol: Int)
  val cells = mutableMapOf<Int,Cell>()
  val merges = mutableMapOf<Int,Span>()
  val widths = FloatArray(256) { 48f }
  val heights = mutableMapOf<Int,Float>()
  var defaultHeight = 15f
  var rows = 0
  var cols = 0
  var landscape = false
  fun address(r: Int, c: Int): Int {
    if (r !in 0..99999 || c !in 0..255) fail(tr("read.large"))
    rows = maxOf(rows,r+1); cols = maxOf(cols,c+1)
    if (rows*cols > 250000) fail(tr("read.large"))
    return r*256+c
  }
  parsePart(xml, object : DefaultHandler() {
    var r = -1
    var col = -1
    var type = ""
    var style = PaperStyle()
    var reading = false
    val value = StringBuilder()
    override fun startElement(uri: String, local: String, q: String, a: Attributes) {
      when (local) {
        "sheetFormatPr" -> {
          defaultHeight = a.num("defaultRowHeight",15f).coerceIn(5f,500f)
          a.attr("defaultColWidth")?.let { widths.fill((a.num("defaultColWidth",8f)*5.25f+4).coerceIn(8f,1400f)) }
        }
        "pageSetup" -> landscape = a.attr("orientation") == "landscape"
        "col" -> {
          val w = if (a.attr("hidden") == "1") 0f else (a.num("width",8.43f)*5.25f+4).coerceIn(8f,1400f)
          for (i in a.num("min",1f).toInt().coerceAtLeast(1)..a.num("max",1f).toInt().coerceAtMost(256)) widths[i-1] = w
        }
        "row" -> {
          r = (a.attr("r")?.toIntOrNull() ?: (r+2))-1; col = -1
          heights[r] = if (a.attr("hidden") == "1") 0f else a.num("ht",defaultHeight).coerceIn(5f,500f)
        }
        "c" -> {
          col = a.attr("r")?.let(::columnOf) ?: (col+1)
          type = a.attr("t").orEmpty(); value.clear()
          style = styles.getOrNull(a.num("s",0f).toInt()) ?: PaperStyle()
        }
        "v", "t" -> reading = true
        "mergeCell" -> {
          val ref = a.attr("ref")?.split(':') ?: return
          fun index(s: String) = address((s.dropWhile { it in 'A'..'Z' }.toIntOrNull() ?: 0)-1,columnOf(s))
          val start = index(ref.first()); val end = index(ref.last())
          if (end/256 >= start/256 && end%256 >= start%256) merges[start] = Span(end/256,end%256)
        }
      }
    }
    override fun characters(ch: CharArray, start: Int, length: Int) { if (reading) value.append(ch,start,length) }
    override fun endElement(uri: String, local: String, q: String) {
      when (local) {
        "v", "t" -> reading = false
        "c" -> {
          val raw = value.toString()
          val text = when (type) {
            "s" -> shared.getOrNull(raw.trim().toIntOrNull() ?: -1).orEmpty()
            "b" -> if (raw == "1") "TRUE" else "FALSE"
            else -> raw
          }
          if (text.isNotEmpty() || style.fill != null) cells[address(r,col)] = Cell(text,style)
        }
      }
    }
  })
  val x = FloatArray(cols+1) { 28f }
  for (i in 0 until cols) x[i+1] = x[i]+widths[i]
  val wide = landscape || x.last()+28 > 595
  val width = maxOf(if (wide) 842f else 595f,x.last()+28)
  val height = if (wide) 595f else 842f
  val rowHeight = FloatArray(rows) { heights[it] ?: defaultHeight }
  val groupEnd = IntArray(rows) { it }
  val covered = BooleanArray(rows*256)
  var budget = 250000
  for ((key,end) in merges) {
    groupEnd[key/256] = maxOf(groupEnd[key/256],end.lastRow)
    for (i in key/256..end.lastRow) for (j in key%256..end.lastCol) {
      if (--budget < 0) fail(tr("read.large"))
      if (i*256+j != key) covered[i*256+j] = true
    }
  }
  val lines = mutableMapOf<Int,List<String>>()
  for ((key,cell) in cells) {
    val r = key/256; val c = key%256
    if (covered[key] || rowHeight[r] == 0f || widths[c] == 0f) continue
    val end = merges[key] ?: Span(r,c)
    val text = metrics.lines(cell.text,cell.style,x[end.lastCol+1]-x[c]-4)
    lines[key] = text
    var needed = text.size * cell.style.size * 1.18f + 2
    for (i in r until end.lastRow) needed -= rowHeight[i]
    rowHeight[end.lastRow] = maxOf(rowHeight[end.lastRow],needed)
  }
  val pages = mutableListOf(PaperPage(width,height,title))
  var y = 32f
  var last = -1
  for (r in 0 until rows) {
    if (r > last) {
      last = r
      var h = 0f
      var i = r
      while (i <= last) { last = maxOf(last,groupEnd[i]); h += rowHeight[i++] }
      if (y > 32 && y+h > height-28) { pages.add(PaperPage(width,height,title)); y = 32f }
      pages.last().height = maxOf(height,y+h+28)
    }
    if (rowHeight[r] == 0f) continue
    for (c in 0 until cols) {
      val key = r*256+c
      if (covered[key] || widths[c] == 0f) continue
      val end = merges[key] ?: Span(r,c)
      val w = x[end.lastCol+1]-x[c]
      var h = 0f
      for (i in r..end.lastRow) h += rowHeight[i]
      val style = cells[key]?.style ?: PaperStyle()
      pages.last().boxes.add(PaperBox(x[c],y,w,h,style.fill))
      val text = lines[key] ?: continue
      val step = style.size*1.18f
      text.forEachIndexed { i,line -> metrics.place(pages.last(),line,style,x[c]+2,y+(h-text.size*step)/2+i*step,w-4) }
    }
    y += rowHeight[r]
  }
  return pages
}
