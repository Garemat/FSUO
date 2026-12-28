package io.github.garemat.fsuo.data

import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/*
 * What players create. It is stored as JSON on the phone.
 *
 * When adding a field to one of these classes, ALWAYS give it a default value. Otherwise
 * players' existing rosters and battles cannot be read after an update.
 */

@Serializable
data class Roster(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val factionId: String,
    val formatId: String,
    val command: RosterUnit,
    val units: List<RosterUnit> = emptyList(),
)

@Serializable
data class RosterUnit(val unitId: String, val equipment: List<String> = emptyList())

@Serializable
data class Battle(
    val rosterName: String,
    val factionId: String,
    val units: List<BattleUnit>,
    val round: Int = 1,
    val cp: Int,
    val co: Int,
    val rp: Int,
    val myVp: Int = 0,
    val enemyVp: Int = 0,
    /** Each grenade type can be used once per game by the whole army. */
    val grenadesUsed: Set<String> = emptySet(),
    val armyPassiveUsed: Boolean = false,
    val missionId: String? = null,
    val priority: String = "B",
    val priorityRolledRounds: Set<Int> = emptySet(),
    /** Objective letter to dial position. Positive is towards you, negative towards the opponent. */
    val dials: Map<String, Int> = emptyMap(),
    /** Objective letter to 1 (you) or -1 (opponent). Not present when neutral. */
    val owners: Map<String, Int> = emptyMap(),
    val scoredRounds: Set<Int> = emptySet(),
    val tasks: List<TaskProgress> = emptyList(),
    val drawnObjectives: List<String> = emptyList(),
    val keptObjectives: List<String> = emptyList(),
    val discardedObjectives: Set<String> = emptySet(),
    val scoredObjectives: Set<String> = emptySet(),
    val objectiveNotes: Map<String, String> = emptyMap(),
    val bonusObjectiveUsed: Boolean = false,
    val missionAboveAllUsed: Boolean = false,
    val finalDutyUsed: Boolean = false,
    val usedEvents: Set<String> = emptySet(),
    val activeEvents: List<String> = emptyList(),
    val notes: String = "",
)

@Serializable
data class BattleUnit(
    val unitId: String,
    val equipment: List<String> = emptyList(),
    val models: Int,
    val suppression: Int = 0,
    val ammo: Int? = null,
    val supply: Int? = null,
    val activated: Boolean = false,
    val orderedThisRound: Boolean = false,
    val storedOrders: Int = 0,
    val usedAbilities: Set<String> = emptySet(),
    /** Set when the unit has just become Broken, until the player deals with it. */
    val justBroken: Boolean = false,
)

@Serializable
data class TaskProgress(val mine: Int = 0, val theirs: Int = 0)

/** Reads and writes the player's data. A damaged file is set aside instead of crashing the app. */
class SavedData(private val folder: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    fun loadRosters(): List<Roster> = load("rosters.json", ROSTERS) ?: emptyList()
    fun saveRosters(rosters: List<Roster>) = save("rosters.json", ROSTERS, rosters)

    fun loadBattle(): Battle? = load("battle.json", Battle.serializer())
    fun saveBattle(battle: Battle?) {
        if (battle == null) AtomicFile(File(folder, "battle.json")).delete() else save("battle.json", Battle.serializer(), battle)
    }

    fun encodeRoster(roster: Roster): String = json.encodeToString(Roster.serializer(), roster)

    /** Returns null when the text is not a roster exported by this app. */
    fun decodeRoster(text: String): Roster? = try {
        json.decodeFromString(Roster.serializer(), text)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun <T> load(name: String, serializer: KSerializer<T>): T? {
        val file = File(folder, name)
        val text = try {
            AtomicFile(file).readFully().decodeToString()
        } catch (_: IOException) {
            return null // Nothing saved yet
        }
        return try {
            json.decodeFromString(serializer, text)
        } catch (_: SerializationException) {
            file.copyTo(File(folder, "$name.damaged"), overwrite = true)
            null
        }
    }

    private fun <T> save(name: String, serializer: KSerializer<T>, value: T) {
        val file = AtomicFile(File(folder, name))
        val stream = file.startWrite()
        try {
            stream.write(json.encodeToString(serializer, value).encodeToByteArray())
            file.finishWrite(stream)
        } catch (problem: IOException) {
            file.failWrite(stream)
            throw problem
        }
    }

    private companion object {
        val ROSTERS = kotlinx.serialization.builtins.ListSerializer(Roster.serializer())
    }
}
