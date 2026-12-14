package com.tscanner

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

// Outputs live in the app's files folder ("T-Scanner", one level of folders) so they survive restarts; the cache can
// be purged by the OS.

data class Saved(val name: String, val path: String, val size: Long, val modified: Long)
data class Folder(val name: String, val path: String)

/** A file chosen as a tool's input: from the device (copied into the cache), from Files, or from Drive. */
@Serializable
data class Picked(val name: String, val path: String, val size: Long? = null)

object Store {
  /** Bumped on every change to saved files, so screens showing them read the folder again. */
  var version by mutableIntStateOf(0)
    private set

  fun changed() {
    version++
    syncSoon() // mirrored to Google Drive when sync is on
  }

  /** For changes sync itself made (downloads, deletions from Drive): show them, without syncing again. */
  fun refreshOnly() {
    version++
  }
}

private val BAD = Regex("[\\\\/:*?\"<>|]+")
fun cleanName(s: String) = s.replace(BAD, "_").trim()

/** The name of the folder the app keeps its own files in. */
const val ROOT_NAME = "T-Scanner"

/** Folder name used before the rebrand: renamed in place on first start so saved files stay where they were. */
private const val LEGACY_ROOT_NAME = "PDF Tools"

fun rootFolder(): File {
  val dir = File(appContext.filesDir, ROOT_NAME)
  if (!dir.exists()) {
    val legacy = File(appContext.filesDir, LEGACY_ROOT_NAME)
    if (legacy.isDirectory) legacy.renameTo(dir)
  }
  dir.mkdirs()
  return dir
}

fun createFolder(name: String): Folder = synchronized(FileRecovery) {
  val clean = cleanName(name).takeUnless { it.isEmpty() || it == "." || it == ".." } ?: "New Folder"
  var d = File(rootFolder(), clean)
  var i = 2
  while (d.exists()) d = File(rootFolder(), "$clean (${i++})")
  check(d.mkdir()) { "Couldn't create the folder." }
  Store.changed()
  Folder(d.name, d.path)
}

fun listFolders(): List<Folder> = rootFolder().listFiles()?.filter { it.isDirectory }?.map { Folder(it.name, it.path) }
  ?.sortedBy { it.name.lowercase() } ?: emptyList()

fun renameFolder(path: String, newName: String) {
  val clean = cleanName(newName)
  val d = File(path)
  if (clean.isEmpty() || !d.exists() || d.name == clean) return
  val target = File(rootFolder(), clean)
  if (target.exists()) return // avoid collision with an existing folder
  FileRecovery.move(d, target)
  relinkFolder(d.path, target.path)
  Store.changed()
}

private fun insideRoot(path: String) = File(path).canonicalPath.startsWith(rootFolder().canonicalPath + File.separator)

/** A file in the app's own Files (not a copy of something opened from another app or the phone's storage). */
fun inFiles(path: String) = insideRoot(path)

// Only ever deletes inside the app's "T-Scanner" folder: never a file the user picked from their own storage.
fun removeFolder(path: String) {
  if (!insideRoot(path)) return
  FileRecovery.trash(File(path))
  Store.changed()
}

fun removeFile(path: String) {
  if (!insideRoot(path)) return
  FileRecovery.trash(File(path))
  Store.changed()
}

fun clearFiles() = synchronized(FileRecovery) {
  unlinkSavedScanPdfs()
  rootFolder().deleteRecursively()
  FileRecovery.clear()
  rootFolder()
  Store.changed()
}

// Never overwrites: "Report-merged.pdf" becomes "Report-merged (2).pdf" if taken.
private fun freeFile(base: String, ext: String, dir: File = rootFolder()): File {
  dir.mkdirs()
  val clean = cleanName(base).ifEmpty { "document" }
  var f = File(dir, "$clean.$ext")
  var i = 2
  while (f.exists()) f = File(dir, "$clean (${i++}).$ext")
  return f
}

