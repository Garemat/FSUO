package io.github.garemat.fsuo.game

import io.github.garemat.fsuo.data.Ability
import io.github.garemat.fsuo.data.Battle
import io.github.garemat.fsuo.data.BattleUnit
import io.github.garemat.fsuo.data.EventCard
import io.github.garemat.fsuo.data.GameData
import io.github.garemat.fsuo.data.GameUnit
import io.github.garemat.fsuo.data.Objective
import io.github.garemat.fsuo.data.Roster
import io.github.garemat.fsuo.data.RosterUnit
import io.github.garemat.fsuo.data.TaskProgress
import kotlin.random.Random

enum class UnitState(val label: String, val effect: String) {
    STEADY("Steady", "No penalty."),
    SHAKEN("Shaken", "−1 die on relevant tests. No Sprint."),
    PINNED("Pinned", "−1 die on relevant tests. No Move, Sprint or free movement."),
    BROKEN("Broken", "Must Rally before anything else."),
    REMOVED("Removed", "Out of the battle."),
}

val OBJECTIVES = listOf("A", "B", "C")
const val TASK_TARGET = 3

/** Battle-tracking rules. Every function takes a battle and returns the changed copy. */
class BattleRules(private val data: GameData, private val random: Random = Random.Default) {
    private val config = data.config
    private val rosterRules = RosterRules(data)
    val lastRound = config.rounds.size

    fun start(roster: Roster): Battle = Battle(
        rosterName = roster.name,
        factionId = roster.factionId,
        units = (listOf(roster.command) + roster.units).mapNotNull(::deploy),
        cp = config.resources.cp,
        co = config.resources.co,
        rp = config.resources.rp,
    )

    /** Back to Round 1 with the same force, equipment and mission. */
    fun restart(battle: Battle): Battle = Battle(
        rosterName = battle.rosterName,
        factionId = battle.factionId,
        units = battle.units.mapNotNull { deploy(RosterUnit(it.unitId, it.equipment)) },
        cp = config.resources.cp,
        co = config.resources.co,
        rp = config.resources.rp,
    ).let { chooseMission(it, battle.missionId) }

    private fun deploy(entry: RosterUnit): BattleUnit? = data.unit(entry.unitId)?.let {
        BattleUnit(unitId = it.id, equipment = entry.equipment, models = it.models, ammo = it.ammo, supply = it.supply)
    }

    // ---- Units ----

    fun state(unit: GameUnit, battleUnit: BattleUnit): UnitState {
        val limits = if (unit.elite || unit.command) config.suppression.elite else config.suppression.ordinary
        return when {
            battleUnit.models <= 0 -> UnitState.REMOVED
            battleUnit.suppression >= limits.broken -> UnitState.BROKEN
            battleUnit.suppression >= limits.pinned -> UnitState.PINNED
            battleUnit.suppression >= limits.shaken -> UnitState.SHAKEN
            else -> UnitState.STEADY
        }
    }

    /** Stats with equipment, less one die for every lost model. A unit in play always rolls at least one die. */
    fun currentStats(unit: GameUnit, battleUnit: BattleUnit): Stats {
        val lost = unit.models - battleUnit.models
        val full = rosterRules.stats(unit, battleUnit.equipment)
        fun dice(value: Int) = (value - lost).coerceAtLeast(1)
        return full.copy(oe = dice(full.oe), de = dice(full.de), e = dice(full.e))
    }

    fun changeSuppression(battle: Battle, index: Int, by: Int): Battle = changeUnit(battle, index) { unit, old ->
        val new = old.copy(suppression = (old.suppression + by).coerceIn(0, config.suppression.max))
        val isBroken = state(unit, new) == UnitState.BROKEN
        new.copy(justBroken = isBroken && (old.justBroken || state(unit, old) != UnitState.BROKEN))
    }

    fun changeModels(battle: Battle, index: Int, by: Int): Battle = changeUnit(battle, index) { unit, old ->
        old.copy(models = (old.models + by).coerceIn(0, unit.models))
    }

