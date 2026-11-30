package com.netagent.ai.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.netagent.ai.domain.agent.AgentProgrammer
import com.netagent.ai.ui.components.CheckLine
import com.netagent.ai.ui.components.CodeBlock
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.DevBadge
import com.netagent.ai.ui.components.LabStepCard
import com.netagent.ai.ui.components.LabStepState
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.TechField
import com.netagent.ai.ui.components.decisionTone
import com.netagent.ai.ui.components.statusTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabScreen(
    missionId: Long,
    prefillCurl: String = "",
    prefillTargets: String = "",
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val vm: LabViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showScriptEditor by remember { mutableStateOf(false) }

    LaunchedEffect(missionId, prefillCurl) {
        vm.load(missionId, prefillCurl, prefillTargets)
    }
    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it); vm.dismissError() }
    }
    LaunchedEffect(state.savedMissionId) {
        state.savedMissionId?.let { id ->
            snackbar.showSnackbar("تم حفظ المهمة ${if (state.autoRun) "وبدأ التشغيل" else ""}")
            vm.dismissSaved()
            onSaved(id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("مختبر الوكيل 🤖", fontWeight = FontWeight.Bold)
                        Text(
                            if (missionId > 0) "إعادة برمجة المهمة" else "برمجة مهمة جديدة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---------- المصدر: ما يزوّده المستخدم فقط ----------
            SectionCard(
                title = "المصدر",
                subtitle = "كل ما يحتاجه الوكيل: أمر cURL + الأرقام. الباقي يفهمه ويبرمجه بنفسه."
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = { v -> vm.update { it.copy(name = v) } },
                    label = { Text("اسم المهمة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TechField(
                    label = "أمر cURL",
                    value = state.curl,
                    onValueChange = { v -> vm.update { it.copy(curl = v) } },
                    singleLine = false,
                    minLines = 4,
                    placeholder = "curl -X POST \"https://api.example.com/send\" -H \"...\" -d '{\"phone\":\"0500000000\"}'"
                )
                OutlinedTextField(
                    value = state.targets,
                    onValueChange = { v -> vm.update { it.copy(targets = v) } },
                    label = { Text("الأرقام / الأهداف (سطر لكل واحد)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    placeholder = { Text("0500000000\n0511111111\n…") }
                )
                OutlinedTextField(
                    value = state.successHint,
                    onValueChange = { v -> vm.update { it.copy(successHint = v) } },
                    label = { Text("وصف النجاح (اختياري — إن تركته فارغاً اكتشفه الوكيل بنفسه)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    placeholder = { Text("مثال: الاستجابة تحتوي \"sent\" أو json فيه status=ok") }
                )
                Button(
                    onClick = { vm.start() },
                    enabled = !state.running && state.curl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.running) {
                        CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        if (state.running) "الوكيل يعمل: تحليل → كود → اختبار → تحسين…"
                        else "دع الوكيل يبرمج المهمة 🤖",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // ---------- مسار التطوير المباشر ----------
            if (state.steps.isNotEmpty()) {
                SectionCard(title = "مسار التطوير", subtitle = "قرارات الوكيل لحظة بلحظة") {
                    state.steps.forEachIndexed { i, step ->
                        val st = when {
                            step.ok && (step.phase == "done") -> LabStepState.DONE
                            step.ok -> LabStepState.DONE
                            else -> LabStepState.FAILED
                        }
                        LabStepCard(
                            index = i + 1,
                            title = step.title,
                            detail = step.detail,
                            state = if (step.phase == "test" && step.title.startsWith("اختبار مباشر")) LabStepState.RUNNING else st
                        )
                    }
                }
            }

            // ---------- الناتج ----------
            state.result?.let { result ->
                val program = result.program
                if (program != null) {
                    SectionCard(title = "ناتج الوكيل", subtitle = "الفهم والكود والمعايير — يمكنك تعديل الكود يدوياً قبل الحفظ") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DevBadge("فهم الوكيل")
                            StatusChip(
                                if (result.ok) "اختبار حي: نجاح ✔" else if (result.scriptValid) "كود سليم — الاختبار لم ينجح بعد" else "الكود غير سليم",
                                if (result.ok) ChipTone.SUCCESS else if (result.scriptValid) ChipTone.WARN else ChipTone.ERROR
                            )
                            StatusChip("تكرارات: ${result.iterations}", ChipTone.NEUTRAL)
                        }
                        Text(
                            program.understanding.ifBlank { "—" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (program.notes.isNotBlank()) {
                            Text(
                                "ملاحظات: ${program.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text("الكود الناتج (JavaScript):", style = MaterialTheme.typography.labelMedium)
                        CodeBlock(state.scriptDraft.ifBlank { program.script }, maxLines = 16)
                        TextButton(onClick = { showScriptEditor = true }) { Text("✎ تعديل الكود يدوياً") }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusChip(
                                "معايير النجاح التي حددها: ${criteriaSummary(program.criteria)}",
                                ChipTone.INFO
                            )
                        }
                        Text(
                            "سياسة الإعادة المقترحة: ${program.retry.maxAttemptsPerTarget} محاولات/هدف · تأخير ${program.retry.initialDelayMs} م.ث · تصاعد ×${program.retry.backoffMultiplier}" +
                                if (program.retry.stopOnFirstSuccess) " · توقف عند أول نجاح" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        result.finalTest?.let { t ->
                            if (t.checks.isNotEmpty()) {
                                Text("نتيجة مطابقة الكود للاختبار:", style = MaterialTheme.typography.labelMedium)
                                t.checks.take(6).forEach { CheckLine(it.label, it.passed) }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.autoRun,
                                onClick = { vm.update { it.copy(autoRun = !it.autoRun) } },
                                label = { Text("تشغيل مباشرة بعد الحفظ") }
                            )
                        }
                        Button(
                            onClick = { vm.save() },
                            enabled = state.scriptDraft.isNotBlank() && !state.running,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("حفظ المهمة 💾", fontWeight = FontWeight.Bold) }
                    }
                } else {
                    SectionCard(title = "تعذر الوصول للنموذج") {
                        Text(
                            result.transportError ?: "خطأ غير معروف",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "تحقق من المفتاح والموديل في الإعدادات ثم أعد المحاولة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ---- manual script editor dialog ----
    if (showScriptEditor) {
        var draft by remember(state.scriptDraft) { mutableStateOf(state.scriptDraft) }
        AlertDialog(
            onDismissRequest = { showScriptEditor = false },
            title = { Text("تعديل كود المهمة") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.editScript(draft)
                    showScriptEditor = false
                }) { Text("تطبيق") }
            },
            dismissButton = {
                TextButton(onClick = { showScriptEditor = false }) { Text("إلغاء") }
            }
        )
    }
}

private fun criteriaSummary(c: com.netagent.ai.domain.model.SuccessCriteria): String {
    val parts = mutableListOf<String>()
    if (c.statusCodes.isNotBlank()) parts += "HTTP ${c.statusCodes}"
    if (c.anyTexts.isNotBlank()) parts += "أي نص"
    if (c.allTexts.isNotBlank()) parts += "كل النصوص"
    if (c.regex.isNotBlank()) parts += "Regex"
    if (c.jsonRules.isNotEmpty()) parts += "${c.jsonRules.size} قاعدة JSON"
    return parts.joinToString(" · ").ifBlank { "— (الكود يقرر داخلياً)" }
}
