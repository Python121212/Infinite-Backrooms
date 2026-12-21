package com.python121212.infinitebackrooms.app1

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * app1 in 3D: a Minecraft-like block builder.
 *
 * Drag on the 3D view to look around. Hold the movement buttons to fly,
 * press Place to put the selected block where you are looking, and
 * Break to remove the targeted block (dig). The built world can be
 * saved / loaded / exported, and played as a top-down preview.
 */
class Build3DActivity : Activity() {

    private var world: World3D = World3D.template(MapTheme.YELLOW)
    private var mode = "build" // "build" or "preview"

    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: VoxelRenderer
    private lateinit var buildRoot: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var themeSpinner: Spinner
    private val paletteButtons = mutableListOf<Pair<Button, BlockType>>()

    private var lookLastX = 0f
    private var lookLastY = 0f

    private val saveFile: File by lazy { File(filesDir, "map1-3d.json") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Load the previously built 3D world if there is one.
        try {
            if (saveFile.exists()) {
                world = World3D.fromJson(saveFile.readText())
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Saved world could not be loaded", Toast.LENGTH_SHORT).show()
        }
        buildRoot = buildUi()
        setContentView(buildRoot)
        mode = "build"
        markSelectedBlock()
        updateStatus()
    }

    override fun onPause() {
        super.onPause()
        if (::glView.isInitialized) glView.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::glView.isInitialized && mode == "build") glView.onResume()
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            setBackgroundColor(Color.parseColor("#20242A"))
        }

        val title = TextView(this).apply {
            text = "app1 - 3D Builder (blocks)"
            textSize = 18f
            setTextColor(Color.WHITE)
        }
        root.addView(title)

        themeSpinner = Spinner(this)
        themeSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            MapTheme.values().map { it.label }
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        themeSpinner.setSelection(world.theme.ordinal)
        root.addView(themeSpinner)

