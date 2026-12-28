package io.github.garemat.fsuo

import io.github.garemat.fsuo.data.Battle
import io.github.garemat.fsuo.data.RosterUnit
import io.github.garemat.fsuo.game.BattleRules
import io.github.garemat.fsuo.game.RosterRules
import io.github.garemat.fsuo.game.UnitState
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BattleRulesTest {
    private val data = realGameData()
    private val rules = BattleRules(data, Random(1))
    private val ordinary = data.units.first { !it.elite && !it.command && it.models > 1 && it.ammo != null }
    private val elite = data.units.first { it.elite && it.faction == ordinary.faction }
    private val battle: Battle = rules.start(
        RosterRules(data).newRoster("Test", ordinary.faction).copy(units = listOf(RosterUnit(ordinary.id), RosterUnit(elite.id))),
    )
    private val unit = 1 // position of the ordinary unit; 0 is Command

    private fun Battle.toRound(target: Int): Battle = generateSequence(this) { rules.nextRound(it) }.first { it.round == target }

    @Test fun `ordinary and elite units break at different points`() {
        fun states(index: Int) = (0..5).map { s ->
            val changed = rules.changeSuppression(battle, index, s)
            rules.state(data.unit(changed.units[index].unitId)!!, changed.units[index])
        }
        assertEquals(
            listOf(UnitState.STEADY, UnitState.STEADY, UnitState.SHAKEN, UnitState.PINNED, UnitState.BROKEN, UnitState.BROKEN),
            states(1),
        )
        val tough = listOf(UnitState.STEADY, UnitState.STEADY, UnitState.SHAKEN, UnitState.SHAKEN, UnitState.PINNED, UnitState.BROKEN)
        assertEquals(tough, states(2))
        assertEquals(tough, states(0))
    }

    @Test fun `suppression stays between 0 and 5`() {
        assertEquals(5, rules.changeSuppression(battle, unit, 9).units[unit].suppression)
        assertEquals(0, rules.changeSuppression(battle, unit, -3).units[unit].suppression)
    }

    @Test fun `becoming Broken asks for one model once`() {
        val broken = rules.changeSuppression(battle, unit, 4)
        assertTrue(broken.units[unit].justBroken)
        val resolved = rules.resolveBroken(broken, unit, removeModel = true)
        assertEquals(ordinary.models - 1, resolved.units[unit].models)
        assertFalse(rules.changeSuppression(resolved, unit, 1).units[unit].justBroken)
        assertFalse(rules.changeSuppression(broken, unit, -1).units[unit].justBroken)
    }

    @Test fun `each lost model costs one die but never below one`() {
        val hurt = rules.changeModels(battle, unit, -1)
        assertEquals((ordinary.oe - 1).coerceAtLeast(1), rules.currentStats(ordinary, hurt.units[unit]).oe)
        val nearlyGone = battle.units[unit].copy(models = 1)
        assertTrue(rules.currentStats(ordinary, nearlyGone).de >= 1)
    }

    @Test fun `a new round refreshes resources and carries one CP`() {
        val r = data.config.resources
        val next = rules.nextRound(battle.copy(cp = 4, co = 0, rp = 0))
        assertEquals(r.cp + r.cpCarry, next.cp)
        assertEquals(r.co, next.co)
        assertEquals(r.rp, next.rp)
        assertEquals(6, battle.toRound(6).round)
        assertEquals(6, rules.nextRound(battle.toRound(6)).round)
    }

    @Test fun `stored orders survive the round but the once-per-round limit resets`() {
        val ordered = rules.issueOrder(battle, unit)
        assertEquals(battle.co - 1, ordered.co)
        assertEquals(1, ordered.units[unit].storedOrders)
        assertFalse(rules.canReceiveOrder(ordered, unit))
        val next = rules.nextRound(ordered)
        assertEquals(1, next.units[unit].storedOrders)
        assertTrue(rules.canReceiveOrder(next, unit))
        assertFalse(rules.canReceiveOrder(rules.issueOrder(next, unit).toRound(3), unit)) // two stored is the limit
        assertFalse("Command cannot order itself", rules.canReceiveOrder(battle, 0))
        assertFalse("Broken units cannot be ordered", rules.canReceiveOrder(rules.changeSuppression(battle, unit, 4), unit))
    }

    @Test fun `once per round abilities reset and once per battle abilities do not`() {
        val withBoth = data.units.first { u -> data.abilitiesOf(u).map { it.frequency }.containsAll(listOf("round", "battle")) }
        val start = rules.start(RosterRules(data).newRoster("T", withBoth.faction).copy(units = listOf(RosterUnit(withBoth.id))))
        val index = if (withBoth.command) 0 else 1
        val limited = data.abilitiesOf(withBoth).filter { it.frequency != null }
        val used = limited.fold(start) { b, ability -> rules.toggleAbility(b, index, ability) }
        assertEquals(limited.filter { it.frequency == "battle" }.map { it.name }.toSet(), rules.nextRound(used).units[index].usedAbilities)
    }

    @Test fun `objectives stay owned until the dial returns to zero`() {
        val won = rules.turnDial(battle, "A", 3)
        assertEquals(1, won.owners["A"])
        assertEquals(1, rules.turnDial(won, "A", -2).owners["A"])
        assertNull(rules.turnDial(won, "A", -3).owners["A"])
        assertEquals(-1, rules.turnDial(won, "A", -6).owners["A"])
        assertEquals(3, rules.turnDial(won, "A", 5).dials["A"])
    }

    @Test fun `primary scoring happens once per round and values the priority objective higher`() {
        val held = rules.turnDial(rules.turnDial(battle, "B", 3), "A", -3)
        val scored = rules.scorePrimary(held)
        assertEquals(data.config.scoring.priorityVp, scored.myVp)
        assertEquals(data.config.scoring.standardVp, scored.enemyVp)
        assertEquals(scored, rules.scorePrimary(scored))
    }

    @Test fun `priority moves to a different objective in rounds 2, 4 and 6 only`() {
        assertFalse(rules.canRollPriority(battle))
        val two = battle.toRound(2)
        repeat(20) { assertTrue(rules.rollPriority(two).priority != two.priority) }
        assertFalse(rules.canRollPriority(rules.rollPriority(two)))
        assertFalse(rules.canRollPriority(battle.toRound(3)))
    }

    @Test fun `specialist tasks pay the first side to finish`() {
        val mission = rules.chooseMission(battle, data.missions.first().id)
        val done = rules.changeTask(rules.changeTask(mission, 0, mine = false, by = 2), 0, mine = true, by = 3)
        assertEquals(data.config.scoring.taskVp, done.myVp)
        assertEquals(done, rules.changeTask(done, 0, mine = false, by = 1))
    }

    @Test fun `secondaries draw three, keep two and score once`() {
        val drawn = rules.drawObjectives(battle)
        assertEquals(3, drawn.drawnObjectives.distinct().size)
        val kept = drawn.drawnObjectives.fold(drawn) { b, id -> rules.toggleKeep(b, id) }
        assertEquals(2, kept.keptObjectives.size)
        val id = kept.keptObjectives.first()
        val scored = rules.scoreObjective(kept, id)
        assertEquals(data.objective(id)!!.vp, scored.myVp)
        assertEquals(scored, rules.scoreObjective(scored, id))
        assertEquals(0, rules.undoScoreObjective(scored, id).myVp)
    }

    @Test fun `redrawn objectives do not come back`() {
        var b = rules.drawObjectives(battle)
        val rejected = mutableSetOf<String>()
        repeat(20) {
            val id = b.drawnObjectives.first()
            rejected += id
            b = rules.redrawObjective(b, id)
            assertTrue(b.drawnObjectives.none { it in rejected })
            assertEquals(3, b.drawnObjectives.size)
        }
    }

    @Test fun `event cards never repeat and exclusive weather is never active together`() {
        assertEquals(battle, rules.drawEvent(battle, "main")) // Round 1: deck closed
        var b = battle.toRound(2)
        repeat(100) { b = rules.drawEvent(b, "main") }
        assertEquals(b.activeEvents.size, b.activeEvents.toSet().size)
        assertTrue(b.activeEvents.none { id -> data.event(id)!!.excludes.any { it in b.activeEvents } })
    }

    @Test fun `restart keeps the force and mission but clears progress`() {
        val mission = rules.chooseMission(battle, data.missions.last().id)
        val played = rules.scorePrimary(rules.turnDial(rules.changeModels(mission, unit, -1).toRound(4), "A", 3))
        assertEquals(mission, rules.restart(played))
    }
}
