package com.netagent.ai.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netagent.ai.R
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.EmptyState
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.statusTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNew: () -> Unit,
    onProgram: (Long) -> Unit,
    onDetail: (Long) -> Unit,
    onLogs: (Long) -> Unit,
    onSample: () -> Unit = {}
) {
    val vm: DashboardViewModel = viewModel()
    val missions by vm.missions.collectAsStateWithLifecycle()
    val running by vm.runningMissions.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<MissionEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResourceSafe(R.string.app_name), fontWeight = FontWeight.Bold)
                        Text(
                            stringResourceSafe(R.string.app_tagline),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNew) {
                Icon(Icons.Filled.Add, contentDescription = stringResourceSafe(R.string.new_mission))
            }
        }
    ) { padding ->
        if (missions.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmptyState(
                    title = stringResourceSafe(R.string.empty_title),
                    message = stringResourceSafe(R.string.empty_message)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNew) { Text(stringResourceSafe(R.string.new_mission)) }
                    FilledTonalButton(onClick = onSample) { Text(stringResourceSafe(R.string.try_sample)) }
                }
                Text(
                    "أو افتح «المختبر» من الشريط السفلي والصق أمر cURL جاهزاً للتجربة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(missions, key = { it.id }) { mission ->
                    val isRunning = mission.id in running
                    MissionCard(
                        mission = mission,
                        isRunning = isRunning,
                        onRun = { vm.runMission(mission) },
                        onStop = { vm.stopMission(mission.id) },
                        onProgram = { onProgram(mission.id) },
                        onDetail = { onDetail(mission.id) },
                        onDelete = { pendingDelete = mission },
                        onLogs = { onLogs(mission.id) },
                        latestRun = { vm.latestRuns(mission.id) }
                    )
                }
            }
        }
    }

    pendingDelete?.let { mission ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResourceSafe(R.string.delete) + " — " + mission.name) },
            text = { Text(stringResourceSafe(R.string.delete_mission_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteMission(mission)
                    pendingDelete = null
                }) { Text(stringResourceSafe(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResourceSafe(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun MissionCard(
    mission: MissionEntity,
    isRunning: Boolean,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onProgram: () -> Unit,
    onDetail: () -> Unit,
    onDelete: () -> Unit,
    onLogs: () -> Unit,
    latestRun: @Composable () -> kotlinx.coroutines.flow.Flow<RunEntity?>
) {
    val targetCount = mission.targets.lines().map { it.trim() }.count { it.isNotEmpty() }
    val latest: RunEntity? by latestRun().collectAsStateWithLifecycle(initialValue = null)
    val programmed = mission.isProgrammed

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    mission.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (isRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        StatusChip(stringResourceSafe(R.string.status_running), ChipTone.INFO)
                    }
                } else {
                    StatusChip(statusLabel(mission.lastStatus), statusTone(mission.lastStatus))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(stringResourceSafe(R.string.targets_count, targetCount), ChipTone.NEUTRAL)
                StatusChip(
                    if (programmed) "كود الوكيل ✓" else "تحتاج برمجة",
                    if (programmed) ChipTone.SUCCESS else ChipTone.WARN
                )
                latest?.let { l ->
                    StatusChip(
                        "${l.succeeded}✔ / ${l.failed}✘ / ${l.totalAttempts}↻" +
                            if (l.patches > 0) " · ${l.patches}🩹" else "",
                        if (l.succeeded > 0) ChipTone.SUCCESS else ChipTone.ERROR
                    )
                }
            }

            Text(
                stringResourceSafe(R.string.last_run) + ": " + (latest?.let { formatTime(it.startedAt) }
                    ?: stringResourceSafe(R.string.never)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(2.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (programmed) {
                    FilledTonalButton(onClick = if (isRunning) onStop else onRun, modifier = Modifier.weight(1f)) {
                        if (isRunning) {
                            Text(stringResourceSafe(R.string.stop))
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(stringResourceSafe(R.string.run))
                        }
                    }
                } else {
                    Button(onClick = onProgram, modifier = Modifier.weight(1f)) {
                        Text("🤖 برمجة عبر الوكيل")
                    }
                }
                IconButton(onClick = onDetail) { Icon(Icons.Filled.Edit, contentDescription = stringResourceSafe(R.string.edit)) }
                IconButton(onClick = onLogs) { Icon(Icons.Filled.List, contentDescription = stringResourceSafe(R.string.logs)) }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResourceSafe(R.string.delete), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun statusLabel(status: String): String = when (status) {
    "RUNNING" -> "قيد التشغيل"
    "SUCCESS" -> "نجاح"
    "PARTIAL" -> "نجاح جزئي"
    "FAILED" -> "فشل"
    "CANCELLED" -> "ملغى"
    else -> "جاهز"
}

private fun formatTime(ts: Long): String {
    if (ts <= 0) return "—"
    return java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ts))
}

@Composable
private fun stringResourceSafe(id: Int): String = androidx.compose.ui.res.stringResource(id)

@Composable
private fun stringResourceSafe(id: Int, vararg args: Any): String =
    androidx.compose.ui.res.stringResource(id, *args)