        // 3D view (drag to look)
        renderer = VoxelRenderer(world) { updateStatus() }
        renderer.resetView()
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lookLastX = event.x
                        lookLastY = event.y
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - lookLastX
                        val dy = event.y - lookLastY
                        lookLastX = event.x
                        lookLastY = event.y
                        renderer.yaw -= dx * 0.005f
                        renderer.pitch = (renderer.pitch - dy * 0.005f)
                            .coerceIn(-1.45f, 1.45f)
                        true
                    }
                    else -> false
                }
            }
        }
        val glLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        glLp.setMargins(0, 10, 0, 10)
        glView.layoutParams = glLp
        root.addView(glView)

        // Block palette
        val palette = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val paletteRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val paletteTypes = listOf(
            BlockType.WALL, BlockType.PILLAR, BlockType.FLOOR, BlockType.LIGHT,
            BlockType.EXIT, BlockType.KEY, BlockType.ALMOND, BlockType.SPAWN,
            BlockType.SMILER, BlockType.BACTERIA, BlockType.HOUND
        )
        for (type in paletteTypes) {
            val b = Button(this).apply {
                text = type.label
                textSize = 11f
                setPadding(8, 8, 8, 8)
                setOnClickListener {
                    renderer.selectedBlock = type
                    markSelectedBlock()
                    updateStatus()
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(4, 4, 4, 4)
            b.layoutParams = lp
            paletteRow.addView(b)
            paletteButtons.add(Pair(b, type))
        }
        palette.addView(paletteRow)
        root.addView(palette)

        statusText = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
        }
        root.addView(statusText)

        // Hold-to-move buttons (row 1: move, row 2: vertical)
        val moveRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        moveRow1.addView(holdButton("◀ Left", { renderer.leftHeld = true }, { renderer.leftHeld = false }), weightLp())
        moveRow1.addView(holdButton("Forward", { renderer.fwdHeld = true }, { renderer.fwdHeld = false }), weightLp())
        moveRow1.addView(holdButton("Right ▶", { renderer.rightHeld = true }, { renderer.rightHeld = false }), weightLp())
        root.addView(moveRow1)

        val moveRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        moveRow2.addView(holdButton("Back", { renderer.backHeld = true }, { renderer.backHeld = false }), weightLp())
        moveRow2.addView(holdButton("Up", { renderer.upHeld = true }, { renderer.upHeld = false }), weightLp())
        moveRow2.addView(holdButton("Down", { renderer.downHeld = true }, { renderer.downHeld = false }), weightLp())
        root.addView(moveRow2)

        // Build actions
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionRow.addView(actionButton("⛏ Place") { renderer.queuePlace() }, weightLp())
        actionRow.addView(actionButton("Break") { renderer.queueBreak() }, weightLp())
        actionRow.addView(actionButton("Reset View") { renderer.resetView() }, weightLp())
        root.addView(actionRow)

        // File / mode actions
        val fileRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fileRow.addView(actionButton("Save") { saveWorld() }, weightLp())
        fileRow.addView(actionButton("Load") { loadWorld() }, weightLp())
        fileRow.addView(actionButton("Template") {
            applyWorld(World3D.template(world.theme))
            Toast.makeText(this, "Template world loaded (fully editable)", Toast.LENGTH_SHORT).show()
        }, weightLp())
        fileRow.addView(actionButton("Clear") {
            applyWorld(World3D.blank(world.theme))
            Toast.makeText(this, "Cleared to a blank world", Toast.LENGTH_SHORT).show()
        }, weightLp())
        root.addView(fileRow)

        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        modeRow.addView(actionButton("Preview Play") { showPreview() }, weightLp())
        modeRow.addView(actionButton("2D Edit") { open2dEditor() }, weightLp())
        modeRow.addView(actionButton("Export") { exportWorld() }, weightLp())
        modeRow.addView(actionButton("Import") { importWorld() }, weightLp())
        root.addView(modeRow)

        themeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                world.theme = MapTheme.values()[position]
                if (::renderer.isInitialized) renderer.requestRebuild()
                updateStatus()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        return root
    }

    private fun holdButton(label: String, onDown: () -> Unit, onUp: () -> Unit): Button {
        val b = Button(this).apply {
            text = label
            textSize = 12f
        }
        b.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onDown()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    onUp()
                    true
                }
                else -> false
            }
        }
        return b
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setPadding(6, 8, 6, 8)
            setOnClickListener { onClick() }
        }
    }

    private fun weightLp(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(4, 5, 4, 5)
        return lp
    }

    private fun markSelectedBlock() {
        if (!::renderer.isInitialized) return
        for ((button, type) in paletteButtons) {
            button.setBackgroundColor(
                if (type == renderer.selectedBlock) Color.parseColor("#FFD54F")
                else Color.parseColor("#EEEEEE")
            )
        }
    }

    private fun updateStatus() {
        if (!::statusText.isInitialized) return
        val entities: Int = synchronized(world) {
            world.count(BlockType.SMILER) + world.count(BlockType.BACTERIA) +
                world.count(BlockType.HOUND)
        }
        val selected = if (::renderer.isInitialized) renderer.selectedBlock.label else "-"
        statusText.text =
            "${world.theme.label} | Block: $selected | " +
                "Keys ${countOf(BlockType.KEY)} Exits ${countOf(BlockType.EXIT)} " +
                "Almond ${countOf(BlockType.ALMOND)} Entities $entities\n" +
                "Drag to look. Aim at a block, then Place / Break."
    }

    private fun countOf(type: BlockType): Int = synchronized(world) { world.count(type) }

    // ------------------------------------------------------------ world IO

    private fun applyWorld(newWorld: World3D) {
        world = newWorld
        if (::themeSpinner.isInitialized) {
            themeSpinner.setSelection(world.theme.ordinal)
        }
        if (::renderer.isInitialized) {
            renderer.world = world
            renderer.resetView()
            renderer.requestRebuild()
        }
        updateStatus()
    }

    private fun saveWorld() {
        try {
            val json: String = synchronized(world) { world.toJson() }
            saveFile.writeText(json)
            Toast.makeText(this, "Saved 3D world", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadWorld() {
        try {
            if (!saveFile.exists()) {
                Toast.makeText(this, "No saved 3D world yet", Toast.LENGTH_SHORT).show()
                return
            }
            applyWorld(World3D.fromJson(saveFile.readText()))
            Toast.makeText(this, "Loaded 3D world", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun exportWorld() {
        val json: String = synchronized(world) { world.toJson() }
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_SUBJECT, "app1 3D backrooms world")
        intent.putExtra(Intent.EXTRA_TEXT, json)
        startActivity(Intent.createChooser(intent, "Export 3D world JSON"))
    }

    private fun importWorld() {
        val input = EditText(this).apply {
            hint = "Paste exported app1 3D world JSON here"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            gravity = Gravity.TOP
            minLines = 6
        }
        AlertDialog.Builder(this)
            .setTitle("Import 3D world JSON")
            .setView(input)
            .setPositiveButton("Import") { _, _ ->
                try {
                    applyWorld(World3D.fromJson(input.text.toString()))
                    Toast.makeText(this, "Imported", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------ modes

    private fun open2dEditor() {
        val json: String = synchronized(world) { world.toJson() }
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("world_json", json)
        startActivity(intent)
    }

    private fun showPreview() {
        val map2d = synchronized(world) { world.to2D() }
        if (map2d.count(CellType.SPAWN) == 0) {
            val f = map2d.firstOf(CellType.FLOOR)
            if (f != null) map2d.set(f.first, f.second, CellType.SPAWN)
        }
        if (map2d.count(CellType.EXIT) == 0) {
            val f = map2d.firstOf(CellType.FLOOR)
            if (f != null) map2d.set(f.first, f.second, CellType.EXIT)
        }

        if (::glView.isInitialized) glView.onPause()
        mode = "preview"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.BLACK)
        }
        val hud = TextView(this).apply {
            text = "Preview"
            textSize = 15f
            setTextColor(Color.WHITE)
        }
        root.addView(hud)

        val preview = PreviewView(this, map2d,
            onHud = { hud.text = it },
            onFinish = { msg -> hud.text = msg }
        )
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        lp.setMargins(0, 12, 0, 12)
        preview.layoutParams = lp
        root.addView(preview)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val back = Button(this).apply {
            text = "Back to 3D Builder"
            setOnClickListener {
                mode = "build"
                setContentView(buildRoot)
                if (::glView.isInitialized) glView.onResume()
            }
        }
        val restart = Button(this).apply {
            text = "Restart"
            setOnClickListener { showPreview() }
        }
        row.addView(back, weightLp())
        row.addView(restart, weightLp())
        root.addView(row)

        setContentView(root)
    }
}
