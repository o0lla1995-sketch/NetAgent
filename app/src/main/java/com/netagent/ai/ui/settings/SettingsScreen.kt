package com.netagent.ai.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.netagent.ai.ui.components.MonoAreaField
import com.netagent.ai.ui.components.NumberStepper
import com.netagent.ai.ui.components.SectionCard
import com.netagent.ai.ui.components.StatusChip
import com.netagent.ai.ui.components.TechField
import com.netagent.ai.ui.components.TonalButton
import com.netagent.ai.ui.components.ToggleRow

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

    LaunchedEffect(testResult) { testResult?.let { snackbar.showSnackbar(it.take(200)) } }
    LaunchedEffect(proxyTestResult) { proxyTestResult?.let { snackbar.showSnackbar(it.take(200)) } }
    LaunchedEffect(purged) {
        purged?.let {
            snackbar.showSnackbar("تم حذف $it سجل")
            vm.dismissPurge()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "الإعدادات",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 18.dp)
            )

            // ---------- النموذج الذكي (اختياري) ----------
            SectionCard(
                title = "طبقة الذكاء — Gemini (اختيارية)",
                subtitle = "المحرك المحلي يبرمج ويختبر بدون مفتاح؛ المفتاح يضيف استشارة ذكية للإصلاح والترقيع الحي",
                icon = Icons.Filled.Send
            ) {
                if (s.geminiApiKey.isBlank()) {
                    Text(
                        "الوضع الحالي: محرك محلي فقط — يعمل دائماً. أضف مفتاح Gemini API (مجاني من Google AI Studio) لتفعيل طبقة الذكاء الاستشارية فوق المحرك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    StatusChip("طبقة الذكاء مفعّلة — تُستشار عند فشل التحسينات المحلية", ChipTone.SUCCESS)
                }
                TechField(
                    label = "مفتاح Gemini API (يبدأ عادة بـ AIza…)",
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    placeholder = "AIza…"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("حفظ المفتاح", onClick = { vm.setApiKey(apiKeyDraft) })
                    TonalButton(if (showKey) "إخفاء" else "إظهار", onClick = { showKey = !showKey })
                }
                TechField(
                    label = "الموديل",
                    value = modelDraft,
                    onValueChange = { modelDraft = it },
                    placeholder = "gemini-flash-lite-latest"
                )
                Text(
                    "أمثلة: gemini-flash-lite-latest · gemini-2.0-flash · gemini-flash-latest",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("حفظ الموديل", onClick = { vm.setModel(modelDraft) })
                    TonalButton(
                        if (testing) "جارٍ الاختبار…" else "اختبار المفتاح",
                        onClick = { vm.testConnection() },
                        enabled = !testing && apiKeyDraft.isNotBlank()
                    )
                }
            }

            // ---------- البروكسي ----------
            SectionCard(
                title = "البروكسيات",
                subtitle = "ثوابت يستهلكها الوكيل تلقائياً — تدوير لكل طلب وعزل الفاشل. الصيغ: host:port · user:pass@host:port · http(s)://… · socks5://… · host:port:user:pass",
                icon = Icons.Filled.Refresh
            ) {
                ToggleRow("تمكين البروكسيات", s.proxiesEnabled) { vm.setProxiesEnabled(it) }
                MonoAreaField(
                    label = "قائمة البروكسيات (سطر لكل واحد)",
                    value = proxiesDraft,
                    onValueChange = { proxiesDraft = it },
                    placeholder = "1.2.3.4:8080\nuser:pass@5.6.7.8:3128\nsocks5://9.9.9.9:1080",
                    minLines = 5
                )
                StatusChip(vm.proxyPreview(proxiesDraft), ChipTone.INFO)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("حفظ القائمة", onClick = { vm.setProxiesText(proxiesDraft) })
                    TonalButton(
                        if (proxyTesting) "جارٍ الاختبار…" else "اختبار أول بروكسي",
                        onClick = { vm.testProxy() },
                        enabled = !proxyTesting && s.proxiesEnabled
                    )
                }
                Text("استراتيجية التدوير:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(
                        selected = s.proxyStrategy == RotationStrategy.ROUND_ROBIN,
                        onClick = { vm.setProxyStrategy(RotationStrategy.ROUND_ROBIN) },
                        label = { Text("تتابعي") }
                    )
                    androidx.compose.material3.FilterChip(
                        selected = s.proxyStrategy == RotationStrategy.RANDOM,
                        onClick = { vm.setProxyStrategy(RotationStrategy.RANDOM) },
                        label = { Text("عشوائي") }
                    )
                    androidx.compose.material3.FilterChip(
                        selected = s.proxyStrategy == RotationStrategy.STICKY,
                        onClick = { vm.setProxyStrategy(RotationStrategy.STICKY) },
                        label = { Text("ثابت لكل هدف") }
                    )
                }
                ToggleRow("عزل البروكسي الفاشل تلقائياً", s.proxyQuarantine) { vm.setProxyQuarantine(it) }
                Text(
                    "ملاحظة: مصادقة SOCKS غير مدعومة — للبروكسيات بمصادقة استخدم صيغة HTTP.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ---------- User-Agent ----------
            SectionCard(
                title = "قائمة User-Agent",
                subtitle = "ثابت يستهلكه الوكيل: تُدار تلقائياً لكل طلب بلا ترويسة UA، ويستطيع الكود اختيارها صراحة",
                icon = Icons.Filled.Phone
            ) {
                MonoAreaField(
                    label = "قائمة User-Agent (سطر لكل واحد)",
                    value = uaDraft,
                    onValueChange = { uaDraft = it },
                    placeholder = "Mozilla/5.0 (Linux; Android 14; Pixel 8) …",
                    minLines = 5
                )
                StatusChip(
                    "عدد القوائم: ${uaDraft.lines().map { it.trim() }.count { it.isNotEmpty() }}",
                    ChipTone.NEUTRAL
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("حفظ القائمة", onClick = { vm.setUaText(uaDraft) })
                    TonalButton(
                        "تعبئة قائمة افتراضية",
                        onClick = {
                            uaDraft = com.netagent.ai.data.pools.UserAgentPool.BROWSER_DEFAULTS.joinToString("\n")
                            vm.fillDefaultUa()
                        }
                    )
                }
                ToggleRow("استعمال تلقائي عند غياب UA", s.autoUserAgent) { vm.setAutoUserAgent(it) }
                ToggleRow("إجبار UA من القائمة دائماً", s.forceUserAgent) { vm.setForceUserAgent(it) }
            }

            // ---------- سلوك الوكيل ----------
            SectionCard(
                title = "سلوك الوكيل-المبرمج",
                subtitle = "حدود حلقة التطوير والترقيع الحي",
                icon = Icons.Filled.Build
            ) {
                NumberStepper("أقصى تكرارات تطوير (تحليل ← إصلاح)", s.devMaxIterations, { v -> vm.setDevMaxIterations(v) }, range = 2..8)
                ToggleRow("ترقيع الكود حياً عند تكرار الفشل", s.adaptivePatching) { v -> vm.setAdaptivePatching(v) }
                NumberStepper("المهلة الافتراضية للطلبات (ثانية)", s.defaultTimeoutSec, { v -> vm.setTimeoutSec(v) }, range = 5..180, suffix = " ث")
            }

            // ---------- المظهر ----------
            SectionCard(
                title = "المظهر",
                subtitle = "الوضع الداكن (Midnight Aurora) أو الفاتح (Daylight Aurora) أو حسب النظام",
                ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(selected = s.themeMode == "dark", onClick = { vm.setThemeMode("dark") }, label = { Text("داكن") })
                    androidx.compose.material3.FilterChip(selected = s.themeMode == "light", onClick = { vm.setThemeMode("light") }, label = { Text("فاتح") })
                    androidx.compose.material3.FilterChip(selected = s.themeMode == "system", onClick = { vm.setThemeMode("system") }, label = { Text("النظام") })
                }
            }

            // ---------- السجلات والخلفية ----------
            SectionCard(
                title = "السجلات والخلفية",
                subtitle = "احتفاظ بالسجلات واستثناء تحسين البطارية للتشغيل الطويل",
                icon = Icons.Filled.List
            ) {
                NumberStepper("الاحتفاظ بالسجلات (أيام)", s.keepLogsDays, { v -> vm.setKeepLogsDays(v) }, range = 1..365)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("حذف السجلات الأقدم", onClick = { vm.purgeOldLogs() })
                    TonalButton("استثناء تحسين البطارية", onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + context.packageName)
                                )
                            )
                        }
                    })
                }
            }

            // ---------- عن التطبيق ----------
            SectionCard(
                title = "عن التطبيق",
                icon = Icons.Filled.Info
            ) {
                Text("NetAgent — وكيل الشبكة الذكي", fontWeight = FontWeight.Bold)
                Text(
                    "الإصدار 3.0.0 · Android 8.0+ · الهوية البصرية: design.md (Aurora Ops)",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "الوكيل يبرمج المهمة محلياً ويختبرها حياً بلا أي مفتاح؛ طبقة Gemini اختيارية وتُستشار عند توفر مفتاح صالح. لا تُوزع نسختك بمفتاحك الخاص.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
