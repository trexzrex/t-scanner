package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupDataProtectionTest {
  @get:Rule val temp = TemporaryFolder()

  @Test fun syncKeepsFolderWithNonPdfContent() {
    val folder = temp.newFolder()
    val doc = File(folder, "notes.txt").apply { writeText("keep me") }
    assertFalse(deleteEmptyLocalSyncFolder(folder))
    assertEquals("keep me", doc.readText())
  }

  @Test fun syncRemovesTrulyEmptyFolder() {
    val folder = temp.newFolder()
    assertTrue(deleteEmptyLocalSyncFolder(folder))
    assertFalse(folder.exists())
  }

  @Test fun renamedRemoteItemWithKnownIdIsNotMissing() {
    assertFalse(isMissingFromDrive("Report.pdf", "report-id", setOf("report-id"), emptySet()))
  }

  @Test fun descendantOfFilteredRemoteFolderIsNotMissing() {
    assertFalse(isMissingFromDrive("Reports/Report.pdf", "report-id", emptySet(), setOf("Reports")))
  }

  @Test fun unseenItemOutsideFilteredFolderIsMissing() {
    assertTrue(isMissingFromDrive("Reports 2/Report.pdf", "report-id", setOf("other-id"), setOf("Reports")))
  }
}
