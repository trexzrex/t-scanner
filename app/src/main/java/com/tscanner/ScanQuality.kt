package com.tscanner

/** Conservative warnings for a freshly captured page. A warning suggests a retake; it never blocks a scan. */
internal enum class ScanWarning { BLURRY, OVEREXPOSED, UNDEREXPOSED }

internal object ScanQuality {
  fun warnings(luminance: IntArray, width: Int, height: Int): Set<ScanWarning> {
    require(width >= 0 && height >= 0 && luminance.size == width * height) { "Luminance samples must match the image size." }
    if (width < 5 || height < 5) return emptySet()

    var sum = 0.0
    var sumSquares = 0.0
    var bright = 0
    var dark = 0
    for (value in luminance) {
      val pixel = value.coerceIn(0, 255).toDouble()
      sum += pixel
      sumSquares += pixel * pixel
      if (pixel >= 252) bright++
      if (pixel <= 12) dark++
    }

    val count = luminance.size.toDouble()
    val mean = sum / count
    val contrast = (sumSquares / count - mean * mean).coerceAtLeast(0.0)
    val warnings = mutableSetOf<ScanWarning>()
    if (bright / count >= 0.94 && mean >= 248) warnings += ScanWarning.OVEREXPOSED
    if (dark / count >= 0.94 && mean <= 7) warnings += ScanWarning.UNDEREXPOSED

    var laplacianSum = 0.0
    var laplacianSquares = 0.0
    var samples = 0
    for (y in 1 until height - 1) for (x in 1 until width - 1) {
      val i = y * width + x
      val laplacian = 4 * luminance[i] - luminance[i - 1] - luminance[i + 1] - luminance[i - width] - luminance[i + width]
      laplacianSum += laplacian
      laplacianSquares += laplacian.toDouble() * laplacian
      samples++
    }
    if (samples > 0) {
      val meanLaplacian = laplacianSum / samples
      val edgeDetail = (laplacianSquares / samples - meanLaplacian * meanLaplacian).coerceAtLeast(0.0)
      // Smooth/blank pages have too little contrast for this to be a useful blur signal.
      if (contrast >= 64 && edgeDetail < 20) warnings += ScanWarning.BLURRY
    }
    return warnings
  }
}
