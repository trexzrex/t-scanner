package com.tscanner

import java.io.File
import java.io.IOException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocumentsTest {
  @get:Rule val temp = TemporaryFolder()

  @Test fun exportsBytesWithoutRemovingTheInternalOriginal() {
    val source = temp.newFile("scan.pdf").apply { writeText("PDF bytes") }
    val dir = temp.newFolder("Documents", "T-Scanner")
    val result = publishDocument(source, source.name, FolderDocumentDestination(dir), null)
    assertEquals("PDF bytes", File(result.location).readText())
    assertEquals("PDF bytes", source.readText())
    assertEquals("scan.pdf", File(result.location).name)
  }

  @Test fun sameNameNeverOverwritesAnExistingDocument() {
    val source = temp.newFile("scan.pdf").apply { writeText("new scan") }
    val dir = temp.newFolder("public")
    File(dir, "scan.pdf").writeText("other document")
    val result = publishDocument(source, source.name, FolderDocumentDestination(dir), null)
    assertEquals("other document", File(dir,"scan.pdf").readText())
    assertEquals("new scan", File(result.location).readText())
    assertEquals(2,dir.listFiles()!!.size)
  }

  @Test fun retryDoesNotDuplicateAnUnchangedPublishedFile() {
    val source = temp.newFile("report.docx").apply { writeText("report") }
    val dir = temp.newFolder("public")
    val destination = FolderDocumentDestination(dir)
    val first = publishDocument(source,source.name,destination,null)
    val second = publishDocument(source,source.name,destination,first)
    assertEquals(first.location,second.location)
    assertEquals(1,dir.listFiles()!!.size)
    File(first.location).delete()
    val restored = publishDocument(source,source.name,destination,second)
    assertEquals("report",File(restored.location).readText())
  }

  @Test fun changedPublicOrInternalFileCreatesAnIndependentCopy() {
    val source = temp.newFile("report.xlsx").apply { writeText("sheet") }
    val dir = temp.newFolder("public")
    val destination = FolderDocumentDestination(dir)
    val first = publishDocument(source,source.name,destination,null)
    File(first.location).writeText("edited outside app")
    val second = publishDocument(source,source.name,destination,first)
    source.writeText("edited inside app")
    val third = publishDocument(source,source.name,destination,second)
    assertEquals("edited outside app",File(first.location).readText())
    assertEquals("sheet",File(second.location).readText())
    assertEquals("edited inside app",File(third.location).readText())
  }

  @Test fun failedPublishRemovesPartialCopyAndKeepsOriginal() {
    val source = temp.newFile("scan.pdf").apply { writeText("keep") }
    val dir = temp.newFolder("public")
    val destination = object : DocumentDestination by FolderDocumentDestination(dir) {
      override fun finish(location: String) { throw IOException("Disk full") }
    }
    try { publishDocument(source,source.name,destination,null); fail("Expected write failure") }
    catch (_: IOException) { }
    assertEquals("keep",source.readText())
    assertTrue(dir.listFiles()!!.isEmpty())
  }

  @Test fun truncatedProviderOutputIsRejectedAndRemoved() {
    val source = temp.newFile("scan.pdf").apply { writeText("complete original") }
    val dir = temp.newFolder("public")
    val disk = FolderDocumentDestination(dir)
    val destination = object : DocumentDestination by disk {
      override fun write(location: String) = object : java.io.OutputStream() {
        override fun write(value: Int) { } // A faulty provider accepts bytes without storing them.
      }
    }
    try { publishDocument(source,source.name,destination,null); fail("Expected incomplete-copy failure") }
    catch (_: IOException) { }
    assertEquals("complete original",source.readText())
    assertTrue(dir.listFiles()!!.isEmpty())
  }
}
