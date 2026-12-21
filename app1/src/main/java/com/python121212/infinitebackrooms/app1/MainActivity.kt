package com.python121212.infinitebackrooms.app1

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * app1 - dedicated map-making app for app2 (prototype, all-in-one).
 *
 * One screen combines everything discussed so far so the feel can be
 * judged from a running build:
 *  - themes: Level 0 yellow rooms / Level 1 dark parking / Level 2 pipes
 *  - tools: wall, pillar, floor(erase), spawn, exit, key, almond water,
 *    light, and entity spawns (Smiler / Bacteria / Hound)
 *  - save / load (internal file), import (paste JSON), export (share text)
 *  - template (editable starter layout) and clear (blank bordered map)
 *  - preview: play the edited map top-down; sanity drain, almond water,
 *    keys, locked exit, chasing entities
 */
class MainActivity : Activity() {

    private var data: MapData = MapData.template(MapTheme.YELLOW)
    private var tool: CellType = CellType.WALL

    private lateinit var editorCanvas: EditorCanvasView
    private lateinit var statusText: TextView
    private lateinit var themeSpinner: Spinner
    private lateinit var editorRoot: LinearLayout
    private val toolButtons = mutableListOf<Pair<Button, CellType>>()

    private val saveFile: File by lazy { File(filesDir, "map1.json") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Opened from the 3D builder: show the built world as a flat map.
        val worldJson = intent?.getStringExtra("world_json")
        if (!worldJson.isNullOrBlank()) {
            try {
                data = World3D.fromJson(worldJson).to2D()
            } catch (e: Exception) {
                // Keep the default template map.
            }
        }
        editorRoot = buildEditorUi()
        setContentView(editorRoot)
        updateStatus()
        markSelectedTool()
    }

    // ------------------------------------------------------------------ UI

