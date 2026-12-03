package antiyoy.core

import antiyoy.core.ai.ArtificialIntelligence
import antiyoy.core.ai.createAi
import kotlin.random.Random

data class GameConfig(
    /** Number of colors on the map (2..7). */
    val fractionsQuantity: Int = 5,
    /** How many of the first fractions are controlled by humans (hotseat). 0 = AI only. */
    val playersNumber: Int = 1,
    val difficulty: Int = Difficulty.NORMAL,
    val levelSize: Int = LevelSize.MEDIUM,
    val seed: Long = 0L,
    /** Overrides how many provinces each fraction gets at start (0 = by level size). */
    val genProvinces: Int = 0,
    /** Port extensions (wall, archer, scout, mercenary, monk) on; off = the original rules. The AI follows it too. */
    val newPieces: Boolean = true,
    /** Capital plunder and winter (port extensions). Off in classic mode. */
    val newRules: Boolean = newPieces,
    /** Fog of war: each player sees only around their own land (as in the original game's option). */
    val fogOfWar: Boolean = false,
    /** Archipelago map: one island per kingdom, neutral special islands, sea crossed by bridges and boats. */
    val archipelago: Boolean = false,
    /** The map was drawn in the editor: saves keep which hexes are land instead of regenerating them from the seed. */
    val customMap: Boolean = false,
) {
    init {
        require(fractionsQuantity in 2..Rules.MAX_PLAYABLE_FRACTIONS) { "fractionsQuantity must be 2..${Rules.MAX_PLAYABLE_FRACTIONS}" }
        require(playersNumber in 0..fractionsQuantity)
    }
}

/** Events the view layer can use for sounds and effects. */
interface GameListener {
    fun onUnitMoved(unit: GameUnit, from: Hex, to: Hex, attack: Boolean) {}
    fun onBuilt(hex: Hex, what: Int) {}
    fun onUnitBuilt(hex: Hex, strength: Int, attack: Boolean) {}
    fun onTurnStarted(fraction: Int) {}
    fun onGameEnded(winner: Int) {}

    /** [amount] gold went from the castle's province to the attacker that took [hex]. */
    fun onCapitalPlundered(hex: Hex, amount: Int, victim: Int) {}

    /** A treasure on [hex] paid [amount] gold to whoever took it. */
    fun onTreasureFound(hex: Hex, amount: Int) {}

    /** A boat on [from] landed its cargo on [target]. */
    fun onLanding(from: Hex, target: Hex) {}

    /** A catapult on [from] hit [target]. */
    fun onCatapultShot(from: Hex, target: Hex) {}
}

/**
 * Rules and state of one match: the logical part of FieldManager, GameController and RulesetGeneric.
 * Pure Kotlin, no rendering — shared by every platform.
 */
class Game(val config: GameConfig) {
    val field = Field()
    val provinces = ArrayList<Province>()
    val units = ArrayList<GameUnit>()

    /** General purpose random (gameController.random). */
    val random = Random(config.seed)

    /** Random used by map generation and capital placement (gameController.predictableRandom). */
    internal var predictableRandom = Random(config.seed * 31 + 7)

    val fractionsQuantity get() = config.fractionsQuantity
    val playersNumber get() = config.playersNumber

    var turn = 0
        private set
    var turnsMade = 0
        private set
    var winner = -1
        private set
    val isGameOver get() = winner >= 0

    var listener: GameListener? = null

    /** Bumped on every state change; views redraw when it changes. */
    var version = 0
        private set

    val boundWidth: Float
    val boundHeight: Float

    private val ais: MutableList<ArtificialIntelligence>

    init {
        val w = VirtualScreen.WIDTH
        val h = VirtualScreen.HEIGHT
        when (config.levelSize) {
            LevelSize.SMALL -> { boundWidth = w; boundHeight = h }
            LevelSize.MEDIUM -> { boundWidth = 2 * w; boundHeight = h }
            LevelSize.BIG -> { boundWidth = 2 * w; boundHeight = 2 * h }
            LevelSize.HUGE -> { boundWidth = 3 * w; boundHeight = 3 * h }
            else -> error("Unknown level size ${config.levelSize}")
        }
        ais = (0 until fractionsQuantity).map { createAi(this, it, config.difficulty, config.newPieces) }.toMutableList()
    }

    fun notifyChanged() {
        // a beachhead lost during a move takes its anchored boat with it
        if (units.any { it.anchored }) sinkStrandedAnchors()
        version++
    }

    // ---------------------------------------------------------------- creation

    fun generate() {
        MapGeneratorGeneric(this, predictableRandom).generateMap()
        detectProvinces()
        detectNeutralLands()
        takeAwaySomeMoneyToAchieveBalance()
        onEndCreation()
    }

    private fun onEndCreation() {
        for (row in field.cells) for (hex in row) {
            hex.canContainObjects = isPointInsideLevelBoundsHorizontally(hex.x)
        }
        turn = 0
        prepareCertainUnitsToMove()
        notifyChanged()
    }

    private fun isPointInsideLevelBoundsHorizontally(x: Float): Boolean {
        if (x < field.fieldPosX + field.hexSize / 2) return false
        if (x > field.fieldPosX + boundWidth) return false
        return true
    }

    private fun detectNeutralLands() {
        for (h in field.activeHexes) h.genFlag = false
        for (p in provinces) for (h in p.hexList) h.genFlag = true
        for (h in field.activeHexes) if (!h.genFlag) h.setFractionTracked(Rules.NEUTRAL_FRACTION)
    }

    private fun takeAwaySomeMoneyToAchieveBalance() {
        for (p in provinces) {
            if (p.fraction == 0) continue // first player is not getting income at first turn
            p.money -= p.income - p.taxes
        }
    }

    // ---------------------------------------------------------------- custom maps (editor)

    /** Where the editor may draw: the area the generator also keeps its land in. */
    fun isEditable(hex: Hex): Boolean {
        val w = VirtualScreen.WIDTH
        val h = VirtualScreen.HEIGHT
        return hex.x > 0.1f * w && hex.x < boundWidth - 0.1f * w && hex.y > 0.15f * h && hex.y < boundHeight - 0.1f * h
    }

    /** Replaces the map with [land] (bridges among them), [shallows] and [fishing]; everything else is open sea. */
    internal fun applyLayout(land: Collection<Pair<Int, Int>>, bridges: Set<Pair<Int, Int>>, shallows: Set<Pair<Int, Int>>, fishing: Set<Pair<Int, Int>>) {
        units.clear()
        provinces.clear()
        field.activeHexes.clear()
        val landSet = land.toHashSet()
        for (row in field.cells) for (hex in row) {
            val key = hex.index1 to hex.index2
            hex.active = key in landSet
            hex.bridge = key in bridges
            hex.shallow = key in shallows
            hex.fishing = key in fishing
            hex.unit = null
            hex.objectInside = Obj.NONE
            hex.landmark = Landmark.NONE
            hex.fraction = Rules.NEUTRAL_FRACTION
            hex.previousFraction = Rules.NEUTRAL_FRACTION
            hex.canContainObjects = isPointInsideLevelBoundsHorizontally(hex.x)
            if (hex.active) field.activeHexes.add(hex)
        }
    }

