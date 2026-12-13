package com.tscanner

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsTab() {
  val files = remember(Store.version) { listAllFiles() }
  var clearConfirm by remember { mutableStateOf(false) }
  var wiping by remember { mutableStateOf(false) }
  var terms by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val version = remember { runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }.getOrNull() ?: "" }

  Screen {
    LargeTitle(tr("settings.title"))

    GroupLabel(tr("settings.language"), first = true)
    LanguagePicker()

    GroupLabel(tr("settings.appearance"))
    ThemePicker()

    GroupLabel(tr("settings.storage"))
    Group {
      ListRow(tr("settings.savedFiles"), first = true, lead = { Lead(I.folderOutline) }, value = files.size.toString())
      ListRow(tr("settings.spaceUsed"), lead = { Lead(I.harddisk) }, value = fmtSize(files.sumOf { it.size }))
      ListRow(
        tr("settings.deleteAll"), lead = { Lead(I.trashCanOutline, true) }, danger = true, value = if (wiping) tr("settings.deleting") else null,
        onClick = if (wiping) null else ({
          if (files.isNotEmpty() || FileRecovery.hasStoredFiles()) clearConfirm = true
        }),
      )
    }

    if (Viewer.supported) {
      GroupLabel(tr("settings.opening"))
      Group { DefaultPdfRow() }
    }

    GroupLabel(tr("settings.scanning"))
    Group {
      ListRow(
        tr("settings.scanSearchable"), first = true, lead = { Lead(I.textRecognition) },
        subtitle = tr("settings.scanSearchableBody"),
        onClick = { ScanPrefs.save(!ScanPrefs.searchable) },
      ) { Toggle(ScanPrefs.searchable) { ScanPrefs.save(it) } }
    }

    GroupLabel(tr("settings.drive"))
    DriveBackup()

    GroupLabel(tr("settings.privacy"))
    Group {
      ListRow(tr("settings.onPhone"), first = true, lead = { Lead(I.cellphoneLock) }, subtitle = tr("settings.onPhoneBody"))
      ListRow(tr("settings.offline"), lead = { Lead(I.airplane) }, subtitle = tr("settings.offlineBody"))
    }

    GroupLabel(tr("settings.about"))
    Group {
      ListRow(tr("settings.version"), first = true, lead = { Lead(I.informationOutline) }, value = version)
      ListRow(tr("settings.engine"), lead = { Lead(I.codeTags) }, value = "PdfBox")
      ListRow(tr("settings.terms"), lead = { Lead(I.shieldCheckOutline) }, chevron = true, onClick = { terms = true })
    }
  }

  if (terms) FullSheet({ terms = false }) { Consent(onClose = { terms = false }) }
  if (clearConfirm) {
    ConfirmDialog(
      tr("settings.deleteAllTitle"), tr("settings.deleteAllBody"),
      tr("settings.deleteAllAction"), danger = true, requireTyping = "confirm", onDismiss = { clearConfirm = false },
    ) {
      wiping = true
      scope.launch {
        try {
          kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Backup.keepInDriveOnly(listAllFiles().map { it.path })
            clearFiles()
          }
        }
        finally { wiping = false }
      }
    }
  }
}

