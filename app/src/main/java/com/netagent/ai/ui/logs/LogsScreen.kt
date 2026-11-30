package com.netagent.ai.ui.logs

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netagent.ai.data.db.AttemptLogEntity
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.ui.components.CheckLine
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.CodeBlock
import com.netagent.ai.ui.components.EmptyState
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.decisionTone
import com.netagent.ai.ui.components.statusTone
import com.netagent.ai.ui.theme.LocalAccents

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(missionId: Long, onBack: () -> Unit) {
    val vm: LogsViewModel = viewModel()
    val runs by vm.runs.collectAsStateWithLifecycle()
    val selectedRun by vm.selectedRunId.collectAsStateWithLifecycle()
    val attempts by vm.attempts.collectAsStateWithLifecycle()

    val visibleRuns = if (missionId > 0) runs.filter { it.missionId == missionId } else runs

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("السجلات", fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (selectedRun != null) "محاولات التشغيلة" else "تشغيلات الوكيل",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (selectedRun != null) vm.selectRun(null) else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        when {
            selectedRun == null && visibleRuns.isEmpty() -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyState(
                        icon = Icons.Filled.List,
                        title = "لا سجلات بعد",
                        message = "شغّل أي مهمة ثم عُد هنا لمتابعة قرارات الوكيل خطوة بخطوة"
                    )
                }
            }
            selectedRun != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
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
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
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
    val accents = LocalAccents.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Box(
            Modifier
                .width(6.dp)
                .fillMaxSize()
                .background(
                    when (run.status) {
                        "SUCCESS" -> accents.success
                        "RUNNING" -> accents.info
                        "PARTIAL" -> accents.warn
                        else -> accents.error
                    }
                )
        )
        Column(Modifier.weight(1f).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    run.missionName,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusChip(runStatusLabel(run.status), statusTone(run.status))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusChip("أهداف: ${run.totalTargets}", ChipTone.NEUTRAL)
                StatusChip("نجح: ${run.succeeded}", ChipTone.SUCCESS)
                StatusChip("فشل: ${run.failed}", ChipTone.ERROR)
                StatusChip("محاولات: ${run.totalAttempts}", ChipTone.INFO)
                if (run.patches > 0) StatusChip("ترقيعات: ${run.patches}", ChipTone.WARN)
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .animateContentSize()
            .clickable { expanded = !expanded }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("محاولة ${log.attemptNo}", fontWeight = FontWeight.Bold)
            Text(
                log.target.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                maxLines = 1
            )
            if (log.networkError.isNotBlank()) {
                StatusChip("خطأ نقل", ChipTone.ERROR)
            } else if (log.scriptError.isNotBlank()) {
                StatusChip("خطأ كود", ChipTone.ERROR)
            } else {
                StatusChip("HTTP ${log.statusCode}", httpTone(log.statusCode))
            }
            if (log.agentDecision.isNotBlank()) {
                StatusChip(decisionLabel(log.agentDecision), decisionTone(log.agentDecision))
            }
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .width(18.dp)
                    .padding(0.dp)
            )
        }

        if (!expanded) {
            Text(
                log.agentReason.ifBlank { "اضغط لعرض التفاصيل الكاملة" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            if (log.criteriaSummary.isNotBlank()) {
                Text("مطابقة المعايير (الحكم المحلي):", style = MaterialTheme.typography.labelMedium)
                log.criteriaSummary.split(" | ").filter { it.isNotBlank() }.forEach { line ->
                    val passed = line.startsWith("✔")
                    CheckLine(line.removePrefix("✔").removePrefix("✘").trim(), passed)
                }
            }

            if (log.scriptError.isNotBlank()) {
                Text("خطأ في كود الوكيل:", style = MaterialTheme.typography.labelMedium)
                CodeBlock(log.scriptError, maxLines = 8)
            }

            if (log.agentConsulted || log.agentReason.isNotBlank()) {
                Text("قرار الوكيل:", style = MaterialTheme.typography.labelMedium)
                if (log.agentReason.isNotBlank()) {
                    Text(log.agentReason, style = MaterialTheme.typography.bodySmall)
                }
                if (log.agentModJson.isNotBlank()) {
                    Text("التعديلات المطبّقة:", style = MaterialTheme.typography.labelMedium)
                    CodeBlock(prettyJson(log.agentModJson), maxLines = 8)
                }
                if (log.nextDelayMs > 0) {
                    Text(
                        "الانتظار قبل المحاولة القادمة: ${log.nextDelayMs} م.ث",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Text("الطلب المُرسل:", style = MaterialTheme.typography.labelMedium)
            Text(
                "${log.method} ${log.url}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (log.requestHeaders.isNotBlank()) {
                Text("الترويسات:", style = MaterialTheme.typography.labelMedium)
                CodeBlock(prettyJson(log.requestHeaders), maxLines = 6)
            }
            if (log.requestBody.isNotBlank()) {
                Text("المتن:", style = MaterialTheme.typography.labelMedium)
                CodeBlock(log.requestBody, maxLines = 6)
            }

            Text("الاستجابة:", style = MaterialTheme.typography.labelMedium)
            if (log.networkError.isNotBlank()) {
                Text("خطأ شبكة: ${log.networkError}", color = MaterialTheme.colorScheme.error)
            }
            if (log.responseHeaders.isNotBlank()) {
                Text("الترويسات:", style = MaterialTheme.typography.labelMedium)
                CodeBlock(prettyJson(log.responseHeaders), maxLines = 5)
            }
            CodeBlock(log.responseBody.ifBlank { "(فارغ)" }, maxLines = 10)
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
    "PATCH" -> "ترقيع حي للكود"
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
