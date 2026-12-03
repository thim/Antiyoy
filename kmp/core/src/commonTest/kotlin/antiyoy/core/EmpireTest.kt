package antiyoy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmpireTest {
    /** Kingdom 0 takes [share] of the land (the hexes nearest its capital), the rest left as generated. */
    private fun grown(newRules: Boolean, share: Double): Game {
        val g = Game.create(GameConfig(fractionsQuantity = 3, playersNumber = 0, levelSize = LevelSize.MEDIUM, seed = 9, newPieces = newRules))
        val cap = g.provinces.first { it.fraction == 0 }.getCapital()
        val want = (share * g.field.activeHexes.size).toInt()
        for (h in g.field.activeHexes.sortedBy { g.field.distance(it, cap) }.take(want)) {
            if (h.objectInside == Obj.TOWN && h.fraction != 0) h.objectInside = Obj.NONE
            h.unit?.let { g.units.remove(it); h.unit = null }
            h.setFractionTracked(0)
        }
        g.detectProvinces()
        g.notifyChanged()
        return g
    }

    @Test
    fun anEmpireYieldsLessBeyondItsShare() {
        val g = grown(newRules = true, share = 0.6)
        assertEquals(0, g.empire)
        val land = g.field.activeHexes.size
        val held = g.field.activeHexes.count { it.fraction == 0 }
        val expectedLoss = (held - Rules.EMPIRE_SHARE * land) * (1 - Rules.EMPIRE_EXCESS_YIELD)
        val cut = g.provinces.filter { it.fraction == 0 }.sumOf { g.empireCut(it) }
        assertTrue(cut > 0)
        assertTrue(kotlin.math.abs(cut - expectedLoss) <= g.provinces.count { it.fraction == 0 }, "cut $cut vs $expectedLoss")
        // the others are untouched
        assertTrue(g.provinces.filter { it.fraction != 0 }.all { g.empireCut(it) == 0 })
    }

    @Test
    fun smallKingdomsAndClassicRulesHaveNoEmpire() {
        assertEquals(-1, grown(newRules = true, share = 0.3).empire)
        assertEquals(-1, grown(newRules = false, share = 0.6).empire, "classic rules: as in the original")
    }
}
