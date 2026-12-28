package io.github.garemat.fsuo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.garemat.fsuo.data.Battle
import io.github.garemat.fsuo.data.Objective
import io.github.garemat.fsuo.game.OBJECTIVES
import io.github.garemat.fsuo.game.TASK_TARGET
import io.github.garemat.fsuo.game.UnitState

@Composable
fun BattleScreen(vm: AppViewModel, onForces: () -> Unit) {
    val current by vm.battle.collectAsStateWithLifecycle()
    val battle = current
    if (battle == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenBar("Battle")
            Column(Modifier.padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Panel {
                    Text("No battle in progress", style = MaterialTheme.typography.titleLarge)
                    Muted("Open one of your forces and press Start battle to track units, objectives, cards and dice.")
                }
                PrimaryButton(onForces, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Go to forces") }
            }
        }
        return
    }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenBar("Round ${battle.round}: ${vm.data.config.rounds[battle.round - 1].title}") { BattleMenu(vm, battle) }
        Resources(vm, battle)
        TabRow(tab, containerColor = Palette.Background) {
            listOf("Units", "Mission", "Cards", "Dice", "Notes").forEachIndexed { index, label ->
                Tab(tab == index, { tab = index }, text = { Text(label, maxLines = 1, softWrap = false) }, unselectedContentColor = Palette.Muted)
            }
        }
        when (tab) {
            0 -> UnitsTab(vm, battle)
            1 -> MissionTab(vm, battle)
            2 -> CardsTab(vm, battle)
            3 -> DiceTab(vm)
            4 -> OutlinedTextField(
                battle.notes,
                vm::setNotes,
                Modifier.fillMaxSize().padding(16.dp),
                placeholder = { Text("Terrain, rulings, things to remember") },
            )
        }
    }
}

@Composable
private fun Resources(vm: AppViewModel, battle: Battle) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        Counter("CP", "${battle.cp}", { by -> vm.play { it.copy(cp = it.cp + by) } }, canLower = battle.cp > 0)
        Counter("CO", "${battle.co}", { by -> vm.play { it.copy(co = it.co + by) } }, canLower = battle.co > 0)
        Counter("RP", "${battle.rp}", { by -> vm.play { it.copy(rp = it.rp + by) } }, canLower = battle.rp > 0)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        Counter("Your VP", "${battle.myVp}", { by -> vm.play { it.copy(myVp = it.myVp + by) } }, canLower = battle.myVp > 0, valueColor = Palette.Gold)
        Counter("Opponent VP", "${battle.enemyVp}", { by -> vm.play { it.copy(enemyVp = it.enemyVp + by) } }, canLower = battle.enemyVp > 0)
        NextRound(vm, battle)
    }
}

@Composable
private fun NextRound(vm: AppViewModel, battle: Battle) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val last = battle.round >= vm.battleRules.lastRound
    SecondaryButton({ asking = true }, enabled = !last || battle.round !in battle.scoredRounds) { Text(if (last) "End round" else "Next round") }
    if (!asking) return
    val scored = battle.round in battle.scoredRounds
    val held = OBJECTIVES.filter { battle.owners[it] == 1 }
    val lost = OBJECTIVES.filter { battle.owners[it] == -1 }
    val carry = battle.cp.coerceAtMost(vm.data.config.resources.cpCarry)
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("End round ${battle.round}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (scored) {
                    Text("Primary objectives are already scored for this round.")
                } else {
                    Text("You hold ${held.names()}, worth ${held.sumOf { vm.battleRules.primaryValue(battle, it) }} VP.")
                    Text("Your opponent holds ${lost.names()}, worth ${lost.sumOf { vm.battleRules.primaryValue(battle, it) }} VP.")
                    Muted("Check the dials on the Mission tab first.")
                }
                if (!last) Muted("CP, CO and RP refresh. You carry over $carry CP. Unused Orders stay on their units.")
            }
        },
        confirmButton = {
            TextButton({
                asking = false
                vm.play { nextRound(scorePrimary(it)) }
            }) { Text(if (last) "Score round" else if (scored) "Next round" else "Score and continue") }
        },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
    )
}

