package com.anas.datmatcher.presentation.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anas.datmatcher.R
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import com.anas.datmatcher.presentation.viewmodel.ComparisonStep
import com.anas.datmatcher.presentation.viewmodel.ComparisonViewModel
import com.anas.datmatcher.ui.theme.ExcelGreen
import com.anas.datmatcher.ui.theme.MatchFullGreen
import com.anas.datmatcher.ui.theme.MatchPartialBlue

import androidx.activity.compose.BackHandler
import com.anas.datmatcher.presentation.components.ConfirmDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComparisonScreen(
    viewModel: ComparisonViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToResults: () -> Unit,
    onNavigateToProcessResults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showCancelConfirmDialog by remember { mutableStateOf(false) }

    fun handleBack() {
        if (uiState.currentStep != ComparisonStep.SelectSource) {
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
            viewModel.importSourceFileFromUri(context, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadWorkbooks()
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(uiState.currentStep) {
        when (uiState.currentStep) {
            is ComparisonStep.Results -> onNavigateToResults()
            is ComparisonStep.ProcessResults -> onNavigateToProcessResults()
            else -> {}
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.comp_screen_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = ::handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.comp_hero_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.comp_hero_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Wizard Step Container
            when (uiState.currentStep) {
                is ComparisonStep.SelectSource -> {
                    item {
                        SourceSelectionStep(
                            workbooks = uiState.workbooks,
                            selectedWb = uiState.selectedSourceWorkbook,
                            worksheets = uiState.sourceWorksheets,
                            selectedWs = uiState.selectedSourceWorksheet,
                            isImporting = uiState.isImportingSource,
                            onPickExcelFile = {
                                filePickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "text/csv",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            onLoadDemoFile = { viewModel.loadDemoSourceFile(context) },
                            onSelectWb = viewModel::selectSourceWorkbook,
                            onSelectWs = viewModel::selectSourceWorksheet,
                            onProceed = viewModel::proceedToSelectTarget
                        )
                    }
                }
                is ComparisonStep.SelectTarget -> {
                    item {
                        TargetSelectionStep(
                            workbooks = uiState.workbooks,
                            selectedWb = uiState.selectedTargetWorkbook,
                            worksheets = uiState.targetWorksheets,
                            selectedWs = uiState.selectedTargetWorksheet,
                            onSelectWb = viewModel::selectTargetWorkbook,
                            onSelectWs = viewModel::selectTargetWorksheet,
                            onBack = viewModel::stepBack,
                            onProceed = viewModel::proceedToSelectColumns
                        )
                    }
                }
                is ComparisonStep.SelectColumns -> {
                    item {
                        ColumnsSelectionStep(
                            sourceColumns = uiState.sourceColumns,
                            selectedSourceCol = uiState.selectedSourceColIndex,
                            targetColumns = uiState.targetColumns,
                            selectedTargetCol = uiState.selectedTargetColIndex,
                            onSelectSourceCol = viewModel::selectSourceColumn,
                            onSelectTargetCol = viewModel::selectTargetColumn,
                            onBack = viewModel::stepBack,
                            onStart = { viewModel.startComparison() }
                        )
                    }
                }
                is ComparisonStep.Running -> {
                    item {
                        ComparisonRunningProgressCard(
                            processed = uiState.progressProcessed,
                            total = uiState.progressTotal,
                            matchesFound = uiState.matchesFound,
                            progress = uiState.progressPercent,
                            onCancel = viewModel::cancelComparison
                        )
                    }
                }
                is ComparisonStep.Results, is ComparisonStep.ProcessResults -> {}
            }
        }
    }

    if (showCancelConfirmDialog) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_cancel_comp_title),
            message = stringResource(R.string.confirm_cancel_comp_msg),
            confirmButtonText = stringResource(R.string.btn_cancel_process),
            dismissButtonText = stringResource(R.string.btn_continue),
            isDestructive = true,
            onConfirm = {
                showCancelConfirmDialog = false
                viewModel.reset()
                onNavigateBack()
            },
            onDismiss = { showCancelConfirmDialog = false }
        )
    }
}

@Composable
private fun SourceSelectionStep(
    workbooks: List<WorkbookEntity>,
    selectedWb: WorkbookEntity?,
    worksheets: List<WorksheetEntity>,
    selectedWs: WorksheetEntity?,
    isImporting: Boolean,
    onPickExcelFile: () -> Unit,
    onLoadDemoFile: () -> Unit,
    onSelectWb: (WorkbookEntity) -> Unit,
    onSelectWs: (WorksheetEntity) -> Unit,
    onProceed: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.comp_step_1_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.comp_step_1_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Import Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickExcelFile,
                    enabled = !isImporting,
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("import_source_excel_btn")
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.comp_import_source_btn), fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onLoadDemoFile,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("load_demo_source_btn")
                ) {
                    Text(stringResource(R.string.comp_demo_source_btn), fontWeight = FontWeight.Medium)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = stringResource(R.string.comp_or_saved_source),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (workbooks.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                ) {
                    Text(
                        text = stringResource(R.string.comp_no_saved_sources),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                workbooks.forEach { wb ->
                    val isSelected = selectedWb?.id == wb.id
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onSelectWb(wb) }
                            .testTag("source_wb_${wb.id}"),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                        ),
                        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, tint = ExcelGreen)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(wb.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("${wb.totalRows} سجل", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (worksheets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.comp_choose_sheet),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                worksheets.forEach { ws ->
                    val isWsSelected = selectedWs?.id == ws.id
                    FilterChip(
                        selected = isWsSelected,
                        onClick = { onSelectWs(ws) },
                        label = { Text("${ws.sheetName} (${ws.rowCount} سجل)") },
                        modifier = Modifier.padding(end = 8.dp, bottom = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onProceed,
                enabled = selectedWs != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("step_source_next"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.btn_next), fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
private fun TargetSelectionStep(
    workbooks: List<WorkbookEntity>,
    selectedWb: WorkbookEntity?,
    worksheets: List<WorksheetEntity>,
    selectedWs: WorksheetEntity?,
    onSelectWb: (WorkbookEntity) -> Unit,
    onSelectWs: (WorksheetEntity) -> Unit,
    onBack: () -> Unit,
    onProceed: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.comp_step_2_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.select_target_workbook),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            workbooks.forEach { wb ->
                val isSelected = selectedWb?.id == wb.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onSelectWb(wb) }
                        .testTag("target_wb_${wb.id}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                    ),
                    border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Dataset, contentDescription = null, tint = MatchPartialBlue)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(wb.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("${wb.totalRows} سجل", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (worksheets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.select_target_sheet),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                worksheets.forEach { ws ->
                    val isWsSelected = selectedWs?.id == ws.id
                    FilterChip(
                        selected = isWsSelected,
                        onClick = { onSelectWs(ws) },
                        label = { Text("${ws.sheetName} (${ws.rowCount} سجل)") },
                        modifier = Modifier.padding(end = 8.dp, bottom = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_back))
                }

                Button(
                    onClick = onProceed,
                    enabled = selectedWs != null,
                    modifier = Modifier
                        .weight(1.5f)
                        .height(50.dp)
                        .testTag("step_target_next"),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnsSelectionStep(
    sourceColumns: List<com.anas.datmatcher.data.database.entity.ColumnEntity>,
    selectedSourceCol: Int?,
    targetColumns: List<com.anas.datmatcher.data.database.entity.ColumnEntity>,
    selectedTargetCol: Int?,
    onSelectSourceCol: (Int) -> Unit,
    onSelectTargetCol: (Int) -> Unit,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.comp_step_3_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.comp_step_3_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Source Name Column
            Text(
                text = stringResource(R.string.source_name_column),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sourceColumns.forEach { col ->
                    val isSelected = selectedSourceCol == col.columnIndex
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectSourceCol(col.columnIndex) },
                        label = { Text(col.columnName) },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Target Name Column
            Text(
                text = stringResource(R.string.target_name_column),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                targetColumns.forEach { col ->
                    val isSelected = selectedTargetCol == col.columnIndex
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectTargetCol(col.columnIndex) },
                        label = { Text(col.columnName) },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_back))
                }

                Button(
                    onClick = onStart,
                    enabled = selectedSourceCol != null && selectedTargetCol != null,
                    modifier = Modifier
                        .weight(1.8f)
                        .height(52.dp)
                        .testTag("run_comparison_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_run_comparison), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ComparisonRunningProgressCard(
    processed: Int,
    total: Int,
    matchesFound: Int,
    progress: Float,
    onCancel: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(64.dp),
                strokeWidth = 6.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.comp_progress_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.comp_progress_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.comp_progress_stats, processed, total),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.comp_matches_found, matchesFound),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MatchFullGreen,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedButton(
                onClick = onCancel,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.btn_cancel))
            }
        }
    }
}

