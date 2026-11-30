package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShieldTest {

    /** Catapult of fraction 0 and a straight line of enemy (fraction 1) hexes at distance 1..4 from it. */
    private class Setup(val game: Game, val catapult: GameUnit, val line: List<Hex>, val enemy: Province)

    private fun setup(): Setup {
        for (seed in 1L..300L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, levelSize = LevelSize.BIG, seed = seed))
            val p = game.provinces.firstOrNull { it.fraction == 0 } ?: continue
            p.money = 500
            for (home in p.hexList) {
                if (!home.isFree()) continue
                for (d in 0 until 6) {
                    val line = ArrayList<Hex>()
                    var h = home
                    repeat(4) { h = h.adjacent(d); line.add(h) }
                    if (!line.all { it.active && it.isNeutral && it.isFree() }) continue
                    for (x in line) x.fraction = 1
                    val enemy = game.newProvince(line, 100)
                    game.provinces.add(enemy)
                    assertTrue(game.buildCatapult(p, home))
                    return Setup(game, home.unit!!, line, enemy)
                }
            }
        }
        error("no suitable map")
    }

    @Test
    fun shieldCoversItsHexAndNeighbours() {
        val s = setup()
        // units at distance 2 and 4, shield bearer at distance 3 between them
        s.game.addUnit(s.line[1], 2)
        s.game.addUnit(s.line[3], 2)
        assertEquals(2, s.game.catapultTargets(s.catapult).size)
        assertTrue(s.game.buildShield(s.enemy, s.line[2]))
        val shield = s.line[2].unit!!
        assertEquals(UnitKind.SHIELD, shield.kind)
        assertEquals(1, shield.strength)
        assertEquals(Rules.TAX_SHIELD, s.game.getHexTax(s.line[2]))
        assertTrue(s.game.catapultTargets(s.catapult).isEmpty(), "all three hexes are covered")
        assertFalse(s.game.fireCatapult(s.catapult, s.line[2]), "the bearer covers itself")
        assertFalse(s.game.fireCatapult(s.catapult, s.line[1]))
    }

    @Test
    fun coverEndsOneHexAway() {
        val s = setup()
        s.game.addUnit(s.line[3], 2)
        assertTrue(s.game.buildShield(s.enemy, s.line[1])) // distance 2: covers 1..3, not 4
        assertEquals(listOf(s.line[3]), s.game.catapultTargets(s.catapult))
        assertTrue(s.game.fireCatapult(s.catapult, s.line[3]))
    }

    @Test
    fun shieldOfAnotherColorDoesNotProtect() {
        val s = setup()
        s.game.addUnit(s.line[2], 2)
        // a bearer of the catapult's own color next to the enemy target doesn't shield the enemy
        val own = s.catapult.currentHex
        val p = s.game.getProvinceByHex(own)!!
        val friendly = p.hexList.firstOrNull { it.isFree() && (0 until 6).any { d -> it.adjacent(d) === s.line[2] } }
        if (friendly != null) assertTrue(s.game.buildShield(p, friendly))
        assertTrue(s.game.canCatapultHit(s.catapult, s.line[2]))
    }

    @Test
    fun shieldNeverAttacksAndCanBeUndone() {
        val s = setup()
        val own = s.game.getProvinceByHex(s.catapult.currentHex)!!
        val home = own.hexList.first { it.isFree() }
        val pc = PlayerController(s.game)
        pc.tap(home)
        pc.chooseBuild(BuildAction.SHIELD)
        pc.tap(home)
        val shield = home.unit!!
        assertEquals(UnitKind.SHIELD, shield.kind)
        assertFalse(shield.canConquer)
        assertTrue(s.game.detectMoveZone(shield).all { it.sameFraction(home) }, "moves only inside its land")
        pc.undo()
        assertNull(home.unit)
    }
}
