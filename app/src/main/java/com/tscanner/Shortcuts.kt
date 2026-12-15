package com.tscanner

import kotlin.random.Random

// The Home screen shows a small grid of tools. Which tools it shows is decided here, in plain logic, so it can be
// tested without a phone.

/** How many tools the Home grid shows at most. */
const val MAX_SHORTCUTS = 8

/**
 * The seed for the random pick. It lives as long as the app does, so the Home grid keeps the same tools for the whole
 * session and only changes when the app is started again.
 */
object ShortcutSession {
  val seed: Int = Random.nextInt()
}

/**
 * The tools the Home grid shows.
 *
 * Newest pin first. Shuffle the entire catalog before skipping duplicates so the other tiles keep their order.
 *
 * [sessionSeed] keeps that random pick stable for one session; pass a fresh seed to get a new one.
 */
fun pickShortcuts(pinned: List<String>, catalog: List<String>, sessionSeed: Int): List<String> {
  val known = catalog.toSet()
  val picked = LinkedHashSet<String>()
  // A pin the catalog no longer knows is skipped rather than shown as a blank tile.
  for (id in pinned.asReversed()) {
    if (id in known) picked.add(id)
    if (picked.size == MAX_SHORTCUTS) return picked.toList()
  }
  for (id in catalog.shuffled(Random(sessionSeed))) {
    picked.add(id)
    if (picked.size == MAX_SHORTCUTS) break
  }
  return picked.toList()
}
