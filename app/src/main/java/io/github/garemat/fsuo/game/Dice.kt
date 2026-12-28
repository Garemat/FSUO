package io.github.garemat.fsuo.game

import io.github.garemat.fsuo.data.DiceRules
import kotlin.random.Random

data class OpposedResult(
    val attack: List<Int>,
    val defence: List<Int>,
    val attackSuccesses: Int,
    val defenceSuccesses: Int,
    val critical: Boolean,
    /** Suppression on the defender. Always 0 for Close Assault. */
    val suppression: Int,
)

/** Dice maths from the rulebook. */
class Dice(private val rules: DiceRules, private val random: Random = Random.Default) {

    fun roll(count: Int): List<Int> = List(count) { random.nextInt(1, 7) }

    fun d3(): Int = random.nextInt(1, 4)

    /** Final pool: positive modifiers are capped, and a unit always rolls at least one die. */
    fun pool(base: Int, modifier: Int): Int = (base + modifier.coerceAtMost(rules.maxPositiveModifier)).coerceAtLeast(1)

    fun successes(dice: List<Int>): Int = dice.count { it >= rules.success }

    /**
     * Attacker wins: Suppression equal to the margin. Tie: 1. Defender wins: 0.
     * A critical adds 1 more, once per attack, whatever the result.
     */
    fun ranged(attack: List<Int>, defence: List<Int>, criticalOn: Int = 6): OpposedResult {
        val hits = successes(attack)
        val saves = successes(defence)
        val critical = attack.any { it >= criticalOn }
        val margin = if (hits > saves) hits - saves else if (hits == saves) 1 else 0
        return OpposedResult(attack, defence, hits, saves, critical, margin + if (critical) 1 else 0)
    }

    fun closeAssault(attack: List<Int>, defence: List<Int>): OpposedResult =
        OpposedResult(attack, defence, successes(attack), successes(defence), critical = false, suppression = 0)

    /** Suppression removed by a Rally: 4 or 5 removes one, a 6 removes two. */
    fun rallied(dice: List<Int>): Int = dice.count { it >= rules.success } + dice.count { it == 6 }
}
