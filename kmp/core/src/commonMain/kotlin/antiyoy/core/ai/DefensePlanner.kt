package antiyoy.core.ai

import antiyoy.core.Game
import antiyoy.core.GameUnit
import antiyoy.core.Hex
import antiyoy.core.Obj
import antiyoy.core.Province
import antiyoy.core.Rules
import antiyoy.core.UnitKind

/**
 * Where to put walls and archers. Not in the original game: these pieces are port extensions.
 *
 * The plan is driven by a threat map: for every hex, the strength of the strongest enemy soldier
 * within two steps. A hex is "vulnerable" when that threat beats its defense. Knights (4) are ignored,
 * since nothing stops them.
 */
internal class DefensePlanner(private val game: Game, private val fraction: Int) {
    private val threatCache = HashMap<Hex, Int>()

    /** Enemy units don't move during our turn, so the threat map is valid for the whole turn. */
    fun beginTurn() = threatCache.clear()

    fun threatAt(hex: Hex): Int = threatCache.getOrPut(hex) {
        var best = 0
        val seen = HashSet<Hex>()
        var frontier = listOf(hex)
        seen.add(hex)
        repeat(3) { ring ->
            val next = ArrayList<Hex>()
            for (h in frontier) {
                val u = h.unit
                if (u != null && u.kind == UnitKind.SOLDIER && u.fraction != fraction) best = maxOf(best, u.strength)
                if (ring == 2) continue
                for (d in 0 until 6) {
                    val n = h.adjacent(d)
                    if (n.active && seen.add(n)) next.add(n)
                }
            }
            frontier = next
        }
        best
    }

    private fun blockable(threat: Int) = threat in 1..3

    private fun isVulnerable(hex: Hex, ignore: GameUnit? = null): Boolean {
        val t = threatAt(hex)
        return blockable(t) && t > hex.getDefenseNumber(ignore)
    }

    private fun value(hex: Hex) = when (hex.objectInside) {
        Obj.TOWN, Obj.FARM -> 2
        else -> 1
    }

    // ------------------------------------------------------------------ walls

    /** Best free hex for a wall, or null. A wall only helps against threats of 1 and 2. */
    fun bestWallHex(province: Province): Hex? {
        var best: Hex? = null
        var bestScore = 0
        for (h in province.hexList) {
            if (!h.isFree() || !h.isInPerimeter()) continue
            val t = threatAt(h)
            if (t !in 1..Rules.WALL_DEFENSE || h.getDefenseNumber() >= t) continue
            val score = 10 * t + h.howManyEnemyHexesNear()
            if (score > bestScore) {
                bestScore = score
                best = h
            }
        }
        return best
    }

    // ------------------------------------------------------------------ archers

    private fun otherArcherCovers(hex: Hex, ignore: GameUnit?): Boolean {
        fun isArcher(h: Hex): Boolean {
            val u = h.unit ?: return false
            return u !== ignore && u.kind == UnitKind.ARCHER && h.sameFraction(hex)
        }
        if (isArcher(hex)) return true
        for (d in 0 until 6) {
            val n = hex.adjacent(d)
            if (n.active && isArcher(n)) return true
        }
        return false
    }

    /**
     * How much an archer standing on [at] would protect: the value of the vulnerable hexes
     * (itself and same-colored neighbours) whose threat it would block.
     */
    fun archerScore(at: Hex, ignore: GameUnit? = null): Int {
        var score = 0
        fun consider(c: Hex) {
            if (!c.active || c.fraction != fraction) return
            if (!isVulnerable(c, ignore)) return
            if (otherArcherCovers(c, ignore)) return
            val newDefense = maxOf(c.getDefenseNumber(ignore), 1) + Rules.ARCHER_DEFENSE_BONUS
            if (threatAt(c) <= newDefense) score += value(c)
        }
        consider(at)
        for (d in 0 until 6) consider(at.adjacent(d))
        return score
    }

    fun bestArcherHex(province: Province): Pair<Hex, Int>? {
        var best: Hex? = null
        var bestScore = 0
        for (h in province.hexList) {
            if (h.containsUnit() || h.containsBuilding()) continue
            val s = archerScore(h)
            if (s > bestScore) {
                bestScore = s
                best = h
            }
        }
        return best?.let { it to bestScore }
    }

    /** Free hex in [zone] where [archer] protects more than where it stands, or null. */
    fun betterArcherSpot(archer: GameUnit, zone: List<Hex>): Hex? {
        val here = archerScore(archer.currentHex, archer)
        var best: Hex? = null
        var bestScore = here
        for (h in zone) {
            if (h === archer.currentHex || h.containsUnit() || h.containsBuilding() || h.fraction != fraction) continue
            val s = archerScore(h, archer)
            if (s > bestScore) {
                bestScore = s
                best = h
            }
        }
        return best
    }
}
