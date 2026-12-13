package com.tscanner

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarcodeDecodeTest {
  @Test fun qrPayloadIsReturnedVerbatim() {
    val payload = "https://example.invalid/path?q=2"
    val image = MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, 240, 240)
    val pixels = IntArray(240 * 240) { if (image[it % 240, it / 240]) 0xff000000.toInt() else -1 }
    val result = decodeBarcode(240, 240, pixels)
    assertEquals(BarcodeFormat.QR_CODE, result?.barcodeFormat)
    assertEquals(payload, result?.text)
  }

  @Test fun readsVerticalLinearBarcode() {
    val image = MultiFormatWriter().encode("5901234123457", BarcodeFormat.EAN_13, 320, 120)
    val pixels = IntArray(120 * 320) { if (image[it / 120, 119 - it % 120]) 0xff000000.toInt() else -1 }
    assertEquals("5901234123457", decodeBarcode(120, 320, pixels)?.text)
  }

  @Test fun blankImageReturnsNoResult() {
    assertNull(decodeBarcode(160, 160, IntArray(160 * 160) { -1 }))
  }
}
