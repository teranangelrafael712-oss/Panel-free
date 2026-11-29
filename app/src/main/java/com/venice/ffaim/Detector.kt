package com.venice.ffaim

import android.graphics.RectF
import java.nio.ByteBuffer

class Detector(private val scaleX: Float, private val scaleY: Float) {

    var lastCount = 0
        private set

    fun detect(buf: ByteBuffer, w: Int, h: Int, rowStride: Int): List<RectF> {
        val gw = w / CELL + 1
        val gh = h / CELL + 1
        val grid = BooleanArray(gw * gh)
        var hits = 0

        var y = 0
        while (y < h) {
            val rs = y * rowStride
            var x = 0
            while (x < w) {
                val i = rs + x * 4
                val r = buf.get(i).toInt() and 0xFF
                val g = buf.get(i + 1).toInt() and 0xFF
                val b = buf.get(i + 2).toInt() and 0xFF
                if (r > 105 && r > g + 45 && r > b + 45 && g < 200) {
                    grid[(y / CELL) * gw + (x / CELL)] = true
                    hits++
                }
                x += 2
            }
            y += 2
        }
        lastCount = hits
        if (hits == 0) return emptyList()

        return components(grid, gw, gh).take(12).map {
            RectF(
                it.left * scaleX,
                it.top * scaleY,
                it.right * scaleX,
                it.bottom * scaleY + Config.headOffset
            )
        }
    }

    private fun components(grid: BooleanArray, gw: Int, gh: Int): List<RectF> {
        val seen = BooleanArray(grid.size)
        val stack = IntArray(grid.size)
        val out = ArrayList<RectF>()

        for (i in grid.indices) {
            if (!grid[i] || seen[i]) continue
            var sp = 0
            stack[sp++] = i
            seen[i] = true
            var minX = gw
            var maxX = 0
            var minY = gh
            var maxY = 0
            var cells = 0

            while (sp > 0) {
                val c = stack[--sp]
                val cy = c / gw
                val cx = c % gw
                cells++
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = cx + dx
                        val ny = cy + dy
                        if (nx < 0 || ny < 0 || nx >= gw || ny >= gh) continue
                        val n = ny * gw + nx
                        if (grid[n] && !seen[n]) {
                            seen[n] = true
                            stack[sp++] = n
                        }
                    }
                }
            }

            if (cells < 2) continue
            val bw = (maxX - minX + 1) * CELL
            val bh = (maxY - minY + 1) * CELL
            if (bw < 14 || bw > 170) continue
            if (bh > 52) continue
            if (bw.toFloat() / bh < 2.0f) continue

            out.add(
                RectF(
                    (minX * CELL).toFloat(), (minY * CELL).toFloat(),
                    ((maxX + 1) * CELL).toFloat(), ((maxY + 1) * CELL).toFloat()
                )
            )
        }
        return out
    }

    companion object {
        private const val CELL = 8
    }
}
