package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonkTest {

    /**
     * A 2-player match where fraction 0 owns a free hex [mine] that touches an enemy (fraction 1) hex [theirs]
     * holding no building. Built by hand-claiming the hexes, so it works on any map.
     */
    private class Setup(val game: Game, val province: Province, val mine: Hex, val theirs: Hex)

    private fun setup(): Setup {
        for (seed in 1L..200L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, levelSize = LevelSize.MEDIUM, seed = seed))
            val p = game.provinces.firstOrNull { it.fraction == 0 } ?: continue
            for (h in p.hexList) {
                if (!h.isFree()) continue
                for (d in 0 until 6) {
                    val n1 = h.adjacent(d)
                    if (!n1.active || !n1.isNeutral || !n1.isFree()) continue
                    val n2 = (0 until 6).map { n1.adjacent(it) }.firstOrNull { it.active && it.isNeutral && it.isFree() } ?: continue
                    // carve a small enemy (fraction 1) province right next to ours
                    n1.fraction = 1
                    n2.fraction = 1
                    game.provinces.add(game.newProvince(listOf(n1, n2), 0))
                    p.money = 500
                    return Setup(game, p, h, n1)
                }
            }
        }
        error("no suitable map")
    }

    @Test
    fun monkConvertsAnAdjacentPeasant() {
        val s = setup()
        val game = s.game
        val peasant = game.addUnit(s.theirs, 1)
        assertTrue(game.buildMonk(s.province, s.mine))
        val monk = assertNotNull(s.mine.unit)
        assertEquals(UnitKind.MONK, monk.kind)
        assertEquals(0, monk.strength)
        assertEquals(500 - Rules.PRICE_MONK, s.province.money)
        assertEquals(Rules.TAX_MONK, game.getHexTax(s.mine))
        assertTrue(monk.isReadyToMove)

        assertEquals(listOf(s.theirs), game.conversionTargets(monk).filter { it === s.theirs })
        assertTrue(game.convertUnit(monk, s.theirs))
        assertEquals(0, s.theirs.fraction)
        val converted = assertNotNull(s.theirs.unit)
        assertTrue(converted !== peasant)
        assertFalse(game.units.contains(peasant))
        assertEquals(1, converted.strength)
        assertFalse(converted.isReadyToMove, "a converted unit waits a turn")
        assertFalse(monk.isReadyToMove, "one conversion per turn")
        assertTrue(game.getProvinceByHex(s.mine)!!.containsHex(s.theirs))
        assertFalse(game.convertUnit(monk, s.theirs))
    }

    @Test
    fun monkCannotConvertStrongUnitsNorConquer() {
        val s = setup()
        val game = s.game
        game.addUnit(s.theirs, 2)
        assertTrue(game.buildMonk(s.province, s.mine))
        val monk = s.mine.unit!!
        assertTrue(game.conversionTargets(monk).isEmpty())
        assertFalse(game.convertUnit(monk, s.theirs))
        // monks never conquer: an empty enemy hex stays theirs
        s.theirs.unit?.let { game.cleanOutHex(s.theirs) }
        game.moveUnit(monk, s.theirs, s.province)
        assertEquals(1, s.theirs.fraction)
        assertEquals(s.mine, monk.currentHex)
        // can't be hired on enemy land either
        assertFalse(game.buildUnit(s.province, s.theirs, 0, UnitKind.MONK))
    }

    @Test
    fun anyEnemyUnitTakesAMonksHex() {
        val s = setup()
        assertTrue(s.game.buildMonk(s.province, s.mine))
        // with nothing else defending, a peasant beats a monk
        val town = s.province.hexList.any { it.objectInside == Obj.TOWN && (0 until 6).any { d -> it.adjacent(d) === s.mine } }
        if (!town && (0 until 6).none { s.mine.adjacent(it).let { n -> n.sameFraction(s.mine) && (n.unit != null || n.containsBuilding()) } }) {
            assertEquals(0, s.mine.getDefenseNumber(null))
        }
        assertTrue(s.game.canUnitAttackHex(1, s.mine) || s.mine.getDefenseNumber(null) >= 1)
    }

    @Test
    fun conversionCanBeUndone() {
        val s = setup()
        val game = s.game
        game.addUnit(s.theirs, 1)
        val pc = PlayerController(game)
        pc.tap(s.mine)
        pc.chooseBuild(BuildAction.MONK)
        pc.tap(s.mine)
        val monk = s.mine.unit!!
        assertEquals(UnitKind.MONK, monk.kind)
        pc.tap(s.mine) // select the monk
        assertTrue(s.theirs.inMoveZone, "convertible enemy is highlighted")
        pc.tap(s.theirs)
        assertEquals(0, s.theirs.fraction)
        pc.undo()
        assertEquals(1, s.theirs.fraction)
        assertEquals(1, s.theirs.unit?.strength)
        assertEquals(UnitKind.MONK, s.mine.unit?.kind, "monk survives undo (strength 0)")
        pc.undo()
        assertNull(s.mine.unit)
    }

    @Test
    fun aiUsesMonksItOwnsAndStaysConsistent() {
        var conversions = 0
        for (difficulty in 0..4) {
            val game = Game.create(
                GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = difficulty, levelSize = LevelSize.SMALL, seed = 300L + difficulty)
            )
            for (prov in game.provinces.toList()) {
                prov.money += 60
                repeat(2) { prov.hexList.firstOrNull { it.isFree() }?.let { game.buildMonk(prov, it) } }
            }
            var turns = 0
            while (!game.isGameOver && turns < 4 * 150) {
                val idle = game.units.filter { it.kind == UnitKind.MONK && it.isReadyToMove && game.isCurrentTurn(it.fraction) }
                game.performAiTurn()
                conversions += idle.count { game.units.contains(it) && !it.isReadyToMove && it.currentHex.unit === it }
                for (u in game.units) {
                    assertTrue(u.currentHex.unit === u)
                    if (u.kind == UnitKind.MONK) assertEquals(0, u.strength)
                }
                game.endTurn()
                turns++
            }
        }
        println("MONKS conversions=$conversions")
        assertTrue(conversions > 0, "AI monks should convert enemies")
    }
}