    /** An empty sea of the config's size, for the editor's "blank map". */
    internal fun clearMap() = applyLayout(emptyList(), emptySet(), emptySet(), emptySet())

    /** Province list for the editor: every connected group of 2+ hexes of one color; capitals are not forced. */
    internal fun detectProvincesKeepingCapitals() {
        val money = provinces.associate { p -> p.hexList.first() to p.money }
        provinces.clear()
        unFlag(field.activeHexes)
        for (hex in field.activeHexes) {
            if (hex.isNeutral || hex.flag) continue
            val group = propagate(hex)
            if (group.size >= 2) addProvince(Province(this, group).also { p -> p.money = group.firstNotNullOfOrNull { money[it] } ?: Rules.DEFAULT_PROVINCE_MONEY })
        }
        notifyChanged()
    }

    /**
     * Turns an edited map into a match start: one castle per province (placed when missing, extras removed), lone hexes
     * and buildings outside kingdoms go neutral, units of the first player are ready.
     */
    internal fun prepareCustomStart() {
        detectProvincesKeepingCapitals()
        for (p in provinces) {
            val towns = p.hexList.filter { it.objectInside == Obj.TOWN }
            for (t in towns.drop(1)) t.objectInside = Obj.NONE
        }
        for (p in provinces) if (!p.hasCapital()) p.placeCapitalInRandomPlace(predictableRandom)
        for (p in provinces) p.money = Rules.DEFAULT_PROVINCE_MONEY
        detectNeutralLands()
        for (hex in field.activeHexes) {
            if (!hex.isNeutral) continue
            hex.unit?.let { units.remove(it); hex.unit = null }
            if (hex.containsBuilding()) hex.objectInside = Obj.NONE
        }
        for (u in units) u.isReadyToMove = false
        onEndCreation()
    }

    internal fun detectProvinces() {
        provinces.clear()
        unFlag(field.activeHexes)
        for (hex in field.activeHexes) {
            if (hex.isNeutral || hex.flag) continue
            val group = propagate(hex)
            if (group.size >= 2) addProvince(Province(this, group))
        }
        for (p in provinces) if (!p.hasCapital()) p.placeCapitalInRandomPlace(predictableRandom)
    }

    private fun propagate(start: Hex): ArrayList<Hex> {
        val result = ArrayList<Hex>()
        val queue = ArrayDeque<Hex>()
        queue.add(start)
        start.flag = true
        while (queue.isNotEmpty()) {
            val h = queue.removeFirst()
            result.add(h)
            for (dir in 0 until 6) {
                val adj = h.adjacent(dir)
                if (!adj.active || !adj.sameFraction(h) || adj.flag) continue
                queue.add(adj)
                adj.flag = true
            }
        }
        return result
    }

    internal fun unFlag(list: List<Hex>) {
        for (i in list.indices.reversed()) {
            list[i].flag = false
            list[i].inMoveZone = false
        }
    }

    // ---------------------------------------------------------------- ruleset (generic)

    // ---------------------------------------------------------------- empires (new rules)

    private var empireVersion = -1
    private var landByFraction = IntArray(0)
    private var empireId = -1

    private fun updateEmpire() {
        if (empireVersion == version && landByFraction.size == fractionsQuantity) return
        empireVersion = version
        val land = IntArray(fractionsQuantity)
        for (h in field.activeHexes) if (!h.isNeutral && h.fraction in land.indices) land[h.fraction]++
        landByFraction = land
        val leader = land.indices.maxByOrNull { land[it] } ?: -1
        empireId = if (config.newRules && leader >= 0 && land[leader] > Rules.EMPIRE_SHARE * field.activeHexes.size) leader else -1
    }

    /** The kingdom holding more than [Rules.EMPIRE_SHARE] of the land, or -1 (always -1 with classic rules). */
    val empire: Int
        get() {
            updateEmpire()
            return empireId
        }

    /**
     * Gold an empire's [province] loses: hexes beyond the empire share yield [Rules.EMPIRE_EXCESS_YIELD], the loss
     * spread over its provinces by size.
     */
    fun empireCut(province: Province): Int {
        if (province.fraction != empire) return 0
        val held = landByFraction[province.fraction]
        val excess = held - Rules.EMPIRE_SHARE * field.activeHexes.size
        if (excess <= 0) return 0
        val loss = excess * (1 - Rules.EMPIRE_EXCESS_YIELD)
        return (loss * province.hexList.size / held).toInt()
    }

    fun getHexIncome(hex: Hex): Int {
        if (hex.containsTree()) return 0
        if (hex.objectInside == Obj.FARM) return 1 + if (isWinter) Rules.WINTER_FARM_INCOME else Rules.FARM_INCOME
        return 1
    }

    /** Winter: farms yield half and trees don't spread. Derived from the round, so saves need nothing extra. */
    val isWinter: Boolean
        get() = config.newRules && turnsMade % Rules.SEASON_LENGTH >= Rules.SEASON_LENGTH - Rules.WINTER_LENGTH

    /** Rounds until the next winter starts (0 while it is winter). */
    val roundsUntilWinter: Int
        get() = if (isWinter) 0 else Rules.SEASON_LENGTH - Rules.WINTER_LENGTH - turnsMade % Rules.SEASON_LENGTH

    /** Rounds of winter left, counting the current one (0 when it isn't winter). */
    val winterRoundsLeft: Int
        get() = if (isWinter) Rules.SEASON_LENGTH - turnsMade % Rules.SEASON_LENGTH else 0

    /**
     * Taking an enemy castle loots half of that province's money into the attacker's province. Call before the hex
     * changes hands (the castle is still there).
     */
    private fun plunderIfCapital(target: Hex, attacker: Province) {
        if (!config.newRules || target.objectInside != Obj.TOWN || target.isNeutral || target.sameFraction(attacker)) return
        val victim = getProvinceByHex(target) ?: return
        val loot = maxOf(0, victim.money) / Rules.PLUNDER_DIVISOR
        if (loot <= 0) return
        victim.money -= loot
        attacker.money += loot
        listener?.onCapitalPlundered(target, loot, victim.fraction)
    }

