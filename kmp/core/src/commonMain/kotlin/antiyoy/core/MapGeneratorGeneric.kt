package antiyoy.core

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Random map generator for the generic ruleset.
 * Port of gameplay.MapGenerator + gameplay.MapGeneratorGeneric (only the code paths the generic rules use).
 */
internal class MapGeneratorGeneric(private val game: Game, private val random: Random) {
    private val field = game.field
    private val fWidth = field.fWidth
    private val fHeight = field.fHeight
    private val w = VirtualScreen.WIDTH
    private val h = VirtualScreen.HEIGHT
    private val boundWidth = game.boundWidth
    private val boundHeight = game.boundHeight
    private val islandCenters = ArrayList<Hex>()
    private val links = ArrayList<Pair<Hex, Hex>>()
    private var flagNeutrals = false

    private val active get() = field.activeHexes

    fun generateMap() {
        field.recreateMatrix()
        if (game.config.archipelago) {
            generateArchipelago()
            return
        }
        createLand()
        addTrees()
        var guard = 0
        while (!hasGreenProvince() && guard++ < 1000) genericBalance()
        field.nullHex.active = false
    }

    // ------------------------------------------------------------ land

    private fun createLand() {
        var attempts = 0
        while (!isGood()) {
            check(attempts++ < 500) { "Map generation failed" }
            deactivateHexes()
            repeat(numberOfIslandsByLevelSize()) {
                val hex = getRandomHexInsideBounds()
                islandCenters.add(hex)
                spawnIsland(hex, 7)
            }
            uniteIslandsWithRoads()
            centerLand()
            cutOffHexesOutsideOfBounds()
        }
    }

    private fun numberOfIslandsByLevelSize() = when (game.config.levelSize) {
        LevelSize.MEDIUM -> 4
        LevelSize.BIG -> 20
        LevelSize.HUGE -> 35
        else -> 2
    }

    private fun isGood() = isLinked() && active.size > 0.25 * numberOfAvailableHexes()

    private fun numberOfAvailableHexes(): Int {
        var c = 0
        for (row in field.cells) for (hex in row) if (isHexInsideBounds(hex)) c++
        return c
    }

    private fun isLinked(): Boolean {
        clearGenFlags()
        val start = findActiveHex() ?: return false
        val queue = ArrayDeque<Hex>()
        queue.add(start)
        start.genFlag = true
        while (queue.isNotEmpty()) {
            val hex = queue.removeFirst()
            for (i in 0 until 6) {
                val adj = hex.adjacent(i)
                if (adj.active && !adj.genFlag) {
                    adj.genFlag = true
                    queue.add(adj)
                }
            }
        }
        for (row in field.cells) for (hex in row) if (hex.active && !hex.genFlag) return false
        return true
    }

    private fun findActiveHex(): Hex? {
        for (row in field.cells) for (hex in row) if (hex.active) return hex
        return null
    }

    private fun isHexInsideBounds(hex: Hex?): Boolean {
        if (hex == null) return false
        if (hex.x <= 0.1f * w) return false
        if (hex.x >= boundWidth - 0.1f * w) return false
        if (hex.y <= 0.15f * h) return false
        if (hex.y >= boundHeight - 0.1f * h) return false
        return true
    }

    private fun getRandomAngle() = random.nextDouble() * 2.0 * PI

    private fun getRandomHexInsideBounds(): Hex {
        while (true) {
            val hex: Hex? = if (game.config.levelSize <= LevelSize.MEDIUM) {
                field[random.nextInt(fWidth), random.nextInt(fHeight)]
            } else {
                val r = random.nextDouble() * random.nextDouble() * 0.5 * boundHeight
                val a = getRandomAngle()
                field.getHexByPos(boundWidth / 2.0 + r * cos(a), boundHeight / 2.0 + r * sin(a))
            }
            if (isHexInsideBounds(hex)) return hex!!
        }
    }

    private fun activateHex(hex: Hex): Boolean {
        if (hex.active) return false
        hex.active = true
        hex.setFractionTracked(Rules.NEUTRAL_FRACTION)
        active.add(0, hex)
        return true
    }

    private fun deactivateHex(hex: Hex) {
        hex.active = false
        active.remove(hex)
    }

    private fun deactivateHexes() {
        for (row in field.cells) for (hex in row) if (hex.active) deactivateHex(hex)
    }

    private fun clearGenFlags() {
        for (row in field.cells) for (hex in row) hex.genFlag = false
    }

