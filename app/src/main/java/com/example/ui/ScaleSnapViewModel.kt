package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.calculator.CalculatorEngine
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CalcTapeEntity
import com.example.data.local.ScaleProfileEntity
import com.example.data.local.UserPreferences
import com.example.data.local.WeightEntryEntity
import com.example.data.model.DateRangeFilter
import com.example.data.model.DecimalMode
import com.example.data.model.OcrConfidence
import com.example.data.model.ScalePreset
import com.example.data.model.WeightFormat
import com.example.data.model.WeightUnit
import com.example.data.repository.ScaleRepository
import com.example.data.storage.PhotoStorage
import com.example.export.ExcelExportEngine
import com.example.export.PdfExportEngine
import com.example.export.ShareHelper
import com.example.ocr.AiReadResult
import com.example.ocr.AiScaleReader
import com.example.ocr.HybridStatus
import com.example.ocr.HybridWeightResolver
import com.example.ocr.ScaleOcrProcessor
import com.example.ui.components.PendingHybridReview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

enum class AppTab {
    SCAN,
    CALCULATOR,
    REPORTS,
    SCALES
}

data class CalculatorUiState(
    val expression: String = "",
    val result: String = "0",
    val livePreview: String = "",
    val sourceLabel: String = "",
    val error: String? = null,
    val justEvaluated: Boolean = false
)

sealed interface UiEvent {
    data class Snackbar(
        val message: String,
        val actionLabel: String? = null,
        val undoEntryId: Long? = null
    ) : UiEvent

    data class ShareReport(
        val file: File,
        val mimeType: String,
        val title: String
    ) : UiEvent
}

class ScaleSnapViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val preferences = AppPreferences(application)
    private val photoStorage = PhotoStorage(application)
    private val repository = ScaleRepository(database, preferences, photoStorage)
    private val ocrProcessor = ScaleOcrProcessor()
    private val aiScaleReader = AiScaleReader()

    private val _activeTab = MutableStateFlow(AppTab.SCAN)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _selectedDateKey = MutableStateFlow(WeightFormat.todayKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _reportFilter = MutableStateFlow(DateRangeFilter.TODAY)
    val reportFilter: StateFlow<DateRangeFilter> = _reportFilter.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _batchProgress = MutableStateFlow<String?>(null)
    val batchProgress: StateFlow<String?> = _batchProgress.asStateFlow()

    private val _lastSavedEntry = MutableStateFlow<WeightEntryEntity?>(null)
    val lastSavedEntry: StateFlow<WeightEntryEntity?> = _lastSavedEntry.asStateFlow()

    private val _editingEntry = MutableStateFlow<WeightEntryEntity?>(null)
    val editingEntry: StateFlow<WeightEntryEntity?> = _editingEntry.asStateFlow()

    private val _showManualAddDialog = MutableStateFlow(false)
    val showManualAddDialog: StateFlow<Boolean> = _showManualAddDialog.asStateFlow()

    private val _photoPreviewEntry = MutableStateFlow<WeightEntryEntity?>(null)
    val photoPreviewEntry: StateFlow<WeightEntryEntity?> = _photoPreviewEntry.asStateFlow()

    private val _pendingReviewQueue = MutableStateFlow<List<PendingHybridReview>>(emptyList())
    val pendingReviewQueue: StateFlow<List<PendingHybridReview>> = _pendingReviewQueue.asStateFlow()

    private val _showPdfExportDialog = MutableStateFlow(false)
    val showPdfExportDialog: StateFlow<Boolean> = _showPdfExportDialog.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _lastExportedReport = MutableStateFlow<UiEvent.ShareReport?>(null)
    val lastExportedReport: StateFlow<UiEvent.ShareReport?> = _lastExportedReport.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _storedPhotoCount = MutableStateFlow(0)
    val storedPhotoCount: StateFlow<Int> = _storedPhotoCount.asStateFlow()

    private val _calcState = MutableStateFlow(CalculatorUiState())
    val calcState: StateFlow<CalculatorUiState> = _calcState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val _shareEvents = MutableSharedFlow<UiEvent.ShareReport>(extraBufferCapacity = 4)
    val shareEvents: SharedFlow<UiEvent.ShareReport> = _shareEvents.asSharedFlow()

    private val _openEvents = MutableSharedFlow<UiEvent.ShareReport>(extraBufferCapacity = 4)
    val openEvents: SharedFlow<UiEvent.ShareReport> = _openEvents.asSharedFlow()

    val userPrefs: StateFlow<UserPreferences> = repository.userPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val profiles: StateFlow<List<ScaleProfileEntity>> = repository.allProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeProfile: StateFlow<ScaleProfileEntity> = combine(profiles, userPrefs) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeProfileId }
            ?: list.firstOrNull()
            ?: ScaleProfileEntity(
                id = 1L,
                name = "Universal Scale (3 Dec)",
                presetType = ScalePreset.AUTO.name,
                decimalMode = DecimalMode.FIXED_3.name,
                defaultUnit = WeightUnit.KG.name
            )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ScaleProfileEntity(
            id = 1L,
            name = "Universal Scale (3 Dec)",
            presetType = ScalePreset.AUTO.name,
            decimalMode = DecimalMode.FIXED_3.name,
            defaultUnit = WeightUnit.KG.name
        )
    )

    val allEntries: StateFlow<List<WeightEntryEntity>> = repository.allEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val distinctDates: StateFlow<List<String>> = repository.distinctDates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedDateEntries: StateFlow<List<WeightEntryEntity>> = combine(
        allEntries,
        _selectedDateKey
    ) { entries, dateKey ->
        entries.filter { it.dateKey == dateKey }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reportEntries: StateFlow<List<WeightEntryEntity>> = combine(
        allEntries,
        _reportFilter,
        _selectedDateKey,
        userPrefs
    ) { entries, filter, dateKey, prefs ->
        when (filter) {
            DateRangeFilter.NOW -> {
                val startTs = prefs.sessionStartTimestamp
                entries.filter { it.dateKey == WeightFormat.todayKey() && it.timestamp >= startTs }
            }
            DateRangeFilter.TODAY -> entries.filter { it.dateKey == dateKey }
            DateRangeFilter.LAST_7 -> {
                val from = WeightFormat.dateKeyDaysAgo(6)
                entries.filter { it.dateKey >= from }
            }
            DateRangeFilter.LAST_30 -> {
                val from = WeightFormat.dateKeyDaysAgo(29)
                entries.filter { it.dateKey >= from }
            }
            DateRangeFilter.ALL -> entries
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayEntryCount: StateFlow<Int> = allEntries.combine(MutableStateFlow(Unit)) { entries, _ ->
        val today = WeightFormat.todayKey()
        entries.count { it.dateKey == today }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val calcTape: StateFlow<List<CalcTapeEntity>> = repository.calcTape
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureDefaultProfiles()
            // Restore persisted calculator state across app close / phone reboot
            val prefs = repository.userPreferences.first()
            if (prefs.lastCalcExpression.isNotEmpty() || prefs.lastCalcResult != "0") {
                _calcState.value = CalculatorUiState(
                    expression = prefs.lastCalcExpression,
                    result = prefs.lastCalcResult,
                    sourceLabel = prefs.lastCalcSource,
                    livePreview = computeLivePreview(prefs.lastCalcExpression)
                )
            }
            refreshStorageStats()
        }
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
        if (tab == AppTab.SCALES) {
            refreshStorageStats()
        }
    }

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun selectReportFilter(filter: DateRangeFilter) {
        _reportFilter.value = filter
    }

    fun openEditDialog(entry: WeightEntryEntity) {
        _editingEntry.value = entry
    }

    fun closeEditDialog() {
        _editingEntry.value = null
    }

    fun openManualAddDialog() {
        _showManualAddDialog.value = true
    }

    fun closeManualAddDialog() {
        _showManualAddDialog.value = false
    }

    fun openPhotoPreview(entry: WeightEntryEntity) {
        _photoPreviewEntry.value = entry
    }

    fun closePhotoPreview() {
        _photoPreviewEntry.value = null
    }

    fun dismissLastSaved() {
        _lastSavedEntry.value = null
    }

    fun openPdfExportDialog() {
        if (reportEntries.value.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("No weight entries in this period to export"))
            }
            return
        }
        _showPdfExportDialog.value = true
    }

    fun closePdfExportDialog() {
        _showPdfExportDialog.value = false
    }

    fun clearNowBatch() {
        viewModelScope.launch {
            repository.clearNowBatch(System.currentTimeMillis())
            _events.emit(UiEvent.Snackbar("Cleared Now batch. All entries kept safe in Today."))
        }
    }

    fun saveNowBatchDetails(customerName: String, rateText: String) {
        viewModelScope.launch {
            repository.setNowBatchDetails(customerName, rateText)
            _events.emit(UiEvent.Snackbar("Saved Now details"))
        }
    }

    fun emitNotice(message: String) {
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar(message))
        }
    }

    fun shareLastExport() {
        val last = _lastExportedReport.value ?: return
        _shareEvents.tryEmit(last)
    }

    fun openLastExport() {
        val last = _lastExportedReport.value ?: return
        _openEvents.tryEmit(last)
    }

    /**
     * Hybrid 1-Click Scan & Save: runs offline ML Kit OCR + Gemini Vision AI in parallel.
     * - If both match -> auto-save immediately with VERIFIED_HYBRID badge.
     * - If mismatch, one failed, or both failed -> NEVER save 0.000; open review panel immediately!
     */
    fun scanAndSaveBitmap(bitmap: Bitmap) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            _batchProgress.value = "Checking OCR + AI…"
            try {
                when (val outcome = runHybridCheck(bitmap)) {
                    is HybridCheckOutcome.AutoSaved -> {
                        val saved = outcome.entry
                        _lastSavedEntry.value = saved
                        refreshStorageStats()
                        val msg = if (saved.isDuplicateWarning) {
                            "Verified (OCR+AI) ${WeightFormat.formatKgWithUnit(saved.netWeightKg)} · duplicate photo"
                        } else {
                            "Verified (OCR+AI): ${WeightFormat.formatKgWithUnit(saved.netWeightKg)}"
                        }
                        _events.emit(UiEvent.Snackbar(msg, actionLabel = "Undo", undoEntryId = saved.id))
                    }
                    is HybridCheckOutcome.NeedsReview -> {
                        _pendingReviewQueue.update { it + outcome.review }
                        refreshStorageStats()
                    }
                }
            } catch (e: Exception) {
                _events.emit(UiEvent.Snackbar("Could not process photo. Please retry or add manually."))
            } finally {
                _batchProgress.value = null
                _isScanning.value = false
            }
        }
    }

    /**
     * Batch import multiple scale photos using Hybrid OCR + AI.
     * Exact OCR==AI matches save immediately; mismatches/failures open in the review queue.
     */
    fun importGalleryPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            var autoSavedCount = 0
            var reviewCount = 0
            var lastEntry: WeightEntryEntity? = null
            val pending = mutableListOf<PendingHybridReview>()
            try {
                uris.forEachIndexed { index, uri ->
                    _batchProgress.value = "Hybrid ${index + 1}/${uris.size}…"
                    val bitmap = photoStorage.decodeFromUri(uri) ?: return@forEachIndexed
                    when (val outcome = runHybridCheck(bitmap)) {
                        is HybridCheckOutcome.AutoSaved -> {
                            autoSavedCount++
                            lastEntry = outcome.entry
                        }
                        is HybridCheckOutcome.NeedsReview -> {
                            reviewCount++
                            pending.add(outcome.review)
                        }
                    }
                    bitmap.recycle()
                }
                if (lastEntry != null) {
                    _lastSavedEntry.value = lastEntry
                }
                if (pending.isNotEmpty()) {
                    _pendingReviewQueue.update { it + pending }
                }
                refreshStorageStats()
                val summary = when {
                    reviewCount > 0 && autoSavedCount > 0 ->
                        "$autoSavedCount verified & saved, $reviewCount need review"
                    reviewCount > 0 ->
                        "$reviewCount photo(s) need quick confirmation"
                    else ->
                        "Verified & saved $autoSavedCount photo(s)"
                }
                _events.emit(UiEvent.Snackbar(summary))
            } finally {
                _batchProgress.value = null
                _isScanning.value = false
            }
        }
    }

    private sealed interface HybridCheckOutcome {
        data class AutoSaved(val entry: WeightEntryEntity) : HybridCheckOutcome
        data class NeedsReview(val review: PendingHybridReview) : HybridCheckOutcome
    }

    private suspend fun runHybridCheck(bitmap: Bitmap): HybridCheckOutcome {
        val profile = activeProfile.value
        val savedPhoto = photoStorage.saveBitmap(bitmap)
        val duplicate = repository.findDuplicatePhoto(savedPhoto.hash) != null
        val now = System.currentTimeMillis()

        val (ocrResult, aiResultOutcome) = coroutineScope {
            val ocrDeferred = async { ocrProcessor.recognizeWeight(bitmap, profile) }
            val aiDeferred = async { aiScaleReader.readWeight(bitmap, profile) }
            Pair(ocrDeferred.await(), aiDeferred.await())
        }

        val aiParsed = (aiResultOutcome as? AiReadResult.Success)?.parsed
        val aiError = (aiResultOutcome as? AiReadResult.Unavailable)?.reason
        val resolution = HybridWeightResolver.resolve(ocrResult, aiParsed, aiError)

        return if (resolution.status == HybridStatus.MATCH && resolution.ocrResult != null) {
            val matched = resolution.ocrResult
            val entity = WeightEntryEntity(
                dateKey = _selectedDateKey.value,
                timestamp = now,
                rawOcrText = matched.matchedToken.ifBlank { matched.rawText },
                originalValue = matched.value,
                originalUnit = matched.unit.name,
                weightKg = matched.weightKg,
                tareKg = 0.0,
                netWeightKg = matched.weightKg,
                decimalPlacesUsed = matched.decimalPlacesUsed,
                profileId = profile.id,
                photoPath = savedPhoto.path,
                photoHash = savedPhoto.hash,
                note = "",
                confidence = OcrConfidence.VERIFIED_HYBRID.name,
                isDuplicateWarning = duplicate
            )
            val id = repository.insertEntry(entity)
            HybridCheckOutcome.AutoSaved(entity.copy(id = id))
        } else {
            HybridCheckOutcome.NeedsReview(
                PendingHybridReview(
                    tempId = UUID.randomUUID().toString(),
                    photoPath = savedPhoto.path,
                    photoHash = savedPhoto.hash,
                    isDuplicateWarning = duplicate,
                    profileId = profile.id,
                    dateKey = _selectedDateKey.value,
                    timestamp = now,
                    resolution = resolution
                )
            )
        }
    }

    fun confirmHybridReview(
        review: PendingHybridReview,
        valueText: String,
        unit: WeightUnit,
        tareKgText: String,
        note: String,
        decimalMode: DecimalMode,
        rememberForProfile: Boolean,
        sourceTag: String
    ) {
        val cleanedText = valueText.trim()
        val numeric = parseUserValue(cleanedText, decimalMode) ?: return
        val tare = tareKgText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val grossKg = round4(unit.toKg(numeric))
        val netKg = round4((grossKg - tare).coerceAtLeast(0.0))
        val decimals = if (cleanedText.contains('.')) {
            cleanedText.substringAfter('.').length.coerceIn(0, 4)
        } else {
            decimalMode.digitsAfterDecimal ?: 0
        }
        val confidence = when (sourceTag) {
            "AI" -> OcrConfidence.AI_ONLY
            "OCR" -> OcrConfidence.HIGH
            else -> OcrConfidence.MANUAL
        }
        val rawText = review.resolution.ocrResult?.matchedToken
            ?: review.resolution.aiResult?.matchedToken
            ?: cleanedText

        viewModelScope.launch {
            val entity = WeightEntryEntity(
                dateKey = review.dateKey,
                timestamp = review.timestamp,
                rawOcrText = rawText,
                originalValue = numeric,
                originalUnit = unit.name,
                weightKg = grossKg,
                tareKg = tare,
                netWeightKg = netKg,
                decimalPlacesUsed = decimals,
                profileId = review.profileId,
                photoPath = review.photoPath,
                photoHash = review.photoHash,
                note = note.trim(),
                confidence = confidence.name,
                isDuplicateWarning = review.isDuplicateWarning
            )
            val id = repository.insertEntry(entity)
            _lastSavedEntry.value = entity.copy(id = id)
            if (rememberForProfile) {
                repository.learnCorrectionForProfile(
                    profileId = review.profileId,
                    decimalMode = decimalMode,
                    unit = unit,
                    rawOcrText = rawText,
                    correctedDigitsOnly = cleanedText.filter { it.isDigit() }
                )
            }
            _pendingReviewQueue.update { list -> list.filterNot { it.tempId == review.tempId } }
            refreshStorageStats()
            _events.emit(
                UiEvent.Snackbar(
                    "Saved ${WeightFormat.formatKgWithUnit(netKg)}",
                    actionLabel = "Undo",
                    undoEntryId = id
                )
            )
        }
    }

    fun discardHybridReview(review: PendingHybridReview) {
        viewModelScope.launch {
            photoStorage.deletePhoto(review.photoPath)
            _pendingReviewQueue.update { list -> list.filterNot { it.tempId == review.tempId } }
            refreshStorageStats()
            _events.emit(UiEvent.Snackbar("Unverified scan discarded"))
        }
    }

    fun addManualEntry(
        valueText: String,
        unit: WeightUnit,
        tareKgText: String,
        note: String,
        decimalMode: DecimalMode
    ) {
        val numeric = parseUserValue(valueText, decimalMode) ?: return
        val tare = tareKgText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val grossKg = round4(unit.toKg(numeric))
        val netKg = round4((grossKg - tare).coerceAtLeast(0.0))
        val decimals = if (valueText.contains('.')) {
            valueText.substringAfter('.').length.coerceIn(0, 4)
        } else {
            decimalMode.digitsAfterDecimal ?: 0
        }

        viewModelScope.launch {
            val entry = WeightEntryEntity(
                dateKey = _selectedDateKey.value,
                timestamp = System.currentTimeMillis(),
                rawOcrText = valueText.trim(),
                originalValue = numeric,
                originalUnit = unit.name,
                weightKg = grossKg,
                tareKg = tare,
                netWeightKg = netKg,
                decimalPlacesUsed = decimals,
                profileId = activeProfile.value.id,
                note = note.trim(),
                confidence = OcrConfidence.MANUAL.name
            )
            val id = repository.insertEntry(entry)
            _lastSavedEntry.value = entry.copy(id = id)
            _showManualAddDialog.value = false
            _events.emit(UiEvent.Snackbar("Added ${WeightFormat.formatKgWithUnit(netKg)}"))
        }
    }

    fun updateEntry(
        entry: WeightEntryEntity,
        valueText: String,
        unit: WeightUnit,
        tareKgText: String,
        note: String,
        decimalMode: DecimalMode,
        rememberForProfile: Boolean
    ) {
        val cleanedText = valueText.trim()
        val numeric = parseUserValue(cleanedText, decimalMode) ?: return
        val tare = tareKgText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val grossKg = round4(unit.toKg(numeric))
        val netKg = round4((grossKg - tare).coerceAtLeast(0.0))
        val decimals = if (cleanedText.contains('.')) {
            cleanedText.substringAfter('.').length.coerceIn(0, 4)
        } else {
            decimalMode.digitsAfterDecimal ?: 0
        }

        viewModelScope.launch {
            val updated = entry.copy(
                originalValue = numeric,
                originalUnit = unit.name,
                weightKg = grossKg,
                tareKg = tare,
                netWeightKg = netKg,
                decimalPlacesUsed = decimals,
                note = note.trim(),
                confidence = OcrConfidence.HIGH.name,
                isDuplicateWarning = false
            )
            repository.updateEntry(updated)
            if (_lastSavedEntry.value?.id == entry.id) {
                _lastSavedEntry.value = updated
            }
            if (rememberForProfile) {
                val digitsOnly = cleanedText.filter { it.isDigit() }
                repository.learnCorrectionForProfile(
                    profileId = entry.profileId,
                    decimalMode = decimalMode,
                    unit = unit,
                    rawOcrText = entry.rawOcrText,
                    correctedDigitsOnly = digitsOnly
                )
                _events.emit(UiEvent.Snackbar("Updated & saved rule for your scale"))
            } else {
                _events.emit(UiEvent.Snackbar("Entry updated"))
            }
            _editingEntry.value = null
        }
    }

    private fun parseUserValue(text: String, decimalMode: DecimalMode): Double? {
        val trimmed = text.trim().replace(",", ".")
        if (trimmed.isEmpty()) return null
        // If user explicitly typed a dot, honor it verbatim
        if (trimmed.contains('.')) return trimmed.toDoubleOrNull()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return trimmed.toDoubleOrNull()
            ?: run {
                val fixed = decimalMode.digitsAfterDecimal ?: 0
                BigDecimal(digits).movePointLeft(fixed).toDouble()
            }
    }

    fun deleteEntry(entry: WeightEntryEntity) {
        viewModelScope.launch {
            repository.deleteEntry(entry)
            if (_lastSavedEntry.value?.id == entry.id) _lastSavedEntry.value = null
            refreshStorageStats()
            _events.emit(UiEvent.Snackbar("Entry deleted"))
        }
    }

    fun undoEntryById(id: Long) {
        viewModelScope.launch {
            repository.deleteEntryById(id)
            if (_lastSavedEntry.value?.id == id) _lastSavedEntry.value = null
            refreshStorageStats()
            _events.emit(UiEvent.Snackbar("Last scan removed"))
        }
    }

    // ---- Scale Profile & Preferences ----

    fun selectActiveProfile(profileId: Long) {
        viewModelScope.launch {
            repository.setActiveProfileId(profileId)
            val chosen = profiles.value.firstOrNull { it.id == profileId }
            if (chosen != null) {
                _events.emit(UiEvent.Snackbar("Active scale: ${chosen.name}"))
            }
        }
    }

    fun updateProfileDecimalMode(profile: ScaleProfileEntity, mode: DecimalMode) {
        viewModelScope.launch {
            repository.updateProfile(profile.copy(decimalMode = mode.name))
            _events.emit(UiEvent.Snackbar("Saved: ${profile.name} (${mode.shortLabel})"))
        }
    }

    fun updateProfileUnit(profile: ScaleProfileEntity, unit: WeightUnit) {
        viewModelScope.launch {
            repository.updateProfile(profile.copy(defaultUnit = unit.name))
            _events.emit(UiEvent.Snackbar("Saved: ${profile.name} (${unit.symbol})"))
        }
    }

    fun updateProfilePreset(profile: ScaleProfileEntity, preset: ScalePreset) {
        viewModelScope.launch {
            repository.updateProfile(
                profile.copy(
                    presetType = preset.name,
                    contrastBoost = preset.defaultContrast
                )
            )
            _events.emit(UiEvent.Snackbar("Saved: ${profile.name} (${preset.title})"))
        }
    }

    fun createProfile(
        name: String,
        preset: ScalePreset,
        decimalMode: DecimalMode,
        unit: WeightUnit
    ) {
        val cleanName = name.trim().ifEmpty { "Custom Scale" }
        viewModelScope.launch {
            val id = repository.saveProfile(
                ScaleProfileEntity(
                    name = cleanName,
                    presetType = preset.name,
                    decimalMode = decimalMode.name,
                    defaultUnit = unit.name,
                    contrastBoost = preset.defaultContrast
                )
            )
            repository.setActiveProfileId(id)
            _events.emit(UiEvent.Snackbar("Created & selected $cleanName"))
        }
    }

    fun deleteProfile(profile: ScaleProfileEntity) {
        viewModelScope.launch {
            repository.deleteProfile(profile)
            if (userPrefs.value.activeProfileId == profile.id) {
                val fallback = profiles.value.firstOrNull { it.id != profile.id }?.id ?: 1L
                repository.setActiveProfileId(fallback)
            }
        }
    }

    fun clearLearnedRules(profile: ScaleProfileEntity) {
        viewModelScope.launch {
            repository.clearLearnedRules(profile.id)
            _events.emit(UiEvent.Snackbar("Reset learned rules for ${profile.name}"))
        }
    }

    fun updateBusinessName(name: String) {
        viewModelScope.launch {
            repository.setBusinessName(name)
            _events.emit(UiEvent.Snackbar("Report header saved"))
        }
    }

    fun setIncludePhotosInPdf(include: Boolean) {
        viewModelScope.launch {
            repository.setIncludePhotosInPdf(include)
        }
    }

    fun updateUpiDetails(upiId: String, payeeName: String) {
        viewModelScope.launch {
            repository.setUpiDetails(upiId, payeeName)
            val msg = if (upiId.isBlank()) "UPI ID removed" else "UPI ID saved for PDF QR"
            _events.emit(UiEvent.Snackbar(msg))
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCameraEnabled(enabled)
        }
    }

    fun cleanupPhotosKeepNumbers() {
        viewModelScope.launch {
            val count = repository.cleanupPhotosKeepNumbers()
            refreshStorageStats()
            _events.emit(UiEvent.Snackbar("Removed $count photo(s). All weight numbers kept safe."))
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageBytes.value = photoStorage.totalStorageBytes()
            _storedPhotoCount.value = photoStorage.photoCount()
        }
    }

    fun formatStorageSize(bytes: Long): String = photoStorage.formatBytes(bytes)

    // ---- Built-in Normal Calculator with Full Data Shift ----

    fun calcAppend(token: String) {
        _calcState.update { current ->
            val nextExpr = when {
                current.justEvaluated && isDigitOrDot(token) -> token
                current.justEvaluated && isOperator(token) -> current.result + token
                current.expression.isEmpty() && isOperator(token) && token != "−" -> "0$token"
                else -> current.expression + token
            }
            val updated = current.copy(
                expression = nextExpr,
                livePreview = computeLivePreview(nextExpr),
                error = null,
                justEvaluated = false
            )
            persistCalcState(updated)
            updated
        }
    }

    fun calcBackspace() {
        _calcState.update { current ->
            val next = if (current.expression.isNotEmpty()) current.expression.dropLast(1) else ""
            val updated = current.copy(
                expression = next,
                livePreview = computeLivePreview(next),
                result = if (next.isEmpty()) "0" else current.result,
                error = null,
                justEvaluated = false
            )
            persistCalcState(updated)
            updated
        }
    }

    fun calcClear() {
        val cleared = CalculatorUiState()
        _calcState.value = cleared
        persistCalcState(cleared)
    }

    fun calcEvaluate() {
        val current = _calcState.value
        if (current.expression.isBlank()) return
        val outcome = CalculatorEngine.evaluate(current.expression)
        outcome.onSuccess { bd ->
            val formatted = CalculatorEngine.formatResult(bd)
            val source = current.sourceLabel.ifBlank { "Manual" }
            val updated = current.copy(
                result = formatted,
                livePreview = "",
                error = null,
                justEvaluated = true
            )
            _calcState.value = updated
            persistCalcState(updated)
            viewModelScope.launch {
                repository.addCalcTape(current.expression, formatted, source)
            }
        }.onFailure { err ->
            _calcState.update { it.copy(error = err.message ?: "Invalid expression") }
        }
    }

    fun shiftDailyTotalToCalculator(switchToCalcTab: Boolean = true) {
        val entries = selectedDateEntries.value
        val totalNet = entries.sumOf { it.netWeightKg }
        val formatted = WeightFormat.formatCompact(totalNet, 3)
        val label = "${WeightFormat.displayDate(_selectedDateKey.value)} Total (${entries.size})"
        val updated = CalculatorUiState(
            expression = formatted,
            result = formatted,
            livePreview = "",
            sourceLabel = label,
            error = null,
            justEvaluated = true
        )
        _calcState.value = updated
        persistCalcState(updated)
        if (switchToCalcTab) _activeTab.value = AppTab.CALCULATOR
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar("Shifted total ($formatted kg) to calculator"))
        }
    }

    fun shiftAllEntriesToCalculator(switchToCalcTab: Boolean = true) {
        val entries = selectedDateEntries.value.sortedBy { it.timestamp }
        if (entries.isEmpty()) {
            viewModelScope.launch { _events.emit(UiEvent.Snackbar("No entries for this date yet")) }
            return
        }
        val expression = entries.joinToString("+") { WeightFormat.formatCompact(it.netWeightKg, 3) }
        val sum = WeightFormat.formatCompact(entries.sumOf { it.netWeightKg }, 3)
        val label = "All ${entries.size} entries"
        val updated = CalculatorUiState(
            expression = expression,
            result = sum,
            livePreview = sum,
            sourceLabel = label,
            error = null,
            justEvaluated = false
        )
        _calcState.value = updated
        persistCalcState(updated)
        if (switchToCalcTab) _activeTab.value = AppTab.CALCULATOR
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar("Loaded all ${entries.size} weights into calculator"))
        }
    }

    fun insertEntryIntoCalculator(entry: WeightEntryEntity) {
        val formatted = WeightFormat.formatCompact(entry.netWeightKg, 3)
        _calcState.update { current ->
            val nextExpr = when {
                current.expression.isEmpty() || current.justEvaluated -> formatted
                isOperator(current.expression.last().toString()) || current.expression.endsWith("(") ->
                    current.expression + formatted
                else -> current.expression + "+" + formatted
            }
            val updated = current.copy(
                expression = nextExpr,
                livePreview = computeLivePreview(nextExpr),
                sourceLabel = "Custom mix",
                error = null,
                justEvaluated = false
            )
            persistCalcState(updated)
            updated
        }
    }

    fun reuseTapeItem(item: CalcTapeEntity) {
        val updated = CalculatorUiState(
            expression = item.expression,
            result = item.result,
            livePreview = "",
            sourceLabel = item.sourceLabel,
            justEvaluated = true
        )
        _calcState.value = updated
        persistCalcState(updated)
    }

    fun deleteTapeItem(id: Long) {
        viewModelScope.launch { repository.deleteCalcTapeItem(id) }
    }

    fun clearCalcTape() {
        viewModelScope.launch {
            repository.clearCalcTape()
            _events.emit(UiEvent.Snackbar("Calculation tape cleared"))
        }
    }

    private fun persistCalcState(state: CalculatorUiState) {
        viewModelScope.launch {
            repository.saveCalculatorState(state.expression, state.result, state.sourceLabel)
        }
    }

    private fun computeLivePreview(expression: String): String {
        if (expression.isBlank()) return ""
        val sanitized = CalculatorEngine.sanitize(expression)
        if (sanitized.none { it == '+' || it == '-' || it == '*' || it == '/' || it == '%' }) {
            return ""
        }
        return CalculatorEngine.evaluate(expression)
            .map { CalculatorEngine.formatResult(it) }
            .getOrDefault("")
    }

    private fun isOperator(token: String): Boolean =
        token == "+" || token == "−" || token == "-" || token == "×" || token == "÷"

    private fun isDigitOrDot(token: String): Boolean =
        token.length == 1 && (token[0].isDigit() || token[0] == '.')

    // ---- Exports (Excel .xlsx, CSV, PDF) ----

    fun exportExcelReport() {
        runExport {
            val entries = reportEntries.value
            val prefs = userPrefs.value
            val tape = repository.getRecentTape()
            val file = ExcelExportEngine.exportXlsx(
                context = getApplication(),
                businessName = prefs.businessName,
                rangeLabel = currentRangeLabel(),
                entries = entries,
                calcTape = tape
            )
            UiEvent.ShareReport(file, ShareHelper.MIME_XLSX, "${prefs.businessName} (Excel)")
        }
    }

    fun exportCsvReport() {
        runExport {
            val entries = reportEntries.value
            val prefs = userPrefs.value
            val file = ExcelExportEngine.exportCsv(
                context = getApplication(),
                businessName = prefs.businessName,
                rangeLabel = currentRangeLabel(),
                entries = entries
            )
            UiEvent.ShareReport(file, ShareHelper.MIME_CSV, "${prefs.businessName} (CSV)")
        }
    }

    fun exportPdfReport(
        customerName: String = "",
        ratePerKg: Double? = null,
        includePhotos: Boolean = userPrefs.value.includePhotosInPdf,
        includeUpiQr: Boolean = userPrefs.value.includeUpiQrInPdf
    ) {
        _showPdfExportDialog.value = false
        viewModelScope.launch {
            repository.setIncludePhotosInPdf(includePhotos)
            repository.setIncludeUpiQrInPdf(includeUpiQr)
            if (_reportFilter.value == DateRangeFilter.NOW) {
                val rateStr = ratePerKg?.let { WeightFormat.formatCompact(it, 2) } ?: ""
                repository.setNowBatchDetails(customerName, rateStr)
            }
        }
        runExport {
            val entries = reportEntries.value
            val prefs = userPrefs.value
            val tape = repository.getRecentTape()
            val file = PdfExportEngine.exportPdf(
                context = getApplication(),
                businessName = prefs.businessName,
                rangeLabel = currentRangeLabel(),
                entries = entries,
                calcTape = tape,
                includePhotos = includePhotos,
                customerName = customerName,
                ratePerKg = ratePerKg,
                upiId = prefs.upiId,
                upiPayeeName = prefs.upiPayeeName,
                includeUpiQr = includeUpiQr
            )
            val label = if (customerName.isNotBlank()) {
                "${customerName.trim()} - PDF"
            } else {
                "${prefs.businessName} (PDF)"
            }
            UiEvent.ShareReport(file, ShareHelper.MIME_PDF, label)
        }
    }

    private fun runExport(block: suspend () -> UiEvent.ShareReport) {
        if (reportEntries.value.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("No weight entries in this period to export"))
            }
            return
        }
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val report = block()
                _lastExportedReport.value = report
                _shareEvents.emit(report)
            } catch (e: Exception) {
                _events.emit(UiEvent.Snackbar("Export failed: ${e.message ?: "unknown error"}"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun currentRangeLabel(): String = when (_reportFilter.value) {
        DateRangeFilter.NOW -> "Now Batch"
        DateRangeFilter.TODAY -> WeightFormat.displayDate(_selectedDateKey.value)
        DateRangeFilter.LAST_7 -> "Last 7 Days"
        DateRangeFilter.LAST_30 -> "Last 30 Days"
        DateRangeFilter.ALL -> "All Records"
    }

    private fun round4(value: Double): Double =
        BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).toDouble()

    override fun onCleared() {
        super.onCleared()
        ocrProcessor.close()
    }
}
