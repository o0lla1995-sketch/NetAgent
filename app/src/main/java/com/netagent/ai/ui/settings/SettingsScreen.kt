package com.netagent.ai.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.CompositionLocalProvider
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
    val purged by vm.purgedCount.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(testResult) {
        testResult?.let { snackbar.showSnackbar(it); }
    }
    LaunchedEffect(purged) {
        purged?.let {
            snackbar.showSnackbar("تم حذف $it سجل")
            vm.dismissPurge()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("الإعدادات", fontWeight = FontWeight.Bold) })
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val s = settings ?: return@Scaffold
        var apiKeyDraft by remember(s.geminiApiKey) { mutableStateOf(s.geminiApiKey) }
        var modelDraft by remember(s.defaultModel) { mutableStateOf(s.defaultModel) }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(
                title = "النموذج اللغوي (Gemini)",
                subtitle = "المفتاح مدمج افتراضياً داخل التطبيق ويمكنك استبداله هنا بأي مفتاح أو نموذج آخر"
            ) {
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
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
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
                    OutlinedButton(onClick = {
                        apiKeyDraft = SettingsViewModel.BUILT_IN_KEY
                        vm.resetApiKey()
                    }) { Text("استرجاع المدمج") }
                }

                Column {
                    Text("الموديل الافتراضي للمهام الجديدة", style = MaterialTheme.typography.labelMedium)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = modelDraft,
                            onValueChange = { modelDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                        )
                    }
                    Text(
                        "أمثلة: gemini-flash-lite-latest · gemini-2.0-flash · gemini-flash-8b-latest",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = { vm.setModel(modelDraft) }) { Text("حفظ الموديل") }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testConnection() }, enabled = !testing) {
                        Text(if (testing) "جارٍ الاختبار…" else "اختبار الاتصال بالنموذج")
                    }
                }
                if (testResult != null) {
                    StatusChip(testResult!!.take(120), ChipTone.INFO)
                }
            }

            SectionCard(title = "التشغيل") {
                NumberStepper(
                    "المهلة الافتراضية للطلبات الجديدة (ثانية)",
                    s.defaultTimeoutSec,
                    { v -> vm.setTimeoutSec(v) },
                    range = 5..180
                )
            }

            SectionCard(title = "السجلات") {
                NumberStepper("الاحتفاظ بالسجلات (أيام)", s.keepLogsDays, { v -> vm.setKeepLogsDays(v) }, range = 1..365)
                OutlinedButton(onClick = { vm.purgeOldLogs() }) { Text("حذف السجلات الأقدم من المدة") }
            }

            SectionCard(title = "عن التطبيق") {
                Text("NetAgent — وكيل الشبكة الذكي", fontWeight = FontWeight.Bold)
                Text("الإصدار 1.0.0 · Android 8.0+", style = MaterialTheme.typography.bodySmall)
                Text(
                    "تنبيه أمني: المفتاح الافتراضي مدمج داخل حزمة التطبيق لتجربة فورية. يُنصح باستبداله بمفتاحك الخاص من الأعلى،" +
                        "ولا تُعيد توزيع نسخة تحتوي مفتاحاً خاصاً بك.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
        }
    }
}
