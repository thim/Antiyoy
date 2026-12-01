package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatsTest {
    @Test
    fun statsAddUpTheProvinces() {
        val game = Game.create(GameConfig(fractionsQuantity = 4, playersNumber = 0, difficulty = Difficulty.HARD, levelSize = LevelSize.MEDIUM, seed = 21))
        repeat(4 * 25) {
            game.performAiTurn()
            game.endTurn()
        }
        val all = game.allKingdomStats()
        assertEquals(4, all.size)
        for (s in all) {
            val provs = game.provinces.filter { it.fraction == s.fraction }
            assertEquals(provs.sumOf { it.money }, s.money)
            assertEquals(provs.sumOf { it.profit }, s.profit)
            assertEquals(game.field.activeHexes.count { it.fraction == s.fraction }, s.hexes)
            val attackers = game.units.filter { it.fraction == s.fraction && it.canConquer }
            assertEquals(attackers.sumOf { it.strength }, s.attack)
            assertTrue(s.averageDefense in 0.0..4.0)
            assertTrue(s.protectedHexes <= s.hexes)
        }
        assertEquals(game.field.activeHexes.count { !it.isNeutral }, all.sumOf { it.hexes })
    }
}
