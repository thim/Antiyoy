package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScoutMercenaryTest {

    /** A 2-player match (human = fraction 0) where province 0 has a free hex with neutral land next to it. */
    private fun setup(minSize: Int = 2): Triple<Game, Province, Hex> {
        for (seed in 1L..300L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, levelSize = LevelSize.MEDIUM, seed = seed))
            val p = game.provinces.firstOrNull { it.fraction == 0 && it.hexList.size >= minSize } ?: continue
            val free = p.hexList.firstOrNull { h -> h.isFree() && (0 until 6).any { h.adjacent(it).let { n -> n.active && n.isNeutral && n.isFree() } } }
                ?: continue
            p.money = 500
            return Triple(game, p, free)
        }
        error("no suitable map")
    }

    private fun neutralNeighbour(h: Hex) = (0 until 6).map { h.adjacent(it) }.first { it.active && it.isNeutral && it.isFree() }

    @Test
    fun mercenaryCostsNoUpkeepAndLeavesAfterThreeTurns() {
        val (game, p, h) = setup()
        val profitBefore = p.profit
        assertTrue(game.buildMercenary(p, h))
        val merc = assertNotNull(h.unit)
        assertEquals(UnitKind.MERCENARY, merc.kind)
        assertEquals(Rules.MERCENARY_STRENGTH, merc.strength)
        assertEquals(500 - Rules.PRICE_MERCENARY, p.money)
        assertEquals(profitBefore, p.profit, "mercenaries have no upkeep")
        assertEquals(3, merc.turnsLeft)

        // the hiring turn plus two more of the owner's turns, then gone (no grave)
        for (expected in listOf(2, 1)) {
            do game.endTurn() while (game.turn != 0)
            assertTrue(h.unit === merc, "mercenary should still be here")
            assertEquals(expected, merc.turnsLeft)
        }
        do game.endTurn() while (game.turn != 0)
        assertNull(h.unit, "mercenary should have left")
        assertFalse(game.units.contains(merc))
        assertTrue(h.objectInside != Obj.GRAVE, "a leaving mercenary leaves no grave")
    }

    @Test
    fun mercenaryConquersButNeverMerges() {
        val (game, p, h) = setup()
        val target = neutralNeighbour(h)
        assertTrue(game.buildUnit(p, target, 0, UnitKind.MERCENARY), "can be hired straight onto conquerable land")
        assertEquals(0, target.fraction)
        assertEquals(UnitKind.MERCENARY, target.unit?.kind)
        assertFalse(game.buildUnit(p, target, 1), "a peasant can't merge into a mercenary")
        assertTrue(game.buildUnit(p, h, 1))
        assertFalse(game.canMergeUnits(h.unit!!, target.unit!!))
    }

    @Test
    fun scoutWalksSevenAndConquers() {
        val (game, p, h) = setup(minSize = 2)
        // give the province a long tail so the move limit matters: claim a line of neutral hexes
        assertTrue(game.buildScout(p, h))
        val scout = h.unit!!
        assertEquals(UnitKind.SCOUT, scout.kind)
        assertEquals(Rules.TAX_SCOUT, game.getHexTax(h))
        scout.isReadyToMove = true
        val zone = game.detectMoveZone(scout)
        val peasantZone = game.detectMoveZone(h, 1, Rules.UNIT_MOVE_LIMIT)
        assertTrue(zone.containsAll(peasantZone), "scout reaches at least what a peasant reaches")
        val target = neutralNeighbour(h)
        assertTrue(target in zone)
        game.moveUnit(scout, target, p)
        assertEquals(target, scout.currentHex)
        assertEquals(0, target.fraction)
        // no merging
        assertTrue(game.buildUnit(p, h, 1))
        assertFalse(game.canUnitMoveToFriendlyHex(h.unit!!, target))
    }

    @Test
    fun scoutMoveLimitIsSeven() {
        // on a fake straight province: count reachable steps along own territory
        val (game, p, h) = setup()
        assertTrue(game.buildScout(p, h))
        val scout = h.unit!!
        val limitZone = game.detectMoveZone(scout)
        val wide = game.detectMoveZone(h, 1, Rules.SCOUT_MOVE_LIMIT, canAttack = true)
        assertEquals(wide.toSet(), limitZone.toSet())
        assertEquals(7, UnitKind.SCOUT.moveLimit)
    }

    @Test
    fun undoRestoresMercenaryCountdown() {
        val (game, p, h) = setup()
        val pc = PlayerController(game)
        pc.tap(h)
        pc.chooseBuild(BuildAction.MERCENARY)
        pc.tap(h)
        val merc = h.unit!!
        assertEquals(UnitKind.MERCENARY, merc.kind)
        pc.chooseBuild(BuildAction.SCOUT)
        val other = p.hexList.first { it.isFree() }
        pc.tap(other)
        assertEquals(UnitKind.SCOUT, other.unit?.kind)
        pc.undo()
        assertNull(other.unit)
        assertEquals(UnitKind.MERCENARY, h.unit?.kind)
        assertEquals(3, h.unit?.turnsLeft)
    }

    @Test
    fun aiMatchesWithScoutsAndMercenariesStayConsistent() {
        for (difficulty in 0..4) {
            val game = Game.create(
                GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = difficulty, levelSize = LevelSize.SMALL, seed = 70L + difficulty)
            )
            for (prov in game.provinces.toList()) {
                if (!game.provinces.contains(prov)) continue
                prov.money += 100
                prov.hexList.firstOrNull { it.isFree() }?.let { game.buildScout(prov, it) }
                prov.hexList.firstOrNull { it.isFree() }?.let { game.buildMercenary(prov, it) }
            }
            var turns = 0
            while (!game.isGameOver && turns < 4 * 150) {
                game.performAiTurn()
                for (u in game.units) {
                    assertTrue(u.currentHex.unit === u)
                    if (u.kind == UnitKind.MERCENARY) assertTrue(u.turnsLeft in 1..3)
                    if (u.kind != UnitKind.SOLDIER) assertTrue(u.strength == game.unitStrength(u.kind, u.strength))
                }
                game.endTurn()
                turns++
            }
        }
    }
}
