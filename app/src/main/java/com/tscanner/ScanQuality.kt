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
    // Ignore the desk around a centered page. Preserve white paper with distinct ink,
    // even when most pixels clip. A blank margin alone is insufficient evidence.
    var pale = 0
    var shadows = 0
    var ink = 0
    var highlights = 0
    var center = 0
    for (y in height / 5 until height - height / 5) for (x in width / 5 until width - width / 5) {
      val v = luminance[y * width + x]
      if (v >= 246) pale++
      if (v <= 18) shadows++
      if (v < 200) ink++
      if (v > 64) highlights++
      center++
    }
    if ((bright / count >= 0.94 && mean >= 248 && contrast < 180) ||
      (bright / count >= 0.30 && pale >= center * 0.75 && ink < center * 0.005 &&
        (pale < center || bright / count >= 0.55))) warnings += ScanWarning.OVEREXPOSED
    if ((dark / count >= 0.94 && mean <= 7) ||
      (dark / count >= 0.30 && shadows >= center * 0.80 && highlights < center * 0.005)) warnings += ScanWarning.UNDEREXPOSED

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
