package com.netagent.ai.ui.detail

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import com.netagent.ai.domain.model.JsonRule
import com.netagent.ai.ui.components.CheckLine
import com.netagent.ai.ui.components.CodeBlock
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.DevBadge
import com.netagent.ai.ui.components.NumberStepper
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.TechField
import com.netagent.ai.ui.components.decisionTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissionDetailScreen(
    missionId: Long,
    onBack: () -> Unit,
    onReprogram: (Long) -> Unit,
    onLogs: (Long) -> Unit
) {
    val vm: MissionDetailViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showScriptEditor by remember { mutableStateOf(false) }

    LaunchedEffect(missionId) { vm.load(missionId) }
    LaunchedEffect(state.savedTick) {
        if (state.savedTick > 0) snackbar.showSnackbar("تم حفظ التعديلات")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.name.isBlank()) "تفاصيل المهمة" else state.name, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(onClick = { onLogs(missionId) }) {
                        Icon(Icons.Filled.List, contentDescription = "السجلات")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (!state.loaded) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                Text("جارٍ التحميل…", style = MaterialTheme.typography.bodyMedium)
            }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---------- فهم الوكيل ----------
            SectionCard(title = "فهم الوكيل للمهمة") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DevBadge()
                    if (state.script.isBlank()) {
                        StatusChip("غير مبرمجة — تحتاج المختبر", ChipTone.ERROR)
                    }
                }
                Text(
                    state.understanding.ifBlank { "لا يوجد وصف — أعد البرمجة من المختبر ليشرح الوكيل المهمة." },
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // ---------- الكود ----------
            SectionCard(title = "كود المهمة (JavaScript)", subtitle = "كتبه الوكيل — يمكنك تعديله أو إعادة برمجته بالكامل") {
                CodeBlock(state.script.ifBlank { "// لا كود بعد — استخدم «إعادة برمجة عبر الوكيل»" }, maxLines = 14)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showScriptEditor = true }, enabled = state.script.isNotBlank()) {
                        Text("✎ تعديل الكود")
                    }
                    OutlinedButton(onClick = { onReprogram(missionId) }) {
                        Text("🤖 إعادة برمجة عبر الوكيل")
                    }
                }
                Button(onClick = { vm.quickTest() }, enabled = !state.testing && state.script.isNotBlank()) {
                    Text(if (state.testing) "جارٍ اختبار محاولة واحدة…" else "⚡ اختبار سريع (محاولة واحدة)")
                }
            }

            // ---------- الأهداف ----------
            SectionCard(title = "الأهداف / الأرقام", subtitle = "سطر لكل هدف — يمرَّر للكود كمتغير target") {
                OutlinedTextField(
                    value = state.targets,
                    onValueChange = { v -> vm.update { it.copy(targets = v) } },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    placeholder = { Text("0500000000\n0511111111") }
                )
                StatusChip(
                    "عدد الأهداف: ${state.targets.lines().map { it.trim() }.count { it.isNotEmpty() }}",
                    ChipTone.NEUTRAL
                )
            }

            // ---------- المعايير (فحص متقاطع من المحرك) ----------
            SectionCard(title = "معايير النجاح (فحص المحرك المتقاطع)", subtitle = "الكود يقرر أساساً؛ هذه المعايير تُطابق الاستجابة كفحص مضاد وتُعرض في السجلات") {
                TechField("رموز الحالة", state.statusCodes, { v -> vm.update { it.copy(statusCodes = v) } }, placeholder = "200-299")
                OutlinedTextField(
                    value = state.anyTexts, onValueChange = { v -> vm.update { it.copy(anyTexts = v) } },
                    modifier = Modifier.fillMaxWidth(), label = { Text("يحتوي أياً من النصوص (سطر لكل نص)") }, minLines = 2
                )
                OutlinedTextField(
                    value = state.allTexts, onValueChange = { v -> vm.update { it.copy(allTexts = v) } },
                    modifier = Modifier.fillMaxWidth(), label = { Text("يحتوي كل النصوص (سطر لكل نص)") }, minLines = 2
                )
                TechField("Regex", state.regex, { v -> vm.update { it.copy(regex = v) } }, placeholder = "\"status\"\\s*:\\s*\"ok\"")
                state.jsonRules.forEachIndexed { i, rule ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = rule.path,
                            onValueChange = { v -> vm.update { s -> s.copy(jsonRules = s.jsonRules.toMutableList().also { it[i] = rule.copy(path = v) }) } },
                            modifier = Modifier.weight(1.3f), placeholder = { Text("data.items.0.id") }, singleLine = true
                        )
                        var opMenu by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { opMenu = true }, modifier = Modifier.weight(0.9f)) { Text(rule.op) }
                        DropdownMenu(expanded = opMenu, onDismissRequest = { opMenu = false }) {
                            listOf("exists", "equals", "contains", "not_equals").forEach { op ->
                                DropdownMenuItem(text = { Text(op) }, onClick = {
                                    vm.update { s -> s.copy(jsonRules = s.jsonRules.toMutableList().also { it[i] = rule.copy(op = op) }) }
                                    opMenu = false
                                })
                            }
                        }
                        OutlinedTextField(
                            value = rule.value,
                            onValueChange = { v -> vm.update { s -> s.copy(jsonRules = s.jsonRules.toMutableList().also { it[i] = rule.copy(value = v) }) } },
                            modifier = Modifier.weight(1.1f), placeholder = { Text("القيمة") }, singleLine = true
                        )
                        TextButton(onClick = { vm.update { s -> s.copy(jsonRules = s.jsonRules.filterIndexed { j, _ -> j != i }) } }) {
                            Text("✕", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                TextButton(onClick = { vm.update { it.copy(jsonRules = it.jsonRules + JsonRule()) } }) { Text("+ قاعدة JSON") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !state.matchAll, onClick = { vm.update { it.copy(matchAll = false) } }, label = { Text("أي معيار (ANY)") })
                    FilterChip(selected = state.matchAll, onClick = { vm.update { it.copy(matchAll = true) } }, label = { Text("كل المعايير (ALL)") })
                }
            }

            // ---------- الميزانية والتحكم ----------
            SectionCard(title = "الميزانية والتحكم", subtitle = "عدد مرات الإرسال لكل هدف على حدة + السقف الإجمالي") {
                NumberStepper("أقصى محاولات لكل هدف", state.perTarget, { v -> vm.update { it.copy(perTarget = v) } }, range = 1..30)
                NumberStepper("السقف الإجمالي للمحاولات (للكل)", state.globalAttempts, { v -> vm.update { it.copy(globalAttempts = v) } }, range = 1..999)
                ToggleRow("التوقف عند أول نجاح", state.stopFirst) { v -> vm.update { it.copy(stopFirst = v) } }
                TechField("التأخير الابتدائي (مللي)", state.initialDelayMs.toString(), { v -> vm.update { it.copy(initialDelayMs = v.toIntOrNull() ?: 0) } })
                TechField("أقصى تأخير (مللي)", state.maxDelayMs.toString(), { v -> vm.update { it.copy(maxDelayMs = v.toIntOrNull() ?: 45000) } })
                TechField("معامل التصاعد", state.backoff.toString(), { v -> vm.update { it.copy(backoff = v.toDoubleOrNull() ?: 1.8) } })
                ToggleRow("احترام تأخير الوكيل", state.respectAgentDelay) { v -> vm.update { it.copy(respectAgentDelay = v) } }
                ToggleRow("تمكين الوكيل (ترقيع حي عند تكرار الفشل)", state.agentEnabled) { v -> vm.update { it.copy(agentEnabled = v) } }
                TechField("موديل الوكيل", state.agentModel, { v -> vm.update { it.copy(agentModel = v) } })
            }

            // ---------- الإجراءات ----------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { vm.runMission() },
                    enabled = state.script.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.height(4.dp))
                    Text("تشغيل", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { vm.stopMission() }, modifier = Modifier.weight(1f)) { Text("إيقاف") }
                OutlinedButton(onClick = { vm.save() }, modifier = Modifier.weight(1f)) { Text("حفظ") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ---- quick test result ----
    state.testOutcome?.let { t ->
        AlertDialog(
            onDismissRequest = { vm.dismissTest() },
            title = { Text("نتيجة الاختبار السريع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(
                            if (t.statusCode > 0) "HTTP ${t.statusCode}" else if (t.hasScriptError) "خطأ كود" else "خطأ نقل",
                            if (t.statusCode in 200..299) ChipTone.SUCCESS else ChipTone.WARN
                        )
                        StatusChip(
                            if (t.normalizedAction == "SUCCESS") "قرار الكود: نجاح" else if (t.normalizedAction == "FAIL") "فشل نهائي" else "إعادة",
                            decisionTone(t.normalizedAction)
                        )
                    }
                    if (t.reason.isNotBlank()) Text(t.reason, style = MaterialTheme.typography.bodySmall)
                    if (t.hasScriptError) {
                        Text("خطأ الكود:", fontWeight = FontWeight.Bold)
                        CodeBlock(t.scriptError, maxLines = 8)
                    }
                    if (t.checks.isNotEmpty()) {
                        Text("فحوص الكود:", fontWeight = FontWeight.Bold)
                        t.checks.take(8).forEach { CheckLine(it.label, it.passed) }
                    }
                    if (t.responseBody.isNotBlank()) {
                        Text("الاستجابة:", fontWeight = FontWeight.Bold)
                        CodeBlock(t.responseBody.take(2000), maxLines = 10)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissTest() }) { Text("حسناً") } }
        )
    }

    // ---- manual script editor ----
    if (showScriptEditor) {
        var draft by remember(state.script) { mutableStateOf(state.script) }
        AlertDialog(
            onDismissRequest = { showScriptEditor = false },
            title = { Text("تعديل كود المهمة") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.update { it.copy(script = draft) }
                    showScriptEditor = false
                }) { Text("تطبيق") }
            },
            dismissButton = { TextButton(onClick = { showScriptEditor = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
