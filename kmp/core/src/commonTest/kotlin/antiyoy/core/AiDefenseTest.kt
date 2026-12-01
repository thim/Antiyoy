package antiyoy.core

import antiyoy.core.ai.createAi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiDefenseTest {

    private class Usage(var walls: Int = 0, var archers: Int = 0, val hired: HashMap<UnitKind, Int> = HashMap())

    private fun playAiOnly(difficulty: Int, seed: Long, size: Int, fractions: Int = 4): Usage {
        val game = Game.create(
            GameConfig(fractionsQuantity = fractions, playersNumber = 0, difficulty = difficulty, levelSize = size, seed = seed)
        )
        val usage = Usage()
        game.listener = object : GameListener {
            override fun onBuilt(hex: Hex, what: Int) {
                if (what == Obj.WALL) usage.walls++
            }
        }
        var turns = 0
        val seenArchers = HashSet<GameUnit>()
        val seen = HashSet<GameUnit>()
        while (!game.isGameOver && turns < fractions * 250) {
            game.performAiTurn()
            for (u in game.units) {
                assertTrue(u.currentHex.unit === u, "unit not on its hex")
                if (u.kind == UnitKind.ARCHER && seenArchers.add(u)) usage.archers++
                if (u.kind != UnitKind.SOLDIER && u.kind != UnitKind.ARCHER && seen.add(u)) usage.hired[u.kind] = (usage.hired[u.kind] ?: 0) + 1
            }
            for (p in game.provinces) assertTrue(p.hexList.all { it.fraction == p.fraction })
            game.endTurn()
            turns++
        }
        return usage
    }

    @Test
    fun eachDifficultyUsesTheExpectedPieces() {
        for (difficulty in 0..4) {
            val total = Usage()
            for (seed in 1L..6L) for (size in listOf(LevelSize.SMALL, LevelSize.MEDIUM)) {
                val u = playAiOnly(difficulty, seed, size)
                total.walls += u.walls
                total.archers += u.archers
                for ((k, n) in u.hired) total.hired[k] = (total.hired[k] ?: 0) + n
            }
            println("AIUSE difficulty=$difficulty walls=${total.walls} archers=${total.archers} hired=${total.hired}")
            if (difficulty == Difficulty.EASY) assertTrue(total.hired.isEmpty(), "easy AI hires no new units")
            if (difficulty >= Difficulty.NORMAL) {
                assertTrue((total.hired[UnitKind.SCOUT] ?: 0) > 0, "difficulty $difficulty should hire scouts")
                assertTrue((total.hired[UnitKind.MERCENARY] ?: 0) > 0, "difficulty $difficulty should hire mercenaries")
            }
            if (difficulty >= Difficulty.HARD) assertTrue((total.hired[UnitKind.CATAPULT] ?: 0) > 0, "difficulty $difficulty should hire catapults")
            when (difficulty) {
                Difficulty.EASY -> {
                    assertEquals(0, total.walls)
                    assertEquals(0, total.archers)
                }
                Difficulty.NORMAL -> {
                    assertTrue(total.walls > 0, "normal AI should build walls")
                    assertEquals(0, total.archers)
                }
                else -> {
                    assertTrue(total.walls > 0, "difficulty $difficulty should build walls")
                    assertTrue(total.archers > 0, "difficulty $difficulty should hire archers")
                }
            }
        }
    }

    /**
     * One kingdom plays with walls and archers, the others with the original AI. The new AI takes every
     * seat in turn, so map balance (the generator favours some colors) cancels out. Baseline: 1/3.
     */
    @Test
    fun newPiecesDoNotMakeTheAiWeaker() {
        for (difficulty in listOf(Difficulty.NORMAL, Difficulty.HARD, Difficulty.EXPERT, Difficulty.BALANCER)) {
            var newWins = 0
            var finished = 0
            for (seed in 1L..20L) for (size in listOf(LevelSize.SMALL, LevelSize.MEDIUM)) for (seat in 0 until 3) {
                val game = Game.create(
                    GameConfig(fractionsQuantity = 3, playersNumber = 0, difficulty = difficulty, levelSize = size, seed = seed)
                )
                for (f in 0 until 3) if (f != seat) game.replaceAi(f, createAi(game, f, difficulty, newPieces = false))
                var turns = 0
                while (!game.isGameOver && turns < 3 * 300) {
                    game.performAiTurn()
                    game.endTurn()
                    turns++
                }
                if (game.isGameOver) {
                    finished++
                    if (game.winner == seat) newWins++
                }
            }
            val rate = newWins.toDouble() / finished
            println("AIEVAL difficulty=$difficulty finished=$finished newWins=$newWins rate=${(rate * 1000).toInt() / 10.0}%")
            assertTrue(finished > 60, "too many unfinished matches")
            assertTrue(rate >= 0.25, "AI with walls and archers wins only ${rate * 100}% (baseline 33%)")
        }
    }
}
