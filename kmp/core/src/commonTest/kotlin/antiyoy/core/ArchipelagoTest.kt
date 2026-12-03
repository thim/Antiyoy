package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArchipelagoTest {

    private fun islandsOf(game: Game): List<Set<Hex>> {
        val seen = HashSet<Hex>()
        val result = ArrayList<Set<Hex>>()
        for (h in game.field.activeHexes) {
            if (h in seen) continue
            val island = HashSet<Hex>()
            val queue = ArrayDeque(listOf(h))
            seen.add(h)
            while (queue.isNotEmpty()) {
                val c = queue.removeFirst()
                island.add(c)
                for (d in 0 until 6) c.adjacent(d).let { if (it.active && seen.add(it)) queue.add(it) }
            }
            result.add(island)
        }
        return result
    }

    @Test
    fun generatesSeparateIslands() {
        for (size in listOf(LevelSize.SMALL, LevelSize.MEDIUM, LevelSize.BIG)) {
            for (seed in 1L..12L) {
                val fractions = if (size == LevelSize.SMALL) 3 else 5
                val game = Game.create(GameConfig(fractionsQuantity = fractions, levelSize = size, seed = seed, archipelago = true))
                val islands = islandsOf(game)
                assertTrue(islands.size > fractions, "size $size seed $seed: ${islands.size} islands for $fractions kingdoms")
                for (f in 0 until fractions) {
                    val own = islands.filter { isl -> isl.any { it.fraction == f } }
                    assertEquals(1, own.size, "kingdom $f lives on one island (size $size seed $seed)")
                    assertTrue(game.provinces.any { it.fraction == f && it.hexList.size >= 2 }, "kingdom $f has a province")
                }
                assertTrue(game.field.cells.any { row -> row.any { it.shallow } }, "some shallows (size $size seed $seed)")
                for (row in game.field.cells) for (h in row) if (h.shallow) assertFalse(h.active)
                val specials = game.field.activeHexes.count { it.landmark != Landmark.NONE } + (if (game.field.activeHexes.any { it.fishing }) 1 else 0)
                assertTrue(specials >= 1, "neutral islands carry specials")
            }
        }
    }

    @Test
    fun continentStaysTheSame() {
        val a = Game.create(GameConfig(seed = 7))
        val b = Game.create(GameConfig(seed = 7, archipelago = false))
        assertEquals(a.save(), b.save())
        assertTrue(a.field.cells.none { row -> row.any { it.shallow } })
    }

    /** An archipelago match where kingdom 0 has a shallow next to it. */
    private fun withShallow(): Pair<Game, Province> {
        for (seed in 1L..80L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, levelSize = LevelSize.MEDIUM, seed = seed, archipelago = true))
            val p = game.provinces.firstOrNull { it.fraction == 0 && game.bridgeSpots(it).isNotEmpty() } ?: continue
            p.money = 300
            return game to p
        }
        error("no map with a shallow next to kingdom 0")
    }

    @Test
    fun bridgeTurnsAShallowIntoLand() {
        val (game, p) = withShallow()
        val spot = game.bridgeSpots(p).first()
        val before = game.field.activeHexes.size
        assertTrue(game.buildBridge(p, spot))
        assertTrue(spot.active && spot.bridge)
        assertEquals(0, spot.fraction)
        assertEquals(before + 1, game.field.activeHexes.size)
        assertEquals(300 - Rules.PRICE_BRIDGE, game.getProvinceByHex(spot)!!.money)
        assertFalse(game.buildBridge(p, spot), "already land")
        // undo puts the water back
        val g2 = withShallow()
        val snap = g2.first.takeSnapshot()
        val s2 = g2.first.bridgeSpots(g2.second).first()
        g2.first.buildBridge(g2.second, s2)
        g2.first.restore(snap)
        assertFalse(s2.active)
        assertFalse(s2.bridge)
        assertTrue(s2.shallow)
    }

    /** Kingdom 0 with a port, a docked boat and a ready peasant next to it. */
    private class Fleet(val game: Game, val province: Province, val boatHex: Hex, val peasant: GameUnit)

    private fun fleet(fractions: Int = 2, from: Long = 1L): Fleet = fleets(fractions, from).first()

    private fun fleets(fractions: Int = 2, from: Long = 1L): Sequence<Fleet> = sequence {
        for (seed in from..from + 400L) {
            val game = Game.create(GameConfig(fractionsQuantity = fractions, levelSize = LevelSize.MEDIUM, seed = seed, archipelago = true))
            val p = game.provinces.firstOrNull { it.fraction == 0 } ?: continue
            p.money = 300
            for (portHex in p.hexList.filter { it.isCoastal() && it.isFree() }) {
                val dock = (0 until 6).map { portHex.adjacent(it) }.firstOrNull { it.active && it.sameFraction(p) && it.isCoastal() && it.isFree() } ?: continue
                val walk = (0 until 6).map { dock.adjacent(it) }.firstOrNull { it.active && it.sameFraction(p) && it.isFree() && it !== portHex } ?: continue
                assertTrue(game.buildPort(p, portHex))
                assertTrue(game.buildBoat(p, dock))
                assertTrue(game.buildUnit(p, walk, 1))
                val peasant = walk.unit!!
                peasant.isReadyToMove = true
                val boat = dock.unit!!
                boat.isReadyToMove = true
                if (!game.canEmbark(peasant, dock)) continue
                yield(Fleet(game, p, dock, peasant))
                break
            }
        }
        error("no map with room for a port and a boat")
    }

    @Test
    fun boatNeedsAPortAndCarriesOneUnit() {
        val f = fleet()
        val boat = f.boatHex.unit!!
        assertEquals(UnitKind.BOAT, boat.kind)
        assertEquals(Rules.TAX_BOAT, f.game.getHexTax(f.boatHex))
        val otherCoast = f.province.hexList.firstOrNull { it.isCoastal() && it.isFree() && (0 until 6).none { d -> it.adjacent(d).objectInside == Obj.PORT } }
        if (otherCoast != null) assertFalse(f.game.buildBoat(f.province, otherCoast), "no port next to it")
        assertTrue(f.game.boatTargets(boat).isEmpty(), "an empty boat goes nowhere")
        assertTrue(f.game.embark(f.peasant, f.boatHex))
        assertTrue(boat.hasCargo)
        assertFalse(f.game.units.contains(f.peasant))
        assertEquals(Rules.TAX_BOAT + Rules.TAX_UNIT[1], f.game.getHexTax(f.boatHex), "cargo still costs its upkeep")
        assertTrue(f.game.boatTargets(boat).isNotEmpty())
        assertTrue(f.game.boatTargets(boat).all { f.game.field.distance(boat.currentHex, it) <= Rules.BOAT_RANGE + 1 })
    }

    @Test
    fun landingFarAwayFoundsAColonyThatGrows() {
        var done = 0
        for (f in fleets().take(60)) if (colonyScenario(f)) { done++; if (done >= 3) break }
        assertTrue(done >= 1, "no map allowed a full colony scenario")
    }

    /** Returns false when this map has no room for the whole story. */
    private fun colonyScenario(f: Fleet): Boolean {
        val boat = f.boatHex.unit!!
        f.game.embark(f.peasant, f.boatHex)
        val own = f.game.field.activeHexes.filter { it.fraction == 0 }
        // the home landmass, walked over land
        val home = HashSet<Hex>(own); val queue = ArrayDeque(own)
        while (queue.isNotEmpty()) { val h = queue.removeFirst(); for (d in 0 until 6) { val n = h.adjacent(d); if (n.active && home.add(n)) queue.add(n) } }
        val target = f.game.boatTargets(boat).firstOrNull { t -> t.isNeutral && t !in home } ?: return false
        // clear that island's trees so the colony has room to grow
        for (h in f.game.field.activeHexes) if (h !in home && h.isNeutral && (h.objectInside == Obj.PINE || h.objectInside == Obj.PALM)) h.objectInside = Obj.NONE
        val homeMoney = f.province.money
        val before = f.game.save()
        val snap = f.game.takeSnapshot()
        assertTrue(f.game.sail(boat, target))
        assertEquals(0, target.fraction)
        // alone on that shore: the boat anchors next to it
        assertTrue(boat in f.game.units)
        assertTrue(boat.atSea && boat.anchored)
        assertTrue((0 until 6).any { target.adjacent(it) === boat.currentHex })
        assertFalse(boat.hasCargo)
        assertEquals(0, boat.fraction)
        val colony = assertNotNull(f.game.getProvinceByHex(target))
        assertEquals(1, colony.hexList.size)
        val treasure = if (target.landmark == Landmark.TREASURE) Rules.TREASURE_GOLD else 0
        assertEquals(minOf(Rules.COLONY_MONEY, homeMoney), colony.money - treasure)
        assertEquals(homeMoney - minOf(Rules.COLONY_MONEY, homeMoney), f.game.getProvinceByHex(f.boatHex)!!.money)
        val landed = target.unit!!
        assertEquals(1, landed.strength)
        assertFalse(landed.isReadyToMove)
        assertTrue(f.game.boatTargets(boat).isEmpty(), "an anchored boat stays put")
        // saves and undo keep it anchored
        val back = assertNotNull(SaveGame.decode(f.game.save()))
        assertTrue(back.field[boat.currentHex.index1, boat.currentHex.index2].unit?.anchored == true)
        assertEquals(f.game.save(), back.save())
        f.game.restore(snap)
        assertEquals(before, f.game.save())
        assertTrue(f.game.sail(f.boatHex.unit!!, target))
        val anchoredBoat = f.game.units.single { it.anchored }
        // played on: the settler survives the round, kept company by the boat
        f.game.endTurn(); f.game.endTurn()
        assertEquals(UnitKind.SOLDIER, target.unit?.kind, "the settler is alive a round later")
        assertTrue(anchoredBoat in f.game.units)
        assertFalse(anchoredBoat.isReadyToMove, "an anchored boat is never ready")
        // the beachhead falls: the boat is gone with it
        f.game.cleanOutHex(target)
        target.setFractionTracked(Rules.NEUTRAL_FRACTION)
        f.game.notifyChanged()
        assertFalse(anchoredBoat in f.game.units, "no land of ours next to it: the boat is gone")
        assertNull(anchoredBoat.currentHex.unit)
        return true
    }

    @Test
    fun treasurePaysOnce() {
        val f = fleet()
        val boat = f.boatHex.unit!!
        f.game.embark(f.peasant, f.boatHex)
        val t = f.game.boatTargets(boat).firstOrNull { it.active } ?: return
        t.landmark = Landmark.TREASURE
        var paid = 0
        f.game.listener = object : GameListener { override fun onTreasureFound(hex: Hex, amount: Int) { paid += amount } }
        val before = (f.game.getProvinceByHex(t)?.money ?: 0)
        assertTrue(f.game.sail(boat, t))
        assertEquals(Rules.TREASURE_GOLD, paid)
        assertEquals(Landmark.NONE, t.landmark)
        assertTrue(f.game.getProvinceByHex(t)!!.money >= Rules.TREASURE_GOLD)
        assertTrue(before >= 0)
    }

    @Test
    fun winterKeepsBoatsInPort() {
        val f = fleet()
        val boat = f.boatHex.unit!!
        f.game.embark(f.peasant, f.boatHex)
        assertTrue(f.game.boatTargets(boat).isNotEmpty())
        f.game.restoreInternals(f.game.turn, 6)
        assertTrue(f.game.isWinter)
        assertTrue(f.game.boatTargets(boat).isEmpty())
    }

    @Test
    fun undoAndSaveKeepCargoAndBridges() {
        val f = fleet()
        val pc = PlayerController(f.game)
        pc.tap(f.peasant.currentHex)
        pc.tap(f.peasant.currentHex)
        assertTrue(f.boatHex.inMoveZone, "the boat is highlighted for boarding")
        pc.tap(f.boatHex)
        val boat = f.boatHex.unit!!
        assertTrue(boat.hasCargo)
        assertEquals(boat, pc.selectedUnit, "the loaded boat is picked at once")
        assertTrue(pc.moveZone.isNotEmpty())
        val loaded = assertNotNull(SaveGame.decode(f.game.save()))
        assertTrue(loaded.config.archipelago)
        assertEquals(UnitKind.SOLDIER, loaded.field[f.boatHex.index1, f.boatHex.index2].unit?.cargoKind)
        assertEquals(f.game.save(), loaded.save())
        pc.undo()
        assertFalse(boat.hasCargo && f.boatHex.unit === boat && f.game.units.none { it.kind == UnitKind.SOLDIER })
        assertNull(f.boatHex.unit?.cargoKind)
        // bridges survive save and load
        val (g, p) = withShallow()
        val spot = g.bridgeSpots(p).first()
        g.buildBridge(p, spot)
        val back = assertNotNull(SaveGame.decode(g.save()))
        assertTrue(back.field[spot.index1, spot.index2].let { it.active && it.bridge })
        assertEquals(g.save(), back.save())
    }

    @Test
    fun classicMapsHaveNoNavalPieces() {
        val game = Game.create(GameConfig(seed = 4))
        val p = game.provinces.first { it.fraction == 0 }
        p.money = 100
        assertTrue(game.bridgeSpots(p).isEmpty())
        assertFalse(game.buildPort(p, p.hexList.first { it.isFree() }))
        val pc = PlayerController(game)
        pc.chooseBuild(BuildAction.PORT)
        assertNull(pc.buildAction)
    }

    private fun checkInvariants(game: Game) {
        val seen = HashSet<Hex>()
        for (p in game.provinces) {
            assertTrue(p.hexList.isNotEmpty())
            if (p.hexList.size == 1) assertFalse(p.hasCapital(), "a one-hex colony has no castle yet")
            for (h in p.hexList) {
                assertTrue(h.active, "inactive hex in province")
                assertEquals(p.fraction, h.fraction, "mixed fractions in province")
                assertTrue(seen.add(h), "hex in two provinces")
            }
            assertTrue(p.countObjects(Obj.TOWN) <= 1)
        }
        for (u in game.units) assertTrue(u.currentHex.unit === u, "unit not on its hex")
        val stray = game.field.cells.flatMap { it.asIterable() }.filter { h -> h.unit != null && h.unit !in game.units }
        assertTrue(stray.isEmpty(), "units off the list: " + stray.joinToString { "${it.index1},${it.index2} active=${it.active} ${it.unit}" })
        assertEquals(game.units.size, game.field.cells.sumOf { r -> r.count { it.unit != null } })
        for (u in game.units) if (!u.currentHex.active) {
            assertEquals(UnitKind.BOAT, u.kind, "only boats at sea")
            assertTrue(u.hasCargo || u.anchored, "boats at sea carry someone or support a landing")
            assertTrue(u.fraction in 0 until game.fractionsQuantity)
        }
    }

    @Test
    fun aiPlaysTheArchipelago() {
        var bridges = 0; var ports = 0; var boats = 0; var landings = 0; var finished = 0
        for (difficulty in 1..4) for (seed in 1L..3L) {
            val game = Game.create(GameConfig(fractionsQuantity = 3, playersNumber = 0, difficulty = difficulty, levelSize = LevelSize.MEDIUM, seed = seed, archipelago = true))
            game.listener = object : GameListener { override fun onLanding(from: Hex, target: Hex) { landings++ } }
            var turns = 0
            while (!game.isGameOver && turns < 3 * 200) {
                game.performAiTurn()
                checkInvariants(game)
                game.endTurn()
                turns++
                if (turns == 3 * 40) {
                    val back = assertNotNull(SaveGame.decode(game.save()))
                    assertEquals(game.save(), back.save(), "save round trip mid-game")
                }
            }
            if (game.isGameOver) finished++
            bridges += game.field.activeHexes.count { it.bridge }
            ports += game.field.activeHexes.count { it.objectInside == Obj.PORT }
            boats += game.units.count { it.kind == UnitKind.BOAT }
        }
        println("AI-ARCH bridges=$bridges ports=$ports boats=$boats landings=$landings finished=$finished/12")
        assertTrue(bridges > 0, "the AI never bridged a shallow")
        assertTrue(landings > 0, "the AI never sailed")
    }

    @Test
    fun islandsStopGrowingForests() {
        for (seed in 1L..4L) {
            val game = Game.create(GameConfig(fractionsQuantity = 2, playersNumber = 2, levelSize = LevelSize.MEDIUM, seed = seed, archipelago = true))
            // nobody plays: only nature moves
            repeat(2 * 80) { game.endTurn() }
            val seen = HashSet<Hex>()
            for (start in game.field.activeHexes) {
                if (!seen.add(start)) continue
                val island = arrayListOf(start); var i = 0
                while (i < island.size) { val h = island[i++]; for (d in 0 until 6) { val n = h.adjacent(d); if (n.active && seen.add(n)) island.add(n) } }
                if (island.size < 6) continue
                val share = island.count { it.containsTree() }.toDouble() / island.size
                assertTrue(share <= 0.5, "island of ${island.size} hexes is ${(share * 100).toInt()}% forest (seed $seed)")
            }
        }
    }

    @Test
    fun boatSailsTheSeaAndComesBack() {
        val f = fleet()
        val game = f.game
        val boat = f.boatHex.unit!!
        val dock = f.boatHex
        game.embark(f.peasant, dock)
        val sea = game.boatTargets(boat).filter { !it.active }
        assertTrue(sea.isNotEmpty(), "open sea is a destination")
        assertTrue(sea.all { game.field.distance(dock, it) <= Rules.BOAT_RANGE })
        // sail as far as possible and wait there
        val far = sea.maxBy { game.field.distance(dock, it) }
        val before = game.takeSnapshot()
        assertTrue(game.sail(boat, far))
        assertTrue(boat.atSea)
        assertEquals(0, boat.fraction, "keeps its color at sea")
        assertEquals(dock, boat.home)
        assertNull(dock.unit)
        assertFalse(boat.isReadyToMove)
        assertTrue(game.boatTargets(boat).isEmpty(), "one voyage a turn")
        // the home province still pays for boat and passenger
        val p = game.boatProvince(boat)!!
        assertEquals(Rules.TAX_BOAT + Rules.TAX_UNIT[1], game.seaUpkeep(p))
        // save and undo keep it at sea
        val back = assertNotNull(SaveGame.decode(game.save()))
        val b2 = back.field[far.index1, far.index2].unit
        assertNotNull(b2)
        assertTrue(b2.atSea && b2.hasCargo)
        assertEquals(0, b2.fraction)
        assertEquals(dock.index1, b2.home?.index1)
        assertEquals(game.save(), back.save())
        val after = game.takeSnapshot()
        game.restore(before)
        assertEquals(boat.kind, dock.unit?.kind)
        assertNull(far.unit)
        game.restore(after)
        val sailing = far.unit!!
        // next own turn: on to land, any land in reach
        game.endTurn(); game.endTurn()
        if (game.isWinter) return
        assertTrue(sailing.isReadyToMove)
        checkInvariants(game)
        val land = game.boatTargets(sailing).firstOrNull { it.active } ?: return
        assertTrue(game.sail(sailing, land))
        assertEquals(1, land.unit?.strength)
        assertFalse(sailing.hasCargo)
        if (sailing.anchored) {
            assertTrue((0 until 6).any { land.adjacent(it) === sailing.currentHex }, "anchored next to the landing")
        } else {
            assertFalse(sailing.atSea, "back at a dock after landing")
            assertNull(sailing.home)
        }
        assertTrue(land.numberOfFriendlyHexesNearby() > 0 || game.hasAnchoredBoatNearby(land, 0), "the landed unit is never left alone")
        checkInvariants(game)
    }

    @Test
    fun brokeKingdomsLoseTheirBoatsAtSea() {
        val f = fleet()
        val boat = f.boatHex.unit!!
        f.game.embark(f.peasant, f.boatHex)
        val sea = f.game.boatTargets(boat).first { !it.active }
        f.game.sail(boat, sea)
        f.game.boatProvince(boat)!!.money = -100
        // the turn comes back to kingdom 0 with no money: everything starves, the boat sinks
        f.game.endTurn(); f.game.endTurn()
        assertFalse(boat in f.game.units)
        assertNull(sea.unit)
    }

    @Test
    fun tapsSailABoat() {
        val f = fleet()
        val pc = PlayerController(f.game)
        f.game.embark(f.peasant, f.boatHex)
        val boat = f.boatHex.unit!!
        pc.tap(f.boatHex)
        assertEquals(boat, pc.selectedUnit, "one tap picks the boat")
        val sea = pc.moveZone.first { !it.active }
        assertTrue(sea.inMoveZone)
        pc.tap(sea)
        assertEquals(sea, boat.currentHex, "tapping highlighted sea sails there")
        assertNull(pc.selectedUnit)
        // the boat out at sea can be tapped (not ready until the next turn)
        pc.tap(sea)
        assertNotNull(pc.selectedProvince, "tapping it shows its home province")
        pc.undo()
        assertEquals(UnitKind.BOAT, f.boatHex.unit?.kind, "undo brings it back to the dock")
    }
}
