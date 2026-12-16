package com.tscanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Calendar

// A scan is a draft document: original photos plus every edit as settings, so crops, filters and strokes can be redone
// any time, even after the PDF was saved. Stored under files/scans/<id>/doc.json, the same place the Expo app used.

@Serializable
data class Stroke(val shape: String = "path", val points: List<Float> = emptyList(), val width: Float = 0.01f, val color: String = "#000000")

@Serializable
data class Shot(
  val src: String, // original photo, never modified
  val width: Int,
  val height: Int,
  val detected: List<Float>? = null, // what auto-detect found, for the crop screen's "Auto-detect"
  val corners: List<Float>? = null, // null = no crop
  val rotation: Int = 0,
  val filter: String = "original",
  val brightness: Float = 0f,
  val contrast: Float = 0f,
  val strokes: List<Stroke> = emptyList(),
  val rev: Int = 1, // bumped on every edit; a render only lands if it's still current
  val out: String? = null, // rendered page image
  val outRev: Int? = null, // the rev `out` was rendered from
  val outW: Int? = null,
  val outH: Int? = null,
  val bg: String? = null, // paper color of the render, cleanup's "Auto" fill
) {
  val rendered get() = out != null && outRev == rev
  val shownW get() = outW ?: width
  val shownH get() = outH ?: height
}

@Serializable
data class ScanPage(val id: String, val kind: String, val size: String, val shots: List<Shot>)

@Serializable
data class PdfRef(@SerialName("uri") val path: String, val name: String, val fingerprint: String? = null)

@Serializable
data class SavedScan(val name: String, val pages: List<ScanPage>, val sig: String = "", val searchable: Boolean? = null)

@Serializable
data class ScanDoc(
  val id: String,
  val name: String,
  val created: Long,
  val modified: Long,
  val pages: List<ScanPage>,
  val pdf: PdfRef? = null,
  val saved: SavedScan? = null, // state at the last Save PDF, for "Discard changes"
  val driveId: String? = null,
  val driveRevision: String = "",
)

val KIND_LABEL = linkedMapOf(
  "whiteboard" to "Whiteboard", "book" to "Book", "doc" to "Document", "id" to "ID card", "card" to "Business card",
  "slide" to "Slides", "text" to "Text", "table" to "Table", "qr" to "QR",
)
// Camera kinds that behave like an ordinary document page (edge detect, Auto-color, page size choices).
val DOC_LIKE = setOf("doc", "slide", "text", "table")
val FILTERS = listOf(
  "original" to "Original color", "auto" to "Auto-color", "light" to "Light text", "gray" to "Grayscale",
  "whiteboard" to "Whiteboard", "evenLight" to "Even lighting", "ink" to "Black & white",
  "crisp" to "Crisp text", "lowInk" to "Low ink",
)
val PAGE_SIZES = listOf(
  "fit" to "Original size", "A4-portrait" to "A4 Portrait", "A4-landscape" to "A4 Landscape", "A5-portrait" to "A5 Portrait",
  "A5-landscape" to "A5 Landscape", "Letter-portrait" to "Letter Portrait", "Letter-landscape" to "Letter Landscape",
  "Legal-portrait" to "Legal Portrait", "Legal-landscape" to "Legal Landscape",
)

fun uid(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) + (1..5).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")

private fun scansRoot() = File(appContext.filesDir, "scans").apply { mkdirs() }
private fun dirOf(id: String) = File(scansRoot(), id).apply { mkdirs() }

fun newDoc(): ScanDoc {
  val d = Calendar.getInstance()
  val name = "Scan ${d.get(Calendar.YEAR)}-${pad2(d.get(Calendar.MONTH) + 1)}-${pad2(d.get(Calendar.DAY_OF_MONTH))} ${pad2(d.get(Calendar.HOUR_OF_DAY))}.${pad2(d.get(Calendar.MINUTE))}"
  return ScanDoc(uid(), name, System.currentTimeMillis(), System.currentTimeMillis(), emptyList())
}