    private fun spawnIsland(startHex: Hex, size: Int) {
        clearGenFlags()
        startHex.genPotential = size
        val queue = ArrayList<Hex>()
        queue.add(startHex)
        while (queue.isNotEmpty()) {
            val hex = queue.removeAt(0)
            hex.genFlag = true
            if (random.nextInt(size) > hex.genPotential) continue
            val activated = activateHex(hex)
            if (hex.genPotential == 0 || !activated) continue
            for (i in 0 until 6) {
                val adj = hex.adjacent(i)
                if (!adj.genFlag && !adj.isNullHex && !queue.contains(adj)) {
                    adj.genPotential = hex.genPotential - 1
                    queue.add(adj)
                }
            }
        }
    }

    private fun uniteIslandsWithRoads() {
        for (i in islandCenters.indices) createRoadBetweenIslands(i, getClosestIslandIndex(i))
    }

    private fun createRoadBetweenIslands(one: Int, two: Int) {
        if (two == -1) return
        val start = islandCenters[one]
        val end = islandCenters[two]
        links.add(start to end)
        val distance = start.distanceTo(end).toDouble()
        val delta = field.hexSize / 2.0
        val a = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
        val n = (distance / delta).toInt()
        for (i in 0 until n) {
            val cx = start.x + delta * i * cos(a)
            val cy = start.y + delta * i * sin(a)
            val hex = field.getHexByPos(cx, cy) ?: continue
            spawnIsland(hex, 2)
        }
    }

    private fun areIslandsAlreadyUnited(p1: Hex, p2: Hex) =
        links.any { (a, b) -> (a === p1 || b === p1) && (a === p2 || b === p2) }

    private fun getClosestIslandIndex(searcher: Int): Int {
        val start = islandCenters[searcher]
        var closest = -1
        var minDistance = (fWidth * fHeight).toDouble()
        for (i in 1 until islandCenters.size) {
            if (i == searcher) continue
            if (areIslandsAlreadyUnited(start, islandCenters[i])) continue
            val d = start.distanceTo(islandCenters[i]).toDouble()
            if (d < minDistance) {
                minDistance = d
                closest = i
            }
        }
        return closest
    }

    private fun centerLand() {
        val center = field.getHexByPos(boundWidth / 2.0, boundHeight / 2.0) ?: return
        var left = center.index1
        var right = center.index1
        var up = center.index2
        var down = center.index2
        for (hex in active) {
            if (hex.index1 < left) left = hex.index1
            if (hex.index1 > right) right = hex.index1
            if (hex.index2 < down) down = hex.index2
            if (hex.index2 > up) up = hex.index2
        }
        relocateMap(center.index1 - (left + right) / 2, center.index2 - (down + up) / 2)
    }

    private fun relocateMap(deltaX: Int, deltaY: Int) {
        clearGenFlags()
        for (row in field.cells) for (hex in row) {
            hex.genFlag = hex.active
            hex.previousFraction = hex.fraction
        }
        active.clear()
        deactivateHexes()
        for (i in 0 until fWidth) for (j in 0 until fHeight) {
            val dx = i + deltaX
            val dy = j + deltaY
            if (dx in 0 until fWidth && dy in 0 until fHeight) {
                if (field[i, j].genFlag) activateHex(field[dx, dy])
            } else {
                deactivateHex(field[i, j])
            }
        }
    }

    private fun cutOffHexesOutsideOfBounds() {
        for (row in field.cells) for (hex in row) {
            if (hex.active && !isHexInsideBounds(hex)) {
                deactivateHex(hex)
                for (k in 0 until 6) maybeDeactivateIfPossible(hex.adjacent(k))
            }
        }
    }

    private fun maybeDeactivateIfPossible(hex: Hex) {
        if (!hex.active) return
        if (random.nextDouble() > 0.8) return
        if (hex.numberOfActiveHexesNearby() == 4) deactivateHex(hex)
    }

    private fun addTrees() {
        for (hex in active) {
            if (random.nextDouble() < 0.1 && !hex.containsObject()) game.spawnTree(hex)
        }
    }

    // ------------------------------------------------------------ provinces

    private fun hasGreenProvince() = active.any { it.fraction == 0 && it.numberOfFriendlyHexesNearby() >= 2 }

    private fun genericBalance() {
        for (hex in active) hex.fraction = Rules.NEUTRAL_FRACTION
        flagNeutrals = true
        spawnProvinces()
        cutProvincesToSmallSizes()
        makeSingleHexesIntoProvinces()
        applyBalanceMeasures()
    }

