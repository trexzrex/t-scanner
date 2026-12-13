package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollageTest {
  @Test
  fun gridFillsLastRowWithRemainingPhotos() {
    val tiles = collageTiles(CollageLayout.Grid, 3, 120, 120, 6)
    assertEquals(listOf(
      CollageRect(6, 6, 57, 57), CollageRect(63, 6, 114, 57),
      CollageRect(6, 63, 114, 114),
    ), tiles)
  }

  @Test
  fun everyLayoutKeepsPhotosWithinTheCanvasWithoutOverlapping() {
    for (layout in CollageLayout.entries) for (count in 2..6) {
      val tiles = collageTiles(layout, count, 120, 151, 6)
      assertEquals(count, tiles.size)
      for ((i, tile) in tiles.withIndex()) {
        assertTrue(tile.left >= 6 && tile.top >= 6 && tile.right <= 114 && tile.bottom <= 145)
        assertTrue(tile.right > tile.left && tile.bottom > tile.top)
        assertTrue(tiles.take(i).none { other ->
          tile.left < other.right && tile.right > other.left &&
            tile.top < other.bottom && tile.bottom > other.top
        })
      }
    }
  }

  @Test
  fun cropCentersThePhotoAndPreservesItsAspectRatio() {
    assertEquals(CollageRect(100, 0, 300, 200), collageCrop(400, 200, 100, 100))
    assertEquals(CollageRect(0, 150, 200, 250), collageCrop(200, 400, 200, 100))
    assertEquals(CollageRect(0, 0, 1, 1), collageCrop(1, 1, 100, 1))
  }
}