    /** Removes the model lost for becoming Broken and clears the reminder. */
    fun resolveBroken(battle: Battle, index: Int, removeModel: Boolean): Battle {
        val changed = if (removeModel) changeModels(battle, index, -1) else battle
        return changeUnit(changed, index) { _, old -> old.copy(justBroken = false) }
    }

    /** Units without a printed ammo value start uncounted; the first tap on + begins the count. */
    fun changeAmmo(battle: Battle, index: Int, by: Int): Battle = changeUnit(battle, index) { unit, old ->
        old.copy(ammo = ((old.ammo ?: 0) + by).coerceIn(0, unit.ammo ?: 99))
    }

    fun changeSupply(battle: Battle, index: Int, by: Int): Battle = changeUnit(battle, index) { unit, old ->
        old.copy(supply = ((old.supply ?: 0) + by).coerceIn(0, unit.supply ?: 99))
    }

    fun toggleActivated(battle: Battle, index: Int): Battle =
        changeUnit(battle, index) { _, old -> old.copy(activated = !old.activated) }

    fun canReceiveOrder(battle: Battle, index: Int): Boolean {
        val battleUnit = battle.units[index]
        val unit = data.unit(battleUnit.unitId) ?: return false
        return battle.co > 0 && !unit.command && !battleUnit.orderedThisRound && !battleUnit.activated &&
            state(unit, battleUnit) !in setOf(UnitState.BROKEN, UnitState.REMOVED) &&
            battleUnit.storedOrders < rosterRules.stats(unit, battleUnit.equipment).storedOrders
    }

    fun issueOrder(battle: Battle, index: Int): Battle {
        if (!canReceiveOrder(battle, index)) return battle
        return changeUnit(battle.copy(co = battle.co - 1), index) { _, old ->
            old.copy(orderedThisRound = true, storedOrders = old.storedOrders + 1)
        }
    }

    fun useOrder(battle: Battle, index: Int): Battle =
        changeUnit(battle, index) { _, old -> old.copy(storedOrders = (old.storedOrders - 1).coerceAtLeast(0)) }

    fun toggleAbility(battle: Battle, index: Int, ability: Ability): Battle = changeUnit(battle, index) { _, old ->
        old.copy(usedAbilities = old.usedAbilities.toggle(ability.name))
    }

    fun toggleGrenade(battle: Battle, type: String): Battle = battle.copy(grenadesUsed = battle.grenadesUsed.toggle(type))

    /** Grenade types that at least one unit in the force carries. */
    fun grenadesCarried(battle: Battle): List<String> =
        battle.units.flatMap { data.unit(it.unitId)?.grenades.orEmpty() }.distinct().sorted()

    private fun changeUnit(battle: Battle, index: Int, change: (GameUnit, BattleUnit) -> BattleUnit): Battle {
        val old = battle.units.getOrNull(index) ?: return battle
        val unit = data.unit(old.unitId) ?: return battle
        return battle.copy(units = battle.units.toMutableList().also { it[index] = change(unit, old) })
    }

    // ---- Rounds ----

    fun nextRound(battle: Battle): Battle {
        if (battle.round >= lastRound) return battle
        val perRound = data.units.asSequence().flatMap { data.abilitiesOf(it) }.filter { it.frequency == "round" }.map { it.name }.toSet()
        return battle.copy(
            round = battle.round + 1,
            cp = config.resources.cp + battle.cp.coerceIn(0, config.resources.cpCarry),
            co = config.resources.co,
            rp = config.resources.rp,
            // Stored Orders stay on the unit; only the "one new Order per round" limit resets.
            units = battle.units.map {
                it.copy(activated = false, orderedThisRound = false, usedAbilities = it.usedAbilities.filterNot { name -> name in perRound && !isBattleLimited(it, name) }.toSet())
            },
        )
    }

    private fun isBattleLimited(battleUnit: BattleUnit, abilityName: String): Boolean =
        data.unit(battleUnit.unitId)?.let { unit -> data.abilitiesOf(unit).any { it.name == abilityName && it.frequency == "battle" } } ?: false