private fun List<String>.names() = if (isEmpty()) "no objectives" else joinToString(" and ")

@Composable
private fun BattleMenu(vm: AppViewModel, battle: Battle) {
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    TextButton(vm::undo, enabled = canUndo) { Text("Undo") }
    Box {
        IconButton({ open = true }) { Icon(Icons.Default.MoreVert, "Battle options") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Restart battle") }, { open = false; asking = "restart" })
            DropdownMenuItem({ Text("End battle") }, { open = false; asking = "end" })
        }
    }
    when (asking) {
        "restart" -> ConfirmDialog(
            "Restart this battle?",
            "Goes back to Round 1 with ${battle.rosterName}, the same equipment and the same mission. Scores, cards and notes are cleared.",
            "Restart",
            { vm.play { restart(it) } },
        ) { asking = null }
        "end" -> ConfirmDialog(
            "End this battle?",
            "Final score: you ${battle.myVp}, opponent ${battle.enemyVp}. Tracking is cleared; your saved force is kept.",
            "End battle",
            vm::endBattle,
        ) { asking = null }
    }
}

// ---- Units ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitsTab(vm: AppViewModel, battle: Battle) {
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel {
                Text("Army grenades, one of each type per game", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (type in vm.battleRules.grenadesCarried(battle)) {
                        val used = type in battle.grenadesUsed
                        FilterChip(!used, { vm.play { toggleGrenade(it, type) } }, { Text(if (used) "$type used" else "$type ready") })
                    }
                }
                vm.data.faction(battle.factionId)?.armyPassive?.let { passive ->
                    Text(passive.name, style = MaterialTheme.typography.titleSmall)
                    Muted(passive.text)
                    if (passive.frequency == "battle") UsedBox("Used", battle.armyPassiveUsed) { vm.play { it.copy(armyPassiveUsed = !it.armyPassiveUsed) } }
                }
            }
        }
        items(battle.units.size) { index -> BattleUnitPanel(vm, battle, index) }
    }
}

@Composable
private fun UsedBox(label: String, used: Boolean, onToggle: () -> Unit) {
    Row(Modifier.clickable(role = Role.Checkbox, onClick = onToggle).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(used, null, Modifier.padding(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BattleUnitPanel(vm: AppViewModel, battle: Battle, index: Int) {
    val rules = vm.battleRules
    val current = battle.units[index]
    val unit = vm.data.unit(current.unitId) ?: return
    val state = rules.state(unit, current)
    val stats = rules.currentStats(unit, current)
    var expanded by rememberSaveable(current.unitId) { mutableStateOf(false) }

    Panel(accent = if (current.activated) Palette.Line else stateColor(state).copy(alpha = 0.7f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(onClickLabel = "Show details") { expanded = !expanded }) {
                Text(unit.name, style = MaterialTheme.typography.titleMedium, color = if (current.activated) Palette.Muted else Palette.Text)
                Text(state.label, style = MaterialTheme.typography.titleSmall, color = stateColor(state))
            }
            FilterChip(current.activated, { vm.play { toggleActivated(it, index) } }, { Text(if (current.activated) "Activated" else "Ready") }, enabled = state != UnitState.REMOVED)
        }
        if (state == UnitState.REMOVED) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted("Out of the battle", Modifier.weight(1f))
                TextButton({ vm.play { changeModels(it, index, 1) } }) { Text("Restore model") }
            }
            return@Panel
        }
        SuppressionTrack(vm, current.suppression, state) { by -> vm.play { changeSuppression(it, index, by) } }
        if (state != UnitState.STEADY) Muted(state.effect)
        if (current.justBroken) {
            Text("Just became Broken: remove one model, then withdraw up to 3″ from the attacker.", color = Palette.Red, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton({ vm.play { resolveBroken(it, index, removeModel = true) } }) { Text("Remove model") }
                TextButton({ vm.play { resolveBroken(it, index, removeModel = false) } }) { Text("Dismiss") }
            }
        }
        StatLine(stats, current.models)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Counter("Models", "${current.models}", { by -> vm.play { changeModels(it, index, by) } }, canRaise = current.models < unit.models)
            Counter("Ammo", current.ammo?.toString() ?: "–", { by -> vm.play { changeAmmo(it, index, by) } }, canLower = (current.ammo ?: 0) > 0, canRaise = unit.ammo == null || (current.ammo ?: 0) < unit.ammo)
            if (unit.supply != null) Counter("Supply", "${current.supply}", { by -> vm.play { changeSupply(it, index, by) } }, canLower = (current.supply ?: 0) > 0, canRaise = (current.supply ?: 0) < unit.supply)
        }
        if (!unit.command) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Orders held: ${current.storedOrders}/${stats.storedOrders}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton({ vm.play { useOrder(it, index) } }, enabled = current.storedOrders > 0) { Text("Use") }
            SecondaryButton({ vm.play { issueOrder(it, index) } }, enabled = rules.canReceiveOrder(battle, index)) { Text("Issue, 1 CO") }
        }
        TextButton({ expanded = !expanded }) { Text(if (expanded) "Hide abilities and equipment" else "Abilities and equipment") }
        if (expanded) {
            for (id in current.equipment) vm.data.equipment(id)?.let { item ->
                Text(item.name, style = MaterialTheme.typography.titleSmall, color = Palette.Gold)
                Text(item.text, style = MaterialTheme.typography.bodyMedium)
            }
            for (ability in vm.data.abilitiesOf(unit)) {
                Text(ability.name, style = MaterialTheme.typography.titleSmall)
                Muted(ability.text)
                if (ability.frequency != null) UsedBox(if (ability.frequency == "round") "Used this round" else "Used this battle", ability.name in current.usedAbilities) {
                    vm.play { toggleAbility(it, index, ability) }
                }
            }
            Muted("Weapon: ${unit.weapon?.`class` ?: "not printed"}. Grenade: ${grenadeText(unit)}.")
        }
    }
}

