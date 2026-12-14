package com.tscanner

import org.junit.Assert.*
import org.junit.Test

class ReleaseAndOcrTest {
  @Test fun offerLatestAcrossSkippedVersions() {
    assertTrue(isNewerRelease("2.7.1", "2.10.0"))
    assertTrue(isNewerRelease("2.99.9", "3.0.0"))
    assertFalse(isNewerRelease("2.10.0", "2.9.9"))
    assertFalse(isNewerRelease("2.7.1", "2.7.1"))
    assertFalse(isNewerRelease("2.7.1", "3.0.0-beta"))
    assertFalse(isNewerRelease("2.7.1", "3.0.0/other"))
  }

  @Test fun dismissOnlyTheOfferedVersion() {
    val day = 86_400_000L
    assertFalse(shouldRemind("2.8.0", "2.8.0", 100, day))
    assertTrue(shouldRemind("2.8.0", "2.8.0", 100, day+100))
    assertTrue(shouldRemind("2.8.1", "2.8.0", 100, 101))
  }

  @Test fun keepLegibleTextWhenRetryLosesMostOfThePage() {
    val first = OcrReading("Nomor dokumen 0123456789", .71f)
    assertEquals(first, first.bestWith(OcrReading("Nomor", .99f)))
    assertEquals(first, first.bestWith(OcrReading("", 0f)))
    val improved = OcrReading("Nomor dokumen 0123456789 A", .93f)
    assertEquals(improved, first.bestWith(improved))
    assertEquals(improved, OcrReading("", 0f).bestWith(improved))
  }
}