/**
 * A mode's starting edits, like Adobe Scan: auto crop (full frame for whiteboards), Auto-color for paper, original
 * color for cards. Also what Reset goes back to.
 */
fun Shot.withDefaults(kind: String, detected: List<Float>?) = copy(
  corners = if (kind == "whiteboard") null else detected,
  rotation = 0,
  filter = when (kind) { "whiteboard" -> "whiteboard"; "id", "card" -> "original"; else -> "auto" },
  brightness = 0f,
  contrast = 0f,
  strokes = emptyList(),
)

/** Moves a camera/gallery photo into the scan's folder and applies the mode's defaults. */
fun makeShot(docId: String, photo: Photo, kind: String): Shot {
  val dest = File(dirOf(docId), "src-${uid()}.jpg")
  val src = File(pathOf(photo.path))
  if (!src.renameTo(dest)) src.copyTo(dest, true) // gallery files we may not own
  return Shot(dest.path, photo.width, photo.height, photo.corners).withDefaults(kind, photo.corners)
}

/** Renders the shot's settings to a fresh file (a new name each time, so an image never shows a stale copy). */
suspend fun renderShot(docId: String, shot: Shot): Shot = withContext(Dispatchers.Default) {
  val r = DocVision.process(
    appContext, shot.src,
    ProcessOptions(shot.corners, shot.rotation, shot.filter, shot.brightness, shot.contrast, shot.strokes, 2400, File(dirOf(docId), "out-${uid()}.jpg").path),
  )
  shot.copy(out = r.path, outW = r.width, outH = r.height, bg = r.bg, outRev = shot.rev)
}

suspend fun processImage(path: String, o: ProcessOptions): Processed = withContext(Dispatchers.Default) { DocVision.process(appContext, path, o) }

/** Finds the page in an existing photo (gallery import). Corners are null when none is found. */
suspend fun detectPage(path: String): Photo = withContext(Dispatchers.Default) {
  val bmp = DocVision.load(appContext, path, 1600)
  val corners = DocVision.detectBitmap(bmp)?.map { it.toFloat() }
  Photo(path, bmp.width, bmp.height, corners).also { bmp.recycle() } // only the shape matters: corners are fractions
}

/** What to keep of a rendered PDF page: [x, y, w, h] fractions, y from the top. Null when there's nothing to trim. */
suspend fun autoCropPage(path: String): List<Float>? = withContext(Dispatchers.Default) {
  val bmp = DocVision.load(appContext, path, 1200)
  try { DocVision.autoCrop(bmp)?.map { it.toFloat() } } finally { bmp.recycle() }
}

fun deleteQuietly(path: String?) {
  if (path != null) runCatching { File(pathOf(path)).delete() }
}

fun saveDoc(doc: ScanDoc) {
  runCatching { File(dirOf(doc.id), "doc.json").writeText(json.encodeToString(doc.copy(modified = System.currentTimeMillis()))) }
}

fun loadDoc(id: String): ScanDoc? = try {
  json.decodeFromString<ScanDoc>(File(File(scansRoot(), id), "doc.json").readText())
} catch (_: Exception) {
  null
}

fun listDocs(): List<ScanDoc> = (scansRoot().listFiles() ?: emptyArray()).filter { it.isDirectory }
  .mapNotNull { loadDoc(it.name) }.filter { it.pages.isNotEmpty() }.sortedByDescending { it.modified }

fun deleteDoc(id: String) {
  runCatching { File(scansRoot(), id).deleteRecursively() }
}

// Everything a user can change, minus render output, so re-renders don't count as edits.
private fun ScanPage.edits() = listOf(id, kind, size, shots.map { listOf(pathOf(it.src), it.corners, it.rotation, it.filter, it.brightness, it.contrast, it.strokes) })

/** True for a draft that was never saved, or a saved scan edited since. */
fun ScanDoc.isDirty(): Boolean = saved == null || saved.name != name || saved.pages.map { it.edits() } != pages.map { it.edits() }

