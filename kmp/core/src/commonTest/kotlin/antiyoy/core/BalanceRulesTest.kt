package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The balance changes of December 2026: neutral-only scouts, reloading catapults, cheaper archers. */
class BalanceRulesTest {
    private fun game() = Game.create(GameConfig(fractionsQuantity = 2, playersNumber = 2, levelSize = LevelSize.SMALL, seed = 11, newPieces = true))

    @Test
    fun scoutsTakeOnlyNeutralLand() {
        val g = game()
        val p = g.provinces.first { it.fraction == 0 }
        p.money = 200
        val spot = p.hexList.first { it.isFree() }
        assertTrue(g.buildScout(p, spot))
        val scout = spot.unit!!
        scout.isReadyToMove = true
        val zone = g.detectMoveZone(scout)
        assertTrue(zone.none { !it.isNeutral && it.fraction != 0 }, "no kingdom hex in a scout's reach")
        // an enemy hex right next to it still can't be taken
        val enemy = g.field.activeHexes.first { it.fraction == 1 }
        g.moveUnit(scout, enemy, p)
        assertEquals(1, enemy.fraction)
        assertFalse(g.buildScout(p, enemy), "nor bought onto it")
    }

    @Test
    fun catapultsFireEveryOtherTurn() {
        for (seed in 1L..60L) {
        val g = Game.create(GameConfig(fractionsQuantity = 2, playersNumber = 2, levelSize = LevelSize.MEDIUM, seed = seed, newPieces = true))
        val p = g.provinces.first { it.fraction == 0 }
        p.money = 500
        // a catapult with an enemy unit 2 to 4 hexes away
        for (spot in p.hexList.filter { it.isFree() }) {
            val target = g.field.activeHexes.firstOrNull { it.fraction == 1 && it.isFree() && g.field.distance(it, spot) in 2..4 } ?: continue
            assertTrue(g.buildUnit(p, spot, 0, UnitKind.CATAPULT))
            val cat = spot.unit!!
            cat.isReadyToMove = true
            g.putUnit(target, 1, false)
            assertTrue(g.fireCatapult(cat, target))
            assertEquals(Rules.CATAPULT_RELOAD, cat.turnsLeft)
            // the enemy gets another unit there; our next turn: still reloading
            g.endTurn()
            target.objectInside = Obj.NONE
            g.putUnit(target, 1, false)
            g.endTurn()
            assertTrue(cat.isReadyToMove)
            assertTrue(g.catapultTargets(cat).isEmpty(), "reloading")
            assertFalse(g.fireCatapult(cat, target))
            // the turn after: ready again
            g.endTurn(); g.endTurn()
            assertEquals(0, cat.turnsLeft)
            assertTrue(g.canCatapultHit(cat, target))
            // reload survives a save
            g.fireCatapult(cat, target)
            val back = SaveGame.decode(g.save())!!
            assertEquals(Rules.CATAPULT_RELOAD, back.field[spot.index1, spot.index2].unit!!.turnsLeft)
            return
        }
        }
        error("no spot for the catapult")
    }

    @Test
    fun archersCostOneAGo() {
        assertEquals(1, game().unitTax(UnitKind.ARCHER, 1))
    }
}
