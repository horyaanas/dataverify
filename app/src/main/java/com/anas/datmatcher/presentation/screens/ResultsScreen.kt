package com.anas.datmatcher.presentation.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anas.datmatcher.R
import com.anas.datmatcher.matching.model.MatchClassification
import com.anas.datmatcher.matching.model.NameMatchResult
import com.anas.datmatcher.presentation.components.DataGridViewComponent
import com.anas.datmatcher.presentation.components.ExportOptionsBottomSheet
import com.anas.datmatcher.presentation.components.ExportSuccessDialog
import com.anas.datmatcher.presentation.components.VisualTokenDiffView
import com.anas.datmatcher.presentation.viewmodel.ComparisonViewModel
import com.anas.datmatcher.ui.theme.MatchAmbiguousOrange
import com.anas.datmatcher.ui.theme.MatchFullGreen
import com.anas.datmatcher.ui.theme.MatchPartialBlue
import com.anas.datmatcher.ui.theme.MatchUnmatchedRed

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ResultsScreen(
    viewModel: ComparisonViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToProcessResults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportRawResultsToCustomUri(context, uri)
        }
    }

    androidx.activity.compose.BackHandler {
        onNavigateBack()
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val total = uiState.rawResults.size
    val fullCount = uiState.rawResults.count { it.matchClassification == MatchClassification.FULL_MATCH }
    val partialCount = uiState.rawResults.count { it.matchClassification == MatchClassification.PARTIAL_MATCH || it.matchClassification == MatchClassification.STRONG_MATCH }
    val unmatchedCount = uiState.rawResults.count { it.matchClassification == MatchClassification.UNMATCHED }
    val ambCount = uiState.rawResults.count { it.matchClassification == MatchClassification.AMBIGUOUS_MATCH }

    // Grid representation of filtered results
    val gridHeaders = listOf(
        "اسم المصدر",
        "نوع المطابقة",
        "الاسم المطابق في القاعدة",
        "النسبة %",
        "درجة التدقيق"
    )

    val gridRows = uiState.filteredResults.map { item ->
        listOf(
            item.sourceRawName,
            item.matchClassification.titleAr,
            item.matchedRawName ?: "لا يوجد تطابق",
            "${(item.score * 100).toInt()}%",
            item.matchLevelDescription
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.results_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.goToProcessResults()
                            onNavigateToProcessResults()
                        }
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = stringResource(R.string.process_results_title))
                    }
                    IconButton(onClick = viewModel::openExportOptionsDialog) {
                        Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.action_export))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Stats Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.results_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryStatBox(
                                label = stringResource(R.string.res_total_source),
                                value = "$total",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatBox(
                                label = stringResource(R.string.res_full_matches),
                                value = "$fullCount",
                                color = MatchFullGreen,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatBox(
                                label = stringResource(R.string.res_partial_matches),
                                value = "$partialCount",
                                color = MatchPartialBlue,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatBox(
                                label = stringResource(R.string.res_unmatched),
                                value = "$unmatchedCount",
                                color = MatchUnmatchedRed,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatBox(
                                label = stringResource(R.string.res_ambiguous),
                                value = "$ambCount",
                                color = MatchAmbiguousOrange,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Filter Chips
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedFilter == null,
                        onClick = { viewModel.onResultsFilterChanged(null) },
                        label = { Text(stringResource(R.string.filter_all, total)) }
                    )
                    FilterChip(
                        selected = uiState.selectedFilter == MatchClassification.FULL_MATCH,
                        onClick = { viewModel.onResultsFilterChanged(MatchClassification.FULL_MATCH) },
                        label = { Text(stringResource(R.string.filter_full, fullCount)) }
                    )
                    FilterChip(
                        selected = uiState.selectedFilter == MatchClassification.PARTIAL_MATCH,
                        onClick = { viewModel.onResultsFilterChanged(MatchClassification.PARTIAL_MATCH) },
                        label = { Text(stringResource(R.string.filter_partial, partialCount)) }
                    )
                    FilterChip(
                        selected = uiState.selectedFilter == MatchClassification.UNMATCHED,
                        onClick = { viewModel.onResultsFilterChanged(MatchClassification.UNMATCHED) },
                        label = { Text(stringResource(R.string.filter_unmatched, unmatchedCount)) }
                    )
                    FilterChip(
                        selected = uiState.selectedFilter == MatchClassification.AMBIGUOUS_MATCH,
                        onClick = { viewModel.onResultsFilterChanged(MatchClassification.AMBIGUOUS_MATCH) },
                        label = { Text(stringResource(R.string.filter_ambiguous, ambCount)) }
                    )
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = uiState.resultsSearchQuery,
                    onValueChange = { viewModel.onResultsSearchChanged(it) },
                    placeholder = { Text(stringResource(R.string.search_in_results)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.resultsSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onResultsSearchChanged("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "مسح")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("results_search_field"),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
            }

            // Results Data Grid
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
                                text = "جدول نتائج المقارنة (Data Grid)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${uiState.filteredResults.size} سجل (اضغط على أي صف للتفاصيل)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        DataGridViewComponent(
                            columns = gridHeaders,
                            rows = gridRows,
                            highlightBadgeColumnIndex = 1, // "نوع المطابقة"
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp),
                            onRowClick = { index, _ ->
                                val selectedResult = uiState.filteredResults.getOrNull(index)
                                if (selectedResult != null) {
                                    viewModel.openResultDetail(selectedResult)
                                }
                            }
                        )
                    }
                }
            }

            // Process & Customize Output Action Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "نافذة معالجة النتائج وتخصيص التصدير",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "تحديد أعمدة المصدر والقاعدة المراد حفظها وتصديرها مع معاينة حية وتصدير إلى Excel.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                viewModel.goToProcessResults()
                                onNavigateToProcessResults()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_go_to_process_results"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("فتح نافذة معالجة وتخصيص النتائج", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Detail Dialog with Token Diff Analysis
    uiState.selectedResultDetail?.let { detail ->
        ResultDetailDialog(
            result = detail,
            onDismiss = viewModel::closeResultDetail
        )
    }

    // Export Options Bottom Sheet
    if (uiState.showExportOptionsDialog) {
        ExportOptionsBottomSheet(
            onDismiss = viewModel::dismissExportOptionsDialog,
            onExportToDownloads = {
                viewModel.exportRawResultsToDownloads(context)
            },
            onExportToCustomLocation = {
                val cleanTitle = "نتائج_المقارنة_الشاملة"
                createDocumentLauncher.launch("${cleanTitle}_${System.currentTimeMillis()}.xlsx")
            },
            onExportAndShare = {
                viewModel.exportRawResultsAndShare(context)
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
}

@Composable
private fun SummaryStatBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.1f)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ResultDetailDialog(
    result: NameMatchResult,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.result_detail_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = stringResource(R.string.result_source_name_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = result.sourceRawName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Text(
                        text = stringResource(R.string.result_matched_name_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = result.matchedRawName ?: stringResource(R.string.result_no_match_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (result.matchedRawName != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.result_match_type_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(result.matchClassification.titleAr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.result_score_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${(result.score * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (result.tokenDetails.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.result_token_analysis_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        VisualTokenDiffView(tokens = result.tokenDetails)
                    }
                }

                // Display alternative candidates if available
                if (result.alternativeCandidates.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.result_alternatives_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                result.alternativeCandidates.forEachIndexed { altIdx, alt ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${altIdx + 1}. ${alt.targetRawName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${(alt.score * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // If source row data has more columns
                result.sourceRowData?.let { srcData ->
                    if (srcData.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.result_full_record_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    srcData.forEach { (colIdx, valStr) ->
                                        Text(
                                            text = stringResource(R.string.col_num_label, colIdx, com.anas.datmatcher.core.util.DateUtils.normalizeDateString(valStr)),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.btn_ok))
            }
        }
    )
}