    fun getHexTax(hex: Hex): Int {
        hex.unit?.let { u ->
            val cargo = u.cargoKind?.let { unitTax(it, u.cargoStrength) } ?: 0
            return unitTax(u.kind, u.strength) + cargo
        }
        if (hex.objectInside == Obj.PORT) return Rules.TAX_PORT
        if (hex.objectInside == Obj.TOWER) return Rules.TAX_TOWER
        if (hex.objectInside == Obj.STRONG_TOWER) return Rules.TAX_STRONG_TOWER
        return 0
    }

    fun getUnitTax(strength: Int) = Rules.TAX_UNIT[strength.coerceIn(1, 4)]

    fun unitTax(kind: UnitKind, strength: Int) = when (kind) {
        UnitKind.SOLDIER -> getUnitTax(strength)
        UnitKind.ARCHER -> Rules.TAX_ARCHER
        UnitKind.SCOUT -> Rules.TAX_SCOUT
        UnitKind.MERCENARY -> Rules.TAX_MERCENARY
        UnitKind.MONK -> Rules.TAX_MONK
        UnitKind.CATAPULT -> Rules.TAX_CATAPULT
        UnitKind.SHIELD -> Rules.TAX_SHIELD
        UnitKind.BOAT -> Rules.TAX_BOAT
    }

    fun unitPrice(kind: UnitKind, strength: Int) = when (kind) {
        UnitKind.SOLDIER -> Rules.PRICE_UNIT * strength
        UnitKind.ARCHER -> Rules.PRICE_ARCHER
        UnitKind.SCOUT -> Rules.PRICE_SCOUT
        UnitKind.MERCENARY -> Rules.PRICE_MERCENARY
        UnitKind.MONK -> Rules.PRICE_MONK
        UnitKind.CATAPULT -> Rules.PRICE_CATAPULT
        UnitKind.SHIELD -> Rules.PRICE_SHIELD
        UnitKind.BOAT -> Rules.PRICE_BOAT
    }

    /** Strength a unit of [kind] is hired with (soldiers choose theirs). */
    fun unitStrength(kind: UnitKind, soldierStrength: Int) = when (kind) {
        UnitKind.SOLDIER -> soldierStrength
        UnitKind.ARCHER -> 1
        UnitKind.SCOUT -> Rules.SCOUT_STRENGTH
        UnitKind.MERCENARY -> Rules.MERCENARY_STRENGTH
        UnitKind.MONK -> Rules.MONK_STRENGTH
        UnitKind.CATAPULT -> Rules.CATAPULT_STRENGTH
        UnitKind.SHIELD -> Rules.SHIELD_STRENGTH
        UnitKind.BOAT -> 0
    }

    fun canUnitAttackHex(unitStrength: Int, hex: Hex): Boolean {
        if (unitStrength == 4) return true
        return unitStrength > hex.getDefenseNumber()
    }

    fun canMergeUnits(strength1: Int, strength2: Int) = strength1 + strength2 <= 4

    fun canMergeUnits(a: GameUnit, b: GameUnit) = a.canMerge && b.canMerge && canMergeUnits(a.strength, b.strength)

    private fun canSpawnPineOnHex(hex: Hex) =
        hex.isFree() && hex.howManyTreesNearby() >= 2 && hex.hasPineReadyToExpandNearby() && random.nextDouble() < 0.2

    private fun canSpawnPalmOnHex(hex: Hex) =
        hex.isFree() && hex.isNearWater() && hex.hasPalmReadyToExpandNearby() &&
            random.nextDouble() < if (config.archipelago) Rules.ARCHIPELAGO_PALM_CHANCE else Rules.PALM_CHANCE

    private fun rewardForTree(hex: Hex) {
        if (!hex.containsTree()) return
        getProvinceByHex(hex)?.let { it.money += Rules.TREE_CUT_REWARD }
    }

    // ---------------------------------------------------------------- queries

    fun isPlayerTurn(t: Int = turn) = t < playersNumber
    fun isCurrentTurn(fraction: Int) = turn == fraction

    fun getProvinceByHex(hex: Hex): Province? = provinces.firstOrNull { it.containsHex(hex) }

    fun numberOfProvincesWithFraction(fraction: Int) = provinces.count { it.fraction == fraction }

    fun detectMoveZone(startHex: Hex, strength: Int, moveLimit: Int = 9001, canAttack: Boolean = true): ArrayList<Hex> =
        MoveZoneDetection.detect(this, startHex, strength, moveLimit, canAttack)

    /** Where [unit] can go this turn (archers stay inside their own territory). */
    fun detectMoveZone(unit: GameUnit, moveLimit: Int = unit.kind.moveLimit): ArrayList<Hex> {
        val zone = detectMoveZone(unit.currentHex, unit.strength, moveLimit, unit.canConquer)
        if (unit.kind == UnitKind.SCOUT) dropKingdomHexes(zone, unit.fraction)
        return zone
    }

    /** Scouts take only neutral land: other kingdoms' hexes leave the zone. */
    internal fun dropKingdomHexes(zone: ArrayList<Hex>, fraction: Int) {
        zone.removeAll { h -> (!h.isNeutral && h.fraction != fraction).also { if (it) h.inMoveZone = false } }
    }

    fun hexCountByFraction(): IntArray {
        val counts = IntArray(fractionsQuantity)
        for (h in field.activeHexes) {
            if (h.isNeutral) continue
            if (h.isInProvince() && h.fraction in counts.indices) counts[h.fraction]++
        }
        return counts
    }

    fun isThereOnlyOneKingdomOnMap(): Boolean {
        var fraction = -1
        for (p in provinces) {
            if (p.hexList[0].isNeutral) continue
            if (fraction == -1) {
                fraction = p.fraction
                continue
            }
            if (p.fraction != fraction) return false
        }
        return true
    }

    // ---------------------------------------------------------------- field mutation

    internal fun addSolidObject(hex: Hex, type: Int) {
        if (!hex.active) return
        if (hex.objectInside == type) return
        if (!hex.canContainObjects) return
        if (hex.containsObject()) cleanOutHex(hex)
        hex.objectInside = type
    }

    internal fun cleanOutHex(hex: Hex) {
        hex.unit?.let { units.remove(it) }
        hex.unit = null
        hex.objectInside = Obj.NONE
    }

    internal fun spawnTree(hex: Hex) {
        if (!hex.active) return
        addSolidObject(hex, if (hex.isNearWater()) Obj.PALM else Obj.PINE)
    }

    private fun destroyBuildingsOnHex(hex: Hex) {
        val hadHouse = hex.objectInside == Obj.TOWN
        if (hex.containsBuilding()) cleanOutHex(hex)
        if (hadHouse) spawnTree(hex)
    }

