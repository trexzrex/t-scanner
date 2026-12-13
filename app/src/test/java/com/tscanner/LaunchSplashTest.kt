package com.tscanner

import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchSplashTest {
  @Test fun wipeOpensBottomRightFirstAndTopLeftLast() {
    for ((width, height) in listOf(300f to 650f, 1080f to 2400f, 1500f to 1050f)) {
      val rise = 0.85f * width
      val margin = 38f * minOf(width / 300f, height / 650f) / 0.762f
      val bottomRight = height + rise
      assertTrue(splashEdge(bottomRight, margin, 0f) > bottomRight)
      assertTrue(splashEdge(bottomRight, margin, 0.1f) < bottomRight)
      assertTrue(splashEdge(bottomRight, margin, 0.9f) > 0f)
      assertTrue(splashEdge(bottomRight, margin, 1f) < 0f)
    }
  }
}
