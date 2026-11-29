package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WallArcherTest {

    /** A match whose first province has a free hex with a free same-colored neighbour. */
    private fun setup(): Triple<Game, Province, Pair<Hex, Hex>> {
        for (seed in 1L..200L) {
            val game = Game.create(GameConfig(fractionsQuantity = 3, levelSize = LevelSize.SMALL, seed = seed))
            val p = game.provinces.firstOrNull { it.fraction == 0 && it.hexList.size >= 3 } ?: continue
            for (h in p.hexList) {
                if (!h.isFree()) continue
                for (d in 0 until 6) {
                    val n = h.adjacent(d)
                    if (n.active && n.sameFraction(h) && n.isFree() && p.containsHex(n)) {
                        p.money = 200
                        return Triple(game, p, h to n)
                    }
                }
            }
        }
        error("no suitable map")
    }

    @Test
    fun wallDefendsOnlyItsOwnHex() {
        val (game, p, pair) = setup()
        val (h, n) = pair
        val neighbourBefore = n.getDefenseNumber()
        assertTrue(game.buildWall(p, h))
        assertEquals(Obj.WALL, h.objectInside)
        assertEquals(maxOf(Rules.WALL_DEFENSE, neighbourBefore), maxOf(h.getDefenseNumber(), Rules.WALL_DEFENSE))
        assertTrue(h.getDefenseNumber() >= Rules.WALL_DEFENSE)
        assertEquals(neighbourBefore, n.getDefenseNumber(), "a wall must not protect its neighbours")
        assertEquals(200 - Rules.PRICE_WALL, p.money)
        assertEquals(0, game.getHexTax(h))
        assertTrue(h.containsBuilding())
    }

    @Test
    fun archerAddsOneDefenseAroundItWithoutStacking() {
        val (game, p, pair) = setup()
        val (h, n) = pair
        val before = n.getDefenseNumber()
        assertTrue(game.buildArcher(p, h))
        val archer = assertNotNull(h.unit)
        assertEquals(UnitKind.ARCHER, archer.kind)
        assertEquals(maxOf(before, 1) + Rules.ARCHER_DEFENSE_BONUS, n.getDefenseNumber())
        assertEquals(Rules.TAX_ARCHER, game.getHexTax(h))
        // a second archer next to the first does not add another +1
        val third = (0 until 6).map { n.adjacent(it) }.firstOrNull { it.active && p.containsHex(it) && it.isFree() && it !== h }
        if (third != null) {
            val withOne = n.getDefenseNumber()
            assertTrue(game.buildArcher(p, third))
            assertEquals(withOne, n.getDefenseNumber())
        }
    }

    @Test
    fun archerNeverConquersOrMerges() {
        val (game, p, pair) = setup()
        val (h, n) = pair
        assertTrue(game.buildArcher(p, h))
        val archer = h.unit!!
        archer.isReadyToMove = true
        val zone = game.detectMoveZone(archer)
        assertTrue(zone.all { it.fraction == 0 }, "archer move zone must stay inside its own territory")

        // moving onto an enemy hex does nothing
        val enemy = game.field.activeHexes.first { it.fraction != 0 }
        game.moveUnit(archer, enemy, p)
        assertEquals(h, archer.currentHex)
        assertTrue(enemy.fraction != 0)

        // buying a soldier on the archer's hex is refused, and soldiers can't walk onto it
        val money = p.money
        assertFalse(game.buildUnit(p, h, 1))
        assertEquals(money, p.money)
        assertTrue(game.buildUnit(p, n, 1))
        val soldier = n.unit!!
        assertFalse(game.canUnitMoveToFriendlyHex(soldier, h))
        assertFalse(game.canMergeUnits(soldier, archer))
    }

    @Test
    fun undoRestoresArchersAndWalls() {
        val (game, p, pair) = setup()
        val (h, n) = pair
        val pc = PlayerController(game)
        pc.tap(h)
        pc.chooseBuild(BuildAction.ARCHER)
        pc.tap(h)
        assertEquals(UnitKind.ARCHER, h.unit?.kind)
        pc.chooseBuild(BuildAction.WALL)
        pc.tap(n)
        assertEquals(Obj.WALL, n.objectInside)
        pc.undo()
        assertEquals(Obj.NONE, n.objectInside)
        assertEquals(UnitKind.ARCHER, h.unit?.kind, "undo of the wall keeps the archer")
        pc.undo()
        assertEquals(null, h.unit)
    }

    @Test
    fun aiMatchesWithArchersAndWallsStayConsistent() {
        for (difficulty in 0..4) {
            val game = Game.create(
                GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = difficulty, levelSize = LevelSize.SMALL, seed = 40L + difficulty)
            )
            // sprinkle archers and walls for every kingdom
            for (prov in game.provinces.toList()) {
                prov.money += 100
                prov.hexList.firstOrNull { it.isFree() }?.let { game.buildArcher(prov, it) }
                prov.hexList.firstOrNull { it.isFree() }?.let { game.buildWall(prov, it) }
            }
            var turns = 0
            while (!game.isGameOver && turns < 4 * 150) {
                game.performAiTurn()
                for (u in game.units) {
                    assertTrue(u.currentHex.unit === u)
                    if (u.kind == UnitKind.ARCHER) assertEquals(1, u.strength)
                }
                game.endTurn()
                turns++
            }
        }
    }
}
