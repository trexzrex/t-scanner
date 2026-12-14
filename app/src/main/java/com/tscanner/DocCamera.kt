package com.tscanner

import android.content.Context
import android.graphics.Bitmap
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.lifecycle.LiveData
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.suspendCancellableCoroutine
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class CameraControlState(
  val zoom: Float = 1f,
  val minZoom: Float = 1f,
  val maxZoom: Float = 1f,
  val exposure: Int = 0,
  val minExposure: Int = 0,
  val maxExposure: Int = 0,
  val exposureStep: Float = 1f,
)

// The live 3:4 camera: preview, page edges and barcodes on the analysis stream, and full-resolution capture.
// Results arrive on the analysis thread; the screen posts them to its own state.
class DocCamera(context: Context) {
  val preview = PreviewView(context).apply {
    scaleType = PreviewView.ScaleType.FILL_CENTER // fills the space like a camera app; the photo keeps the full frame
    implementationMode = PreviewView.ImplementationMode.COMPATIBLE // TextureView: composites correctly under Compose
  }
  private val worker = Executors.newSingleThreadExecutor()
  private var provider: ProcessCameraProvider? = null
  private var capture: ImageCapture? = null
  private var boundCamera: Camera? = null
  private var cases = emptyArray<UseCase>()
  private var observedZoom: LiveData<ZoomState>? = null
  private var zoomObserver: Observer<ZoomState>? = null
  private var controls = CameraControlState()
  internal var onControlsChanged: (CameraControlState) -> Unit = {}
  private var bookRotation: Int? = null
  private val orientation = object : OrientationEventListener(context) {
    override fun onOrientationChanged(degrees: Int) {
      if (degrees != ORIENTATION_UNKNOWN) bookRotation = UseCase.snapToSurfaceRotation(degrees)
    }
  }
  private var frame = 0
  private val barcodeReader = MultiFormatReader().apply { setHints(null) }
  private var lastBarcode: Pair<String, String>? = null

  @Volatile var detecting = true
  @Volatile var barcodes = false
  var onDetect: (List<Float>?) -> Unit = {}
  var onBarcode: (String, String) -> Unit = { _, _ -> }

  fun showWholeFrame(show: Boolean) {
    val scale = if (show) PreviewView.ScaleType.FIT_CENTER else PreviewView.ScaleType.FILL_CENTER
    if (preview.scaleType != scale) preview.scaleType = scale
  }

  var flash = "off"
    set(value) {
      field = value
      capture?.flashMode = flashMode()
    }

  private fun flashMode() = when (flash) {
    "on" -> ImageCapture.FLASH_MODE_ON
    "auto" -> ImageCapture.FLASH_MODE_AUTO
    else -> ImageCapture.FLASH_MODE_OFF
  }

  /** Binds preview, capture and analysis to the back camera, or the front one when `front`. Rebinding switches lens. */
  suspend fun bind(owner: LifecycleOwner, front: Boolean = false) {
    val p = ProcessCameraProvider.awaitInstance(preview.context)
    if (worker.isShutdown) return
    if (orientation.canDetectOrientation()) orientation.enable()
    val ratio = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    val previewCase = Preview.Builder().setResolutionSelector(ratio).build().also { it.surfaceProvider = preview.surfaceProvider }
    val captureCase = ImageCapture.Builder().setResolutionSelector(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setFlashMode(flashMode()).build()
    val analysis = ImageAnalysis.Builder().setResolutionSelector(ratio).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
      .also { it.setAnalyzer(worker, ::analyze) }
    zoomObserver?.let { observer -> observedZoom?.removeObserver(observer) }
    zoomObserver = null
    observedZoom = null
    provider?.unbind(*cases)
    capture = null
    val bound = p.bindToLifecycle(owner, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, UseCaseGroup.Builder().addUseCase(previewCase).addUseCase(captureCase).addUseCase(analysis).build())
    provider = p
    boundCamera = bound
    cases = arrayOf(previewCase, captureCase, analysis)
    capture = captureCase
    val exposure = bound.cameraInfo.exposureState
    val exposureRange = exposure.exposureCompensationRange
    controls = CameraControlState(
      zoom = 1f,
      minZoom = 1f,
      maxZoom = 1f,
      exposure = exposure.exposureCompensationIndex,
      minExposure = exposureRange.lower,
      maxExposure = exposureRange.upper,
      exposureStep = exposure.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: 1f,
    )
    onControlsChanged(controls)
    val zoom = bound.cameraInfo.zoomState
    zoom.value?.let(::updateZoom)
    val observer = Observer<ZoomState> { updateZoom(it) }
    observedZoom = zoom
    zoomObserver = observer
    zoom.observe(owner, observer)
  }

  private fun updateZoom(zoom: ZoomState) {
    controls = controls.copy(zoom = zoom.zoomRatio, minZoom = zoom.minZoomRatio, maxZoom = zoom.maxZoomRatio)
    onControlsChanged(controls)
  }

  internal fun focusAt(x: Float, y: Float) {
    if (preview.width <= 0 || preview.height <= 0) return
    val point = preview.meteringPointFactory.createPoint(x.coerceIn(0f, preview.width.toFloat()), y.coerceIn(0f, preview.height.toFloat()))
    runCatching { boundCamera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build()) }
  }

