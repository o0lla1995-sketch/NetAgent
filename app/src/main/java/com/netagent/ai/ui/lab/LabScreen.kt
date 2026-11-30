package com.netagent.ai.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netagent.ai.domain.agent.AgentProgrammer
import com.netagent.ai.ui.components.CheckLine
import com.netagent.ai.ui.components.CodeBlock
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.DevBadge
import com.netagent.ai.ui.components.LabStepState
import com.netagent.ai.ui.components.MonoAreaField
import com.netagent.ai.ui.components.PrimaryButton
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.TechField
import com.netagent.ai.ui.components.TimelineStep
import com.netagent.ai.ui.components.TonalButton
import com.netagent.ai.ui.components.decisionTone

/**
 * THE LAB — the agent-programmer's cockpit: the user only supplies the
 * cURL command + numbers (+ optional success hint); the agent analyses,
 * codes, validates, LIVE-tests, infers criteria and improves — narrated
 * live through a timeline.
 */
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
    val aiReady by vm.aiReady.collectAsStateWithLifecycle()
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("مختبر الوكيل", fontWeight = FontWeight.ExtraBold)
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
                },
                actions = {
                    StatusChip(
                        if (aiReady) "محلي + ذكاء AI" else "محرك محلي",
                        if (aiReady) ChipTone.SUCCESS else ChipTone.INFO,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---------- المصدر: كل ما يزوّده المستخدم فقط ----------
            SectionCard(
                title = "المصدر",
                subtitle = "كل ما يحتاجه الوكيل: أمر cURL + الأرقام — الباقي يحلله ويبرمجه بنفسه",
                icon = Icons.Filled.Search
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = { v -> vm.update { it.copy(name = v) } },
                    label = { Text("اسم المهمة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                )
                MonoAreaField(
                    label = "أمر cURL",
                    value = state.curl,
                    onValueChange = { v -> vm.update { it.copy(curl = v) } },
                    placeholder = "curl --http2 -X POST \"https://example.com/api/send\" -H \"Content-Type: application/json\" -H \"Cookie: ...\" -d '{\"phone\":\"0500000000\"}'",
                    minLines = 5
                )
                MonoAreaField(
                    label = "الأرقام / الأهداف (سطر لكل واحد)",
                    value = state.targets,
                    onValueChange = { v -> vm.update { it.copy(targets = v) } },
                    placeholder = "+972597320229\n+972599999999",
                    minLines = 4
                )
                TechField(
                    label = "وصف النجاح (اختياري — يكتشفه الوكيل بنفسه من الاستجابة الحقيقية)",
                    value = state.successHint,
                    onValueChange = { v -> vm.update { it.copy(successHint = v) } },
                    placeholder = "مثال: status=ok أو كود 200 أو كلمة sent",
                    singleLine = false,
                    minLines = 2
                )
                if (!aiReady) {
                    Text(
                        "الوضع: المحرك المحلي — يعمل دائماً بلا مفتاح. أضف مفتاح Gemini من الإعدادات لتفعيل طبقة الذكاء الاستشارية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PrimaryButton(
                    text = if (state.running) "الوكيل يعمل… تحليل ← كود ← اختبار ← تحسين"
                        else "برمجة المهمة عبر الوكيل",
                    onClick = { vm.start() },
                    enabled = !state.running && state.curl.isNotBlank(),
                    loading = state.running,
                    icon = Icons.Filled.Star,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ---------- مسار التطوير المباشر ----------
            if (state.steps.isNotEmpty()) {
                SectionCard(
                    title = "مسار التطوير الحي",
                    subtitle = "قرارات الوكيل لحظة بلحظة — تحليل، كتابة، فحص، اختبار حي، استنتاج، تحسين",
                    icon = Icons.Filled.Build
                ) {
                    state.steps.forEachIndexed { i, step ->
                        val running = step.phase == "test" && step.title.contains("اختبار حي") && state.running
                        val stepState = when {
                            running -> LabStepState.RUNNING
                            step.phase == "analyze" && step.title.contains("فهم") && step.ok -> LabStepState.DONE
                            step.ok -> LabStepState.DONE
                            else -> LabStepState.FAILED
                        }
                        TimelineStep(
                            index = i + 1,
                            title = step.title,
                            detail = step.detail,
                            state = stepState,
                            icon = when (step.phase) {
                                "analyze" -> Icons.Filled.Search
                                "code" -> Icons.Filled.Create
                                "validate" -> Icons.Filled.Build
                                "test" -> Icons.Filled.PlayArrow
                                "infer" -> Icons.Filled.Star
                                "fix" -> Icons.Filled.Build
                                "ai" -> Icons.Filled.Star
                                "done" -> Icons.Filled.CheckCircle
                                else -> Icons.Filled.Create
                            },
                            monoDetail = false,
                            isLast = i == state.steps.lastIndex
                        )
                    }
                }
            }

            // ---------- الناتج ----------
            state.result?.let { result ->
                val program = result.program
                if (program != null) {
                    SectionCard(
                        title = "ناتج الوكيل",
                        subtitle = "الفهم والكود والمعايير — يمكنك تعديل الكود يدوياً قبل الحفظ",
                        icon = Icons.Filled.CheckCircle
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DevBadge("فهم الوكيل")
                            StatusChip(
                                if (result.ok) "الاختبار الحي: نجاح ✔"
                                else if (result.scriptValid) "كود سليم — الاختبار لم ينجح بعد"
                                else "الكود غير سليم",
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
                                program.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text("الكود الناتج (JavaScript):", style = MaterialTheme.typography.labelMedium)
                        CodeBlock(state.scriptDraft.ifBlank { program.script }, maxLines = 18)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TonalButton("✎ تعديل الكود يدوياً", onClick = { showScriptEditor = true })
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusChip(
                                "المعايير المحددة: ${criteriaSummary(program.criteria)}",
                                ChipTone.INFO
                            )
                        }
                        Text(
                            "سياسة الإعادة: ${program.retry.maxAttemptsPerTarget} محاولات/هدف · تأخير ${program.retry.initialDelayMs} م.ث · تصاعد ×${program.retry.backoffMultiplier}" +
                                if (program.retry.stopOnFirstSuccess) " · توقف عند أول نجاح" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        result.finalTest?.let { t ->
                            if (t.checks.isNotEmpty()) {
                                Text("فحوص الاختبار الحي:", style = MaterialTheme.typography.labelMedium)
                                t.checks.take(6).forEach { CheckLine(it.label, it.passed) }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(
                                checked = state.autoRun,
                                onCheckedChange = { checked -> vm.update { it.copy(autoRun = checked) } }
                            )
                            Text("تشغيل المهمة مباشرة بعد الحفظ", style = MaterialTheme.typography.bodyMedium)
                        }
                        PrimaryButton(
                            text = "حفظ المهمة",
                            onClick = { vm.save() },
                            enabled = state.scriptDraft.isNotBlank() && !state.running,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    SectionCard(title = "تعذر إعداد المهمة", icon = Icons.Filled.Build) {
                        Text(
                            result.transportError ?: "خطأ غير معروف",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "راجع صيغة أمر cURL (الرابط والترويسات) ثم أعد المحاولة.",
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
                        fontFamily = FontFamily.Monospace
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
    if (c.anyTexts.isNotBlank()) parts += "نصوص"
    if (c.allTexts.isNotBlank()) parts += "كل النصوص"
    if (c.regex.isNotBlank()) parts += "Regex"
    if (c.jsonRules.isNotEmpty()) parts += "${c.jsonRules.size} قاعدة JSON"
    return parts.joinToString(" · ").ifBlank { "الكود يقرر داخلياً" }
}
