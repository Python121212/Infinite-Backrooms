package com.python121212.infinitebackrooms.app1

import org.json.JSONArray
import org.json.JSONObject

/** Tiles that can be placed in the app1 map editor. */
enum class CellType {
    FLOOR,
    WALL,
    PILLAR,
    EXIT,
    KEY,
    ALMOND,
    SPAWN,
    SMILER,
    BACTERIA,
    HOUND,
    LIGHT
}

/**
 * Backrooms themes (Escape-the-Backrooms-like progression).
 * Only colours / sanity drain differ here; the layout is made by the user in app1.
 */
enum class MapTheme(
    val label: String,
    val floorColor: Int,
    val wallColor: Int,
    val pillarColor: Int,
    val drainPerSec: Float
) {
    YELLOW(
        "Level 0 - Yellow Rooms",
        0xFFC0B078.toInt(),
        0xFFD9C76A.toInt(),
        0xFFBFA94F.toInt(),
        1.2f
    ),
    PARKING(
        "Level 1 - Dark Parking",
        0xFF3C3F44.toInt(),
        0xFF74787E.toInt(),
        0xFF585C63.toInt(),
        2.0f
    ),
    PIPES(
        "Level 2 - Pipe Corridors",
        0xFF6A5138.toInt(),
        0xFF8A7358.toInt(),
        0xFF755737.toInt(),
        2.8f
    )
}

/** A hand-made map: a grid of cells plus its theme. Saved as JSON by app1. */
class MapData(var theme: MapTheme, val cols: Int, val rows: Int) {
    val cells: MutableList<CellType> = MutableList(cols * rows) { CellType.FLOOR }

    fun index(x: Int, y: Int): Int = y * cols + x

    fun inBounds(x: Int, y: Int): Boolean = x in 0 until cols && y in 0 until rows

    fun get(x: Int, y: Int): CellType =
        if (inBounds(x, y)) cells[index(x, y)] else CellType.WALL

    fun set(x: Int, y: Int, type: CellType) {
        if (inBounds(x, y)) cells[index(x, y)] = type
    }

    fun count(type: CellType): Int = cells.count { it == type }

    fun firstOf(type: CellType): Pair<Int, Int>? {
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                if (get(x, y) == type) return Pair(x, y)
            }
        }
        return null
    }

    fun toJson(): String {
        val arr = JSONArray()
        cells.forEach { arr.put(it.name) }
        val obj = JSONObject()
        obj.put("app", "app1")
        obj.put("version", 1)
        obj.put("theme", theme.name)
        obj.put("cols", cols)
        obj.put("rows", rows)
        obj.put("cells", arr)
        return obj.toString()
    }

    companion object {
        fun fromJson(text: String): MapData {
            val obj = JSONObject(text)
            val theme = try {
                MapTheme.valueOf(obj.getString("theme"))
            } catch (e: Exception) {
                MapTheme.YELLOW
            }
            val cols = obj.optInt("cols", 20)
            val rows = obj.optInt("rows", 14)
            val data = MapData(theme, cols, rows)
            val arr = obj.getJSONArray("cells")
            for (i in 0 until minOf(arr.length(), data.cells.size)) {
                data.cells[i] = try {
                    CellType.valueOf(arr.getString(i))
                } catch (e: Exception) {
                    CellType.FLOOR
                }
            }
            return data
        }

        /** Blank bordered map the user can edit freely. */
        fun blank(theme: MapTheme, cols: Int = 20, rows: Int = 14): MapData {
            val data = MapData(theme, cols, rows)
            for (x in 0 until cols) {
                data.set(x, 0, CellType.WALL)
                data.set(x, rows - 1, CellType.WALL)
            }
            for (y in 0 until rows) {
                data.set(0, y, CellType.WALL)
                data.set(cols - 1, y, CellType.WALL)
            }
            data.set(1, 1, CellType.SPAWN)
            data.set(cols - 2, rows / 2, CellType.EXIT)
            data.set(cols - 2, 1, CellType.ALMOND)
            return data
        }

        /**
         * An editable starter layout (not a generated game level):
         * every cell can be erased/redrawn in the editor.
         */
        fun template(theme: MapTheme): MapData {
            val data = blank(theme)
            // Inner walls with gaps (rooms / corridors)
            for (y in 1..9) if (y != 5) data.set(6, y, CellType.WALL)
            for (y in 4..12) if (y != 8) data.set(13, y, CellType.WALL)
            for (x in 6..13) if (x != 10) data.set(x, 5, CellType.WALL)
            // Pillars
            listOf(3 to 3, 3 to 10, 10 to 3, 16 to 4, 16 to 10, 9 to 11)
                .forEach { (x, y) -> data.set(x, y, CellType.PILLAR) }
            // Lights
            listOf(2 to 2, 10 to 7, 17 to 2, 17 to 12)
                .forEach { (x, y) -> data.set(x, y, CellType.LIGHT) }
            // Items / exit / entities
            data.set(18, 1, CellType.KEY)
            data.set(18, 12, CellType.KEY)
            data.set(10, 2, CellType.ALMOND)
            data.set(7, 12, CellType.ALMOND)
            data.set(19, 7, CellType.EXIT)
            data.set(16, 7, CellType.SMILER)
            data.set(8, 10, CellType.BACTERIA)
            data.set(12, 2, CellType.HOUND)
            return data
        }
    }
}
