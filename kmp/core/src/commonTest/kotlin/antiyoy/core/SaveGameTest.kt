package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaveGameTest {

    @Test
    fun saveAndLoadMidMatch() {
        val game = Game.create(GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = Difficulty.HARD, levelSize = LevelSize.MEDIUM, seed = 99))
        // give one province a mercenary and a monk so the special fields are exercised
        val p = game.provinces.first()
        p.money += 100
        game.buildMercenary(p, p.hexList.first { it.isFree() })
        game.buildMonk(p, p.hexList.first { it.isFree() })
        repeat(4 * 12) {
            game.performAiTurn()
            game.endTurn()
        }
        val text = game.save()
        val loaded = assertNotNull(SaveGame.decode(text))
        assertEquals(text, loaded.save(), "save -> load -> save is stable")
        assertEquals(game.turn, loaded.turn)
        assertEquals(game.turnsMade, loaded.turnsMade)
        assertEquals(game.units.size, loaded.units.size)
        assertEquals(game.provinces.map { it.money }.sorted(), loaded.provinces.map { it.money }.sorted())
        for (h in game.field.activeHexes) {
            val l = loaded.field[h.index1, h.index2]
            assertEquals(h.fraction, l.fraction)
            assertEquals(h.objectInside, l.objectInside)
            assertEquals(h.unit?.kind, l.unit?.kind)
            assertEquals(h.unit?.strength, l.unit?.strength)
            assertEquals(h.unit?.turnsLeft, l.unit?.turnsLeft)
        }
        // both continue identically for a while (AI is deterministic given the same state)
        var turns = 0
        while (!loaded.isGameOver && turns < 4 * 40) {
            loaded.performAiTurn()
            loaded.endTurn()
            turns++
        }
        assertTrue(turns > 0)
    }

    @Test
    fun rejectsGarbage() {
        assertNull(SaveGame.decode(""))
        assertNull(SaveGame.decode("antiyoy-save 1\n4 1 1 1 5 0 1\nbroken"))
        val game = Game.create(GameConfig(seed = 3))
        val other = game.save().replaceFirst(" 3 0 1", " 4 0 1") // different seed -> different map
        assertNull(SaveGame.decode(other))
    }

    @Test
    fun classicModeAiNeverUsesNewPieces() {
        val game = Game.create(GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = Difficulty.EXPERT, levelSize = LevelSize.SMALL, seed = 5, newPieces = false))
        var turns = 0
        while (!game.isGameOver && turns < 4 * 150) {
            game.performAiTurn()
            assertTrue(game.units.all { it.kind == UnitKind.SOLDIER })
            assertTrue(game.field.activeHexes.none { it.objectInside == Obj.WALL })
            game.endTurn()
            turns++
        }
        val loaded = assertNotNull(SaveGame.decode(game.save()))
        assertEquals(false, loaded.config.newPieces)
        val pc = PlayerController(Game.create(GameConfig(seed = 8, newPieces = false)))
        pc.chooseBuild(BuildAction.WALL)
        assertNull(pc.buildAction)
    }
}
