package com.anas.datmatcher.presentation.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anas.datmatcher.R
import com.anas.datmatcher.presentation.viewmodel.ImportStep
import com.anas.datmatcher.presentation.viewmodel.ImportViewModel
import com.anas.datmatcher.ui.theme.ExcelGreen

import androidx.activity.compose.BackHandler
import com.anas.datmatcher.presentation.components.ConfirmDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportWizardScreen(
    viewModel: ImportViewModel,
    onNavigateBack: () -> Unit,
    onImportSuccess: (workbookId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCancelConfirmDialog by remember { mutableStateOf(false) }

    fun handleBack() {
        if (uiState.currentStep !is ImportStep.SelectFileAndSheets || uiState.selectedUri != null) {
            showCancelConfirmDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler {
        handleBack()
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                try {
                    val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, takeFlags)
                } catch (_: Exception) {}
                viewModel.onFileSelected(context, uri)
            } catch (e: Exception) {
                viewModel.onFileSelectError("فشل فتح الملف المحدد: ${e.localizedMessage}")
            }
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onFileSelected(context, uri)
        }
    }

    fun launchPicker() {
        try {
            filePickerLauncher.launch(
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel",
                    "text/csv",
                    "text/comma-separated-values",
                    "text/tab-separated-values",
                    "*/*"
                )
            )
        } catch (_: Exception) {
            try {
                getContentLauncher.launch("*/*")
            } catch (e: Exception) {
                viewModel.onFileSelectError("لا يوجد تطبيق مستكشف ملفات متوفر: ${e.localizedMessage}")
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.import_wizard_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = ::handleBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            StepIndicatorHeader(currentStep = uiState.currentStep)

            when (uiState.currentStep) {
                is ImportStep.SelectFileAndSheets -> {
                    Step1FileAndSheetsContent(
                        uiState = uiState,
                        onPickFile = { launchPicker() },
                        onLoadDemoFile = { viewModel.loadDemoFileIntoWizard(context) },
                        onToggleSheet = viewModel::toggleSheetSelection,
                        onSelectAll = viewModel::selectAllSheets,
                        onProceed = viewModel::proceedToStep2
                    )
                }
                is ImportStep.SelectColumns -> {
                    Step2DataGridPreviewContent(
                        uiState = uiState,
                        onSelectSheetTab = viewModel::setActivePreviewSheet,
                        onToggleTranspose = viewModel::toggleTranspose,
                        onSetHeaderRow = { sheetIdx, rowIdx -> viewModel.setHeaderRowIndex(sheetIdx, rowIdx) },
                        onToggleColumn = viewModel::toggleColumnSelection,
                        onToggleDateColumn = viewModel::toggleDateColumn,
                        onSelectAllCols = viewModel::selectAllColumnsForSheet,
                        onProceed = { viewModel.proceedToStep3(context) }
                    )
                }
                is ImportStep.PreviewAndExecute -> {
                    Step3PreviewAndExecuteContent(
                        uiState = uiState,
                        onExecuteImport = { viewModel.executeImport(context) },
                        onDone = {
                            uiState.importedWorkbookId?.let { onImportSuccess(it) } ?: onNavigateBack()
                        }
                    )
                }
            }
        }
    }

    if (showCancelConfirmDialog) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_cancel_import_title),
            message = stringResource(R.string.confirm_cancel_import_msg),
            confirmButtonText = stringResource(R.string.btn_cancel_process),
            dismissButtonText = stringResource(R.string.btn_continue),
            isDestructive = true,
            onConfirm = {
                showCancelConfirmDialog = false
                viewModel.resetWizard()
                onNavigateBack()
            },
            onDismiss = { showCancelConfirmDialog = false }
        )
    }
}

@Composable
private fun StepIndicatorHeader(currentStep: ImportStep) {
    val stepIndex = when (currentStep) {
        ImportStep.SelectFileAndSheets -> 0
        ImportStep.SelectColumns -> 1
        ImportStep.PreviewAndExecute -> 2
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepPill(number = "1", title = stringResource(R.string.import_step_1), active = stepIndex >= 0, current = stepIndex == 0)
            Text("←", color = MaterialTheme.colorScheme.outline)
            StepPill(number = "2", title = stringResource(R.string.import_step_2), active = stepIndex >= 1, current = stepIndex == 1)
            Text("←", color = MaterialTheme.colorScheme.outline)
            StepPill(number = "3", title = stringResource(R.string.import_step_3), active = stepIndex >= 2, current = stepIndex == 2)
        }
    }
}

