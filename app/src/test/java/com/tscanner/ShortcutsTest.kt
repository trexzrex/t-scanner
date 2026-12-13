package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Home grid shows at most eight tools: pinned ones first, otherwise a stable random handful. */
class ShortcutsTest {
  private val catalog = listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l")

  @Test
  fun pinnedToolsComeFirstInPinOrder() {
    val picked = pickShortcuts(listOf("c", "a"), catalog, 1)
    assertEquals(listOf("c", "a"), picked)
  }

  @Test
  fun pinnedToolsAreCappedAtEight() {
    val picked = pickShortcuts(listOf("a", "b", "c", "d", "e", "f", "g", "h", "i"), catalog, 1)
    assertEquals(MAX_SHORTCUTS, picked.size)
    assertEquals(listOf("a", "b", "c", "d", "e", "f", "g", "h"), picked)
  }

  @Test
  fun anUnknownPinIsSkipped() {
    val picked = pickShortcuts(listOf("zz", "b"), catalog, 1)
    assertEquals(listOf("b"), picked)
  }

  @Test
  fun withoutPinsTheGridFillsUpWithEight() {
    val picked = pickShortcuts(emptyList(), catalog, 7)
    assertEquals(MAX_SHORTCUTS, picked.size)
  }

  @Test
  fun theRandomPickHasNoRepeats() {
    val picked = pickShortcuts(emptyList(), catalog, 42)
    assertEquals(picked.size, picked.distinct().size)
  }

  @Test
  fun theRandomPickIsStableForOneSeed() {
    assertEquals(pickShortcuts(emptyList(), catalog, 42), pickShortcuts(emptyList(), catalog, 42))
  }

  @Test
  fun aSmallCatalogGivesFewerTools() {
    val picked = pickShortcuts(emptyList(), listOf("a", "b"), 3)
    assertEquals(listOf("a", "b").sorted(), picked.sorted())
  }

  @Test
  fun pinnedToolsKeepTheirPlaceEvenWithOtherPins() {
    val picked = pickShortcuts(listOf("b", "d"), catalog, 9)
    assertEquals(listOf("b", "d"), picked)
    assertTrue(picked.size <= MAX_SHORTCUTS)
  }
}
