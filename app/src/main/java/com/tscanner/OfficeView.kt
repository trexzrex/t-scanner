package com.tscanner

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// A reader for the text-ish outputs the app itself produces: plain .txt notes, Word documents,
// PowerPoint slides and Excel sheets. Word shows paragraphs and pictures; slides show their images.

private sealed interface OfficeItem {
  class Text(val text: String) : OfficeItem
  class Picture(val jpeg: ByteArray) : OfficeItem
}

private sealed interface OfficeContent {
  class Plain(val text: String) : OfficeContent
  class Doc(val items: List<OfficeItem>) : OfficeContent
  class Slides(val pages: List<ByteArray>) : OfficeContent
  class Book(val sheets: List<Pair<String, List<List<String>>>>) : OfficeContent
}

/** A rels file's relationship id → target path, relative to the rels owner's folder. */
private fun relTargets(relsXml: String, ownerDir: String): Map<String, String> =
  Regex("<Relationship[^>]*Id=\"([^\"]+)\"[^>]*Target=\"([^\"]+)\"[^>]*/?>").findAll(relsXml)
    .associate { it.groupValues[1] to it.groupValues[2] }
    .mapValues { (_, target) ->
      // Targets like "../media/image1.jpeg" resolve against the owner part's folder.
      val clean = target.removePrefix("/")
      if (clean.startsWith("..")) File(ownerDir, clean).normalize().path.replace('\\', '/')
      else if (ownerDir.isEmpty()) clean else "$ownerDir/$clean"
    }

private fun officeContent(path: String, name: String): OfficeContent {
  val ext = name.substringAfterLast('.', "").lowercase()
  val bytes = File(pathOf(path)).readBytes()
  return when (ext) {
    "txt" -> OfficeContent.Plain(bytes.toString(Charsets.UTF_8))
    "docx" -> {
      val parts = unzipBytes(bytes)
      val rels = parts["word/_rels/document.xml.rels"]?.toString(Charsets.UTF_8)?.let { relTargets(it, "word") } ?: emptyMap()
      val xml = parts["word/document.xml"]?.toString(Charsets.UTF_8) ?: ""
      val items = mutableListOf<OfficeItem>()
      val block = Regex("<w:p(?:\\s[^>]*)?>.*?</w:p>|<w:p(?:\\s[^>]*)?/>", RegexOption.DOT_MATCHES_ALL)
      for (m in block.findAll(xml)) {
        val p = m.value
        // A picture paragraph shows its image; a text paragraph keeps its words.
        val embed = Regex("r:embed=\"([^\"]+)\"").findAll(p).mapNotNull { rels[it.groupValues[1]] }
          .firstOrNull { target -> parts[target] is ByteArray }
        if (embed != null) {
          items.add(OfficeItem.Picture(parts[embed] ?: continue))
          continue
        }
        val text = Regex("<w:t(?:\\s[^>]*)?>(.*?)</w:t>", RegexOption.DOT_MATCHES_ALL).findAll(p)
          .joinToString("") { xmlUnescape(it.groupValues[1]) }
          .replace(Regex("<[^>]*>"), "")
        if (text.isNotBlank()) items.add(OfficeItem.Text(text))
      }
      if (items.isEmpty()) fail("This document has no readable text.")
      OfficeContent.Doc(items)
    }
    "pptx" -> {
      val parts = unzipBytes(bytes)
      val slideNumbers = parts.keys.mapNotNull { key ->
        Regex("""^ppt/slides/slide(\d+)\.xml$""").find(key)?.groupValues?.get(1)?.toIntOrNull()
      }.sorted()
      val pages = slideNumbers.mapNotNull { n ->
        val rels = parts["ppt/slides/_rels/slide$n.xml.rels"]?.toString(Charsets.UTF_8)?.let { relTargets(it, "ppt/slides") } ?: return@mapNotNull null
        val image = rels.values.firstOrNull { it.startsWith("ppt/media/") } ?: return@mapNotNull null
        parts[image]
      }
      if (pages.isEmpty()) fail("This presentation has no readable slides.")
      OfficeContent.Slides(pages)
    }
    "xlsx" -> {
      val parts = unzipBytes(bytes)
      val shared = parts["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8)?.takeIf { it.isNotEmpty() }?.let(::xlsxSharedStrings) ?: emptyList()
      val sheets = parts.keys.filter { it.matches(Regex("xl/worksheets/sheet\\d+\\.xml")) }.sortedBy { it }.mapIndexed { i, key ->
        val rows = xlsxSheetRows(parts[key]?.toString(Charsets.UTF_8) ?: "", shared)
        "Sheet ${i + 1}" to rows
      }.filter { it.second.isNotEmpty() }
      if (sheets.isEmpty()) fail("This sheet has no readable cells.")
      OfficeContent.Book(sheets)
    }
    else -> fail("This build renders .txt, .docx, .pptx and .xlsx files.")
  }
}

@Composable
private fun JpegImage(jpeg: ByteArray, modifier: Modifier) {
  val bmp = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)?.asImageBitmap() }
  if (bmp != null) Image(bmp, null, modifier, contentScale = ContentScale.FillWidth)
  else Box(modifier.background(Color(0xFFEDEDED)))
}