    private fun buildEditorUi(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.parseColor("#F5F0DC"))
        }

        val title = TextView(this).apply {
            text = "app1 - Backrooms Map Editor"
            textSize = 20f
            setTextColor(Color.BLACK)
        }
        root.addView(title)

        themeSpinner = Spinner(this)
        val labels = MapTheme.values().map { it.label }
        themeSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            labels
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        themeSpinner.setSelection(data.theme.ordinal)
        root.addView(themeSpinner)

        // Tool palette (horizontal scroll row)
        val palette = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val paletteRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tools = listOf(
            "Wall" to CellType.WALL,
            "Pillar" to CellType.PILLAR,
            "Floor/Erase" to CellType.FLOOR,
            "Spawn" to CellType.SPAWN,
            "Exit" to CellType.EXIT,
            "Key" to CellType.KEY,
            "Almond" to CellType.ALMOND,
            "Light" to CellType.LIGHT,
            "Smiler" to CellType.SMILER,
            "Bacteria" to CellType.BACTERIA,
            "Hound" to CellType.HOUND
        )
        for ((label, type) in tools) {
            val b = Button(this).apply {
                text = label
                textSize = 11f
                setPadding(8, 8, 8, 8)
                setOnClickListener {
                    tool = type
                    markSelectedTool()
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
            toolButtons.add(Pair(b, type))
        }
        palette.addView(paletteRow)
        root.addView(palette)

        // Editor canvas: the rest of the space
        editorCanvas = EditorCanvasView(this, data, tool) {
            updateStatus()
        }
        val canvasLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
        canvasLp.setMargins(0, 12, 0, 12)
        editorCanvas.layoutParams = canvasLp
        root.addView(editorCanvas)

        statusText = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.BLACK)
        }
        root.addView(statusText)

        // Action rows
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(actionButton("Save") { saveMap() }, weightLp())
        row1.addView(actionButton("Load") { loadMap() }, weightLp())
        row1.addView(actionButton("Import") { importMap() }, weightLp())
        row1.addView(actionButton("Export") { exportMap() }, weightLp())
        root.addView(row1)

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(actionButton("Template") { loadTemplate() }, weightLp())
        row2.addView(actionButton("Clear") { clearMap() }, weightLp())
        row2.addView(actionButton("Preview Play") { showPreview() }, weightLp())
        root.addView(row2)

        // Theme selection applies colours/drain to the same edited map.
        themeSpinner.onItemSelectedListener = object :
            android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: android.widget.AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                val t = MapTheme.values()[position]
                data.theme = t
                if (::editorCanvas.isInitialized) {
                    editorCanvas.data = data
                    editorCanvas.invalidate()
                }
                updateStatus()
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }

        return root
    }

    private fun weightLp(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(4, 6, 4, 6)
        return lp
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            setOnClickListener { onClick() }
        }
    }

    private fun markSelectedTool() {
        for ((button, type) in toolButtons) {
            button.setBackgroundColor(
                if (type == tool) Color.parseColor("#FFD54F") else Color.parseColor("#EEEEEE")
            )
        }
        if (::editorCanvas.isInitialized) editorCanvas.tool = tool
    }

    private fun updateStatus() {
        if (!::statusText.isInitialized) return
        val entities = data.count(CellType.SMILER) + data.count(CellType.BACTERIA) +
            data.count(CellType.HOUND)
        statusText.text =
            "${data.theme.label} | Tool: ${tool.name}\n" +
                "Keys: ${data.count(CellType.KEY)}  Exits: ${data.count(CellType.EXIT)}  " +
                "Almond: ${data.count(CellType.ALMOND)}  Entities: $entities  " +
                "Grid ${data.cols}x${data.rows}\n" +
                "Drag on the grid to paint. Sanity drain ${data.theme.drainPerSec}/s"
    }

    // ------------------------------------------------------------- actions

    private fun saveMap() {
        try {
            saveFile.writeText(data.toJson())
            Toast.makeText(this, "Saved (internal slot)", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
        updateStatus()
    }

    private fun loadMap() {
        try {
            if (!saveFile.exists()) {
                Toast.makeText(this, "No saved map yet", Toast.LENGTH_SHORT).show()
                return
            }
            applyLoaded(MapData.fromJson(saveFile.readText()))
            Toast.makeText(this, "Loaded", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Load failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun importMap() {
        val input = EditText(this).apply {
            hint = "Paste exported app1 JSON here"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            gravity = Gravity.TOP
            minLines = 6
        }
        AlertDialog.Builder(this)
            .setTitle("Import map JSON")
            .setView(input)
            .setPositiveButton("Import") { _, _ ->
                try {
                    applyLoaded(MapData.fromJson(input.text.toString()))
                    Toast.makeText(this, "Imported", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun exportMap() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "app1 backrooms map")
            putExtra(Intent.EXTRA_TEXT, this@MainActivity.data.toJson())
        }
        startActivity(Intent.createChooser(intent, "Export map JSON"))
    }

    private fun loadTemplate() {
        applyLoaded(MapData.template(data.theme))
        Toast.makeText(this, "Template loaded (fully editable)", Toast.LENGTH_SHORT).show()
    }

    private fun clearMap() {
        applyLoaded(MapData.blank(data.theme, data.cols, data.rows))
        Toast.makeText(this, "Cleared to a blank bordered map", Toast.LENGTH_SHORT).show()
    }

    private fun applyLoaded(loaded: MapData) {
        data = loaded
        tool = data.let { tool }
        markSelectedTool()
        if (::themeSpinner.isInitialized) {
            themeSpinner.setSelection(data.theme.ordinal)
        }
        editorCanvas.data = data
        editorCanvas.tool = tool
        editorCanvas.invalidate()
        updateStatus()
    }

    // ------------------------------------------------------------- preview

    private fun showPreview() {
        // Make sure the preview always has a start and a goal.
        if (data.count(CellType.SPAWN) == 0) {
            val f = data.firstOf(CellType.FLOOR)
            if (f != null) data.set(f.first, f.second, CellType.SPAWN)
        }
        if (data.count(CellType.EXIT) == 0) {
            val f = data.firstOf(CellType.FLOOR)
            if (f != null) data.set(f.first, f.second, CellType.EXIT)
        }
        editorCanvas.data = data
        editorCanvas.invalidate()
        updateStatus()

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

        val preview = PreviewView(this, data,
            onHud = { hud.text = it },
            onFinish = { msg ->
                hud.text = "$msg\n(Preview prototype - details to be decided from this)"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        )
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        lp.setMargins(0, 12, 0, 12)
        preview.layoutParams = lp
        root.addView(preview)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val back = Button(this).apply {
            text = "Back to Editor"
            setOnClickListener { setContentView(editorRoot) }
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
