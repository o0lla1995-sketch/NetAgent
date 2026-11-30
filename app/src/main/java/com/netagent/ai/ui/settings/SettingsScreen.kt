package com.netagent.ai.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.CompositionLocalProvider
import com.netagent.ai.data.pools.RotationStrategy
import com.netagent.ai.ui.components.ChipTone
import com.netagent.ai.ui.components.NumberStepper
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val vm: SettingsViewModel = viewModel()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val proxyTesting by vm.proxyTesting.collectAsStateWithLifecycle()
    val proxyTestResult by vm.proxyTestResult.collectAsStateWithLifecycle()
    val purged by vm.purgedCount.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(testResult) { testResult?.let { snackbar.showSnackbar(it.take(160)) } }
    LaunchedEffect(proxyTestResult) { proxyTestResult?.let { snackbar.showSnackbar(it.take(160)) } }
    LaunchedEffect(purged) {
        purged?.let {
            snackbar.showSnackbar("تم حذف $it سجل")
            vm.dismissPurge()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("الإعدادات", fontWeight = FontWeight.Bold) }) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val s = settings ?: return@Scaffold
        var apiKeyDraft by remember(s.geminiApiKey) { mutableStateOf(s.geminiApiKey) }
        var modelDraft by remember(s.defaultModel) { mutableStateOf(s.defaultModel) }
        var proxiesDraft by remember(s.proxiesText) { mutableStateOf(s.proxiesText) }
        var uaDraft by remember(s.uaText) { mutableStateOf(s.uaText) }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---------- المظهر ----------
            SectionCard(title = "المظهر", subtitle = "الوضع الداكن (Midnight Signal) أو الفاتح (Daylight Ops) أو حسب النظام") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = s.themeMode == "dark", onClick = { vm.setThemeMode("dark") }, label = { Text("داكن") })
                    FilterChip(selected = s.themeMode == "light", onClick = { vm.setThemeMode("light") }, label = { Text("فاتح") })
                    FilterChip(selected = s.themeMode == "system", onClick = { vm.setThemeMode("system") }, label = { Text("النظام") })
                }
            }

            // ---------- النموذج والمفتاح ----------
            SectionCard(title = "النموذج اللغوي (Gemini)", subtitle = "المفتاح مدمج افتراضياً داخل التطبيق ويمكنك استبداله هنا بأي مفتاح أو نموذج") {
                Column {
                    Text("مفتاح Gemini API", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                visualTransformation = if (showKey) androidx.compose.ui.text.input.VisualTransformation.None
                                else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            )
                        }
                        TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "إخفاء" else "إظهار") }
                    }
                    Text(
                        if (apiKeyDraft == SettingsViewModel.BUILT_IN_KEY) "المفتاح الحالي: المدمج افتراضياً" else "مفتاح مخصص",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.setApiKey(apiKeyDraft) }) { Text("حفظ المفتاح") }
                    OutlinedButton(onClick = { apiKeyDraft = SettingsViewModel.BUILT_IN_KEY; vm.resetApiKey() }) { Text("استرجاع المدمج") }
                }

                Column {
                    Text("الموديل الافتراضي", style = MaterialTheme.typography.labelMedium)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = modelDraft,
                            onValueChange = { modelDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                        )
                    }
                    Text(
                        "أمثلة: gemini-flash-lite-latest · gemini-2.0-flash · gemini-flash-8b-latest",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = { vm.setModel(modelDraft) }) { Text("حفظ الموديل") }
                Button(onClick = { vm.testConnection() }, enabled = !testing) {
                    Text(if (testing) "جارٍ الاختبار…" else "اختبار الاتصال بالنموذج")
                }
            }

            // ---------- البروكسي ----------
            SectionCard(
                title = "البروكسيات 🌐",
                subtitle = "ثوابت يستهلكها الوكيل تلقائياً. الصيغ: host:port · user:pass@host:port · http(s)://… · socks5://… · host:port:user:pass (سطر لكل بروكسي)"
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تمكين البروكسيات", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.proxiesEnabled, onCheckedChange = { vm.setProxiesEnabled(it) })
                }
                OutlinedTextField(
                    value = proxiesDraft,
                    onValueChange = { proxiesDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("قائمة البروكسيات (سطر لكل واحد)") },
                    minLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                StatusChip(vm.proxyPreview(proxiesDraft), ChipTone.INFO)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.setProxiesText(proxiesDraft) }) { Text("حفظ القائمة") }
                    OutlinedButton(onClick = { vm.testProxy() }, enabled = !proxyTesting && s.proxiesEnabled) {
                        Text(if (proxyTesting) "جارٍ الاختبار…" else "اختبار أول بروكسي")
                    }
                }

                Text("استراتيجية التدوير:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = s.proxyStrategy == RotationStrategy.ROUND_ROBIN,
                        onClick = { vm.setProxyStrategy(RotationStrategy.ROUND_ROBIN) },
                        label = { Text("تتابعي") }
                    )
                    FilterChip(
                        selected = s.proxyStrategy == RotationStrategy.RANDOM,
                        onClick = { vm.setProxyStrategy(RotationStrategy.RANDOM) },
                        label = { Text("عشوائي") }
                    )
                    FilterChip(
                        selected = s.proxyStrategy == RotationStrategy.STICKY,
                        onClick = { vm.setProxyStrategy(RotationStrategy.STICKY) },
                        label = { Text("ثابت لكل هدف") }
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("عزل البروكسي الفاشل تلقائياً", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.proxyQuarantine, onCheckedChange = { vm.setProxyQuarantine(it) })
                }
                Text(
                    "ملاحظة: مصادقة SOCKS غير مدعومة — للبروكسيات بمصادقة استخدم صيغة HTTP.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ---------- User-Agent ----------
            SectionCard(
                title = "قائمة User-Agent 🪙",
                subtitle = "ثابت يستهلكه الوكيل: تُدار تلقائياً لكل طلب بلا ترويسة UA، ويستطيع الكود اختيارها صراحة"
            ) {
                OutlinedTextField(
                    value = uaDraft,
                    onValueChange = { uaDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("قائمة User-Agent (سطر لكل واحد)") },
                    minLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                StatusChip("عدد القوائم: ${uaDraft.lines().map { it.trim() }.count { it.isNotEmpty() }}", ChipTone.NEUTRAL)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.setUaText(uaDraft) }) { Text("حفظ القائمة") }
                    OutlinedButton(onClick = { uaDraft = com.netagent.ai.data.pools.UserAgentPool.BROWSER_DEFAULTS.joinToString("\n"); vm.fillDefaultUa() }) {
                        Text("تعبئة قائمة افتراضية")
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("استعمال تلقائي عند غياب UA", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.autoUserAgent, onCheckedChange = { vm.setAutoUserAgent(it) })
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("إجبار UA من القائمة دائماً", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.forceUserAgent, onCheckedChange = { vm.setForceUserAgent(it) })
                }
            }

            // ---------- سلوك الوكيل-المبرمج ----------
            SectionCard(title = "سلوك الوكيل-المبرمج", subtitle = "حدود حلقة التطوير والترقيع الحي") {
                NumberStepper("أقصى تكرارات تطوير (تحليل→إصلاح)", s.devMaxIterations, { v -> vm.setDevMaxIterations(v) }, range = 2..8)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ترقيع الكود حياً عند تكرار الفشل", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.adaptivePatching, onCheckedChange = { vm.setAdaptivePatching(it) })
                }
                NumberStepper("المهلة الافتراضية للطلبات (ثانية)", s.defaultTimeoutSec, { v -> vm.setTimeoutSec(v) }, range = 5..180)
            }

            // ---------- السجلات ----------
            SectionCard(title = "السجلات والخلفية") {
                NumberStepper("الاحتفاظ بالسجلات (أيام)", s.keepLogsDays, { v -> vm.setKeepLogsDays(v) }, range = 1..365)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.purgeOldLogs() }) { Text("حذف السجلات الأقدم") }
                    OutlinedButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + context.packageName)
                                )
                            )
                        }
                    }) { Text("استثناء تحسين البطارية 🔋") }
                }
                Text(
                    "الاستثناء يساعد التشغيلات الطويلة على الاستمرار في الخلفية دون قتل النظام.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ---------- عن التطبيق ----------
            SectionCard(title = "عن التطبيق") {
                Text("NetAgent — وكيل الشبكة الذكي", fontWeight = FontWeight.Bold)
                Text("الإصدار 2.0.0 · Android 8.0+ · الهوية البصرية: design.md", style = MaterialTheme.typography.bodySmall)
                Text(
                    "تنبيه أمني: المفتاح الافتراضي مدمج داخل حزمة التطبيق لتجربة فورية؛ استبدله بمفتاحك الخاص من الأعلى ولا تُعد توزيع نسختة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
        }
    }
}
