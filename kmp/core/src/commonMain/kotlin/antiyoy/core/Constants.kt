package antiyoy.core

/** Objects that can sit on a hex (port of yio.tro.antiyoy.gameplay.Obj). */
object Obj {
    const val NONE = 0
    const val PINE = 1
    const val PALM = 2
    const val TOWN = 3
    const val TOWER = 4
    const val GRAVE = 5
    const val FARM = 6
    const val STRONG_TOWER = 7

    /** Defends only its own hex (port extension, not in the original game). */
    const val WALL = 8

    /** Archipelago mode: lets the province hire boats on the coast next to it. */
    const val PORT = 9
}

/** Archipelago specials, stored per hex and never destroyed (they live under whatever stands on the hex). */
object Landmark {
    const val NONE = 0
    const val TREASURE = 1
    const val LIGHTHOUSE = 2
    const val RUIN = 3

    /** Only used while generating: a fishing island marks all its hexes with [Hex.fishing] instead. */
    const val FISHING = 4
}

/** Constants of the "generic" (Antiyoy) ruleset, port of GameRules. */
object Rules {
    const val MAX_FRACTIONS_QUANTITY = 11
    const val NEUTRAL_FRACTION = 7
    const val UNIT_MOVE_LIMIT = 4

    const val PRICE_UNIT = 10
    const val PRICE_TOWER = 15
    const val PRICE_FARM = 12
    const val PRICE_STRONG_TOWER = 35
    const val PRICE_TREE = 10
    const val PRICE_WALL = 8
    const val PRICE_ARCHER = 15
    const val PRICE_SCOUT = 15
    const val PRICE_MERCENARY = 25
    const val PRICE_MONK = 15
    const val PRICE_CATAPULT = 30
    const val PRICE_SHIELD = 15
    const val PRICE_PORT = 15
    const val PRICE_BRIDGE = 20
    const val PRICE_BOAT = 15

    const val FARM_INCOME = 4
    const val TREE_CUT_REWARD = 3

    const val TAX_TOWER = 1
    const val TAX_STRONG_TOWER = 6
    val TAX_UNIT = intArrayOf(0, 2, 6, 18, 36)
    const val TAX_ARCHER = 1
    const val TAX_SCOUT = 2
    const val TAX_MERCENARY = 0
    const val TAX_MONK = 2
    const val TAX_CATAPULT = 6
    const val TAX_SHIELD = 2
    const val TAX_PORT = 1
    const val TAX_BOAT = 2

    const val SCOUT_STRENGTH = 1
    const val SCOUT_MOVE_LIMIT = 7
    const val MERCENARY_STRENGTH = 3

    /** Monks never fight: any enemy unit takes their hex. */
    const val MONK_STRENGTH = 0

    /** Strength of the enemy units a monk can convert. */
    const val MONK_CONVERTS_STRENGTH = 1

    /** Catapult: no strength of its own, slow, and shoots only at range: neighbours are its blind spot. */
    const val CATAPULT_STRENGTH = 0
    const val CATAPULT_MOVE_LIMIT = 2
    const val CATAPULT_MIN_RANGE = 2
    const val CATAPULT_MAX_RANGE = 4

    /** Turns a catapult waits after a shot: it fires every other turn. */
    const val CATAPULT_RELOAD = 2

    /** Shield bearer: strength 1, never attacks; its hex and its neighbours of its color are safe from catapults. */
    const val SHIELD_STRENGTH = 1

    /** Archipelago: boats sail this many water hexes; shallows are water runs this short between islands. */
    /** Sea hexes a boat sails per turn. */
    const val BOAT_RANGE = 6
    const val MAX_SHALLOW_LENGTH = 4

    /** Gold a landing brings along to found a colony on a new island (taken from the boat's province). */
    const val COLONY_MONEY = 10
    const val TREASURE_GOLD = 20
    const val FISH_INCOME = 1
    const val PORT_SIGHT = 3
    const val LIGHTHOUSE_SIGHT = 6

    /** A mercenary fights during the turn it is hired and the next two, then leaves. */
    const val MERCENARY_TURNS = 3

    /** Taking an enemy castle takes this share of that province's money (port extension). */
    const val PLUNDER_DIVISOR = 2

    /** Seasons (port extension): every [SEASON_LENGTH] rounds the last [WINTER_LENGTH] are winter. */
    const val SEASON_LENGTH = 8
    const val WINTER_LENGTH = 2

    /**
     * New rules, against runaway leaders: a kingdom holding more than this share of the land is an empire. Its hexes
     * beyond the share yield only [EMPIRE_EXCESS_YIELD] gold each, and the AIs gang up on it.
     */
    const val EMPIRE_SHARE = 0.4
    const val EMPIRE_EXCESS_YIELD = 0.5

    /** How much an empire's hex weighs more for the other AIs choosing what to attack. */
    const val COALITION_ALLURE = 6

    /** Chance per round that a free coastal hex next to a palm grows one; lower on islands, where nearly all is coast. */
    const val PALM_CHANCE = 0.3
    const val ARCHIPELAGO_PALM_CHANCE = 0.1

    /** Archipelago: an island whose land is more than this share forest stops growing new trees (graves still turn). */
    const val ISLAND_TREE_CAP = 1.0 / 3

    /** In winter a farm yields half of [FARM_INCOME] on top of the hex's 1. */
    const val WINTER_FARM_INCOME = FARM_INCOME / 2

    /** Defense a wall gives to its own hex. */
    const val WALL_DEFENSE = 2

    /** Extra defense an archer adds to its hex and the same-colored neighbours (does not stack). */
    const val ARCHER_DEFENSE_BONUS = 1

    const val DEFAULT_PROVINCE_MONEY = 10

    /** Maximum number of colors supported by the generic map generator balance table. */
    const val MAX_PLAYABLE_FRACTIONS = 7
}

object LevelSize {
    const val SMALL = 1
    const val MEDIUM = 2
    const val BIG = 4
    const val HUGE = 9
    val ALL = intArrayOf(SMALL, MEDIUM, BIG, HUGE)
}

object Difficulty {
    const val EASY = 0
    const val NORMAL = 1
    const val HARD = 2
    const val EXPERT = 3
    const val BALANCER = 4
}

/**
 * The original game derived all field geometry from the phone screen size.
 * We keep a fixed virtual portrait screen so that map generation behaves the same way.
 */
object VirtualScreen {
    const val WIDTH = 720f
    const val HEIGHT = 1280f
}
