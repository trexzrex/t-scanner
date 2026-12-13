package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every tool has a title in both languages, and the sections match the catalog. */
class ToolTextTest {
  @Test
  fun everyToolHasATitleInBothLanguages() {
    val missing = TOOLS.map { it.id }.filter { TOOL_TITLES[it] == null }
    assertEquals("tools without a translated title", emptyList<String>(), missing)
  }

  @Test
  fun noTitleIsEmpty() {
    for ((id, words) in TOOL_TITLES) {
      assertTrue("$id has no Indonesian title", words.first.isNotBlank())
      assertTrue("$id has no English title", words.second.isNotBlank())
    }
  }

  @Test
  fun theEnglishTitleIsTheOneInTheCatalog() {
    for (tool in TOOLS) {
      val words = TOOL_TITLES.getValue(tool.id)
      assertEquals(tool.id, tool.title, words.second)
    }
  }

  @Test
  fun everySectionHasANameInBothLanguages() {
    assertEquals(SECTIONS.size, SECTION_WORDS.size)
    for (words in SECTION_WORDS) {
      assertTrue(words.first.isNotBlank())
      assertTrue(words.second.isNotBlank())
    }
  }

  @Test
  fun theSectionsAreInTheSameOrder() {
    for (i in SECTIONS.indices) {
      assertEquals(SECTIONS[i], SECTION_WORDS[i].second)
    }
  }

  @Test
  fun theTitleFollowsTheChosenLanguage() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Gabung PDF", toolTitle(toolById("merge")!!))
      Lang.set(AppLang.EN)
      assertEquals("Merge PDFs", toolTitle(toolById("merge")!!))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun everyToolHasAnIndonesianDescription() {
    val missing = TOOLS.map { it.id }.filter { TOOL_DESCS[it] == null }
    assertEquals("tools without an Indonesian description", emptyList<String>(), missing)
  }

  @Test
  fun noDescriptionIsEmpty() {
    for ((id, text) in TOOL_DESCS) {
      assertTrue("$id has no Indonesian description", text.isNotBlank())
    }
  }

  @Test
  fun theDescriptionFollowsTheChosenLanguage() {
    val previous = Lang.pref
    val tool = toolById("merge")!!
    try {
      Lang.set(AppLang.ID)
      assertEquals(TOOL_DESCS.getValue("merge"), toolDesc(tool))
      Lang.set(AppLang.EN)
      assertEquals(tool.desc, toolDesc(tool))
    } finally {
      Lang.set(previous)
    }
  }
}