/** Five blocks that fill up as Suppression rises and change colour with the unit's state. Tap a block to set the level. */
@Composable
private fun SuppressionTrack(vm: AppViewModel, value: Int, state: UnitState, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Suppression $value", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (step in 1..vm.data.config.suppression.max) Surface(
                // Tapping the highest filled block clears it, so the track can go back to zero.
                onClick = { onChange(if (step == value) -1 else step - value) },
                modifier = Modifier.weight(1f).height(44.dp).semantics { contentDescription = "Set Suppression to ${if (step == value) step - 1 else step}" },
                shape = MaterialTheme.shapes.extraSmall,
                color = if (step <= value) stateColor(state) else Palette.PanelRaised,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("$step", style = MaterialTheme.typography.titleMedium, color = if (step <= value) Palette.Background else Palette.Muted)
                }
            }
        }
    }
}

// ---- Mission ----

@Composable
private fun MissionTab(vm: AppViewModel, battle: Battle) {
    val mission = vm.data.mission(battle.missionId)
    var choosing by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (mission == null) item { MissionButtons("Choose mission", { choosing = true }) { vm.play { randomMission(it) } } }
        item { SectionTitle("Primary objectives") }
        items(OBJECTIVES) { letter -> Dial(vm, battle, letter, mission?.objectives?.get(letter)) }
        if (vm.battleRules.canRollPriority(battle)) item {
            PrimaryButton({ vm.play { rollPriority(it) } }, Modifier.fillMaxWidth()) { Text("Roll new priority objective") }
        }
        item {
            val scored = battle.round in battle.scoredRounds
            SecondaryButton({ vm.play { scorePrimary(it) } }, Modifier.fillMaxWidth(), enabled = !scored) {
                Text(if (scored) "Round ${battle.round} scored" else "Score round ${battle.round}")
            }
        }
        if (mission != null && battle.tasks.size == mission.tasks.size) {
            item { SectionTitle("Specialist tasks") }
            items(mission.tasks.size) { index ->
                val task = mission.tasks[index]
                val progress = battle.tasks[index]
                val closed = vm.battleRules.isTaskClosed(progress)
                Panel {
                    Text("${roleName(task.role)} at ${task.objective}, ${mission.objectives[task.objective]}", style = MaterialTheme.typography.titleMedium)
                    if (closed) {
                        Text(if (progress.mine >= TASK_TARGET) "You completed this" else "Your opponent completed this", color = Palette.Gold)
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Counter("You", "${progress.mine}/$TASK_TARGET", { by -> vm.play { changeTask(it, index, mine = true, by = by) } }, canLower = progress.mine > 0)
                            Counter("Opponent", "${progress.theirs}/$TASK_TARGET", { by -> vm.play { changeTask(it, index, mine = false, by = by) } }, canLower = progress.theirs > 0)
                        }
                    }
                }
            }
        }
        if (mission != null) {
            item { SectionTitle("Mission") }
            item { Panel { MissionText(mission, battle.priority) } }
        }
        if (mission != null) item { MissionButtons("Change mission", { choosing = true }) { vm.play { randomMission(it) } } }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Choose mission") },
        text = {
            LazyColumn {
                items(vm.data.missions, key = { it.id }) { option ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            choosing = false
                            vm.play { chooseMission(it, option.id) }
                        }.padding(vertical = 10.dp),
                    ) {
                        Text("${option.number}. ${option.name}", style = MaterialTheme.typography.titleMedium)
                        Muted(option.subtitle)
                    }
                }
            }
        },
        confirmButton = { TextButton({ choosing = false }) { Text("Cancel") } },
    )
}

