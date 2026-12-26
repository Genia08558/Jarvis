package com.jarvis.assistant

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ExifInterface
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.ByteArrayInputStream

/** Глаза: один кадр с фронтальной или основной камеры, только по команде. */
object Eyes {
    private var busy = false

    @SuppressLint("MissingPermission")
    fun shoot(c: Context, front: Boolean, done: (Bitmap?) -> Unit) {
        if (busy) return
        busy = true
        val main = Handler(Looper.getMainLooper())
        var device: CameraDevice? = null
        var reader: ImageReader? = null
        var finished = false
        fun finish(bmp: Bitmap?) {
            if (finished) return
            finished = true
            busy = false
            device?.close()
            reader?.close()
            done(bmp)
        }
        try {
            val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val side = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == side }
            val info = cm.getCameraCharacteristics(id)
            val sizes = info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(ImageFormat.JPEG)
            val size = sizes.filter { it.width <= 1920 }.maxByOrNull { it.width * it.height } ?: sizes.last()
            val turn = info.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val r = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 3)
            reader = r
            var start = 0L
            r.setOnImageAvailableListener({ src ->
                val image = if (finished) null else src.acquireLatestImage()
                if (image != null) {
                    if (start == 0L) start = SystemClock.elapsedRealtime()
                    // первые кадры тёмные: ждём, пока камера подстроит свет
                    if (SystemClock.elapsedRealtime() - start < 1200) image.close()
                    else {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        image.close()
                        finish(decode(bytes))
                    }
                }
            }, main)
            main.postDelayed({ finish(null) }, 8000)
            cm.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    if (finished) { camera.close(); return }
                    try {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(listOf(r.surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                if (finished) return
                                try {
                                    val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                    request.addTarget(r.surface)
                                    request.set(CaptureRequest.JPEG_ORIENTATION, turn)
                                    session.setRepeatingRequest(request.build(), null, main)
                                } catch (e: Exception) { finish(null) }
                            }
                            override fun onConfigureFailed(session: CameraCaptureSession) { finish(null) }
                        }, main)
                    } catch (e: Exception) { finish(null) }
                }
                override fun onDisconnected(camera: CameraDevice) { finish(null) }
                override fun onError(camera: CameraDevice, error: Int) { finish(null) }
            }, main)
        } catch (e: Exception) {
            finish(null)
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val degrees = when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
    }
}
