package com.netagent.ai.ui.logs

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netagent.ai.data.db.AttemptLogEntity
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.ui.components.CheckLine
import com.netagent.ai.ui.components.CodeBlock
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.EmptyState
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.decisionTone
import com.netagent.ai.ui.components.statusTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(missionId: Long, onBack: () -> Unit) {
    val vm: LogsViewModel = viewModel()
    val runs by vm.runs.collectAsStateWithLifecycle()
    val selectedRun by vm.selectedRunId.collectAsStateWithLifecycle()
    val attempts by vm.attempts.collectAsStateWithLifecycle()

    val visibleRuns = if (missionId > 0) runs.filter { it.missionId == missionId } else runs

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("سجل العميل الذكي", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (selectedRun != null) {
                        IconButton(onClick = { vm.selectRun(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            selectedRun == null && visibleRuns.isEmpty() -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyState(
                        title = "لا سجلات بعد",
                        message = "شغّل أي مهمة ثم عُد هنا لمتابعة قرارات الوكيل خطوة بخطوة"
                    )
                }
            }
            selectedRun != null -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(attempts, key = { it.id }) { log ->
                        AttemptCard(log)
                    }
                    if (attempts.isEmpty()) {
                        item {
                            Text(
                                "لا محاولات مسجلة لهذه التشغيلة بعد…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleRuns, key = { it.id }) { run ->
                        RunCard(run) { vm.selectRun(run.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunCard(run: RunEntity, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(run.missionName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusChip(runStatusLabel(run.status), statusTone(run.status))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip("أهداف: ${run.totalTargets}", ChipTone.NEUTRAL)
                StatusChip("نجح: ${run.succeeded}", ChipTone.SUCCESS)
                StatusChip("فشل: ${run.failed}", ChipTone.ERROR)
                StatusChip("محاولات: ${run.totalAttempts}", ChipTone.INFO)
                if (run.patches > 0) StatusChip("ترقيعات حية: ${run.patches} 🩹", ChipTone.WARN)
            }
            Text(
                formatTime(run.startedAt) + if (run.stopReason.isNotBlank()) " · ${stopReasonLabel(run.stopReason)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AttemptCard(log: AttemptLogEntity) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { expanded = !expanded }
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header line: attempt / target / status / latency / decision
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("محاولة ${log.attemptNo}", fontWeight = FontWeight.Bold)
                Text(
                    log.target.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                if (log.networkError.isNotBlank()) {
                    StatusChip("خطأ نقل", ChipTone.ERROR)
                } else if (log.scriptError.isNotBlank()) {
                    StatusChip("خطأ كود", ChipTone.ERROR)
                } else {
                    StatusChip("HTTP ${log.statusCode}", httpTone(log.statusCode))
                }
                StatusChip("${log.latencyMs} م.ث", ChipTone.NEUTRAL)
                if (log.agentDecision.isNotBlank()) {
                    StatusChip(decisionLabel(log.agentDecision), decisionTone(log.agentDecision))
                }
            }

            if (expanded) {
                // Local criteria verdict
                SectionCard(title = "مطابقة المعايير (الحكم المحلي)") {
                    StatusChip(
                        if (log.criteriaPassed) "نجاح ✔" else "فشل ✘",
                        if (log.criteriaPassed) ChipTone.SUCCESS else ChipTone.ERROR
                    )
                    log.criteriaSummary.split(" | ").filter { it.isNotBlank() }.forEach { line ->
                        val passed = line.startsWith("✔")
                        CheckLine(line.removePrefix("✔").removePrefix("✘").trim(), passed)
                    }
                }

                if (log.scriptError.isNotBlank()) {
                    SectionCard(title = "خطأ في كود الوكيل 🐞") {
                        CodeBlock(log.scriptError, maxLines = 8)
                    }
                }

                if (log.agentConsulted || log.agentReason.isNotBlank()) {
                    SectionCard(title = "قرار الوكيل") {
                        StatusChip(
                            decisionLabel(log.agentDecision),
                            decisionTone(log.agentDecision)
                        )
                        if (log.agentReason.isNotBlank()) {
                            Text(log.agentReason, style = MaterialTheme.typography.bodySmall)
                        }
                        if (log.agentModJson.isNotBlank()) {
                            Text("التعديلات المطبّقة:", style = MaterialTheme.typography.labelMedium)
                            CodeBlock(prettyJson(log.agentModJson), maxLines = 8)
                        }
                        if (log.nextDelayMs > 0) {
                            Text("الانتظار قبل المحاولة القادمة: ${log.nextDelayMs} م.ث", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                SectionCard(title = "الطلب المُرسل") {
                    Text("${log.method} ${log.url}", style = MaterialTheme.typography.bodySmall)
                    if (log.requestHeaders.isNotBlank()) {
                        Text("الترويسات:", style = MaterialTheme.typography.labelMedium)
                        CodeBlock(prettyJson(log.requestHeaders), maxLines = 6)
                    }
                    if (log.requestBody.isNotBlank()) {
                        Text("المتن:", style = MaterialTheme.typography.labelMedium)
                        CodeBlock(log.requestBody, maxLines = 6)
                    }
                }

                SectionCard(title = "الاستجابة") {
                    if (log.networkError.isNotBlank()) {
                        Text("خطأ شبكة: ${log.networkError}", color = MaterialTheme.colorScheme.error)
                    }
                    if (log.responseHeaders.isNotBlank()) {
                        Text("الترويسات:", style = MaterialTheme.typography.labelMedium)
                        CodeBlock(prettyJson(log.responseHeaders), maxLines = 5)
                    }
                    Text("المتن:", style = MaterialTheme.typography.labelMedium)
                    CodeBlock(log.responseBody.ifBlank { "(فارغ)" }, maxLines = 10)
                }
            } else {
                Text(
                    log.agentReason.ifBlank { "اضغط لعرض التفاصيل الكاملة" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private fun httpTone(code: Int): ChipTone = when (code) {
    in 200..299 -> ChipTone.SUCCESS
    in 300..399 -> ChipTone.INFO
    in 400..499 -> ChipTone.WARN
    else -> ChipTone.ERROR
}

private fun runStatusLabel(status: String): String = when (status) {
    "RUNNING" -> "قيد التشغيل"
    "SUCCESS" -> "نجاح"
    "PARTIAL" -> "جزئي"
    "FAILED" -> "فشل"
    "CANCELLED" -> "ملغى"
    else -> "—"
}

private fun stopReasonLabel(reason: String): String = when (reason) {
    "FIRST_SUCCESS" -> "توقف عند أول نجاح"
    "GLOBAL_BUDGET" -> "نفاد السقف الإجمالي"
    "CANCELLED" -> "أوقفه المستخدم"
    else -> reason
}

private fun decisionLabel(decision: String): String = when (decision) {
    "SUCCESS" -> "نجاح"
    "RETRY" -> "إعادة مع تعديل"
    "FAIL" -> "فشل نهائي"
    "LOCAL_FALLBACK" -> "بديل محلي"
    "PATCH" -> "ترقيع حي للكود 🩹"
    else -> decision
}

private fun formatTime(ts: Long): String =
    java.text.SimpleDateFormat("MM/dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(ts))

private fun prettyJson(raw: String): String = try {
    org.json.JSONObject(raw).toString(2)
} catch (e: Exception) {
    try {
        org.json.JSONArray(raw).toString(2)
    } catch (e2: Exception) {
        raw
    }
}
