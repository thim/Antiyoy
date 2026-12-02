package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FogTest {
    @Test
    fun withoutFogEverythingIsVisible() {
        val game = Game.create(GameConfig(fractionsQuantity = 3, seed = 2))
        assertEquals(game.field.activeHexes.size, game.visibleHexes(0).size)
    }

    @Test
    fun fogFollowsTheOriginalRadii() {
        val game = Game.create(GameConfig(fractionsQuantity = 3, levelSize = LevelSize.MEDIUM, seed = 2, fogOfWar = true))
        val seen = game.visibleHexes(0)
        val own = game.field.activeHexes.filter { it.fraction == 0 }
        assertTrue(seen.containsAll(own), "own land is always visible")
        assertTrue(seen.size < game.field.activeHexes.size, "something is hidden on a medium map")
        for (h in game.field.activeHexes) {
            val near = own.any { o -> game.field.distance(o, h) <= Fog.sightOf(o) }
            assertEquals(near, h in seen, "hex ${h.index1},${h.index2}")
        }
        // the castle sees 4 hexes away
        val castle = own.first { it.objectInside == Obj.TOWN }
        assertTrue(game.field.activeHexes.filter { game.field.distance(castle, it) == 4 }.all { it in seen })
    }

    @Test
    fun aUnitLightsFurtherThanBareLand() {
        for (seed in 1L..60L) {
            val game = Game.create(GameConfig(fractionsQuantity = 3, levelSize = LevelSize.BIG, seed = seed, fogOfWar = true))
            val p = game.provinces.firstOrNull { it.fraction == 0 } ?: continue
            val seen = game.visibleHexes(0)
            val edge = p.hexList.firstOrNull { h -> h.isFree() && game.field.activeHexes.any { game.field.distance(h, it) == 2 && it !in seen } } ?: continue
            p.money = 100
            assertTrue(game.buildUnit(p, edge, 1))
            assertTrue(game.visibleHexes(0).size > seen.size)
            return
        }
        error("no map with an unlit hex two steps from the border")
    }

    @Test
    fun fogIsSaved() {
        val game = Game.create(GameConfig(seed = 9, fogOfWar = true))
        val loaded = assertNotNull(SaveGame.decode(game.save()))
        assertTrue(loaded.config.fogOfWar)
        assertFalse(assertNotNull(SaveGame.decode(Game.create(GameConfig(seed = 9)).save())).config.fogOfWar)
    }

    @Test
    fun fogHidesTheSeaAndFarIslands() {
        val game = Game.create(GameConfig(fractionsQuantity = 3, playersNumber = 1, levelSize = LevelSize.MEDIUM, seed = 7, archipelago = true, fogOfWar = true))
        val seen = game.visibleHexes(0)
        assertTrue(seen.any { !it.active }, "the sea around our land is in sight")
        val far = game.field.activeHexes.filter { it.fraction != 0 && game.field.activeHexes.filter { o -> o.fraction == 0 }.all { o -> game.field.distance(o, it) > 7 } }
        assertTrue(far.isNotEmpty())
        assertTrue(far.none { it in seen }, "far islands stay hidden")
        val farSea = game.field.cells.flatMap { it.asIterable() }.filter { h -> !h.active && game.field.activeHexes.filter { o -> o.fraction == 0 }.all { o -> game.field.distance(o, h) > 7 } }
        assertTrue(farSea.none { it in seen }, "so does the sea far away")
    }
}
