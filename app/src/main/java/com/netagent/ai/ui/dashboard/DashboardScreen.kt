package com.netagent.ai.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netagent.ai.R
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.EmptyState
import com.netagent.ai.ui.components.PrimaryButton
import com.netagent.ai.ui.components.StatTile
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.TonalButton
import com.netagent.ai.ui.components.statusTone
import com.netagent.ai.ui.theme.LocalAccents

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
    val aiReady by vm.aiReady.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<MissionEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---------- brand hero ----------
        item {
            BrandHeader(aiReady = aiReady)
        }
        // ---------- stats ----------
        item {
            val total = missions.size
            val runCount = running.size
            val okCount = missions.count { it.lastStatus == "SUCCESS" }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("$total", "المهام", ChipTone.NEUTRAL, Modifier.weight(1f))
                StatTile("$runCount", "قيد التشغيل", if (runCount > 0) ChipTone.INFO else ChipTone.NEUTRAL, Modifier.weight(1f))
                StatTile("$okCount", "ناجحة", if (okCount > 0) ChipTone.SUCCESS else ChipTone.NEUTRAL, Modifier.weight(1f))
            }
        }

        if (missions.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptyState(
                        icon = Icons.Filled.Home,
                        title = stringResourceSafe(R.string.empty_title),
                        message = stringResourceSafe(R.string.empty_message)
                    )
                    PrimaryButton(
                        text = "برمجة مهمة جديدة",
                        onClick = onNew,
                        icon = Icons.Filled.Add,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    TonalButton(text = stringResourceSafe(R.string.try_sample), onClick = onSample)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "كل ما تحتاجه: أمر cURL + قائمة الأرقام — والوكيل يحلل ويكتب الكود ويختبر بنفسه.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "مهامك (${missions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TonalButton("+ مهمة جديدة", onClick = onNew)
                }
            }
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

/** Brand hero: gradient medallion + name + tagline + engine mode chip. */
@Composable
private fun BrandHeader(aiReady: Boolean) {
    val accents = LocalAccents.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(accents.brandBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Home, contentDescription = null, tint = accents.onBrand, modifier = Modifier.size(30.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
        ) {
            Text(
                stringResourceSafe(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                stringResourceSafe(R.string.app_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusChip(
                if (aiReady) "محرك + ذكاء AI" else "محرك محلي",
                if (aiReady) ChipTone.SUCCESS else ChipTone.INFO
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    Icons.Filled.Info, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp)
                )
                Text(
                    "v3.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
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
    val accents = LocalAccents.current
    val targetCount = mission.targets.lines().map { it.trim() }.count { it.isNotEmpty() }
    val latest: RunEntity? by latestRun().collectAsStateWithLifecycle(initialValue = null)
    val programmed = mission.isProgrammed
    val statusColor = when {
        isRunning -> accents.info
        mission.lastStatus == "SUCCESS" -> accents.success
        mission.lastStatus == "FAILED" || mission.lastStatus == "CANCELLED" -> accents.error
        mission.lastStatus == "PARTIAL" -> accents.warn
        else -> MaterialTheme.colorScheme.outline
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable { onDetail() }
    ) {
        // status stripe
        Box(
            Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(statusColor)
        )
        Column(
            Modifier
                .weight(1f)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    mission.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        StatusChip(stringResourceSafe(R.string.status_running), ChipTone.INFO)
                    }
                } else if (mission.lastStatus.isNotBlank()) {
                    StatusChip(statusLabel(mission.lastStatus), statusTone(mission.lastStatus))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusChip(stringResourceSafe(R.string.targets_count, targetCount), ChipTone.NEUTRAL)
                StatusChip(
                    if (programmed) "مبرمجة ✓" else "تحتاج برمجة",
                    if (programmed) ChipTone.SUCCESS else ChipTone.WARN
                )
                latest?.let { l ->
                    StatusChip(
                        "${l.succeeded}✔ ${l.failed}✘ ${l.totalAttempts}↻",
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

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (programmed) {
                    TonalButton(
                        text = if (isRunning) stringResourceSafe(R.string.stop) else stringResourceSafe(R.string.run),
                        onClick = if (isRunning) onStop else onRun,
                        modifier = Modifier.weight(1f)
                    )
                    IconAction(Icons.Filled.List, stringResourceSafe(R.string.logs), onLogs)
                    IconAction(Icons.Filled.Settings, stringResourceSafe(R.string.edit), onDetail)
                    IconAction(Icons.Filled.Delete, stringResourceSafe(R.string.delete), onDelete, danger = true)
                } else {
                    TonalButton(text = "برمجة عبر الوكيل", onClick = onProgram, modifier = Modifier.weight(1f))
                    IconAction(Icons.Filled.List, stringResourceSafe(R.string.logs), onLogs)
                    IconAction(Icons.Filled.Delete, stringResourceSafe(R.string.delete), onDelete, danger = true)
                }
            }
        }
    }
}

@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
    danger: Boolean = false
) {
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = desc,
            tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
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
