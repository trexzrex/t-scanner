package com.tscanner

import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Tokenized search: every word in the query must appear somewhere in the target. "split text" finds "Split PDF by Text".
internal fun matches(target: String, tokens: List<String>) = target.lowercase().let { t -> tokens.all { it in t } }

// The tool catalog: every tool, grouped by the job it does. The Home screen has the short version.
@Composable
fun ToolsCatalog() {
  val nav = LocalNav.current
  var q by rememberSaveable { mutableStateOf("") }
  val files = remember(Store.version) { listAllFiles() }
  val tokens = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
  val searching = tokens.isNotEmpty()
  val tools = if (searching) TOOLS.filter { matches("${toolTitle(it)} ${it.title} ${it.desc}", tokens) } else TOOLS
  val found = if (searching) files.filter { matches(it.name, tokens) } else emptyList()
  val sections = remember { SECTIONS.indices.filter { si -> TOOLS.any { it.section == si } } }
  var section by rememberSaveable { mutableStateOf(-1) } // -1: every section

  Screen {
    LargeTitle(tr("nav.tools"), tr("tools.subtitle", TOOLS.size))
    SearchField(q, { q = it }, tr("tools.search"))

    if (!searching) {
      Row(
        Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Chip(tr("tools.all"), section == -1) { section = -1 }
        sections.forEach { si -> Chip(sectionName(si), section == si) { section = si } }
      }
    }

    if (found.isNotEmpty()) {
      GroupLabel(tr("tools.files"), tr("tools.allFiles"), { nav.show(Tab.Files) })
      Group {
        found.take(5).forEachIndexed { i, f ->
          ListRow(
            stem(f.name), first = i == 0, lead = { DocGlyph(kindOf(f.name)) }, marquee = true,
            subtitle = "${fmtSize(f.size)} · ${fmtDate(f.modified)}", onClick = { openFile(f.path, f.name) },
          ) { IconBtn(I.shareVariantOutline, 18.dp, c.sub, tr("files.share")) { share(f.path, f.name) } }
        }
      }
    }

    // Pinned tools first, in the order they were pinned (hold any tool, or use the pin on its screen).
    val pinned = Pins.ids.mapNotNull { toolById(it) }
    if (!searching && section == -1 && pinned.isNotEmpty()) {
      Stagger(2) {
        Column {
          GroupLabel(tr("tools.pinned", pinned.size))
          ToolGrid(pinned, shared = false) { nav.tool(it.id) } // the section below owns the flying art
        }
      }
    }

    SECTIONS.forEachIndexed { si, _ ->
      if (!searching && section != -1 && section != si) return@forEachIndexed
      val items = tools.filter { it.section == si }
      if (items.isEmpty()) return@forEachIndexed
      Stagger(si + 3) {
        Column {
          GroupLabel("${sectionName(si)} · ${items.size}")
          ToolGrid(items) { nav.tool(it.id) }
        }
      }
    }

    if (tools.isEmpty() && found.isEmpty()) {
      T(tr("tools.noMatch", q.trim()), Type.body, c.sub, Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp), align = TextAlign.Center)
    }
  }
}

// Two cards a row, each the height of the taller one, so titles and descriptions line up across the grid.
@Composable
private fun ToolGrid(items: List<Tool>, shared: Boolean = true, onOpen: (Tool) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.chunked(2).forEach { pair ->
      Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        pair.forEach { t -> ToolCard(t, Modifier.weight(1f), shared) { onOpen(t) } }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun ToolCard(t: Tool, modifier: Modifier, shared: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(Radius.group)
  val pinned = t.id in Pins.ids
  Box(
    modifier.fillMaxHeight().tap(shape = shape, scaleTo = 0.96f, label = toolTitle(t), onClick = onClick)
      .background(c.surface, shape).border(0.6.dp, c.lineStrong, shape),
  ) {
    Column(Modifier.padding(14.dp)) {
      ArtTile(t.id, 46.dp, if (shared) Modifier.sharedArt(t.id) else Modifier)
      T(toolTitle(t), Type.bold, modifier = Modifier.padding(top = 12.dp), maxLines = 2)
      T(toolDesc(t), Type.small.copy(fontSize = 12.sp, lineHeight = 17.sp), c.sub, Modifier.padding(top = 4.dp), maxLines = 2)
    }
    // Always there, so pinning is found without a hidden long-press: faint outline off, solid Tangerine on.
    Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
      IconBtn(if (pinned) I.pin else I.pinOutline, 18.dp, if (pinned) c.accent else c.faint, if (pinned) tr("tools.unpin", toolTitle(t)) else tr("tools.pin", toolTitle(t))) { Pins.toggle(t.id) }
    }
  }
}