    private fun provincesQuantity(): Int {
        if (game.config.genProvinces > 0) return game.config.genProvinces
        return when (game.config.levelSize) {
            LevelSize.MEDIUM -> 2
            LevelSize.BIG -> 3
            LevelSize.HUGE -> 4
            else -> 1
        }
    }

    private fun spawnProvinces() {
        repeat(provincesQuantity()) {
            for (fraction in 0 until game.fractionsQuantity) {
                val hex = findGoodPlaceForNewProvince() ?: continue
                hex.setFractionTracked(fraction)
                spawnProvince(hex, 2)
            }
        }
    }

    private fun allHexesAreNeutral(): Boolean {
        if (!flagNeutrals) return false
        if (active.any { !it.isNeutral }) {
            flagNeutrals = false
            return false
        }
        return true
    }

    private fun findGoodPlaceForNewProvince(): Hex? {
        if (allHexesAreNeutral()) return active[random.nextInt(active.size)]
        for (hex in active) hex.moveZoneNumber = if (hex.isNeutral) -1 else 0
        var step = 0
        while (true) {
            var expanded = false
            for (hex in active) {
                if (hex.moveZoneNumber != step) continue
                for (dir in 0 until 6) {
                    val adj = hex.adjacent(dir)
                    if (adj.isNullHex || !adj.active || adj.moveZoneNumber != -1) continue
                    adj.moveZoneNumber = step + 1
                    expanded = true
                }
            }
            if (!expanded) break
            step++
        }
        var result: Hex? = null
        for (hex in active) if (result == null || hex.moveZoneNumber > result.moveZoneNumber) result = hex
        return result
    }

    private fun spawnProvince(spawnHex: Hex, startingPotential: Int) {
        spawnHex.genPotential = startingPotential
        val queue = ArrayList<Hex>()
        queue.add(spawnHex)
        while (queue.isNotEmpty()) {
            val hex = queue.removeAt(0)
            if (random.nextInt(startingPotential) > hex.genPotential) continue
            hex.fraction = spawnHex.fraction
            if (hex.genPotential == 0) continue
            for (i in 0 until 6) {
                val adj = hex.adjacent(i)
                if (!queue.contains(adj) && adj.active && adj.fraction == Rules.NEUTRAL_FRACTION) {
                    adj.genPotential = hex.genPotential - 1
                    queue.add(adj)
                }
            }
        }
    }

    private fun detectProvince(start: Hex): ArrayList<Hex> {
        val result = ArrayList<Hex>()
        if (start.fraction == Rules.NEUTRAL_FRACTION) {
            result.add(start)
            return result
        }
        val seen = HashSet<Hex>()
        val queue = ArrayDeque<Hex>()
        queue.add(start)
        seen.add(start)
        while (queue.isNotEmpty()) {
            val hex = queue.removeFirst()
            result.add(hex)
            for (i in 0 until 6) {
                val adj = hex.adjacent(i)
                if (!adj.active || !adj.sameFraction(hex) || adj in seen) continue
                seen.add(adj)
                queue.add(adj)
            }
        }
        return result
    }

    private fun atLeastOneProvinceIsTooBig() = active.any { detectProvince(it).size > SMALL_PROVINCE_SIZE }

    private fun cutProvincesToSmallSizes() {
        var loopLimit = 100
        while (atLeastOneProvinceIsTooBig() && loopLimit > 0) {
            for (hex in active) {
                val list = detectProvince(hex)
                if (list.size > SMALL_PROVINCE_SIZE) reduceProvinceSize(list)
            }
            loopLimit--
        }
    }

    private fun findHexToExcludeFromProvince(list: List<Hex>): Hex {
        var result: Hex? = null
        var minNumber = 0
        for (hex in list) {
            val n = hex.numberOfFriendlyHexesNearby()
            if (result == null || n < minNumber) {
                minNumber = n
                result = hex
            }
        }
        return result!!
    }

    private fun reduceProvinceSize(list: ArrayList<Hex>) {
        while (list.size > SMALL_PROVINCE_SIZE) {
            val hex = findHexToExcludeFromProvince(list)
            list.remove(hex)
            hex.fraction = Rules.NEUTRAL_FRACTION
        }
    }

