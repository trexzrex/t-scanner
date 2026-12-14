package com.tscanner

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGES = 3

@Composable
fun Onboarding(onDone: () -> Unit) {
  val themeDark = c.dark
  CompositionLocalProvider(LocalPalette provides LightPalette) { OnboardingBody(themeDark, onDone) }
}

@Composable
private fun OnboardingBody(themeDark: Boolean, onDone: () -> Unit) {
  val pager = rememberPagerState { PAGES }
  val scope = rememberCoroutineScope()
  val page = pager.currentPage
  val view = LocalView.current
  val controller = WindowCompat.getInsetsController((view.context as Activity).window, view)
  val lightBars = {
    controller.isAppearanceLightStatusBars = true
    controller.isAppearanceLightNavigationBars = true
  }

  LaunchedEffect(Unit) { delay(150); lightBars() }
  DisposableEffect(Unit) {
    lightBars()
    onDispose {
      controller.isAppearanceLightStatusBars = !themeDark
      controller.isAppearanceLightNavigationBars = !themeDark
    }
  }

  val go = { destination: Int -> scope.launch { pager.animateScrollToPage(destination) }; Unit }
  BackHandler(page > 0) { go(page - 1) }

  Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
    Box(Modifier.fillMaxWidth().height(52.dp)) {
      if (page > 0) {
        Box(Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) {
          IconBtn(I.chevronLeft, 24.dp, c.ink, tr("onboarding.back")) { go(page - 1) }
        }
      }
      T(
        "T-Scanner", Type.bold.copy(fontSize = 16.sp, letterSpacing = (-0.3).sp), c.ink,
        Modifier.align(Alignment.Center),
      )
      if (page < PAGES - 1) {
        T(
          tr("onboarding.skip"), Type.med.copy(fontSize = 13.sp), c.sub,
          Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)
            .tap(shape = CircleShape, label = tr("onboarding.skip"), onClick = onDone)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        )
      }
    }

    HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { it }) { index ->
      OnboardingPage(index, pager.currentPage == index)
    }

    Row(
      Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 12.dp)
        .semantics { contentDescription = tr("onboarding.progress", page + 1, PAGES) },
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      repeat(PAGES) { index ->
        val width by animateFloatAsState(if (index == page) 28f else 8f, tween(220), label = "onboardingProgress")
        Box(
          Modifier.weight(width).height(4.dp)
            .background(if (index == page) c.accent else c.line, CircleShape),
        )
      }
    }

    val action = if (page == PAGES - 1) tr("onboarding.finish") else tr("onboarding.continue")
    Box(
      Modifier.padding(horizontal = 24.dp).padding(top = 20.dp).fillMaxWidth().height(56.dp)
        .tap(shape = CircleShape, scaleTo = 0.98f, label = action) {
          if (page < PAGES - 1) go(page + 1) else onDone()
        }
        .background(c.ink, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      T(action, Type.button, c.onInk, maxLines = 1)
    }
    T(
      tr("onboarding.noAccount"), Type.small, c.faint,
      Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), align = TextAlign.Center,
    )
  }
}

@Composable
private fun OnboardingPage(index: Int, active: Boolean) {
  val title = tr(when (index) {
    0 -> "onboarding.scan.title"
    1 -> "onboarding.edit.title"
    else -> "onboarding.share.title"
  })
  val body = tr(when (index) {
    0 -> "onboarding.scan.body"
    1 -> "onboarding.edit.body"
    else -> "onboarding.share.body"
  })
  val entrance by animateFloatAsState(if (active) 1f else 0f, tween(360), label = "onboardingPage")

  Column(
    Modifier.fillMaxSize().padding(horizontal = 24.dp).graphicsLayer {
      alpha = 0.68f + entrance * 0.32f
      translationY = (1f - entrance) * 18.dp.toPx()
    },
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
      OnboardingArtwork(index, active, Modifier.fillMaxWidth().height(320.dp))
    }
    T(
      title,
      Type.title.copy(fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
      c.ink, Modifier.fillMaxWidth(), align = TextAlign.Center,
    )
    T(
      body, Type.body.copy(fontSize = 14.sp, lineHeight = 21.sp), c.sub,
      Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), align = TextAlign.Center,
    )
  }
}

