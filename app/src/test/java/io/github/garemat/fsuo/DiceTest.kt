package io.github.garemat.fsuo

import io.github.garemat.fsuo.data.DiceRules
import io.github.garemat.fsuo.game.Dice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiceTest {
    private val dice = Dice(DiceRules(success = 4, maxPositiveModifier = 2))

    @Test fun `pool caps bonuses at two and never drops below one`() {
        assertEquals(5, dice.pool(3, 4))
        assertEquals(1, dice.pool(2, -5))
    }

    @Test fun `ranged results follow the rulebook`() {
        assertEquals(1, dice.ranged(listOf(5, 4, 3, 2), listOf(4, 2, 1)).suppression) // the worked example
        assertEquals(1, dice.ranged(listOf(4), listOf(5)).suppression) // tie
        assertEquals(0, dice.ranged(listOf(1, 4), listOf(5, 5)).suppression) // defender wins
        assertEquals(3, dice.ranged(listOf(6, 6), listOf(1)).suppression) // margin 2, one critical bonus only
        assertEquals(1, dice.ranged(listOf(5), listOf(5, 5), criticalOn = 5).suppression)
    }

    @Test fun `rally removes one for 4 or 5 and two for a 6`() {
        assertEquals(4, dice.rallied(listOf(1, 3, 4, 5, 6)))
    }

    @Test fun `rolls are between 1 and 6`() {
        val rolls = dice.roll(500)
        assertEquals(500, rolls.size)
        assertTrue(rolls.all { it in 1..6 })
    }
}