private fun moveInto(f: File, dir: File): File {
  val dot = f.name.lastIndexOf('.')
  val target = freeFile(if (dot > 0) f.name.substring(0, dot) else f.name, if (dot > 0) f.name.substring(dot + 1) else "pdf", dir)
  FileRecovery.move(f, target)
  return target
}

fun moveFile(path: String, folderPath: String) = synchronized(FileRecovery) {
  val f = File(path).takeIf { it.exists() } ?: return@synchronized
  relinkPdf(path, moveInto(f, File(folderPath)).toSaved()) // a scan's PDF stays linked to its scan wherever it goes
  Store.changed()
}

fun moveFileToRoot(path: String) = moveFile(path, rootFolder().path)

private fun File.toSaved() = Saved(name, path, length(), lastModified())

fun saveBytes(base: String, ext: String, bytes: ByteArray, folder: String? = null): Saved {
  val tmp = File.createTempFile("save-", ".part", appContext.cacheDir)
  try {
    tmp.writeBytes(bytes)
    return adoptTemp(tmp, base, ext, folder)
  } finally {
    tmp.delete()
  }
}

/** saveBytes() for output already written to the cache: moved in under a free name. */
fun adoptTemp(tmp: File, base: String, ext: String, folder: String? = null): Saved = synchronized(FileRecovery) {
  val f = freeFile(base, ext, folder?.let(::File) ?: rootFolder())
  if (!tmp.renameTo(f)) { tmp.copyTo(f); tmp.delete() }
  Store.changed()
  f.toSaved()
}

/** Keeps the extension; a name that's taken gets " (2)" like any save. Returns the file under its new name. */
fun renameFile(f: Saved, newName: String): Saved {
  val ext = f.name.substringAfterLast('.', "pdf")
  val base = newName.trim().replace(Regex("\\.$ext$", RegexOption.IGNORE_CASE), "")
  if (base.isEmpty() || "$base.$ext" == f.name) return f
  val src = File(f.path)
  val dest = freeFile(base, ext, src.parentFile ?: rootFolder())
  FileRecovery.move(src, dest)
  Store.changed() // Drive sync spots the same content under a new name and renames it there too
  return f.copy(name = dest.name, path = dest.path)
}

fun listFiles(folder: String? = null): List<Saved> =
  (folder?.let(::File) ?: rootFolder()).listFiles()?.filter { it.isFile }?.map { it.toSaved() }?.sortedByDescending { it.modified } ?: emptyList()

/** Every file across the root and all folders (for global search), newest first. */
fun listAllFiles(): List<Saved> = (listFiles() + listFolders().flatMap { listFiles(it.path) }).sortedByDescending { it.modified }

/** Preview outputs live in the cache and are pruned, so nothing lands in Files until the user runs the tool. */
fun saveTemp(name: String, bytes: ByteArray): File {
  val d = File(appContext.cacheDir, "preview").apply { mkdirs() }
  // Older previews are pruned, not wiped: the part the user is still reading in their PDF app must not vanish.
  d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { it.delete() }
  return File(d, "${System.currentTimeMillis()}-${cleanName(name)}").apply { writeBytes(bytes) }
}

private val MIME = mapOf(
  "pdf" to "application/pdf", "zip" to "application/zip", "jpg" to "image/jpeg", "png" to "image/png", "txt" to "text/plain",
  "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
  "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
)

fun mimeOf(name: String) = MIME[name.substringAfterLast('.', "").lowercase()] ?: "application/octet-stream"

private fun contentUri(file: File): Uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", file)

