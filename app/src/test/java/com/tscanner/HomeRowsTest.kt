package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Home screen's file rows say where a file sits and what the filter chips read. */
class HomeRowsTest {
  @Test
  fun aFileInTheRootSitsOnThePhone() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.EN)
      assertEquals("On this phone", locationOf("/data/user/0/com.tscanner/files/PDF Tools/report.pdf"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun aFileInAFolderNamesThatFolder() {
    assertEquals("Invoices", locationOf("/data/user/0/com.tscanner/files/PDF Tools/Invoices/report.pdf"))
  }

  @Test
  fun aFileWithNoParentSitsOnThePhone() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.EN)
      assertEquals("On this phone", locationOf("report.pdf"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun theFilterChipsFollowTheLanguage() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Semua", filterLabel("files.filter.all"))
      assertEquals("Terbaru", filterLabel("files.filter.recent"))
      Lang.set(AppLang.EN)
      assertEquals("All", filterLabel("files.filter.all"))
      assertEquals("Recent", filterLabel("files.filter.recent"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun aFileTypeReadsTheSameInBothLanguages() {
    assertEquals("PDF", filterLabel("PDF"))
    assertEquals("ZIP", filterLabel("ZIP"))
  }
}
