package com.tscanner

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal data class PublishedDocument(val location: String, val digest: String, val name: String)

internal interface DocumentDestination {
  fun create(name: String): String
  fun read(location: String): InputStream?
  fun write(location: String): OutputStream
  fun finish(location: String)
  fun remove(location: String)
}

private fun InputStream.digest(): String = use { input ->
  val hash = MessageDigest.getInstance("SHA-256")
  val buffer = ByteArray(65536)
  while (true) {
    val count = input.read(buffer)
    if (count < 0) break
    hash.update(buffer, 0, count)
  }
  hash.digest().joinToString("") { "%02x".format(it) }
}

/** Never updates an existing public file: either side may have been edited independently. */
internal fun publishDocument(source: File, name: String, destination: DocumentDestination, previous: PublishedDocument?): PublishedDocument {
  val digest = source.inputStream().digest()
  if (previous?.digest == digest && previous.name == name &&
    runCatching { destination.read(previous.location)?.digest() }.getOrNull() == digest) return previous
  val location = destination.create(name)
  try {
    source.inputStream().use { input -> destination.write(location).use { input.copyTo(it) } }
    if (destination.read(location)?.digest() != digest) throw IOException("Incomplete document copy")
    destination.finish(location)
    return PublishedDocument(location, digest, name)
  } catch (e: Exception) {
    runCatching { destination.remove(location) }
    throw e
  }
}

internal class FolderDocumentDestination(private val directory: File) : DocumentDestination {
  override fun create(name: String): String {
    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Documents folder unavailable")
    val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().takeUnless { it.isEmpty() || it == "." || it == ".." } ?: "document"
    val dot = safe.lastIndexOf('.').takeIf { it > 0 } ?: safe.length
    val base = safe.substring(0, dot)
    val ext = safe.substring(dot)
    var file = File(directory, safe)
    var index = 2
    while (!file.createNewFile()) file = File(directory, "$base (${index++})$ext")
    return file.path
  }
  override fun read(location: String): InputStream? = File(location).takeIf { it.isFile }?.inputStream()
  override fun write(location: String): OutputStream = File(location).outputStream()
  override fun finish(location: String) { }
  override fun remove(location: String) { File(location).delete() }
}
