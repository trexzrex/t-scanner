package com.tscanner

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Setting(val key: String, val icon: Int) {
  Language("settings.language", R.drawable.settings_language),
  Reader("settings.reader", R.drawable.settings_reader),
  Storage("settings.storage", R.drawable.settings_storage),
  Drive("settings.drive", R.drawable.settings_drive),
  Privacy("settings.privacy", R.drawable.settings_privacy),
  About("settings.about", R.drawable.settings_about),
}

internal fun storageSummary(count: Int, size: String) =
  "${pluralTr(count, "word.file.one", "word.file.many")} · $size"

@Composable
internal fun SettingsTab(updateCheck: UpdateCheck) {
  var detail by remember { mutableStateOf<Setting?>(null) }
  val files = remember(Store.version) { listAllFiles() }
  var clearConfirm by remember { mutableStateOf(false) }
  var wiping by remember { mutableStateOf(false) }
  var terms by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val version = remember { runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }.getOrNull() ?: "" }

  val used = remember(files) { fmtSize(files.sumOf { it.size }) }
  val drive = Backup.state
  Screen {
    T(tr("settings.title"), Type.homeBrand, modifier = Modifier.padding(top = 2.dp, bottom = 15.dp))
    ThemePicker()
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
      SettingRow(Setting.Language, if (Lang.pref == AppLang.ID) "Indonesia" else "English") { detail = it }
      val reader = when (val holder = currentPdfReader()) {
        DefaultPdf.Holder.Us -> "T-Scanner"
        DefaultPdf.Holder.Nobody -> tr("settings.chooseReader")
        is DefaultPdf.Holder.Other -> holder.label
      }
      SettingRow(Setting.Reader, reader, divider = true) { detail = it }
    }
    SettingsGroup(tr("settings.files")) {
      SettingRow(Setting.Storage, storageSummary(files.size, used)) { detail = it }
      val status = when {
        !drive.enabled -> tr("settings.disconnected")
        Backup.syncing -> tr("settings.driveSyncing")
        drive.error != null -> tr("settings.driveAttention")
        else -> tr("settings.connected")
      }
      SettingRow(Setting.Drive, status, divider = true) { detail = it }
    }
    SettingsGroup(tr("settings.app")) {
      SettingRow(Setting.Privacy) { detail = it }
      SettingRow(Setting.About, version, divider = true) { detail = it }
      ListRow(tr("update.check"), lead = { Lead(I.sync) },
        subtitle = if (updateCheck.manual) tr("update.checking") else updateCheck.message?.let { tr(it) },
        onClick = if (updateCheck.manual) null else updateCheck::start)
    }
    SettingsGroup(tr("settings.feedback")) {
      ListRow(tr("settings.bug"), first = true, subtitle = tr("settings.publicIssue"), chevron = true,
        onClick = { openUrl("https://github.com/trexzrex/t-scanner/issues/new?template=bug.md") })
      ListRow(tr("settings.idea"), subtitle = tr("settings.publicIssue"), chevron = true,
        onClick = { openUrl("https://github.com/trexzrex/t-scanner/issues/new?template=idea.md") })
      ListRow(tr("settings.creator"), value = "@athaar.mp", chevron = true,
        onClick = { openUrl("https://www.instagram.com/athaar.mp/") })
    }
  }

  detail?.let { page ->
    AppDialog({ detail = null }, tr(page.key)) {
      Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
        when (page) {
          Setting.Language -> LanguagePicker { detail = null }
          Setting.Reader -> DefaultPdfRow()
          Setting.Drive -> DriveBackup()
          Setting.Storage -> {
            ListRow(tr("settings.savedFiles"), first = true, value = files.size.toString())
            ListRow(tr("settings.spaceUsed"), value = used)
            ListRow(tr("settings.deleteAll"), lead = { Lead(I.trashCanOutline, true) }, danger = true,
              value = if (wiping) tr("settings.deleting") else null,
              onClick = if (wiping) null else ({
                if (files.isNotEmpty() || FileRecovery.hasStoredFiles()) clearConfirm = true
              }))
          }
          Setting.Privacy -> {
            ListRow(tr("settings.onPhone"), first = true, subtitle = tr("settings.onPhoneBody"))
            ListRow(tr("settings.offline"), subtitle = tr("settings.offlineBody"))
          }
          Setting.About -> {
            ListRow(tr("settings.version"), first = true, value = version)
            ListRow(tr("settings.engine"), value = "PdfBox")
            ListRow(tr("settings.terms"), chevron = true, onClick = { terms = true })
          }
        }
      }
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
private fun LanguagePicker(close: () -> Unit) {
  Column(Modifier.selectableGroup()) {
    for ((lang, label) in listOf(AppLang.ID to "Bahasa Indonesia", AppLang.EN to "English")) {
      val selected = lang == Lang.pref
      Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected, role = Role.RadioButton) {
        Lang.set(lang)
        close()
      }, verticalAlignment = Alignment.CenterVertically) {
        T(label, Type.item, modifier = Modifier.weight(1f))
        if (selected) Icon(I.check, 22.dp, c.accent)
      }
    }
  }
}

