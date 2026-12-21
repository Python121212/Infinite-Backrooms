package com.python121212.infinitebackrooms.app1

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private class EntityState(
    val type: CellType,
    var x: Float,
    var y: Float,
    val speed: Float
)

/**
 * Top-down playable preview of the edited map (prototype for checking the feel).
 * Drag anywhere to move (virtual joystick). Collect every KEY, then reach EXIT.
 * Sanity drains over time / near entities; ALMOND restores it; LIGHT slows the drain.
 */
class PreviewView(
    context: Context,
    private val source: MapData,
    private val onHud: (String) -> Unit,
    private val onFinish: (String) -> Unit
) : View(context) {

    private val cells: MutableList<CellType> = source.cells.toMutableList()
    private val theme: MapTheme = source.theme

    private var playerX = 1.5f
    private var playerY = 1.5f
    private var facing = 0f
    private var joyDx = 0f
    private var joyDy = 0f
    private var joyOriginX = 0f
    private var joyOriginY = 0f
    private var joyActive = false

    private var sanity = 100f
    private var keysCollected = 0
    private var keysTotal = 0
    private var finished = false
    private var elapsed = 0f
    private var lastHudSecond = -1

    private val entities = mutableListOf<EntityState>()
    private val handler = Handler(Looper.getMainLooper())
    private var lastMillis = 0L

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private var cellSize = 10f
    private var offsetX = 0f
    private var offsetY = 0f

    private val loop = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val dt = if (lastMillis == 0L) 0.016f else ((now - lastMillis) / 1000f).coerceIn(0f, 0.05f)
            lastMillis = now
            update(dt)
            invalidate()
            handler.postDelayed(this, 33L)
        }
    }

    init {
        resetState()
        lastMillis = System.currentTimeMillis()
        handler.post(loop)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(loop)
        super.onDetachedFromWindow()
    }

    private fun getCell(x: Int, y: Int): CellType {
        if (x !in 0 until source.cols || y !in 0 until source.rows) return CellType.WALL
        return cells[y * source.cols + x]
    }

    private fun blocked(x: Float, y: Float): Boolean {
        val t = getCell(x.toInt(), y.toInt())
        return t == CellType.WALL || t == CellType.PILLAR
    }

    private fun resetState() {
        val spawn = source.firstOf(CellType.SPAWN) ?: Pair(1, 1)
        playerX = spawn.first + 0.5f
        playerY = spawn.second + 0.5f
        sanity = 100f
        keysCollected = 0
        keysTotal = source.count(CellType.KEY)
        finished = false
        elapsed = 0f
        lastHudSecond = -1
        entities.clear()
        for (y in 0 until source.rows) {
            for (x in 0 until source.cols) {
                val t = source.get(x, y)
                val speed = when (t) {
                    CellType.SMILER -> 2.1f
                    CellType.BACTERIA -> 1.6f
                    CellType.HOUND -> 1.35f
                    else -> 0f
                }
                if (speed > 0f) {
                    entities.add(EntityState(t, x + 0.5f, y + 0.5f, speed))
                }
            }
        }
    }

    fun restart() {
        // Rebuild pickups/entities from the source map.
        for (i in cells.indices) cells[i] = source.cells[i]
        resetState()
        invalidate()
        pushHud(force = true)
    }

    private fun update(dt: Float) {
        if (finished || dt <= 0f) return
        elapsed += dt

        // Player movement (drag joystick), axis-separated collision.
        if (joyActive && (joyDx != 0f || joyDy != 0f)) {
            val speed = 3.4f
            val nx = playerX + joyDx * speed * dt
            val ny = playerY + joyDy * speed * dt
            if (!blocked(nx, playerY)) playerX = nx
            if (!blocked(playerX, ny)) playerY = ny
            facing = atan2(joyDy, joyDx)
        }

        // Entities chase the player.
        var nearest = Float.MAX_VALUE
        for (e in entities) {
            val dx = playerX - e.x
            val dy = playerY - e.y
            val dist = hypot(dx, dy)
            if (dist < nearest) nearest = dist
            if (dist > 0.01f && dist < 11f) {
                val vx = dx / dist * e.speed * dt
                val vy = dy / dist * e.speed * dt
                if (!blocked(e.x + vx, e.y)) e.x += vx
                if (!blocked(e.x, e.y + vy)) e.y += vy
            }
        }

        // Sanity: base drain by theme, less near lights, more near entities.
        var drain = theme.drainPerSec
        if (nearLight()) drain *= 0.45f
        if (nearest < 4f) drain += (4f - nearest) * 1.6f
        if (nearest < 1.2f) drain += 6f
        sanity = (sanity - drain * dt).coerceIn(0f, 100f)

        // Pickups / exit on the player's cell.
        val cx = playerX.toInt()
        val cy = playerY.toInt()
        when (getCell(cx, cy)) {
            CellType.KEY -> {
                cells[cy * source.cols + cx] = CellType.FLOOR
                keysCollected++
                pushHud(force = true)
            }
            CellType.ALMOND -> {
                cells[cy * source.cols + cx] = CellType.FLOOR
                sanity = (sanity + 35f).coerceAtMost(100f)
                pushHud(force = true)
            }
            CellType.EXIT -> {
                if (keysCollected >= keysTotal) {
                    finish("ESCAPED!  Time ${elapsed.toInt()}s\nSanity left: ${sanity.toInt()}")
                    return
                }
            }
            else -> Unit
        }

        if (sanity <= 0f) {
            finish("SANITY LOST...\nTime ${elapsed.toInt()}s")
            return
        }
        pushHud(force = false)
    }

    private fun nearLight(): Boolean {
        val cx = playerX.toInt()
        val cy = playerY.toInt()
        for (y in cy - 2..cy + 2) {
            for (x in cx - 2..cx + 2) {
                if (getCell(x, y) == CellType.LIGHT) return true
            }
        }
        return false
    }

    private fun finish(message: String) {
        finished = true
        pushHud(force = true)
        onFinish(message)
        invalidate()
    }

    private fun pushHud(force: Boolean) {
        val sec = elapsed.toInt()
        if (!force && sec == lastHudSecond) return
        lastHudSecond = sec
        val keyText = if (keysTotal == 0) "Keys: -" else "Keys: $keysCollected/$keysTotal"
        val hint = if (keysCollected < keysTotal) "Find the key(s), then the EXIT (E)"
        else "Key OK! Go to the EXIT (E)"
        onHud("${theme.label} | Sanity ${sanity.toInt()} | $keyText | ${sec}s\n$hint")
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cw = source.cols
        val ch = source.rows
        cellSize = minOf(width.toFloat() / cw, height.toFloat() / ch)
        if (cellSize <= 0f) return
        offsetX = (width - cellSize * cw) / 2f
        offsetY = (height - cellSize * ch) / 2f

        fill.style = Paint.Style.FILL
        fill.color = theme.floorColor
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)

        for (y in 0 until ch) {
            for (x in 0 until cw) {
                drawCell(canvas, x, y, getCell(x, y))
            }
        }

        // Entities
        for (e in entities) {
            val ex = offsetX + e.x * cellSize
            val ey = offsetY + e.y * cellSize
            fill.color = when (e.type) {
                CellType.SMILER -> Color.BLACK
                CellType.BACTERIA -> Color.parseColor("#7CB342")
                CellType.HOUND -> Color.parseColor("#8D3B2F")
                else -> Color.GRAY
            }
            canvas.drawCircle(ex, ey, cellSize * 0.38f, fill)
            val label = when (e.type) {
                CellType.SMILER -> "S"
                CellType.BACTERIA -> "B"
                else -> "H"
            }
            drawLabel(canvas, label, ex, ey, Color.WHITE)
        }

        // Player
        val px = offsetX + playerX * cellSize
        val py = offsetY + playerY * cellSize
        fill.color = Color.WHITE
        canvas.drawCircle(px, py, cellSize * 0.32f, fill)
        fill.style = Paint.Style.STROKE
        fill.strokeWidth = 3f
        fill.color = Color.parseColor("#1E88E5")
        canvas.drawCircle(px, py, cellSize * 0.32f, fill)
        fill.style = Paint.Style.FILL
        val nx = px + cos(facing) * cellSize * 0.45f
        val ny = py + sin(facing) * cellSize * 0.45f
        canvas.drawCircle(nx, ny, cellSize * 0.10f, fill)

        // Joystick visuals
        if (joyActive) {
            fill.color = Color.argb(90, 255, 255, 255)
            canvas.drawCircle(joyOriginX, joyOriginY, 56f, fill)
            fill.color = Color.argb(160, 255, 255, 255)
            canvas.drawCircle(joyOriginX + joyDx * 56f, joyOriginY + joyDy * 56f, 26f, fill)
        }

        if (finished) {
            fill.color = Color.argb(160, 0, 0, 0)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
            textPaint.color = Color.WHITE
            textPaint.textSize = cellSize * 0.9f
            val msg = if (sanity <= 0f) "SANITY LOST" else "ESCAPED!"
            canvas.drawText(msg, width / 2f, height / 2f, textPaint)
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
            CellType.WALL -> {
                fill.color = theme.wallColor
                canvas.drawRect(left, top, right, bottom, fill)
            }
            CellType.PILLAR -> {
                fill.color = theme.pillarColor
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
            CellType.LIGHT -> {
                fill.color = Color.parseColor("#FFF59D")
                canvas.drawCircle(cx, cy, cellSize * 0.26f, fill)
                fill.color = Color.argb(70, 255, 241, 118)
                canvas.drawCircle(cx, cy, cellSize * 0.48f, fill)
            }
            else -> Unit
        }
    }

    private fun drawLabel(canvas: Canvas, text: String, cx: Float, cy: Float, color: Int) {
        textPaint.color = color
        textPaint.textSize = cellSize * 0.55f
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, cx, baseline, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                joyActive = true
                joyOriginX = event.x
                joyOriginY = event.y
                joyDx = 0f
                joyDy = 0f
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (joyActive) {
                    var dx = (event.x - joyOriginX) / 60f
                    var dy = (event.y - joyOriginY) / 60f
                    val len = hypot(dx, dy)
                    if (len > 1f) {
                        dx /= len
                        dy /= len
                    }
                    joyDx = dx
                    joyDy = dy
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                joyActive = false
                joyDx = 0f
                joyDy = 0f
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
