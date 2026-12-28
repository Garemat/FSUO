package io.github.garemat.fsuo.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.garemat.fsuo.BuildConfig
import io.github.garemat.fsuo.data.Roster
import io.github.garemat.fsuo.data.RosterUnit
import java.io.IOException

private const val MAX_IMPORT_BYTES = 1_000_000

@Composable
fun ForcesScreen(vm: AppViewModel, onOpen: (String) -> Unit) {
    val rosters by vm.rosters.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importRoster(readText(context, uri))
    }

    Column(Modifier.fillMaxSize()) {
        ScreenBar("Forces", actions = {
            TextButton({ import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) { Text("Import") }
        })
        LazyColumn(Modifier.weight(1f), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rosters.isEmpty()) item {
                Panel {
                    Text("Build your first force", style = MaterialTheme.typography.titleLarge)
                    Muted("Pick a faction and spend up to ${vm.data.config.formats.first().points} points. Your Command Element is included free.")
                }
            }
            items(rosters, key = { it.id }) { roster ->
                val cost = vm.rosterRules.cost(roster)
                Panel(onClick = { onOpen(roster.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(roster.name, style = MaterialTheme.typography.titleLarge)
                            Muted("${vm.data.faction(roster.factionId)?.name ?: "Unknown faction"}, ${roster.units.size + 1} units")
                        }
                        PointsText(cost, vm.rosterRules.limit(roster))
                    }
                    if (vm.rosterRules.problems(roster).isNotEmpty()) Tag("Needs attention", Palette.Red)
                }
            }
            item {
                PrimaryButton({ creating = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Add, null)
                    Text("New force", Modifier.padding(start = 8.dp))
                }
            }
            item {
                Muted("App ${BuildConfig.VERSION_NAME}, game data ${vm.data.version}, rules edition ${vm.data.config.edition}", Modifier.padding(top = 12.dp))
            }
        }
    }
    if (creating) NewForceDialog(vm, onDismiss = { creating = false }) { name, faction, format ->
        creating = false
        onOpen(vm.createRoster(name, faction, format).id)
    }
}

