package com.tscanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Paint.font(s: PaperStyle) {
  textSize = s.size
  color = s.color
  typeface = Typeface.create(if (s.serif) Typeface.SERIF else Typeface.SANS_SERIF,
    (if (s.bold) Typeface.BOLD else 0) or (if (s.italic) Typeface.ITALIC else 0))
}

internal fun androidPaperMetrics(): PaperMetrics {
  val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
  return PaperMetrics { text, style -> paint.font(style); paint.measureText(text) }
}

private fun decodePaperImage(bytes: ByteArray): Bitmap? {
  val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
  opts.inJustDecodeBounds = false
  opts.inSampleSize = 1
  while (maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize > 1500) opts.inSampleSize *= 2
  return BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
}

@Composable
internal fun PaperReader(pages: List<PaperPage>) {
  var size by remember { mutableStateOf(IntSize.Zero) }
  var scale by remember(pages) { mutableFloatStateOf(1f) }
  var origin by remember(pages) { mutableStateOf(Offset.Zero) }
  val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.FILTER_BITMAP_FLAG) }
  val border = c.lineStrong.toArgb()
  val label = c.sub.toArgb()
  val images = remember(pages) { mutableStateMapOf<ByteArray,Bitmap>() }
  val gutter = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
  val base = (size.width-2*gutter).coerceAtLeast(1f)
  val offsets = remember(size,pages,gutter) {
    val starts = FloatArray(pages.size+1) { gutter }
    pages.forEachIndexed { i,p -> starts[i+1] = starts[i] + base*p.height/p.width + gutter*3 }
    starts
  }
  fun move(focus: Offset, delta: Offset, factor: Float) {
    val next = (scale*factor).coerceIn(1f,12f)
    val pos = focus + delta - (focus-origin)*(next/scale)
    origin = Offset(pos.x.coerceIn(size.width*(1-next),0f), pos.y.coerceIn(minOf(0f,size.height-offsets.last()*next),0f))
    scale = next
  }
  LaunchedEffect(size) { move(Offset.Zero,Offset.Zero,1f) }
  val first = (-origin.y/scale).let { offsets.binarySearch(it).let { n -> if (n < 0) -n-2 else n } }.coerceIn(pages.indices)
  val last = ((size.height-origin.y)/scale).let { offsets.binarySearch(it).let { n -> if (n < 0) -n-2 else n } }.coerceIn(first,pages.lastIndex)
  LaunchedEffect(first,last,pages) {
    val wanted = (first..last).flatMap { pages[it].boxes.mapNotNull { b -> b.image } }.distinct()
    images.keys.toList().filterNot { it in wanted }.forEach { images.remove(it) }
    for (bytes in wanted) if (bytes !in images) {
      withContext(Dispatchers.IO) { decodePaperImage(bytes) }?.let { images[bytes] = it }
    }
  }
  val description = remember(first,last,pages) { (first..last).joinToString("\n") { i ->
    pages[i].title + " " + pages[i].words.joinToString(" ", limit = 500) { it.text }
  } }
  Canvas(Modifier.fillMaxSize().background(c.sunken).onSizeChanged { size = it }
    .semantics { contentDescription = description }
    .pointerInput(size,pages) { detectTapGestures(onDoubleTap = { move(it,Offset.Zero,if (scale > 1f) 1f/scale else 2.5f) }) }
    .pointerInput(size,pages) { detectTransformGestures { center,pan,zoom,_ -> move(center,pan,zoom) } }) {
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.clipRect(0f,0f,size.width.toFloat(),size.height.toFloat())
    canvas.translate(origin.x,origin.y)
    canvas.scale(scale,scale)
    for (i in first..last) {
      val p = pages[i]
      val fit = base/p.width
      canvas.save()
      canvas.translate(gutter,offsets[i])
      paint.style = Paint.Style.FILL
      paint.color = label
      paint.typeface = Typeface.DEFAULT
      paint.textSize = gutter
      canvas.drawText("${p.title}  ${i+1} / ${pages.size}".trim(),0f,fit*p.height+gutter*1.85f,paint)
      canvas.scale(fit,fit)
      paint.color = border
      canvas.drawRect(0f,0f,p.width,p.height+1.2f/fit,paint)
      canvas.clipRect(0f,0f,p.width,p.height)
      canvas.drawColor(Color.WHITE)
      for (b in p.boxes) {
        val rect = RectF(b.x,b.y,b.x+b.w,b.y+b.h)
        paint.style = Paint.Style.FILL
        if (b.image != null) {
          images[b.image]?.let { canvas.drawBitmap(it,null,rect,paint) }
          continue
        }
        if (b.fill != null) { paint.color = b.fill; canvas.drawRect(rect,paint) }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .48f
        paint.color = Color.GRAY
        canvas.drawRect(rect,paint)
      }
      paint.style = Paint.Style.FILL
      for (word in p.words) {
        paint.font(word.style)
        canvas.drawText(word.text,word.x,word.y,paint)
      }
      canvas.restore()
    }
    canvas.restore()
  }
}
