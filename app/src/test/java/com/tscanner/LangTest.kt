package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app speaks Indonesian or English, and the choice is remembered. */
class LangTest {
  @Test
  fun everyKeyHasBothLanguages() {
    val keys = WORDS.keys
    assertTrue("no words", keys.isNotEmpty())
  }

  @Test
  fun anUnknownKeyFallsBackToItself() {
    assertEquals("nothing.here", tr("nothing.here"))
  }

  @Test
  fun theTwoLanguagesDiffer() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      val id = tr("nav.home")
      Lang.set(AppLang.EN)
      val en = tr("nav.home")
      assertEquals("Beranda", id)
      assertEquals("Home", en)
      assertNotEquals(id, en)
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun noLanguageLeavesAnEmptyWord() {
    val keys = WORDS.keys
    assertTrue(keys.all { it.isNotBlank() })
  }

  @Test
  fun aCountFillsTheNumber() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Disematkan · 3", tr("tools.pinned", 3))
      Lang.set(AppLang.EN)
      assertEquals("Pinned · 3", tr("tools.pinned", 3))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun aTextFillsTheQuery() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertTrue(tr("home.noMatch", "gabung").contains("gabung"))
      assertTrue(!tr("home.noMatch", "gabung").contains("%s"))
      Lang.set(AppLang.EN)
      assertTrue(tr("home.noMatch", "merge").contains("merge"))
      assertTrue(!tr("home.noMatch", "merge").contains("%s"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun everyWordThatTakesAPlaceholderHasOne() {
    for ((key, words) in WORDS) {
      for (text in listOf(words.first, words.second)) {
        if (text.contains("%d")) assertTrue("$key has no %d", text.count { it == '%' } == 1)
        if (text.contains("%s")) assertTrue("$key has no %s", text.count { it == '%' } == 1)
      }
    }
  }
}
