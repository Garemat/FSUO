package io.github.garemat.fsuo

import io.github.garemat.fsuo.data.RosterUnit
import io.github.garemat.fsuo.game.RosterRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Values are read from the game data, so ordinary balance changes do not break these tests. */
@RunWith(RobolectricTestRunner::class)
class RosterRulesTest {
    private val data = realGameData()
    private val rules = RosterRules(data)
    private val roster = rules.newRoster("Test", "usa")
    private val squads = data.units.filter { it.faction == "usa" && !it.command }

    @Test fun `command is free but its equipment is not`() {
        assertEquals(0, rules.cost(roster))
        val item = data.equipment.first { it.points > 0 && it.weaponClasses.isEmpty() }
        val equipped = roster.copy(command = roster.command.copy(equipment = listOf(item.id)))
        assertEquals(item.points, rules.cost(equipped))
    }

    @Test fun `the same unit cannot be added twice`() {
        val unit = squads.first()
        assertNull(rules.whyNotAdd(roster, unit))
        assertEquals("Already in force", rules.whyNotAdd(roster.copy(units = listOf(RosterUnit(unit.id))), unit))
    }

    @Test fun `units over the points limit are refused`() {
        var full = roster
        for (unit in squads) if (rules.whyNotAdd(full, unit) == null) full = full.copy(units = full.units + RosterUnit(unit.id))
        assertTrue(rules.cost(full) <= rules.limit(full))
        val leftOut = squads.first { unit -> full.units.none { it.unitId == unit.id } }
        assertEquals("Not enough points", rules.whyNotAdd(full, leftOut))
        assertTrue(rules.problems(full).isEmpty())
    }

    @Test fun `equipment respects slots, groups and weapon classes`() {
        val unit = squads.first { it.slots == 1 && it.weapon?.`class` == "Focused" }
        val entry = RosterUnit(unit.id)
        val with = roster.copy(units = listOf(entry))
        val plain = data.equipment.first { it.weaponClasses.isEmpty() }
        val rangefinder = data.equipment.first { it.weaponClasses.isNotEmpty() }
        assertNull(rules.whyNotEquip(with, entry, plain))
        assertNull(rules.whyNotEquip(with, entry, rangefinder))
        assertEquals("No free slot", rules.whyNotEquip(with, entry.copy(equipment = listOf(rangefinder.id)), plain))
        val heavy = squads.first { it.weapon != null && it.weapon.`class` !in rangefinder.weaponClasses }
        assertNotNull(rules.whyNotEquip(with, RosterUnit(heavy.id), rangefinder))
    }

    @Test fun `equipment changes stats`() {
        val unit = squads.first { it.weapon != null }
        val item = data.equipment.first { it.effects.rangeMultiplier == 2 }
        assertEquals(unit.weapon!!.range * 2, rules.stats(unit, listOf(item.id)).range)
        val radio = data.equipment.first { it.effects.storedOrders > 0 }
        assertEquals(data.config.resources.storedOrders + 1, rules.stats(unit, listOf(radio.id)).storedOrders)
    }

    @Test fun `units removed from the game are reported, not crashed on`() {
        val old = roster.copy(units = listOf(RosterUnit("usa-deleted-unit", listOf("deleted-item"))))
        assertEquals(1, rules.problems(old).size)
        assertTrue(rules.asText(old).contains("Unknown unit"))
    }
}