@Composable
private fun ThemePicker() {
  val reveal = LocalThemeReveal.current
  val systemDark = isSystemInDarkTheme()
  var sun by remember { mutableStateOf(Offset.Unspecified) }
  var moon by remember { mutableStateOf(Offset.Unspecified) }
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surface)) {
    Image(painterResource(R.drawable.settings_panorama), null, Modifier.fillMaxWidth().aspectRatio(354f / 104f).onGloballyPositioned {
      val p = it.positionInRoot()
      sun = p + Offset(it.size.width * 264f / 1416, it.size.height * 180f / 416)
      moon = p + Offset(it.size.width * 1176f / 1416, it.size.height * 150f / 416)
    })
    Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 8.dp, vertical = 6.dp)) {
      listOf(ThemePref.System to "settings.theme.system", ThemePref.Light to "settings.theme.light",
        ThemePref.Dark to "settings.theme.dark").forEach { (theme, key) ->
        val selected = ThemeState.pref == theme
        val shape = RoundedCornerShape(18.dp)
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
          .then(if (selected) Modifier.background(c.accentSoft) else Modifier)
          .selectable(selected, role = Role.RadioButton) {
            val night = theme == ThemePref.Dark || (theme == ThemePref.System && systemDark)
            if (!selected) reveal(theme, if (night) moon else sun, night)
          },
          horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
          if (selected) Icon(I.check, 20.dp, c.accent, Modifier.padding(end = 5.dp))
          T(tr(key), if (selected) Type.bold else Type.med, if (selected) c.accentInk else c.sub, align = TextAlign.Center)
        }
      }
    }
  }
}

@Composable
private fun SettingsGroup(title: String? = null, content: @Composable () -> Unit) {
  if (title != null) T(title, Type.homeHeading.copy(fontSize = 18.sp, lineHeight = 26.sp),
    modifier = Modifier.padding(top = 14.dp, bottom = 12.dp))
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface)) { content() }
}

@Composable
private fun SettingRow(page: Setting, value: String = "", divider: Boolean = false, open: (Setting) -> Unit) {
  if (divider) Box(Modifier.fillMaxWidth().padding(start = 52.dp, end = 20.dp).height(1.dp).background(c.line.copy(alpha = 0.55f)))
  Row(Modifier.fillMaxWidth().heightIn(min = if (divider) 59.dp else 60.dp)
    .tap(pressed = c.sunken) { open(page) }.padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically) {
    Image(painterResource(page.icon), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(c.accent))
    T(tr(page.key), Type.item, modifier = Modifier.weight(1f).padding(start = 14.dp, end = 6.dp))
    if (value.isNotBlank()) T(value, Type.small, c.sub, Modifier.widthIn(max = 134.dp), maxLines = 2, align = TextAlign.End)
    Icon(I.chevronRight, 18.dp, c.sub, Modifier.padding(start = 10.dp))
  }
}
