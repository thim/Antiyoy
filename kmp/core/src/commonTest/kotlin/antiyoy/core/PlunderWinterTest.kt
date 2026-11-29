package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlunderWinterTest {

    /** Fraction 0's province plus a hand-made enemy province whose castle touches it. */
    private class Setup(val game: Game, val mine: Province, val from: Hex, val castle: Hex, val enemy: Province)

    private fun setup(newRules: Boolean = true): Setup {
        for (seed in 1L..200L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, levelSize = LevelSize.MEDIUM, seed = seed, newRules = newRules))
            val p = game.provinces.firstOrNull { it.fraction == 0 } ?: continue
            for (h in p.hexList) {
                if (!h.isFree()) continue
                for (d in 0 until 6) {
                    val n1 = h.adjacent(d)
                    if (!n1.active || !n1.isNeutral || !n1.isFree()) continue
                    val n2 = (0 until 6).map { n1.adjacent(it) }.firstOrNull { it.active && it.isNeutral && it.isFree() && it !== h } ?: continue
                    val n3 = (0 until 6).map { n2.adjacent(it) }.firstOrNull { it.active && it.isNeutral && it.isFree() && it !== n1 } ?: continue
                    for (x in listOf(n1, n2, n3)) x.fraction = 1
                    n1.objectInside = Obj.TOWN
                    val enemy = game.newProvince(listOf(n1, n2, n3), 41)
                    game.provinces.add(enemy)
                    p.money = 100
                    return Setup(game, p, h, n1, enemy)
                }
            }
        }
        error("no suitable map")
    }

    @Test
    fun takingACastleLootsHalfTheMoney() {
        val s = setup()
        var event: Pair<Int, Int>? = null
        s.game.listener = object : GameListener {
            override fun onCapitalPlundered(hex: Hex, amount: Int, victim: Int) { event = amount to victim }
        }
        assertTrue(s.game.buildUnit(s.mine, s.castle, 2), "a spearman beats the castle's defense 1")
        assertEquals(0, s.castle.fraction)
        assertEquals(20 to 1, event)
        assertEquals(100 - 20 + 20, s.game.getProvinceByHex(s.from)!!.money)
        assertEquals(41 - 20, s.enemy.money)
    }

    @Test
    fun movingOntoACastleLootsToo() {
        val s = setup()
        assertTrue(s.game.buildUnit(s.mine, s.from, 2))
        val unit = s.from.unit!!
        unit.isReadyToMove = true
        s.game.moveUnit(unit, s.castle, s.mine)
        assertEquals(0, s.castle.fraction)
        assertEquals(100 - 20 + 20, s.game.getProvinceByHex(s.castle)!!.money)
    }

    @Test
    fun classicModeHasNoPlunderNorWinter() {
        val s = setup(newRules = false)
        assertTrue(s.game.buildUnit(s.mine, s.castle, 2))
        assertEquals(80, s.game.getProvinceByHex(s.from)!!.money)
        repeat(2 * 20) { s.game.endTurn() }
        assertFalse(s.game.isWinter)
    }

    @Test
    fun winterComesEveryEightRoundsForTwo() {
        val game = Game.create(GameConfig(fractionsQuantity = 2, playersNumber = 0, levelSize = LevelSize.SMALL, seed = 4))
        val winterRounds = ArrayList<Int>()
        while (game.turnsMade < 20) {
            if (game.turn == 0 && game.isWinter && game.turnsMade !in winterRounds) winterRounds.add(game.turnsMade)
            game.endTurn()
        }
        assertEquals(listOf(6, 7, 14, 15), winterRounds)
    }

    @Test
    fun winterHalvesFarmsAndStopsTrees() {
        val game = Game.create(GameConfig(fractionsQuantity = 2, playersNumber = 0, levelSize = LevelSize.MEDIUM, seed = 11))
        val farmHex = game.field.activeHexes.first { it.isFree() && !it.isNeutral }
        farmHex.objectInside = Obj.FARM
        assertEquals(1 + Rules.FARM_INCOME, game.getHexIncome(farmHex))
        assertEquals(6, game.roundsUntilWinter + game.turnsMade)

        // jump to the last summer round, then let winter arrive
        game.restoreInternals(1, 5)
        for (h in game.field.activeHexes) if (h.objectInside == Obj.GRAVE) h.objectInside = Obj.NONE
        val treesBefore = game.field.activeHexes.filter { it.containsTree() }.toSet()
        game.endTurn() // fraction 0 starts round 6: winter, no spreading
        assertEquals(6, game.turnsMade)
        assertTrue(game.isWinter)
        assertEquals(2, game.winterRoundsLeft)
        assertEquals(1 + Rules.WINTER_FARM_INCOME, game.getHexIncome(farmHex))
        assertEquals(treesBefore, game.field.activeHexes.filter { it.containsTree() }.toSet(), "trees don't spread in winter")
        do game.endTurn() while (game.turn != 0)
        assertTrue(game.isWinter)
        assertEquals(1, game.winterRoundsLeft)
        do game.endTurn() while (game.turn != 0)
        assertFalse(game.isWinter, "spring")
        assertEquals(1 + Rules.FARM_INCOME, game.getHexIncome(farmHex))
        assertEquals(Rules.SEASON_LENGTH - Rules.WINTER_LENGTH, game.roundsUntilWinter)
    }
}
