package com.python121212.infinitebackrooms.app1

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/** Touch grid canvas used by the app1 editor. Drag to paint the selected tool. */
class EditorCanvasView(
    context: Context,
    var data: MapData,
    var tool: CellType,
    private val onChanged: () -> Unit
) : View(context) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private var cellSize = 10f
    private var offsetX = 0f
    private var offsetY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cw = data.cols
        val ch = data.rows
        cellSize = minOf(width.toFloat() / cw, height.toFloat() / ch)
        if (cellSize <= 0f) return
        offsetX = (width - cellSize * cw) / 2f
        offsetY = (height - cellSize * ch) / 2f

        // Background (theme floor)
        fill.style = Paint.Style.FILL
        fill.color = data.theme.floorColor
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)

        for (y in 0 until ch) {
            for (x in 0 until cw) {
                drawCell(canvas, x, y, data.get(x, y))
            }
        }

        // Grid lines
        fill.style = Paint.Style.STROKE
        fill.strokeWidth = 1f
        fill.color = Color.argb(70, 0, 0, 0)
        for (x in 0..cw) {
            val gx = offsetX + x * cellSize
            canvas.drawLine(gx, offsetY, gx, offsetY + cellSize * ch, fill)
        }
        for (y in 0..ch) {
            val gy = offsetY + y * cellSize
            canvas.drawLine(offsetX, gy, offsetX + cellSize * cw, gy, fill)
        }
    }

    private fun drawCell(canvas: Canvas, x: Int, y: Int, type: CellType) {
        val left = offsetX + x * cellSize
        val top = offsetY + y * cellSize
        val right = left + cellSize
        val bottom = top + cellSize
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        fill.style = Paint.Style.FILL

        when (type) {
            CellType.FLOOR -> Unit
            CellType.WALL -> {
                fill.color = data.theme.wallColor
                canvas.drawRect(left, top, right, bottom, fill)
            }
            CellType.PILLAR -> {
                fill.color = data.theme.pillarColor
                canvas.drawRect(left, top, right, bottom, fill)
                fill.color = Color.argb(90, 0, 0, 0)
                val inset = cellSize * 0.22f
                canvas.drawRect(left + inset, top + inset, right - inset, bottom - inset, fill)
            }
            CellType.EXIT -> {
                fill.color = Color.parseColor("#2E7D32")
                canvas.drawRect(left, top, right, bottom, fill)
                drawLabel(canvas, "E", cx, cy, Color.WHITE)
            }
            CellType.KEY -> {
                fill.color = Color.parseColor("#FFC107")
                canvas.drawCircle(cx, cy, cellSize * 0.30f, fill)
                drawLabel(canvas, "K", cx, cy, Color.BLACK)
            }
            CellType.ALMOND -> {
                fill.color = Color.parseColor("#4FC3F7")
                canvas.drawCircle(cx, cy, cellSize * 0.30f, fill)
                drawLabel(canvas, "A", cx, cy, Color.BLACK)
            }
            CellType.SPAWN -> {
                fill.color = Color.parseColor("#1E88E5")
                canvas.drawCircle(cx, cy, cellSize * 0.32f, fill)
                drawLabel(canvas, "S", cx, cy, Color.WHITE)
            }
            CellType.SMILER -> {
                fill.color = Color.BLACK
                canvas.drawCircle(cx, cy, cellSize * 0.36f, fill)
                drawLabel(canvas, "S", cx, cy, Color.WHITE)
            }
            CellType.BACTERIA -> {
                fill.color = Color.parseColor("#7CB342")
                canvas.drawCircle(cx, cy, cellSize * 0.36f, fill)
                drawLabel(canvas, "B", cx, cy, Color.WHITE)
            }
            CellType.HOUND -> {
                fill.color = Color.parseColor("#8D3B2F")
                canvas.drawCircle(cx, cy, cellSize * 0.36f, fill)
                drawLabel(canvas, "H", cx, cy, Color.WHITE)
            }
            CellType.LIGHT -> {
                fill.color = Color.parseColor("#FFF59D")
                canvas.drawCircle(cx, cy, cellSize * 0.26f, fill)
                fill.color = Color.argb(70, 255, 241, 118)
                canvas.drawCircle(cx, cy, cellSize * 0.48f, fill)
            }
        }
    }

    private fun drawLabel(canvas: Canvas, text: String, cx: Float, cy: Float, color: Int) {
        textPaint.color = color
        textPaint.textSize = cellSize * 0.55f
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, cx, baseline, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN ||
            event.actionMasked == MotionEvent.ACTION_MOVE
        ) {
            paintAt(event.x, event.y)
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun paintAt(px: Float, py: Float) {
        if (cellSize <= 0f) return
        val x = ((px - offsetX) / cellSize).toInt()
        val y = ((py - offsetY) / cellSize).toInt()
        if (!data.inBounds(x, y)) return
        if (data.get(x, y) != tool) {
            data.set(x, y, tool)
            invalidate()
            onChanged()
        }
    }
}
