package antiyoy.core

/** Full copy of the mutable match state, used for undo (replaces SnapshotManager/LevelSnapshot). */
class Snapshot private constructor(
    private val turn: Int,
    private val turnsMade: Int,
    private val hexStates: List<HexState>,
    private val provinceStates: List<ProvinceState>,
) {
    private class HexState(
        val i: Int, val j: Int, val fraction: Int, val obj: Int,
        val hasUnit: Boolean, val unitStrength: Int, val unitReady: Boolean, val blockTree: Boolean, val unitKind: UnitKind, val turnsLeft: Int,
    )

    private class ProvinceState(val hexes: List<Pair<Int, Int>>, val money: Int)

    internal fun restore(game: Game) {
        val field = game.field
        game.units.clear()
        for (s in hexStates) {
            val hex = field[s.i, s.j]
            hex.fraction = s.fraction
            hex.objectInside = s.obj
            hex.unit = null
            hex.blockToTreeFromExpanding = s.blockTree
            if (s.hasUnit) game.putUnit(hex, s.unitStrength, s.unitReady, s.unitKind, s.turnsLeft)
        }
        game.provinces.clear()
        for (p in provinceStates) {
            game.provinces.add(game.newProvince(p.hexes.map { field[it.first, it.second] }, p.money))
        }
        game.restoreInternals(turn, turnsMade)
    }

    /** True when this snapshot describes exactly the active hexes of [game]'s map. */
    internal fun coversExactly(game: Game): Boolean {
        val active = game.field.activeHexes.map { it.index1 to it.index2 }.toSet()
        return hexStates.size == active.size && hexStates.all { (it.i to it.j) in active } &&
            provinceStates.all { p -> p.hexes.all { it in active } }
    }

    /** One line per section; numbers only, so it survives any storage. */
    internal fun encode(): String = buildString {
        append(turn).append(' ').append(turnsMade).append('\n')
        hexStates.joinTo(this, ";") {
            listOf(it.i, it.j, it.fraction, it.obj, if (it.hasUnit) 1 else 0, it.unitStrength, if (it.unitReady) 1 else 0,
                if (it.blockTree) 1 else 0, it.unitKind.ordinal, it.turnsLeft).joinToString(",")
        }
        append('\n')
        provinceStates.joinTo(this, "|") { p -> "${p.money}:" + p.hexes.joinToString(",") { "${it.first}.${it.second}" } }
    }

    companion object {
        internal fun decode(lines: List<String>): Snapshot {
            val (turn, made) = lines[0].trim().split(' ').map { it.toInt() }
            val hexes = lines[1].split(';').filter { it.isNotBlank() }.map { e ->
                val v = e.split(',').map { it.toInt() }
                HexState(v[0], v[1], v[2], v[3], v[4] == 1, v[5], v[6] == 1, v[7] == 1, UnitKind.entries[v[8]], v[9])
            }
            val provinces = lines.getOrElse(2) { "" }.split('|').filter { it.isNotBlank() }.map { p ->
                val (money, list) = p.split(':', limit = 2)
                ProvinceState(list.split(',').map { c -> c.split('.').let { it[0].toInt() to it[1].toInt() } }, money.toInt())
            }
            return Snapshot(turn, made, hexes, provinces)
        }

        internal fun capture(game: Game): Snapshot {
            val hexes = game.field.activeHexes.map {
                HexState(
                    it.index1, it.index2, it.fraction, it.objectInside,
                    it.unit != null, it.unit?.strength ?: 0, it.unit?.isReadyToMove ?: false, it.blockToTreeFromExpanding,
                    it.unit?.kind ?: UnitKind.SOLDIER, it.unit?.turnsLeft ?: -1,
                )
            }
            val provinces = game.provinces.map { p ->
                ProvinceState(p.hexList.map { it.index1 to it.index2 }, p.money)
            }
            return Snapshot(game.turn, game.turnsMade, hexes, provinces)
        }
    }
}
