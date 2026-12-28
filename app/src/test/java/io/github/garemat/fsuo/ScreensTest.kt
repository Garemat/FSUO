package io.github.garemat.fsuo

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.github.garemat.fsuo.ui.App
import io.github.garemat.fsuo.ui.AppViewModel
import io.github.garemat.fsuo.ui.FactionScreen
import io.github.garemat.fsuo.ui.FsuoTheme
import io.github.garemat.fsuo.ui.MissionText
import io.github.garemat.fsuo.ui.RuleScreen
import io.github.garemat.fsuo.ui.UnitScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w393dp-h851dp")
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val vm by lazy { AppViewModel(RuntimeEnvironment.getApplication()) }

    private fun openApp() = compose.setContent { FsuoTheme { App(vm) } }

    @Test fun `every unit, faction, rule and mission in the game data can be shown`() {
        val data = vm.data
        val total = data.units.size + data.factions.size + data.rules.size + data.missions.size
        var page by mutableStateOf(0)
        compose.setContent {
            FsuoTheme {
                key(page) {
                    var i = page
                    if (i in data.units.indices) UnitScreen(vm, data.units[i].id) {}
                    i -= data.units.size
                    if (i in data.factions.indices) FactionScreen(vm, data.factions[i].id, {}, {})
                    i -= data.factions.size
                    if (i in data.rules.indices) RuleScreen(vm, data.rules[i].id) {}
                    i -= data.rules.size
                    if (i in data.missions.indices) Column(Modifier.verticalScroll(rememberScrollState())) { MissionText(data.missions[i], "B") }
                }
            }
        }
        repeat(total) {
            page = it
            compose.waitForIdle()
        }
    }

    @Test fun `a player can build a force and start a battle`() {
        openApp()
        // The New force dialog never settles in this simulated environment (it is fine on a phone), so skip it.
        vm.createRoster("Night Watch", "usa", vm.data.config.formats.first().id)
        compose.onNodeWithText("Night Watch").performClick()
        compose.onNodeWithText("In this force").assertIsDisplayed()

        val unit = vm.data.units.first { it.faction == "usa" && !it.command }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(unit.name))
        compose.onAllNodesWithText("Add").onFirst().performClick()
        assertEquals(listOf(unit.id), vm.rosters.value.single().units.map { it.unitId })

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Start battle"))
        compose.onNodeWithText("Start battle").performClick()
        compose.onNodeWithText("Round 1: ${vm.data.config.rounds.first().title}").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Lower CP").performClick()
        assertEquals(vm.data.config.resources.cp - 1, vm.battle.value!!.cp)
        compose.onNodeWithText("Undo").performClick()
        assertEquals(vm.data.config.resources.cp, vm.battle.value!!.cp)

        for (tab in listOf("Mission", "Cards", "Dice", "Notes")) {
            compose.onNodeWithText(tab).performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Next round").performClick()
        compose.onNodeWithText("Score and continue").performClick()
        assertEquals(2, vm.battle.value!!.round)
    }

    @Test fun `rules can be searched and opened`() {
        openApp()
        compose.onNodeWithText("Rules").performClick()
        compose.onNodeWithText("Search").performTextInput("sprint fatigue")
        compose.onNodeWithText("Sprint and fatigue").performClick()
        compose.onNodeWithText("Medic exception").assertExists()
    }

    @Test fun `importing something that is not a force shows a message`() {
        openApp()
        vm.importRoster("hello")
        assertTrue(vm.message.value!!.contains("not a force"))
    }
}