    private fun killUnitByStarvation(hex: Hex) {
        cleanOutHex(hex)
        addSolidObject(hex, Obj.GRAVE)
    }

    private fun spawnUnitOnHex(hex: Hex, strength: Int, kind: UnitKind = UnitKind.SOLDIER): GameUnit {
        val unit = GameUnit(hex, strength, kind)
        hex.unit = unit
        units.add(unit)
        return unit
    }

    internal fun addUnit(hex: Hex, strength: Int, kind: UnitKind = UnitKind.SOLDIER): GameUnit {
        if (hex.containsObject()) {
            rewardForTree(hex)
            cleanOutHex(hex)
            spawnUnitOnHex(hex, strength, kind)
        } else {
            val unit = spawnUnitOnHex(hex, strength, kind)
            if (isCurrentTurn(hex.fraction)) unit.isReadyToMove = true
        }
        return hex.unit!!
    }

    private fun addProvince(province: Province) {
        if (provinces.contains(province)) return
        if (provinces.any { it.isSameAs(province) }) return
        provinces.add(province)
    }

    private fun removeProvince(province: Province) {
        provinces.remove(province)
    }

    internal fun setHexFraction(hex: Hex, fraction: Int) {
        cleanOutHex(hex)
        val previous = hex.fraction
        hex.setFractionTracked(fraction)
        splitProvince(hex, previous)
        checkToUniteProvinces(hex)
        joinHexToAdjacentProvince(hex)
        collectTreasure(hex)
    }

    /** Pays a treasure on [hex] to the province that now owns it (once). */
    private fun collectTreasure(hex: Hex) {
        if (hex.landmark != Landmark.TREASURE || hex.isNeutral) return
        val p = getProvinceByHex(hex) ?: return
        hex.landmark = Landmark.NONE
        p.money += Rules.TREASURE_GOLD
        listener?.onTreasureFound(hex, Rules.TREASURE_GOLD)
    }

    private fun splitProvince(hex: Hex, fraction: Int) {
        val oldProvince = getProvinceByHex(hex) ?: return
        unFlag(oldProvince.hexList)
        val added = ArrayList<Province>()
        hex.flag = true
        predictableRandom = Random(hex.index1 + hex.index2)
        for (k in 0 until 6) {
            val start = hex.adjacent(k)
            if (!start.active || start.fraction != fraction || start.flag) continue
            val group = propagate(start)
            if (group.size >= 2) {
                val province = Province(this, group)
                province.money = 0
                if (!province.hasCapital()) province.placeCapitalInRandomPlace(predictableRandom)
                addProvince(province)
                added.add(province)
            } else {
                destroyBuildingsOnHex(start)
            }
        }
        if (added.isNotEmpty() && hex.objectInside != Obj.TOWN) {
            added.maxByOrNull { it.hexList.size }!!.money = oldProvince.money
        }
        removeProvince(oldProvince)
    }

    private fun checkToUniteProvinces(hex: Hex) {
        val adjacentProvinces = ArrayList<Province>()
        for (i in 0 until 6) {
            val p = getProvinceByHex(hex.adjacent(i)) ?: continue
            if (hex.sameFraction(p) && !adjacentProvinces.contains(p)) adjacentProvinces.add(p)
        }
        if (adjacentProvinces.size < 2) return
        var sum = 0
        val capital = maxProvince(adjacentProvinces).getCapital()
        val hexes = ArrayList<Hex>()
        for (p in adjacentProvinces) {
            sum += p.money
            hexes.addAll(p.hexList)
            removeProvince(p)
        }
        val united = Province(this, hexes)
        united.money = sum
        united.setCapital(capital)
        addProvince(united)
    }

    /** Mirrors FieldManager.getMaxProvinceFromList (iterates backwards, strict >). */
    private fun maxProvince(list: List<Province>): Province {
        var max = list[0]
        for (k in list.indices.reversed()) if (list[k].hexList.size > max.hexList.size) max = list[k]
        return max
    }

    private fun joinHexToAdjacentProvince(hex: Hex) {
        for (i in 0 until 6) {
            val p = getProvinceByHex(hex.adjacent(i)) ?: continue
            if (!hex.sameFraction(p)) continue
            p.addHex(hex)
            for (j in 0 until 6) {
                val h = hex.adjacent(j)
                if (h.active && h.sameFraction(hex) && getProvinceByHex(h) == null) p.addHex(h)
            }
            return
        }
    }

    // ---------------------------------------------------------------- actions

    /**
     * Hires a unit on [hex]: inside the province (soldiers may merge with one already there), or straight onto an
     * attackable hex next to it, for kinds that can conquer. [strength] is only used by soldiers.
     */
    fun buildUnit(province: Province, hex: Hex, strength: Int, kind: UnitKind = UnitKind.SOLDIER): Boolean {
        if (kind == UnitKind.BOAT && !canDockBoat(province, hex)) return false
        val s = unitStrength(kind, strength)
        val price = unitPrice(kind, s)
        if (province.money < price) return false
        val attack = !hex.sameFraction(province)
        if (attack && !kind.canConquer) return false
        if (attack && kind == UnitKind.SCOUT && !hex.isNeutral) return false
        val existing = hex.unit
        if (!attack && existing != null) {
            if (kind != UnitKind.SOLDIER || !existing.canMerge || !canMergeUnits(s, existing.strength)) return false
        }
        if (!attack && kind != UnitKind.SOLDIER && hex.containsBuilding()) return false
        province.money -= price
        val unit: GameUnit
        if (!attack) {
            if (existing == null) {
                unit = addUnit(hex, s, kind)
            } else {
                val newUnit = GameUnit(hex, s)
                newUnit.isReadyToMove = true
                mergeUnits(hex, newUnit, existing)
                unit = hex.unit!!
            }
        } else {
            plunderIfCapital(hex, province)
            setHexFraction(hex, province.fraction) // must be called before object in hex destroyed
            unit = addUnit(hex, s, kind)
            unit.isReadyToMove = false
            province.addHex(hex)
        }
        if (kind == UnitKind.MERCENARY) unit.turnsLeft = Rules.MERCENARY_TURNS
        foundColonyCapitals()
        listener?.onUnitBuilt(hex, s, attack)
        notifyChanged()
        return true
    }

    private fun buildObject(province: Province, hex: Hex, type: Int, price: Int): Boolean {
        if (province.money < price) return false
        if (type == Obj.PINE) spawnTree(hex) else addSolidObject(hex, type)
        province.money -= price
        listener?.onBuilt(hex, type)
        notifyChanged()
        return true
    }

    fun buildTower(province: Province, hex: Hex) = buildObject(province, hex, Obj.TOWER, Rules.PRICE_TOWER)

