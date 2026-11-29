package com.venice.ffaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

class OverlayView(ctx: Context) : View(ctx) {

    @Volatile private var boxes: List<RectF> = emptyList()
    @Volatile private var fov = 220

    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22d3ee"); style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#ef4444"); style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4ade80"); style = Paint.Style.STROKE; strokeWidth = 3f
    }

    fun update(list: List<RectF>, fovRadius: Int) {
        boxes = list
        fov = fovRadius
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, fov.toFloat(), fovPaint)
        canvas.drawLine(cx - 8, cy, cx + 8, cy, fovPaint)
        canvas.drawLine(cx, cy - 8, cx, cy + 8, fovPaint)

        if (!Config.antenna) return
        for (b in boxes) {
            canvas.drawRect(b, boxPaint)
            val ax = b.centerX()
            val ay = b.top
            canvas.drawLine(cx, cy, ax, ay, linePaint)
            canvas.drawCircle(ax, ay, 4f, linePaint)
        }
    }
}