@Composable
private fun PointsText(cost: Int, limit: Int) {
    Text("$cost/$limit", style = MaterialTheme.typography.titleLarge, color = if (cost > limit) Palette.Red else Palette.Gold)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewForceDialog(vm: AppViewModel, onDismiss: () -> Unit, onCreate: (String, String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var faction by rememberSaveable { mutableStateOf(vm.data.factions.first().id) }
    var format by rememberSaveable { mutableStateOf(vm.data.config.formats.first().id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New force") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                Text("Faction", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in vm.data.factions) FilterChip(faction == f.id, { faction = f.id }, { Text(f.name) })
                }
                if (vm.data.faction(faction)?.status == "provisional") Muted("This faction is still provisional.")
                Text("Game size", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in vm.data.config.formats) FilterChip(format == f.id, { format = f.id }, { Text("${f.name}, ${f.points}") })
                }
            }
        },
        confirmButton = { TextButton({ onCreate(name, faction, format) }) { Text("Create force") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForceScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onUnit: (String) -> Unit, onBattle: () -> Unit) {
    val rosters by vm.rosters.collectAsStateWithLifecycle()
    val battle by vm.battle.collectAsStateWithLifecycle()
    val roster = rosters.find { it.id == id } ?: return
    val rules = vm.rosterRules
    val cost = rules.cost(roster)
    val limit = rules.limit(roster)
    val problems = rules.problems(roster)
    /** Position being equipped: -1 is Command. */
    var equipping by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmBattle by rememberSaveable { mutableStateOf(false) }

    fun begin() {
        vm.startBattle(roster)
        onBattle()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenBar(roster.name, onBack) { ForceMenu(vm, roster, onDeleted = onBack) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(vm.data.faction(roster.factionId)?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                    Muted(if (cost > limit) "${cost - limit} points over" else "${limit - cost} points left")
                }
                PointsText(cost, limit)
            }
            LinearProgressIndicator(
                progress = { (cost.toFloat() / limit).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = if (cost > limit) Palette.Red else Palette.Gold,
                trackColor = Palette.Line,
                drawStopIndicator = {},
            )
        }
        LazyColumn(Modifier.weight(1f), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (problems.isNotEmpty()) item {
                Panel(accent = Palette.Red) { problems.forEach { Text(it, color = Palette.Red) } }
            }
            item {
                PrimaryButton({ if (battle != null) confirmBattle = true else begin() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = problems.isEmpty()) {
                    Text("Start battle")
                }
            }
            item { SectionTitle("In this force") }
            item { ForceUnit(vm, roster, roster.command, onUnit, onEquip = { equipping = -1 }, onRemove = null) }
            items(roster.units.size) { index ->
                ForceUnit(vm, roster, roster.units[index], onUnit, onEquip = { equipping = index }) {
                    vm.updateRoster(id) { r -> r.copy(units = r.units.filterIndexed { i, _ -> i != index }) }
                }
            }
            item { SectionTitle("Add units") }
            items(vm.data.units.filter { it.faction == roster.factionId && !it.command && roster.units.none { u -> u.unitId == it.id } }, key = { it.id }) { unit ->
                val blocked = rules.whyNotAdd(roster, unit)
                Panel(onClick = { onUnit(unit.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(unit.name, style = MaterialTheme.typography.titleMedium)
                            Muted("${unit.points} points, ${unit.role.lowercase()}, ${unit.models} models")
                            if (blocked != null) Text(blocked, style = MaterialTheme.typography.bodySmall, color = Palette.Red)
                        }
                        SecondaryButton({ vm.updateRoster(id) { r -> r.copy(units = r.units + RosterUnit(unit.id)) } }, enabled = blocked == null) { Text("Add") }
                    }
                }
            }
        }
    }

    equipping?.let { index ->
        val entry = if (index == -1) roster.command else roster.units.getOrNull(index)
        if (entry != null) EquipDialog(vm, roster, entry, onDismiss = { equipping = null }) { changed ->
            vm.updateRoster(id) { r ->
                if (index == -1) r.copy(command = changed) else r.copy(units = r.units.mapIndexed { i, u -> if (i == index) changed else u })
            }
        }
    }
    if (confirmBattle) ConfirmDialog(
        "Replace the current battle?",
        "The battle with ${battle?.rosterName} is still open and will be lost.",
        "Start battle",
        ::begin,
    ) { confirmBattle = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForceUnit(vm: AppViewModel, roster: Roster, entry: RosterUnit, onUnit: (String) -> Unit, onEquip: () -> Unit, onRemove: (() -> Unit)?) {
    val unit = vm.data.unit(entry.unitId)
    if (unit == null) {
        Panel(accent = Palette.Red) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("This unit is no longer in the game", Modifier.weight(1f))
                if (onRemove != null) IconButton(onRemove) { Icon(Icons.Default.Delete, "Remove unit") }
            }
        }
        return
    }
    val free = unit.command && vm.data.format(roster.formatId).freeCommand
    Panel(onClick = { onUnit(unit.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(unit.name, style = MaterialTheme.typography.titleMedium)
                Muted(if (free) "Command, free" else "${unit.points} points, ${unit.role.lowercase()}")
            }
            if (onRemove != null) IconButton(onRemove) { Icon(Icons.Default.Delete, "Remove ${unit.name}", tint = Palette.Muted) }
        }
        for (id in entry.equipment) {
            val item = vm.data.equipment(id)
            Text(if (item != null) "+ ${item.name}, ${item.points} points" else "+ Item no longer in the game", style = MaterialTheme.typography.bodyMedium)
        }
        if (unit.slots > 0 || entry.equipment.isNotEmpty()) SecondaryButton(onEquip) { Text("Equipment ${entry.equipment.size}/${unit.slots}") }
    }
}

@Composable
private fun EquipDialog(vm: AppViewModel, roster: Roster, entry: RosterUnit, onDismiss: () -> Unit, onChange: (RosterUnit) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Equipment for ${vm.data.unit(entry.unitId)?.name}") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Muted("${vm.rosterRules.limit(roster) - vm.rosterRules.cost(roster)} points left") }
                val gone = entry.equipment.filter { vm.data.equipment(it) == null }
                if (gone.isNotEmpty()) item {
                    SecondaryButton({ onChange(entry.copy(equipment = entry.equipment - gone.toSet())) }) { Text("Remove items no longer in the game") }
                }
                items(vm.data.equipment, key = { it.id }) { item ->
                    val equipped = item.id in entry.equipment
                    val blocked = if (equipped) null else vm.rosterRules.whyNotEquip(roster, entry, item)
                    Panel(accent = if (equipped) Palette.Gold else null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                Muted("${item.points} points")
                            }
                            if (equipped) {
                                TextButton({ onChange(entry.copy(equipment = entry.equipment - item.id)) }) { Text("Remove") }
                            } else {
                                TextButton({ onChange(entry.copy(equipment = entry.equipment + item.id)) }, enabled = blocked == null) { Text("Equip") }
                            }
                        }
                        Text(item.text, style = MaterialTheme.typography.bodyMedium)
                        if (blocked != null) Text(blocked, style = MaterialTheme.typography.bodySmall, color = Palette.Red)
                        StatusTag(item.status)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Done") } },
    )
}

@Composable
private fun ForceMenu(vm: AppViewModel, roster: Roster, onDeleted: () -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.showMessage(if (writeText(context, uri, vm.exportText(roster))) "Exported ${roster.name}." else "Could not write that file.")
    }

    Box {
        IconButton({ open = true }) { Icon(Icons.Default.MoreVert, "Force options") }
        DropdownMenu(open, { open = false }) {
            @Composable fun entry(label: String, action: () -> Unit) = DropdownMenuItem({ Text(label) }, { open = false; action() })
            entry("Rename") { renaming = true }
            for (format in vm.data.config.formats) if (format.id != roster.formatId) {
                entry("Change to ${format.points} points") { vm.updateRoster(roster.id) { it.copy(formatId = format.id) } }
            }
            entry("Duplicate") {
                vm.copyRoster(roster)
                vm.showMessage("Copied as ${roster.name} copy.")
            }
            entry("Share as text") { shareText(context, vm.rosterRules.asText(roster)) }
            entry("Export file") { export.launch("${roster.name.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "force" }}.json") }
            entry("Delete") { deleting = true }
        }
    }
    if (renaming) {
        var name by rememberSaveable { mutableStateOf(roster.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename force") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                TextButton({
                    vm.updateRoster(roster.id) { it.copy(name = name.trim()) }
                    renaming = false
                }, enabled = name.isNotBlank()) { Text("Rename") }
            },
            dismissButton = { TextButton({ renaming = false }) { Text("Cancel") } },
        )
    }
    if (deleting) ConfirmDialog("Delete ${roster.name}?", "This cannot be undone.", "Delete", {
        onDeleted()
        vm.deleteRoster(roster.id)
    }) { deleting = false }
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

private fun writeText(context: Context, uri: Uri, text: String): Boolean = try {
    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) } != null
} catch (_: IOException) {
    false
}

private fun readText(context: Context, uri: Uri): String? = try {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArray(MAX_IMPORT_BYTES)
        var size = 0
        while (size < buffer.size) {
            val count = stream.read(buffer, size, buffer.size - size)
            if (count < 0) break
            size += count
        }
        buffer.decodeToString(0, size)
    }
} catch (_: IOException) {
    null
}