  internal fun setZoomRatio(ratio: Float) {
    val state = boundCamera?.cameraInfo?.zoomState?.value ?: return
    boundCamera?.cameraControl?.setZoomRatio(ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio))
  }

  internal fun zoomBy(scale: Float) {
    val state = boundCamera?.cameraInfo?.zoomState?.value ?: return
    setZoomRatio((state.zoomRatio * scale).coerceIn(state.minZoomRatio, state.maxZoomRatio))
  }

  internal fun setExposure(index: Int) {
    val camera = boundCamera ?: return
    if (index !in controls.minExposure..controls.maxExposure) return
    camera.cameraControl.setExposureCompensationIndex(index)
    controls = controls.copy(exposure = index)
    onControlsChanged(controls)
  }

  fun release() {
    orientation.disable()
    zoomObserver?.let { observer -> observedZoom?.removeObserver(observer) }
    zoomObserver = null
    observedZoom = null
    provider?.unbind(*cases)
    provider = null
    capture = null
    boundCamera = null
    worker.shutdown()
  }

  private fun analyze(image: ImageProxy) {
    image.use {
      frame++
      if (!barcodes) lastBarcode = null
      if (barcodes && frame % 4 == 0) {
        val plane = it.planes[0]
        val w = it.width
        val h = it.height
        val bytes = ByteArray(w * h)
        val buf = plane.buffer
        for (row in 0 until h) { // copy luminance row by row; rowStride can exceed width
          buf.position(row * plane.rowStride)
          buf.get(bytes, row * w, w)
        }
        val decoded = decodeBarcode(bytes, w, h) ?: run {
          // Read linear codes in either orientation, regardless of the sensor's orientation.
          val turned = ByteArray(bytes.size)
          for (y in 0 until h) for (x in 0 until w) turned[x * h + h - 1 - y] = bytes[y * w + x]
          decodeBarcode(turned, h, w)
        }
        if (decoded != null && decoded != lastBarcode) {
          lastBarcode = decoded
          onBarcode(decoded.first, decoded.second)
        }
      }
      if (!detecting || frame % 2 != 0 || !DocVision.ready()) return
      // Color, not just luminance: many page/table edges are a color change more than a brightness change.
      val bmp = it.toBitmap()
      val rgb = Mat()
      Utils.bitmapToMat(bmp, rgb)
      bmp.recycle()
      Imgproc.cvtColor(rgb, rgb, Imgproc.COLOR_RGBA2RGB)
      when (it.imageInfo.rotationDegrees) { // analysis frames arrive sensor-rotated; detect on the upright view
        90 -> Core.rotate(rgb, rgb, Core.ROTATE_90_CLOCKWISE)
        180 -> Core.rotate(rgb, rgb, Core.ROTATE_180)
        270 -> Core.rotate(rgb, rgb, Core.ROTATE_90_COUNTERCLOCKWISE)
      }
      val corners = PageDetector.detect(rgb)
      rgb.release()
      onDetect(corners?.map { c -> c.toFloat() })
    }
  }

  private fun decodeBarcode(bytes: ByteArray, width: Int, height: Int): Pair<String, String>? = try {
    val source = PlanarYUVLuminanceSource(bytes, width, height, 0, 0, width, height, false)
    val result = barcodeReader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
    result.text to result.barcodeFormat.name
  } catch (_: NotFoundException) {
    null
  } finally {
    barcodeReader.reset()
  }

  /** A full-resolution upright JPEG; Book uses the physical orientation even with the screen locked. */
  suspend fun takePicture(book: Boolean = false): Photo = suspendCancellableCoroutine { cont ->
    val c = capture ?: return@suspendCancellableCoroutine cont.resumeWithException(IllegalStateException("Camera is not ready yet."))
    val displayRotation = preview.display?.rotation ?: Surface.ROTATION_0
    c.targetRotation = if (book) bookRotation ?: displayRotation else displayRotation
    c.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
      override fun onCaptureSuccess(image: ImageProxy) {
        var file: File? = null
        try {
          val bmp = image.use {
            if (!cont.isActive) return
            DocVision.rotate(it.toBitmap(), it.imageInfo.rotationDegrees.toFloat())
          }
          try {
            val out = DocVision.newFile(File(appContext.cacheDir, "doc-scans")).also { file = it }
            FileOutputStream(out).use { check(bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
            val corners = if (book) null else DocVision.detectBitmap(bmp)?.map { it.toFloat() }
            cont.resume(Photo(out.path, bmp.width, bmp.height, corners)) { _, lost, _ -> deleteQuietly(lost.path) }
          } finally {
            bmp.recycle()
          }
        } catch (e: Exception) {
          file?.delete()
          cont.resumeWithException(e)
        }
      }

      override fun onError(e: ImageCaptureException) = cont.resumeWithException(e)
    })
  }
}