    private fun makeSingleHexesIntoProvinces() {
        for (hex in active) {
            if (hex.isNeutral || hex.numberOfFriendlyHexesNearby() > 0) continue
            var c = 3
            for (i in 0 until 6) {
                val adj = hex.adjacent(i)
                if (!adj.active || !adj.isNeutral) continue
                adj.fraction = hex.fraction
                c--
                if (c == 0) break
            }
        }
    }

    private fun changesArray(): DoubleArray? = when (game.fractionsQuantity) {
        2 -> doubleArrayOf(-0.4, 0.3)
        3 -> doubleArrayOf(-0.5, 0.2, 0.4)
        4 -> doubleArrayOf(-0.6, 0.12, 0.3, 0.6)
        5 -> doubleArrayOf(-0.5, -0.35, 0.15, 0.32, 0.5)
        6 -> doubleArrayOf(-0.6, -0.75, 0.15, 0.25, 0.4, 0.6)
        7 -> doubleArrayOf(-0.4, -0.9, 0.2, 0.3, 0.45, 0.6, 0.8)
        else -> null
    }

    private fun applyBalanceMeasures() {
        val changes = changesArray() ?: return
        for (i in changes.indices) {
            when {
                changes[i] > 0 -> giveAdvantageToPlayer(i, changes[i])
                changes[i] < 0 -> giveDisadvantageToPlayer(i, changes[i])
            }
        }
    }

    private fun giveAdvantageToPlayer(index: Int, power: Double) {
        clearGenFlags()
        for (hex in active.toList()) {
            if (hex.genFlag || !hex.sameFraction(index)) continue
            increaseProvince(detectProvince(hex), power)
            for (h in detectProvince(hex)) h.genFlag = true
        }
    }

    private fun increaseProvince(list: List<Hex>, power: Double) {
        for (hex in list) for (i in 0 until 6) {
            val adj = hex.adjacent(i)
            if (adj.active && !adj.sameFraction(hex) && random.nextDouble() < power) adj.fraction = hex.fraction
        }
    }

    private fun giveDisadvantageToPlayer(index: Int, power: Double) {
        clearGenFlags()
        for (hex in active.toList()) {
            if (hex.genFlag || !hex.sameFraction(index)) continue
            val list = detectProvince(hex)
            for (h in list) h.genFlag = true
            // The original passes a negative power here, so this removes nothing. Kept for parity.
            val num = (power * list.size).toInt()
            repeat(maxOf(0, num)) {
                val excluded = findHexToExcludeFromProvince(list)
                list.remove(excluded)
                excluded.fraction = Rules.NEUTRAL_FRACTION
            }
        }
    }

    // ------------------------------------------------------------ archipelago

    private class Island(val center: Hex, val radius: Int, val kingdom: Int) {
        val hexes = ArrayList<Hex>()
    }

    /**
     * One island per kingdom plus a few smaller neutral ones, kept apart by open sea; nearest islands are linked by
     * shallows (water a bridge can be built on). Neutral islands get a special: treasure, fishing, lighthouse or ruin.
     */
    private fun generateArchipelago() {
        val (kingdomR, neutralR, neutrals) = when (game.config.levelSize) {
            LevelSize.SMALL -> Triple(2, 1, 2)
            LevelSize.MEDIUM -> Triple(3, 2, 3)
            LevelSize.BIG -> Triple(3, 2, 5)
            else -> Triple(4, 2, 6)
        }
        var islands: List<Island> = emptyList()
        for (attempt in 0 until 400) {
            deactivateHexes()
            val shrink = if (attempt > 200) 1 else 0
            islands = placeIslands(maxOf(1, kingdomR - shrink), maxOf(1, neutralR - shrink), neutrals, gap = if (attempt > 300) 2 else 3) ?: continue
            for (isl in islands) spawnIsland(isl.center, isl.radius + 1)
            cutOffHexesOutsideOfBounds()
            if (assignIslandHexes(islands) && islands.filter { it.kingdom >= 0 }.all { it.hexes.size >= 4 }) break
            islands = emptyList()
        }
        check(islands.isNotEmpty()) { "Archipelago generation failed" }
        markShallows(islands)
        addTrees()
        for (isl in islands.filter { it.kingdom >= 0 }) {
            for (h in isl.hexes) h.fraction = Rules.NEUTRAL_FRACTION
            val start = isl.hexes.minBy { field.distance(it, isl.center) }
            start.setFractionTracked(isl.kingdom)
            spawnProvince(start, 2)
            if (detectProvince(start).size < 2) {
                (0 until 6).map { start.adjacent(it) }.firstOrNull { it.active }?.let { it.fraction = isl.kingdom }
            }
        }
        placeSpecials(islands.filter { it.kingdom < 0 })
        field.nullHex.active = false
    }

