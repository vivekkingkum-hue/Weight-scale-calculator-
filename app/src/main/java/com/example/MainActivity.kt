package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DecimalMode
import com.example.data.model.WeightFormat
import com.example.data.model.WeightUnit
import com.example.export.ShareHelper
import com.example.export.ShareOutcome
import com.example.ui.AppTab
import com.example.ui.ScaleSnapViewModel
import com.example.ui.UiEvent
import kotlinx.coroutines.launch
import com.example.ui.components.EditEntryDialog
import com.example.ui.components.HybridReviewDialog
import com.example.ui.components.ManualAddDialog
import com.example.ui.components.PdfExportDialog
import com.example.ui.components.PhotoPreviewDialog
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.ScalesScreen
import com.example.ui.theme.ScaleSnapTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ScaleSnapViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ScaleSnapTheme {
                ScaleSnapApp(viewModel = viewModel)
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
    val tag: String
)

@Composable
fun ScaleSnapApp(viewModel: ScaleSnapViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val reportFilter by viewModel.reportFilter.collectAsStateWithLifecycle()
    val selectedDateEntries by viewModel.selectedDateEntries.collectAsStateWithLifecycle()
    val reportEntries by viewModel.reportEntries.collectAsStateWithLifecycle()
    val todayEntryCount by viewModel.todayEntryCount.collectAsStateWithLifecycle()
    val distinctDates by viewModel.distinctDates.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val calcState by viewModel.calcState.collectAsStateWithLifecycle()
    val calcTape by viewModel.calcTape.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val batchProgress by viewModel.batchProgress.collectAsStateWithLifecycle()
    val lastSavedEntry by viewModel.lastSavedEntry.collectAsStateWithLifecycle()
    val editingEntry by viewModel.editingEntry.collectAsStateWithLifecycle()
    val pendingReviewQueue by viewModel.pendingReviewQueue.collectAsStateWithLifecycle()
    val showPdfExportDialog by viewModel.showPdfExportDialog.collectAsStateWithLifecycle()
    val showManualAdd by viewModel.showManualAddDialog.collectAsStateWithLifecycle()
    val photoPreviewEntry by viewModel.photoPreviewEntry.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val lastExportedReport by viewModel.lastExportedReport.collectAsStateWithLifecycle()
    val storageBytes by viewModel.storageBytes.collectAsStateWithLifecycle()
    val storedPhotoCount by viewModel.storedPhotoCount.collectAsStateWithLifecycle()

    var showDatePicker by remember { mutableStateOf(false) }
    var entryPendingDelete by remember { mutableStateOf<com.example.data.local.WeightEntryEntity?>(null) }

    // Zero-permission Android Photo Picker supporting multiple scale photos at once
    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importGalleryPhotos(uris)
        }
    }

    // Back gesture returns secondary tabs back to Scan screen
    BackHandler(enabled = activeTab != AppTab.SCAN) {
        viewModel.selectTab(AppTab.SCAN)
    }

    // Snackbar notices run in child coroutines so they never block other events
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> {
                    launch {
                        val result = snackbarHostState.showSnackbar(
                            message = event.message,
                            actionLabel = event.actionLabel,
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed && event.undoEntryId != null) {
                            viewModel.undoEntryById(event.undoEntryId)
                        }
                    }
                }
                is UiEvent.ShareReport -> {
                    val outcome = ShareHelper.shareFile(context, event.file, event.mimeType, event.title)
                    if (outcome is ShareOutcome.Failed) {
                        launch {
                            snackbarHostState.showSnackbar(outcome.message)
                        }
                    }
                }
            }
        }
    }

    // Dedicated instant Share collector (never delayed by any active Snackbar)
    LaunchedEffect(Unit) {
        viewModel.shareEvents.collect { event ->
            val outcome = ShareHelper.shareFile(context, event.file, event.mimeType, event.title)
            if (outcome is ShareOutcome.Failed) {
                launch {
                    snackbarHostState.showSnackbar(outcome.message)
                }
            }
        }
    }

    // Dedicated instant Open collector (never delayed by any active Snackbar)
    LaunchedEffect(Unit) {
        viewModel.openEvents.collect { event ->
            val outcome = ShareHelper.openFile(context, event.file, event.mimeType, event.title)
            if (outcome is ShareOutcome.Failed) {
                launch {
                    snackbarHostState.showSnackbar(outcome.message)
                }
            }
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(AppTab.SCAN, R.string.nav_scan, Icons.Rounded.CenterFocusStrong, Icons.Outlined.CenterFocusStrong, "nav_scan"),
            NavDestination(AppTab.CALCULATOR, R.string.nav_calculator, Icons.Rounded.Calculate, Icons.Outlined.Calculate, "nav_calculator"),
            NavDestination(AppTab.REPORTS, R.string.nav_reports, Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_reports"),
            NavDestination(AppTab.SCALES, R.string.nav_scales, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_scales")
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                destinations.forEach { dest ->
                    val selected = activeTab == dest.tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.selectTab(dest.tab) },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                contentDescription = stringResource(dest.labelRes)
                            )
                        },
                        label = { Text(stringResource(dest.labelRes)) },
                        modifier = Modifier.testTag(dest.tag)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                AppTab.SCAN -> ScanScreen(
                    selectedDateKey = selectedDateKey,
                    entries = selectedDateEntries,
                    activeProfile = activeProfile,
                    cameraEnabled = userPrefs.cameraEnabled,
                    isScanning = isScanning,
                    batchProgress = batchProgress,
                    lastSavedEntry = lastSavedEntry,
                    onToggleCamera = { viewModel.setCameraEnabled(it) },
                    onCaptureBitmap = { viewModel.scanAndSaveBitmap(it) },
                    onCameraNotice = { viewModel.emitNotice(it) },
                    onPickGallery = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onManualAdd = { viewModel.openManualAddDialog() },
                    onShiftToCalculator = { viewModel.shiftDailyTotalToCalculator(switchToCalcTab = true) },
                    onOpenScalesSettings = { viewModel.selectTab(AppTab.SCALES) },
                    onEditEntry = { viewModel.openEditDialog(it) },
                    onDeleteEntry = { entryPendingDelete = it },
                    onPhotoClick = { viewModel.openPhotoPreview(it) },
                    onDismissLastSaved = { viewModel.dismissLastSaved() },
                    onCycleDate = {
                        val today = WeightFormat.todayKey()
                        val available = (listOf(today) + distinctDates).distinct()
                        if (available.size <= 1) {
                            showDatePicker = true
                        } else {
                            val currentIdx = available.indexOf(selectedDateKey).coerceAtLeast(0)
                            val nextIdx = (currentIdx + 1) % available.size
                            viewModel.selectDate(available[nextIdx])
                        }
                    }
                )

                AppTab.CALCULATOR -> CalculatorScreen(
                    calcState = calcState,
                    selectedDateKey = selectedDateKey,
                    entries = selectedDateEntries,
                    tape = calcTape,
                    onAppend = { viewModel.calcAppend(it) },
                    onBackspace = { viewModel.calcBackspace() },
                    onClear = { viewModel.calcClear() },
                    onEvaluate = { viewModel.calcEvaluate() },
                    onShiftTotal = { viewModel.shiftDailyTotalToCalculator(switchToCalcTab = false) },
                    onShiftAllEntries = { viewModel.shiftAllEntriesToCalculator(switchToCalcTab = false) },
                    onInsertEntry = { viewModel.insertEntryIntoCalculator(it) },
                    onReuseTapeItem = { viewModel.reuseTapeItem(it) },
                    onDeleteTapeItem = { viewModel.deleteTapeItem(it) },
                    onClearTape = { viewModel.clearCalcTape() }
                )

                AppTab.REPORTS -> ReportsScreen(
                    selectedFilter = reportFilter,
                    selectedDateKey = selectedDateKey,
                    entries = reportEntries,
                    todayCount = todayEntryCount,
                    nowCustomerName = userPrefs.nowCustomerName,
                    nowRateText = userPrefs.nowRatePerKg,
                    includePhotosInPdf = userPrefs.includePhotosInPdf,
                    isExporting = isExporting,
                    lastExportedTitle = lastExportedReport?.title,
                    onSelectFilter = { viewModel.selectReportFilter(it) },
                    onSaveNowDetails = { cust, rate -> viewModel.saveNowBatchDetails(cust, rate) },
                    onClearNow = { viewModel.clearNowBatch() },
                    onToggleIncludePhotos = { viewModel.setIncludePhotosInPdf(it) },
                    onExportExcel = { viewModel.exportExcelReport() },
                    onExportCsv = { viewModel.exportCsvReport() },
                    onExportPdf = { viewModel.openPdfExportDialog() },
                    onShareLastExport = { viewModel.shareLastExport() },
                    onOpenLastExport = { viewModel.openLastExport() },
                    onEditEntry = { viewModel.openEditDialog(it) },
                    onDeleteEntry = { entryPendingDelete = it },
                    onPhotoClick = { viewModel.openPhotoPreview(it) }
                )

                AppTab.SCALES -> ScalesScreen(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    businessName = userPrefs.businessName,
                    upiId = userPrefs.upiId,
                    upiPayeeName = userPrefs.upiPayeeName,
                    storageText = viewModel.formatStorageSize(storageBytes),
                    photoCount = storedPhotoCount,
                    onSelectProfile = { viewModel.selectActiveProfile(it) },
                    onUpdateDecimalMode = { profile, mode -> viewModel.updateProfileDecimalMode(profile, mode) },
                    onUpdatePreset = { profile, preset -> viewModel.updateProfilePreset(profile, preset) },
                    onUpdateUnit = { profile, unit -> viewModel.updateProfileUnit(profile, unit) },
                    onCreateProfile = { name, preset, mode, unit -> viewModel.createProfile(name, preset, mode, unit) },
                    onDeleteProfile = { viewModel.deleteProfile(it) },
                    onClearLearnedRules = { viewModel.clearLearnedRules(it) },
                    onSaveBusinessName = { viewModel.updateBusinessName(it) },
                    onSaveUpiDetails = { upi, payee -> viewModel.updateUpiDetails(upi, payee) },
                    onCleanupPhotos = { viewModel.cleanupPhotosKeepNumbers() }
                )
            }
        }
    }

    // Hybrid OCR+AI Review Panel (opens immediately on mismatch or read failure)
    pendingReviewQueue.firstOrNull()?.let { pending ->
        HybridReviewDialog(
            review = pending,
            queueRemaining = pendingReviewQueue.size,
            activeProfile = activeProfile,
            onDiscard = { viewModel.discardHybridReview(pending) },
            onSave = { valueText, unit, tareText, note, mode, rememberRule, sourceTag ->
                viewModel.confirmHybridReview(
                    pending,
                    valueText,
                    unit,
                    tareText,
                    note,
                    mode,
                    rememberRule,
                    sourceTag
                )
            }
        )
    }

    // PDF Export Popup (pre-fills Customer Name & ₹/kg from Now batch when exporting Now)
    if (showPdfExportDialog) {
        val isNow = reportFilter == com.example.data.model.DateRangeFilter.NOW
        PdfExportDialog(
            rangeLabel = viewModel.currentRangeLabel(),
            entryCount = reportEntries.size,
            totalNetKg = reportEntries.sumOf { it.netWeightKg },
            initialCustomerName = if (isNow) userPrefs.nowCustomerName else "",
            initialRateText = if (isNow) userPrefs.nowRatePerKg else "",
            defaultIncludePhotos = userPrefs.includePhotosInPdf,
            defaultIncludeUpiQr = userPrefs.includeUpiQrInPdf,
            savedUpiId = userPrefs.upiId,
            onDismiss = { viewModel.closePdfExportDialog() },
            onGeneratePdf = { customerName, ratePerKg, includePhotos, includeUpiQr ->
                viewModel.exportPdfReport(
                    customerName = customerName,
                    ratePerKg = ratePerKg,
                    includePhotos = includePhotos,
                    includeUpiQr = includeUpiQr
                )
            }
        )
    }

    // Delete confirmation dialog for all weight entries (Scan & Reports)
    entryPendingDelete?.let { entry ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { entryPendingDelete = null },
            title = { Text("Delete weight entry?") },
            text = {
                Text(
                    "Delete ${WeightFormat.formatKgWithUnit(entry.netWeightKg)} recorded on ${WeightFormat.displayDateTime(entry.timestamp)}? This cannot be undone."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        viewModel.deleteEntry(entry)
                        entryPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_entry_button")
                ) {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { entryPendingDelete = null }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Dialogs
    editingEntry?.let { entry ->
        EditEntryDialog(
            entry = entry,
            activeProfile = activeProfile,
            onDismiss = { viewModel.closeEditDialog() },
            onSave = { valueText, unit, tareText, note, mode, rememberRule ->
                viewModel.updateEntry(entry, valueText, unit, tareText, note, mode, rememberRule)
            }
        )
    }

    if (showManualAdd) {
        ManualAddDialog(
            defaultDecimalMode = DecimalMode.fromName(activeProfile.decimalMode),
            defaultUnit = WeightUnit.fromName(activeProfile.defaultUnit),
            onDismiss = { viewModel.closeManualAddDialog() },
            onAdd = { valueText, unit, tareText, note, mode ->
                viewModel.addManualEntry(valueText, unit, tareText, note, mode)
            }
        )
    }

    photoPreviewEntry?.let { entry ->
        PhotoPreviewDialog(
            entry = entry,
            onDismiss = { viewModel.closePhotoPreview() }
        )
    }

    if (showDatePicker) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDatePicker = false },
            title = { Text("Active Date") },
            text = { Text("Currently logging weights for ${WeightFormat.displayDate(selectedDateKey)} ($selectedDateKey). As you record on new days, tap this badge to switch between saved dates.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showDatePicker = false }) {
                    Text("Got it")
                }
            }
        )
    }

    if (isExporting) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_progress_dialog")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Preparing report…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Share sheet will open automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
