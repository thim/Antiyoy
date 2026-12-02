package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapEditorTest {
    private val base = GameConfig(fractionsQuantity = 2, levelSize = LevelSize.SMALL, seed = 5)

    /** A blank-map editor and the center of its drawable area. */
    private fun blank(cfg: GameConfig = base): Pair<MapEditor, Hex> {
        val e = MapEditor.blank(cfg)
        val all = e.game.field.cells.flatMap { it.asIterable() }.filter { e.game.isEditable(it) }
        val cx = all.map { it.x }.average()
        val cy = all.map { it.y }.average()
        val center = all.minBy { (it.x - cx) * (it.x - cx) + (it.y - cy) * (it.y - cy) }
        return e to center
    }

    private fun Hex.ring(): List<Hex> = (0 until 6).map { adjacent(it) }

    private fun paint(e: MapEditor, tool: EditorTool, vararg hexes: Hex, color: Int = 0) {
        e.tool = tool
        e.color = color
        for (h in hexes) e.apply(h)
    }

    /** Two kingdoms of 3 hexes, a few hexes apart, on land. */
    private fun twoKingdoms(e: MapEditor, c: Hex): Pair<List<Hex>, List<Hex>> {
        val left = listOf(c, c.adjacent(0), c.adjacent(1))
        var far = c
        repeat(5) { far = far.adjacent(3) }
        val right = listOf(far, far.adjacent(0), far.adjacent(1))
        // a land path between them so the match is playable on foot
        var h = c
        val path = ArrayList<Hex>()
        repeat(5) { h = h.adjacent(3); path.add(h) }
        paint(e, EditorTool.LAND, *(left + right + path + left.flatMap { it.ring() }).toTypedArray())
        paint(e, EditorTool.COLOR, *left.toTypedArray(), color = 0)
        paint(e, EditorTool.COLOR, *right.toTypedArray(), color = 1)
        return left to right
    }

    @Test
    fun generatedMapKeepsItsShapeThroughSaves() {
        for (arch in listOf(false, true)) {
            val cfg = base.copy(archipelago = arch, levelSize = LevelSize.MEDIUM)
            val original = Game.create(cfg)
            val e = MapEditor.generated(cfg)
            assertTrue(e.game.config.customMap)
            assertEquals(original.field.activeHexes.map { it.index1 to it.index2 }.toSet(), e.game.field.activeHexes.map { it.index1 to it.index2 }.toSet())
            if (arch) assertTrue(e.game.field.cells.any { r -> r.any { it.shallow } })
            val text = e.save()
            val back = assertNotNull(MapEditor.load(text))
            assertEquals(text, back.save())
        }
    }

    @Test
    fun paintAndUndo() {
        val (e, c) = blank()
        assertTrue(e.game.field.activeHexes.isEmpty())
        paint(e, EditorTool.LAND, c, c.adjacent(0))
        assertEquals(2, e.game.field.activeHexes.size)
        assertTrue(c.isNeutral)
        paint(e, EditorTool.COLOR, c, c.adjacent(0), color = 1)
        assertEquals(1, e.game.provinces.size)
        assertEquals(1, e.game.provinces[0].fraction)
        e.tool = EditorTool.UNIT
        e.unitStrength = 3
        assertTrue(e.apply(c))
        assertEquals(3, c.unit?.strength)
        assertFalse(e.apply(c), "same unit again changes nothing")
        assertTrue(e.undo())
        assertNull(c.unit)
        assertTrue(e.undo()); assertTrue(e.undo())
        assertEquals(0, e.game.provinces.size)
        assertTrue(e.undo()); assertTrue(e.undo())
        assertTrue(e.game.field.activeHexes.isEmpty())
        assertFalse(e.canUndo)
        // water and shallows
        paint(e, EditorTool.LAND, c)
        paint(e, EditorTool.SHALLOW, c)
        assertFalse(c.active)
        assertTrue(c.shallow)
        paint(e, EditorTool.WATER, c)
        assertFalse(c.shallow)
    }

    @Test
    fun oneCastlePerKingdomAndBuildingsNeedAnOwner() {
        val (e, c) = blank()
        val (left, _) = twoKingdoms(e, c)
        paint(e, EditorTool.TOWN, left[0])
        paint(e, EditorTool.TOWN, left[1])
        assertEquals(Obj.NONE, left[0].objectInside)
        assertEquals(Obj.TOWN, left[1].objectInside)
        e.undo()
        assertEquals(Obj.TOWN, left[0].objectInside, "undo brings the old castle back")
        assertEquals(Obj.NONE, left[1].objectInside)
        val neutral = c.adjacent(4)
        assertTrue(neutral.active && neutral.isNeutral)
        e.tool = EditorTool.TOWER
        assertFalse(e.apply(neutral))
        e.tool = EditorTool.TREE
        assertTrue(e.apply(neutral))
        e.tool = EditorTool.TREASURE
        assertTrue(e.apply(neutral))
        assertEquals(Landmark.TREASURE, neutral.landmark)
        e.tool = EditorTool.ERASE
        assertTrue(e.apply(neutral))
        assertEquals(Obj.NONE, neutral.objectInside)
        assertEquals(Landmark.NONE, neutral.landmark)
    }

    @Test
    fun outsideTheMapNothingHappens() {
        val (e, _) = blank()
        val corner = e.game.field[0, 0]
        assertFalse(e.game.isEditable(corner))
        e.tool = EditorTool.LAND
        assertFalse(e.apply(corner))
        assertFalse(e.apply(null))
    }

    @Test
    fun everyColorNeedsAKingdom() {
        val (e, c) = blank(base.copy(fractionsQuantity = 3))
        twoKingdoms(e, c)
        val p = e.problems().single() as MapProblem.MissingColors
        assertEquals(listOf(2), p.colors)
        assertNull(e.toMatch(GameConfig(fractionsQuantity = 3)))
    }

    @Test
    fun anEditedMapIsPlayable() {
        val (e, c) = blank()
        val (left, right) = twoKingdoms(e, c)
        // a lone colored hex, a tower on neutral land and a unit: all tidied up when the match starts
        val lone = c.adjacent(4).adjacent(4)
        paint(e, EditorTool.COLOR, lone, color = 1)
        e.tool = EditorTool.UNIT; e.unitStrength = 2; e.apply(right[0])
        assertTrue(e.problems().isEmpty())
        val match = assertNotNull(e.toMatch(GameConfig(fractionsQuantity = 2, playersNumber = 1, difficulty = Difficulty.HARD)))
        assertTrue(match.config.customMap)
        assertEquals(1, match.playersNumber)
        assertEquals(2, match.provinces.size)
        assertTrue(match.provinces.all { it.hasCapital() })
        assertTrue(match.field[lone.index1, lone.index2].isNeutral, "a lone hex is no kingdom")
        assertEquals(2, match.field[right[0].index1, right[0].index2].unit?.strength)
        assertEquals(left.size, match.provinces.first { it.fraction == 0 }.hexList.size)
        // the editor's own map is untouched
        assertFalse(left.any { it.objectInside == Obj.TOWN })
        // saves of the match keep the drawn map
        val back = assertNotNull(SaveGame.decode(match.save()))
        assertEquals(match.save(), back.save())
        // AIs can play it to the end without breaking
        val ai = assertNotNull(e.toMatch(GameConfig(fractionsQuantity = 2, playersNumber = 0)))
        var turns = 0
        while (!ai.isGameOver && turns < 400) {
            ai.performAiTurn(); ai.endTurn(); turns++
            for (p in ai.provinces) for (h in p.hexList) assertEquals(p.fraction, h.fraction)
        }
        assertTrue(ai.isGameOver, "someone wins a small drawn map")
    }

    @Test
    fun archipelagoPiecesWorkOnDrawnMaps() {
        val cfg = base.copy(archipelago = true)
        val (e, c) = blank(cfg)
        val (left, _) = twoKingdoms(e, c)
        // a shallow next to the left kingdom
        val sea = left.flatMap { it.ring() }.flatMap { it.ring() }.first { !it.active && e.game.isEditable(it) }
        paint(e, EditorTool.SHALLOW, sea)
        val match = assertNotNull(e.toMatch(GameConfig(fractionsQuantity = 2, playersNumber = 1)))
        val p = match.provinces.first { it.fraction == 0 }
        assertTrue(match.config.archipelago)
        assertTrue(match.field[sea.index1, sea.index2].shallow)
        if (match.bridgeSpots(p).isNotEmpty()) {
            p.money = 100
            assertTrue(match.buildBridge(p, match.bridgeSpots(p).first()))
        }
    }
}
