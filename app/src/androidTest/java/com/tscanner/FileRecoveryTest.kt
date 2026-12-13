package com.tscanner

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FileRecoveryTest {
  @Test fun matchingCurrentBytesAreNotOfferedAsPreviousVersion() {
    appContext = InstrumentationRegistry.getInstrumentation().targetContext
    val file = File(rootFolder(), "recovery-test-${UUID.randomUUID()}.pdf")
    val replacement = File.createTempFile("replacement-", ".pdf", appContext.cacheDir)
    try {
      file.writeText("original")
      replacement.writeText("edited")
      FileRecovery.replace(file, replacement)
      file.writeText("original") // A redundant entry written before the app upgrade.
      assertEquals(emptyList<File>(), FileRecovery.versions(file))
    } finally {
      replacement.delete()
      if (file.exists()) {
        FileRecovery.trash(file)
        FileRecovery.listDeleted().single { it.relative == file.name }.entry.deleteRecursively()
      }
    }
  }

  @Test fun identicalReplacementDoesNotCreateVersion() {
    appContext = InstrumentationRegistry.getInstrumentation().targetContext
    val file = File(rootFolder(), "recovery-test-${UUID.randomUUID()}.pdf")
    val replacement = File.createTempFile("replacement-", ".pdf", appContext.cacheDir)
    try {
      file.writeText("unchanged")
      replacement.writeText("unchanged")
      FileRecovery.replace(file, replacement)
      assertEquals("unchanged", file.readText())
      assertEquals(emptyList<File>(), FileRecovery.versions(file))
    } finally {
      replacement.delete()
      if (file.exists()) {
        FileRecovery.trash(file)
        FileRecovery.listDeleted().single { it.relative == file.name }.entry.deleteRecursively()
      }
    }
  }

  @Test fun restoreDoesNotOverwriteAndKeepsHistory() {
    appContext = InstrumentationRegistry.getInstrumentation().targetContext
    val file = File(rootFolder(), "recovery-test-${UUID.randomUUID()}.pdf")
    val replacement = File.createTempFile("replacement-", ".pdf", appContext.cacheDir)
    var restored: File? = null
    try {
      file.writeText("original")
      replacement.writeText("edited")
      FileRecovery.replace(file, replacement)
      FileRecovery.trash(file)
      assertFalse(file.exists())
      file.writeText("different document")
      val item = FileRecovery.listDeleted().single { it.relative == file.name }
      val result = FileRecovery.restore(item)
      restored = result
      assertEquals("different document", file.readText())
      assertEquals("edited", result.readText())
      FileRecovery.restoreVersion(result, FileRecovery.versions(result).single())
      assertEquals("original", result.readText())
      assertEquals(listOf("edited"), FileRecovery.versions(result).map { it.readText() })
      FileRecovery.restoreVersion(result, FileRecovery.versions(result).single())
      assertEquals("edited", result.readText())
      assertEquals(listOf("original"), FileRecovery.versions(result).map { it.readText() })
      assertEquals(emptyList<File>(), FileRecovery.versions(file))
    } finally {
      replacement.delete()
      file.delete()
      restored?.let { FileRecovery.trash(it); FileRecovery.listDeleted().firstOrNull { item -> item.relative == it.name }?.entry?.deleteRecursively() }
    }
  }
}
