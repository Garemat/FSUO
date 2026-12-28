package io.github.garemat.fsuo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.garemat.fsuo.FsuoApplication
import io.github.garemat.fsuo.data.Battle
import io.github.garemat.fsuo.data.Roster
import io.github.garemat.fsuo.game.BattleRules
import io.github.garemat.fsuo.game.Dice
import io.github.garemat.fsuo.game.RosterRules
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Holds everything the screens show, and saves every change straight away. */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FsuoApplication
    val data = app.gameData
    val rosterRules = RosterRules(data)
    val battleRules = BattleRules(data)
    val dice = Dice(data.config.dice)

    private val _rosters = MutableStateFlow(app.savedData.loadRosters())
    val rosters: StateFlow<List<Roster>> = _rosters.asStateFlow()

    private val _battle = MutableStateFlow(app.savedData.loadBattle())
    val battle: StateFlow<Battle?> = _battle.asStateFlow()

    private val history = ArrayDeque<Battle>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // One at a time, in order, and not cut short when the screen closes.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val saving = CoroutineScope(Dispatchers.IO.limitedParallelism(1))

    // ---- Forces ----

    fun createRoster(name: String, factionId: String, formatId: String): Roster {
        val roster = rosterRules.newRoster(name.trim().ifEmpty { "New force" }, factionId, formatId)
        setRosters(_rosters.value + roster)
        return roster
    }

    fun updateRoster(id: String, change: (Roster) -> Roster) = setRosters(_rosters.value.map { if (it.id == id) change(it) else it })

    fun deleteRoster(id: String) = setRosters(_rosters.value.filterNot { it.id == id })

    fun copyRoster(roster: Roster) =
        setRosters(_rosters.value + roster.copy(id = UUID.randomUUID().toString(), name = "${roster.name} copy"))

    fun exportText(roster: Roster): String = app.savedData.encodeRoster(roster)

    fun importRoster(text: String?) {
        val roster = text?.let(app.savedData::decodeRoster)
        if (roster == null || data.faction(roster.factionId) == null) {
            showMessage("That file is not a force saved by this app.")
            return
        }
        setRosters(_rosters.value + roster.copy(id = UUID.randomUUID().toString()))
        showMessage("Imported ${roster.name}.")
    }

    private fun setRosters(rosters: List<Roster>) {
        _rosters.value = rosters
        save { app.savedData.saveRosters(rosters) }
    }

    // ---- Battle ----

    fun startBattle(roster: Roster) {
        clearHistory()
        setBattle(battleRules.start(roster))
    }

    fun endBattle() {
        clearHistory()
        setBattle(null)
    }

    /** Applies a change to the battle and remembers the previous state for Undo. */
    fun play(change: BattleRules.(Battle) -> Battle) {
        val before = _battle.value ?: return
        val after = battleRules.change(before)
        if (after == before) return
        history.addLast(before)
        if (history.size > UNDO_STEPS) history.removeFirst()
        _canUndo.value = true
        setBattle(after)
    }

    /** Notes save as you type, without filling up Undo. */
    fun setNotes(text: String) {
        _battle.value?.let { setBattle(it.copy(notes = text)) }
    }

    fun setObjectiveNote(id: String, text: String) {
        _battle.value?.let { setBattle(it.copy(objectiveNotes = it.objectiveNotes + (id to text))) }
    }

    fun undo() {
        val previous = history.removeLastOrNull() ?: return
        _canUndo.value = history.isNotEmpty()
        val current = _battle.value
        setBattle(previous.copy(notes = current?.notes ?: previous.notes, objectiveNotes = current?.objectiveNotes ?: previous.objectiveNotes))
    }

    private fun clearHistory() {
        history.clear()
        _canUndo.value = false
    }

    private fun setBattle(battle: Battle?) {
        _battle.value = battle
        save { app.savedData.saveBattle(battle) }
    }

    // ---- Messages ----

    fun showMessage(text: String) { _message.value = text }
    fun messageShown() { _message.value = null }

    private fun save(action: () -> Unit) {
        saving.launch {
            try {
                action()
            } catch (_: IOException) {
                viewModelScope.launch { showMessage("Could not save. Check that the phone has free storage.") }
            }
        }
    }

    private companion object {
        const val UNDO_STEPS = 30
    }
}
