package io.github.garemat.fsuo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.garemat.fsuo.game.Dice

private enum class RollType(val label: String, val opposed: Boolean, val help: String) {
    RANGED("Ranged", true, "Attack uses OE, defence uses DE. Add cover to defence."),
    ASSAULT("Close Assault", true, "The attacker's +1 die is added for you. Cover adds nothing."),
    TEST("Secure or test", false, "Uses E. Each 4+ is a success."),
    RALLY("Rally", false, "Uses E, with −1 for Shaken. 4 and 5 remove one Suppression, 6 removes two."),
    SINGLE("Single D6", false, "Grenades and mortars."),
    D3("D3", false, "Priority objective and other D3 rolls."),
}

private class Roll(val headline: String, val details: List<String>, val attack: List<Int>, val defence: List<Int> = emptyList(), val success: Int)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiceTab(vm: AppViewModel) {
    val dice = vm.dice
    val success = vm.data.config.dice.success
    var type by rememberSaveable { mutableStateOf(RollType.RANGED) }
    var attack by rememberSaveable { mutableIntStateOf(3) }
    var attackModifier by rememberSaveable { mutableIntStateOf(0) }
    var defence by rememberSaveable { mutableIntStateOf(3) }
    var defenceModifier by rememberSaveable { mutableIntStateOf(0) }
    var fivesCritical by rememberSaveable { mutableStateOf(false) }
    var roll by remember { mutableStateOf<Roll?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(roll) { if (roll != null) scroll.animateScrollTo(0) }

    val pooled = type != RollType.SINGLE && type != RollType.D3
    val attackPool = dice.pool(attack, attackModifier + if (type == RollType.ASSAULT) 1 else 0)
    val defencePool = dice.pool(defence, defenceModifier)

    Column {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in RollType.entries) FilterChip(type == option, { type = option; roll = null }, { Text(option.label) })
            }
            roll?.let { result ->
                Panel(accent = Palette.Gold) {
                    Text(result.headline, style = MaterialTheme.typography.headlineSmall, color = Palette.Gold)
                    DiceRow(if (result.defence.isEmpty()) null else "Attacker", result.attack, result.success)
                    if (result.defence.isNotEmpty()) DiceRow("Defender", result.defence, result.success)
                    result.details.forEach { Muted(it) }
                }
            }
            Muted(type.help)
            if (pooled) {
                PoolRow(if (type.opposed) "Attacker" else "Your dice", attack, { attack = it }, attackModifier, { attackModifier = it }, attackPool)
                if (type.opposed) PoolRow("Defender", defence, { defence = it }, defenceModifier, { defenceModifier = it }, defencePool)
            }
            if (type == RollType.RANGED) FilterChip(fivesCritical, { fivesCritical = !fivesCritical }, { Text("Critical on 5+ (Sharpshooter)") })
        }
        PrimaryButton({ roll = roll(dice, type, attackPool, defencePool, if (fivesCritical) 5 else 6, success) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 52.dp)) {
            Text("Roll")
        }
    }
}

private fun roll(dice: Dice, type: RollType, attackPool: Int, defencePool: Int, criticalOn: Int, success: Int): Roll = when (type) {
    RollType.RANGED -> {
        val result = dice.ranged(dice.roll(attackPool), dice.roll(defencePool), criticalOn)
        val ones = result.attack.count { it == 1 }
        Roll(
            "Defender takes ${result.suppression} Suppression",
            listOfNotNull(
                "${result.attackSuccesses} against ${result.defenceSuccesses}.",
                if (result.critical) "Includes +1 for a critical." else null,
                if (ones > 0) "$ones natural 1${if (ones > 1) "s" else ""}: check for friendly fire." else null,
            ),
            result.attack, result.defence, success,
        )
    }
    RollType.ASSAULT -> {
        val result = dice.closeAssault(dice.roll(attackPool), dice.roll(defencePool))
        val headline = when {
            result.attackSuccesses > result.defenceSuccesses -> "Defender loses one model"
            result.attackSuccesses < result.defenceSuccesses -> "Attacker loses one model"
            else -> "Draw, no losses"
        }
        Roll(headline, listOf("${result.attackSuccesses} against ${result.defenceSuccesses}."), result.attack, result.defence, success)
    }
    RollType.TEST -> dice.roll(attackPool).let { Roll("${dice.successes(it)} successes".replace(Regex("^1 successes"), "1 success"), emptyList(), it, success = success) }
    RollType.RALLY -> dice.roll(attackPool).let { Roll("Remove ${dice.rallied(it)} Suppression", emptyList(), it, success = success) }
    RollType.SINGLE -> dice.roll(1).let { Roll("Rolled ${it.first()}", emptyList(), it, success = success) }
    RollType.D3 -> dice.d3().let { Roll("Rolled $it", emptyList(), listOf(it), success = 7) }
}

@Composable
private fun PoolRow(name: String, base: Int, onBase: (Int) -> Unit, modifier: Int, onModifier: (Int) -> Unit, pool: Int) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("Rolls $pool", style = MaterialTheme.typography.titleMedium, color = Palette.Gold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Counter("Dice", "$base", { onBase(base + it) }, canLower = base > 1, canRaise = base < 10)
            Counter("Modifier", if (modifier > 0) "+$modifier" else "$modifier".replace('-', '−'), { onModifier(modifier + it) }, canLower = modifier > -5, canRaise = modifier < 5)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiceRow(label: String?, values: List<Int>, success: Int) {
    if (label != null) Muted(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (value in values) {
            val good = value >= success
            Surface(
                Modifier.size(38.dp).semantics(mergeDescendants = true) { contentDescription = if (good) "$value, success" else "$value" },
                shape = MaterialTheme.shapes.small,
                color = if (good) Palette.Gold else Palette.PanelRaised,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("$value", style = MaterialTheme.typography.titleLarge, color = if (good) Palette.Background else Palette.Muted)
                }
            }
        }
    }
}
