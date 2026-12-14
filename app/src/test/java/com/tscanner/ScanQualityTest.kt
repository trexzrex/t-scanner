package com.tscanner

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanQualityTest {
  @Test fun recognizesWashedOutPageAgainstDarkBackground() {
    fun page(ink: Int) = IntArray(10000) {
      val x = it % 100
      val y = it / 100
      when {
        x !in 12..87 || y !in 10..89 -> 50
        x in 20..79 && y % 10 == 4 -> ink
        else -> 253
      }
    }
    assertTrue(ScanWarning.OVEREXPOSED in ScanQuality.warnings(page(238), 100, 100))
    assertFalse(ScanWarning.OVEREXPOSED in ScanQuality.warnings(page(35), 100, 100))
  }

  @Test
  fun catchesLowDetailFramesWithoutFlaggingSharpText() {
    val size = 64
    val softText = IntArray(size * size) { i -> (i % size) * 4 }
    val sharpText = IntArray(size * size) { i -> if (i % size % 16 < 4 || i / size % 16 < 4) 30 else 220 }

    assertTrue(ScanQuality.warnings(softText, size, size).contains(ScanWarning.BLURRY))
    assertFalse(ScanQuality.warnings(sharpText, size, size).contains(ScanWarning.BLURRY))
  }

  @Test
  fun catchesFramesLostToExtremeExposure() {
    val size = 64
    val white = IntArray(size * size) { 255 }
    val black = IntArray(size * size) { 0 }
    val paperWithText = IntArray(size * size) {
      if (it % size in 8..11 && it / size in 4..59 || it % size in 15..50 && it / size in 16..18) 45 else 255
    }

    assertTrue(ScanQuality.warnings(white, size, size).contains(ScanWarning.OVEREXPOSED))
    assertTrue(ScanQuality.warnings(black, size, size).contains(ScanWarning.UNDEREXPOSED))
    assertFalse(ScanQuality.warnings(paperWithText, size, size).contains(ScanWarning.OVEREXPOSED))
  }

  @Test
  fun ignoresTinySamplesInsteadOfMisclassifyingThem() {
    assertTrue(ScanQuality.warnings(intArrayOf(255, 0, 0, 255), 2, 2).isEmpty())
  }
}
