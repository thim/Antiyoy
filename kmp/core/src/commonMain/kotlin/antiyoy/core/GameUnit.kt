package antiyoy.core

/**
 * What a unit is. Soldiers are the original peasant, spearman, baron and knight; the others are
 * port extensions (not in the original game).
 */
enum class UnitKind(val canConquer: Boolean, val canMerge: Boolean, val moveLimit: Int) {
    /** Peasant, spearman, baron and knight (strength 1..4), as in the original game. */
    SOLDIER(canConquer = true, canMerge = true, moveLimit = Rules.UNIT_MOVE_LIMIT),

    /** Strength 1, never conquers, adds defense around it. */
    ARCHER(canConquer = false, canMerge = false, moveLimit = Rules.UNIT_MOVE_LIMIT),

    /** Strength 1, walks up to 7 hexes; takes only neutral land (never a kingdom's). */
    SCOUT(canConquer = true, canMerge = false, moveLimit = Rules.SCOUT_MOVE_LIMIT),

    /** Strength 3, no upkeep, leaves after [Rules.MERCENARY_TURNS] turns. */
    MERCENARY(canConquer = true, canMerge = false, moveLimit = Rules.UNIT_MOVE_LIMIT),

    /** Strength 0, never conquers; once per turn converts an adjacent enemy unit of strength 1 (it changes side with its hex). */
    MONK(canConquer = false, canMerge = false, moveLimit = Rules.UNIT_MOVE_LIMIT),

    /**
     * Strength 0, never conquers, walks 2. Every other turn (a shot, then a turn reloading) it destroys an enemy unit, tower,
     * strong tower or wall 2 to 4 hexes away. It can't hit its neighbours, so anything next to it attacks it freely.
     */
    CATAPULT(canConquer = false, canMerge = false, moveLimit = Rules.CATAPULT_MOVE_LIMIT),

    /** Strength 1, never attacks; covers its hex and the neighbours of its color against catapult shots. */
    SHIELD(canConquer = false, canMerge = false, moveLimit = Rules.UNIT_MOVE_LIMIT),

    /**
     * Archipelago: strength 0, docked on the coast next to a port; never walks on land. Loaded with one unit, it sails
     * up to [Rules.BOAT_RANGE] sea hexes a turn and may stay at sea between turns. On touching any land it lands the
     * unit there (attacking or founding a colony) and goes back to its dock.
     */
    BOAT(canConquer = false, canMerge = false, moveLimit = 0),
}

/** A unit on the field. Port of gameplay.Unit, extended with [kind]. */
class GameUnit internal constructor(currentHex: Hex, var strength: Int, val kind: UnitKind = UnitKind.SOLDIER) {
    val canConquer get() = kind.canConquer
    val canMerge get() = kind.canMerge

    var currentHex: Hex = currentHex
        internal set
    var lastHex: Hex = currentHex
        internal set
    var isReadyToMove = false
        internal set

    /** Unit carried by a boat (not on the map while aboard): kind, strength, mercenary turns. */
    var cargoKind: UnitKind? = null
        internal set
    var cargoStrength = 0
        internal set
    var cargoTurns = -1
        internal set
    val hasCargo get() = cargoKind != null

    /** Turns a mercenary still stays, counting the current one; turns a catapult still reloads; -1 for every other unit. */
    var turnsLeft = -1
        internal set

    /** Incremented every time the unit moves, so views can animate the transition. */
    var moveCounter = 0
        internal set

    /** Boats at sea: the color they sail for (the sea has none) and the dock they left from. */
    var seaFraction = -1
        internal set
    var home: Hex? = null
        internal set

    /**
     * A boat that landed its unit where it had no land of its color around: it stays anchored next to that shore and
     * counts as a friend for the land it touches, so the beachhead doesn't starve. It sinks when no land of its color
     * is left next to it.
     */
    var anchored = false
        internal set
    val atSea get() = !currentHex.active

    val fraction get() = if (currentHex.active) currentHex.fraction else seaFraction

    override fun toString() = "[Unit: ${currentHex.index1} ${currentHex.index2} $kind $strength $isReadyToMove]"
}
