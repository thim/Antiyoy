package antiyoy.core

/**
 * Fog of war, as in the original game: every hex of a kingdom lights the hexes around it, further for what
 * stands on it — 1 for bare land, 2 for a unit, 3 for a tower, 4 for the castle, 5 for a strong tower.
 * Distance is counted on the grid, over water too.
 */
object Fog {
    const val LAND = 1
    const val UNIT = 2
    const val TOWER = 3
    const val CASTLE = 4
    const val STRONG_TOWER = 5

    fun sightOf(hex: Hex): Int {
        val base = when {
            hex.unit != null -> UNIT
            hex.objectInside == Obj.TOWER -> TOWER
            hex.objectInside == Obj.TOWN -> CASTLE
            hex.objectInside == Obj.STRONG_TOWER -> STRONG_TOWER
            hex.objectInside == Obj.PORT -> Rules.PORT_SIGHT
            else -> LAND
        }
        return if (hex.landmark == Landmark.LIGHTHOUSE) maxOf(base, Rules.LIGHTHOUSE_SIGHT) else base
    }
}

/**
 * Hexes [viewer] can see, sea included (so islands out of sight stay hidden): around its own land. When fog is off or it
 * owns nothing, all the land.
 */
fun Game.visibleHexes(viewer: Int): Set<Hex> {
    val own = field.activeHexes.filter { it.fraction == viewer } + units.filter { it.atSea && it.fraction == viewer }.map { it.currentHex }
    if (!config.fogOfWar || own.isEmpty()) return field.activeHexes.toHashSet()
    val seen = HashSet<Hex>()
    for (h in own) {
        val r = Fog.sightOf(h)
        for (dq in -r..r) {
            for (dr in maxOf(-r, -dq - r)..minOf(r, -dq + r)) {
                val t = field.getHex(h.index1 + dq, h.index2 + dr) ?: continue
                seen.add(t)
            }
        }
    }
    return seen
}
