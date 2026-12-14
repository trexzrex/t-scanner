package com.tscanner

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

internal val LocalThemeReveal = compositionLocalOf<(ThemePref, Offset, Boolean) -> Unit> {
  { pref, _, _ -> ThemeState.set(pref) }
}

// Capture the old palette once. The live screen underneath stays interactive throughout.
@Composable
internal fun ThemeReveal(enabled: Boolean, content: @Composable BoxScope.() -> Unit) {
  val layer = rememberGraphicsLayer()
  val scope = rememberCoroutineScope()
  val progress = remember { Animatable(0f) }
  var job by remember { mutableStateOf<Job?>(null) }
  var previous by remember { mutableStateOf<ImageBitmap?>(null) }
  var origin by remember { mutableStateOf(Offset.Zero) }
  var root by remember { mutableStateOf(Offset.Zero) }
  val dark = c.dark
  LaunchedEffect(enabled) { if (!enabled) { job?.cancel(); previous = null } }
  val change: (ThemePref, Offset, Boolean) -> Unit = { pref, point, night ->
    job?.cancel()
    previous = null
    if (!enabled || night == dark || !point.isSpecified) ThemeState.set(pref)
    else job = scope.launch {
      progress.snapTo(0f)
      val snapshot = try { layer.toImageBitmap() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
      origin = point - root
      previous = snapshot
      ThemeState.set(pref)
      if (snapshot != null) {
        try { progress.animateTo(1f, tween(560)) }
        finally { if (previous === snapshot) previous = null }
      }
    }
  }
  CompositionLocalProvider(LocalThemeReveal provides change) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }.drawWithContent {
      if (!enabled) drawContent() else {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
        previous?.let { image ->
          if (image.width != size.width.toInt() || image.height != size.height.toInt()) return@let
          val corner = Offset(max(origin.x, size.width-origin.x), max(origin.y, size.height-origin.y))
          val radius = (corner.getDistance()+1f) * progress.value
          val circle = Path().apply { addOval(Rect(origin, radius)) }
          clipPath(circle, ClipOp.Difference) { drawImage(image) }
        }
      }
    }.background(c.bg), content = content)
  }
}
