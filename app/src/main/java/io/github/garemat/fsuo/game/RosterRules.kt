package io.github.garemat.fsuo.game

import io.github.garemat.fsuo.data.Equipment
import io.github.garemat.fsuo.data.GameData
import io.github.garemat.fsuo.data.GameUnit
import io.github.garemat.fsuo.data.Roster
import io.github.garemat.fsuo.data.RosterUnit

/** A unit's stats after equipment. */
data class Stats(
    val oe: Int,
    val de: Int,
    val e: Int,
    val move: Int,
    val sprint: Int,
    val range: Int?,
    val secureDistance: Int,
    val storedOrders: Int,
)

/** Force-building rules. Everything here is plain logic with no screens, so it is easy to test. */
class RosterRules(private val data: GameData) {

    fun newRoster(name: String, factionId: String, formatId: String = data.config.formats.first().id) =
        Roster(name = name, factionId = factionId, formatId = formatId, command = RosterUnit(data.commandOf(factionId).id))

    fun limit(roster: Roster): Int = data.format(roster.formatId).points

    fun cost(roster: Roster): Int {
        val commandPoints = if (data.format(roster.formatId).freeCommand) 0 else data.unit(roster.command.unitId)?.points ?: 0
        return commandPoints + equipmentCost(roster.command) + roster.units.sumOf { unitCost(it) }
    }

    fun unitCost(unit: RosterUnit): Int = (data.unit(unit.unitId)?.points ?: 0) + equipmentCost(unit)

    fun equipmentCost(unit: RosterUnit): Int = unit.equipment.sumOf { data.equipment(it)?.points ?: 0 }

    /** Why this unit cannot be added, or null when it can. */
    fun whyNotAdd(roster: Roster, unit: GameUnit): String? = when {
        unit.command -> "Command is already included"
        data.config.uniqueUnits && roster.units.any { it.unitId == unit.id } -> "Already in force"
        cost(roster) + unit.points > limit(roster) -> "Not enough points"
        else -> null
    }

    /** Why this item cannot be equipped, or null when it can. */
    fun whyNotEquip(roster: Roster, rosterUnit: RosterUnit, item: Equipment): String? {
        val unit = data.unit(rosterUnit.unitId) ?: return "Unit no longer exists"
        val weapon = unit.weapon?.`class`
        return when {
            item.id in rosterUnit.equipment -> "Already equipped"
            rosterUnit.equipment.size >= unit.slots -> "No free slot"
            item.group != null && rosterUnit.equipment.any { data.equipment(it)?.group == item.group } -> "One ${item.group} item only"
            item.weaponClasses.isNotEmpty() && weapon == null -> "Weapon class not printed"
            item.weaponClasses.isNotEmpty() && weapon !in item.weaponClasses -> "${item.weaponClasses.joinToString(" or ")} only"
            cost(roster) + item.points > limit(roster) -> "Not enough points"
            else -> null
        }
    }

    /** Problems with a finished roster. They can appear when the game data changes after it was built. */
    fun problems(roster: Roster): List<String> = buildList {
        val over = cost(roster) - limit(roster)
        if (over > 0) add("$over points over the limit.")
        val all = listOf(roster.command) + roster.units
        if (all.any { data.unit(it.unitId) == null }) add("A unit has been removed from the game. Remove it from this force.")
        if (data.config.uniqueUnits && roster.units.groupBy { it.unitId }.any { it.value.size > 1 }) add("The same unit is included twice.")
        for (entry in all) {
            val unit = data.unit(entry.unitId) ?: continue
            if (entry.equipment.size > unit.slots) add("${unit.name} has too much equipment.")
            if (entry.equipment.any { data.equipment(it) == null }) add("${unit.name} has equipment that is no longer in the game.")
        }
    }

    fun stats(unit: GameUnit, equipment: List<String>): Stats {
        val effects = equipment.mapNotNull { data.equipment(it)?.effects }
        return Stats(
            oe = unit.oe + effects.sumOf { it.oe },
            de = unit.de + effects.sumOf { it.de },
            e = unit.e + effects.sumOf { it.e },
            move = (unit.move + effects.sumOf { it.move }).coerceAtLeast(0),
            sprint = (unit.sprint + effects.sumOf { it.sprint }).coerceAtLeast(0),
            range = unit.weapon?.let { weapon -> effects.fold(weapon.range) { range, effect -> range * effect.rangeMultiplier } },
            secureDistance = effects.maxOfOrNull { it.secureDistance } ?: 1,
            storedOrders = data.config.resources.storedOrders + effects.sumOf { it.storedOrders },
        )
    }

    /** A plain-text list for sharing in a chat. */
    fun asText(roster: Roster): String = buildString {
        fun line(entry: RosterUnit, points: String) {
            appendLine("• ${data.unit(entry.unitId)?.name ?: "Unknown unit"} ($points)")
            entry.equipment.forEach { id -> data.equipment(id)?.let { appendLine("   + ${it.name} (${it.points})") } }
        }
        val format = data.format(roster.formatId)
        appendLine("${roster.name} · ${data.faction(roster.factionId)?.name}")
        appendLine("${cost(roster)}/${limit(roster)} points · ${format.name}")
        appendLine()
        val commandPoints = data.unit(roster.command.unitId)?.points
        line(roster.command, if (format.freeCommand) "Command, free" else "Command, $commandPoints")
        roster.units.forEach { line(it, "${data.unit(it.unitId)?.points ?: "?"}") }
    }.trim()
}
