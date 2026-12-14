package com.tscanner

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.compose.ui.graphics.toArgb
import kotlin.math.min
import kotlin.math.roundToInt

internal const val LAUNCH_SPLASH_DURATION_MS = 1_600L
internal const val LAUNCH_SPLASH_WIPE_START_MS = 1_150
internal const val LAUNCH_SPLASH_WIPE_DURATION_MS = 450

internal fun splashEdge(bottomRight: Float, margin: Float, progress: Float): Float =
  (bottomRight + margin) * (1f - progress) - margin * progress

internal fun Activity.showLaunchSplash() {
  val motionEnabled = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
  else Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
  if (!motionEnabled) return

  // The real app draws underneath from its first frame. Only this cover gets clipped.
  val content = findViewById<ViewGroup>(android.R.id.content)
  content.addView(LaunchSplash(context = this), ViewGroup.LayoutParams(-1, -1))
  if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
}

private class LaunchSplash(context: Context) : View(context) {
  private val title = context.getString(R.string.app_name)
  private val navy = context.getColor(R.color.splash_background)
  private val mark = context.getDrawable(R.drawable.ic_launcher_foreground)!!.mutate()
  private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFFE9EFFA.toInt()
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  }
  private val cursor = Paint().apply { color = Brand.camera.toArgb() }
  private val band = Paint()
  private val bandMatrix = Matrix()
  private val cover = Path()
  private var halfBand = 0f
  private var titleLeft = 0f
  private var baseline = 0f
  private var elapsed = 0
  private var started = false
  private val animator = ValueAnimator.ofInt(0, LAUNCH_SPLASH_DURATION_MS.toInt()).apply {
    duration = LAUNCH_SPLASH_DURATION_MS
    interpolator = LinearInterpolator()
    addUpdateListener {
      elapsed = it.animatedValue as Int
      invalidate()
    }
    addListener(object : AnimatorListenerAdapter() {
      override fun onAnimationEnd(animation: Animator) {
        (parent as? ViewGroup)?.removeView(this@LaunchSplash)
      }
    })
  }

  init {
    isClickable = true // Don't activate controls hidden by the splash.
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    val scale = min(w / 300f, h / 650f)
    val centerX = w / 2f
    val centerY = h / 2f - 27f * scale
    // Reuse the existing 108-unit mark; its actual visible width is 44 units.
    val radius = 51f * scale * 108f / 44f
    mark.setBounds((centerX - radius).roundToInt(), (centerY - radius).roundToInt(),
      (centerX + radius).roundToInt(), (centerY + radius).roundToInt())
    val metrics = resources.displayMetrics
    text.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f * scale / metrics.density, metrics)
    titleLeft = centerX - text.measureText(title) / 2f
    baseline = centerY + 94f * scale

    // Normal to the diagonal y = edge - 0.85x; same edge drives the shader and cover.
    halfBand = 38f * scale
    if (halfBand <= 0f) return
    val dx = halfBand * 0.648f
    val dy = halfBand * 0.762f
    val cobalt = Brand.accent.toArgb() and 0x00FFFFFF
    band.shader = LinearGradient(-dx, -dy, dx, dy,
      intArrayOf(cobalt, cobalt or 0x28000000, 0x80396AF2.toInt(), cobalt or 0x45000000, cobalt),
      floatArrayOf(0f, 0.28f, 0.5f, 0.66f, 1f), Shader.TileMode.CLAMP)
  }

  override fun onDraw(canvas: Canvas) {
    if (!started) {
      started = true
      post { if (isAttachedToWindow) animator.start() }
    }

    val wiping = elapsed >= LAUNCH_SPLASH_WIPE_START_MS
    val w = width.toFloat()
    val h = height.toFloat()
    val rise = 0.85f * w
    var edge = 0f
    canvas.save()
    if (wiping) {
      val progress = (elapsed - LAUNCH_SPLASH_WIPE_START_MS) / LAUNCH_SPLASH_WIPE_DURATION_MS.toFloat()
      val margin = halfBand / 0.762f
      edge = splashEdge(h + rise, margin, progress)
      cover.rewind()
      cover.moveTo(0f, -rise - margin - 1f)
      cover.lineTo(w, -rise - margin - 1f)
      cover.lineTo(w, edge - rise)
      cover.lineTo(0f, edge)
      cover.close()
      canvas.clipPath(cover)
    }

    canvas.drawColor(navy)
    val fade = (elapsed / 220f).coerceAtMost(1f)
    mark.alpha = (255f * (1f - (1f - fade) * (1f - fade))).roundToInt()
    mark.draw(canvas)

    if (elapsed >= 200) {
      val characters = ((elapsed - 200) * (title.length - 1) / 310 + 1).coerceAtMost(title.length)
      canvas.drawText(title, 0, characters, titleLeft, baseline, text)
      if (characters < title.length) {
        val x = titleLeft + text.measureText(title, 0, characters) + text.textSize * 0.10f
        canvas.drawRect(x, baseline + text.ascent(), x + text.textSize * 0.07f, baseline + text.descent(), cursor)
      }
    }
    canvas.restore()

    if (wiping) {
      bandMatrix.setTranslate(0f, edge)
      band.shader?.setLocalMatrix(bandMatrix)
      canvas.drawRect(0f, 0f, w, h, band)
    }
  }

  override fun onDetachedFromWindow() {
    // Activity teardown already detaches the view; don't remove it again from the end callback.
    animator.removeAllListeners()
    animator.cancel()
    super.onDetachedFromWindow()
  }
}
