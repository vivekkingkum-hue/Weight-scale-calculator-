package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.CalcTapeEntity
import com.example.data.local.WeightEntryEntity
import com.example.data.model.WeightFormat
import com.example.ui.CalculatorUiState
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CalculatorScreen(
    calcState: CalculatorUiState,
    selectedDateKey: String,
    entries: List<WeightEntryEntity>,
    tape: List<CalcTapeEntity>,
    onAppend: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onShiftTotal: () -> Unit,
    onShiftAllEntries: () -> Unit,
    onInsertEntry: (WeightEntryEntity) -> Unit,
    onReuseTapeItem: (CalcTapeEntity) -> Unit,
    onDeleteTapeItem: (Long) -> Unit,
    onClearTape: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val dailyNet = entries.sumOf { it.netWeightKg }
    var tapeItemToDelete by remember { mutableStateOf<CalcTapeEntity?>(null) }
    var showClearTapeConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("calculator_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Calculator",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "All recorded weights shift directly here",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${entries.size} · ${WeightFormat.formatCompact(dailyNet, 3)} kg",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Data Shift Action Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onShiftTotal,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("calc_shift_total_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoveToInbox,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.calc_shift_total), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShiftAllEntries,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("calc_shift_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.calc_shift_all), maxLines = 1)
                    }
                }

                // Scrollable individual entry chips — tap any weight to insert into formula
                if (entries.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        entries.forEach { entry ->
                            AssistChip(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onInsertEntry(entry)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "${WeightFormat.formatCompact(entry.netWeightKg, 3)} kg",
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Calculator Readout Screen
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_display_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (calcState.sourceLabel.isNotBlank()) {
                                calcState.sourceLabel
                            } else {
                                WeightFormat.displayDate(selectedDateKey)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Auto-saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), reverseScrolling = true),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = calcState.expression.ifBlank { "0" },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 22.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.End
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val mainDisplay = when {
                        calcState.error != null -> calcState.error
                        calcState.livePreview.isNotBlank() && !calcState.justEvaluated -> "= ${calcState.livePreview}"
                        else -> calcState.result
                    }
                    Text(
                        text = mainDisplay,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (calcState.error != null) 18.sp else 34.sp
                        ),
                        color = when {
                            calcState.error != null -> MaterialTheme.colorScheme.error
                            calcState.justEvaluated -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.secondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Normal Full Keypad (+ - × ÷ % ( ) C ⌫ =)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CalcRow {
                    CalcKey("C", KeyRole.UTILITY, Modifier.weight(1f).testTag("calc_key_clear")) { onClear() }
                    CalcKey("(", KeyRole.UTILITY, Modifier.weight(1f)) { onAppend("(") }
                    CalcKey(")", KeyRole.UTILITY, Modifier.weight(1f)) { onAppend(")") }
                    CalcKey("÷", KeyRole.OPERATOR, Modifier.weight(1f).testTag("calc_key_div")) { onAppend("÷") }
                }
                CalcRow {
                    CalcKey("7", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("7") }
                    CalcKey("8", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("8") }
                    CalcKey("9", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("9") }
                    CalcKey("×", KeyRole.OPERATOR, Modifier.weight(1f).testTag("calc_key_mul")) { onAppend("×") }
                }
                CalcRow {
                    CalcKey("4", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("4") }
                    CalcKey("5", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("5") }
                    CalcKey("6", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("6") }
                    CalcKey("−", KeyRole.OPERATOR, Modifier.weight(1f).testTag("calc_key_sub")) { onAppend("−") }
                }
                CalcRow {
                    CalcKey("1", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("1") }
                    CalcKey("2", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("2") }
                    CalcKey("3", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("3") }
                    CalcKey("+", KeyRole.OPERATOR, Modifier.weight(1f).testTag("calc_key_add")) { onAppend("+") }
                }
                CalcRow {
                    CalcKey("%", KeyRole.UTILITY, Modifier.weight(1f).testTag("calc_key_pct")) { onAppend("%") }
                    CalcKey("0", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend("0") }
                    CalcKey(".", KeyRole.NUMBER, Modifier.weight(1f)) { onAppend(".") }
                    BackspaceKey(Modifier.weight(1f)) { onBackspace() }
                }
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onEvaluate()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("calc_key_equals")
                ) {
                    Text(
                        text = "=",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        // Persistent Calculation Tape History
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.calc_history_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (tape.isNotEmpty()) {
                    TextButton(onClick = { showClearTapeConfirm = true }) {
                        Text("Clear")
                    }
                }
            }
        }

        if (tape.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.calc_empty_history),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(tape, key = { it.id }) { item ->
                Surface(
                    onClick = { onReuseTapeItem(item) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.expression,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "= ${item.result}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${item.sourceLabel} · ${WeightFormat.displayDateTime(item.timestamp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { tapeItemToDelete = item }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete calculation item",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    tapeItemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { tapeItemToDelete = null },
            title = { Text("Delete calculation?") },
            text = { Text("Remove \"${target.expression} = ${target.result}\" from history?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTapeItem(target.id)
                        tapeItemToDelete = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { tapeItemToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showClearTapeConfirm) {
        AlertDialog(
            onDismissRequest = { showClearTapeConfirm = false },
            title = { Text("Clear all calculation history?") },
            text = { Text("This deletes saved calculation tape items. Your weight logs are not affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearTape()
                        showClearTapeConfirm = false
                    }
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearTapeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

private enum class KeyRole { NUMBER, OPERATOR, UTILITY }

@Composable
private fun CalcRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun CalcKey(
    label: String,
    role: KeyRole,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val (bg, fg, border) = when (role) {
        KeyRole.NUMBER -> Triple(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.onSurface,
            MaterialTheme.colorScheme.outlineVariant
        )
        KeyRole.OPERATOR -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        )
        KeyRole.UTILITY -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outlineVariant
        )
    }

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier.height(54.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (role == KeyRole.NUMBER) FontWeight.SemiBold else FontWeight.Bold,
                    fontSize = 20.sp
                ),
                color = fg
            )
        }
    }
}

@Composable
private fun BackspaceKey(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(54.dp)
            .testTag("calc_key_backspace")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = "Backspace",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
