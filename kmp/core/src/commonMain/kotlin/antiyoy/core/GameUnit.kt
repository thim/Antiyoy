package antiyoy.core

enum class UnitKind {
    /** Peasant, spearman, baron and knight (strength 1..4), as in the original game. */
    SOLDIER,

    /** Port extension: strength 1, never conquers or merges, adds defense around it. */
    ARCHER,
}

/** A unit on the field. Port of gameplay.Unit, extended with [kind]. */
class GameUnit internal constructor(currentHex: Hex, var strength: Int, val kind: UnitKind = UnitKind.SOLDIER) {
    val canConquer get() = kind == UnitKind.SOLDIER
    val canMerge get() = kind == UnitKind.SOLDIER

    var currentHex: Hex = currentHex
        internal set
    var lastHex: Hex = currentHex
        internal set
    var isReadyToMove = false
        internal set

    /** Incremented every time the unit moves, so views can animate the transition. */
    var moveCounter = 0
        internal set

    val fraction get() = currentHex.fraction

    override fun toString() = "[Unit: ${currentHex.index1} ${currentHex.index2} $kind $strength $isReadyToMove]"
}
