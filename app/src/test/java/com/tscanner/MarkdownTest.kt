package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Test

// Clean-room markdown parsing for the Markdown-to-PDF tool: block structure only, no Android.
// `./gradlew :app:testDebugUnitTest`
class MarkdownTest {

  @Test
  fun headingsListsParagraphsAndCode() {
    val md = """
      # Title
      Intro paragraph with **bold** and `code`.
      ## Section
      - first item
      - second item
      ```
      fixed width
      ```
      Plain closing line.
    """.trimIndent()
    val blocks = mdBlocks(md)
    assertEquals(
      listOf(
        MdBlock("Title", 24f, true),
        MdBlock("Intro paragraph with bold and code.", 11f, false),
        MdBlock("Section", 20f, true),
        MdBlock("• first item", 11f, false),
        MdBlock("• second item", 11f, false),
        MdBlock("fixed width", 9.5f, false),
        MdBlock("Plain closing line.", 11f, false),
      ),
      blocks,
    )
  }

  @Test
  fun numberedListsAndBlankLines() {
    val blocks = mdBlocks("1. one\n2. two\n\n   \nAfter gap")
    assertEquals(listOf("1. one", "2. two", "After gap"), blocks.map { it.text })
    assertEquals(listOf(11f, 11f, 11f), blocks.map { it.size })
  }

  @Test
  fun inlineMarkupStripped() {
    val blocks = mdBlocks("A *b* **c** `d` [e](http://x) line")
    assertEquals("A b c d e line", blocks.single().text)
  }

  @Test
  fun emptyInputFailsClean() {
    try {
      mdBlocks("   ")
      throw AssertionError("expected UserError")
    } catch (e: UserError) { assertEquals("This file has no readable Markdown text.", e.message) }
  }
}
