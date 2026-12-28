package io.github.garemat.fsuo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.garemat.fsuo.data.EventCard
import io.github.garemat.fsuo.data.Mission
import io.github.garemat.fsuo.data.Objective
import io.github.garemat.fsuo.data.RulePage

val deckNames = mapOf("main" to "Main Events", "desperate" to "Desperate Situation", "support" to "Strategic Support")
private const val RECENT_COUNT = 12

@Composable
fun ReferenceScreen(vm: AppViewModel, onRule: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Rules")
        SearchBox(search, { search = it }, "Search", Modifier.padding(horizontal = 16.dp))
        ScrollableTabRow(tab, containerColor = Palette.Background, edgePadding = 8.dp) {
            listOf("Rules", "Equipment", "Objectives", "Events", "Missions").forEachIndexed { index, label ->
                Tab(tab == index, { tab = index }, text = { Text(label) }, unselectedContentColor = Palette.Muted)
            }
        }
        when (tab) {
            0 -> RulesList(vm.data.rules, search, onRule)
            1 -> CardList(vm.data.equipment.filter { matches(search, it.name, it.text) }, { it.id }) { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("${item.points}", style = MaterialTheme.typography.titleLarge, color = Palette.Gold)
                }
                Text(item.text, style = MaterialTheme.typography.bodyMedium)
                StatusTag(item.status)
            }
            2 -> CardList(vm.data.objectives.filter { matches(search, it.name, it.text) }, { it.id }) { ObjectiveText(it) }
            3 -> CardList(vm.data.events.filter { matches(search, it.name, it.text, deckNames[it.deck].orEmpty()) }, { it.id }) { EventText(it) }
            4 -> CardList(vm.data.missions.filter { matches(search, it.name, it.subtitle, it.brief, it.scenarioRule) }, { it.id }) { MissionText(it) }
        }
    }
}

@Composable
private fun RulesList(rules: List<RulePage>, search: String, onRule: (String) -> Unit) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = remember(search, filter, rules) {
        val found = rules.filter { matches(search, it.title, it.chapter, it.body, it.tags.joinToString(" ")) }
        when (filter) {
            "recent" -> found.filter { it.updated != null }.sortedByDescending { it.updated }.take(RECENT_COUNT)
            "playtest" -> found.filter { it.status != "approved" }
            // Pages whose title or tags match come before pages that only mention the words.
            else -> if (search.isBlank()) found else found.sortedByDescending { matches(search, it.title) || matches(search, it.tags.joinToString(" ")) }
        }
    }
    val grouped = search.isBlank() && filter != "recent"
    Column {
        Chips(listOf("recent" to "Recent changes", "playtest" to "Not final"), filter, "All rules") { filter = it }
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shown.isEmpty()) item { Muted("Nothing matches. Try a single word, such as cover.") }
            shown.forEachIndexed { index, rule ->
                if (grouped && (index == 0 || shown[index - 1].chapter != rule.chapter)) item(key = "chapter-${rule.chapter}") { SectionTitle(rule.chapter) }
                item(key = rule.id) {
                    Panel(onClick = { onRule(rule.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rule.title, style = MaterialTheme.typography.titleMedium)
                                if (!grouped) Muted(if (filter == "recent") "Updated ${rule.updated}" else rule.chapter)
                            }
                            StatusTag(rule.status)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> CardList(cards: List<T>, key: (T) -> Any, content: @Composable (T) -> Unit) {
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (cards.isEmpty()) item { Muted("Nothing matches. Try a different word.") }
        items(cards, key = key) { card -> Panel { content(card) } }
    }
}

@Composable
fun ObjectiveText(objective: Objective) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(objective.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("${objective.vp} VP", style = MaterialTheme.typography.titleMedium, color = Palette.Gold)
    }
    Text(objective.text, style = MaterialTheme.typography.bodyMedium)
    objective.redrawIf?.let { Muted("Redraw if: $it") }
    StatusTag(objective.status)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventText(card: EventCard) {
    Text(card.name, style = MaterialTheme.typography.titleMedium)
    Text(card.text, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag(deckNames[card.deck].orEmpty())
        StatusTag(card.status)
    }
}

@Composable
fun MissionText(mission: Mission, priority: String? = null) {
    Text("${mission.number}. ${mission.name}", style = MaterialTheme.typography.titleLarge)
    Muted(mission.subtitle)
    MissionMap(mission, priority)
    Text(mission.brief, style = MaterialTheme.typography.bodyMedium)
    for ((letter, place) in mission.objectives) Text(
        "$letter: $place" + mission.tasks.filter { it.objective == letter }.joinToString("") { " (${roleName(it.role)} task)" },
        style = MaterialTheme.typography.bodyMedium,
    )
    Text("Priority sectors: ${mission.prioritySectors.joinToString(" and ")}", style = MaterialTheme.typography.bodyMedium)
    Text("Mission rule", style = MaterialTheme.typography.titleSmall, color = Palette.Gold)
    Text(mission.scenarioRule, style = MaterialTheme.typography.bodyMedium)
    StatusTag(mission.scenarioRuleStatus)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    val rule = vm.data.rules.find { it.id == id } ?: return
    Column(Modifier.fillMaxSize()) {
        ScreenBar(rule.chapter, onBack)
        SelectionContainer {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(rule.title, style = MaterialTheme.typography.headlineMedium)
                StatusTag(rule.status)
                Markdown(rule.body)
                Muted(
                    listOfNotNull(
                        rule.pages.takeIf { it.isNotEmpty() }?.let { "Rulebook ${if (it.any { c -> c in ",-" }) "pages" else "page"} $it." },
                        rule.updated?.let { "Updated $it." },
                    ).joinToString(" "),
                    Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}