@Composable
private fun StepPill(number: String, title: String, active: Boolean, current: Boolean) {
    val bg = if (current) MaterialTheme.colorScheme.primary else if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val content = if (current) MaterialTheme.colorScheme.onPrimary else if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text = number, fontWeight = FontWeight.Bold, color = content)
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = content)
    }
}

@Composable
private fun Step1FileAndSheetsContent(
    uiState: com.anas.datmatcher.presentation.viewmodel.ImportWizardUiState,
    onPickFile: () -> Unit,
    onLoadDemoFile: () -> Unit,
    onToggleSheet: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onProceed: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ExcelGreen.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileOpen,
                            contentDescription = null,
                            tint = ExcelGreen,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "اختر ملف إكسل أو CSV من جهازك",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يدعم الملفات الكبيرة: XLSX, XLS, CSV, TSV بدون حدود",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onPickFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_file_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen)
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("استعراض الملفات...", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onLoadDemoFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("load_demo_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تجربة ملف نموذجي محلي (طلاب وموظفين)", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (uiState.fileMeta != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "الحجم: %,d بايت • %d أوراق عمل".format(
                                    uiState.fileSize,
                                    uiState.fileMeta.sheets.size
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "حدد أوراق العمل المراد استيرادها:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        TextButton(onClick = { onSelectAll(true) }) {
                            Text("تحديد الكل", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { onSelectAll(false) }) {
                            Text("إلغاء الكل", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            items(uiState.fileMeta.sheets, key = { it.sheetIndex }) { sheet ->
                val isSelected = uiState.selectedSheets.contains(sheet.sheetIndex)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleSheet(sheet.sheetIndex) }
                        .testTag("sheet_card_${sheet.sheetIndex}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.surface
                    ),
                    border = if (isSelected) CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary))
                    else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSheet(sheet.sheetIndex) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sheet.sheetName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "السجلات: %,d صفوف • الأعمدة: %d".format(sheet.estimatedRowCount, sheet.columnNames.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onProceed,
                    enabled = uiState.selectedSheets.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("step1_next_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.btn_next), fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

/**
 * Step 2: Pure Data Grid View (معاينة جدولية سريعة ودقيقة للسجلات والأعمدة)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step2DataGridPreviewContent(
    uiState: com.anas.datmatcher.presentation.viewmodel.ImportWizardUiState,
    onSelectSheetTab: (Int) -> Unit,
    onToggleTranspose: (Int) -> Unit,
    onSetHeaderRow: (sheetIndex: Int, rowIndex: Int) -> Unit,
    onToggleColumn: (sheetIndex: Int, colIndex: Int) -> Unit,
    onToggleDateColumn: (sheetIndex: Int, colIndex: Int) -> Unit,
    onSelectAllCols: (sheetIndex: Int, select: Boolean) -> Unit,
    onProceed: () -> Unit
) {
    val selectedSheetsList = uiState.fileMeta?.sheets?.filter { uiState.selectedSheets.contains(it.sheetIndex) } ?: emptyList()
    val activeSheet = selectedSheetsList.find { it.sheetIndex == uiState.activePreviewSheetIndex } ?: selectedSheetsList.firstOrNull()

    var showColumnConfigDrawer by remember { mutableStateOf(false) }
    var showDateConfigDrawer by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (selectedSheetsList.size > 1) {
            item {
                ScrollableTabRow(
                    selectedTabIndex = selectedSheetsList.indexOfFirst { it.sheetIndex == uiState.activePreviewSheetIndex }.coerceAtLeast(0),
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    selectedSheetsList.forEach { sheet ->
                        Tab(
                            selected = sheet.sheetIndex == uiState.activePreviewSheetIndex,
                            onClick = { onSelectSheetTab(sheet.sheetIndex) },
                            text = {
                                Text(
                                    text = sheet.sheetName,
                                    fontWeight = if (sheet.sheetIndex == uiState.activePreviewSheetIndex) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        )
                    }
                }
            }
        }

        if (activeSheet != null) {
            val isTransposed = uiState.transposeBySheet[activeSheet.sheetIndex] ?: false
            val currentHeaderRow = uiState.headerRowIndexBySheet[activeSheet.sheetIndex] ?: 0
            val selectedCols = uiState.selectedColumnsBySheet[activeSheet.sheetIndex] ?: emptySet()
            val dateCols = uiState.dateColumnsBySheet[activeSheet.sheetIndex] ?: emptySet()

            // Header summary and tools card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "ورقة: ${activeSheet.sheetName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "📊 السجلات المكتشفة: %,d  •  📋 الأعمدة: %d  •  📅 أعمدة التاريخ: %d".format(
                                        activeSheet.estimatedRowCount,
                                        activeSheet.columnNames.size,
                                        dateCols.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Controls Row (FlowRow for full responsiveness on small mobile screens)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Quick Transpose toggle button
                                                        AssistChip(
                                                            onClick = { onToggleTranspose(activeSheet.sheetIndex) },
                                                            label = {
                                                                Text(
                                                                    text = if (isTransposed) "الصفوف كأعمدة (معكوس)" else "تبديل الصفوف/الأعمدة",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = if (isTransposed) FontWeight.Bold else FontWeight.Normal
                                                                )
                                                            },
                                                            leadingIcon = {
                                                                Icon(
                                                                    Icons.AutoMirrored.Filled.CompareArrows,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp),
                                                                    tint = if (isTransposed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                                                )
                                                            },
                                                            colors = if (isTransposed) {
                                                                AssistChipDefaults.assistChipColors(
                                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                                )
                                                            } else {
                                                                AssistChipDefaults.assistChipColors()
                                                            },
                                                            modifier = Modifier.testTag("transpose_button")
                                                        )

                            // Header Row Selector
                            Box {
                                OutlinedButton(
                                    onClick = { showHeaderMenu = true },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Text(
                                        text = "صف الترويسة: ${currentHeaderRow + 1}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                DropdownMenu(
                                    expanded = showHeaderMenu,
                                    onDismissRequest = { showHeaderMenu = false }
                                ) {
                                    listOf(0, 1, 2).forEach { rIdx ->
                                        DropdownMenuItem(
                                            text = {
                                                Text("الصف ${rIdx + 1} ${if (rIdx == 0) "(الافتراضي)" else ""}")
                                            },
                                            onClick = {
                                                onSetHeaderRow(activeSheet.sheetIndex, rIdx)
                                                showHeaderMenu = false
                                            },
                                            leadingIcon = {
                                                if (currentHeaderRow == rIdx) {
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = ExcelGreen)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            // Date Column Config button
                            OutlinedButton(
                                onClick = { showDateConfigDrawer = !showDateConfigDrawer },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "أعمدة التواريخ (${dateCols.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (dateCols.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }

                            // Optional Column Filter drawer toggle
                            OutlinedButton(
                                onClick = { showColumnConfigDrawer = !showColumnConfigDrawer },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (showColumnConfigDrawer) "إخفاء" else "تخصيص الأعمدة",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        // Collapsible Date Columns Configuration
                        AnimatedVisibility(visible = showDateConfigDrawer) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "حدد الأعمدة التي تحتوي على تواريخ فقط (لمنع تحويل الأرقام التسلسلية والهويات إلى تاريخ):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    activeSheet.columnNames.forEachIndexed { colIdx, colName ->
                                        val isDate = dateCols.contains(colIdx)
                                        FilterChip(
                                            selected = isDate,
                                            onClick = { onToggleDateColumn(activeSheet.sheetIndex, colIdx) },
                                            label = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (isDate) {
                                                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                    }
                                                    Text(colName, maxLines = 1)
                                                }
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Collapsible Column Configuration
                        AnimatedVisibility(visible = showColumnConfigDrawer) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "استثناء أو تضمين أعمدة محددة:",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row {
                                        TextButton(onClick = { onSelectAllCols(activeSheet.sheetIndex, true) }) {
                                            Text("الكل", style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(onClick = { onSelectAllCols(activeSheet.sheetIndex, false) }) {
                                            Text("إلغاء", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    activeSheet.columnNames.take(50).forEachIndexed { colIdx, colName ->
                                        val isSelected = selectedCols.contains(colIdx)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { onToggleColumn(activeSheet.sheetIndex, colIdx) },
                                            label = { Text(colName, maxLines = 1) },
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // The Main Data Grid View Table (داتا جريد فيو)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "معاينة جدول البيانات (Data Grid View)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "معاينة أول ${activeSheet.sampleRows.size} صفوف",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Interactive Spreadsheet Data Grid
                        DataGridViewTable(
                            columns = activeSheet.columnNames,
                            rows = activeSheet.sampleRows,
                            isTransposed = isTransposed,
                            dateColumnIndices = dateCols,
                            onToggleDateCol = { colIdx -> onToggleDateColumn(activeSheet.sheetIndex, colIdx) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onProceed,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("step2_next_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.btn_next), fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}

/**
 * High-performance, bidirectional scrolling Data Grid View Composable
 */
@Composable
private fun DataGridViewTable(
    columns: List<String>,
    rows: List<List<String>>,
    isTransposed: Boolean,
    dateColumnIndices: Set<Int> = emptySet(),
    onToggleDateCol: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // If transposed, switch columns and rows for preview
    val displayCols: List<String>
    val displayRows: List<List<String>>

    if (isTransposed) {
        val fullTable = mutableListOf<List<String>>()
        fullTable.add(columns)
        fullTable.addAll(rows)
        val rowCount = fullTable.size
        val colCount = fullTable.maxOfOrNull { it.size } ?: 0

        val newTable = (0 until colCount).map { c ->
            (0 until rowCount).map { r ->
                fullTable.getOrNull(r)?.getOrNull(c) ?: ""
            }
        }

        displayCols = newTable.firstOrNull()?.mapIndexed { i, v -> if (v.isNotBlank()) v else "العمود ${i + 1}" } ?: listOf("العمود 1")
        displayRows = newTable.drop(1)
    } else {
        displayCols = if (columns.isNotEmpty()) columns else listOf("العمود 1")
        displayRows = rows
    }

    val horizontalScroll = rememberScrollState()

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScroll)
        ) {
            // Fixed Column Header Row
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Row Number Header
                Text(
                    text = "#",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(44.dp)
                )

                displayCols.forEachIndexed { idx, colName ->
                    val colLetter = getColumnLetter(idx)
                    val isDateCol = !isTransposed && dateColumnIndices.contains(idx)

                    Column(
                        modifier = Modifier
                            .width(150.dp)
                            .padding(horizontal = 6.dp)
                            .clickable(enabled = onToggleDateCol != null && !isTransposed) {
                                onToggleDateCol?.invoke(idx)
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = colLetter,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                            if (isDateCol) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(10.dp))
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text("تاريخ", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                }
                            }
                        }
                        Text(
                            text = colName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Data Rows (Lazy or Scrollable)
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                if (displayRows.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "لا توجد سجلات معاينة إضافية في هذا الموضع",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(displayRows.size) { rowIndex ->
                        val rowCells = displayRows[rowIndex]
                        val isEven = rowIndex % 2 == 0
                        val rowBg = if (isEven) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

                        Row(
                            modifier = Modifier
                                .background(rowBg)
                                .border(
                                    0.5.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Row Number index
                            Text(
                                text = "${rowIndex + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(44.dp)
                            )

                            displayCols.forEachIndexed { colIdx, _ ->
                                val cellValue = rowCells.getOrNull(colIdx) ?: ""
                                Text(
                                    text = cellValue.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (cellValue.isBlank()) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.onSurface,
                                    fontFamily = if (cellValue.all { it.isDigit() || it == '.' || it == '-' || it == ' ' }) FontFamily.Monospace else FontFamily.Default,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .width(150.dp)
                                        .padding(horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun getColumnLetter(colIndex: Int): String {
    var col = colIndex
    val sb = StringBuilder()
    while (col >= 0) {
        sb.insert(0, ('A'.code + (col % 26)).toChar())
        col = (col / 26) - 1
    }
    return sb.toString()
}

@Composable
private fun Step3PreviewAndExecuteContent(
    uiState: com.anas.datmatcher.presentation.viewmodel.ImportWizardUiState,
    onExecuteImport: () -> Unit,
    onDone: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "ملخص ومعاينة الحفظ النهائي",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        items(uiState.previewSheets, key = { it.sheetName }) { pSheet ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "ورقة: ${pSheet.sheetName} (${pSheet.columns.size} أعمدة • أول ${pSheet.rows.size} صفوف)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    DataGridViewTable(
                        columns = pSheet.columns,
                        rows = pSheet.rows,
                        isTransposed = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    )
                }
            }
        }

        if (uiState.isImporting) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = uiState.progressMessage.ifBlank { "جارٍ استيراد وحفظ البيانات..." },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { uiState.progressPercent },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        if (uiState.isSuccess) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = ExcelGreen.copy(alpha = 0.15f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = ExcelGreen,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "تم الاستيراد بنجاح تام!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ExcelGreen
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "تم حفظ جميع السجلات والأعمدة بنجاح وجاهزة للمقارنة والتدقيق",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = uiState.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            if (uiState.isSuccess) {
                Button(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("done_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("عرض المصنف المستورد", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onExecuteImport,
                    enabled = !uiState.isImporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("execute_import_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("بدء الاستيراد وحفظ البيانات", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

