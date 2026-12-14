package com.tscanner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

// One colour family: Cobalt. The accent is the sharp one, Ink is the text colour and the dark surfaces, and Soft is
// the quiet second surface (the Recent card, the hero's words). Light is cool paper; dark is a blue-tinted near-black.
// Loud surfaces are a radial glow with film grain, not a glossy linear gradient.
object Brand {
  val accent = Color(0xFF254FC3) // cobalt
  val ink = Color(0xFF1C2839) // deep navy ink: text, primary buttons, the tab bar
  val soft = Color(0xFFDCE5FA) // quiet second surface
  val camera = Color(0xFF7EA6FF) // the camera button and detection marks
}

@Immutable
data class Palette(
  val bg: Color, // screen background
  val surface: Color, // grouped lists, inputs, dialogs
  val sunken: Color, // tiles behind artwork, pressed rows, search, segmented track
  val page: Color, // paper inside illustrations
  val ink: Color, // text and primary buttons
  val sub: Color,
  val faint: Color,
  val line: Color,
  val lineStrong: Color,
  val accent: Color,
  val accentSoft: Color,
  val accentInk: Color,
  val onInk: Color, // text on primary buttons
  val hero: List<Color>, // the loud surface: base, middle, glow
  val panel: Color, // the floating tab bar's glass
  val onPanel: Color,
  val onPanelSub: Color,
  val dark: Boolean,
)

val LightPalette = Palette(
  bg = Color(0xFFF4F6FA), surface = Color(0xFFFFFFFF), sunken = Color(0xFFE9EFF9), page = Color(0xFFFFFFFF),
  ink = Brand.ink, sub = Color(0xFF4C5B70), faint = Color(0xFF8593A8), line = Color(0xFFD5DEEB),
  lineStrong = Color(0xFFBFCDE3), accent = Brand.accent, accentSoft = Color(0xFFE4EBFB), accentInk = Color(0xFF1B3B96),
  onInk = Color(0xFFFFFFFF),
  hero = listOf(Brand.ink, Brand.accent, Brand.camera),
  panel = Brand.ink, onPanel = Color(0xFFFFFFFF), onPanelSub = Color(0xFFA7B4C9),
  dark = false,
)

// Dark is a blue-tinted near-black: Cobalt is the only colour in it.
val DarkPalette = Palette(
  bg = Color(0xFF0E1421), surface = Color(0xFF161D2C), sunken = Color(0xFF1E2637), page = Color(0xFF222B3D),
  ink = Color(0xFFE9EFFA), sub = Color(0xFFA3B0C6), faint = Color(0xFF6B7891), line = Color(0xFF26304A),
  lineStrong = Color(0xFF35405C), accent = Brand.camera, accentSoft = Color(0xFF1C2740), accentInk = Color(0xFFBFD4FF),
  onInk = Color(0xFF0E1421),
  hero = listOf(Color(0xFF0E1421), Color(0xFF1D3A80), Brand.camera), // near-black, the glow alone carries the colour
  panel = Color(0xFF161D2C), onPanel = Color(0xFFE9EFFA), onPanelSub = Color(0xFF8A99B4),
  dark = true,
)

// The scanner is its own dark, camera-style surface in both themes: the dark palette's near-blacks, with the lighter
// cobalt for detection and actions (and Ink on top of it).
object ScanUi {
  val bg = Color(0xFF0B1120)
  val panel = Color(0xFF151D2E)
  val raised = Color(0xFF222C42)
  val text = Color(0xFFFFFFFF)
  val dim = Color(0xFF92A1BC)
  val line = Color(0xFF243050)
  val accent = Brand.camera
  val accentSoft = Color(0x337EA6FF)
  val onAccent = Brand.ink
  val scrim = Color(0x99000000)
}

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** The active palette. */
val c: Palette @Composable get() = LocalPalette.current

// Poppins throughout. It runs tall, so line heights are ~1.3x to keep accents and descenders unclipped.
val Poppins = FontFamily(
  Font(R.font.poppins_regular, FontWeight.Normal),
  Font(R.font.poppins_medium, FontWeight.Medium),
  Font(R.font.poppins_semibold, FontWeight.SemiBold),
  Font(R.font.poppins_bold, FontWeight.Bold),
)

object Type {
  private fun s(size: Float, weight: FontWeight, line: Float? = null, spacing: Float = 0f) = TextStyle(
    fontFamily = Poppins, fontWeight = weight, fontSize = size.sp,
    lineHeight = (line ?: (size * 1.32f)).sp, letterSpacing = spacing.sp,
  )
  val largeTitle = s(32f, FontWeight.SemiBold, 42f, -0.5f)
  val homeBrand = s(32f, FontWeight.Bold, 42f)
  val homeHeading = s(25f, FontWeight.Bold, 33f)
  val homeItem = s(14f, FontWeight.Bold, 20f)
  val tabLabel = s(12f, FontWeight.Normal, 16f)
  val title = s(25f, FontWeight.SemiBold, 33f, -0.3f)
  val hero = s(25f, FontWeight.SemiBold, 33f, -0.4f)
  val body = s(15f, FontWeight.Normal, 22f)
  val small = s(13f, FontWeight.Normal, 19f)
  val item = s(15f, FontWeight.Medium)
  val label = s(13f, FontWeight.SemiBold)
  val button = s(15f, FontWeight.SemiBold)
  val num = s(12.5f, FontWeight.Medium)
  val med = s(13.5f, FontWeight.Medium)
  val bold = s(14f, FontWeight.SemiBold)
  val big = s(26f, FontWeight.SemiBold, 32f, -0.6f) // the reference's big numbers: sizes and counts
  val caption = s(11.5f, FontWeight.Medium, 16f, 1.4f) // uppercase section labels, spaced out
}

// Deliberately not one radius for everything: small things are tighter.
object Radius {
  val tile = 10.dp
  val control = 12.dp
  val group = 16.dp
  val card = 22.dp
  val hero = 30.dp
}

enum class ThemePref { System, Light, Dark }

object ThemeState {
  private val file get() = File(appContext.filesDir, "theme.txt") // same file the Expo app used
  var pref by mutableStateOf(read())
    private set

  private fun read(): ThemePref = try {
    when (file.takeIf { it.exists() }?.readText()?.trim()) {
      "light" -> ThemePref.Light
      "dark" -> ThemePref.Dark
      else -> ThemePref.System
    }
  } catch (_: Exception) {
    ThemePref.System
  }

  fun set(p: ThemePref) {
    pref = p
    try { file.writeText(p.name.lowercase()) } catch (_: Exception) {}
  }
}
