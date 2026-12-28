package io.github.garemat.fsuo.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The game content, exactly as FSUO-backend publishes it in compendium.json.
 *
 * Nothing in the app should hard-code points, stats or rules text: read them from here.
 * Fields with a default value may be missing from the file; the others must be present.
 */
@Serializable
data class GameData(
    val schemaVersion: Int,
    val version: String,
    val config: GameConfig,
    val factions: List<Faction>,
    val units: List<GameUnit>,
    val sharedAbilities: List<Ability>,
    val equipment: List<Equipment>,
    val objectives: List<Objective>,
    val events: List<EventCard>,
    val missions: List<Mission>,
    val rules: List<RulePage>,
) {
    private val unitsById by lazy { units.associateBy { it.id } }
    private val equipmentById by lazy { equipment.associateBy { it.id } }
    private val sharedById by lazy { sharedAbilities.associateBy { it.id } }

    fun unit(id: String): GameUnit? = unitsById[id]
    fun equipment(id: String): Equipment? = equipmentById[id]
    fun faction(id: String): Faction? = factions.find { it.id == id }
    fun objective(id: String): Objective? = objectives.find { it.id == id }
    fun event(id: String): EventCard? = events.find { it.id == id }
    fun mission(id: String?): Mission? = missions.find { it.id == id }
    fun format(id: String): GameFormat = config.formats.find { it.id == id } ?: config.formats.first()
    fun commandOf(factionId: String): GameUnit = units.first { it.faction == factionId && it.command }

    /** A unit's own abilities followed by the ones it shares with other units. */
    fun abilitiesOf(unit: GameUnit): List<Ability> = unit.abilities + unit.sharedAbilities.mapNotNull { sharedById[it] }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): GameData = json.decodeFromString(text)
    }
}

@Serializable
data class GameConfig(
    val edition: String,
    val rulesDate: String,
    val setting: String,
    val formats: List<GameFormat>,
    val uniqueUnits: Boolean,
    val resources: Resources,
    val suppression: SuppressionRules,
    val dice: DiceRules,
    val scoring: Scoring,
    val eventRounds: Map<String, List<Int>>,
    val rounds: List<RoundInfo>,
)

@Serializable
data class GameFormat(val id: String, val name: String, val points: Int, val freeCommand: Boolean)

@Serializable
data class Resources(val cp: Int, val cpCarry: Int, val co: Int, val rp: Int, val storedOrders: Int)

@Serializable
data class SuppressionRules(val max: Int, val ordinary: Thresholds, val elite: Thresholds)

/** The lowest Suppression at which each state begins. */
@Serializable
data class Thresholds(val shaken: Int, val pinned: Int, val broken: Int)

@Serializable
data class DiceRules(val success: Int, val maxPositiveModifier: Int)

@Serializable
data class Scoring(
    val priorityVp: Int,
    val standardVp: Int,
    val taskVp: Int,
    val sectorVp: Int,
    val secondaryDraw: Int,
    val secondaryKeep: Int,
    val secondaryCap: Int,
    val secondaryCapWithBonus: Int,
    val dialMax: Int,
    val priorityRollRounds: List<Int>,
)

@Serializable
data class RoundInfo(val title: String, val text: String)

@Serializable
data class Faction(
    val id: String,
    val name: String,
    val code: String,
    val order: Int,
    val status: String,
    val title: String,
    val quote: String,
    val identity: String,
    val history: List<String>,
    val armyPassive: Ability? = null,
    val synergy: Synergy? = null,
)

@Serializable
data class Synergy(val name: String, val units: List<String>, val text: String, val status: String? = null)

@Serializable
data class GameUnit(
    val id: String,
    val name: String,
    val faction: String,
    val order: Int,
    val role: String,
    val command: Boolean,
    val elite: Boolean,
    val expansion: Boolean,
    val points: Int,
    val models: Int,
    val oe: Int,
    val de: Int,
    val e: Int,
    val move: Int,
    val sprint: Int,
    val weapon: Weapon? = null,
    val ammo: Int? = null,
    val supply: Int? = null,
    val grenades: List<String>,
    val slots: Int,
    val missionRoles: List<String>,
    val abilities: List<Ability>,
    val sharedAbilities: List<String>,
    val notes: List<String> = emptyList(),
    val source: String? = null,
    val status: String? = null,
)

@Serializable
data class Weapon(val `class`: String, val range: Int)

@Serializable
data class Ability(
    val id: String? = null,
    val name: String,
    val text: String,
    /** "round", "battle", or null when there is no use limit to track. */
    val frequency: String? = null,
    val status: String? = null,
)

@Serializable
data class Equipment(
    val id: String,
    val name: String,
    val order: Int,
    val points: Int,
    val text: String,
    val status: String? = null,
    val effects: Effects = Effects(),
    /** When not empty, only units with one of these weapons may take the item. */
    val weaponClasses: List<String> = emptyList(),
    /** Items in the same group cannot be combined on one unit. */
    val group: String? = null,
)

@Serializable
data class Effects(
    val oe: Int = 0,
    val de: Int = 0,
    val e: Int = 0,
    val move: Int = 0,
    val sprint: Int = 0,
    val rangeMultiplier: Int = 1,
    val secureDistance: Int = 1,
    val storedOrders: Int = 0,
    val objectiveDraw: Int = 0,
)

@Serializable
data class Objective(
    val id: String,
    val number: Int,
    val name: String,
    val vp: Int,
    val text: String,
    val redrawIf: String? = null,
    val status: String? = null,
)

@Serializable
data class EventCard(
    val id: String,
    val deck: String,
    val number: Int,
    val name: String,
    val text: String,
    val status: String? = null,
    /** Cards that cannot be active at the same time as this one. */
    val excludes: List<String> = emptyList(),
)

@Serializable
data class Mission(
    val id: String,
    val number: Int,
    val name: String,
    val subtitle: String,
    val brief: String,
    val layout: String,
    val objectives: Map<String, String>,
    val prioritySectors: List<String>,
    val scenarioRule: String,
    val scenarioRuleStatus: String? = null,
    val tasks: List<MissionTask>,
    val tasksStatus: String? = null,
)

@Serializable
data class MissionTask(val role: String, val objective: String)

@Serializable
data class RulePage(
    val id: String,
    val chapter: String,
    val title: String,
    val status: String,
    val pages: String = "",
    val updated: String? = null,
    val tags: List<String> = emptyList(),
    val body: String,
)
