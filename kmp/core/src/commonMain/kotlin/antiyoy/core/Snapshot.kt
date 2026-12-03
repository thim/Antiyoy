package antiyoy.core

/** Full copy of the mutable match state, used for undo (replaces SnapshotManager/LevelSnapshot). */
class Snapshot private constructor(
    private val turn: Int,
    private val turnsMade: Int,
    private val hexStates: List<HexState>,
    private val provinceStates: List<ProvinceState>,
    private val seaBoats: List<SeaBoat> = emptyList(),
) {
    /** A boat out at sea (the sea is not among the hexes above). */
    private class SeaBoat(
        val i: Int, val j: Int, val fraction: Int, val strength: Int, val ready: Boolean,
        val cargoKind: Int, val cargoStrength: Int, val cargoTurns: Int, val homeI: Int, val homeJ: Int,
        val anchored: Boolean = false,
    )

    private class HexState(
        val i: Int, val j: Int, val fraction: Int, val obj: Int,
        val hasUnit: Boolean, val unitStrength: Int, val unitReady: Boolean, val blockTree: Boolean, val unitKind: UnitKind, val turnsLeft: Int,
        val landmark: Int = Landmark.NONE, val bridge: Boolean = false,
        val cargoKind: Int = -1, val cargoStrength: Int = 0, val cargoTurns: Int = -1,
    )

    private class ProvinceState(val hexes: List<Pair<Int, Int>>, val money: Int)

    internal fun restore(game: Game) {
        val field = game.field
        for (u in game.units) if (u.atSea) u.currentHex.unit = null
        game.units.clear()
        // bridges built after this snapshot go back to being shallows; the ones it has are rebuilt
        val bridges = hexStates.filter { it.bridge }.map { it.i to it.j }.toHashSet()
        for (row in field.cells) for (h in row) if (h.bridge && (h.index1 to h.index2) !in bridges) game.deactivateBridge(h)
        for (s in hexStates) {
            val hex = field[s.i, s.j]
            if (s.bridge && !hex.active) game.activateBridge(hex, s.fraction)
            hex.fraction = s.fraction
            hex.objectInside = s.obj
            hex.unit = null
            hex.blockToTreeFromExpanding = s.blockTree
            hex.landmark = s.landmark
            if (s.hasUnit) {
                game.putUnit(hex, s.unitStrength, s.unitReady, s.unitKind, s.turnsLeft)
                if (s.cargoKind >= 0) hex.unit?.let { u ->
                    u.cargoKind = UnitKind.entries[s.cargoKind]
                    u.cargoStrength = s.cargoStrength
                    u.cargoTurns = s.cargoTurns
                }
            }
        }
        for (b in seaBoats) {
            val hex = field[b.i, b.j]
            game.putUnit(hex, b.strength, b.ready, UnitKind.BOAT)
            hex.unit?.let { u ->
                u.seaFraction = b.fraction
                u.home = field.getHex(b.homeI, b.homeJ)
                u.anchored = b.anchored
                if (b.cargoKind >= 0) {
                    u.cargoKind = UnitKind.entries[b.cargoKind]
                    u.cargoStrength = b.cargoStrength
                    u.cargoTurns = b.cargoTurns
                }
            }
        }
        game.provinces.clear()
        for (p in provinceStates) {
            game.provinces.add(game.newProvince(p.hexes.map { field[it.first, it.second] }, p.money))
        }
        game.restoreInternals(turn, turnsMade)
    }

    internal fun landCells(): List<Pair<Int, Int>> = hexStates.map { it.i to it.j }
    internal fun bridgeCells(): Set<Pair<Int, Int>> = hexStates.filter { it.bridge }.map { it.i to it.j }.toSet()

    /** True when this snapshot describes exactly the active hexes of [game]'s map. */
    internal fun coversExactly(game: Game): Boolean {
        val active = game.field.activeHexes.filter { !it.bridge }.map { it.index1 to it.index2 }.toSet()
        val mine = hexStates.filter { !it.bridge }.map { it.i to it.j }.toSet()
        // built land (bridges over shallows, boats moored as land) may stand anywhere on the grid
        val bridgesOk = hexStates.filter { it.bridge }.all { game.field.getHex(it.i, it.j)?.isNullHex == false }
        val all = mine + hexStates.filter { it.bridge }.map { it.i to it.j }
        return mine == active && bridgesOk && provinceStates.all { p -> p.hexes.all { it in all } }
    }

    /** One line per section; numbers only, so it survives any storage. */
    internal fun encode(): String = buildString {
        append(turn).append(' ').append(turnsMade).append('\n')
        hexStates.joinTo(this, ";") {
            listOf(it.i, it.j, it.fraction, it.obj, if (it.hasUnit) 1 else 0, it.unitStrength, if (it.unitReady) 1 else 0,
                if (it.blockTree) 1 else 0, it.unitKind.ordinal, it.turnsLeft,
                it.landmark, if (it.bridge) 1 else 0, it.cargoKind, it.cargoStrength, it.cargoTurns).joinToString(",")
        }
        append('\n')
        provinceStates.joinTo(this, "|") { p -> "${p.money}:" + p.hexes.joinToString(",") { "${it.first}.${it.second}" } }
        if (seaBoats.isNotEmpty()) {
            append('\n')
            seaBoats.joinTo(this, ";") {
                listOf(it.i, it.j, it.fraction, it.strength, if (it.ready) 1 else 0, it.cargoKind, it.cargoStrength, it.cargoTurns, it.homeI, it.homeJ,
                    if (it.anchored) 1 else 0).joinToString(",")
            }
        }
    }

    companion object {
        internal fun decode(lines: List<String>): Snapshot {
            val (turn, made) = lines[0].trim().split(' ').map { it.toInt() }
            val hexes = lines[1].split(';').filter { it.isNotBlank() }.map { e ->
                val v = e.split(',').map { it.toInt() }
                HexState(
                    v[0], v[1], v[2], v[3], v[4] == 1, v[5], v[6] == 1, v[7] == 1, UnitKind.entries[v[8]], v[9],
                    v.getOrElse(10) { Landmark.NONE }, v.getOrElse(11) { 0 } == 1, v.getOrElse(12) { -1 }, v.getOrElse(13) { 0 }, v.getOrElse(14) { -1 },
                )
            }
            val provinces = lines.getOrElse(2) { "" }.split('|').filter { it.isNotBlank() }.map { p ->
                val (money, list) = p.split(':', limit = 2)
                ProvinceState(list.split(',').map { c -> c.split('.').let { it[0].toInt() to it[1].toInt() } }, money.toInt())
            }
            val sea = lines.getOrElse(3) { "" }.split(';').filter { it.isNotBlank() }.map { e ->
                val v = e.split(',').map { it.toInt() }
                SeaBoat(v[0], v[1], v[2], v[3], v[4] == 1, v[5], v[6], v[7], v[8], v[9], v.getOrElse(10) { 0 } == 1)
            }
            return Snapshot(turn, made, hexes, provinces, sea)
        }

        internal fun capture(game: Game): Snapshot {
            val hexes = game.field.activeHexes.map {
                HexState(
                    it.index1, it.index2, it.fraction, it.objectInside,
                    it.unit != null, it.unit?.strength ?: 0, it.unit?.isReadyToMove ?: false, it.blockToTreeFromExpanding,
                    it.unit?.kind ?: UnitKind.SOLDIER, it.unit?.turnsLeft ?: -1,
                    it.landmark, it.bridge, it.unit?.cargoKind?.ordinal ?: -1, it.unit?.cargoStrength ?: 0, it.unit?.cargoTurns ?: -1,
                )
            }
            val provinces = game.provinces.map { p ->
                ProvinceState(p.hexList.map { it.index1 to it.index2 }, p.money)
            }
            val sea = game.units.filter { it.atSea }.map { u ->
                SeaBoat(u.currentHex.index1, u.currentHex.index2, u.fraction, u.strength, u.isReadyToMove,
                    u.cargoKind?.ordinal ?: -1, u.cargoStrength, u.cargoTurns, u.home?.index1 ?: -1, u.home?.index2 ?: -1, u.anchored)
            }
            return Snapshot(game.turn, game.turnsMade, hexes, provinces, sea)
        }
    }
}
