package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.ScaleProfileEntity
import com.example.data.local.WeightEntryEntity
import com.example.data.model.DecimalMode
import com.example.data.model.WeightFormat
import com.example.data.model.WeightUnit
import com.example.ocr.WeightParser
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@Composable
fun EditEntryDialog(
    entry: WeightEntryEntity,
    activeProfile: ScaleProfileEntity,
    onDismiss: () -> Unit,
    onSave: (
        valueText: String,
        unit: WeightUnit,
        tareKgText: String,
        note: String,
        decimalMode: DecimalMode,
        rememberForProfile: Boolean
    ) -> Unit
) {
    var selectedMode by remember(entry.id) {
        mutableStateOf(
            when (entry.decimalPlacesUsed) {
                3 -> DecimalMode.FIXED_3
                2 -> DecimalMode.FIXED_2
                1 -> DecimalMode.FIXED_1
                0 -> DecimalMode.FIXED_0
                else -> DecimalMode.fromName(activeProfile.decimalMode)
            }
        )
    }
    var valueText by remember(entry.id) {
        mutableStateOf(WeightFormat.formatWeight(entry.originalValue, entry.decimalPlacesUsed))
    }
    var selectedUnit by remember(entry.id) { mutableStateOf(WeightUnit.fromName(entry.originalUnit)) }
    var tareText by remember(entry.id) {
        mutableStateOf(if (entry.tareKg > 0.0) WeightFormat.formatCompact(entry.tareKg, 3) else "")
    }
    var noteText by remember(entry.id) { mutableStateOf(entry.note) }
    var rememberRule by remember(entry.id) { mutableStateOf(true) }

    val hasPhoto = !entry.photoPath.isNullOrBlank() && File(entry.photoPath).exists()
    val digitsOnly = remember(valueText) { valueText.filter { it.isDigit() } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Edit Weight Reading",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (entry.rawOcrText.isNotBlank()) {
                            Text(
                                text = "OCR read: \"${entry.rawOcrText}\"",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close dialog")
                    }
                }

                if (hasPhoto) {
                    AsyncImage(
                        model = File(entry.photoPath!!),
                        contentDescription = "Captured scale display",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop
                    )
                }

                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text("Weight value") },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_weight_input"),
                    suffix = { Text(selectedUnit.symbol) }
                )

                // Quick decimal re-shift buttons so user can fix "12345 -> 12.345" in one tap
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Quick decimal shift",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecimalMode.entries.filter { it != DecimalMode.AUTO_DOT }.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = {
                                    selectedMode = mode
                                    val places = mode.digitsAfterDecimal ?: 3
                                    if (digitsOnly.isNotEmpty()) {
                                        val shifted = WeightParser.shiftDecimalLeft(digitsOnly, places)
                                        valueText = WeightFormat.formatWeight(shifted, places)
                                    }
                                },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.testTag("edit_decimal_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                // Unit switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeightUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = selectedUnit == unit,
                            onClick = { selectedUnit = unit },
                            label = { Text(unit.symbol) }
                        )
                    }
                }

                OutlinedTextField(
                    value = tareText,
                    onValueChange = { tareText = it },
                    label = { Text("Tare / empty container weight (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    placeholder = { Text("Optional, e.g. 0.500") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note / party / item (optional)") },
                    singleLine = true,
                    placeholder = { Text("e.g. Crate #1, Steel, Wheat") },
                    modifier = Modifier.fillMaxWidth()
                )

                // Smart learning toggle for this scale
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remember for this scale",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Updates ${activeProfile.name} decimal & OCR rules",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Switch(
                            checked = rememberRule,
                            onCheckedChange = { rememberRule = it },
                            modifier = Modifier.testTag("remember_rule_switch")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onSave(valueText, selectedUnit, tareText, noteText, selectedMode, rememberRule)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_edited_entry_button")
                    ) {
                        Text("Save Changes")
                    }
                }
            }
        }
    }
}

@Composable
fun ManualAddDialog(
    defaultDecimalMode: DecimalMode,
    defaultUnit: WeightUnit,
    onDismiss: () -> Unit,
    onAdd: (valueText: String, unit: WeightUnit, tareKgText: String, note: String, mode: DecimalMode) -> Unit
) {
    var valueText by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(defaultUnit) }
    var tareText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Add Weight Manually", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close dialog")
                    }
                }

                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text("Weight value") },
                    placeholder = { Text("e.g. 12.345") },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_weight_input"),
                    suffix = { Text(unit.symbol) }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeightUnit.entries.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u.symbol) }
                        )
                    }
                }

                OutlinedTextField(
                    value = tareText,
                    onValueChange = { tareText = it },
                    label = { Text("Tare / empty container (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    placeholder = { Text("Optional") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note / label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (valueText.isNotBlank()) {
                                onAdd(valueText, unit, tareText, noteText, defaultDecimalMode)
                            }
                        },
                        enabled = valueText.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_manual_add_button")
                    ) {
                        Text("Add Weight")
                    }
                }
            }
        }
    }
}

@Composable
fun PhotoPreviewDialog(
    entry: WeightEntryEntity,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = WeightFormat.formatKgWithUnit(entry.netWeightKg),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = WeightFormat.displayDateTime(entry.timestamp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close photo preview")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (!entry.photoPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(entry.photoPath),
                        contentDescription = "Full saved scale display photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Fit
                    )
                }
                if (entry.rawOcrText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Raw OCR: ${entry.rawOcrText}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
