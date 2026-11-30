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
import com.netagent.ai.ui.dashboard.DashboardViewModel
import com.netagent.ai.ui.detail.MissionDetailScreen
import com.netagent.ai.ui.lab.LabScreen
import com.netagent.ai.ui.logs.LogsScreen
import com.netagent.ai.ui.settings.SettingsScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val LAB = "lab/{missionId}?curl={curl}&targets={targets}"
    const val DETAIL = "detail/{missionId}"
    const val LOGS = "logs?missionId={missionId}"
    const val SETTINGS = "settings"

    fun lab(missionId: Long = 0L, curl: String = "", targets: String = ""): String {
        val enc = java.net.URLEncoder.encode(curl, "UTF-8")
        val encT = java.net.URLEncoder.encode(targets, "UTF-8")
        return "lab/$missionId?curl=$enc&targets=$encT"
    }
    fun detail(missionId: Long) = "detail/$missionId"
    fun logs(missionId: Long = -1L) = "logs?missionId=$missionId"
}

private data class Tab(val pattern: String, val destination: String, val icon: ImageVector, val labelRes: Int)

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val tabs = listOf(
        Tab(Routes.DASHBOARD, Routes.DASHBOARD, Icons.Filled.Edit, R.string.missions),
        Tab(Routes.LAB, Routes.lab(), Icons.Filled.List, R.string.lab_title),
        Tab(Routes.LOGS, Routes.logs(), Icons.Filled.List, R.string.logs),
        Tab(Routes.SETTINGS, Routes.SETTINGS, Icons.Filled.Settings, R.string.settings)
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.pattern,
                        onClick = {
                            navController.navigate(tab.destination) {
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
                    onNew = { navController.navigate(Routes.lab()) },
                    onProgram = { id -> navController.navigate(Routes.lab(id)) },
                    onDetail = { id -> navController.navigate(Routes.detail(id)) },
                    onLogs = { id -> navController.navigate(Routes.logs(id)) },
                    onSample = {
                        navController.navigate(
                            Routes.lab(0L, DashboardViewModel.SAMPLE_CURL, DashboardViewModel.SAMPLE_TARGETS)
                        )
                    }
                )
            }
            composable(
                Routes.LAB,
                arguments = listOf(
                    navArgument("missionId") { defaultValue = 0L },
                    navArgument("curl") { defaultValue = "" },
                    navArgument("targets") { defaultValue = "" }
                )
            ) { entry ->
                val id = entry.arguments?.getLong("missionId") ?: 0L
                val curl = entry.arguments?.getString("curl")?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: ""
                val targets = entry.arguments?.getString("targets")?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: ""
                LabScreen(
                    missionId = id,
                    prefillCurl = curl,
                    prefillTargets = targets,
                    onBack = { navController.popBackStack() },
                    onSaved = { savedId ->
                        navController.navigate(Routes.detail(savedId)) {
                            popUpTo(Routes.LAB) { inclusive = true }
                        }
                    }
                )
            }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument("missionId") { defaultValue = 0L })
            ) { entry ->
                val id = entry.arguments?.getLong("missionId") ?: 0L
                MissionDetailScreen(
                    missionId = id,
                    onBack = { navController.popBackStack() },
                    onReprogram = { mid -> navController.navigate(Routes.lab(mid)) },
                    onLogs = { mid -> navController.navigate(Routes.logs(mid)) }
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