/** Shares through the system sheet. */
fun share(path: String, name: String = File(path).name) {
  val send = Intent(Intent.ACTION_SEND).apply {
    type = mimeOf(name)
    putExtra(Intent.EXTRA_STREAM, contentUri(File(path)))
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  }
  val ctx = hostActivity ?: appContext
  ctx.startActivity(Intent.createChooser(send, null).apply { if (ctx === appContext) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
}

private val readableTypes = setOf("pdf", "txt", "docx", "xlsx", "pptx")

internal fun incomingName(display: String?, providerType: String?, intentType: String?): String? {
  val name = cleanName(display.orEmpty()).trim('.').ifEmpty { "document" }
  if (name.substringAfterLast('.', "").lowercase() in readableTypes) return name
  val ext = listOfNotNull(providerType, intentType).firstNotNullOfOrNull { type ->
    readableTypes.find { MIME[it] == type.substringBefore(';').trim().lowercase() }
  } ?: return null
  return "$name.$ext"
}

fun openFile(path: String, name: String = File(path).name) {
  val inApp = Viewer.open
  val ext = name.substringAfterLast('.', "").lowercase()
  val readable = ext in readableTypes
  if (readable && inApp != null) return inApp(path, name)
  openExternally(path, name)
}

/** Hands the file to whichever app the phone uses for its type. ZIPs (and phones with no PDF app) get the share sheet. */
fun openExternally(path: String, name: String = File(path).name) {
  if (name.lowercase().endsWith(".zip")) return share(path, name)
  val view = Intent(Intent.ACTION_VIEW).apply {
    setDataAndType(contentUri(File(path)), mimeOf(name))
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  }
  val ctx = hostActivity ?: appContext
  // When T-Scanner is the default PDF app, a plain "view" would come straight back here: offer every other app instead.
  val pick = if (name.substringAfterLast('.', "").lowercase() !in readableTypes) view
  else Intent.createChooser(view, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(appContext, "com.tscanner.PdfHandler")))
  try {
    ctx.startActivity(pick.apply { if (ctx === appContext) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
  } catch (_: ActivityNotFoundException) {
    share(path, name)
  }
}

fun openUrl(url: String) {
  try {
    hostActivity?.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
  } catch (_: ActivityNotFoundException) {}
}

fun shareText(text: String) {
  hostActivity?.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, null))
}

private fun displayName(uri: Uri): String? = try {
  appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
    if (c.moveToFirst()) c.getString(0) else null
  }
} catch (_: Exception) {
  null
}

/** Copies a picked document into the cache, so tools read an ordinary file however the picker handed it over. */
private fun copyIn(uri: Uri, fallback: String): Picked? {
  val name = displayName(uri) ?: fallback
  val dir = File(appContext.cacheDir, "picked/${System.nanoTime()}").apply { mkdirs() }
  val out = File(dir, cleanName(name).ifEmpty { fallback })
  return try {
    appContext.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } } ?: return null
    Picked(name, out.path, out.length())
  } catch (_: Exception) {
    null
  }
}

object Incoming {
  class Request(val uri: Uri?, val type: String?)
  var request by androidx.compose.runtime.mutableStateOf<Request?>(null)
}

// External requests can supply arbitrary URIs. Never expose our own private files via the viewer.
suspend fun importIncoming(request: Incoming.Request): Picked? = withContext(Dispatchers.IO) {
  val uri = request.uri ?: return@withContext null
  val resolver = appContext.contentResolver
  val display = when (uri.scheme) {
    "content" -> {
      if (uri.authority.isNullOrBlank()) return@withContext null
      if (uri.authority?.substringAfterLast('@') == "${appContext.packageName}.files" &&
        uri.path != "/cache/Welcome to T-Scanner.pdf") return@withContext null
      displayName(uri)
    }
    "file" -> {
      val file = File(uri.path ?: return@withContext null).canonicalFile
      if (!file.path.startsWith("/storage/") || !file.isFile) return@withContext null
      file.name
    }
    else -> return@withContext null
  }
  val name = incomingName(display, runCatching { resolver.getType(uri) }.getOrNull(), request.type) ?: return@withContext null
  val ext = name.substringAfterLast('.').lowercase()
  val out = File.createTempFile("incoming-", ".$ext", File(appContext.cacheDir, "picked").apply { mkdirs() })
  try {
    val max = if (ext == "pdf") 512L else if (ext == "txt") 4L else 64L
    val input = resolver.openInputStream(uri) ?: throw java.io.IOException()
    input.use { source -> out.outputStream().use { dest ->
      val bytes = ByteArray(65536)
      var total = 0L
      while (true) {
        ensureActive()
        val n = source.read(bytes)
        if (n < 0) break
        total += n
        if (total > max * 1024 * 1024) fail(tr("read.large"))
        dest.write(bytes, 0, n)
      }
    } }
    Picked(name, out.path, out.length())
  } catch (e: Exception) {
    out.delete()
    throw e
  }
}

