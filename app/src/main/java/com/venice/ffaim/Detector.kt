package com.venice.ffaim

import android.graphics.RectF
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

class Detector(private val scaleX: Float, private val scaleY: Float) {

    private val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 2.0))
    private val lo1 = Scalar(0.0, 130.0, 90.0)
    private val hi1 = Scalar(10.0, 255.0, 255.0)
    private val lo2 = Scalar(170.0, 130.0, 90.0)
    private val hi2 = Scalar(180.0, 255.0, 255.0)

    fun detect(bgr: Mat): List<RectF> {
        val hsv = Mat(); val m1 = Mat(); val m2 = Mat(); val mask = Mat()
        Imgproc.cvtColor(bgr, hsv, Imgproc.COLOR_RGB2HSV)
        Core.inRange(hsv, lo1, hi1, m1)
        Core.inRange(hsv, lo2, hi2, m2)
        Core.bitwise_or(m1, m2, mask)
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, kernel)
        Imgproc.dilate(mask, mask, kernel)

        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(mask, contours, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        val raw = ArrayList<RectF>()
        for (c in contours) {
            val r = Imgproc.boundingRect(c)
            if (r.width < 12 || r.width > 80) continue
            if (r.height < 2 || r.height > 14) continue
            if (r.width.toFloat() / r.height.coerceAtLeast(1) < 2.2f) continue
            raw.add(RectF(r.x.toFloat(), r.y.toFloat(), (r.x + r.width).toFloat(), (r.y + r.height).toFloat()))
        }

        val merged = merge(raw, 24f)
        return merged.map {
            RectF(
                it.left * scaleX, it.top * scaleY,
                it.right * scaleX, (it.bottom + (it.height() * 2f)) * scaleY
            )
        }
    }

    private fun merge(boxes: List<RectF>, dist: Float): List<RectF> {
        val out = ArrayList<RectF>()
        for (b in boxes.sortedByDescending { it.width() * it.height() }) {
            var hit = false
            for (o in out) {
                if (Math.abs(b.centerX() - o.centerX()) < dist &&
                    Math.abs(b.centerY() - o.centerY()) < dist * 1.6f) {
                    o.union(b); hit = true; break
                }
            }
            if (!hit) out.add(RectF(b))
        }
        return out
    }
}
