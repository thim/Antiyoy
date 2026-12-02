package antiyoy.core

/** What the editor puts on a tapped hex. */
enum class EditorTool {
    LAND, WATER, SHALLOW, COLOR, ERASE,
    TREE, TOWN, TOWER, STRONG_TOWER, FARM, WALL, GRAVE, PORT,
    UNIT,
    TREASURE, LIGHTHOUSE, RUIN, FISHING,
}

/** Why an edited map can't be played yet. */
sealed class MapProblem {
    /** These colors have no kingdom (a group of 2+ hexes). */
    class MissingColors(val colors: List<Int>) : MapProblem()
}

/**
 * Map editor over a [Game] built with [GameConfig.customMap]: paints land, water and colors, places buildings, units and
 * archipelago specials, one hex per tap, with undo. [save] keeps the work; [toMatch] turns it into a match.
 */
class MapEditor(val game: Game) {
    var tool = EditorTool.LAND
    var color = 0
    var unitKind = UnitKind.SOLDIER
    var unitStrength = 1

    private class HexRecord(
        val hex: Hex, val active: Boolean, val shallow: Boolean, val bridge: Boolean, val fishing: Boolean,
        val fraction: Int, val obj: Int, val landmark: Int, val unitKind: UnitKind?, val unitStrength: Int,
    )

    /** One entry per edit: every hex it touched, as it was before. */
    private val history = ArrayList<List<HexRecord>>()
    val canUndo get() = history.isNotEmpty()

    init {
        require(game.config.customMap)
        game.detectProvincesKeepingCapitals()
    }

    private fun record(hex: Hex) = HexRecord(
        hex, hex.active, hex.shallow, hex.bridge, hex.fishing, hex.fraction, hex.objectInside, hex.landmark,
        hex.unit?.kind, hex.unit?.strength ?: 0,
    )

    private fun putBack(r: HexRecord) {
        val h = r.hex
        setActive(h, r.active)
        h.shallow = r.shallow
        h.bridge = r.bridge
        h.fishing = r.fishing
        h.fraction = r.fraction
        h.objectInside = r.obj
        h.landmark = r.landmark
        removeUnit(h)
        if (r.unitKind != null) game.putUnit(h, r.unitStrength, false, r.unitKind)
    }

    private fun setActive(hex: Hex, active: Boolean) {
        if (hex.active == active) return
        hex.active = active
        if (active) game.field.activeHexes.add(hex) else game.field.activeHexes.remove(hex)
    }

    private fun removeUnit(hex: Hex) {
        hex.unit?.let { game.units.remove(it) }
        hex.unit = null
    }

    private fun clear(hex: Hex) {
        removeUnit(hex)
        hex.objectInside = Obj.NONE
    }

    /** Hexes in the connected group of [hex]'s color. */
    private fun groupOf(hex: Hex): List<Hex> {
        val seen = hashSetOf(hex)
        val queue = ArrayDeque(listOf(hex))
        while (queue.isNotEmpty()) {
            val h = queue.removeFirst()
            for (d in 0 until 6) {
                val n = h.adjacent(d)
                if (n.active && n.fraction == hex.fraction && seen.add(n)) queue.add(n)
            }
        }
        return seen.toList()
    }

