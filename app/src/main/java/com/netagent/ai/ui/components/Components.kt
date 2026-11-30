package com.netagent.ai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.netagent.ai.R

/** Titled card used for every settings section. */
@Composable
fun SectionCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

enum class ChipTone { SUCCESS, ERROR, WARN, INFO, NEUTRAL }

@Composable
fun toneColor(tone: ChipTone): Color = when (tone) {
    ChipTone.SUCCESS -> Color(0xFF34D399)
    ChipTone.ERROR -> MaterialTheme.colorScheme.error
    ChipTone.WARN -> Color(0xFFFBBF24)
    ChipTone.INFO -> Color(0xFF38BDF8)
    ChipTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Compact status pill. */
@Composable
fun StatusChip(text: String, tone: ChipTone, modifier: Modifier = Modifier) {
    val bg = toneColor(tone).copy(alpha = 0.16f)
    val fg = toneColor(tone)
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

fun statusTone(status: String): ChipTone = when (status) {
    "SUCCESS" -> ChipTone.SUCCESS
    "RUNNING" -> ChipTone.INFO
    "PARTIAL" -> ChipTone.WARN
    "FAILED", "CANCELLED" -> ChipTone.ERROR
    else -> ChipTone.NEUTRAL
}

fun decisionTone(decision: String): ChipTone = when (decision) {
    "SUCCESS" -> ChipTone.SUCCESS
    "RETRY" -> ChipTone.INFO
    "LOCAL_FALLBACK" -> ChipTone.WARN
    "PATCH" -> ChipTone.WARN
    "FAIL" -> ChipTone.ERROR
    else -> ChipTone.NEUTRAL
}

/**
 * DevBadge — marks content authored by the agent itself (understanding,
 * generated code): 1dp primary border + primary text. See design.md §6.12.
 */
@Composable
fun DevBadge(text: String = "الوكيل", modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(Color.Transparent, RoundedCornerShape(50))
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * LabStepCard — one step of the agent-programming timeline in the Lab.
 * State: done (✔), running (spinner), failed (✘). See design.md §6.11.
 */
@Composable
fun LabStepCard(
    index: Int,
    title: String,
    detail: String,
    state: LabStepState,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(28.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            when (state) {
                LabStepState.DONE -> Box(
                    Modifier
                        .size(28.dp)
                        .background(toneColor(ChipTone.SUCCESS).copy(alpha = 0.18f), CircleShape),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) { Text("✔", color = toneColor(ChipTone.SUCCESS), fontWeight = FontWeight.Bold) }

                LabStepState.RUNNING -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)

                LabStepState.FAILED -> Box(
                    Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) { Text("✘", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }

                LabStepState.IDLE -> Box(
                    Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        "$index",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

enum class LabStepState { IDLE, RUNNING, DONE, FAILED }


/** Monospace code block; forced LTR so JSON/cURL read correctly inside the RTL UI. */
@Composable
fun CodeBlock(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            SelectionContainer {
                Text(
                    text,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = maxLines
                )
            }
        }
    }
}

/** Labeled text field with Arabic label, LTR content for technical values. */
@Composable
fun TechField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(placeholder, maxLines = 1) },
                singleLine = singleLine,
                minLines = minLines,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            )
        }
    }
}

/** Stepper row: label + minus/plus buttons, used for numeric options. */
@Composable
fun NumberStepper(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    range: IntRange = 1..999,
    suffix: String = ""
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = { if (value > range.first) onValueChange(value - 1) }) {
                Text("−", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                "$value$suffix",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.size(width = 72.dp, height = 32.dp)
            )
            IconButton(onClick = { if (value < range.last) onValueChange(value + 1) }) {
                Text("+", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Empty state placeholder. */
@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Text("🛰", style = MaterialTheme.typography.headlineMedium)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** One check-line with pass/fail coloring (criteria results). */
@Composable
fun CheckLine(label: String, passed: Boolean) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(if (passed) "✔" else "✘", color = toneColor(if (passed) ChipTone.SUCCESS else ChipTone.ERROR), fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

@Composable
fun KeyValueRow(
    key: String,
    value: String,
    onKeyChange: (String) -> Unit,
    onValueChange: (String) -> Unit,
    onRemove: () -> Unit,
    keyLabel: String,
    valueLabel: String
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = key,
                onValueChange = onKeyChange,
                modifier = Modifier.weight(1.1f),
                placeholder = { Text(keyLabel, maxLines = 1) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1.6f),
                placeholder = { Text(valueLabel, maxLines = 1) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
        }
        IconButton(onClick = onRemove) {
            Text("✕", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
    }
}
