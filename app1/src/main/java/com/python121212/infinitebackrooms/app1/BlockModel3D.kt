package com.python121212.infinitebackrooms.app1

import org.json.JSONArray
import org.json.JSONObject

/** Blocks that can be placed in the 3D (Minecraft-like) builder. */
enum class BlockType(val label: String) {
    AIR("Air"),
    FLOOR("Floor"),
    WALL("Wall"),
    PILLAR("Pillar"),
    LIGHT("Light"),
    EXIT("Exit"),
    KEY("Key"),
    ALMOND("Almond"),
    SPAWN("Spawn"),
    SMILER("Smiler"),
    BACTERIA("Bacteria"),
    HOUND("Hound")
}

/**
 * A 3D block world for app1: width (x) * height (y) * depth (z).
 * This is what the user builds block-by-block in the 3D builder.
 * It can be converted back to the 2D top-down map used by the preview.
 */
class World3D(
    var theme: MapTheme,
    val width: Int = 20,
    val height: Int = 6,
    val depth: Int = 14
) {
    val cells: MutableList<BlockType> = MutableList(width * height * depth) { BlockType.AIR }

    fun index(x: Int, y: Int, z: Int): Int = (y * depth + z) * width + x

    fun inBounds(x: Int, y: Int, z: Int): Boolean =
        x in 0 until width && y in 0 until height && z in 0 until depth

    fun get(x: Int, y: Int, z: Int): BlockType =
        if (inBounds(x, y, z)) cells[index(x, y, z)] else BlockType.AIR

    fun set(x: Int, y: Int, z: Int, type: BlockType) {
        if (inBounds(x, y, z)) cells[index(x, y, z)] = type
    }

    fun count(type: BlockType): Int = cells.count { it == type }

    fun to2D(): MapData {
        val data = MapData(theme, width, depth)
        for (z in 0 until depth) {
            for (x in 0 until width) {
                var cell = CellType.FLOOR
                // Topmost solid above the floor wins for collision.
                for (y in 1 until height) {
                    when (get(x, y, z)) {
                        BlockType.WALL -> cell = CellType.WALL
                        BlockType.PILLAR -> cell = CellType.PILLAR
                        else -> Unit
                    }
                }
                if (cell == CellType.FLOOR) {
                    // Otherwise use the highest marker block present.
                    for (y in height - 1 downTo 1) {
                        val t = get(x, y, z)
                        val marker = when (t) {
                            BlockType.EXIT -> CellType.EXIT
                            BlockType.KEY -> CellType.KEY
                            BlockType.ALMOND -> CellType.ALMOND
                            BlockType.SPAWN -> CellType.SPAWN
                            BlockType.SMILER -> CellType.SMILER
                            BlockType.BACTERIA -> CellType.BACTERIA
                            BlockType.HOUND -> CellType.HOUND
                            BlockType.LIGHT -> CellType.LIGHT
                            else -> null
                        }
                        if (marker != null) {
                            cell = marker
                            break
                        }
                    }
                }
                data.set(x, z, cell)
            }
        }
        return data
    }

    fun toJson(): String {
        val arr = JSONArray()
        cells.forEach { arr.put(it.name) }
        val obj = JSONObject()
        obj.put("app", "app1")
        obj.put("version", 2)
        obj.put("theme", theme.name)
        obj.put("width", width)
        obj.put("height", height)
        obj.put("depth", depth)
        obj.put("cells", arr)
        return obj.toString()
    }

    companion object {
        fun fromJson(text: String): World3D {
            val obj = JSONObject(text)
            val version = obj.optInt("version", 1)
            if (version >= 2) {
                val theme = try {
                    MapTheme.valueOf(obj.getString("theme"))
                } catch (e: Exception) {
                    MapTheme.YELLOW
                }
                val w = obj.optInt("width", 20)
                val h = obj.optInt("height", 6)
                val d = obj.optInt("depth", 14)
                val world = World3D(theme, w, h, d)
                val arr = obj.getJSONArray("cells")
                for (i in 0 until minOf(arr.length(), world.cells.size)) {
                    world.cells[i] = try {
                        BlockType.valueOf(arr.getString(i))
                    } catch (e: Exception) {
                        BlockType.AIR
                    }
                }
                return world
            }
            // Version 1 was the flat 2D editor format: migrate it.
            return from2D(MapData.fromJson(text))
        }

        /** Convert a flat 2D map into a buildable 3D world (walls 3 blocks high). */
        fun from2D(map: MapData): World3D {
            val world = World3D(map.theme, map.cols, 6, map.rows)
            for (z in 0 until map.rows) {
                for (x in 0 until map.cols) {
                    world.set(x, 0, z, BlockType.FLOOR)
                    when (map.get(x, z)) {
                        CellType.WALL -> {
                            world.set(x, 1, z, BlockType.WALL)
                            world.set(x, 2, z, BlockType.WALL)
                            world.set(x, 3, z, BlockType.WALL)
                        }
                        CellType.PILLAR -> {
                            world.set(x, 1, z, BlockType.PILLAR)
                            world.set(x, 2, z, BlockType.PILLAR)
                            world.set(x, 3, z, BlockType.PILLAR)
                        }
                        CellType.EXIT -> {
                            world.set(x, 1, z, BlockType.EXIT)
                            world.set(x, 2, z, BlockType.EXIT)
                        }
                        CellType.KEY -> world.set(x, 1, z, BlockType.KEY)
                        CellType.ALMOND -> world.set(x, 1, z, BlockType.ALMOND)
                        CellType.SPAWN -> world.set(x, 1, z, BlockType.SPAWN)
                        CellType.SMILER -> world.set(x, 1, z, BlockType.SMILER)
                        CellType.BACTERIA -> world.set(x, 1, z, BlockType.BACTERIA)
                        CellType.HOUND -> world.set(x, 1, z, BlockType.HOUND)
                        CellType.LIGHT -> world.set(x, 3, z, BlockType.LIGHT)
                        CellType.FLOOR -> Unit
                    }
                }
            }
            return world
        }

        fun blank(theme: MapTheme): World3D {
            val world = World3D(theme)
            for (z in 0 until world.depth) {
                for (x in 0 until world.width) {
                    world.set(x, 0, z, BlockType.FLOOR)
                }
            }
            world.set(1, 1, 1, BlockType.SPAWN)
            world.set(world.width - 2, 1, world.depth / 2, BlockType.EXIT)
            world.set(world.width - 2, 2, world.depth / 2, BlockType.EXIT)
            world.set(world.width - 2, 1, 1, BlockType.ALMOND)
            return world
        }

        fun template(theme: MapTheme): World3D = from2D(MapData.template(theme))
    }
}
