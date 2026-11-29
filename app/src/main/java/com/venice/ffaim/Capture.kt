package com.venice.ffaim

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

class Capture(private val ctx: Context, private val projection: MediaProjection) {

    var screenW = 0; private set
    var screenH = 0; private set
    var capW = 0; private set
    var capH = 0; private set

    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var vd: android.hardware.display.VirtualDisplay? = null
    private val rgb = Mat()

    fun start(onFrame: (Mat) -> Unit) {
        val dm = ctx.resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        capW = (screenW / 2).coerceAtLeast(480)
        capH = (screenH / 2).coerceAtLeast(270)

        thread = HandlerThread("cap").also { it.start() }
        reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)

        reader!!.setOnImageAvailableListener({ r ->
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val plane = img.planes[0]
                val cols = plane.rowStride / plane.pixelStride
                val full = Mat(img.height, cols, CvType.CV_8UC4, plane.buffer)
                val roi = full.submat(0, img.height, 0, img.width)
                Imgproc.cvtColor(roi, rgb, Imgproc.COLOR_RGBA2RGB)
                onFrame(rgb)
            } catch (_: Throwable) {
            } finally {
                img.close()
            }
        }, Handler(thread!!.looper))

        vd = projection.createVirtualDisplay(
            "ffaim", capW, capH, DisplayMetrics.DENSITY_DEFAULT,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface, null, null
        )
    }

    fun stop() {
        vd?.release(); vd = null
        reader?.close(); reader = null
        thread?.quitSafely(); thread = null
    }
}
