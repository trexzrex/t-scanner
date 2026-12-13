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
 * Pinned tools come first, in the order they were pinned. When nothing is pinned, the grid fills up with tools picked
 * at random from the catalog: the order only stays put for the length of the session, so the Home screen does not look
 * frozen but also does not shuffle itself under the user's finger.
 *
 * [sessionSeed] keeps that random pick stable for one session; pass a fresh seed to get a new one.
 */
fun pickShortcuts(pinned: List<String>, catalog: List<String>, sessionSeed: Int): List<String> {
  val known = catalog.toSet()
  val picked = LinkedHashSet<String>()
  // A pin the catalog no longer knows is skipped rather than shown as a blank tile.
  for (id in pinned) {
    if (id in known) picked.add(id)
    if (picked.size == MAX_SHORTCUTS) return picked.toList()
  }
  if (picked.isNotEmpty()) return picked.toList()
  // Nothing pinned: a random handful, without repeats.
  val rest = catalog.filter { it !in picked }
  val random = Random(sessionSeed)
  val shuffled = rest.shuffled(random)
  for (id in shuffled) {
    picked.add(id)
    if (picked.size == MAX_SHORTCUTS) break
  }
  return picked.toList()
}