    fun buildStrongTower(province: Province, hex: Hex) =
        buildObject(province, hex, Obj.STRONG_TOWER, Rules.PRICE_STRONG_TOWER)

    fun buildFarm(province: Province, hex: Hex): Boolean {
        if (!canBuildFarmOnHex(hex)) return false
        return buildObject(province, hex, Obj.FARM, province.currentFarmPrice)
    }

    fun buildTree(province: Province, hex: Hex) = buildObject(province, hex, Obj.PINE, Rules.PRICE_TREE)

    fun buildWall(province: Province, hex: Hex): Boolean {
        if (!hex.sameFraction(province) || hex.containsBuilding() || hex.containsUnit()) return false
        return buildObject(province, hex, Obj.WALL, Rules.PRICE_WALL)
    }

    // ---------------------------------------------------------------- archipelago

    /** A port on a coastal hex of the province (archipelago only). */
    fun buildPort(province: Province, hex: Hex): Boolean {
        if (!config.archipelago || !hex.sameFraction(province) || !hex.isCoastal()) return false
        if (hex.containsBuilding() || hex.containsUnit()) return false
        return buildObject(province, hex, Obj.PORT, Rules.PRICE_PORT)
    }

    /** Shallows a bridge of [province] could be built on now: next to its land. */
    fun bridgeSpots(province: Province): List<Hex> {
        if (!config.archipelago) return emptyList()
        val spots = LinkedHashSet<Hex>()
        for (h in province.hexList) for (d in 0 until 6) {
            val n = h.adjacent(d)
            if (n.shallow && !n.active && !n.isNullHex) spots.add(n)
        }
        return spots.toList()
    }

    /** Turns a shallow next to the province into land of the province; may join provinces across the water. */
    fun buildBridge(province: Province, hex: Hex): Boolean {
        if (hex !in bridgeSpots(province) || province.money < Rules.PRICE_BRIDGE) return false
        province.money -= Rules.PRICE_BRIDGE
        activateBridge(hex, province.fraction)
        joinHexToAdjacentProvince(hex)
        checkToUniteProvinces(hex)
        listener?.onBuilt(hex, Obj.NONE)
        notifyChanged()
        return true
    }

    internal fun activateBridge(hex: Hex, fraction: Int) {
        hex.active = true
        hex.bridge = true
        hex.objectInside = Obj.NONE
        hex.setFractionTracked(fraction)
        if (hex !in field.activeHexes) field.activeHexes.add(hex)
    }

    internal fun deactivateBridge(hex: Hex) {
        hex.active = false
        hex.bridge = false
        hex.unit = null
        hex.objectInside = Obj.NONE
        field.activeHexes.remove(hex)
    }

    /** Coastal hex of the province next to one of its ports, where a boat can be hired. */
    fun canDockBoat(province: Province, hex: Hex): Boolean =
        config.archipelago && hex.sameFraction(province) && hex.isCoastal() && hex.isFree() &&
            (0 until 6).any { d -> hex.adjacent(d).let { it.active && it.sameFraction(hex) && it.objectInside == Obj.PORT } }

    fun buildBoat(province: Province, hex: Hex) = canDockBoat(province, hex) && buildUnit(province, hex, 0, UnitKind.BOAT)

    /** [unit] boards the empty boat on [boatHex] (uses up its move). */
    fun canEmbark(unit: GameUnit, boatHex: Hex): Boolean {
        val boat = boatHex.unit ?: return false
        return boat.kind == UnitKind.BOAT && !boat.atSea && !boat.hasCargo && unit.kind != UnitKind.BOAT && unit.isReadyToMove &&
            boat.fraction == unit.fraction && unit.currentHex !== boatHex
    }

    fun embark(unit: GameUnit, boatHex: Hex): Boolean {
        if (!canEmbark(unit, boatHex)) return false
        val boat = boatHex.unit!!
        boat.cargoKind = unit.kind
        boat.cargoStrength = unit.strength
        boat.cargoTurns = unit.turnsLeft
        val from = unit.currentHex
        units.remove(unit)
        from.unit = null
        listener?.onUnitMoved(unit, from, boatHex, false)
        notifyChanged()
        return true
    }

    /** Sea the boats can sail: open water (shallows too) inside the map's area. */
    private fun isSailable(hex: Hex) = !hex.isNullHex && !hex.active && isEditable(hex)

    /**
     * Where the loaded [boat] can go this turn: sea hexes up to [Rules.BOAT_RANGE] away (it stays there), and land next
     * to that sea where its unit can step ashore. Nothing in winter: the sea is frozen.
     */
    fun boatTargets(boat: GameUnit): List<Hex> {
        if (boat.kind != UnitKind.BOAT || !boat.hasCargo || !boat.isReadyToMove || !isCurrentTurn(boat.fraction)) return emptyList()
        if (isWinter) return emptyList()
        val start = boat.currentHex
        val depth = HashMap<Hex, Int>()
        val queue = ArrayDeque<Hex>()
        if (boat.atSea) {
            depth[start] = 0
            queue.add(start)
        } else for (d in 0 until 6) {
            val n = start.adjacent(d)
            if (isSailable(n) && n.unit == null) { depth[n] = 1; queue.add(n) }
        }
        val result = LinkedHashSet<Hex>()
        while (queue.isNotEmpty()) {
            val w = queue.removeFirst()
            val k = depth.getValue(w)
            if (w !== start) result.add(w)
            for (d in 0 until 6) {
                val n = w.adjacent(d)
                if (n.isNullHex) continue
                if (n.active) {
                    if (n !== start && canLand(boat, n)) result.add(n)
                } else if (k < Rules.BOAT_RANGE && n !in depth && isSailable(n) && n.unit == null) {
                    depth[n] = k + 1
                    queue.add(n)
                }
            }
        }
        return result.toList()
    }

    private fun canLand(boat: GameUnit, target: Hex): Boolean {
        val kind = boat.cargoKind ?: return false
        if (target.sameFraction(boat.fraction)) return target.isFree()
        if (!kind.canConquer) return false
        return canUnitAttackHex(boat.cargoStrength, target)
    }

    /** The province paying for [boat]: the one its dock belongs to (the dock it left from, when at sea). */
    fun boatProvince(boat: GameUnit): Province? = getProvinceByHex(boat.home ?: boat.currentHex)

