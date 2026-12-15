package com.tscanner

import java.io.File
import java.io.StringReader
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

internal sealed interface OfficeItem {
  class Text(val text: String) : OfficeItem
  class Picture(val bytes: ByteArray) : OfficeItem
  class Table(val rows: List<List<String>>) : OfficeItem
}

// Read only preview parts, with a decompressed size limit even for highly compressed documents.
internal fun previewParts(file: File): Map<String, ByteArray> = ZipFile(file).use { zip ->
  val wanted = Regex("word/(document.xml|_rels/document.xml.rels|media/.*)|ppt/(presentation.xml|_rels/presentation.xml.rels|slides/.*|media/.*)|xl/(workbook.xml|_rels/workbook.xml.rels|styles.xml|sharedStrings.xml|worksheets/sheet[0-9]+.xml)")
  val parts = mutableMapOf<String, ByteArray>()
  var remaining = 48L * 1024 * 1024
  for (entry in zip.entries()) {
    if (entry.isDirectory || !wanted.matches(entry.name)) continue
    if (entry.size !in 0..remaining || parts.size >= 4096) fail(tr("read.large"))
    remaining -= entry.size
    val bytes = ByteArray(entry.size.toInt())
    zip.getInputStream(entry).use { input ->
      java.io.DataInputStream(input).readFully(bytes)
      if (input.read() != -1) fail(tr("read.error"))
    }
    parts[entry.name] = bytes
  }
  parts
}

internal fun parsePart(xml: String, handler: DefaultHandler) {
  if (xml.contains("<!DOCTYPE", ignoreCase = true)) fail(tr("read.error"))
  SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
    .parse(InputSource(StringReader(xml.removePrefix("\uFEFF"))), handler)
}

internal fun relationships(xml: String, folder: String): Map<String, String> {
  val result = mutableMapOf<String, String>()
  parsePart(xml, object : DefaultHandler() {
    override fun startElement(uri: String, local: String, q: String, attrs: Attributes) {
      if (local != "Relationship" || attrs.getValue("TargetMode") == "External") return
      val id = attrs.getValue("Id") ?: return
      val target = attrs.getValue("Target") ?: return
      result[id] = if (target.startsWith('/')) target.drop(1) else File(folder, target).normalize().invariantSeparatorsPath
    }
  })
  return result
}

internal fun orderedParts(xml: String, rels: Map<String, String>, tag: String): List<Pair<String, String>> {
  val result = mutableListOf<Pair<String, String>>()
  parsePart(xml, object : DefaultHandler() {
    override fun startElement(uri: String, local: String, q: String, attrs: Attributes) {
      if (local != tag) return
      val path = rels[attrs.getValue("r:id")] ?: return
      result.add((attrs.getValue("name") ?: "") to path)
    }
  })
  return result.distinctBy { it.second }
}

// Word and DrawingML both use paragraphs, text runs, tables and embedded images.
internal fun documentBlocks(xml: String, rels: Map<String, String>, parts: Map<String, ByteArray>): List<OfficeItem> {
  val items = mutableListOf<OfficeItem>()
  val text = StringBuilder()
  var depth = 0
  var capture = false
  var rows = mutableListOf<List<String>>()
  var row = mutableListOf<String>()
  fun flush() {
    if (text.isNotBlank()) items.add(OfficeItem.Text(text.toString()))
    text.clear()
  }
  parsePart(xml, object : DefaultHandler() {
    override fun startElement(uri: String, local: String, q: String, attrs: Attributes) {
      when (local) {
        "tbl" -> { if (depth == 0) flush(); depth++ }
        "t" -> capture = true
        "tab" -> text.append('\t')
        "br" -> text.append('\n')
        "blip" -> {
          val target = rels[attrs.getValue("r:embed")] ?: return
          val image = parts[target] ?: return
          if (depth == 0) flush()
          items.add(OfficeItem.Picture(image))
        }
      }
    }
    override fun characters(chars: CharArray, start: Int, length: Int) {
      if (capture) text.append(chars, start, length)
    }
    override fun endElement(uri: String, local: String, q: String) {
      when (local) {
        "t" -> capture = false
        "p" -> if (depth == 0) flush() else text.append('\n')
        "tc" -> if (depth == 1) {
          if (row.size >= 256 || rows.size >= 5000) fail(tr("read.large"))
          row.add(text.toString().trimEnd())
          text.clear()
        }
        "tr" -> if (depth == 1) { rows.add(row); row = mutableListOf() }
        "tbl" -> if (--depth == 0) { items.add(OfficeItem.Table(rows)); rows = mutableListOf() }
      }
    }
  })
  flush()
  return items
}
