package com.anas.datmatcher.presentation.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.FileDownload
import com.anas.datmatcher.R
import com.anas.datmatcher.core.util.DateUtils
import com.anas.datmatcher.data.repository.GlobalSearchResultItem
import com.anas.datmatcher.presentation.components.ConfirmDialog
import com.anas.datmatcher.presentation.components.ExportOptionsBottomSheet
import com.anas.datmatcher.presentation.components.ExportSuccessDialog
import com.anas.datmatcher.presentation.components.GlobalRecordDetailDialog
import com.anas.datmatcher.presentation.components.GlobalSearchResultCard
import com.anas.datmatcher.presentation.viewmodel.DataGridViewModel
import com.anas.datmatcher.ui.theme.ExcelGreen
import com.anas.datmatcher.ui.theme.TraditionalArabicFontFamily
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataGridScreen(
    worksheetId: Long,
    targetRowId: Long? = null,
    viewModel: DataGridViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSearchRow by remember { mutableStateOf(false) }
    var searchViewMode by remember { mutableStateOf(0) } // 0 = Cards, 1 = Table
    var selectedRecordDetail by remember { mutableStateOf<GlobalSearchResultItem?>(null) }

    val lazyListState = rememberLazyListState()

    // Handle system back navigation
    BackHandler {
        onNavigateBack()
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportToCustomUri(context, uri)
        }
    }

    LaunchedEffect(worksheetId, targetRowId) {
        viewModel.loadWorksheet(worksheetId, targetRowId)
    }

    // Auto-scroll to target row when loaded
    LaunchedEffect(uiState.scrollToRowIndex) {
        uiState.scrollToRowIndex?.let { targetIdx ->
            if (targetIdx in uiState.rows.indices) {
                scope.launch {
                    lazyListState.animateScrollToItem(targetIdx)
                }
                viewModel.clearScrollToTarget()
            }
        }
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val horizontalScrollState = rememberScrollState()

    // Dynamic scalable font sizes and dimensions using Traditional Arabic for grid text
    val currentZoom = uiState.zoomLevel
    val headerFontSize = (uiState.baseFontSize * currentZoom * 1.05f).coerceIn(10.5f, 24f).sp
    val bodyFontSize = (uiState.baseFontSize * currentZoom).coerceIn(10f, 22f).sp
    val cellVerticalPadding = (4.dp * currentZoom).coerceIn(2.dp, 10.dp)
    val checkboxColWidth = (44.dp * currentZoom).coerceIn(36.dp, 60.dp)
    val indexColWidth = (42.dp * currentZoom).coerceIn(34.dp, 60.dp)
    val actionsColWidth = (88.dp * currentZoom).coerceIn(72.dp, 120.dp)

    // Fast vertical scroll indicator
    val isScrolling by remember { derivedStateOf { lazyListState.isScrollInProgress } }
    val firstVisibleIndex by remember { derivedStateOf { lazyListState.firstVisibleItemIndex } }
    var listHeightPx by remember { mutableFloatStateOf(1f) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column(
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = uiState.worksheet?.sheetName ?: stringResource(R.string.grid_title_suffix),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.rows.size} / ${uiState.totalRowCount} سجل",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSearchRow = !showSearchRow }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.search_in_sheet),
                            tint = if (showSearchRow || uiState.searchQuery.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = viewModel::zoomOut) {
                        Text("A-", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                    IconButton(onClick = viewModel::zoomIn) {
                        Text("A+", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                    IconButton(onClick = viewModel::openExportOptionsDialog) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = stringResource(R.string.btn_export_sheet)
                        )
                    }
                    IconButton(onClick = viewModel::openAddRowDialog) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.btn_add_row)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            if (uiState.selectedRowIds.isNotEmpty()) {
                FloatingActionButton(
                    onClick = viewModel::confirmDeleteSelected,
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_delete_selected, uiState.selectedRowIds.size))
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Real-Time Sheet Search Bar
            AnimatedVisibility(
                visible = showSearchRow,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::onSearchQueryChanged,
                            placeholder = { Text(stringResource(R.string.search_in_sheet)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.close))
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sheet_search_input"),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )

                        if (uiState.searchQuery.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.grid_search_matches_count, uiState.rows.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = searchViewMode == 0,
                                        onClick = { searchViewMode = 0 },
                                        label = { Text(stringResource(R.string.grid_view_mode_cards), style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = { Icon(Icons.Default.ViewAgenda, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                    FilterChip(
                                        selected = searchViewMode == 1,
                                        onClick = { searchViewMode = 1 },
                                        label = { Text(stringResource(R.string.grid_view_mode_table), style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = { Icon(Icons.Default.ViewWeek, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ExcelGreen)
                }
            } else if (uiState.searchQuery.isNotEmpty() && searchViewMode == 0) {
                // Search Result Cards View inside the Worksheet
                if (uiState.rows.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.SearchOff,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.search_no_results),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.search_hint_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(uiState.rows, key = { _, row -> row.id }) { _, row ->
                            val json = remember(row.rowDataJson) {
                                try { JSONObject(row.rowDataJson) } catch (_: Exception) { JSONObject() }
                            }
                            val cellPairs = remember(json, uiState.columns) {
                                uiState.columns.map { col ->
                                    col.columnName to json.optString(col.columnIndex.toString(), "")
                                }
                            }
                            val primaryVal = remember(cellPairs, row.rowIndex) {
                                cellPairs.firstOrNull { it.second.isNotBlank() }?.let { "${it.first}: ${it.second}" }
                                    ?: "سجل #${row.rowIndex}"
                            }
                            val secondVal = remember(cellPairs) {
                                cellPairs.drop(1).firstOrNull { it.second.isNotBlank() }?.let { "${it.first}: ${it.second}" } ?: ""
                            }
                            val allSummary = remember(cellPairs) {
                                cellPairs.filter { it.second.isNotBlank() }.joinToString(" • ") { "${it.first}: ${it.second}" }
                            }

                            val searchItem = remember(row, cellPairs, primaryVal, secondVal, allSummary, uiState.worksheet, uiState.columns) {
                                GlobalSearchResultItem(
                                    rowId = row.id,
                                    worksheetId = uiState.worksheet?.id ?: 0L,
                                    rowIndex = row.rowIndex,
                                    workbookId = uiState.worksheet?.workbookId ?: 0L,
                                    workbookName = "",
                                    sheetName = uiState.worksheet?.sheetName ?: "",
                                    rowDataJson = row.rowDataJson,
                                    columns = uiState.columns,
                                    cells = cellPairs,
                                    primaryTitle = primaryVal,
                                    secondarySubtitle = secondVal,
                                    allValuesSummary = allSummary
                                )
                            }

                            GlobalSearchResultCard(
                                result = searchItem,
                                searchQuery = uiState.searchQuery,
                                onClick = {
                                    selectedRecordDetail = searchItem
                                }
                            )
                        }
                    }
                }
            } else {
                // Main Virtualized Data Grid Box with Smooth Multi-Touch Pinch-to-Zoom Gesture
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoomChange, _ ->
                                if (zoomChange != 1.0f) {
                                    val smoothFactor = 1.0f + (zoomChange - 1.0f) * 0.7f
                                    viewModel.onPinchZoom(smoothFactor)
                                }
                            }
                        }
                        .onSizeChanged { listHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                ) {
                    // Main Grid Content with Horizontal Scroll
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(horizontalScrollState)
                    ) {
                        Column {
                            val headerBorderModifier = if (uiState.showGridLines) {
                                Modifier.border(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                            } else {
                                Modifier
                            }

                            // Table Header Row with Clean Borders
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .then(headerBorderModifier)
                                    .padding(vertical = cellVerticalPadding),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val cellBorderModifier = if (uiState.showGridLines) {
                                    Modifier.border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                } else {
                                    Modifier
                                }

                                // Select All Checkbox Cell
                                Box(
                                    modifier = Modifier
                                        .width(checkboxColWidth)
                                        .then(cellBorderModifier)
                                        .padding(vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Checkbox(
                                        checked = uiState.isSelectAll,
                                        onCheckedChange = { viewModel.toggleSelectAll() }
                                    )
                                }

                                // Row Index Column Header Cell
                                Box(
                                    modifier = Modifier
                                        .width(indexColWidth)
                                        .then(cellBorderModifier)
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "#",
                                        fontFamily = TraditionalArabicFontFamily,
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = headerFontSize),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }

                                // Dynamic Worksheet Columns with Content-Based Scaled Widths and Borders
                                uiState.columns.forEach { col ->
                                    val isSorted = uiState.sortColumnIndex == col.columnIndex
                                    val baseColWidth = uiState.columnWidths[col.columnIndex] ?: 130
                                    val finalColWidth = (baseColWidth.dp * currentZoom).coerceIn(60.dp, 480.dp)

                                    Box(
                                        modifier = Modifier
                                            .width(finalColWidth)
                                            .then(cellBorderModifier)
                                            .clickable { viewModel.onSortColumn(col.columnIndex) }
                                            .padding(horizontal = (6.dp * currentZoom).coerceAtLeast(3.dp), vertical = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = col.columnName,
                                                fontFamily = TraditionalArabicFontFamily,
                                                style = MaterialTheme.typography.labelMedium.copy(fontSize = headerFontSize),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSorted) {
                                                Icon(
                                                    imageVector = if (uiState.sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size((14.dp * currentZoom).coerceIn(12.dp, 20.dp))
                                                )
                                            }
                                        }
                                    }
                                }

                                // Actions Header Cell
                                Box(
                                    modifier = Modifier
                                        .width(actionsColWidth)
                                        .then(cellBorderModifier)
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.actions_header),
                                        fontFamily = TraditionalArabicFontFamily,
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = headerFontSize),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            // Paged Rows LazyColumn with Table Gridlines
                            LazyColumn(
                                state = lazyListState,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(uiState.rows, key = { _, item -> item.id }) { index, row ->
                                    val isSelected = uiState.selectedRowIds.contains(row.id)
                                    val isTargetHighlighted = uiState.highlightedRowId == row.id

                                    val rowBg = when {
                                        isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        isTargetHighlighted -> Color(0xFFFFD54F).copy(alpha = 0.35f)
                                        index % 2 == 0 -> MaterialTheme.colorScheme.surface
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                    }

                                    val rowBorderModifier = if (isTargetHighlighted) {
                                        Modifier.border(1.dp, Color(0xFFE65100))
                                    } else {
                                        Modifier
                                    }

                                    val cellBorderModifier = Modifier

                                    val json = remember(row.rowDataJson) { JSONObject(row.rowDataJson) }

                                    Row(
                                        modifier = Modifier
                                            .background(rowBg)
                                            .then(rowBorderModifier)
                                            .padding(vertical = cellVerticalPadding),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Row Select Checkbox Cell
                                        Box(
                                            modifier = Modifier
                                                .width(checkboxColWidth)
                                                .then(cellBorderModifier)
                                                .padding(vertical = 1.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = { viewModel.toggleRowSelection(row.id) }
                                            )
                                        }

                                        // Row Index Cell
                                        Box(
                                            modifier = Modifier
                                                .width(indexColWidth)
                                                .then(cellBorderModifier)
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                fontFamily = TraditionalArabicFontFamily,
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = bodyFontSize),
                                                color = if (isTargetHighlighted) Color(0xFFE65100) else MaterialTheme.colorScheme.outline,
                                                fontWeight = if (isTargetHighlighted) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = TextAlign.Center
                                            )
                                        }

                                        // Data Cells with Table Gridline Box and Traditional Arabic Font
                                        uiState.columns.forEach { col ->
                                            val cellVal = json.optString(col.columnIndex.toString(), "")
                                            val formattedVal = DateUtils.normalizeDateString(cellVal, col.columnName)
                                            val baseColWidth = uiState.columnWidths[col.columnIndex] ?: 130
                                            val finalColWidth = (baseColWidth.dp * currentZoom).coerceIn(60.dp, 480.dp)

                                            Box(
                                                modifier = Modifier
                                                    .width(finalColWidth)
                                                    .then(cellBorderModifier)
                                                    .padding(horizontal = (6.dp * currentZoom).coerceAtLeast(3.dp), vertical = 2.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                Text(
                                                    text = formattedVal,
                                                    fontFamily = TraditionalArabicFontFamily,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = bodyFontSize),
                                                    fontWeight = if (isTargetHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        // Action buttons Cell (Edit / Delete)
                                        Box(
                                            modifier = Modifier
                                                .width(actionsColWidth)
                                                .then(cellBorderModifier)
                                                .padding(horizontal = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = { viewModel.openEditRowDialog(row) },
                                                    modifier = Modifier.size((30.dp * currentZoom).coerceIn(24.dp, 38.dp))
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = stringResource(R.string.btn_edit_row),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size((16.dp * currentZoom).coerceIn(13.dp, 20.dp))
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.confirmDeleteRow(row.id) },
                                                    modifier = Modifier.size((30.dp * currentZoom).coerceIn(24.dp, 38.dp))
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = stringResource(R.string.btn_delete_row),
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size((16.dp * currentZoom).coerceIn(13.dp, 20.dp))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Load More Footer
                                if (uiState.rows.size < uiState.totalRowCount) {
                                    item {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.grid_showing_rows, uiState.rows.size, uiState.totalRowCount),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )

                                                if (uiState.isLoadingMore) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(20.dp),
                                                            strokeWidth = 2.dp,
                                                            color = ExcelGreen
                                                        )
                                                        Text(stringResource(R.string.grid_loading_more), style = MaterialTheme.typography.bodySmall)
                                                    }
                                                } else {
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Button(
                                                            onClick = viewModel::loadMoreRows,
                                                            colors = ButtonDefaults.buttonColors(containerColor = ExcelGreen),
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier.testTag("btn_load_more_500")
                                                        ) {
                                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(stringResource(R.string.grid_load_500))
                                                        }

                                                        val remaining = uiState.totalRowCount - uiState.rows.size
                                                        OutlinedButton(
                                                            onClick = viewModel::loadAllRemainingRows,
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier.testTag("btn_load_all_remaining")
                                                        ) {
                                                            Text(stringResource(R.string.grid_load_all, remaining))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating Vertical Fast-Scrollbar
                    if (uiState.rows.size > 15 && isScrolling) {
                        val total = uiState.rows.size.coerceAtLeast(1)
                        val scrollRatio = (firstVisibleIndex.toFloat() / total.toFloat()).coerceIn(0f, 1f)

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp)
                                .fillMaxHeight(0.85f)
                                .width(36.dp)
                                .pointerInput(total) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val y = change.position.y
                                        val ratio = (y / listHeightPx).coerceIn(0f, 1f)
                                        val target = (ratio * total).toInt().coerceIn(0, total - 1)
                                        scope.launch {
                                            lazyListState.scrollToItem(target)
                                        }
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))
                            )

                            val thumbOffset = (scrollRatio * (listHeightPx * 0.75f)).coerceAtLeast(0f)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ExcelGreen,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset { IntOffset(0, thumbOffset.toInt()) }
                            ) {
                                Text(
                                    text = "${firstVisibleIndex + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dynamic Edit / Add Row Form Dialog
    if (uiState.isEditingRow) {
        AlertDialog(
            onDismissRequest = viewModel::closeEditDialog,
            title = {
                Text(
                    text = if (uiState.editingRowId <= 0) stringResource(R.string.row_form_title_add) else stringResource(R.string.btn_edit_row),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.columns.size) { idx ->
                        val col = uiState.columns[idx]
                        val value = uiState.editingRowValues[col.columnIndex] ?: ""
                        OutlinedTextField(
                            value = value,
                            onValueChange = { viewModel.onCellValueChanged(col.columnIndex, it) },
                            label = { Text(col.columnName) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = viewModel::saveRow) {
                    Text(stringResource(R.string.save_changes))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::closeEditDialog) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // Confirm Delete Dialog
    if (uiState.showDeleteConfirmDialog) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_delete_title),
            message = stringResource(R.string.confirm_delete_msg),
            onConfirm = viewModel::executeDelete,
            onDismiss = viewModel::dismissDeleteDialog
        )
    }

    // Export Options Bottom Sheet with Selected Rows indicator
    if (uiState.showExportOptionsDialog) {
        ExportOptionsBottomSheet(
            selectedRowsCount = uiState.selectedRowIds.size,
            onDismiss = viewModel::dismissExportOptionsDialog,
            onExportToDownloads = {
                viewModel.exportToDownloads(context)
            },
            onExportToCustomLocation = {
                val wsName = uiState.worksheet?.sheetName ?: "Worksheet"
                val suffix = if (uiState.selectedRowIds.isNotEmpty()) "_selected_${uiState.selectedRowIds.size}" else ""
                createDocumentLauncher.launch("Export_${wsName}${suffix}_${System.currentTimeMillis()}.xlsx")
            },
            onExportAndShare = {
                viewModel.exportAndShare(context)
            }
        )
    }

    // Export Success Dialog
    uiState.exportResultDialog?.let { result ->
        ExportSuccessDialog(
            exportResult = result,
            onDismiss = viewModel::dismissExportResultDialog
        )
    }

    // Record Detail Dialog from Search Cards
    selectedRecordDetail?.let { record ->
        GlobalRecordDetailDialog(
            record = record,
            onDismiss = { selectedRecordDetail = null },
            onNavigateToWorksheet = {
                selectedRecordDetail = null
                searchViewMode = 1 // Switch to table view
                val indexInRows = uiState.rows.indexOfFirst { it.id == record.rowId }
                if (indexInRows >= 0) {
                    scope.launch {
                        lazyListState.animateScrollToItem(indexInRows)
                    }
                }
            },
            onEditRecord = {
                val rowToEdit = uiState.rows.find { it.id == record.rowId }
                selectedRecordDetail = null
                if (rowToEdit != null) {
                    viewModel.openEditRowDialog(rowToEdit)
                }
            }
        )
    }
}