@Composable
private fun MissionButtons(chooseLabel: String, onChoose: () -> Unit, onRandom: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PrimaryButton(onChoose, Modifier.weight(1f)) { Text(chooseLabel) }
        SecondaryButton(onRandom, Modifier.weight(1f)) { Text("Pick at random") }
    }
}

/** Seven positions from the opponent's end (left) to yours (right). */
@Composable
private fun Dial(vm: AppViewModel, battle: Battle, letter: String, place: String?) {
    val position = battle.dials[letter] ?: 0
    val owner = battle.owners[letter]
    val end = vm.data.config.scoring.dialMax
    Panel(accent = if (letter == battle.priority) Palette.Gold else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(letter, place).joinToString(": "), style = MaterialTheme.typography.titleMedium)
                Muted(
                    when (owner) {
                        1 -> "Yours"
                        -1 -> "Your opponent's"
                        else -> "Neutral"
                    },
                )
            }
            Text("${vm.battleRules.primaryValue(battle, letter)} VP", style = MaterialTheme.typography.titleLarge, color = if (letter == battle.priority) Palette.Gold else Palette.Muted)
        }
        Row(Modifier.fillMaxWidth().semantics { contentDescription = "Dial at $position" }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (step in -end..end) {
                val filled = if (position >= 0) step in 0..position else step in position..0
                val color = when {
                    !filled -> Palette.PanelRaised
                    step == 0 -> Palette.Muted
                    step > 0 -> Palette.Gold
                    else -> Palette.Red
                }
                Box(Modifier.weight(1f).height(12.dp).background(color, MaterialTheme.shapes.extraSmall))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SecondaryButton({ vm.play { turnDial(it, letter, -1) } }, enabled = position > -end) { Text("Opponent +1") }
            SecondaryButton({ vm.play { turnDial(it, letter, 1) } }, enabled = position < end) { Text("You +1") }
        }
    }
}

// ---- Cards ----

