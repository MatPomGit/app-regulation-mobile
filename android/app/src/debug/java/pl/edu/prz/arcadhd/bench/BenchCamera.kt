package pl.edu.prz.arcadhd.bench

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.ImageReader
import android.os.Handler
import android.os.SystemClock
import kotlin.math.abs

/** Engineering load only: inspect a sparse luma sample in memory, never retain an image. */
@Suppress("DEPRECATION")
internal class BenchCamera(
    private val context: Context,
    private val handler: Handler,
    private val onFrame: (Long) -> Unit,
    private val onFailure: () -> Unit,
    private val lensFacing: Int = CameraCharacteristics.LENS_FACING_FRONT,
) : AutoCloseable {
    private var reader: ImageReader? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var closed = false
    var dimensions: String? = null
        private set

    @SuppressLint("MissingPermission")
    fun open() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            fail()
            return
        }
        try {
            val manager = context.getSystemService(CameraManager::class.java) ?: return fail()
            val cameraId = manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                    lensFacing
            } ?: return fail()
            val size = manager.getCameraCharacteristics(cameraId)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.YUV_420_888)
                ?.filter { it.width.toLong() * it.height <= 640L * 480L }
                ?.minByOrNull { abs(it.width.toLong() * it.height - 640L * 480L) }
                ?: return fail()
            dimensions = "${size.width}x${size.height}"
            val source = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
            reader = source
            source.setOnImageAvailableListener({ input ->
                if (!closed) {
                    try {
                        input.acquireLatestImage()?.use { image ->
                            val plane = image.planes.firstOrNull() ?: return@use
                            val buffer = plane.buffer
                            var sum = 0
                            var samples = 0
                            for (y in 1..8) for (x in 1..8) {
                                val offset = image.height * y / 9 * plane.rowStride +
                                    image.width * x / 9 * plane.pixelStride
                                if (offset in 0 until buffer.limit()) {
                                    sum += buffer.get(offset).toInt() and 255
                                    samples++
                                }
                            }
                            if (samples == 64 && sum in 1 until 64 * 255) {
                                onFrame(SystemClock.elapsedRealtimeNanos())
                            }
                        }
                    } catch (_: IllegalStateException) {
                        fail()
                    }
                }
            }, handler)
            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (closed) {
                        camera.close()
                        return
                    }
                    device = camera
                    try {
                        camera.createCaptureSession(listOf(source.surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(configured: CameraCaptureSession) {
                                if (closed) {
                                    configured.close()
                                    return
                                }
                                session = configured
                                try {
                                    val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                    request.addTarget(source.surface)
                                    configured.setRepeatingRequest(request.build(), null, handler)
                                } catch (_: Exception) {
                                    fail()
                                }
                            }

                            override fun onConfigureFailed(configured: CameraCaptureSession) {
                                configured.close()
                                fail()
                            }
                        }, handler)
                    } catch (_: Exception) {
                        fail()
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    fail()
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    fail()
                }
            }, handler)
        } catch (_: Exception) {
            fail()
        }
    }

    private fun fail() {
        if (closed) return
        close()
        onFailure()
    }

    override fun close() {
        if (closed) return
        closed = true
        session?.close()
        device?.close()
        reader?.close()
    }
}
