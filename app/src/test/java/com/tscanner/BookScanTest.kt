package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookScanTest {
  @Test fun centerDividesOddWidthWithoutDroppingAColumn() {
    assertEquals(201, bookSplitColumn(401, 300, 0.5f))
  }

  @Test fun dividerUsesItsAdjustedPosition() {
    assertEquals(160, bookSplitColumn(400, 300, 0.4f))
  }

  @Test fun dividerStaysClearOfVerticalEdges() {
    assertEquals(80, bookSplitColumn(400, 300, -0.1f))
    assertEquals(320, bookSplitColumn(400, 300, 1.1f))
  }

  @Test fun portraitAndSquareFramesAreNotSpreads() {
    assertNull(bookSplitColumn(300, 400, 0.5f))
    assertNull(bookSplitColumn(300, 300, 0.5f))
  }
}
