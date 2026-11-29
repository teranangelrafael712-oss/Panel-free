package com.venice.ffaim

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import java.nio.ByteBuffer

class Capture(private val ctx: Context, private val projection: MediaProjection) {

    var screenW = 0; private set
    var screenH = 0; private set
    var capW = 0; private set
    var capH = 0; private set

    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var vd: android.hardware.display.VirtualDisplay? = null

    fun start(onFrame: (ByteBuffer, Int, Int, Int) -> Unit) {
        val dm = ctx.resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        capW = (screenW / 3).coerceAtLeast(360)
        capH = (screenH / 3).coerceAtLeast(300)

        thread = HandlerThread("cap").also { it.start() }
        reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)

        reader!!.setOnImageAvailableListener({ r ->
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val p = img.planes[0]
                onFrame(p.buffer, img.width, img.height, p.rowStride)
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
