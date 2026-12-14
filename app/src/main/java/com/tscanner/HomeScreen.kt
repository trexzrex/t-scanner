package com.tscanner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.io.File

// The Home screen: a greeting, a search box, a small grid of tools and the documents worked on lately. The tool catalog
// has its own screen, so this one stays short.

@Composable
fun HomeScreen() {
  val nav = LocalNav.current
  var q by rememberSaveable { mutableStateOf("") }
  val files = remember(Store.version) { listAllFiles() }
  val tokens = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
  val searching = tokens.isNotEmpty()
  val found = if (searching) files.filter { matches(it.name, tokens) } else emptyList()
  // The search looks in both languages, so "gabung" finds the tool in Indonesian and "merge" finds it in English.
  val tools = if (searching) TOOLS.filter { matches("${toolTitle(it)} ${it.title} ${it.desc}", tokens) } else emptyList()
  // The shortcuts never change while the app is open: pinned ones first, otherwise a random handful. Pinning a tool
  // from another screen changes the list right away.
  val pinned = Pins.ids
  val shortcuts = remember(pinned) { pickShortcuts(pinned, TOOLS.map { it.id }, ShortcutSession.seed).mapNotNull { toolById(it) } }

  Screen {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) {
      BrandMark(40.dp)
      T("T-Scanner", Type.homeBrand, modifier = Modifier.padding(start = 10.dp))
    }
    T(greeting(), Type.homeItem)

    SearchField(q, { q = it }, tr("home.search"), Modifier.padding(top = 10.dp))

    if (searching) {
      if (tools.isNotEmpty()) {
        GroupLabel(tr("home.shortcuts"), first = true)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          tools.take(6).forEach { t -> ToolRow(t) { nav.tool(t.id) } }
        }
      }
      if (found.isNotEmpty()) {
        GroupLabel(tr("home.recent"))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          found.take(6).forEach { f -> FileRow(f) { openFile(f.path, f.name) } }
        }
      }
      if (tools.isEmpty() && found.isEmpty()) {
        T(tr("home.noMatch", q.trim()), Type.body, c.sub, Modifier.fillMaxWidth().padding(top = 40.dp), align = TextAlign.Center)
      }
      return@Screen
    }

    T(tr("home.shortcuts"), Type.homeHeading, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
    ShortcutGrid(shortcuts) { nav.tool(it.id) }

    if (files.isNotEmpty()) {
      Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(tr("home.recent"), Type.homeHeading, modifier = Modifier.weight(1f))
        T(tr("home.seeAll"), Type.small, c.accent, Modifier.tap { nav.show(Tab.Files) }.padding(vertical = 10.dp))
      }
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        files.take(6).forEach { f -> FileRow(f) { openFile(f.path, f.name) } }
      }
    }
  }
}

// The shortcut grid: four to a row, icon over name, at most eight tools.
@Composable
private fun ShortcutGrid(tools: List<Tool>, onOpen: (Tool) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    tools.chunked(4).forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { t -> ShortcutTile(t, Modifier.weight(1f)) { onOpen(t) } }
        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun ShortcutTile(t: Tool, modifier: Modifier, onClick: () -> Unit) {
  Column(
    modifier.tap(shape = RoundedCornerShape(12.dp), scaleTo = 0.94f, label = toolTitle(t), onClick = onClick)
      .padding(vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      Modifier.size(46.dp).clip(RoundedCornerShape(Radius.tile)).background(c.accentSoft),
      contentAlignment = Alignment.Center,
    ) { ToolArt(t.id, 24.dp) }
    T(toolTitle(t), Type.tabLabel, c.ink, Modifier.padding(top = 5.dp), maxLines = 2, align = TextAlign.Center)
  }
}

// One row of the catalog: the tool's icon and its name.
@Composable
private fun ToolRow(t: Tool, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(Radius.tile), scaleTo = 0.98f, label = toolTitle(t), onClick = onClick)
      .background(c.surface, RoundedCornerShape(Radius.tile)).padding(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(Radius.tile)).background(c.accentSoft), contentAlignment = Alignment.Center) {
      ToolArt(t.id, 20.dp)
    }
    Column(Modifier.padding(start = 10.dp).weight(1f)) {
      T(toolTitle(t), Type.item, maxLines = 1)
      T(toolDesc(t), Type.small.copy(fontSize = 11.5.sp), c.sub, maxLines = 1)
    }
  }
}

// One document: the file's kind badge, its name, and where it is and how big it is. No thumbnail: the list is for
// finding a file, not for reading it.
@Composable
private fun FileRow(f: Saved, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(Radius.tile), scaleTo = 0.98f, label = tr("home.openFile", stem(f.name)), onClick = onClick)
      .background(c.surface, RoundedCornerShape(Radius.tile)).border(0.6.dp, c.lineStrong, RoundedCornerShape(Radius.tile))
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    DocGlyph(kindOf(f.name), 34.dp)
    Column(Modifier.padding(start = 12.dp).weight(1f)) {
      T(f.name, Type.homeItem, maxLines = 1)
      T("${fmtSize(f.size)} · ${locationOf(f.path)}", Type.small, c.sub, maxLines = 1)
    }
    Icon(I.chevronRight, 18.dp, c.faint)
  }
}

/** Where a saved file sits: the folder it was put in, or the phone itself when it sits in the root. */
internal fun locationOf(path: String): String {
  val folder = File(path).parentFile?.name.orEmpty()
  return if (folder.isEmpty() || folder == ROOT_NAME) tr("home.onPhone") else folder
}

internal fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
  in 5..11 -> tr("home.greeting.morning")
  in 12..16 -> tr("home.greeting.afternoon")
  else -> tr("home.greeting.evening")
}
