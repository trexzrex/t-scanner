package com.tscanner

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class Filter(val label: String) { All("files.filter.all"), Pdf("PDF"), Zip("ZIP"), Recent("files.filter.recent") }

private enum class DriveFilter(val label: String) { All("files.filter.all"), Recent("files.filter.recent"), OnPhone("files.filter.onPhone"), DriveOnly("files.filter.driveOnly") }

/** A filter's label: a word from the language file, or a file type that reads the same in both languages. */
internal fun filterLabel(key: String): String = if (key.startsWith("files.filter.")) tr(key) else key

/** Saved: what the app made. Phone: every PDF on the device. Drive: the synced Google Drive folder. */
private enum class Place { Saved, Phone, Drive }

private sealed interface Menu {
  data class OfFile(val f: Saved) : Menu
  data class OfFolder(val f: Folder, val count: Int) : Menu
}

@Composable
fun FilesTab() {
  val nav = LocalNav.current
  val scope = rememberCoroutineScope()
  var folderPath by rememberSaveable { mutableStateOf<String?>(null) }
  var driveFolder by rememberSaveable { mutableStateOf<String?>(null) }
  var place by rememberSaveable { mutableStateOf(Place.Saved) }
  val onDrive = place == Place.Drive
  var filter by rememberSaveable { mutableStateOf(Filter.All) }
  var query by rememberSaveable { mutableStateOf("") }

  val version = Store.version
  val folders = remember(version) { listFolders().map { it to listFiles(it.path).size } }
  val folder = folders.firstOrNull { it.first.path == folderPath }?.first
  val files = remember(version, folderPath) { listFiles(folderPath) }
  val all = remember(version) { listAllFiles() }
  val scans = remember(version) { listDocs().mapNotNull { d -> d.pdf?.let { pathOf(it.path) to d.id } }.toMap() }

  // Opening Files also pulls in changes made in Drive.
  LaunchedEffect(Unit) { if (Backup.state.enabled) Backup.syncNow() }

  val folderName = if (onDrive) driveFolder else if (place == Place.Phone) null else folder?.name
  val goBack = { folderPath = null; driveFolder = null; query = ""; filter = Filter.All }
  BackHandler(folderName != null) { goBack() }

  var prompt by remember { mutableStateOf<PromptSpec?>(null) }
  var confirm by remember { mutableStateOf<ConfirmSpec?>(null) }
  var menu by remember { mutableStateOf<Menu?>(null) }
  var moving by remember { mutableStateOf<Saved?>(null) }
  var deleteChoice by remember { mutableStateOf<DeleteChoice?>(null) }
  var exporting by remember { mutableStateOf<Pair<Saved, Boolean>?>(null) }
  var recoveryOpen by rememberSaveable { mutableStateOf(false) }
  var historyPath by rememberSaveable { mutableStateOf<String?>(null) }
  var recoveryError by remember { mutableStateOf("") }
  var recoveryBusy by remember { mutableStateOf(false) }
  val recover = { action: suspend () -> Unit ->
    if (!recoveryBusy) {
      recoveryBusy = true
      recoveryError = ""
      scope.launch {
        try { action() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { recoveryError = e.message ?: tr("files.opFailed") }
        finally { recoveryBusy = false }
      }
    }
    Unit
  }
  val needle = query.trim().lowercase()
  val filtered = files.filter {
    when (filter) {
      Filter.Pdf -> it.name.lowercase().endsWith(".pdf")
      Filter.Zip -> it.name.lowercase().endsWith(".zip")
      Filter.Recent -> System.currentTimeMillis() - it.modified < 7 * 86_400_000L
      Filter.All -> true
    } && (needle.isEmpty() || it.name.lowercase().contains(needle))
  }
  val filteredBytes = filtered.sumOf { it.size }
  val subtitle = when {
    needle.isNotEmpty() || filter != Filter.All -> if (filtered.isNotEmpty()) "${pluralTr(filtered.size, "word.file.one", "word.file.many")} · ${fmtSize(filteredBytes)}" else tr("files.noMatchFiles")
    folder != null -> if (files.isNotEmpty()) "${pluralTr(files.size, "word.file.one", "word.file.many")} · ${fmtSize(filteredBytes)}" else tr("files.emptyFolder")
    all.isNotEmpty() && folders.isNotEmpty() -> tr("files.summaryAcross", all.size, folders.size, fmtSize(all.sumOf { it.size }))
    all.isNotEmpty() -> tr("files.summaryFiles", all.size, fmtSize(all.sumOf { it.size }))
    folders.isNotEmpty() -> pluralTr(folders.size, "word.folder.one", "word.folder.many")
    else -> null
  }

  val newFolder = { prompt = PromptSpec(tr("files.newFolder"), tr("files.folderHint"), tr("files.folderName"), "", tr("files.create")) { createFolder(it) } }
  val deleteFile = { f: Saved ->
    if (Backup.hasDriveCopies(listOf(f.path))) deleteChoice = DeleteChoice(tr("files.deleteFileTitle"), "\"${f.name}\"", listOf(f.path), { Backup.trashBoth(f.path) }) { removeFile(f.path) }
    else confirm = ConfirmSpec(tr("files.toTrashTitle"), tr("files.toTrashBody", f.name)) { recover { withContext(Dispatchers.IO) { removeFile(f.path) } } }
  }
  val deleteFolder = { f: Folder, count: Int ->
    val paths = listFiles(f.path).map { it.path }
    // Both sides: the whole Drive folder goes to the Trash, Drive-only files too, not just the copies sync linked.
    val both: suspend () -> Unit = { Backup.deleteFolder(f.name) }
    if (Backup.hasDriveCopies(paths)) deleteChoice = DeleteChoice(tr("files.deleteFolderTitle"), tr("files.deleteFolderBody", f.name, pluralTr(count, "word.file.one", "word.file.many")), paths, both) { removeFolder(f.path) }
    else confirm = ConfirmSpec(tr("files.trashFolderTitle"), tr("files.trashFolderBody", f.name)) { recover { withContext(Dispatchers.IO) { removeFolder(f.path) } } }
  }

  if (recoveryOpen || historyPath != null) {
    val path = historyPath
    val close = { if (!recoveryBusy) { recoveryOpen = false; historyPath = null; recoveryError = "" } }
    BackHandler { close() }
    val deleted = androidx.compose.runtime.produceState(emptyList<FileRecovery.Deleted>(), version, path) {
      if (path == null) value = withContext(Dispatchers.IO) { FileRecovery.listDeleted() }
    }.value
    val versions = androidx.compose.runtime.produceState(emptyList<File>(), version, path) {
      if (path != null) value = withContext(Dispatchers.IO) { FileRecovery.versions(File(path)) }
    }.value
    Screen {
      BackBar(tr("files.title"), close)
      LargeTitle(if (path == null) tr("files.trash") else tr("files.versionHistory"), if (path == null) tr("trash.expire") else File(path).name)
      if (recoveryError.isNotEmpty()) T(recoveryError, Type.small, c.accent)
      if (path == null) {
        if (deleted.isEmpty()) T(tr("trash.empty"), Type.body, c.sub)
        deleted.forEach { item ->
          MenuRow(I.restore, item.relative, tr("trash.deleted", fmtDate(item.deletedAt))) {
            recover {
              withContext(Dispatchers.IO) { FileRecovery.restore(item); Store.changed() }
            }
          }
        }
      } else {
        if (versions.isEmpty()) T(tr("trash.noVersions"), Type.body, c.sub)
        versions.forEachIndexed { index, snapshot ->
          val time = snapshot.name.substringBefore('-').toLongOrNull() ?: snapshot.lastModified()
          val label = if (index == 0) tr("trash.latest") else tr("trash.previous", index + 1)
          MenuRow(I.history, label, "${fmtDay(time)} · ${fmtTime(time)} · ${fmtSize(snapshot.length())}") {
            confirm = ConfirmSpec(tr("trash.restoreTitle"), tr("trash.restoreBody"), tr("trash.restore")) {
              recover {
                withContext(Dispatchers.IO) { FileRecovery.restoreVersion(File(path), snapshot); Store.changed() }
              }
            }
          }
        }
      }
      if (recoveryBusy) Spinner()
    }
    confirm?.let { cf -> ConfirmDialog(cf.title, cf.message, cf.action, onDismiss = { confirm = null }, onConfirm = cf.run) }
    return
  }

  Screen {
    if (folderName != null) {
      Row(Modifier.padding(top = 4.dp).tap(scaleTo = 0.95f, onClick = goBack).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(I.arrowLeft, 20.dp)
        Spacer(Modifier.size(6.dp))
        T(tr("files.all"), Type.med, c.sub)
      }
      LargeTitle(folderName, if (onDrive) tr("files.inDrive") else subtitle)
    } else {
      LargeTitle(tr("files.title"), when (place) { Place.Drive -> tr("files.driveSync"); Place.Phone -> tr("files.pdfsOnPhone"); Place.Saved -> subtitle })
    }
    if (place == Place.Saved) {
      T(tr(if (Documents.busy) "documents.busy" else "documents.auto"), Type.body, c.sub, Modifier.padding(vertical = 10.dp))
      if (Documents.failed) {
        T(tr("documents.failed"), Type.body, c.sub, Modifier.padding(bottom = 8.dp))
        Btn(tr("documents.retry"), Modifier.fillMaxWidth(), kind = BtnKind.Secondary, busy = Documents.busy) { Documents.retry() }
      }
    }

    // Saved / Phone / Google Drive, only at the top level: inside a folder the subtitle already says which side it is.
    if (folderName == null) {
      Segmented(listOf(Place.Saved to tr("files.saved"), Place.Phone to tr("files.phone"), Place.Drive to tr("files.drive")), place, icons = listOf(I.folderOutline, I.cellphone, I.googleDrive)) { place = it; query = "" }
      Spacer(Modifier.height(12.dp))
    }
    SearchField(query, { query = it }, if (place == Place.Phone) tr("files.searchPhone") else tr("files.search"))
    if (place == Place.Saved && folder == null) MenuRow(I.trashCanOutline, tr("files.trash"), tr("files.trashHint")) { recoveryOpen = true }
    if (recoveryError.isNotEmpty()) T(recoveryError, Type.small, c.accent)

    AnimatedContent(place, label = "place", transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }) { where ->
      Column {
        if (where == Place.Drive) {
          DriveFiles(query, driveFolder) { driveFolder = it; query = "" }
          return@Column
        }
        if (where == Place.Phone) {
          PhoneFiles(query)
          return@Column
        }
        // Folders sit on top as a strip of cards; the filters below only narrow the files.
        val showFolders = folder == null && needle.isEmpty() && (folders.isNotEmpty() || files.isNotEmpty())
        if (showFolders) {
          GroupLabel(if (folders.isEmpty()) tr("files.folders") else "${tr("files.folders")} · ${folders.size}", first = true)
          Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NewFolderCard(newFolder)
            folders.forEach { (f, n) ->
              FolderCard(f.name, n, onOpen = { folderPath = f.path; query = ""; filter = Filter.All }) { menu = Menu.OfFolder(f, n) }
            }
          }
        }
        when {
          files.isEmpty() && needle.isEmpty() && showFolders -> T(
            tr("files.outsideFolder"), Type.small, c.sub, Modifier.fillMaxWidth().padding(top = 28.dp), align = TextAlign.Center,
          )
          files.isEmpty() && needle.isEmpty() -> Empty(
            { ToolArt("files", 112.dp) },
            if (folder != null) tr("files.emptyFolder") else tr("files.noFiles"),
            if (folder != null) tr("files.emptyFolderBody") else tr("files.noFilesBody"),
          ) {
            if (folder != null) Btn(tr("files.backAll"), Modifier.fillMaxWidth(), kind = BtnKind.Secondary, onClick = goBack)
            else {
              Btn(tr("files.createFolder"), Modifier.fillMaxWidth(), I.folderPlusOutline, onClick = newFolder)
              Btn(tr("files.scanDoc"), Modifier.fillMaxWidth(), I.cameraOutline, BtnKind.Secondary) { nav.scan() }
              Btn(tr("files.browseTools"), Modifier.fillMaxWidth(), kind = BtnKind.Secondary) { nav.show(Tab.Tools) }
            }
          }
          else -> {
            Row(
              Modifier.padding(top = if (showFolders) 22.dp else 12.dp, bottom = 14.dp).horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Filter.entries.forEach { f -> Chip(filterLabel(f.label), filter == f) { filter = f } }
            }
            if (filtered.isEmpty()) {
              T(tr("files.noMatchNamed", needle.ifEmpty { filterLabel(filter.label) }), Type.body, c.sub, Modifier.fillMaxWidth().padding(top = 28.dp), align = TextAlign.Center)
            }
            byDay(filtered) { it.modified }.forEachIndexed { gi, (label, items) ->
              GroupLabel(label, first = gi == 0)
              Group {
                items.forEachIndexed { i, f ->
                  ListRow(
                    stem(f.name), first = i == 0, lead = { DocGlyph(kindOf(f.name)) }, marquee = true,
                    subtitle = "${fmtSize(f.size)} · ${fmtTime(f.modified)}", onClick = { openFile(f.path, f.name) }, onLongClick = { menu = Menu.OfFile(f) },
                  ) {
                    // Only files still waiting to upload get a cloud: "Synced" is the normal state.
                    if (Backup.waiting(f.path, f.name)) Icon(I.cloudUploadOutline, 17.dp, c.accent)
                    IconBtn(I.dotsVertical, color = c.sub, label = tr("files.more")) { menu = Menu.OfFile(f) }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  menu?.let { m ->
    ModalBottomSheet({ menu = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface) {
      Column(Modifier.padding(horizontal = 14.dp).navigationBarsPadding()) {
        val title = when (m) { is Menu.OfFile -> m.f.name; is Menu.OfFolder -> m.f.name }
        T(title, Type.bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), maxLines = 1)
        val pick = { run: () -> Unit -> { menu = null; run() } }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        when (m) {
          is Menu.OfFile -> {
            val f = m.f
            scans[f.path]?.let { id -> MenuRow(I.fileDocumentEditOutline, tr("files.editScan"), onClick = pick { nav.scan(id) }) }
            MenuRow(I.shareVariantOutline, tr("files.share"), onClick = pick { share(f.path, f.name) })
            MenuRow(I.downloadOutline, tr("files.saveToDevice"), tr("files.pickFolder"), onClick = pick {
              scope.launch {
                try {
                  val location = saveToDevice(f)
                  android.widget.Toast.makeText(appContext, tr("files.savedTo", location), android.widget.Toast.LENGTH_LONG).show()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { android.widget.Toast.makeText(appContext, e.message ?: tr("documents.unavailable"), android.widget.Toast.LENGTH_LONG).show() }
              }
            })
            if (kindOf(f.name) == DocKind.Pdf) {
              MenuRow(I.history, tr("files.versionHistory"), onClick = pick { historyPath = f.path })
              MenuRow(I.fileWordOutline, tr("files.saveWord"), onClick = pick { exporting = f to true })
              MenuRow(I.fileImageOutline, tr("files.saveJpeg"), onClick = pick { exporting = f to false })
            }
            MenuRow(I.pencilOutline, tr("files.rename"), onClick = pick {
              prompt = PromptSpec(tr("files.renameFile"), tr("files.renameBody", f.name), tr("files.fileName"), stem(f.name), tr("files.save")) { name -> recover { withContext(Dispatchers.IO) { relinkPdf(f.path, renameFile(f, name)) } } }
            })
            MenuRow(I.folderMoveOutline, tr("files.move"), onClick = pick { moving = f })
          }
          is Menu.OfFolder -> {
            MenuRow(I.pencilOutline, tr("files.rename"), onClick = pick {
              prompt = PromptSpec(tr("files.renameFolder"), tr("files.renameBody", m.f.name), tr("files.folderName"), m.f.name, tr("files.save")) { name -> recover { withContext(Dispatchers.IO) { renameFolder(m.f.path, name) } } }
            })
          }
        }
        }
        MenuRow(I.deleteOutline, tr("files.delete"), color = fileDeleteColor, onClick = pick {
          when (m) {
            is Menu.OfFile -> deleteFile(m.f)
            is Menu.OfFolder -> deleteFolder(m.f, m.count)
          }
        })
      }
    }
  }

  prompt?.let { p -> PromptDialog(p.title, p.initial, p.subtitle, p.placeholder, p.submit, onClose = { prompt = null }, onSubmit = p.run) }
  confirm?.let { cf -> ConfirmDialog(cf.title, cf.message, cf.action, danger = true, onDismiss = { confirm = null }, onConfirm = cf.run) }

  deleteChoice?.let { d ->
    AppDialog({ deleteChoice = null }, d.title, tr("files.alsoInDrive", d.what)) {
      Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MenuRow(I.cellphoneRemove, tr("files.trashLocal"), tr("files.keepRemote")) {
          deleteChoice = null
          recover {
            Backup.keepInDriveOnly(d.paths)
            withContext(Dispatchers.IO) { d.remove() }
          }
        }
        MenuRow(I.deleteOutline, tr("files.trashBoth"), tr("files.removeBoth"), fileDeleteColor) {
          deleteChoice = null
          recover { withContext(Dispatchers.IO) { (d.removeBoth ?: d.remove)() } }
        }
        Btn(tr("files.cancel"), Modifier.fillMaxWidth(), kind = BtnKind.Secondary) { deleteChoice = null }
      }
    }
  }

  moving?.let { f ->
    AppDialog({ moving = null }, tr("files.moveFile"), f.name) {
      Column(Modifier.padding(top = 12.dp, bottom = 16.dp)) {
        if (folder != null) {
          MenuRow(I.homeOutline, tr("files.allRoot"), tr("files.moveOut"), c.accent, trailing = { Icon(I.chevronRight, 20.dp, c.faint) }) { moving = null; recover { withContext(Dispatchers.IO) { moveFileToRoot(f.path) } } }
        }
        val targets = folders.filter { it.first.path != folder?.path }
        targets.forEach { (t, n) ->
          Row(
            Modifier.fillMaxWidth().tap(pressed = c.sunken, shape = RoundedCornerShape(Radius.tile)) { moving = null; recover { withContext(Dispatchers.IO) { moveFile(f.path, t.path) } } }.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FolderGlyph(28.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
              T(t.name, Type.item)
              T(pluralTr(n, "word.file.one", "word.file.many"), Type.small, c.sub)
            }
            Icon(I.chevronRight, 20.dp, c.faint)
          }
        }
        if (targets.isEmpty() && folder == null) {
          T(tr("files.noFolders"), Type.small, c.sub, Modifier.fillMaxWidth().padding(vertical = 16.dp), align = TextAlign.Center)
        }
      }
      Btn(tr("files.cancel"), Modifier.fillMaxWidth(), kind = BtnKind.Secondary) { moving = null }
    }
  }

  exporting?.let { (pdf, word) -> ExportDialog(pdf, word) { exporting = null } }
}

internal val fileDeleteColor: Color @Composable get() = if (c.surface.red > .5f) Color(0xFFB42329) else Color(0xFFFF9292)
private val FOLDER_CARD = 128.dp

@Composable
private fun NewFolderCard(onClick: () -> Unit) {
  val shape = RoundedCornerShape(Radius.group)
  Column(
    Modifier.width(FOLDER_CARD).height(112.dp).tap(shape = shape, scaleTo = 0.95f, label = tr("files.newFolder"), onClick = onClick)
      .background(c.accentSoft, shape).padding(14.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Box(Modifier.size(38.dp).background(c.surface, CircleShape), contentAlignment = Alignment.Center) { Icon(I.plus, 20.dp, c.accent) }
    T(tr("files.newFolder"), Type.bold, c.accent, maxLines = 1)
  }
}

@Composable
private fun FolderCard(name: String, count: Int, onOpen: () -> Unit, onMore: () -> Unit) {
  val shape = RoundedCornerShape(Radius.group)
  Box(
    Modifier.width(FOLDER_CARD).height(112.dp).tap(shape = shape, scaleTo = 0.95f, label = tr("files.openFolder", name), onLongClick = onMore, onClick = onOpen)
      .background(c.surface, shape).border(0.6.dp, c.lineStrong, shape),
  ) {
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
      FolderGlyph(40.dp)
      Column {
        T(name, Type.bold, maxLines = 1)
        T(pluralTr(count, "word.file.one", "word.file.many"), Type.small, c.sub, maxLines = 1)
      }
    }
    Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { IconBtn(I.dotsVertical, 18.dp, c.sub, tr("files.more"), onClick = onMore) }
  }
}

private class PromptSpec(val title: String, val subtitle: String, val placeholder: String, val initial: String, val submit: String, val run: (String) -> Unit)
private class ConfirmSpec(val title: String, val message: String, val action: String = tr("files.toTrashAction"), val run: () -> Unit)
private class DeleteChoice(val title: String, val what: String, val paths: List<String>, val removeBoth: (suspend () -> Unit)? = null, val remove: suspend () -> Unit)

// Files → Save as Word doc / Save as JPEG: converts, then offers where else the result should go.
@Composable
private fun ExportDialog(pdf: Saved, word: Boolean, onClose: () -> Unit) {
  val scope = rememberCoroutineScope()
  val nav = LocalNav.current
  var file by remember { mutableStateOf<Saved?>(null) }
  var failed by remember { mutableStateOf(false) }
  var busy by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf(mapOf<String, String>()) }
  LaunchedEffect(pdf) {
    // Closing while it converts only hides the dialog: the file still lands in Files.
    try { file = withContext(Dispatchers.IO) { exportAs(pdf, word) } } catch (_: Exception) { failed = true }
  }
  val f = file
  when {
    failed -> AppDialog(onClose, tr("files.convertFail"), tr("files.convertFailBody")) {
      Btn("OK", Modifier.fillMaxWidth().padding(top = 18.dp), kind = BtnKind.Secondary, onClick = onClose)
    }
    f == null -> AppDialog(onClose, if (word) tr("files.savingWord") else tr("files.savingJpeg"), tr("files.savingBody")) {
      Spinner(modifier = Modifier.padding(vertical = 20.dp).align(Alignment.CenterHorizontally))
    }
    else -> {
      val many = f.name.lowercase().endsWith(".zip")
      val drive = Backup.state
      val run = { key: String, fn: suspend () -> String? ->
        if (busy.isEmpty()) scope.launch {
          busy = key
          try { fn()?.let { notes = notes + (key to it) } } catch (e: Exception) { notes = notes + (key to (e.message ?: tr("files.somethingWrong"))) }
          busy = ""
        }
        Unit
      }
      AppDialog(onClose, if (word) tr("files.savedWord") else if (many) tr("files.savedJpegs") else tr("files.savedJpeg"), tr("files.savedBody", f.name, fmtSize(f.size))) {
        Column(Modifier.padding(top = 10.dp)) {
          val option = @Composable { key: String, glyph: Int, title: String, sub: String, fn: suspend () -> String? ->
            MenuRow(glyph, title, notes[key] ?: sub, trailing = { if (busy == key) Spinner() }) { run(key, fn) }
          }
          option("open", I.openInNew, tr("files.open"), if (word) tr("files.openInApp") else if (many) tr("files.openZip") else tr("files.openGallery")) { openFile(f.path, f.name); null }
          option("device", I.cellphoneArrowDown, tr("files.saveToDevice"), tr("files.pickFolder")) { saveToDevice(f).takeIf { it.isNotEmpty() }?.let { tr("files.savedTo", it) } }
          option("drive", I.googleDrive, tr("files.saveToDrive"), if (drive.enabled) tr("files.driveFolder", drive.email ?: "") else tr("files.driveOff")) {
            if (!drive.enabled) { onClose(); nav.show(Tab.Settings); null }
            else try { Backup.saveCopy(f, mimeOf(f.name)); tr("files.uploaded") } catch (e: Exception) { throw UserError(Backup.describe(e)) }
          }
          option("share", I.shareVariantOutline, tr("files.share"), tr("files.shareBody")) { share(f.path, f.name); null }
        }
      }
    }
  }
}

// Files → Google Drive: what's in the synced "T-Scanner" folder. Files only in Drive stay there until chosen: tap the
// download icon, or hold a file to select several (a whole day at once) and download them.
@Composable
private fun ColumnScope.DriveFiles(query: String, folder: String?, onOpenFolder: (String) -> Unit) {
  val nav = LocalNav.current
  val scope = rememberCoroutineScope()
  val state = Backup.state
  var error by remember { mutableStateOf("") }
  var busyId by remember { mutableStateOf("") }
  var picked by remember { mutableStateOf<Set<String>?>(null) } // selected file ids; null when not selecting
  var downloading by remember { mutableStateOf("") }
  var folderMenu by remember { mutableStateOf<String?>(null) }
  var fileMenu by remember(state.email) { mutableStateOf<DriveFile?>(null) }
  var collision by remember(state.email) { mutableStateOf<DriveFile?>(null) }
  var renameFile by remember(state.email) { mutableStateOf<DriveFile?>(null) }
  var moveFile by remember(state.email) { mutableStateOf<DriveFile?>(null) }
  var deleteFile by remember(state.email) { mutableStateOf<DriveFile?>(null) }
  var exportFile by remember { mutableStateOf<Pair<Saved, Boolean>?>(null) }
  var renaming by remember { mutableStateOf<String?>(null) }
  var deleting by remember { mutableStateOf<String?>(null) }
  val data = Backup.cached()
  var filter by rememberSaveable { mutableStateOf(DriveFilter.All) }

  // Only the first visit fetches: after that every sync, which lists Drive anyway, leaves a fresh listing behind.
  LaunchedEffect(state.email, state.enabled) {
    if (!state.enabled || Backup.cached() != null) return@LaunchedEffect
    error = ""
    try { Backup.list() } catch (e: Exception) { error = Backup.describe(e) }
  }
  BackHandler(picked != null) { picked = null } // back leaves selection before it leaves a folder

  if (!state.enabled) {
    Empty({ Icon(I.googleDrive, 56.dp, c.faint) }, tr("files.driveOffTitle"), tr("files.driveOffBody")) {
      Btn(tr("files.turnOnSettings"), Modifier.fillMaxWidth(), I.cogOutline) { nav.show(Tab.Settings) }
    }
    return
  }

  val all = data?.files ?: emptyList()
  val chosen = all.filter { picked?.contains(it.id) == true }
  val toFetch = chosen.filter { !Backup.isOnPhone(it) }
  val download = { list: List<DriveFile> ->
    val todo = list.filter { !Backup.isOnPhone(it) }
    if (todo.isEmpty()) picked = null
    else scope.launch {
      error = ""
      val label = { done: Int -> if (todo.size > 1) tr("files.downloading", minOf(done + 1, todo.size), todo.size) else tr("files.downloadingShort") }
      downloading = label(0)
      try {
        Backup.downloadToPhone(todo) { downloading = label(it) }
        picked = null
      } catch (e: Exception) {
        error = Backup.describe(e)
      }
      downloading = ""
    }
    Unit
  }
  val act = { f: DriveFile, fn: suspend () -> Unit ->
    scope.launch {
      busyId = f.id
      error = ""
      try { fn() } catch (e: Exception) { error = Backup.describe(e) }
      busyId = ""
    }
    Unit
  }
  val openDrive = { f: DriveFile -> act(f) {
    val pdf = Backup.fetch(f)
    if (Viewer.supported) nav.editDrive(pdf.path, f, edit = false) else openFile(pdf.path, pdf.name)
  } }
  val toggle = { ids: List<String>, on: Boolean ->
    val next = (picked ?: emptySet()).toMutableSet().apply { if (on) addAll(ids) else removeAll(ids.toSet()) }
    picked = next.ifEmpty { null } // unticking the last one leaves selection
  }

  // The selection bar floats over the bottom of the screen, so it stays in reach however far the list is scrolled.
  Floating(picked != null) {
    val shape = RoundedCornerShape(Radius.card)
    Row(
      Modifier.fillMaxWidth().shadow(14.dp, shape).background(c.surface, shape).border(0.6.dp, c.lineStrong, shape).padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconBtn(I.close, label = tr("files.cancelSelection")) { picked = null }
      Column(Modifier.weight(1f).padding(start = 2.dp)) {
        T(tr("files.selected", pluralTr(chosen.size, "word.file.one", "word.file.many")), Type.bold)
        T(
          downloading.ifEmpty {
            if (toFetch.isNotEmpty()) "${tr("files.toDownload", fmtSize(toFetch.sumOf { it.size }), if (toFetch.size < chosen.size) tr("files.alreadyHere", chosen.size - toFetch.size) else "")}"
            else tr("files.onPhoneHere")
          },
          Type.small, c.sub, maxLines = 1,
        )
      }
      Btn(tr("files.download"), icon = I.downloadOutline, busy = downloading.isNotEmpty(), enabled = toFetch.isNotEmpty(), height = 46.dp) { download(chosen) }
    }
  }

  val needle = query.trim().lowercase()
  // Searching looks everywhere (inside this folder when one is open); otherwise show just this level.
  val matches = if (needle.isNotEmpty()) all.filter { (folder == null || it.folder == folder) && "${it.folder}/${it.name}".lowercase().contains(needle) }
  else if (folder == null && filter != DriveFilter.All) all else all.filter { it.folder == (folder ?: "") }
  val shown = matches.filter {
    when (filter) {
      DriveFilter.All -> true
      DriveFilter.Recent -> System.currentTimeMillis() - it.modified < 7 * 86_400_000L
      DriveFilter.OnPhone -> Backup.isOnPhone(it)
      DriveFilter.DriveOnly -> !Backup.isOnPhone(it)
    }
  }
  val folders = if (folder == null && needle.isEmpty() && filter == DriveFilter.All) data?.folders ?: emptyList() else emptyList()
  val problem = error.ifEmpty { if (!Backup.syncing) state.error ?: "" else "" }

  Spacer(Modifier.height(12.dp))
  GroupLabel(state.email ?: tr("files.driveLabel"), if (Backup.syncing) tr("files.syncing") else tr("files.syncNow"), if (Backup.syncing) null else ({ Backup.syncNow(); Unit }), first = true, caps = false)
  Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(0.6.dp).background(c.line)) // sets the account apart from the files under it
  if (problem.isNotEmpty()) T(problem, Type.small, c.accent, Modifier.padding(top = 4.dp, bottom = 4.dp))
  if (downloading.isNotEmpty() && picked == null) T(downloading, Type.small, c.sub, Modifier.padding(vertical = 4.dp))

  if (data != null) ChipRow(DriveFilter.entries.map { it to filterLabel(it.label) }, filter, Modifier.padding(top = 12.dp, bottom = 4.dp)) { filter = it }
  when {
    data == null && problem.isEmpty() -> Spinner(c.accent, modifier = Modifier.padding(top = 40.dp).align(Alignment.CenterHorizontally))
    folders.isEmpty() && shown.isEmpty() && filter != DriveFilter.All && data != null -> T(
      if (needle.isNotEmpty()) tr("files.driveNoMatch", query.trim())
      else if (filter == DriveFilter.DriveOnly && matches.isNotEmpty()) tr("files.noRemoteOnly")
      else tr("files.noneHere", filterLabel(filter.label).lowercase()), Type.body, c.sub, Modifier.fillMaxWidth().padding(top = 28.dp), align = TextAlign.Center,
    )
    folders.isNotEmpty() || shown.isNotEmpty() -> {
      if (folders.isNotEmpty()) {
        GroupLabel(tr("files.folders"))
        Group {
          folders.forEachIndexed { i, name ->
            ListRow(
              name, first = i == 0, lead = { FolderGlyph() }, subtitle = pluralTr(all.count { it.folder == name }, "word.file.one", "word.file.many"),
              onClick = { onOpenFolder(name) }, onLongClick = { folderMenu = name },
            ) {
              if (busyId == name) Spinner(c.accent, modifier = Modifier.padding(horizontal = 10.dp))
              else IconBtn(I.dotsVertical, color = c.sub, label = tr("files.more")) { folderMenu = name }
            }
          }
        }
      }
      byDay(shown) { it.modified }.forEachIndexed { gi, (label, items) ->
        val ids = items.map { it.id }
        val allOn = picked != null && ids.all { picked!!.contains(it) }
        GroupLabel(label, if (picked != null) (if (allOn) tr("files.deselect") else tr("files.selectAll")) else null, { toggle(ids, !allOn) })
        Group {
          items.forEachIndexed { i, f ->
            val here = Backup.isOnPhone(f)
            val on = picked?.contains(f.id) == true
            ListRow(
              stem(f.name), first = i == 0, marquee = true,
              lead = { if (picked != null) CheckMark(on) else DocGlyph() },
              subtitle = listOfNotNull(if (Backup.separate(f)) tr("files.separate") else null, f.folder.takeIf { folder == null && it.isNotEmpty() }, fmtSize(f.size), fmtTime(f.modified)).joinToString(" · ") + if (here) tr("files.onPhoneTag") else "",
              onClick = if (picked != null) ({ toggle(listOf(f.id), !on) }) else if (busyId.isNotEmpty()) null else ({ openDrive(f) }),
              onLongClick = { if (downloading.isEmpty()) toggle(listOf(f.id), !on) },
            ) {
              if (picked == null) {
                if (busyId == f.id) Spinner(c.accent, modifier = Modifier.padding(horizontal = 10.dp))
                else {
                  IconBtn(I.dotsVertical, label = tr("files.more")) { if (busyId.isEmpty() && downloading.isEmpty()) fileMenu = f }
                }
              }
            }
          }
        }
      }
    }
    data != null -> T(
      if (needle.isNotEmpty()) tr("files.driveNoMatch", query.trim()) else if (folder != null) tr("files.driveFolderEmpty") else tr("files.driveEmpty"),
      Type.body, c.sub, Modifier.fillMaxWidth().padding(top = 40.dp), align = TextAlign.Center,
    )
  }
  fileMenu?.let { f ->
    var scan by remember(f) { mutableStateOf<ScanDoc?>(null) }
    LaunchedEffect(f) { scan = withContext(Dispatchers.IO) { Backup.sourceScan(f) } }
    ModalBottomSheet({ fileMenu = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface) {
      Column(Modifier.padding(horizontal = 14.dp).navigationBarsPadding()) {
        T(f.name, Type.bold, modifier = Modifier.padding(10.dp), maxLines = 2)
        val pick = { run: () -> Unit -> { fileMenu = null; run() } }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
          MenuRow(I.fileDocumentEditOutline, tr("files.open"), onClick = pick { openDrive(f) })
          scan?.let { source ->
            MenuRow(I.fileDocumentEditOutline, tr("files.editScan"), onClick = pick {
              act(f) {
                val id = if (source.driveId != null) source.id else withContext(Dispatchers.IO) {
                  forkDriveScan(source, File(Backup.fetch(f).path), f)
                }
                nav.scan(id)
              }
            })
          }
          if (Viewer.supported) MenuRow(I.pencilOutline, tr("files.driveEdit"), onClick = pick {
            act(f) { nav.editDrive(Backup.fetch(f).path, f) }
          })
          MenuRow(I.downloadOutline, tr("files.downloadSaved"), onClick = pick {
            if (Backup.localExists(f)) collision = f else download(listOf(f))
          })
          MenuRow(I.shareVariantOutline, tr("files.share"), onClick = pick { act(f) { Backup.fetch(f).let { share(it.path, it.name) } } })
          for (word in listOf(true, false)) MenuRow(if (word) I.fileWordOutline else I.fileImageOutline, tr(if (word) "files.saveWord" else "files.saveJpeg"), onClick = pick {
            act(f) { exportFile = Saved(f.name, Backup.fetch(f).path, f.size, f.modified) to word }
          })
          MenuRow(I.pencilOutline, tr("files.rename"), onClick = pick { renameFile = f })
          MenuRow(I.folderMoveOutline, tr("files.move"), onClick = pick { moveFile = f })
        }
        MenuRow(I.deleteOutline, tr("files.remoteDelete"), color = fileDeleteColor, onClick = pick { deleteFile = f })
      }
    }
  }
  exportFile?.let { (pdf, word) -> ExportDialog(pdf, word) { exportFile = null } }
  collision?.let { f ->
    AppDialog({ collision = null }, tr("files.copyTitle"), f.name) {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        MenuRow(I.downloadOutline, tr("files.copyNew"), tr("files.copyHint")) {
          collision = null
          act(f) { Backup.downloadExisting(f, replace = false) }
        }
        MenuRow(I.restore, tr("files.replaceOld"), tr("files.replaceHint"), fileDeleteColor) {
          collision = null
          act(f) { Backup.downloadExisting(f, replace = true) }
        }
        Btn(tr("files.cancel"), Modifier.fillMaxWidth(), kind = BtnKind.Secondary) { collision = null }
      }
    }
  }
  renameFile?.let { f ->
    PromptDialog(tr("files.renameFile"), stem(f.name), tr("files.renameBody", f.name), tr("files.fileName"), tr("files.save"), onClose = { renameFile = null }, onSubmit = { typed ->
      act(f) { Backup.changeDriveFile(f, cleanName(typed.trim()).removeSuffix(".pdf") + ".pdf", f.folder) }
    })
  }
  moveFile?.let { f ->
    AppDialog({ moveFile = null }, tr("files.move"), f.name) {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        val targets = (listOf("") + data?.folders.orEmpty()) - f.folder
        if (targets.isEmpty()) T(tr("files.noFolders"), Type.small, c.sub)
        targets.forEach { dest ->
          MenuRow(I.folderOutline, dest.ifEmpty { tr("files.allRoot") }) {
            moveFile = null
            act(f) { Backup.changeDriveFile(f, f.name, dest) }
          }
        }
      }
    }
  }
  deleteFile?.let { f ->
    ConfirmDialog(tr("files.remoteDelete"), tr("files.remoteBody", f.name), tr("files.delete"), danger = true, onDismiss = { deleteFile = null }) {
      deleteFile = null
      act(f) { Backup.changeDriveFile(f, null, f.folder) }
    }
  }
  val folderAct = { name: String, fn: suspend () -> Unit ->
    scope.launch {
      busyId = name
      error = ""
      try { fn() } catch (e: Exception) { error = Backup.describe(e) }
      busyId = ""
    }
    Unit
  }
  folderMenu?.let { name ->
    val inside = all.filter { it.folder == name }
    val toGet = inside.filter { !Backup.isOnPhone(it) }
    ModalBottomSheet({ folderMenu = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface) {
      Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 18.dp).navigationBarsPadding()) {
        T(name, Type.bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), maxLines = 1)
        val pick = { run: () -> Unit -> { folderMenu = null; run() } }
        MenuRow(
          I.downloadOutline, tr("files.downloadAll"),
          if (toGet.isEmpty()) tr("files.onPhoneHere") else "${pluralTr(toGet.size, "word.file.one", "word.file.many")} · ${fmtSize(toGet.sumOf { it.size })}",
          onClick = pick { if (downloading.isEmpty()) download(toGet) },
        )
        MenuRow(I.pencilOutline, tr("files.rename"), onClick = pick { renaming = name })
        MenuRow(I.deleteOutline, tr("files.delete"), color = fileDeleteColor, onClick = pick { deleting = name })
      }
    }
  }
  renaming?.let { name ->
    PromptDialog(tr("files.renameFolder"), name, tr("files.renamedBody"), tr("files.folderName"), tr("files.save"), onClose = { renaming = null }) { typed ->
      folderAct(name) { Backup.renameFolder(name, typed) }
    }
  }
  deleting?.let { name ->
    ConfirmDialog(
      tr("files.deleteFolderTitle"), tr("files.deleteFolderDrive", name, pluralTr(all.count { it.folder == name }, "word.file.one", "word.file.many")),
      tr("files.delete"), danger = true, requireTyping = "confirm", onDismiss = { deleting = null },
    ) { folderAct(name) { Backup.deleteFolder(name) } }
  }

  T(
    if (picked != null) tr("files.pickHint") else tr("files.holdHint"),
    Type.small.copy(fontSize = Type.small.fontSize * 0.9f), c.faint, Modifier.fillMaxWidth().padding(top = 12.dp), align = TextAlign.Center,
  )
}
