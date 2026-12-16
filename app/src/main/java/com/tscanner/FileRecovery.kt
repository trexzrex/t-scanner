package com.tscanner

import android.system.Os
import java.io.DataInputStream
import java.io.File
import java.util.UUID

/** Kept outside the Drive mirror, and excluded from Android's automatic backup. */
internal object FileRecovery {
  private val recovery get() = File(appContext.noBackupFilesDir, "file-recovery")
  private val trash get() = File(recovery, "trash")
  private const val RETENTION = 30 * 86_400_000L
  private const val VERSION_LIMIT = 5

  data class Deleted(val entry: File, val relative: String, val deletedAt: Long, val folder: Boolean)

  private fun relative(file: File): String {
    require(inFiles(file.path))
    return file.canonicalFile.relativeTo(rootFolder().canonicalFile).invariantSeparatorsPath
  }

  private fun history(file: File) = File(File(recovery, "versions"), relative(file))

  // All writers choosing names in app-private Files share this object's lock.
  private fun moveNew(source: File, target: File) {
    check(!target.exists()) { "The destination already exists." }
    Os.rename(source.path, target.path)
  }

  @Synchronized
  fun listDeleted(now: Long = System.currentTimeMillis()): List<Deleted> = trash.listFiles().orEmpty().mapNotNull { entry ->
    val payload = File(entry, "contents")
    val time = entry.name.substringBefore('-').toLongOrNull() ?: return@mapNotNull null
    if (now - time >= RETENTION) {
      entry.deleteRecursively()
      return@mapNotNull null
    }
    if (!payload.exists()) return@mapNotNull null
    val path = runCatching { File(entry, "path").readText() }.getOrNull() ?: return@mapNotNull null
    Deleted(entry, path, time, payload.isDirectory)
  }.sortedByDescending { it.deletedAt }

  fun hasStoredFiles(): Boolean = recovery.walkTopDown().any { it.isFile }

  @Synchronized
  fun trash(file: File) {
    val path = relative(file)
    check(file.exists()) { "The item is no longer available." }
    val entry = File(trash, "${System.currentTimeMillis()}-${UUID.randomUUID()}")
    check(entry.mkdirs()) { "Couldn't create Trash entry." }
    val backup = File(entry, "versions")
    val history = history(file)
    try {
      File(entry, "path").writeText(path)
      if (history.exists()) Os.rename(history.path, backup.path)
      Os.rename(file.path, File(entry, "contents").path)
    } catch (e: Exception) {
      if (backup.exists()) Os.rename(backup.path, history.path)
      entry.deleteRecursively()
      throw e
    }
    val payload = File(entry, "contents")
    if (payload.isDirectory) relinkFolder(file.path, payload.path)
    else relinkPdf(file.path, payload.saved().copy(name = file.name), rename = false)
  }

  @Synchronized
  fun restore(item: Deleted): File {
    check(System.currentTimeMillis() - item.deletedAt < RETENTION) { "This Trash item has expired." }
    val payload = File(item.entry, "contents")
    check(payload.exists()) { "This Trash item is no longer available." }
    val original = File(rootFolder(), item.relative)
    relative(original)
    check(original.parentFile?.let { it.isDirectory || it.mkdirs() } == true) { "Couldn't recreate the original folder." }
    val base = if (item.folder) original.name else original.nameWithoutExtension
    val ext = if (item.folder || original.extension.isEmpty()) "" else ".${original.extension}"
    var target = original
    var i = 2
    while (target.exists() || history(target).exists()) target = File(original.parentFile, "$base (${i++})$ext")
    val backup = File(item.entry, "versions")
    val history = history(target)
    if (backup.exists()) {
      history.parentFile?.mkdirs()
      Os.rename(backup.path, history.path)
    }
    try {
      moveNew(payload, target)
    } catch (e: Exception) {
      if (history.exists()) Os.rename(history.path, backup.path)
      throw e
    }
    item.entry.deleteRecursively()
    if (item.folder) relinkFolder(payload.path, target.path)
    else relinkPdf(payload.path, target.saved())
    return target
  }

  @Synchronized
  fun move(source: File, target: File) {
    val from = history(source)
    val to = history(target)
    check(!target.exists() && !to.exists()) { "A file or its history already uses that name." }
    if (!from.exists()) {
      moveNew(source, target)
      Documents.moved(source, target)
      return
    }
    to.parentFile?.mkdirs()
    Os.rename(from.path, to.path)
    try {
      moveNew(source, target)
    } catch (e: Exception) {
      Os.rename(to.path, from.path)
      throw e
    }
    Documents.moved(source, target)
  }

  @Synchronized
  fun versions(file: File): List<File> {
    if (!file.isFile) return emptyList()
    val distinct = mutableListOf<File>()
    for (snapshot in storedVersions(file)) {
      if (sameContents(file, snapshot) || distinct.any { sameContents(it, snapshot) }) continue
      distinct.add(snapshot)
    }
    return distinct
  }

  private fun storedVersions(file: File): List<File> = history(file).listFiles().orEmpty()
    .filter { it.isFile && it.extension == "pdf" }.sortedByDescending { it.name }

  @Synchronized
  fun replace(file: File, replacement: File) = replace(file, replacement, null)

  private fun replace(file: File, replacement: File, restored: File?) {
    check(file.isFile && replacement.isFile) { "The PDF is no longer available." }
    if (sameContents(file, replacement)) {
      restored?.delete()
      return
    }
    val versions = history(file)
    check(versions.isDirectory || versions.mkdirs()) { "Couldn't create version history." }
    val newest = storedVersions(file).firstOrNull()?.name?.substringBefore('-')?.toLongOrNull() ?: 0L
    val time = maxOf(System.currentTimeMillis(), newest + 1)
    val snapshot = File(versions, "$time-${UUID.randomUUID()}.pdf")
    val partial = File(versions, "${snapshot.name}.tmp")
    try {
      file.copyTo(partial)
      Os.rename(partial.path, snapshot.path)
      try {
        Os.rename(replacement.path, file.path)
      } catch (e: Exception) {
        snapshot.delete()
        throw e
      }
    } finally {
      partial.delete()
    }
    restored?.delete()
    storedVersions(file).drop(VERSION_LIMIT).forEach { it.delete() }
  }

  private fun sameContents(file: File, other: File): Boolean {
    var remaining = file.length()
    if (remaining != other.length()) return false
    val left = ByteArray(64 * 1024)
    val right = ByteArray(left.size)
    DataInputStream(file.inputStream()).use { a ->
      DataInputStream(other.inputStream()).use { b ->
        while (remaining > 0) {
          val count = minOf(remaining, left.size.toLong()).toInt()
          a.readFully(left, 0, count)
          b.readFully(right, 0, count)
          for (index in 0 until count) if (left[index] != right[index]) return false
          remaining -= count
        }
      }
    }
    return true
  }

  @Synchronized
  fun restoreVersion(file: File, version: File) {
    check(version in versions(file)) { "That version is no longer available." }
    val linkedScan = linkedScanForReplacement(file)
    val temp = File.createTempFile("restore-", ".pdf", appContext.cacheDir)
    try {
      version.copyTo(temp, overwrite = true)
      replace(file, temp, version)
      refreshScanPdfFingerprint(linkedScan, file)
      Documents.enqueue(file)
    } finally {
      temp.delete()
    }
  }

  @Synchronized
  fun clear() { recovery.deleteRecursively() }
}

private fun File.saved() = Saved(name, path, length(), lastModified())
