package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.local.ScaleProfileEntity
import com.example.data.model.DecimalMode
import com.example.data.model.ScalePreset
import com.example.data.model.WeightUnit
import com.example.export.QrCodeGenerator
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ScalesScreen(
    profiles: List<ScaleProfileEntity>,
    activeProfile: ScaleProfileEntity,
    businessName: String,
    upiId: String,
    upiPayeeName: String,
    storageText: String,
    photoCount: Int,
    onSelectProfile: (Long) -> Unit,
    onUpdateDecimalMode: (ScaleProfileEntity, DecimalMode) -> Unit,
    onUpdatePreset: (ScaleProfileEntity, ScalePreset) -> Unit,
    onUpdateUnit: (ScaleProfileEntity, WeightUnit) -> Unit,
    onCreateProfile: (name: String, preset: ScalePreset, decimalMode: DecimalMode, unit: WeightUnit) -> Unit,
    onDeleteProfile: (ScaleProfileEntity) -> Unit,
    onClearLearnedRules: (ScaleProfileEntity) -> Unit,
    onSaveBusinessName: (String) -> Unit,
    onSaveUpiDetails: (upiId: String, payeeName: String) -> Unit,
    onCleanupPhotos: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCleanupConfirm by remember { mutableStateOf(false) }
    var profilePendingDelete by remember { mutableStateOf<ScaleProfileEntity?>(null) }
    var headerDraft by remember(businessName) { mutableStateOf(businessName) }
    var upiDraft by remember(upiId) { mutableStateOf(upiId) }
    var payeeDraft by remember(upiPayeeName) { mutableStateOf(upiPayeeName) }
    var upiError by remember { mutableStateOf<String?>(null) }
    var rulesSaved by remember { mutableStateOf(false) }
    var headerSaved by remember { mutableStateOf(false) }
    var upiSaved by remember { mutableStateOf(false) }

    LaunchedEffect(rulesSaved) {
        if (rulesSaved) {
            delay(2500)
            rulesSaved = false
        }
    }
    LaunchedEffect(headerSaved) {
        if (headerSaved) {
            delay(2500)
            headerSaved = false
        }
    }
    LaunchedEffect(upiSaved) {
        if (upiSaved) {
            delay(2500)
            upiSaved = false
        }
    }

    val activeDecimal = DecimalMode.fromName(activeProfile.decimalMode)
    val activePreset = ScalePreset.fromName(activeProfile.presetType)
    val activeUnit = WeightUnit.fromName(activeProfile.defaultUnit)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("scales_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.scales_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Customize for any scale display & decimal rule",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_scale_profile_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        // Active Scale Decimal Rule Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.decimal_rule_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (rulesSaved) {
                            SavedChip()
                        }
                    }
                    Text(
                        text = "Active: ${activeProfile.name} · ${activeDecimal.example}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecimalMode.entries.forEach { mode ->
                            FilterChip(
                                selected = activeDecimal == mode,
                                onClick = {
                                    onUpdateDecimalMode(activeProfile, mode)
                                    rulesSaved = true
                                },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.testTag("decimal_rule_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = "Display Type",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScalePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = activePreset == preset,
                                onClick = {
                                    onUpdatePreset(activeProfile, preset)
                                    rulesSaved = true
                                },
                                label = { Text(preset.title) }
                            )
                        }
                    }

                    Text(
                        text = "Default Unit",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeightUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = activeUnit == unit,
                                onClick = {
                                    onUpdateUnit(activeProfile, unit)
                                    rulesSaved = true
                                },
                                label = { Text(unit.label) }
                            )
                        }
                    }

                    // Learned OCR corrections section
                    val rules = activeProfile.parsedReplacements()
                    if (activeProfile.learnedSamples > 0 || rules.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoFixHigh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Learned ${activeProfile.learnedSamples} edit(s)",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    val desc = if (rules.isNotEmpty()) {
                                        rules.entries.joinToString(", ") { "${it.key}→${it.value}" }
                                    } else {
                                        "Decimal & unit preferences updated"
                                    }
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onClearLearnedRules(activeProfile) }) {
                                    Text("Reset")
                                }
                            }
                        }
                    }
                }
            }
        }

        // All Saved Scale Profiles
        item {
            Text(
                text = "Saved Scale Profiles (${profiles.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(profiles, key = { it.id }) { profile ->
            val isSelected = profile.id == activeProfile.id
            val mode = DecimalMode.fromName(profile.decimalMode)
            val preset = ScalePreset.fromName(profile.presetType)
            Surface(
                onClick = { onSelectProfile(profile.id) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scale_profile_${profile.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isSelected) "Active scale" else "Select scale",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "${preset.title} · ${mode.shortLabel} · ${profile.defaultUnit.lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!profile.isDefault) {
                        IconButton(onClick = { profilePendingDelete = profile }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete scale profile",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Report Header Name
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.business_name_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (headerSaved) {
                            SavedChip()
                        }
                    }
                    OutlinedTextField(
                        value = headerDraft,
                        onValueChange = {
                            headerDraft = it
                            headerSaved = false
                        },
                        placeholder = { Text("Used on PDF & Excel reports") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSaveBusinessName(headerDraft)
                            headerSaved = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            imageVector = if (headerSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (headerSaved) "Saved" else "Save Header")
                    }
                }
            }
        }

        // Saved UPI Payment ID Card (for PDF Payment QR)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "UPI Payment QR (PDF Bills)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (upiSaved) {
                            SavedChip()
                        }
                    }
                    Text(
                        text = "Save your UPI ID once to automatically print a scannable payment QR inside PDF slips.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = upiDraft,
                        onValueChange = {
                            upiDraft = it
                            upiError = null
                            upiSaved = false
                        },
                        label = { Text("UPI ID") },
                        placeholder = { Text("e.g. yourshop@upi") },
                        isError = upiError != null,
                        supportingText = upiError?.let { err -> { Text(err) } },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_id_input")
                    )
                    OutlinedTextField(
                        value = payeeDraft,
                        onValueChange = {
                            payeeDraft = it
                            upiSaved = false
                        },
                        label = { Text("Payee Name (optional)") },
                        placeholder = { Text("Shown inside GPay / PhonePe / Paytm") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_payee_input")
                    )
                    Button(
                        onClick = {
                            val trimmed = upiDraft.trim()
                            if (trimmed.isNotEmpty() && !QrCodeGenerator.isValidUpiId(trimmed)) {
                                upiError = "Enter a valid UPI ID like name@okaxis or shop@upi"
                            } else {
                                onSaveUpiDetails(trimmed, payeeDraft.trim())
                                upiSaved = true
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("save_upi_button")
                    ) {
                        Icon(
                            imageVector = if (upiSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (upiSaved) "Saved" else "Save UPI")
                    }
                }
            }
        }

        // Local Storage & Offline Safety Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.storage_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "$photoCount local photo(s) · $storageText used. All weight logs and photos stay saved safely on this phone even after restart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { showCleanupConfirm = true },
                        enabled = photoCount > 0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.cleanup_photos))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showCreateDialog) {
        CreateProfileDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, preset, mode, unit ->
                onCreateProfile(name, preset, mode, unit)
                showCreateDialog = false
            }
        )
    }

    profilePendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { profilePendingDelete = null },
            title = { Text("Delete scale profile?") },
            text = { Text("Remove \"${profile.name}\" and its saved rules? Your recorded weights stay safe.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProfile(profile)
                        profilePendingDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { profilePendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCleanupConfirm) {
        AlertDialog(
            onDismissRequest = { showCleanupConfirm = false },
            title = { Text("Remove local photos?") },
            text = { Text("This frees up storage space by deleting saved scale photos. All weight numbers, dates, notes, and calculator history remain safely stored.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCleanupPhotos()
                        showCleanupConfirm = false
                    }
                ) {
                    Text("Remove Photos")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanupConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CreateProfileDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, preset: ScalePreset, mode: DecimalMode, unit: WeightUnit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf(ScalePreset.AUTO) }
    var decimalMode by remember { mutableStateOf(DecimalMode.FIXED_3) }
    var unit by remember { mutableStateOf(WeightUnit.KG) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New Scale Profile", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Scale name") },
                    placeholder = { Text("e.g. Shop Counter Scale") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Decimal rule", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DecimalMode.entries.forEach { m ->
                        FilterChip(
                            selected = decimalMode == m,
                            onClick = { decimalMode = m },
                            label = { Text(m.shortLabel) }
                        )
                    }
                }
                Text("Display type", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScalePreset.entries.forEach { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = { preset = p },
                            label = { Text(p.title) }
                        )
                    }
                }
                Text("Default unit", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeightUnit.entries.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u.symbol) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onCreate(name, preset, decimalMode, unit) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Create")
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedChip() {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Saved",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