    // ---- Mission and primary objectives ----

    fun chooseMission(battle: Battle, missionId: String?): Battle {
        val tasks = data.mission(missionId)?.tasks.orEmpty()
        return battle.copy(missionId = missionId, tasks = tasks.map { TaskProgress() })
    }

    fun randomMission(battle: Battle): Battle = chooseMission(battle, data.missions.random(random).id)

    fun turnDial(battle: Battle, objective: String, by: Int): Battle {
        val end = config.scoring.dialMax
        val position = ((battle.dials[objective] ?: 0) + by).coerceIn(-end, end)
        val owners = when (position) {
            end -> battle.owners + (objective to 1)
            -end -> battle.owners + (objective to -1)
            0 -> battle.owners - objective
            else -> battle.owners
        }
        return battle.copy(dials = battle.dials + (objective to position), owners = owners)
    }

    fun primaryValue(battle: Battle, objective: String): Int =
        if (objective == battle.priority) config.scoring.priorityVp else config.scoring.standardVp

    fun canRollPriority(battle: Battle): Boolean =
        battle.round in config.scoring.priorityRollRounds && battle.round !in battle.priorityRolledRounds

    /** The rulebook rerolls a repeat of the current priority, which is the same as choosing between the other two. */
    fun rollPriority(battle: Battle): Battle {
        if (!canRollPriority(battle)) return battle
        return battle.copy(
            priority = (OBJECTIVES - battle.priority).random(random),
            priorityRolledRounds = battle.priorityRolledRounds + battle.round,
        )
    }

    fun scorePrimary(battle: Battle): Battle {
        if (battle.round in battle.scoredRounds) return battle
        fun total(side: Int) = battle.owners.filterValues { it == side }.keys.sumOf { primaryValue(battle, it) }
        return battle.copy(
            myVp = battle.myVp + total(1),
            enemyVp = battle.enemyVp + total(-1),
            scoredRounds = battle.scoredRounds + battle.round,
        )
    }

    /** First side to reach the target scores; after that the task is closed. */
    fun changeTask(battle: Battle, index: Int, mine: Boolean, by: Int): Battle {
        val old = battle.tasks.getOrNull(index) ?: return battle
        if (isTaskClosed(old)) return battle
        val new = if (mine) old.copy(mine = (old.mine + by).coerceIn(0, TASK_TARGET)) else old.copy(theirs = (old.theirs + by).coerceIn(0, TASK_TARGET))
        val vp = if (isTaskClosed(new)) config.scoring.taskVp else 0
        return battle.copy(
            tasks = battle.tasks.toMutableList().also { it[index] = new },
            myVp = battle.myVp + if (mine) vp else 0,
            enemyVp = battle.enemyVp + if (mine) 0 else vp,
        )
    }

    fun isTaskClosed(task: TaskProgress) = task.mine >= TASK_TARGET || task.theirs >= TASK_TARGET

    // ---- Secondary objectives ----

    private fun objectivePool(battle: Battle) =
        data.objectives.filter { it.id !in battle.drawnObjectives && it.id !in battle.discardedObjectives }

    fun handSize(battle: Battle): Int =
        config.scoring.secondaryDraw + (battle.units.flatMap { it.equipment }.maxOfOrNull { data.equipment(it)?.effects?.objectiveDraw ?: 0 } ?: 0)

    fun drawObjectives(battle: Battle): Battle {
        val missing = handSize(battle) - battle.drawnObjectives.size
        if (missing <= 0) return battle
        return battle.copy(drawnObjectives = battle.drawnObjectives + objectivePool(battle).shuffled(random).take(missing).map { it.id })
    }

    /** Swaps a card this force cannot complete for a new one. */
    fun redrawObjective(battle: Battle, id: String): Battle {
        if (selectionFinished(battle) || id !in battle.drawnObjectives) return battle
        return drawObjectives(
            battle.copy(
                drawnObjectives = battle.drawnObjectives - id,
                keptObjectives = battle.keptObjectives - id,
                discardedObjectives = battle.discardedObjectives + id,
            ),
        )
    }