    /**
     * Moves [boat] to [target]. Sea: it sails there and waits for the next turn. Land: its unit steps ashore (on own free
     * land) or attacks; land taken far from any province of its color becomes a colony with [Rules.COLONY_MONEY] gold
     * from the boat's province. Then the boat sails back to its dock. Uses up the boat's turn; the landed unit waits a turn.
     */
    fun sail(boat: GameUnit, target: Hex): Boolean {
        if (target !in boatTargets(boat)) return false
        val f = boat.fraction
        val from = boat.currentHex
        if (!target.active) {
            if (!boat.atSea) {
                boat.home = from
                boat.seaFraction = f
            }
            relocate(boat, target)
            boat.isReadyToMove = false
            notifyChanged()
            return true
        }
        val home = boatProvince(boat)
        val kind = boat.cargoKind!!
        val strength = boat.cargoStrength
        val turns = boat.cargoTurns
        boat.cargoKind = null
        boat.cargoStrength = 0
        boat.cargoTurns = -1
        boat.isReadyToMove = false
        val attack = !target.sameFraction(f)
        if (attack) {
            if (target.objectInside == Obj.TOWN) home?.let { plunderIfCapital(target, it) }
            setHexFraction(target, f)
            if (getProvinceByHex(target) == null) {
                val money = minOf(Rules.COLONY_MONEY, maxOf(0, home?.money ?: 0))
                home?.let { it.money -= money }
                provinces.add(Province(this, listOf(target)).also { it.money = money })
                collectTreasure(target)
            }
        }
        val landed = spawnUnitOnHex(target, strength, kind)
        landed.turnsLeft = turns
        landed.isReadyToMove = false
        listener?.onLanding(from, target)
        // alone on that shore the unit would starve: the boat anchors next to it and keeps it company
        val anchor = if (target.numberOfFriendlyHexesNearby() == 0) anchorSpot(boat, target) else null
        when {
            anchor != null -> anchorBoat(boat, anchor, f)
            boat.atSea -> returnHome(boat, f)
        }
        notifyChanged()
        return true
    }

    /** Where the boat that landed on [target] anchors: the sea next to it, its own spot when it is there. */
    private fun anchorSpot(boat: GameUnit, target: Hex): Hex? {
        val water = (0 until 6).map { target.adjacent(it) }.filter { isSailable(it) && (it.unit == null || it.unit === boat) }
        return water.firstOrNull { it === boat.currentHex } ?: water.minByOrNull { field.distance(it, boat.currentHex) }
    }

    private fun anchorBoat(boat: GameUnit, spot: Hex, fraction: Int) {
        if (!boat.atSea) {
            boat.home = boat.currentHex
            boat.seaFraction = fraction
        }
        if (boat.currentHex !== spot) relocate(boat, spot)
        boat.anchored = true
        boat.isReadyToMove = false
    }

    /** True when an anchored boat of [fraction] lies next to [hex]: it keeps a lone unit there from starving. */
    fun hasAnchoredBoatNearby(hex: Hex, fraction: Int): Boolean = (0 until 6).any { d ->
        hex.adjacent(d).unit?.let { it.anchored && it.fraction == fraction } == true
    }

    /** Puts [unit] on [target] (sea included) without any of the rules of a land move. */
    private fun relocate(unit: GameUnit, target: Hex) {
        unit.currentHex.unit = null
        unit.lastHex = unit.currentHex
        unit.currentHex = target
        target.unit = unit
        unit.moveCounter++
    }

    /**
     * After landing, the boat goes back to the dock it left from; if that one is taken or lost, to any free dock of its
     * color. With none, it is taken apart.
     */
    private fun returnHome(boat: GameUnit, fraction: Int) {
        fun isDock(h: Hex) = h.active && h.fraction == fraction && h.isFree() && h.isCoastal() &&
            (0 until 6).any { d -> h.adjacent(d).let { it.objectInside == Obj.PORT && it.fraction == fraction } }
        val dock = boat.home?.takeIf { isDock(it) } ?: field.activeHexes.firstOrNull { isDock(it) }
        if (dock == null) {
            sinkBoat(boat)
            return
        }
        relocate(boat, dock)
        boat.home = null
        boat.seaFraction = -1
    }

    /** Anchored boats whose beachhead is all lost (no land of their color next to them) are gone. */
    internal fun sinkStrandedAnchors() {
        for (u in units.filter { b -> b.anchored && (0 until 6).none { d -> b.currentHex.adjacent(d).let { it.active && it.fraction == b.fraction } } }) sinkBoat(u)
    }

    /** A boat at sea is lost (its owner went broke or is gone): no grave on the water. */
    private fun sinkBoat(boat: GameUnit) {
        boat.currentHex.unit = null
        units.remove(boat)
        boat.home = null
        boat.anchored = false
    }

    /** Upkeep of [province]'s boats out at sea (with their cargo); docked ones pay on their hex. */
    internal fun seaUpkeep(province: Province): Int = units.filter { it.atSea && it.home?.let { h -> province.containsHex(h) } == true }
        .sumOf { unitTax(it.kind, it.strength) + (it.cargoKind?.let { k -> unitTax(k, it.cargoStrength) } ?: 0) }

    /** Archers are bought only inside the province, on a hex without a unit or building. */
    fun buildArcher(province: Province, hex: Hex) = buildUnit(province, hex, 1, UnitKind.ARCHER)

    fun buildScout(province: Province, hex: Hex) = buildUnit(province, hex, 1, UnitKind.SCOUT)

    fun buildMercenary(province: Province, hex: Hex) = buildUnit(province, hex, 3, UnitKind.MERCENARY)

    fun buildMonk(province: Province, hex: Hex) = buildUnit(province, hex, 0, UnitKind.MONK)

    fun buildCatapult(province: Province, hex: Hex) = buildUnit(province, hex, 0, UnitKind.CATAPULT)

    fun buildShield(province: Province, hex: Hex) = buildUnit(province, hex, 1, UnitKind.SHIELD)

    /** True when a shield bearer of [hex]'s color stands on it or next to it. Two bearers don't reach further. */
    fun isShieldedFromCatapults(hex: Hex): Boolean {
        if (hex.isNeutral) return false
        if (hex.unit?.kind == UnitKind.SHIELD) return true
        return (0 until 6).any { d -> hex.adjacent(d).let { it.active && it.sameFraction(hex) && it.unit?.kind == UnitKind.SHIELD } }
    }

    /** Enemy hexes [catapult] can hit right now: 2..4 away, holding a unit or a tower, strong tower or wall. */
    fun catapultTargets(catapult: GameUnit): List<Hex> {
        if (catapult.kind != UnitKind.CATAPULT || !catapult.isReadyToMove || !isCurrentTurn(catapult.fraction)) return emptyList()
        if (catapult.turnsLeft > 0) return emptyList()
        return field.activeHexes.filter { canCatapultHit(catapult, it) }
    }

    fun canCatapultHit(catapult: GameUnit, target: Hex): Boolean {
        if (catapult.kind != UnitKind.CATAPULT || !catapult.isReadyToMove || !isCurrentTurn(catapult.fraction)) return false
        if (catapult.turnsLeft > 0) return false // still reloading
        return wouldCatapultHit(catapult.currentHex, catapult.fraction, target)
    }