@Composable
private fun OnboardingArtwork(index: Int, active: Boolean, modifier: Modifier = Modifier) {
  val accent = c.accent
  val accentSoft = c.accentSoft
  val paper = c.surface
  val sunken = c.sunken
  val line = c.line
  val sweep = androidx.compose.runtime.remember { Animatable(0f) }
  LaunchedEffect(index, active) {
    if (index == 0 && active) {
      while (true) {
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
        delay(300)
      }
    } else {
      sweep.snapTo(0f)
    }
  }

  Box(modifier, contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val center = Offset(w * 0.5f, h * 0.51f)
      val beamProgress = sweep.value
      drawCircle(Brush.radialGradient(listOf(accentSoft.copy(alpha = 0.95f), Color.Transparent), center, w * 0.46f), radius = w * 0.46f, center = center)

      when (index) {
        0 -> {
          val pageW = w * 0.47f
          val pageH = h * 0.64f
          val left = (w - pageW) / 2
          val top = (h - pageH) / 2
          rotate(-5f, center) {
            drawRoundRect(Color.Black.copy(alpha = 0.07f), Offset(left, top + 9.dp.toPx()), Size(pageW, pageH), CornerRadius(22.dp.toPx()))
            drawRoundRect(paper, Offset(left, top), Size(pageW, pageH), CornerRadius(22.dp.toPx()))
            drawRoundRect(line, Offset(left, top), Size(pageW, pageH), CornerRadius(22.dp.toPx()), style = Stroke(1.dp.toPx()))
            for (row in 0..4) {
              val y = top + pageH * (0.37f + row * 0.09f)
              drawLine(line, Offset(left + pageW * 0.2f, y), Offset(left + pageW * (if (row == 1) 0.79f else 0.8f), y), 2.dp.toPx(), StrokeCap.Round)
            }
            val x0 = left + pageW * 0.12f
            val x1 = left + pageW * 0.88f
            val y0 = top + pageH * 0.15f
            val y1 = top + pageH * 0.88f
            val length = pageW * 0.14f
            val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            listOf(
              Triple(Offset(x0, y0), Offset(x0 + length, y0), Offset(x0, y0 + length)),
              Triple(Offset(x1, y0), Offset(x1 - length, y0), Offset(x1, y0 + length)),
              Triple(Offset(x1, y1), Offset(x1 - length, y1), Offset(x1, y1 - length)),
              Triple(Offset(x0, y1), Offset(x0 + length, y1), Offset(x0, y1 - length)),
            ).forEach { (corner, horizontal, vertical) ->
              drawLine(accent, corner, horizontal, stroke.width, StrokeCap.Round)
              drawLine(accent, corner, vertical, stroke.width, StrokeCap.Round)
            }
            val beamY = top + pageH * (0.15f + beamProgress * 0.73f)
            drawLine(accent.copy(alpha = 0.42f), Offset(x0, beamY), Offset(x1, beamY), 1.dp.toPx(), StrokeCap.Round)
          }
        }

        1 -> {
          val pageW = w * 0.43f
          val pageH = h * 0.58f
          val left = (w - pageW) / 2
          val top = (h - pageH) / 2
          drawRoundRect(paper, Offset(left, top), Size(pageW, pageH), CornerRadius(22.dp.toPx()))
          drawRoundRect(line, Offset(left, top), Size(pageW, pageH), CornerRadius(22.dp.toPx()), style = Stroke(1.dp.toPx()))
          drawRoundRect(sunken, Offset(left + pageW * 0.17f, top + pageH * 0.17f), Size(pageW * 0.66f, pageH * 0.15f), CornerRadius(7.dp.toPx()))
          for (row in 0..3) {
            val y = top + pageH * (0.43f + row * 0.11f)
            drawLine(line, Offset(left + pageW * 0.18f, y), Offset(left + pageW * 0.82f, y), 2.dp.toPx(), StrokeCap.Round)
          }
          drawRoundRect(accent.copy(alpha = 0.12f), Offset(left + pageW * 0.13f, top + pageH * 0.36f), Size(pageW * 0.74f, pageH * 0.42f), CornerRadius(12.dp.toPx()))
          drawRoundRect(accent, Offset(left + pageW * 0.13f, top + pageH * 0.36f), Size(pageW * 0.74f, pageH * 0.42f), CornerRadius(12.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
          drawCircle(accent, w * 0.038f, Offset(left + pageW * 0.87f, top + pageH * 0.77f))
          drawLine(Color.White, Offset(left + pageW * 0.83f, top + pageH * 0.77f), Offset(left + pageW * 0.86f, top + pageH * 0.80f), 2.dp.toPx(), StrokeCap.Round)
          drawLine(Color.White, Offset(left + pageW * 0.86f, top + pageH * 0.80f), Offset(left + pageW * 0.92f, top + pageH * 0.72f), 2.dp.toPx(), StrokeCap.Round)
        }

        else -> {
          val cardW = w * 0.43f
          val cardH = h * 0.51f
          val left = (w - cardW) / 2
          val top = (h - cardH) / 2
          rotate(-8f, Offset(w * 0.48f, h * 0.5f)) {
            drawRoundRect(sunken, Offset(left - cardW * 0.12f, top + cardH * 0.08f), Size(cardW, cardH), CornerRadius(18.dp.toPx()))
            drawRoundRect(paper, Offset(left, top), Size(cardW, cardH), CornerRadius(18.dp.toPx()))
            drawRoundRect(line, Offset(left, top), Size(cardW, cardH), CornerRadius(18.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawRoundRect(accent, Offset(left + cardW * 0.14f, top + cardH * 0.16f), Size(cardW * 0.48f, cardH * 0.2f), CornerRadius(8.dp.toPx()))
            for (row in 0..2) {
              val y = top + cardH * (0.56f + row * 0.1f)
              drawLine(line, Offset(left + cardW * 0.15f, y), Offset(left + cardW * 0.84f, y), 2.dp.toPx(), StrokeCap.Round)
            }
          }
          drawCircle(paper, w * 0.06f, Offset(w * 0.76f, h * 0.72f))
          drawCircle(accent, w * 0.06f, Offset(w * 0.76f, h * 0.72f), style = Stroke(2.dp.toPx()))
          drawLine(accent, Offset(w * 0.735f, h * 0.72f), Offset(w * 0.755f, h * 0.74f), 2.dp.toPx(), StrokeCap.Round)
          drawLine(accent, Offset(w * 0.755f, h * 0.74f), Offset(w * 0.79f, h * 0.69f), 2.dp.toPx(), StrokeCap.Round)
        }
      }
    }

    when (index) {
      0 -> {
        ArtworkChip(tr("scan.looking"), Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
        ArtworkChip(tr("scan.auto"), Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp), accent = true)
      }
      1 -> {
        ArtworkChip(tr("onboarding.edit.title"), Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), accent = true)
      }
      else -> {
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 17.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          ArtworkChip("PDF")
          ArtworkChip("Word")
          ArtworkChip("Excel")
          ArtworkChip("PPT")
        }
      }
    }
  }
}

@Composable
private fun ArtworkChip(text: String, modifier: Modifier = Modifier, accent: Boolean = false) {
  T(
    text, Type.label.copy(fontSize = 11.sp), if (accent) c.onInk else c.ink,
    modifier
      .shadow(5.dp, CircleShape)
      .background(if (accent) c.accent else c.surface, CircleShape)
      .padding(horizontal = 13.dp, vertical = 8.dp),
    maxLines = 1,
  )
}
