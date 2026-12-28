package io.github.garemat.fsuo.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    FORCES("forces", "Forces", Icons.AutoMirrored.Filled.List),
    UNITS("units", "Units", Icons.Default.Person),
    RULES("rules", "Rules", Icons.Default.Info),
    BATTLE("battle", "Battle", Icons.Default.Place),
}

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    fun openTab(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Palette.Panel) {
                for (tab in Tab.entries) NavigationBarItem(
                    selected = route?.substringBefore('/') == tab.route,
                    onClick = { openTab(tab) },
                    icon = { Icon(tab.icon, null) },
                    label = { Text(tab.label) },
                )
            }
        },
    ) { padding ->
        NavHost(nav, Tab.FORCES.route, Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable("forces") { ForcesScreen(vm, onOpen = { nav.navigate("forces/$it") }) }
            composable("forces/{id}") { entry ->
                ForceScreen(
                    vm,
                    entry.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onUnit = { nav.navigate("units/unit/$it") },
                    onBattle = { openTab(Tab.BATTLE) },
                )
            }
            composable("units") { UnitsScreen(vm, onUnit = { nav.navigate("units/unit/$it") }, onFaction = { nav.navigate("units/faction/$it") }) }
            composable("units/unit/{id}") { entry -> UnitScreen(vm, entry.arguments?.getString("id").orEmpty()) { nav.popBackStack() } }
            composable("units/faction/{id}") { entry ->
                FactionScreen(vm, entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onUnit = { nav.navigate("units/unit/$it") })
            }
            composable("rules") { ReferenceScreen(vm, onRule = { nav.navigate("rules/$it") }) }
            composable("rules/{id}") { entry -> RuleScreen(vm, entry.arguments?.getString("id").orEmpty()) { nav.popBackStack() } }
            composable("battle") { BattleScreen(vm, onForces = { openTab(Tab.FORCES) }) }
        }
    }
}