@Composable
private fun DriveBackup() {
  val scope = rememberCoroutineScope()
  val state = Backup.state
  val syncing = Backup.syncing
  var busy by remember { mutableStateOf(false) }
  var confirmOn by remember { mutableStateOf(false) }
  var confirmOff by remember { mutableStateOf(false) }
  var startError by remember { mutableStateOf("") }
  val connect = {
    if (!busy) {
      busy = true
      startError = ""
      scope.launch {
        try { Backup.connect() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { startError = Backup.describe(e) }
        finally { busy = false }
      }
    }
  }
  Group {
    ListRow(
      tr("settings.driveTitle"), first = true, lead = { Lead(I.googleDrive) },
      subtitle = if (state.enabled) state.email else tr("settings.driveSubtitle"),
    ) {
      if (busy) Spinner(c.accent) else Toggle(state.enabled) { enabled ->
        if (enabled) confirmOn = true else confirmOff = true
      }
    }
    if (state.enabled) {
      val status = when {
        syncing -> tr("settings.driveSyncing")
        state.error != null -> tr("settings.driveAttention")
        state.lastSync != null -> tr("settings.driveSynced", fmtDate(state.lastSync))
        else -> tr("settings.driveNotYet")
      }
      ListRow(tr("settings.driveStatus"), lead = { Lead(I.cloudSyncOutline) }, value = status)
      ListRow(tr("settings.syncNow"), lead = { Lead(I.sync) }, onClick = if (syncing || busy) null else ({ Backup.syncNow(); Unit }))
      ListRow(tr("settings.changeAccount"), lead = { Lead(I.accountSwitchOutline) }, onClick = if (busy) null else ({ confirmOn = true }))
    }
  }
  val problem = startError.ifEmpty { if (state.enabled && !syncing) state.error.orEmpty() else "" }
  if (problem.isNotEmpty()) T(problem, Type.small, c.accent, Modifier.padding(top = 8.dp))
  if (confirmOn) {
    ConfirmDialog(
      tr("settings.driveConfirmTitle"), tr("settings.driveConfirmBody"),
      tr("settings.chooseAccount"), onDismiss = { confirmOn = false }, onConfirm = connect,
    )
  }
  if (confirmOff) {
    ConfirmDialog(
      tr("settings.driveOffTitle"), tr("settings.driveOffBody"),
      tr("settings.turnOff"), onDismiss = { confirmOff = false },
    ) {
      busy = true
      startError = ""
      scope.launch {
        try { Backup.disable() } finally { busy = false }
      }
    }
  }
}

@Composable
fun Lead(glyph: Int, danger: Boolean = false) {
  Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { Icon(glyph, 20.dp, if (danger) c.accent else c.sub) }
}

@Composable
private fun LanguagePicker() {
  Segmented(
    listOf(AppLang.ID to "Bahasa Indonesia", AppLang.EN to "English"),
    Lang.pref,
  ) { Lang.set(it) }
}

@Composable
private fun ThemePicker() {
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    listOf(
      ThemePref.System to tr("settings.theme.system"),
      ThemePref.Light to tr("settings.theme.light"),
      ThemePref.Dark to tr("settings.theme.dark"),
    ).forEach { (p, label) ->
      val on = ThemeState.pref == p
      val border by animateColorAsState(if (on) c.accent else c.lineStrong, tween(220), label = "theme")
      val width by animateDpAsState(if (on) 2.5.dp else 1.dp, tween(220), label = "themeW")
      val shape = RoundedCornerShape(Radius.control)
      Column(Modifier.weight(1f).tap(scaleTo = 0.95f, label = label) { ThemeState.set(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(88.dp).clip(shape).border(width, border, shape)) {
          if (p == ThemePref.System) {
            Mini(LightPalette, Modifier.weight(1f))
            Mini(DarkPalette, Modifier.weight(1f))
          } else Mini(if (p == ThemePref.Light) LightPalette else DarkPalette, Modifier.weight(1f))
        }
        T(label, if (on) Type.bold.copy(fontSize = Type.small.fontSize) else Type.small, if (on) c.ink else c.sub, Modifier.padding(top = 8.dp))
      }
    }
  }
}

// A tiny drawing of the app in that palette: a title, the hero card, the floating bar.
@Composable
private fun Mini(p: Palette, modifier: Modifier) {
  Column(modifier.fillMaxHeight().background(p.bg).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(Modifier.height(6.dp).fillMaxWidth(0.65f).background(p.ink, RoundedCornerShape(3.dp)))
    Box(Modifier.weight(1f).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(p.hero), RoundedCornerShape(5.dp)))
    Box(Modifier.height(7.dp).fillMaxWidth(0.8f).align(Alignment.CenterHorizontally).background(p.panel, RoundedCornerShape(4.dp)))
  }
}
