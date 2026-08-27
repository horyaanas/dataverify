package com.anas.datmatcher.presentation.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anas.datmatcher.R
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.presentation.components.ConfirmDialog
import com.anas.datmatcher.presentation.components.ExportOptionsBottomSheet
import com.anas.datmatcher.presentation.components.ExportSuccessDialog
import com.anas.datmatcher.presentation.components.GlobalRecordDetailDialog
import com.anas.datmatcher.presentation.components.GlobalRecordEditDialog
import com.anas.datmatcher.presentation.components.GlobalSearchResultCard
import com.anas.datmatcher.presentation.components.RenameDialog
import com.anas.datmatcher.presentation.components.SavedComparisonCard
import com.anas.datmatcher.presentation.components.WorkbookCard
import com.anas.datmatcher.presentation.viewmodel.DashboardViewModel
import com.anas.datmatcher.ui.theme.ExcelGreen
import com.anas.datmatcher.ui.theme.TertiaryLight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onNavigateToImport: () -> Unit,
    onNavigateToWorksheet: (worksheetId: Long, rowId: Long?) -> Unit,
    onNavigateToWorkbookSheets: (workbookId: Long) -> Unit,
    onNavigateToSavedComparison: (comparisonId: Long) -> Unit,
    onNavigateToSettings: () -> Unit,
    onExitApp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current

    var renameTargetWb by remember { mutableStateOf<WorkbookEntity?>(null) }
    var deleteTargetWb by remember { mutableStateOf<WorkbookEntity?>(null) }
    var deleteTargetCompId by remember { mutableStateOf<Long?>(null) }
    var showExitAppDialog by remember { mutableStateOf(false) }

    androidx.activity.compose.BackHandler {
        showExitAppDialog = true
    }

    // SAF Create Document launcher for custom export location
    val customExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            viewModel.exportToCustomUri(context, uri)
        }
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(ExcelGreen, ExcelGreen.copy(alpha = 0.85f))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TableChart,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier
                            .testTag("theme_toggle_button")
                            .size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.toggle_theme),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier
                            .testTag("settings_button")
                            .size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Responsive Stat Cards
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModernStatCard(
                            title = stringResource(R.string.stat_workbooks),
                            value = "%,d".format(uiState.totalWorkbooks),
                            icon = Icons.Default.TableChart,
                            accentColor = ExcelGreen,
                            modifier = Modifier.weight(1f)
                        )
                        ModernStatCard(
                            title = stringResource(R.string.stat_total_rows),
                            value = "%,d".format(uiState.totalRows),
                            icon = Icons.Default.Storage,
                            accentColor = TertiaryLight,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Sleek, Instant Real-Time Global Search Bar
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (uiState.searchQuery.isNotBlank()) ExcelGreen else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.isSearching) {
                                CircularProgressIndicator(
                                    color = ExcelGreen,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = if (uiState.searchQuery.isNotBlank()) ExcelGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (uiState.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.global_search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1
                                    )
                                }
                                androidx.compose.foundation.text.BasicTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = viewModel::onSearchQueryChanged,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("global_search_input")
                                )
                            }
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.clearSearch() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "مسح",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // ----------------------------------------------------
                // BRANCH: IF SEARCH QUERY IS ACTIVE -> DISPLAY GLOBAL SEARCH RESULTS
                // ----------------------------------------------------
                if (uiState.searchQuery.isNotBlank()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ExcelGreen)
                                )
                                Text(
                                    text = stringResource(R.string.search_results_header),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ExcelGreen.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = stringResource(R.string.search_results_count, uiState.globalSearchResults.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ExcelGreen,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (uiState.globalSearchResults.isEmpty() && !uiState.isSearching) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("empty_search_card"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SearchOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.search_no_results),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.search_hint_detail),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = uiState.globalSearchResults,
                            key = { "${it.worksheetId}_${it.rowId}" }
                        ) { result ->
                            GlobalSearchResultCard(
                                result = result,
                                searchQuery = uiState.searchQuery,
                                onClick = { viewModel.selectSearchRecord(result) }
                            )
                        }
                    }
                } else {
                    // ----------------------------------------------------
                    // DEFAULT BRANCH: STORED WORKBOOKS & SAVED COMPARISONS
                    // ----------------------------------------------------
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ExcelGreen)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.section_workbooks),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            if (uiState.workbooks.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ExcelGreen.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "${uiState.workbooks.size} ملف",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ExcelGreen,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Workbooks List / Empty State
                    if (uiState.workbooks.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("empty_workbooks_card"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .background(ExcelGreen.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TableChart,
                                            contentDescription = null,
                                            tint = ExcelGreen,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(R.string.empty_workbooks_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.empty_workbooks_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = onNavigateToImport,
                                            colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.testTag("empty_state_import_btn")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.import_excel_fab), fontWeight = FontWeight.Bold)
                                        }

                                        OutlinedButton(
                                            onClick = { viewModel.loadSampleData() },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.testTag("empty_state_sample_btn")
                                        ) {
                                            Text(stringResource(R.string.sample_data_badge), fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(uiState.workbooks, key = { it.id }) { wb ->
                            WorkbookCard(
                                workbook = wb,
                                onClick = { onNavigateToWorkbookSheets(wb.id) },
                                onRename = { renameTargetWb = wb },
                                onExport = { viewModel.openExportWorkbook(wb) },
                                onDelete = { deleteTargetWb = wb }
                            )
                        }
                    }

                    // Saved Comparisons Section
                    if (uiState.savedComparisons.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.section_saved_comparisons),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "${uiState.savedComparisons.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        items(uiState.savedComparisons, key = { it.id }) { comp ->
                            SavedComparisonCard(
                                comparison = comp,
                                onClick = { onNavigateToSavedComparison(comp.id) },
                                onDelete = { deleteTargetCompId = comp.id }
                            )
                        }
                    }
                }

                // Extra bottom spacer
                item {
                    Spacer(modifier = Modifier.height(36.dp))
                }
            }

            if (uiState.isLoading) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black.copy(alpha = 0.25f)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(color = ExcelGreen, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(stringResource(R.string.loading_processing), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }

    // ----------------------------------------------------
    // DIALOGS & BOTTOM SHEETS
    // ----------------------------------------------------

    // 1. Global Search Record Details Dialog
    uiState.selectedSearchRecord?.let { record ->
        GlobalRecordDetailDialog(
            record = record,
            onDismiss = { viewModel.dismissSearchRecord() },
            onNavigateToWorksheet = { wsId ->
                viewModel.dismissSearchRecord()
                onNavigateToWorksheet(wsId, record.rowId)
            },
            onEditRecord = {
                viewModel.startEditingRecord(record)
            }
        )
    }

    // 2. Global Search Record In-Place Edit Dialog
    uiState.editingRecord?.let { record ->
        GlobalRecordEditDialog(
            record = record,
            fieldValues = uiState.editingFieldValues,
            onFieldValueChange = { colIdx, value ->
                viewModel.updateEditingFieldValue(colIdx, value)
            },
            onSave = { viewModel.saveEditingRecord() },
            onDismiss = { viewModel.cancelEditingRecord() }
        )
    }

    // 3. Export Options Bottom Sheet (for Multi-Sheet Workbook Export from Card)
    if (uiState.showExportOptions && uiState.exportTargetWorkbook != null) {
        val wb = uiState.exportTargetWorkbook!!
        ExportOptionsBottomSheet(
            onDismiss = { viewModel.dismissExportOptions() },
            onExportToDownloads = { viewModel.exportToDownloads(context) },
            onExportToCustomLocation = {
                viewModel.dismissExportOptions()
                val safeName = "${wb.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")}.xlsx"
                customExportLauncher.launch(safeName)
            },
            onExportAndShare = { viewModel.exportAndShare(context) }
        )
    }

    // 5. Rename Dialog
    renameTargetWb?.let { wb ->
        RenameDialog(
            initialName = wb.name,
            onConfirm = { newName ->
                viewModel.renameWorkbook(wb.id, newName)
                renameTargetWb = null
            },
            onDismiss = { renameTargetWb = null }
        )
    }

    // 6. Delete Workbook Confirmation
    deleteTargetWb?.let { wb ->
        ConfirmDialog(
            title = stringResource(R.string.confirm_delete_title),
            message = stringResource(R.string.delete_wb_confirm_msg, wb.name, wb.totalRows),
            onConfirm = {
                viewModel.deleteWorkbook(wb.id)
                deleteTargetWb = null
            },
            onDismiss = { deleteTargetWb = null }
        )
    }

    // 7. Delete Comparison Confirmation
    deleteTargetCompId?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.confirm_delete_title),
            message = stringResource(R.string.confirm_delete_comp_msg),
            onConfirm = {
                viewModel.deleteSavedComparison(id)
                deleteTargetCompId = null
            },
            onDismiss = { deleteTargetCompId = null }
        )
    }

    // 8. Exit App Confirmation Dialog
    if (showExitAppDialog) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_exit_app_title),
            message = stringResource(R.string.confirm_exit_app_msg),
            confirmButtonText = stringResource(R.string.btn_exit),
            dismissButtonText = stringResource(R.string.btn_stay),
            isDestructive = true,
            onConfirm = {
                showExitAppDialog = false
                onExitApp()
                val act = context.findActivity() ?: (context as? Activity)
                act?.finishAffinity()
            },
            onDismiss = { showExitAppDialog = false }
        )
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
private fun ModernStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