    private fun placeIslands(kingdomR: Int, neutralR: Int, neutrals: Int, gap: Int): List<Island>? {
        val result = ArrayList<Island>()
        val wanted = (0 until game.fractionsQuantity).map { kingdomR to it } + (0 until neutrals).map { neutralR to -1 }
        for ((r, kingdom) in wanted) {
            var placed = false
            for (tries in 0 until 300) {
                val c = getRandomHexInsideBounds()
                if (result.any { field.distance(it.center, c) < it.radius + r + gap + 2 }) continue
                result.add(Island(c, r, kingdom))
                placed = true
                break
            }
            if (!placed && kingdom >= 0) return null
        }
        return if (result.size > game.fractionsQuantity) result else null
    }

    /** Splits the land into connected islands; false when two planned islands grew into one. */
    private fun assignIslandHexes(islands: List<Island>): Boolean {
        clearGenFlags()
        for (isl in islands) {
            isl.hexes.clear()
            val start = if (isl.center.active) isl.center else return false
            if (start.genFlag) return false
            val queue = ArrayDeque<Hex>()
            queue.add(start)
            start.genFlag = true
            while (queue.isNotEmpty()) {
                val h = queue.removeFirst()
                isl.hexes.add(h)
                for (d in 0 until 6) {
                    val n = h.adjacent(d)
                    if (n.active && !n.genFlag) {
                        n.genFlag = true
                        queue.add(n)
                    }
                }
            }
        }
        // stray land that belongs to no planned island is dropped
        for (h in active.toList()) if (!h.genFlag) deactivateHex(h)
        return true
    }

    /** Each island gets a shallow path (water, at most [Rules.MAX_SHALLOW_LENGTH] hexes) to its nearest neighbour. */
    private fun markShallows(islands: List<Island>) {
        for (row in field.cells) for (h in row) h.shallow = false
        val done = HashSet<Pair<Int, Int>>()
        for ((i, isl) in islands.withIndex()) {
            val j = islands.indices.filter { it != i }.minByOrNull { field.distance(islands[it].center, isl.center) } ?: continue
            val key = minOf(i, j) to maxOf(i, j)
            if (!done.add(key)) continue
            val path = waterPath(isl, islands[j]) ?: continue
            if (path.size <= Rules.MAX_SHALLOW_LENGTH) for (h in path) h.shallow = true
        }
    }

    /** Shortest run of water hexes leading from island [a] to island [b] (breadth first), or null. */
    private fun waterPath(a: Island, b: Island): List<Hex>? {
        val target = b.hexes.toHashSet()
        val prev = HashMap<Hex, Hex?>()
        val queue = ArrayDeque<Hex>()
        for (h in a.hexes) for (d in 0 until 6) {
            val n = h.adjacent(d)
            if (!n.active && !n.isNullHex && isHexInsideBounds(n) && n !in prev) {
                prev[n] = null
                queue.add(n)
            }
        }
        while (queue.isNotEmpty()) {
            val h = queue.removeFirst()
            for (d in 0 until 6) {
                val n = h.adjacent(d)
                if (n in target) {
                    val path = ArrayList<Hex>()
                    var c: Hex? = h
                    while (c != null) { path.add(c); c = prev[c] }
                    return path
                }
                if (n.active || n.isNullHex || !isHexInsideBounds(n) || n in prev) continue
                prev[n] = h
                queue.add(n)
            }
        }
        return null
    }

    private fun placeSpecials(neutral: List<Island>) {
        val kinds = listOf(Landmark.TREASURE, Landmark.FISHING, Landmark.LIGHTHOUSE, Landmark.RUIN).shuffled(random)
        for ((k, isl) in neutral.withIndex()) {
            val kind = kinds[k % kinds.size]
            if (kind == Landmark.FISHING) {
                for (h in isl.hexes) h.fishing = true
                continue
            }
            val spot = when (kind) {
                Landmark.LIGHTHOUSE -> isl.hexes.filter { it.isCoastal() }.maxByOrNull { field.distance(it, isl.center) } ?: isl.center
                else -> isl.hexes.minBy { field.distance(it, isl.center) }
            }
            if (spot.containsTree()) spot.objectInside = Obj.NONE
            spot.landmark = kind
        }
    }

    companion object {
        const val SMALL_PROVINCE_SIZE = 5
    }
}
