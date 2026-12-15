package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins displace only the tail of the stable Home grid. */
class ShortcutsTest {
  private val catalog = listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l")

  @Test
  fun newPinsShiftTheSameEightTools() {
    val before = pickShortcuts(emptyList(), catalog, 1)
    val outside = catalog.filterNot { it in before }
    for (n in 1..2) {
      val pins = outside.take(n)
      assertEquals(pins.reversed() + before.dropLast(n), pickShortcuts(pins, catalog, 1))
    }
  }

  @Test
  fun pinnedToolsAreCappedAtEight() {
    val picked = pickShortcuts(listOf("a", "b", "c", "d", "e", "f", "g", "h", "i"), catalog, 1)
    assertEquals(MAX_SHORTCUTS, picked.size)
    assertEquals(listOf("i", "h", "g", "f", "e", "d", "c", "b"), picked)
  }

  @Test
  fun anUnknownPinIsSkipped() {
    val picked = pickShortcuts(listOf("zz", "b"), catalog, 1)
    assertEquals("b", picked.first())
    assertEquals(8, picked.size)
    assertTrue("zz" !in picked)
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
  fun pinningAnExistingTileMovesItWithoutDuplicatingIt() {
    val before = pickShortcuts(emptyList(), catalog, 9)
    val id = before[4]
    assertEquals(listOf(id) + (before - id), pickShortcuts(listOf(id), catalog, 9))
  }
}
