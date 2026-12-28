package io.github.garemat.fsuo.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import io.github.garemat.fsuo.data.Ability
import io.github.garemat.fsuo.data.GameUnit
import io.github.garemat.fsuo.game.Stats

@Composable
fun UnitsScreen(vm: AppViewModel, onUnit: (String) -> Unit, onFaction: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var faction by rememberSaveable { mutableStateOf<String?>(null) }
    var role by rememberSaveable { mutableStateOf<String?>(null) }
    val roles = remember { vm.data.units.map { it.role }.distinct().sorted() }
    val shown = remember(search, faction, role) {
        vm.data.units.filter { unit ->
            (faction == null || unit.faction == faction) && (role == null || unit.role == role) &&
                (search.isBlank() || matches(search, unit.name, unit.role, *vm.data.abilitiesOf(unit).flatMap { listOf(it.name, it.text) }.toTypedArray()))
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Units")
        SearchBox(search, { search = it }, "Search names and abilities", Modifier.padding(horizontal = 16.dp))
        Chips(vm.data.factions.map { it.id to it.name }, faction, "All factions") { faction = it }
        Chips(roles.map { it to it }, role, "All roles") { role = it }
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            faction?.let { id ->
                item { SecondaryButton({ onFaction(id) }, Modifier.fillMaxWidth()) { Text("About ${vm.data.faction(id)?.name}") } }
            }
            if (shown.isEmpty()) item { Muted("No units match. Clear the search or pick another filter.") }
            items(shown, key = { it.id }) { unit -> UnitRow(vm, unit, showFaction = faction == null) { onUnit(unit.id) } }
        }
    }
}

/** True when every word typed appears somewhere in the texts. */
fun matches(search: String, vararg texts: String): Boolean {
    val all = texts.joinToString(" ")
    return search.trim().split(Regex("\\s+")).all { all.contains(it, ignoreCase = true) }
}

@Composable
fun Chips(options: List<Pair<String, String>>, selected: String?, allLabel: String, onSelect: (String?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected == null, { onSelect(null) }, { Text(allLabel) })
        for ((id, label) in options) FilterChip(selected == id, { onSelect(if (selected == id) null else id) }, { Text(label) })
    }
}

@Composable
private fun UnitRow(vm: AppViewModel, unit: GameUnit, showFaction: Boolean, onClick: () -> Unit) {
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(unit.name, style = MaterialTheme.typography.titleMedium)
                Muted(if (showFaction) "${vm.data.faction(unit.faction)?.name}, ${unit.role.lowercase()}" else unit.role)
            }
            Text("${unit.points}", style = MaterialTheme.typography.titleLarge, color = Palette.Gold)
        }
    }
}

@Composable
fun StatLine(stats: Stats, models: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Stat("Models", "$models")
        Stat("OE", "${stats.oe}")
        Stat("DE", "${stats.de}")
        Stat("E", "${stats.e}")
        Stat("Move", "${stats.move}″")
        Stat("Sprint", "${stats.sprint}″")
        Stat("Range", stats.range?.let { "$it″" })
    }
}

fun grenadeText(unit: GameUnit): String = unit.grenades.joinToString(" or ").ifEmpty { "Not printed" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnitScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    val unit = vm.data.unit(id) ?: return
    Column(Modifier.fillMaxSize()) {
        ScreenBar(unit.name, onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(vm.data.faction(unit.faction)?.name.orEmpty())
                Tag(unit.role)
                if (unit.elite) Tag("Elite", Palette.Gold)
                StatusTag(unit.status)
            }
            Panel { StatLine(vm.rosterRules.stats(unit, emptyList()), unit.models) }
            Panel {
                Fact("Points", "${unit.points}" + if (unit.command) " (free as your Command Element)" else "")
                Fact("Weapon", unit.weapon?.`class` ?: "Not printed")
                Fact("Ammo", unit.ammo?.toString() ?: "Not printed")
                unit.supply?.let { Fact("Supply", "$it") }
                Fact("Grenade", grenadeText(unit))
                Fact("Equipment slots", "${unit.slots}")
                if (unit.missionRoles.isNotEmpty()) Fact("Mission roles", unit.missionRoles.joinToString(", ") { roleName(it) })
            }
            SectionTitle("Abilities")
            for (ability in vm.data.abilitiesOf(unit)) AbilityPanel(ability)
            vm.data.faction(unit.faction)?.armyPassive?.let {
                SectionTitle("Army passive")
                AbilityPanel(it)
            }
            if (unit.notes.isNotEmpty()) {
                SectionTitle("Notes")
                unit.notes.forEach { Muted(it) }
            }
            unit.source?.let { Muted("Source: $it") }
        }
    }
}

fun roleName(code: String): String = when (code) {
    "CMD" -> "Command"
    "ENG" -> "Engineer"
    "REC" -> "Recon"
    "MED" -> "Medic"
    "OBS" -> "Observer"
    "SUP" -> "Support"
    "EW" -> "Electronic warfare"
    "DES" -> "Designator"
    else -> code
}

@Composable
private fun Fact(label: String, value: String) {
    Row {
        Muted(label, Modifier.weight(0.42f))
        Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbilityPanel(ability: Ability) {
    Panel {
        Text(ability.name, style = MaterialTheme.typography.titleMedium)
        Text(ability.text, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (ability.frequency) {
                "round" -> Tag("Once per round")
                "battle" -> Tag("Once per battle")
            }
            StatusTag(ability.status)
        }
    }
}

@Composable
fun FactionScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onUnit: (String) -> Unit) {
    val faction = vm.data.faction(id) ?: return
    Column(Modifier.fillMaxSize()) {
        ScreenBar(faction.name, onBack)
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (faction.status == "provisional") Tag("Provisional", Palette.Amber)
                    Text(faction.title, style = MaterialTheme.typography.headlineMedium)
                    Text(faction.quote, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = Palette.Gold)
                    Text(faction.identity, style = MaterialTheme.typography.bodyLarge)
                }
            }
            faction.armyPassive?.let { item { SectionTitle("Army passive") }; item { AbilityPanel(it) } }
            faction.synergy?.let { synergy ->
                item { SectionTitle("Synergy") }
                item {
                    AbilityPanel(
                        Ability(
                            name = synergy.name,
                            text = synergy.units.mapNotNull { vm.data.unit(it)?.name }.joinToString(" and ").let { if (it.isEmpty()) "" else "$it. " } + synergy.text,
                            status = synergy.status,
                        ),
                    )
                }
            }
            if (faction.history.isNotEmpty()) {
                item { SectionTitle("History") }
                items(faction.history) { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
            item { SectionTitle("Units") }
            items(vm.data.units.filter { it.faction == id }, key = { it.id }) { UnitRow(vm, it, showFaction = false) { onUnit(it.id) } }
        }
    }
}
