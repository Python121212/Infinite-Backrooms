package com.python121212.infinitebackrooms.app1

import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * OpenGL ES voxel renderer + fly camera for the app1 3D builder.
 *
 * Building is Minecraft-like: look at a block (crosshair raycast),
 * press Place to add the selected block on the faced side, or
 * Break to remove the targeted block (the y=0 floor layer is protected).
 * Movement is creative-fly style (no gravity / collision) so building
 * at any height stays simple in this prototype.
 */
class VoxelRenderer(
    @Volatile var world: World3D,
    private val onWorldChanged: () -> Unit
) : GLSurfaceView.Renderer {

    // Camera (block units). yaw=0 looks toward +Z, pitch>0 looks up.
    @Volatile var camX = 10f
    @Volatile var camY = 7.5f
    @Volatile var camZ = -1.5f
    @Volatile var yaw = 0f
    @Volatile var pitch = -0.6f

    // Held movement inputs (set from UI buttons on the main thread).
    @Volatile var fwdHeld = false
    @Volatile var backHeld = false
    @Volatile var leftHeld = false
    @Volatile var rightHeld = false
    @Volatile var upHeld = false
    @Volatile var downHeld = false

    @Volatile var selectedBlock: BlockType = BlockType.WALL
    @Volatile private var placeRequested = false
    @Volatile private var breakRequested = false
    @Volatile private var rebuildNeeded = true

    private var program = 0
    private var posHandle = 0
    private var colorHandle = 0
    private var mvpHandle = 0
    private var posBuffer: FloatBuffer? = null
    private var colorBuffer: FloatBuffer? = null
    private var vertexCount = 0
    private var meshBuilt = false
    private var aspect = 1f
    private var lastFrameMillis = 0L

    private val mainHandler = Handler(Looper.getMainLooper())

    fun requestRebuild() {
        rebuildNeeded = true
    }

    fun queuePlace() {
        placeRequested = true
    }

    fun queueBreak() {
        breakRequested = true
    }

    fun resetView() {
        camX = world.width / 2f
        camY = 7.5f
        camZ = -1.5f
        yaw = 0f
        pitch = -0.6f
    }

    // ------------------------------------------------------------ GL setup

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        val bg = world.theme.floorColor
        GLES20.glClearColor(
            Color.red(bg) / 255f * 0.35f,
            Color.green(bg) / 255f * 0.35f,
            Color.blue(bg) / 255f * 0.35f,
            1f
        )
        program = createProgram()
        if (program != 0) {
            posHandle = GLES20.glGetAttribLocation(program, "aPos")
            colorHandle = GLES20.glGetAttribLocation(program, "aColor")
            mvpHandle = GLES20.glGetUniformLocation(program, "uMVP")
        }
        meshBuilt = false
        rebuildNeeded = true
        lastFrameMillis = System.currentTimeMillis()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspect = if (height == 0) 1f else width.toFloat() / height.toFloat()
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.currentTimeMillis()
        val dt = if (lastFrameMillis == 0L) 0.016f
        else ((now - lastFrameMillis) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMillis = now

        if (placeRequested) {
            placeRequested = false
            doPlace()
        }
        if (breakRequested) {
            breakRequested = false
            doBreak()
        }
        updateCamera(dt)

        if ((rebuildNeeded || !meshBuilt) && program != 0) {
            rebuildMesh()
            rebuildNeeded = false
            meshBuilt = true
        }
        if (program == 0 || vertexCount == 0) return

        val bg = world.theme.floorColor
        GLES20.glClearColor(
            Color.red(bg) / 255f * 0.35f,
            Color.green(bg) / 255f * 0.35f,
            Color.blue(bg) / 255f * 0.35f,
            1f
        )
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)

        val proj = FloatArray(16)
        Matrix.perspectiveM(proj, 0, 70f, aspect, 0.1f, 100f)

        val dir = forwardVector()
        val view = FloatArray(16)
        Matrix.setLookAtM(
            view, 0,
            camX, camY, camZ,
            camX + dir[0], camY + dir[1], camZ + dir[2],
            0f, 1f, 0f
        )
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)

        val pb = posBuffer
        val cb = colorBuffer
        if (pb != null && cb != null) {
            pb.position(0)
            GLES20.glEnableVertexAttribArray(posHandle)
            GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, pb)
            cb.position(0)
            GLES20.glEnableVertexAttribArray(colorHandle)
            GLES20.glVertexAttribPointer(colorHandle, 4, GLES20.GL_FLOAT, false, 0, cb)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
            GLES20.glDisableVertexAttribArray(posHandle)
            GLES20.glDisableVertexAttribArray(colorHandle)
        }
    }

    private fun forwardVector(): FloatArray {
        val cp = cos(pitch)
        return floatArrayOf(sin(yaw) * cp, sin(pitch), cos(yaw) * cp)
    }

    private fun updateCamera(dt: Float) {
        if (dt <= 0f) return
        val speed = 6f * dt
        // Horizontal forward / screen-right derived from yaw.
        val fx = sin(yaw)
        val fz = cos(yaw)
        val rx = -cos(yaw)
        val rz = sin(yaw)
        var mx = 0f
        var mz = 0f
        var my = 0f
        if (fwdHeld) { mx += fx; mz += fz }
        if (backHeld) { mx -= fx; mz -= fz }
        if (rightHeld) { mx += rx; mz += rz }
        if (leftHeld) { mx -= rx; mz -= rz }
        if (upHeld) my += 1f
        if (downHeld) my -= 1f
        camX = (camX + mx * speed).coerceIn(-2f, world.width + 2f)
        camY = (camY + my * speed).coerceIn(0.6f, world.height + 3f)
        camZ = (camZ + mz * speed).coerceIn(-2f, world.depth + 2f)
    }

    // ------------------------------------------------------------ mesh

    private fun blockColor(type: BlockType): Int {
        val t = world.theme
        return when (type) {
            BlockType.FLOOR -> t.floorColor
            BlockType.WALL -> t.wallColor
            BlockType.PILLAR -> t.pillarColor
            BlockType.LIGHT -> Color.parseColor("#FFF59D")
            BlockType.EXIT -> Color.parseColor("#2E7D32")
            BlockType.KEY -> Color.parseColor("#FFC107")
            BlockType.ALMOND -> Color.parseColor("#4FC3F7")
            BlockType.SPAWN -> Color.parseColor("#1E88E5")
            BlockType.SMILER -> Color.parseColor("#111111")
            BlockType.BACTERIA -> Color.parseColor("#7CB342")
            BlockType.HOUND -> Color.parseColor("#8D3B2F")
            BlockType.AIR -> Color.BLACK
        }
    }

    private fun rebuildMesh() {
        val positions = ArrayList<Float>(8192)
        val colors = ArrayList<Float>(8192)
        // Face directions: neighbour offset, shade, corner offsets (x,y,z) 0..1
        val dirs = listOf(
            intArrayOf(1, 0, 0) to 0.82f,
            intArrayOf(-1, 0, 0) to 0.82f,
            intArrayOf(0, 1, 0) to 1.0f,
            intArrayOf(0, -1, 0) to 0.55f,
            intArrayOf(0, 0, 1) to 0.68f,
            intArrayOf(0, 0, -1) to 0.68f
        )
        fun corners(dir: IntArray): Array<IntArray> {
            return when {
                dir[0] == 1 -> arrayOf(
                    intArrayOf(1, 0, 0), intArrayOf(1, 1, 0),
                    intArrayOf(1, 1, 1), intArrayOf(1, 0, 1)
                )
                dir[0] == -1 -> arrayOf(
                    intArrayOf(0, 0, 1), intArrayOf(0, 1, 1),
                    intArrayOf(0, 1, 0), intArrayOf(0, 0, 0)
                )
                dir[1] == 1 -> arrayOf(
                    intArrayOf(0, 1, 1), intArrayOf(1, 1, 1),
                    intArrayOf(1, 1, 0), intArrayOf(0, 1, 0)
                )
                dir[1] == -1 -> arrayOf(
                    intArrayOf(0, 0, 0), intArrayOf(1, 0, 0),
                    intArrayOf(1, 0, 1), intArrayOf(0, 0, 1)
                )
                dir[2] == 1 -> arrayOf(
                    intArrayOf(0, 0, 1), intArrayOf(1, 0, 1),
                    intArrayOf(1, 1, 1), intArrayOf(0, 1, 1)
                )
                else -> arrayOf(
                    intArrayOf(1, 0, 0), intArrayOf(0, 0, 0),
                    intArrayOf(0, 1, 0), intArrayOf(1, 1, 0)
                )
            }
        }

        synchronized(world) {
            for (y in 0 until world.height) {
                for (z in 0 until world.depth) {
                    for (x in 0 until world.width) {
                        val type = world.get(x, y, z)
                        if (type == BlockType.AIR) continue
                        val base = blockColor(type)
                        val r = Color.red(base) / 255f
                        val g = Color.green(base) / 255f
                        val b = Color.blue(base) / 255f
                        for ((dir, shade) in dirs) {
                            val n = world.get(x + dir[0], y + dir[1], z + dir[2])
                            if (n != BlockType.AIR) continue
                            val cs = corners(dir)
                            val order = intArrayOf(0, 1, 2, 0, 2, 3)
                            for (idx in order) {
                                val c = cs[idx]
                                positions.add(x + c[0].toFloat())
                                positions.add(y + c[1].toFloat())
                                positions.add(z + c[2].toFloat())
                                colors.add(r * shade)
                                colors.add(g * shade)
                                colors.add(b * shade)
                                colors.add(1f)
                            }
                        }
                    }
                }
            }
        }

        posBuffer = floatBufferOf(positions)
        colorBuffer = floatBufferOf(colors)
        vertexCount = positions.size / 3
    }

    private fun floatBufferOf(list: ArrayList<Float>): FloatBuffer {
        val arr = FloatArray(list.size)
        for (i in list.indices) arr[i] = list[i]
        val buf = ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(arr)
        buf.position(0)
        return buf
    }

    // ------------------------------------------------------------ editing

    private data class Hit(val x: Int, val y: Int, val z: Int, val nx: Int, val ny: Int, val nz: Int)

    /** Amanatides & Woo voxel traversal from the camera along its facing. */
    private fun raycast(maxDist: Float = 9f): Hit? {
        val dir = forwardVector()
        var cx = kotlin.math.floor(camX).toInt()
        var cy = kotlin.math.floor(camY).toInt()
        var cz = kotlin.math.floor(camZ).toInt()
        val stepX = if (dir[0] > 0f) 1 else -1
        val stepY = if (dir[1] > 0f) 1 else -1
        val stepZ = if (dir[2] > 0f) 1 else -1
        fun tDelta(d: Float): Float = if (abs(d) < 1e-6f) Float.POSITIVE_INFINITY else abs(1f / d)
        fun tMax(pos: Float, cell: Int, d: Float, step: Int): Float {
            if (abs(d) < 1e-6f) return Float.POSITIVE_INFINITY
            return if (step > 0) (cell + 1f - pos) / d else (pos - cell) / -d
        }
        var tMaxX = tMax(camX, cx, dir[0], stepX)
        var tMaxY = tMax(camY, cy, dir[1], stepY)
        var tMaxZ = tMax(camZ, cz, dir[2], stepZ)
        val tdX = tDelta(dir[0])
        val tdY = tDelta(dir[1])
        val tdZ = tDelta(dir[2])
        var nx = 0
        var ny = 0
        var nz = 0
        var t = 0f
        var guard = 0
        while (t <= maxDist && guard < 256) {
            guard++
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                cx += stepX
                t = tMaxX
                tMaxX += tdX
                nx = -stepX; ny = 0; nz = 0
            } else if (tMaxY < tMaxZ) {
                cy += stepY
                t = tMaxY
                tMaxY += tdY
                nx = 0; ny = -stepY; nz = 0
            } else {
                cz += stepZ
                t = tMaxZ
                tMaxZ += tdZ
                nx = 0; ny = 0; nz = -stepZ
            }
            if (t > maxDist) break
            if (world.get(cx, cy, cz) != BlockType.AIR) {
                return Hit(cx, cy, cz, nx, ny, nz)
            }
        }
        return null
    }

    private fun doPlace() {
        val hit = raycast() ?: return
        val tx = hit.x + hit.nx
        val ty = hit.y + hit.ny
        val tz = hit.z + hit.nz
        if (!world.inBounds(tx, ty, tz)) return
        synchronized(world) {
            if (world.get(tx, ty, tz) == BlockType.AIR && selectedBlock != BlockType.AIR) {
                world.set(tx, ty, tz, selectedBlock)
            } else {
                return
            }
        }
        rebuildNeeded = true
        mainHandler.post { onWorldChanged() }
    }

    private fun doBreak() {
        val hit = raycast() ?: return
        if (hit.y <= 0) return // protect the floor layer
        synchronized(world) {
            world.set(hit.x, hit.y, hit.z, BlockType.AIR)
        }
        rebuildNeeded = true
        mainHandler.post { onWorldChanged() }
    }

    // ------------------------------------------------------------ shaders

    private fun createProgram(): Int {
        val vs = """
            attribute vec4 aPos;
            attribute vec4 aColor;
            uniform mat4 uMVP;
            varying vec4 vColor;
            void main() {
                gl_Position = uMVP * aPos;
                vColor = aColor;
            }
        """.trimIndent()
        val fs = """
            precision mediump float;
            varying vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
        """.trimIndent()
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        if (vShader == 0 || fShader == 0) return 0
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vShader)
        GLES20.glAttachShader(prog, fShader)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        return if (status[0] == GLES20.GL_TRUE) prog else 0
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        return if (status[0] == GLES20.GL_TRUE) shader else 0
    }
}