    /** Whether a catapult of [fraction] standing on [from] could hit [target] (used by the AI to plan). */
    fun wouldCatapultHit(from: Hex, fraction: Int, target: Hex): Boolean {
        if (!target.active || target.isNeutral || target.fraction == fraction) return false
        val d = field.distance(from, target)
        if (d < Rules.CATAPULT_MIN_RANGE || d > Rules.CATAPULT_MAX_RANGE) return false
        if (isShieldedFromCatapults(target)) return false
        return target.unit != null || target.objectInside in CATAPULT_BUILDINGS
    }

    /**
     * Shoots [target]: a unit there is destroyed and leaves a grave; a tower, strong tower or wall is knocked down.
     * The hex keeps its owner. Uses up the catapult's turn.
     */
    fun fireCatapult(catapult: GameUnit, target: Hex): Boolean {
        if (!canCatapultHit(catapult, target)) return false
        val hadUnit = target.unit != null
        cleanOutHex(target)
        if (hadUnit) addSolidObject(target, Obj.GRAVE)
        catapult.isReadyToMove = false
        catapult.turnsLeft = Rules.CATAPULT_RELOAD
        listener?.onCatapultShot(catapult.currentHex, target)
        notifyChanged()
        return true
    }
    /** Enemy hexes next to [monk] whose unit it can convert right now. */
    fun conversionTargets(monk: GameUnit): List<Hex> {
        if (monk.kind != UnitKind.MONK || !monk.isReadyToMove) return emptyList()
        val from = monk.currentHex
        return (0 until 6).map { from.adjacent(it) }.filter { canConvert(monk, it) }
    }

    fun canConvert(monk: GameUnit, target: Hex): Boolean {
        if (monk.kind != UnitKind.MONK || !monk.isReadyToMove || !isCurrentTurn(monk.fraction)) return false
        val u = target.unit ?: return false
        if (!target.active || target.sameFraction(monk.currentHex) || target.isNeutral) return false
        if (u.strength != Rules.MONK_CONVERTS_STRENGTH) return false
        return (0 until 6).any { monk.currentHex.adjacent(it) === target }
    }

    /**
     * The monk converts the unit on [target]: the unit and its hex join the monk's side (the unit can't move until
     * next turn). Uses up the monk's turn.
     */
    fun convertUnit(monk: GameUnit, target: Hex): Boolean {
        if (!canConvert(monk, target)) return false
        val province = getProvinceByHex(monk.currentHex) ?: return false
        val converted = target.unit!!
        setHexFraction(target, monk.fraction) // removes the unit; it is re-created on our side
        val unit = addUnit(target, converted.strength, converted.kind)
        unit.turnsLeft = converted.turnsLeft
        unit.isReadyToMove = false
        if (!province.containsHex(target)) province.addHex(target)
        monk.isReadyToMove = false
        listener?.onUnitBuilt(target, unit.strength, true)
        notifyChanged()
        return true
    }

    fun canBuildFarmOnHex(hex: Hex) = hex.hasThisObjectNearby(Obj.TOWN) || hex.hasThisObjectNearby(Obj.FARM)

    fun mergeUnits(hex: Hex, unit1: GameUnit, unit2: GameUnit): Boolean {
        if (!canMergeUnits(unit1, unit2)) return false
        cleanOutHex(unit1.currentHex)
        cleanOutHex(unit2.currentHex)
        val merged = addUnit(hex, unit1.strength + unit2.strength)
        merged.isReadyToMove = unit1.isReadyToMove && unit2.isReadyToMove
        merged.lastHex = unit1.lastHex
        notifyChanged()
        return true
    }

    fun canUnitMoveToFriendlyHex(unit: GameUnit, hex: Hex): Boolean {
        if (hex === unit.currentHex) return false
        if (hex.containsBuilding()) return false
        val other = hex.unit
        if (other != null && !canMergeUnits(unit, other)) return false
        return true
    }

    private fun unitMoveToHex(unit: GameUnit, target: Hex): Boolean {
        if (target.sameFraction(unit.currentHex) && target.containsBuilding()) return false
        rewardForTree(target)
        if (target.containsObject()) cleanOutHex(target) // unit crushes object
        unit.isReadyToMove = false
        unit.lastHex = unit.currentHex
        unit.currentHex = target
        unit.moveCounter++
        unit.lastHex.unit = null
        target.unit = unit
        return true
    }

    fun moveUnit(unit: GameUnit, target: Hex, unitProvince: Province?) {
        if (!unit.isReadyToMove) return
        val from = unit.currentHex
        if (unit.currentHex.sameFraction(target)) {
            val other = target.unit
            if (other == null) {
                unitMoveToHex(unit, target)
                listener?.onUnitMoved(unit, from, target, false)
            } else {
                mergeUnits(target, unit, other)
            }
        } else {
            if (!unit.canConquer) return
            if (unit.kind == UnitKind.SCOUT && !target.isNeutral) return
            if (!canUnitAttackHex(unit.strength, target) || unitProvince == null) return
            plunderIfCapital(target, unitProvince)
            setHexFraction(target, turn) // must be called before object in hex destroyed
            cleanOutHex(target)
            unitMoveToHex(unit, target)
            unitProvince.addHex(target)
            listener?.onUnitMoved(unit, from, target, true)
        }
        foundColonyCapitals()
        notifyChanged()
    }

    // ---------------------------------------------------------------- turns

    private fun prepareCertainUnitsToMove() {
        // an anchored boat has nothing left to do: it never gets ready (nor pulses on screen)
        for (u in units) if (isCurrentTurn(u.fraction) && !u.anchored) u.isReadyToMove = true
    }

    private fun nextTurnIndex(current: Int): Int {
        var next = current + 1
        if (next == Rules.NEUTRAL_FRACTION) next++
        if (next >= fractionsQuantity) next = 0
        return next
    }

    /** Ends the current fraction's turn and starts the next one. */
    fun endTurn() {
        if (isGameOver) return
        checkToEndGame()
        if (isGameOver) return
        for (u in units) u.isReadyToMove = false
        turn = nextTurnIndex(turn)
        turnStartActions()
        notifyChanged()
    }

    /**
     * A colony (founded by a landing with one hex) gets its castle once it has two hexes, on a free one: never under a
     * unit, so it runs after the move that grew it.
     */
    private fun foundColonyCapitals() {
        if (!config.archipelago) return
        for (p in provinces) {
            if (p.hasCapital() || p.hexList.size < 2) continue
            val spot = p.hexList.firstOrNull { it.isFree() } ?: continue
            addSolidObject(spot, Obj.TOWN)
            spot.previousFraction = spot.fraction
        }
    }

