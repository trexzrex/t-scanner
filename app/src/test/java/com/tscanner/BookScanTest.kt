package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookScanTest {
  @Test fun rejectCrossedEdgesButAcceptPerspective() {
    assertEquals(false, validBook(listOf(0f, 0f, 1f, 1f, 1f, 0f, 0f, 1f)))
    assertEquals(true, validBook(listOf(.15f, .2f, .85f, .1f, .94f, .9f, .07f, .8f)))
  }
  @Test fun detectOffCenterSpineAndIgnoreIsolatedText() {
    val scores = DoubleArray(200) { 180.0 }
    for (i in 114..118) scores[i] = 100.0
    scores[90] = 0.0
    assertEquals(.58f, spinePosition(scores), .015f)
    assertEquals(.5f, spinePosition(DoubleArray(200) { 150.0 }))
  }
  @Test fun confirmedFitScalesToFullPhotoAndKeepsRightPageOffset() {
    val layout = BookLayout(.4f, 0, listOf(doubleArrayOf(.1, .1, .8, .8), doubleArrayOf(.25, 0.0, .75, 1.0)))
    assertEquals(listOf(PageArea(40, 60, 320, 480), PageArea(550, 0, 450, 600)), layout.areas(1000, 600))
    assertEquals(listOf(PageArea(120, 180, 960, 1440), PageArea(1650, 0, 1350, 1800)), layout.areas(3000, 1800))
  }

  @Test fun noFitPreservesBothSidesOfOddSpread() {
    assertEquals(listOf(PageArea(0, 0, 201, 300), PageArea(201, 0, 200, 300)),
      BookLayout(.5f, 0, listOf(null, null)).areas(401, 300))
  }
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