@Composable
fun OfficeViewScreen(path: String, name: String) {
  val nav = LocalNav.current
  DarkSurfaceBars()
  var content by remember { mutableStateOf<OfficeContent?>(null) }
  var failure by remember { mutableStateOf("") }
  LaunchedEffect(path) {
    try {
      content = withContext(Dispatchers.IO) { officeContent(path, name) }
    } catch (e: UserError) {
      failure = e.message ?: "This file can't be shown."
    } catch (_: Exception) {
      failure = "This file can't be shown."
    }
  }

  Column(Modifier.fillMaxSize().background(c.page).statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Tap(I.arrowLeft, "Back", onClick = { nav.back() })
      T(stem(name), Type.bold.copy(fontSize = 16.sp), c.ink, Modifier.weight(1f), maxLines = 1)
      T(name.substringAfterLast('.', "").uppercase(), Type.label, c.sub, Modifier.padding(end = 16.dp))
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      val read = content
      when {
        failure.isNotEmpty() -> T(failure, Type.med, c.sub, Modifier.align(Alignment.Center).padding(30.dp), align = TextAlign.Center)
        read == null -> Box(Modifier.align(Alignment.Center)) { Spinner(c.ink) }
        read is OfficeContent.Plain -> SelectionContainer(
          Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
        ) { T(read.text.ifBlank { "(empty file)" }, Type.med.copy(fontSize = 15.sp), c.ink) }
        read is OfficeContent.Doc -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          itemsIndexed(read.items) { _, item ->
            when (item) {
              is OfficeItem.Text -> SelectionContainer { T(item.text, Type.med.copy(fontSize = 15.sp), c.ink) }
              is OfficeItem.Picture -> JpegImage(item.jpeg, Modifier.fillMaxWidth().heightIn(max = 520.dp))
            }
          }
        }
        read is OfficeContent.Slides -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          itemsIndexed(read.pages) { i, jpeg ->
            Column {
              T("Slide ${i + 1}", Type.label, c.sub, Modifier.padding(bottom = 5.dp))
              JpegImage(jpeg, Modifier.fillMaxWidth())
            }
          }
        }
        read is OfficeContent.Book -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
          read.sheets.forEach { (title, rows) ->
            item(key = "$title-head") { T(title, Type.bold.copy(fontSize = 13.sp), c.sub, Modifier.padding(start = 22.dp, top = 12.dp, bottom = 6.dp)) }
            itemsIndexed(rows, key = { ri, _ -> "$title-$ri" }) { ri, row ->
              Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 1.dp)) {
                row.forEach { cell ->
                  Box(Modifier.width(108.dp).padding(horizontal = 4.dp, vertical = 5.dp)) {
                    T(cell, if (ri == 0) Type.bold.copy(fontSize = 13.5.sp) else Type.med.copy(fontSize = 13.5.sp), c.ink, maxLines = 3)
                  }
                }
              }
            }
          }
        }
      }
    }
    Spacer(Modifier.size(4.dp))
  }
}
