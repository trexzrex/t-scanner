package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tool icons must exist for every tool and must be drawable. */
class ToolIconsTest {
  @Test
  fun everyToolHasAnIcon() {
    val missing = TOOLS.map { it.id }.filter { TOOL_ICONS[it] == null }
    assertEquals("tools without an icon", emptyList<String>(), missing)
  }

  @Test
  fun theIconSetMatchesTheCatalog() {
    assertEquals("icon count", TOOLS.size, TOOL_ICONS.size)
  }

  @Test
  fun everyIconHasDrawablePaths() {
    // Compose reads these as SVG path data, so only the commands it knows are allowed.
    val allowed = "MLCQAZmlcqa z".filter { !it.isWhitespace() }.toSet()
    for ((id, icon) in TOOL_ICONS) {
      assertTrue("$id has no path", icon.paths.isNotEmpty())
      for (p in icon.paths) {
        assertTrue("$id path does not start with a move", p.d.startsWith("M"))
        val commands = p.d.filter { it.isLetter() }
        assertTrue("$id path is empty", commands.isNotEmpty())
        for (c in commands) {
          assertTrue("$id path uses an unknown command: $c", c in allowed)
        }
      }
    }
  }

  @Test
  fun theIconsStayInsideTheGrid() {
    for ((id, icon) in TOOL_ICONS) {
      for (p in icon.paths) {
        assertTrue("$id path leaves the grid", p.x >= 0f && p.x <= 24f && p.y >= 0f && p.y <= 24f)
      }
    }
  }
}
