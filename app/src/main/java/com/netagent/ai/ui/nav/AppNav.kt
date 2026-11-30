package com.netagent.ai.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.netagent.ai.R
import com.netagent.ai.ui.dashboard.DashboardScreen
import com.netagent.ai.ui.editor.EditorScreen
import com.netagent.ai.ui.logs.LogsScreen
import com.netagent.ai.ui.settings.SettingsScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val EDITOR = "editor/{missionId}"
    const val LOGS = "logs?missionId={missionId}"
    const val SETTINGS = "settings"

    fun editor(missionId: Long = 0L) = "editor/$missionId"
    fun logs(missionId: Long = -1L) = "logs?missionId=$missionId"
}

private data class Tab(val route: String, val icon: ImageVector, val labelRes: Int)

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val tabs = listOf(
        Tab(Routes.DASHBOARD, Icons.Filled.Edit, R.string.missions),
        Tab(Routes.LOGS, Icons.Filled.List, R.string.logs),
        Tab(Routes.SETTINGS, Icons.Filled.Settings, R.string.settings)
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(androidx.compose.ui.res.stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onEdit = { id -> navController.navigate(Routes.editor(id)) },
                    onNew = { navController.navigate(Routes.editor(0L)) },
                    onLogs = { id -> navController.navigate(Routes.logs(id)) }
                )
            }
            composable(
                Routes.EDITOR,
                arguments = listOf(navArgument("missionId") { defaultValue = 0L })
            ) { entry ->
                val id = entry.arguments?.getLong("missionId") ?: 0L
                EditorScreen(
                    missionId = id,
                    onDone = { navController.popBackStack() },
                    onOpenLogs = { navController.navigate(Routes.logs(id)) }
                )
            }
            composable(
                Routes.LOGS,
                arguments = listOf(navArgument("missionId") { defaultValue = -1L })
            ) { entry ->
                val id = entry.arguments?.getLong("missionId") ?: -1L
                LogsScreen(missionId = id, onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
        }
    }
}