val ScanDoc.isRendered get() = pages.all { p -> p.shots.all { it.rendered } }

/** Whether saved scans get OCR'd so their text can be searched and copied (Settings → Scanning). On unless turned off. */
object ScanPrefs {
  private val file get() = File(appContext.filesDir, "scan-ocr.txt")
  var searchable by androidx.compose.runtime.mutableStateOf(runCatching { !file.exists() || file.readText().trim() != "off" }.getOrDefault(true))
    private set

  fun save(on: Boolean) {
    searchable = on
    runCatching { file.writeText(if (on) "on" else "off") }
  }
}

private fun pdfFingerprint(file: File): String {
  val digest = MessageDigest.getInstance("SHA-256")
  DigestInputStream(file.inputStream(), digest).use { stream ->
    val buffer = ByteArray(64 * 1024)
    while (stream.read(buffer) != -1) { /* Update digest. */ }
  }
  return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun ownedPdf(ref: PdfRef?): File? {
  val fingerprint = ref?.fingerprint ?: return null
  val path = pathOf(ref.path)
  if (!inFiles(path)) return null
  val file = File(path)
  return file.takeIf { it.isFile && pdfFingerprint(it) == fingerprint }
}

internal fun forkDriveScan(source: ScanDoc, pdf: File, remote: DriveFile): String {
  val saved = source.saved ?: throw UserError(tr("files.changed"))
  if (saved.sig != pdfFingerprint(pdf)) throw UserError(tr("files.changed"))
  val id = uid()
  try {
    val pages = saved.pages.map { page -> page.copy(shots = page.shots.map { shot ->
      val src = File(pathOf(shot.src)).copyTo(File(dirOf(id), "src-${uid()}.jpg"))
      shot.copy(src = src.path, out = null, outRev = null, outW = null, outH = null)
    }) }
    saveDoc(source.copy(id = id, pages = pages, pdf = null, saved = saved.copy(pages = pages), driveId = remote.id, driveRevision = remote.modifiedTime))
    check(loadDoc(id) != null)
    return id
  } catch (e: Exception) {
    deleteDoc(id)
    throw e
  }
}

internal fun linkedScanForReplacement(file: File): ScanDoc? {
  val doc = listDocs().firstOrNull { it.pdf?.let { ref -> pathOf(ref.path) } == file.path } ?: return null
  return doc.takeIf { ownedPdf(it.pdf) != null }
}

internal fun refreshScanPdfFingerprint(doc: ScanDoc?, file: File) {
  val ref = doc?.pdf ?: return
  saveDoc(doc.copy(pdf = ref.copy(fingerprint = pdfFingerprint(file))))
}

/** Builds the PDF into Files. A scan may only replace a PDF whose contents still match its saved reference. */
suspend fun exportPdf(doc: ScanDoc): ScanDoc = withContext(Dispatchers.IO) {
  if (doc.pages.isEmpty()) fail("At least one page is required to create a PDF.")
  val searchable = ScanPrefs.searchable
  val unchanged = synchronized(FileRecovery) {
    val stored = loadDoc(doc.id) ?: doc
    val saved = doc.saved
    if (!doc.isDirty() && saved != null && saved.searchable == searchable && saved.sig == stored.pdf?.fingerprint &&
      ownedPdf(stored.pdf) != null) doc.copy(pdf = stored.pdf) else null
  }
  if (unchanged != null) return@withContext unchanged
  val images = ArrayList<String>()
  val sheets = doc.pages.flatMap { p ->
    val first = images.size
    images.addAll(p.shots.map { pathOf(it.out ?: it.src) })
    layoutScanPage(p.kind, p.size, p.shots.map { it.shownW to it.shownH }).map { s -> s.copy(items = s.items.map { it.copy(img = first + it.img) }) }
  }
  val tmp = buildScanPdf(sheets, images)
  // An invisible text layer over the words, so the scan can be searched and copied. Best effort: a page OCR can't
  // read (or any OCR failure) just leaves the PDF as plain pictures.
  val next = try {
    if (searchable) runCatching { ocrPdf(tmp.readBytes()) }.getOrNull()?.let { tmp.writeBytes(it) }
    val fingerprint = pdfFingerprint(tmp)
    if (doc.driveId != null) {
      val revision = Backup.saveDriveEdit(doc.driveId, doc.driveRevision, tmp)
      val copied = doc.copy(driveRevision = revision, saved = SavedScan(doc.name, doc.pages, fingerprint, searchable))
      saveDoc(copied)
      cleanFiles(copied)
      return@withContext copied
    }
    synchronized(FileRecovery) {
      val stored = loadDoc(doc.id) ?: doc
      val old = ownedPdf(stored.pdf)
      val file = if (old == null) adoptTemp(tmp, doc.name, "pdf") else {
        FileRecovery.replace(old, tmp)
        Documents.enqueue(old)
        Store.changed()
        Saved(old.name, old.path, old.length(), old.lastModified())
      }
      doc.copy(pdf = PdfRef(file.path, file.name, fingerprint), saved = SavedScan(doc.name, doc.pages, fingerprint, searchable))
        .also(::saveDoc)
    }
  } finally {
    tmp.delete()
  }
  cleanFiles(next)
  next
}

/** After its PDF is renamed in Files: the scan takes the new name, so "Edit scan" still finds it and a re-save keeps it. */
fun relinkPdf(oldPath: String, pdf: Saved, rename: Boolean = true) {
  val doc = listDocs().find { it.pdf?.let { p -> pathOf(p.path) } == oldPath } ?: return
  val name = if (rename) pdf.name.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "") else doc.name
  val clean = doc.saved != null && !doc.isDirty() // a saved scan stays "Saved" rather than turning into "Unsaved changes"
  val next = doc.copy(name = name, pdf = doc.pdf?.copy(path = pdf.path, name = pdf.name))
  saveDoc(if (clean) next.copy(saved = doc.saved!!.copy(name = name)) else next)
}

