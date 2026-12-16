package com.tscanner

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Files, not Downloads: only the Files collection allows the public Documents directory. */
internal class MediaDocumentDestination : DocumentDestination {
  private val resolver get() = appContext.contentResolver
  override fun create(name: String): String {
    check(Build.VERSION.SDK_INT >= 29)
    val values = ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, name)
      put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name))
      put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/T-Scanner/")
      put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    return resolver.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)?.toString()
      ?: throw IOException(tr("documents.unavailable"))
  }
  override fun read(location: String) = resolver.openInputStream(Uri.parse(location))
  override fun write(location: String) = resolver.openOutputStream(Uri.parse(location), "w") ?: throw IOException(tr("documents.unavailable"))
  override fun finish(location: String) {
    val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
    if (resolver.update(Uri.parse(location), values, null, null) != 1) throw IOException(tr("documents.unavailable"))
  }
  override fun remove(location: String) { resolver.delete(Uri.parse(location), null, null) }
}

/** Durable queue: output stays private first, then a single foreground worker publishes the public copy. */
internal object Documents {
  private val prefs get() = appContext.getSharedPreferences("public-documents", 0)
  private val wake = Channel<Unit>(Channel.CONFLATED)
  var failed by mutableStateOf(false)
    private set
  var busy by mutableStateOf(false)
    private set

  fun enqueue(file: File) = synchronized(FileRecovery) {
    if (inFiles(file.path) && file.isFile) {
      val pending = prefs.getStringSet("pending", emptySet()).orEmpty().toMutableSet()
      pending.add(file.path)
      prefs.edit().putStringSet("pending", pending).commit()
      wake.trySend(Unit)
    }
  }

  fun retry() {
    prefs.edit().putBoolean("asked", false).apply()
    wake.trySend(Unit)
  }

  /** Keep queued saves and receipts attached when Files renames or moves the internal original. */
  fun moved(source: File, target: File) = synchronized(FileRecovery) {
    val from = source.canonicalPath
    val to = target.canonicalPath
    fun movedPath(path: String) = if (path == from || path.startsWith(from + File.separator)) to + path.removePrefix(from) else path
    val pending = prefs.getStringSet("pending", emptySet()).orEmpty()
    val edit = prefs.edit().putStringSet("pending", pending.map(::movedPath).toSet())
    for ((key, value) in prefs.all) {
      if (!key.startsWith("copy:") || value !is String) continue
      val path = key.removePrefix("copy:")
      val next = movedPath(path)
      if (next != path) edit.remove(key).putString("copy:$next", value)
    }
    edit.commit()
    if (pending.any { movedPath(it) != it }) wake.trySend(Unit)
  }

  private fun allowed() = Build.VERSION.SDK_INT >= 29 ||
    ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

  private suspend fun permission(): Boolean {
    if (allowed()) return true
    if (prefs.getBoolean("asked", false)) return false
    prefs.edit().putBoolean("asked", true).apply()
    return awaitResult(ActivityResultContracts.RequestPermission(), Manifest.permission.WRITE_EXTERNAL_STORAGE)
  }

  suspend fun run() {
    wake.trySend(Unit)
    for (signal in wake) {
      val paths = withContext(Dispatchers.IO) { synchronized(FileRecovery) { prefs.getStringSet("pending", emptySet()).orEmpty().toList() } }
      if (paths.isEmpty()) { failed = false; continue }
      busy = true
      var errors = false
      var savedName: String? = null
      try {
        if (!permission()) {
          errors = true
        } else {
          for (path in paths) {
            try {
              withContext(Dispatchers.IO) { synchronized(FileRecovery) {
                val file = File(path)
                if (file.isFile && inFiles(path)) { publish(file); savedName = file.name }
                val pending = prefs.getStringSet("pending", emptySet()).orEmpty().toMutableSet()
                pending.remove(path)
                prefs.edit().putStringSet("pending", pending).commit()
              } }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { errors = true }
          }
        }
      } catch (e: kotlinx.coroutines.CancellationException) { throw e }
      catch (_: Exception) { errors = true }
      finally { busy = false }
      failed = errors
      if (errors) Toast.makeText(appContext, tr("documents.failed"), Toast.LENGTH_LONG).show()
      else savedName?.let { Toast.makeText(appContext, tr("documents.saved", it), Toast.LENGTH_SHORT).show() }
    }
  }

  /** Explicit action can ask again after a denied legacy permission; automatic saving never nags. */
  suspend fun save(file: File): String {
    if (!allowed() && !awaitResult(ActivityResultContracts.RequestPermission(), Manifest.permission.WRITE_EXTERNAL_STORAGE))
      throw IOException(tr("documents.permission"))
    return withContext(Dispatchers.IO) { synchronized(FileRecovery) {
      publish(file)
      val pending = prefs.getStringSet("pending", emptySet()).orEmpty().toMutableSet()
      pending.remove(file.path)
      prefs.edit().putStringSet("pending", pending).commit()
      "Documents/T-Scanner"
    } }.also { retry() }
  }

  private fun publish(file: File) {
    val key = "copy:${file.canonicalPath}"
    val old = prefs.getString(key, null)?.split('\n')?.takeIf { it.size == 3 }?.let { PublishedDocument(it[0], it[1], it[2]) }
    @Suppress("DEPRECATION")
    val destination = if (Build.VERSION.SDK_INT >= 29) MediaDocumentDestination() else
      FolderDocumentDestination(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), ROOT_NAME))
    val copy = publishDocument(file, file.name, destination, old)
    prefs.edit().putString(key, "${copy.location}\n${copy.digest}\n${copy.name}").commit()
    if (Build.VERSION.SDK_INT < 29) MediaScannerConnection.scanFile(appContext, arrayOf(copy.location), arrayOf(mimeOf(file.name)), null)
  }
}
