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
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.data.model.DecimalMode
import com.example.data.model.WeightFormat
import com.example.data.model.WeightUnit
import com.example.ocr.HybridResolution
import com.example.ocr.HybridStatus
import com.example.ocr.WeightParser
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

data class PendingHybridReview(
    val tempId: String,
    val photoPath: String,
    val photoHash: String,
    val isDuplicateWarning: Boolean,
    val profileId: Long,
    val dateKey: String,
    val timestamp: Long,
    val resolution: HybridResolution
)

@Composable
fun HybridReviewDialog(
    review: PendingHybridReview,
    queueRemaining: Int,
    activeProfile: ScaleProfileEntity,
    onDiscard: () -> Unit,
    onSave: (
        valueText: String,
        unit: WeightUnit,
        tareText: String,
        note: String,
        decimalMode: DecimalMode,
        rememberForProfile: Boolean,
        sourceTag: String
    ) -> Unit
) {
    val ocr = review.resolution.ocrResult
    val ai = review.resolution.aiResult

    // Pick initial prefill ONLY from a real reading; leave empty if both failed (never 0.000!)
    val initialCandidate = when (review.resolution.status) {
        HybridStatus.MISMATCH -> ocr
        HybridStatus.OCR_ONLY -> ocr
        HybridStatus.AI_ONLY -> ai
        else -> null
    }
    var decimalMode by remember(review.tempId) {
        mutableStateOf(DecimalMode.fromName(activeProfile.decimalMode))
    }
    var unit by remember(review.tempId) {
        mutableStateOf(initialCandidate?.unit ?: WeightUnit.fromName(activeProfile.defaultUnit))
    }
    var valueText by remember(review.tempId) {
        mutableStateOf(
            initialCandidate?.let {
                WeightFormat.formatWeight(it.value, it.decimalPlacesUsed)
            } ?: ""
        )
    }
    var sourceTag by remember(review.tempId) {
        mutableStateOf(
            when (review.resolution.status) {
                HybridStatus.AI_ONLY -> "AI"
                HybridStatus.OCR_ONLY -> "OCR"
                else -> "MANUAL"
            }
        )
    }
    var tareText by remember(review.tempId) { mutableStateOf("") }
    var note by remember(review.tempId) { mutableStateOf("") }
    var rememberRule by remember(review.tempId) { mutableStateOf(true) }
    var validationError by remember(review.tempId) { mutableStateOf<String?>(null) }

    val hasPhoto = review.photoPath.isNotBlank() && File(review.photoPath).exists()
    val bannerTitle = when (review.resolution.status) {
        HybridStatus.MISMATCH -> "OCR & AI Mismatch"
        HybridStatus.OCR_ONLY -> "Confirm OCR Reading"
        HybridStatus.AI_ONLY -> "Confirm AI Reading"
        else -> "Enter Weight Manually"
    }

    Dialog(
        onDismissRequest = onDiscard,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("hybrid_review_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header with warning/queue badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = bannerTitle,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    if (queueRemaining > 1) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "$queueRemaining left",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Helpful explanation banner
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = review.resolution.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                // Scale photo proof
                if (hasPhoto) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7.5f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = File(review.photoPath),
                            contentDescription = "Captured scale display photo to verify",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // One-tap candidate selection pills (OCR vs AI)
                if (ocr != null || ai != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (ocr != null) {
                            val ocrLabel = "${WeightFormat.formatWeight(ocr.value, ocr.decimalPlacesUsed)} ${ocr.unit.symbol}"
                            OutlinedButton(
                                onClick = {
                                    valueText = WeightFormat.formatWeight(ocr.value, ocr.decimalPlacesUsed)
                                    unit = ocr.unit
                                    sourceTag = "OCR"
                                    validationError = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (sourceTag == "OCR") 2.dp else 1.dp,
                                    color = if (sourceTag == "OCR") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("use_ocr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CenterFocusStrong,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "OCR: $ocrLabel",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        if (ai != null) {
                            val aiLabel = "${WeightFormat.formatWeight(ai.value, ai.decimalPlacesUsed)} ${ai.unit.symbol}"
                            OutlinedButton(
                                onClick = {
                                    valueText = WeightFormat.formatWeight(ai.value, ai.decimalPlacesUsed)
                                    unit = ai.unit
                                    sourceTag = "AI"
                                    validationError = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (sourceTag == "AI") 2.dp else 1.dp,
                                    color = if (sourceTag == "AI") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("use_ai_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "AI: $aiLabel",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Editable weight field
                OutlinedTextField(
                    value = valueText,
                    onValueChange = {
                        valueText = it
                        sourceTag = "MANUAL"
                        validationError = null
                    },
                    label = { Text("Weight (${unit.symbol})") },
                    placeholder = { Text("Enter exact weight e.g. 12.345") },
                    isError = validationError != null,
                    supportingText = validationError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hybrid_weight_input")
                )

                // Decimal shift chips so user can instantly move dot position (3 / 2 / 1 / 0 / Auto)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DecimalMode.entries.forEach { mode ->
                        FilterChip(
                            selected = decimalMode == mode,
                            onClick = {
                                decimalMode = mode
                                val rawDigits = valueText.filter { it.isDigit() }
                                val fixed = mode.digitsAfterDecimal
                                if (rawDigits.isNotEmpty() && fixed != null) {
                                    val shifted = WeightParser.shiftDecimalLeft(rawDigits, fixed)
                                    valueText = WeightFormat.formatWeight(shifted, fixed)
                                }
                            },
                            label = { Text(mode.shortLabel) }
                        )
                    }
                }

                // Unit chips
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = tareText,
                        onValueChange = { tareText = it },
                        label = { Text("Tare (kg)") },
                        placeholder = { Text("0.000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.42f)
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        placeholder = { Text("Box / Party") },
                        singleLine = true,
                        modifier = Modifier.weight(0.58f)
                    )
                }

                // Remember rule for this scale
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Remember for ${activeProfile.name}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Improves future decimal & digit accuracy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = rememberRule,
                        onCheckedChange = { rememberRule = it }
                    )
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDiscard,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.42f)
                            .height(50.dp)
                            .testTag("hybrid_discard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Discard")
                    }
                    Button(
                        onClick = {
                            val trimmed = valueText.trim().replace(",", ".")
                            val parsed = trimmed.toDoubleOrNull()
                            if (trimmed.isEmpty() || parsed == null || parsed < 0.0) {
                                validationError = "Please enter a valid weight number"
                            } else {
                                onSave(
                                    trimmed,
                                    unit,
                                    tareText.trim(),
                                    note.trim(),
                                    decimalMode,
                                    rememberRule,
                                    sourceTag
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.58f)
                            .height(50.dp)
                            .testTag("hybrid_save_button")
                    ) {
                        Text(
                            text = if (queueRemaining > 1) "Save & Next" else "Save Weight",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}
