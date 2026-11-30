package com.netagent.ai.ui.editor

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netagent.ai.domain.model.JsonRule
import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.ui.components.CheckLine
import com.netagent.ai.ui.components.CodeBlock
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.KeyValueRow
import com.netagent.ai.ui.components.NumberStepper
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.TechField
import com.netagent.ai.ui.components.decisionTone
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    missionId: Long,
    onDone: () -> Unit,
    onOpenLogs: (Long) -> Unit
) {
    val vm: EditorViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(missionId) { vm.load(missionId) }

    LaunchedEffect(state.savedId) {
        val id = state.savedId
        if (id != null && id > 0) {
            snackbar.showSnackbar("تم حفظ المهمة")
            vm.dismissSaved()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (missionId > 0) "تعديل المهمة" else "مهمة جديدة", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    TextButton(onClick = { vm.save(missionId) }, enabled = state.name.isNotBlank() && state.url.isNotBlank()) {
                        Text("حفظ", fontWeight = FontWeight.Bold)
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
            // ---------- Identity ----------
            OutlinedTextField(
                value = state.name,
                onValueChange = { v -> vm.update { it.copy(name = v) } },
                label = { Text("اسم المهمة") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            // ---------- Smart cURL import ----------
            SectionCard(
                title = "استيراد cURL",
                subtitle = "حوّل أمر curl إلى طلب برمجي قابل للتعديل — الوكيل سيطعّمه لاحقاً ببيانات ديناميكية"
            ) {
                OutlinedTextField(
                    value = state.curlText,
                    onValueChange = { v -> vm.update { it.copy(curlText = v) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("الصق أمر curl هنا…") },
                    minLines = 3
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.importCurl() }) { Text("تحويل") }
                    OutlinedButton(onClick = { vm.quickTest() }, enabled = !state.testing && state.url.isNotBlank()) {
                        Text(if (state.testing) "جارٍ الاختبار…" else "اختبار سريع")
                    }
                }
                if (state.convertFailed) {
                    StatusChip("تعذر تحليل الأمر — تحقق من الصياغة", ChipTone.ERROR)
                } else if (state.converted) {
                    StatusChip(
                        if (state.parseWarnings.isEmpty()) "تم التحويل بنجاح" else "تم التحويل (${state.parseWarnings.size} ملاحظات)",
                        ChipTone.SUCCESS
                    )
                    state.parseWarnings.take(3).forEach { Text("• $it", style = MaterialTheme.typography.labelSmall) }
                }
            }

            // ---------- Request ----------
            SectionCard(title = "الطلب", subtitle = "استخدم {{target}} في أي موضع (الرابط، المتن، الترويسات) ليُستبدل بكل هدف") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    var menuOpen by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { menuOpen = true }) { Text(state.method) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        listOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD").forEach { m ->
                            DropdownMenuItem(text = { Text(m) }, onClick = {
                                vm.update { it.copy(method = m) }; menuOpen = false
                            })
                        }
                    }
                    Text("الأمر (Method)", style = MaterialTheme.typography.labelMedium)
                }
                TechField("الرابط (URL)", state.url, { v -> vm.update { it.copy(url = v) } }, placeholder = "https://api.example.com/send/{{target}}")
                TechField("المتن (Body) — JSON أو نص", state.body, { v -> vm.update { it.copy(body = v) } }, singleLine = false, minLines = 3)

                Text("الترويسات (Headers)", style = MaterialTheme.typography.labelMedium)
                state.headers.forEachIndexed { i, h ->
                    KeyValueRow(
                        key = h.key,
                        value = h.value,
                        onKeyChange = { k -> vm.update { s -> s.copy(headers = s.headers.toMutableList().also { it[i] = KeyValuePair(k, h.value) }) } },
                        onValueChange = { v -> vm.update { s -> s.copy(headers = s.headers.toMutableList().also { it[i] = KeyValuePair(h.key, v) }) } },
                        onRemove = { vm.update { s -> s.copy(headers = s.headers.filterIndexed { j, _ -> j != i }) } },
                        keyLabel = "Header",
                        valueLabel = "Value"
                    )
                }
                TextButton(onClick = { vm.update { it.copy(headers = it.headers + KeyValuePair("", "")) } }) {
                    Text("+ إضافة ترويسة")
                }

                NumberStepper("مهلة الطلب (ثانية)", state.timeoutSec, { v -> vm.update { it.copy(timeoutSec = v) } }, range = 5..180)
                ToggleRow("اتباع التحويلات (Redirects)", state.followRedirects) { v -> vm.update { it.copy(followRedirects = v) } }
                ToggleRow("تجاهل شهادات TLS (غير آمن)", state.insecureTls) { v -> vm.update { it.copy(insecureTls = v) } }
            }

            // ---------- Targets ----------
            SectionCard(title = "الأهداف / الأرقام", subtitle = "سطر لكل هدف — رقم هاتف، بريد، معرّف… يُستبدل مكان {{target}}") {
                OutlinedTextField(
                    value = state.targets,
                    onValueChange = { v -> vm.update { it.copy(targets = v) } },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("0500000000\n0510000001\n…") },
                    minLines = 4
                )
                StatusChip("عدد الأهداف: ${state.targetList.size}", ChipTone.NEUTRAL)
            }

            // ---------- Success criteria ----------
            SectionCard(title = "معايير النجاح", subtitle = "التحقق الذاتي المحلي — الحكم النهائي في نجاح المهمة، والوكيل يعمل على تحقيقها") {
                TechField("رموز الحالة المقبولة", state.statusCodes, { v -> vm.update { it.copy(statusCodes = v) } }, placeholder = "200-299 أو 200,201,418")
                OutlinedTextField(
                    value = state.anyTexts,
                    onValueChange = { v -> vm.update { it.copy(anyTexts = v) } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("يحتوي أياً من النصوص (سطر لكل نص)") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = state.allTexts,
                    onValueChange = { v -> vm.update { it.copy(allTexts = v) } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("يحتوي كل النصوص (سطر لكل نص)") },
                    minLines = 2
                )
                TechField("تعبير نمطي (Regex)", state.regex, { v -> vm.update { it.copy(regex = v) } }, placeholder = "\"status\"\\s*:\\s*\"ok\"")

                Text("قواعد JSON", style = MaterialTheme.typography.labelMedium)
                state.jsonRules.forEachIndexed { i, rule ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = rule.path,
                            onValueChange = { v -> vm.update { s -> s.copy(jsonRules = s.jsonRules.toMutableList().also { it[i] = rule.copy(path = v) }) } },
                            modifier = Modifier.weight(1.3f),
                            placeholder = { Text("data.items.0.id") },
                            singleLine = true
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
                            modifier = Modifier.weight(1.1f),
                            placeholder = { Text("القيمة") },
                            singleLine = true
                        )
                        TextButton(onClick = { vm.update { s -> s.copy(jsonRules = s.jsonRules.filterIndexed { j, _ -> j != i }) } }) {
                            Text("✕", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                TextButton(onClick = { vm.update { it.copy(jsonRules = it.jsonRules + JsonRule()) } }) {
                    Text("+ إضافة قاعدة JSON")
                }

                Text("منطق الجمع بين المعايير النصية", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !state.matchAll, onClick = { vm.update { it.copy(matchAll = false) } }, label = { Text("يكفي أي معيار (ANY)") })
                    FilterChip(selected = state.matchAll, onClick = { vm.update { it.copy(matchAll = true) } }, label = { Text("يجب كل المعايير (ALL)") })
                }
            }

            // ---------- Retry policy ----------
            SectionCard(title = "سياسة الإعادة والحدود", subtitle = "تحكم دقيق: عدد المحاولات لكل هدف على حدة + سقف إجمالي لكل التشغيلة") {
                NumberStepper("أقصى محاولات لكل هدف", state.perTarget, { v -> vm.update { it.copy(perTarget = v) } }, range = 1..30)
                NumberStepper("السقف الإجمالي للمحاولات (للكل)", state.globalAttempts, { v -> vm.update { it.copy(globalAttempts = v) } }, range = 1..999)
                ToggleRow("التوقف عند أول نجاح", state.stopFirst) { v -> vm.update { it.copy(stopFirst = v) } }
                ToggleRow("تطبيق صيغة النجاح على بقية الأهداف (تعلّم)", state.learnSpec) { v -> vm.update { it.copy(learnSpec = v) } }
                TechField("التأخير الابتدائي (مللي ثانية)", state.initialDelayMs.toString(), { v -> vm.update { it.copy(initialDelayMs = v.toIntOrNull() ?: 0) } }, placeholder = "2000")
                TechField("أقصى تأخير (مللي ثانية)", state.maxDelayMs.toString(), { v -> vm.update { it.copy(maxDelayMs = v.toIntOrNull() ?: 45000) } }, placeholder = "45000")
                TechField("معامل التصاعد Backoff", state.backoff.toString(), { v -> vm.update { it.copy(backoff = v.toDoubleOrNull() ?: 1.8) } }, placeholder = "1.8")
                ToggleRow("احترام التأخير الذي يحدده الوكيل", state.respectAgentDelay) { v -> vm.update { it.copy(respectAgentDelay = v) } }
            }

            // ---------- Agent ----------
            SectionCard(title = "الوكيل الذكي (Gemini)", subtitle = "عند فشل أي محاولة يُرسل السياق الكامل للنموذج فيقرر: إعادة بتعديلات، فشل نهائي، أو نجاح — مع بديل محلي تلقائي إن تعذر الاتصال") {
                ToggleRow("تمكين الوكيل الذكي", state.agentEnabled) { v -> vm.update { it.copy(agentEnabled = v) } }
                TechField("الموديل", state.agentModel, { v -> vm.update { it.copy(agentModel = v) } }, placeholder = "gemini-flash-lite-latest")
                Text(
                    "المفتاح يُدار مركزياً من شاشة الإعدادات (مدمج افتراضياً وقابل للتبديل).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ---------- Actions ----------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { vm.save(missionId) }, modifier = Modifier.weight(1f)) {
                    Text("حفظ المهمة", fontWeight = FontWeight.Bold)
                }
                if (missionId > 0) {
                    FilledTonalButton(onClick = { onOpenLogs(missionId) }, modifier = Modifier.weight(1f)) {
                        Text("السجلات")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Validation error snackbar
    LaunchedEffect(state.validationError) {
        state.validationError?.let {
            snackbar.showSnackbar(it)
            vm.dismissError()
        }
    }

    // Quick-test result dialog
    state.testResult?.let { tr ->
        AlertDialog(
            onDismissRequest = { vm.dismissTest() },
            title = { Text("نتيجة الاختبار السريع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(
                            if (tr.http.networkError != null) "خطأ شبكة: ${tr.http.networkError}" else "HTTP ${tr.http.statusCode}",
                            if (tr.http.networkError != null) ChipTone.ERROR else if (tr.http.statusCode in 200..299) ChipTone.SUCCESS else ChipTone.WARN
                        )
                        StatusChip("${tr.http.latencyMs} م.ث", ChipTone.NEUTRAL)
                        StatusChip(
                            if (tr.criteria.passed) "المعايير: نجاح ✔" else "المعايير: فشل ✘",
                            decisionTone(if (tr.criteria.passed) "SUCCESS" else "FAIL")
                        )
                    }
                    Text("مطابقة المعايير:", fontWeight = FontWeight.Bold)
                    tr.criteria.checks.forEach { CheckLine(it.label, it.passed) }
                    Text("متن الاستجابة:", fontWeight = FontWeight.Bold)
                    CodeBlock(tr.http.body.take(2000), maxLines = 12)
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissTest() }) { Text("حسناً") } }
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