    fun toggleKeep(battle: Battle, id: String): Battle = when {
        battle.scoredObjectives.isNotEmpty() || battle.bonusObjectiveUsed || battle.missionAboveAllUsed -> battle
        id in battle.keptObjectives -> battle.copy(keptObjectives = battle.keptObjectives - id)
        battle.keptObjectives.size < config.scoring.secondaryKeep -> battle.copy(keptObjectives = battle.keptObjectives + id)
        else -> battle
    }

    fun selectionFinished(battle: Battle): Boolean =
        battle.keptObjectives.size >= config.scoring.secondaryKeep || battle.missionAboveAllUsed || battle.scoredObjectives.isNotEmpty()

    fun scoreObjective(battle: Battle, id: String): Battle {
        val objective = data.objective(id) ?: return battle
        if (id !in battle.keptObjectives || id in battle.scoredObjectives) return battle
        val cap = if (battle.bonusObjectiveUsed) config.scoring.secondaryCapWithBonus else config.scoring.secondaryCap
        val already = battle.scoredObjectives.sumOf { data.objective(it)?.vp ?: 0 }
        val vp = objective.vp.coerceAtMost(cap - already).coerceAtLeast(0)
        return battle.copy(scoredObjectives = battle.scoredObjectives + id, myVp = battle.myVp + vp)
    }

    fun undoScoreObjective(battle: Battle, id: String): Battle {
        if (id !in battle.scoredObjectives) return battle
        return battle.copy(
            scoredObjectives = battle.scoredObjectives - id,
            myVp = (battle.myVp - (data.objective(id)?.vp ?: 0)).coerceAtLeast(0),
        )
    }

    /** Intelligence Breakthrough: draw two, the player keeps one. */
    fun bonusChoices(battle: Battle): List<Objective> = objectivePool(battle).shuffled(random).take(2)

    fun takeBonusObjective(battle: Battle, keep: Objective, choices: List<Objective>): Battle {
        if (battle.bonusObjectiveUsed) return battle
        return battle.copy(
            bonusObjectiveUsed = true,
            drawnObjectives = battle.drawnObjectives + keep.id,
            keptObjectives = battle.keptObjectives + keep.id,
            discardedObjectives = battle.discardedObjectives + (choices - keep).map { it.id },
        )
    }

    fun canUseMissionAboveAll(battle: Battle): Boolean = !battle.missionAboveAllUsed && battle.round in 4..6

    /** Mission Above All Else: give up an unfinished secondary for +2 CP this round. */
    fun missionAboveAll(battle: Battle, id: String): Battle {
        if (!canUseMissionAboveAll(battle) || id !in battle.keptObjectives || id in battle.scoredObjectives) return battle
        return battle.copy(
            missionAboveAllUsed = true,
            cp = battle.cp + 2,
            drawnObjectives = battle.drawnObjectives - id,
            keptObjectives = battle.keptObjectives - id,
            discardedObjectives = battle.discardedObjectives + id,
        )
    }

    // ---- Event decks ----

    fun isDeckOpen(battle: Battle, deck: String): Boolean = battle.round in config.eventRounds[deck].orEmpty()

    private fun eventPool(battle: Battle, deck: String): List<EventCard> = data.events.filter { card ->
        card.deck == deck && card.id !in battle.usedEvents && card.excludes.none { it in battle.activeEvents }
    }

    fun cardsLeft(battle: Battle, deck: String): Int = eventPool(battle, deck).size

    fun drawEvent(battle: Battle, deck: String): Battle {
        if (!isDeckOpen(battle, deck)) return battle
        val card = eventPool(battle, deck).randomOrNull(random) ?: return battle
        return battle.copy(usedEvents = battle.usedEvents + card.id, activeEvents = battle.activeEvents + card.id)
    }

    fun discardEvent(battle: Battle, id: String): Battle = battle.copy(activeEvents = battle.activeEvents - id)
}

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item