@Composable
private fun CardsTab(vm: AppViewModel, battle: Battle) {
    val rules = vm.battleRules
    val scoring = vm.data.config.scoring
    val selecting = !rules.selectionFinished(battle)
    var bonusChoices by remember { mutableStateOf<List<Objective>>(emptyList()) }
    var discarding by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Secondary objectives") }
        if (battle.drawnObjectives.isEmpty() && !battle.missionAboveAllUsed) {
            item { PrimaryButton({ vm.play { drawObjectives(it) } }, Modifier.fillMaxWidth()) { Text("Draw ${rules.handSize(battle)} cards") } }
        } else if (selecting) {
            item { Muted("Keep ${scoring.secondaryKeep}. Redraw any card this force cannot complete.") }
        }
        val shown = if (selecting) battle.drawnObjectives else battle.keptObjectives
        items(shown.mapNotNull(vm.data::objective), key = { it.id }) { card ->
            val kept = card.id in battle.keptObjectives
            val scored = card.id in battle.scoredObjectives
            Panel(accent = if (kept) Palette.Gold else null) {
                ObjectiveText(card)
                if (selecting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(kept, { vm.play { toggleKeep(it, card.id) } }, { Text(if (kept) "Keeping" else "Keep") })
                        TextButton({ vm.play { redrawObjective(it, card.id) } }) { Text("Redraw") }
                    }
                } else {
                    OutlinedTextField(
                        battle.objectiveNotes[card.id].orEmpty(),
                        { vm.setObjectiveNote(card.id, it) },
                        Modifier.fillMaxWidth(),
                        placeholder = { Text("Progress") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (scored) {
                            FilterChip(true, { vm.play { undoScoreObjective(it, card.id) } }, { Text("Scored") })
                        } else {
                            PrimaryButton({ vm.play { scoreObjective(it, card.id) } }) { Text("Score ${card.vp} VP") }
                            if (battle.scoredObjectives.isEmpty() && !battle.bonusObjectiveUsed && !battle.missionAboveAllUsed) {
                                TextButton({ vm.play { toggleKeep(it, card.id) } }) { Text("Put back") }
                            }
                            if (rules.canUseMissionAboveAll(battle)) TextButton({ discarding = card.id }) { Text("Discard, +2 CP") }
                        }
                    }
                }
            }
        }
        if (!selecting && !battle.bonusObjectiveUsed && battle.usedEvents.any { "intelligence-breakthrough" in it }) item {
            SecondaryButton({ bonusChoices = rules.bonusChoices(battle) }, Modifier.fillMaxWidth()) { Text("Draw bonus card for Intelligence Breakthrough") }
        }

        item { SectionTitle("Event decks") }
        items(deckNames.toList(), key = { it.first }) { (deck, name) ->
            val rounds = vm.data.config.eventRounds[deck].orEmpty()
            val left = rules.cardsLeft(battle, deck)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Muted("$left cards left, rounds ${rounds.minOrNull()} to ${rounds.maxOrNull()}")
                }
                SecondaryButton({ vm.play { drawEvent(it, deck) } }, enabled = left > 0 && rules.isDeckOpen(battle, deck)) { Text("Draw") }
            }
        }
        if (battle.activeEvents.isNotEmpty()) item { SectionTitle("Cards in play") }
        items(battle.activeEvents.mapNotNull(vm.data::event), key = { it.id }) { card ->
            Panel {
                EventText(card)
                TextButton({ vm.play { discardEvent(it, card.id) } }) { Text("Finished with this card") }
            }
        }
        item { SectionTitle("Once per game") }
        item { UsedBox("Final Duty used", battle.finalDutyUsed) { vm.play { it.copy(finalDutyUsed = !it.finalDutyUsed) } } }
        item { Muted("Mission Above All Else: ${if (battle.missionAboveAllUsed) "used" else "from Round 4, discard an unfinished secondary for +2 CP"}.") }
    }
    if (bonusChoices.isNotEmpty()) AlertDialog(
        onDismissRequest = { bonusChoices = emptyList() },
        title = { Text("Keep one card") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(bonusChoices, key = { it.id }) { card ->
                    Panel(onClick = {
                        val choices = bonusChoices
                        bonusChoices = emptyList()
                        vm.play { takeBonusObjective(it, card, choices) }
                    }) { ObjectiveText(card) }
                }
            }
        },
        confirmButton = { TextButton({ bonusChoices = emptyList() }) { Text("Cancel") } },
    )
    discarding?.let { id ->
        ConfirmDialog(
            "Use Mission Above All Else?",
            "${vm.data.objective(id)?.name} is discarded for good and you gain 2 CP this round. This can be done once per game, before the first activation of the round.",
            "Discard card",
            { vm.play { missionAboveAll(it, id) } },
        ) { discarding = null }
    }
}