    /** Applies the current tool to [hex]; false when nothing changed (outside the map, wrong place for it). */
    fun apply(hex: Hex?): Boolean {
        if (hex == null || hex.isNullHex || !game.isEditable(hex)) return false
        val touched = LinkedHashMap<Hex, HexRecord>()
        fun touch(h: Hex) { if (h !in touched) touched[h] = record(h) }
        touch(hex)
        val owned = hex.active && !hex.isNeutral
        val changed = when (tool) {
            EditorTool.LAND -> {
                if (hex.active && hex.isNeutral && !hex.bridge) false else {
                    if (!hex.active) clear(hex)
                    setActive(hex, true)
                    hex.shallow = false
                    hex.bridge = false
                    if (!hex.isNeutral) removeUnit(hex)
                    if (hex.containsBuilding()) hex.objectInside = Obj.NONE
                    hex.fraction = Rules.NEUTRAL_FRACTION
                    true
                }
            }
            EditorTool.WATER, EditorTool.SHALLOW -> {
                val shallow = tool == EditorTool.SHALLOW
                if (!hex.active && hex.shallow == shallow) false else {
                    clear(hex)
                    setActive(hex, false)
                    hex.bridge = false
                    hex.shallow = shallow
                    hex.fishing = false
                    hex.landmark = Landmark.NONE
                    hex.fraction = Rules.NEUTRAL_FRACTION
                    true
                }
            }
            EditorTool.COLOR -> {
                if (hex.active && hex.fraction == color) false else {
                    if (!hex.active) {
                        clear(hex)
                        setActive(hex, true)
                        hex.shallow = false
                    }
                    hex.fraction = color
                    true
                }
            }
            EditorTool.ERASE -> {
                if (!hex.active || (hex.unit == null && hex.objectInside == Obj.NONE && hex.landmark == Landmark.NONE && !hex.fishing)) false else {
                    clear(hex)
                    hex.landmark = Landmark.NONE
                    hex.fishing = false
                    true
                }
            }
            EditorTool.TREE -> place(hex, if (hex.isNearWater()) Obj.PALM else Obj.PINE, needsOwner = false)
            EditorTool.GRAVE -> place(hex, Obj.GRAVE, needsOwner = false)
            EditorTool.TOWER -> place(hex, Obj.TOWER, needsOwner = true)
            EditorTool.STRONG_TOWER -> place(hex, Obj.STRONG_TOWER, needsOwner = true)
            EditorTool.FARM -> place(hex, Obj.FARM, needsOwner = true)
            EditorTool.WALL -> place(hex, Obj.WALL, needsOwner = true)
            EditorTool.PORT -> hex.isCoastal() && place(hex, Obj.PORT, needsOwner = true)
            EditorTool.TOWN -> {
                if (!owned || hex.objectInside == Obj.TOWN) false else {
                    // one castle per kingdom: the old one goes
                    for (h in groupOf(hex)) if (h !== hex && h.objectInside == Obj.TOWN) {
                        touch(h)
                        h.objectInside = Obj.NONE
                    }
                    clear(hex)
                    hex.objectInside = Obj.TOWN
                    true
                }
            }
            EditorTool.UNIT -> {
                val kind = unitKind
                val strength = if (kind == UnitKind.SOLDIER) unitStrength else game.unitStrength(kind, unitStrength)
                when {
                    !owned -> false
                    kind == UnitKind.BOAT && !hex.isCoastal() -> false
                    hex.unit?.kind == kind && hex.unit?.strength == strength -> false
                    else -> {
                        clear(hex)
                        game.putUnit(hex, strength, false, kind)
                        true
                    }
                }
            }
            EditorTool.TREASURE -> landmark(hex, Landmark.TREASURE)
            EditorTool.LIGHTHOUSE -> landmark(hex, Landmark.LIGHTHOUSE)
            EditorTool.RUIN -> landmark(hex, Landmark.RUIN)
            EditorTool.FISHING -> {
                if (!hex.active) false else {
                    hex.fishing = !hex.fishing
                    true
                }
            }
        }
        if (!changed) return false
        history.add(touched.values.toList())
        if (history.size > MAX_UNDO) history.removeAt(0)
        game.detectProvincesKeepingCapitals()
        return true
    }

    private fun place(hex: Hex, obj: Int, needsOwner: Boolean): Boolean {
        if (!hex.active || hex.objectInside == obj) return false
        if (needsOwner && hex.isNeutral) return false
        clear(hex)
        hex.objectInside = obj
        return true
    }

    private fun landmark(hex: Hex, kind: Int): Boolean {
        if (!hex.active || hex.landmark == kind) return false
        hex.landmark = kind
        return true
    }

    fun undo(): Boolean {
        val last = history.removeLastOrNull() ?: return false
        for (r in last.asReversed()) putBack(r)
        game.detectProvincesKeepingCapitals()
        return true
    }

    /** Wipes everything: open sea. */
    fun clearAll() {
        history.clear()
        game.clearMap()
        game.detectProvincesKeepingCapitals()
    }

    /** What stops this map from being played; empty when it is ready. */
    fun problems(): List<MapProblem> {
        val missing = (0 until game.fractionsQuantity).filter { f -> game.provinces.none { it.fraction == f } }
        return if (missing.isEmpty()) emptyList() else listOf(MapProblem.MissingColors(missing))
    }

    fun save(): String = game.save()

    /**
     * A new match on this map with the players and rules of [config] (its size and colors are the map's). Null while
     * [problems] has something.
     */
    fun toMatch(config: GameConfig): Game? {
        if (problems().isNotEmpty()) return null
        val c = config.copy(
            fractionsQuantity = game.fractionsQuantity,
            playersNumber = config.playersNumber.coerceAtMost(game.fractionsQuantity),
            levelSize = game.config.levelSize,
            archipelago = game.config.archipelago,
            newPieces = game.config.newPieces,
            customMap = true,
        )
        val match = SaveGame.copy(game, c) ?: return null
        match.prepareCustomStart()
        return match
    }

    companion object {
        const val MAX_UNDO = 200

        /** Editor config from the menu's choices: the map is drawn, so no seed matters except for capitals. */
        fun configFor(base: GameConfig) = base.copy(playersNumber = 0, fogOfWar = false, customMap = true)

        /** Starts from a random map of [base]'s kind, ready to change. */
        fun generated(base: GameConfig): MapEditor {
            val g = Game.create(base.copy(customMap = false, playersNumber = 0, fogOfWar = false))
            // re-read as a custom map: same hexes, but now owned by the editor
            val custom = SaveGame.copy(g, configFor(base)) ?: error("could not convert the generated map")
            return MapEditor(custom)
        }

        /** An empty sea of [base]'s size. */
        fun blank(base: GameConfig): MapEditor = MapEditor(Game(configFor(base)).also { it.clearMap() })

        /** The map from [MapEditor.save], or null when the text is not one. */
        fun load(text: String): MapEditor? = SaveGame.decode(text)?.takeIf { it.config.customMap }?.let { MapEditor(it) }
    }
}
