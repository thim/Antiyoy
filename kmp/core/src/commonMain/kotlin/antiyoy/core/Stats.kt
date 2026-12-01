package antiyoy.core

/** Consolidated numbers of one kingdom, for the summary screen. */
data class KingdomStats(
    val fraction: Int,
    /** Hexes owned (provinces of 2+ hexes and lone hexes alike). */
    val hexes: Int,
    val provinces: Int,
    /** Units of any kind. */
    val units: Int,
    /** Sum of the strength of the units that can conquer (soldiers, scouts, mercenaries). */
    val attack: Int,
    /** Strongest single attacker (0 when none). */
    val strongestAttacker: Int,
    /** Average defense of the kingdom's hexes, as the game computes it per hex (0 when it owns none). */
    val averageDefense: Double,
    /** Hexes with defense 2 or more (towers, walls, barons and up nearby). */
    val protectedHexes: Int,
    /** Towers, strong towers and walls. */
    val fortifications: Int,
    /** Gold in all provinces. */
    val money: Int,
    /** Gold earned per turn before upkeep. */
    val income: Int,
    /** Upkeep paid per turn. */
    val upkeep: Int,
) {
    /** Net gold per turn. */
    val profit get() = income - upkeep
    val alive get() = hexes > 0
}

fun Game.kingdomStats(fraction: Int): KingdomStats {
    val owned = field.activeHexes.filter { it.fraction == fraction }
    val provs = provinces.filter { it.fraction == fraction }
    val units = owned.mapNotNull { it.unit }
    val attackers = units.filter { it.canConquer }
    val defenses = owned.map { it.getDefenseNumber(null) }
    return KingdomStats(
        fraction = fraction,
        hexes = owned.size,
        provinces = provs.size,
        units = units.size,
        attack = attackers.sumOf { it.strength },
        strongestAttacker = attackers.maxOfOrNull { it.strength } ?: 0,
        averageDefense = if (owned.isEmpty()) 0.0 else defenses.sum().toDouble() / owned.size,
        protectedHexes = defenses.count { it >= 2 },
        fortifications = owned.count { it.objectInside == Obj.TOWER || it.objectInside == Obj.STRONG_TOWER || it.objectInside == Obj.WALL },
        money = provs.sumOf { it.money },
        income = provs.sumOf { it.income },
        upkeep = provs.sumOf { it.taxes },
    )
}

/** Every kingdom of the match, in turn order. */
fun Game.allKingdomStats(): List<KingdomStats> = (0 until fractionsQuantity).map { kingdomStats(it) }
