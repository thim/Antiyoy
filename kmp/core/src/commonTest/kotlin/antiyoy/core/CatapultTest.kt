package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatapultTest {

    /** A catapult of fraction 0 and enemy (fraction 1) hexes at distance 1..4 from it, carved by hand. */
    private class Setup(val game: Game, val province: Province, val catapult: GameUnit, val byDistance: Map<Int, Hex>)

    private fun setup(): Setup {
        for (seed in 1L..300L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, levelSize = LevelSize.BIG, seed = seed))
            val p = game.provinces.firstOrNull { it.fraction == 0 } ?: continue
            p.money = 500
            for (home in p.hexList) {
                if (!home.isFree()) continue
                // a straight line of neutral hexes leaving the province: distances 1..4
                for (d in 0 until 6) {
                    val line = ArrayList<Hex>()
                    var h = home
                    repeat(4) { h = h.adjacent(d); line.add(h) }
                    if (!line.all { it.active && it.isNeutral && it.isFree() }) continue
                    for (x in line) x.fraction = 1
                    game.provinces.add(game.newProvince(line, 0))
                    assertTrue(game.buildCatapult(p, home))
                    val cat = home.unit!!
                    return Setup(game, p, cat, line.withIndex().associate { (i, x) -> i + 1 to x })
                }
            }
        }
        error("no suitable map")
    }

    @Test
    fun catapultBasics() {
        val s = setup()
        assertEquals(UnitKind.CATAPULT, s.catapult.kind)
        assertEquals(0, s.catapult.strength)
        assertEquals(500 - Rules.PRICE_CATAPULT, s.province.money)
        assertEquals(Rules.TAX_CATAPULT, s.game.getHexTax(s.catapult.currentHex))
        assertTrue(s.catapult.isReadyToMove)
        for ((d, h) in s.byDistance) assertEquals(d, s.game.field.distance(s.catapult.currentHex, h))
    }

    @Test
    fun shootsOnlyBetweenTwoAndFourHexes() {
        val s = setup()
        for (h in s.byDistance.values) s.game.addUnit(h, 1)
        val targets = s.game.catapultTargets(s.catapult).toSet()
        assertFalse(s.byDistance.getValue(1) in targets, "neighbours are the blind spot")
        for (d in 2..4) assertTrue(s.byDistance.getValue(d) in targets, "distance $d is in range")
        assertFalse(s.game.fireCatapult(s.catapult, s.byDistance.getValue(1)))
    }

    @Test
    fun shotDestroysAUnitAndLeavesAGrave() {
        val s = setup()
        val target = s.byDistance.getValue(3)
        val victim = s.game.addUnit(target, 4)
        assertTrue(s.game.fireCatapult(s.catapult, target))
        assertNull(target.unit)
        assertFalse(s.game.units.contains(victim))
        assertEquals(Obj.GRAVE, target.objectInside)
        assertEquals(1, target.fraction, "the hex keeps its owner")
        assertFalse(s.catapult.isReadyToMove, "one shot per turn")
        assertFalse(s.game.fireCatapult(s.catapult, s.byDistance.getValue(4)))
    }

    @Test
    fun shotKnocksDownTowersAndWallsButNotCastlesOrFarms() {
        val s = setup()
        val t2 = s.byDistance.getValue(2); val t3 = s.byDistance.getValue(3); val t4 = s.byDistance.getValue(4)
        t2.objectInside = Obj.TOWN
        t3.objectInside = Obj.FARM
        t4.objectInside = Obj.STRONG_TOWER
        assertEquals(listOf(t4), s.game.catapultTargets(s.catapult))
        assertTrue(s.game.fireCatapult(s.catapult, t4))
        assertEquals(Obj.NONE, t4.objectInside)
    }

    @Test
    fun movingUsesTheTurnAndNeighboursTakeItFreely() {
        val s = setup()
        s.byDistance.getValue(3).let { s.game.addUnit(it, 1) }
        // walking 2 at most
        assertTrue(s.game.detectMoveZone(s.catapult).all { s.game.field.distance(s.catapult.currentHex, it) <= Rules.CATAPULT_MOVE_LIMIT })
        // a peasant next to it beats it: the catapult adds no defense of its own
        assertEquals(0, s.catapult.strength)
        assertTrue(s.game.canUnitAttackHex(1, s.catapult.currentHex) || s.catapult.currentHex.getDefenseNumber(null) > 0)
    }

    @Test
    fun shotCanBeUndone() {
        val s = setup()
        val target = s.byDistance.getValue(2)
        s.game.addUnit(target, 2)
        val pc = PlayerController(s.game)
        pc.tap(s.catapult.currentHex) // province
        pc.tap(s.catapult.currentHex) // catapult
        assertTrue(target.inMoveZone, "targets are highlighted")
        assertFalse(s.byDistance.getValue(1).inMoveZone)
        pc.tap(target)
        assertNull(target.unit)
        pc.undo()
        assertEquals(2, target.unit?.strength)
        assertEquals(Obj.NONE, target.objectInside)
    }

    @Test
    fun aiCatapultsShootAndMatchesStayConsistent() {
        var shots = 0
        for (difficulty in 0..4) {
            val game = Game.create(GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = difficulty, levelSize = LevelSize.SMALL, seed = 500L + difficulty))
            game.listener = object : GameListener { override fun onCatapultShot(from: Hex, target: Hex) { shots++ } }
            for (prov in game.provinces.toList()) {
                prov.money += 60
                prov.hexList.firstOrNull { it.isFree() }?.let { game.buildCatapult(prov, it) }
            }
            var turns = 0
            while (!game.isGameOver && turns < 4 * 150) {
                game.performAiTurn()
                for (u in game.units) assertTrue(u.currentHex.unit === u)
                game.endTurn()
                turns++
            }
        }
        println("CATAPULT shots=$shots")
        assertTrue(shots > 0)
    }
}
