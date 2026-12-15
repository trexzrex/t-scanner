package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupDataProtectionTest {
  @Test fun downloadCopyNeverReusesOriginalOrAnEarlierCopy() {
    val file = temp.newFile("Notes.pdf")
    assertEquals("Notes (Drive).pdf", driveCopyTarget(file).name)
    temp.newFile("Notes (Drive).pdf")
    assertEquals("Notes (Drive 2).pdf", driveCopyTarget(file).name)
  }

  @Test fun editedRemoteStaysIndependentAcrossRepeatedSyncs() {
    val link = Synced("id", "old", 1, 5)
    assertFalse(link.separateFrom("id", "old"))
    assertTrue(link.separateFrom("id", "new"))
    assertTrue(link.separateFrom("other", "old"))
    assertFalse(link.copy(driveModified = "new").separateFrom("id", "new"))
  }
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