internal fun unlinkSavedScanPdfs() {
  for (doc in listDocs()) {
    if (doc.pdf?.let { inFiles(pathOf(it.path)) } == true) saveDoc(doc.copy(pdf = null))
  }
}

/** After a folder in Files is renamed: scans whose PDF is inside it follow it there. */
fun relinkFolder(oldDir: String, newDir: String) {
  for (doc in listDocs()) {
    val pdf = doc.pdf ?: continue
    val p = pathOf(pdf.path)
    if (p.startsWith(oldDir + File.separator)) saveDoc(doc.copy(pdf = pdf.copy(path = newDir + p.substring(oldDir.length))))
  }
}

/** The most recent scan with unsaved work, to offer "Continue" when the scanner opens. */
fun latestDraft(): ScanDoc? = listDocs().find { it.isDirty() }

/** Throws away unsaved work: a never-saved scan is deleted (null), a saved one goes back to its last save. */
fun discardChanges(doc: ScanDoc): ScanDoc? {
  if (doc.saved == null) {
    deleteDoc(doc.id)
    return null
  }
  val next = doc.copy(name = doc.saved.name, pages = doc.saved.pages)
  saveDoc(next)
  cleanFiles(next)
  return next
}

// Photos and renders stay on disk while anything (current pages or the last save) points at them; this sweeps the rest.
fun cleanFiles(doc: ScanDoc) {
  val keep = HashSet<String>()
  for (p in doc.pages + (doc.saved?.pages ?: emptyList())) for (sh in p.shots) {
    keep.add(File(pathOf(sh.src)).name)
    sh.out?.let { keep.add(File(pathOf(it)).name) }
  }
  runCatching { dirOf(doc.id).listFiles()?.forEach { if (it.isFile && it.name != "doc.json" && it.name !in keep) it.delete() } }
}