suspend fun importIncoming(uri: Uri): Picked? = withContext(Dispatchers.IO) { copyIn(uri, "document.pdf") }

/** The system document picker for PDFs. Empty when closed. */
suspend fun pickPdfs(multi: Boolean): List<Picked> {
  val types = arrayOf("application/pdf")
  val uris = if (multi) awaitResult(ActivityResultContracts.OpenMultipleDocuments(), types)
  else listOfNotNull(awaitResult(ActivityResultContracts.OpenDocument(), types))
  return withContext(Dispatchers.IO) { uris.mapNotNull { copyIn(it, "document.pdf") } } // a big PDF must not copy on the main thread
}

/** The system photo picker. Empty when closed. */
suspend fun pickImages(multi: Boolean, maxItems: Int = Int.MAX_VALUE): List<Picked> {  val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
  val uris = if (multi) awaitResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems), req)
  else listOfNotNull(awaitResult(ActivityResultContracts.PickVisualMedia(), req))
  if (uris.size > maxItems) fail("Choose at most $maxItems photos.")
  return withContext(Dispatchers.IO) { uris.mapNotNull { copyIn(it, "image.jpg") } }
}

/** The system document picker for Word, Excel and PowerPoint files. Empty when closed. */
suspend fun pickOffice(): List<Picked> {
  val types = arrayOf(
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "text/markdown", "text/plain",
  )
  val uri = awaitResult(ActivityResultContracts.OpenDocument(), types) ?: return emptyList()
  return withContext(Dispatchers.IO) { listOfNotNull(copyIn(uri, "document.docx")) }
}

fun mimeOfPicked(path: String): String? = try {
  val head = File(path).inputStream().use { s -> ByteArray(4).also { s.read(it) } }
  when {
    head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() -> "image/png"
    head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> "image/jpeg"
    else -> null
  }
} catch (_: Exception) {
  null
}

/**
 * Copies a saved file to a folder the user picks (Downloads, an SD card…). Returns that folder's name, or "" if the
 * picker was closed. Android adds " (1)" itself when the name is taken there.
 */
suspend fun saveToDevice(f: Saved): String {
  val tree = awaitResult(ActivityResultContracts.OpenDocumentTree(), null) ?: return ""
  val cr = appContext.contentResolver
  val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
  withContext(Dispatchers.IO) {
    val doc = DocumentsContract.createDocument(cr, parent, mimeOf(f.name), f.name) ?: error("Couldn't save there. Pick another folder.")
    cr.openOutputStream(doc)?.use { out -> File(f.path).inputStream().use { it.copyTo(out) } }
  }
  return Uri.decode(tree.toString()).split('/', ':').lastOrNull { it.isNotEmpty() } ?: "your folder" // …/tree/primary:Download -> Download
}

/** Save as Word doc / Save as JPEG: converted, then moved in next to the PDF (not synced: Drive sync is PDFs only). */
fun exportAs(pdf: Saved, toWord: Boolean): Saved {
  val tmp = if (toWord) pdfToDocx(pdf.path) else pdfToJpeg(pdf.path)
  try {
    return synchronized(FileRecovery) {
      val dir = File(pdf.path).parentFile?.takeIf { it.isDirectory && File(pdf.path).isFile }
      adoptTemp(tmp, pdf.name.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), ""), tmp.extension, dir?.path)
    }
  } finally {
    tmp.delete()
  }
}