    private fun turnStartActions() {
        foundColonyCapitals()
        if (isCurrentTurn(0)) {
            turnsMade++
            if (!isWinter) expandTrees()
        }
        dismissMercenaries()
        prepareCertainUnitsToMove()
        transformGraves() // must be called before 'check for bankrupts' and after 'expand trees'
        collectTributesAndPayTaxes()
        checkForBankrupts()
        checkForAloneUnits()
        listener?.onTurnStarted(turn)
    }

    /** Mercenaries count down at their owner's turn start and leave (without a grave) when time is up. */
    private fun dismissMercenaries() {
        // catapults reload at their owner's turn start too
        for (u in units) if (u.kind == UnitKind.CATAPULT && u.turnsLeft > 0 && isCurrentTurn(u.fraction)) u.turnsLeft--
        for (u in units.toList()) {
            if (u.kind != UnitKind.MERCENARY || !isCurrentTurn(u.fraction)) continue
            u.turnsLeft--
            if (u.turnsLeft <= 0) cleanOutHex(u.currentHex)
        }
    }

    /** Archipelago: hexes of islands already over [Rules.ISLAND_TREE_CAP] forest, where trees stop spreading. */
    private fun overgrownIslands(): Set<Hex> {
        if (!config.archipelago) return emptySet()
        val out = HashSet<Hex>()
        val seen = HashSet<Hex>()
        for (start in field.activeHexes) {
            if (!seen.add(start)) continue
            val island = arrayListOf(start)
            var i = 0
            while (i < island.size) {
                val h = island[i++]
                for (d in 0 until 6) {
                    val n = h.adjacent(d)
                    if (n.active && seen.add(n)) island.add(n)
                }
            }
            if (island.count { it.containsTree() } > Rules.ISLAND_TREE_CAP * island.size) out.addAll(island)
        }
        return out
    }

    private fun expandTrees() {
        val overgrown = overgrownIslands()
        val newPalms = field.activeHexes.filter { it !in overgrown && canSpawnPalmOnHex(it) }
        val newPines = field.activeHexes.filter { it !in overgrown && canSpawnPineOnHex(it) }
        for (i in newPalms.indices.reversed()) {
            val h = newPalms[i]
            if (h.canContainObjects) addSolidObject(h, Obj.PALM)
        }
        for (i in newPines.indices.reversed()) {
            val h = newPines[i]
            if (h.canContainObjects) addSolidObject(h, Obj.PINE)
        }
        for (h in field.activeHexes) {
            if (h.containsTree() && h.blockToTreeFromExpanding) h.blockToTreeFromExpanding = false
        }
    }

    private fun transformGraves() {
        for (h in field.activeHexes) {
            if (isCurrentTurn(h.fraction) && h.objectInside == Obj.GRAVE) {
                spawnTree(h)
                h.blockToTreeFromExpanding = true
            }
        }
    }

    private fun collectTributesAndPayTaxes() {
        for (p in provinces) if (isCurrentTurn(p.fraction)) p.money += p.profit
    }

    private fun checkForBankrupts() {
        for (p in provinces) {
            if (!isCurrentTurn(p.fraction) || p.money >= 0) continue
            p.money = 0
            for (u in units.filter { it.atSea && it.home?.let { h -> p.containsHex(h) } == true }) sinkBoat(u)
            for (h in p.hexList) if (h.containsUnit()) killUnitByStarvation(h)
        }
        // boats at sea of a color that has no land left are lost
        for (u in units.filter { b -> b.atSea && provinces.none { it.fraction == b.fraction } }) sinkBoat(u)
        sinkStrandedAnchors()
    }

    private fun checkForAloneUnits() {
        var i = 0
        while (i < units.size) {
            val u = units[i]
            // a unit cut off from its kingdom starves; boats at sea live off their province
            if (isCurrentTurn(u.fraction) && !u.atSea && u.currentHex.numberOfFriendlyHexesNearby() == 0 &&
                !hasAnchoredBoatNearby(u.currentHex, u.fraction)
            ) {
                killUnitByStarvation(u.currentHex)
                continue
            }
            i++
        }
    }

    private fun checkIfWeHaveWinner(): Int {
        if (field.activeHexes.isEmpty()) return -1
        if (!isThereOnlyOneKingdomOnMap()) return -1
        return provinces.firstOrNull { !it.hexList[0].isNeutral }?.fraction ?: -1
    }

    /** Checks the victory condition; returns the winner or -1. */
    fun checkToEndGame(): Int {
        if (isGameOver) return winner
        val w = checkIfWeHaveWinner()
        if (w >= 0) {
            winner = w
            listener?.onGameEnded(w)
            notifyChanged()
        }
        return winner
    }

    /** Runs the AI for the current (non-human) fraction. */
    fun performAiTurn() {
        if (isPlayerTurn() || isGameOver) return
        ais[turn].perform()
        notifyChanged()
    }

    /** True when it's a human's turn but that human has nothing left to play with. */
    fun currentHumanIsEliminated() = isPlayerTurn() && numberOfProvincesWithFraction(turn) == 0

    fun isFractionAlive(fraction: Int) = numberOfProvincesWithFraction(fraction) > 0

    /** Test seam: swap one fraction's AI (used to compare AI versions against each other). */
    internal fun replaceAi(fraction: Int, ai: ArtificialIntelligence) {
        ais[fraction] = ai
    }

    // ---------------------------------------------------------------- snapshots (undo)

    fun takeSnapshot(): Snapshot = Snapshot.capture(this)

    fun restore(snapshot: Snapshot) {
        snapshot.restore(this)
        notifyChanged()
    }

    internal fun restoreInternals(turn: Int, turnsMade: Int = this.turnsMade) {
        this.turn = turn
        this.turnsMade = turnsMade
    }

    /** Text form of the whole match, for saving between sessions (see [SaveGame]). */
    fun save(): String = SaveGame.encode(this)

    internal fun newProvince(hexes: List<Hex>, money: Int): Province =
        Province(this, hexes).also { it.money = money }

    internal fun putUnit(hex: Hex, strength: Int, ready: Boolean, kind: UnitKind = UnitKind.SOLDIER, turnsLeft: Int = -1) {
        val u = spawnUnitOnHex(hex, strength, kind)
        u.turnsLeft = turnsLeft
        u.isReadyToMove = ready
    }

    companion object {
        fun create(config: GameConfig): Game = Game(config).also { it.generate() }
    }
}

/** What a catapult can knock down besides units. Castles and farms are out of reach. */
val CATAPULT_BUILDINGS = setOf(Obj.TOWER, Obj.STRONG_TOWER, Obj.WALL)
