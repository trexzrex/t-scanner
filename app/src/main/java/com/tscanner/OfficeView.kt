package com.tscanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal sealed interface OfficeContent {
  class Plain(val text: String) : OfficeContent
  class Doc(val items: List<OfficeItem>) : OfficeContent
  class Slides(val pages: List<List<OfficeItem>>) : OfficeContent
  class Book(val sheets: List<Pair<String, List<List<String>>>>) : OfficeContent
  class Pdf(val count: Int) : OfficeContent
}

internal fun officeContent(path: String, name: String): OfficeContent {
  val file = File(pathOf(path))
  val ext = name.substringAfterLast('.', "").lowercase()
  if (ext == "pdf") return OfficeContent.Pdf(previewPageCount(path))
  if (ext == "txt") {
    if (file.length() > 4 * 1024 * 1024) fail(tr("read.large"))
    return OfficeContent.Plain(file.readText().removePrefix("\uFEFF"))
  }
  val parts = previewParts(file)
  fun xml(key: String) = parts[key]?.toString(Charsets.UTF_8) ?: fail(tr("read.error"))
  fun rels(key: String, base: String) = if (key in parts) relationships(xml(key), base) else emptyMap()
  fun ordered(main: String, base: String, tag: String, fallback: Regex): List<Pair<String, String>> {
    if ("$base/$main.xml" in parts) {
      val order = orderedParts(xml("$base/$main.xml"), rels("$base/_rels/$main.xml.rels", base), tag)
      if (order.isNotEmpty()) return order
    }
    return parts.keys.mapNotNull { key -> fallback.matchEntire(key)?.groupValues?.get(1)?.toIntOrNull()?.let { it to key } }
      .sortedBy { it.first }.map { "Sheet ${it.first}" to it.second }
  }
  return when (ext) {
    "docx" -> {
      val items = documentBlocks(xml("word/document.xml"), rels("word/_rels/document.xml.rels", "word"), parts)
      if (items.isEmpty()) fail(tr("read.error"))
      OfficeContent.Doc(items)
    }
    "pptx" -> {
      val slides = ordered("presentation", "ppt", "sldId", Regex("""ppt/slides/slide(\d+)\.xml"""))
      if (slides.isEmpty()) fail(tr("read.error"))
      OfficeContent.Slides(slides.map { (_, key) ->
        val links = rels("ppt/slides/_rels/${key.substringAfterLast('/')}.rels", "ppt/slides")
        documentBlocks(xml(key), links, parts)
      })
    }
    "xlsx" -> {
      val shared = parts["xl/sharedStrings.xml"]?.let { xlsxSharedStrings(it.toString(Charsets.UTF_8)) }.orEmpty()
      val sheets = ordered("workbook", "xl", "sheet", Regex("""xl/worksheets/sheet(\d+)\.xml"""))
      if (sheets.isEmpty()) fail(tr("read.error"))
      OfficeContent.Book(sheets.map { (title, key) ->
        val rows = xlsxSheetRows(xml(key), shared)
        if (rows.any { it.size > 256 }) fail(tr("read.large"))
        title to rows
      })
    }
    else -> fail(tr("read.error"))
  }
}

@Composable
private fun PreviewImage(load: () -> Bitmap?) {
  var bitmap by remember { mutableStateOf<Bitmap?>(null) }
  var failed by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    try {
      bitmap = withContext(Dispatchers.IO) { load() }
      failed = bitmap == null
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { failed = true }
  }
  val image = bitmap
  when {
    failed -> T(tr("read.error"), Type.small, c.sub)
    image == null -> Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) { Spinner(c.ink) }
    else -> Image(image.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
  }
}

@Composable
private fun Cells(cells: List<String>, header: Boolean, width: Int) {
  Row(Modifier.heightIn(min = 28.dp)) {
    repeat(width) { index ->
      Box(Modifier.width(120.dp).border(0.5.dp, c.line).padding(6.dp)) {
        T(cells.getOrNull(index).orEmpty(), if (header) Type.bold else Type.med)
      }
    }
  }
}

@Composable
private fun Block(block: OfficeItem) {
  when (block) {
    is OfficeItem.Text -> SelectionContainer { T(block.text, Type.med.copy(fontSize = 15.sp)) }
    is OfficeItem.Picture -> PreviewImage {
      val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
      BitmapFactory.decodeByteArray(block.bytes, 0, block.bytes.size, options)
      options.inJustDecodeBounds = false
      while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1800) options.inSampleSize *= 2
      BitmapFactory.decodeByteArray(block.bytes, 0, block.bytes.size, options)
    }
    is OfficeItem.Table -> Column(Modifier.horizontalScroll(rememberScrollState())) {
      val width = block.rows.maxOfOrNull { it.size } ?: 0
      block.rows.forEachIndexed { index, row -> Cells(row, index == 0, width) }
    }
  }
}

@Composable
fun OfficeViewScreen(path: String, name: String) {
  val nav = LocalNav.current
  DarkSurfaceBars()
  var content by remember(path) { mutableStateOf<OfficeContent?>(null) }
  var failure by remember(path) { mutableStateOf("") }
  LaunchedEffect(path) {
    try {
      content = withContext(Dispatchers.IO) { officeContent(path, name) }
    } catch (e: CancellationException) { throw e }
    catch (e: Exception) { failure = (e as? UserError)?.message ?: tr("read.error") }
  }
  Column(Modifier.fillMaxSize().background(c.page).statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Tap(I.arrowLeft, tr("onboarding.back"), onClick = { nav.back() })
      T(stem(name), Type.bold.copy(fontSize = 16.sp), c.ink, Modifier.weight(1f), maxLines = 1)
      T(name.substringAfterLast('.', "").uppercase(), Type.label, c.sub, Modifier.padding(end = 16.dp))
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      when (val read = content) {
        null -> if (failure.isEmpty()) Box(Modifier.align(Alignment.Center)) { Spinner(c.ink) }
          else T(failure, Type.med, c.sub, Modifier.align(Alignment.Center).padding(30.dp), align = TextAlign.Center)
        is OfficeContent.Plain -> SelectionContainer(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
          T(read.text.ifBlank { tr("read.empty") }, Type.med.copy(fontSize = 15.sp))
        }
        is OfficeContent.Doc -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          itemsIndexed(read.items) { _, block -> Block(block) }
        }
        is OfficeContent.Slides -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          itemsIndexed(read.pages) { i, blocks ->
            Column(Modifier.fillMaxWidth().background(c.surface).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              T("Slide ${i + 1}", Type.label, c.sub)
              if (blocks.isEmpty()) T(tr("read.blankSlide"), Type.small, c.sub)
              blocks.forEach { Block(it) }
            }
          }
        }
        is OfficeContent.Book -> {
          LazyColumn(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()), contentPadding = PaddingValues(14.dp)) {
            read.sheets.forEach { (title, rows) ->
              item { T(title, Type.bold, c.ink, Modifier.padding(vertical = 12.dp)) }
              if (rows.isEmpty()) item { T(tr("read.empty"), Type.small, c.sub) }
              itemsIndexed(rows) { index, cells -> Cells(cells, index == 0, cells.size) }
            }
          }
        }
        is OfficeContent.Pdf -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(read.count) { index ->
            T("${index + 1} / ${read.count}", Type.small, c.sub)
            PreviewImage { BitmapFactory.decodeFile(renderPage(path, index, 1200).path) }
          }
        }
      }
    }
  }
}
