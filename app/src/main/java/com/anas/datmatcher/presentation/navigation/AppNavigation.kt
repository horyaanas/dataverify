package com.anas.datmatcher.presentation.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.anas.datmatcher.presentation.viewmodel.ComparisonStep
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.anas.datmatcher.R
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import com.anas.datmatcher.data.repository.WorkbookRepository
import com.anas.datmatcher.presentation.components.WorksheetSelectionDialog
import com.anas.datmatcher.presentation.screens.ComparisonScreen
import com.anas.datmatcher.presentation.screens.DataGridScreen
import com.anas.datmatcher.presentation.screens.DashboardScreen
import com.anas.datmatcher.presentation.screens.ImportWizardScreen
import com.anas.datmatcher.presentation.screens.ProcessResultsScreen
import com.anas.datmatcher.presentation.screens.ResultsScreen
import com.anas.datmatcher.presentation.screens.SettingsScreen
import com.anas.datmatcher.presentation.viewmodel.AppThemeMode
import com.anas.datmatcher.presentation.viewmodel.ComparisonViewModel
import com.anas.datmatcher.presentation.viewmodel.DataGridViewModel
import com.anas.datmatcher.presentation.viewmodel.DashboardViewModel
import com.anas.datmatcher.presentation.viewmodel.ImportViewModel
import com.anas.datmatcher.presentation.viewmodel.SettingsViewModel
import com.anas.datmatcher.ui.theme.ExcelGreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed class Screen(val route: String, val titleRes: Int, val icon: ImageVector) {
    object Dashboard : Screen("dashboard", R.string.nav_dashboard, Icons.Default.Home)
    object Comparison : Screen("comparison", R.string.nav_comparison, Icons.AutoMirrored.Filled.CompareArrows)
    object Settings : Screen("settings", R.string.nav_settings, Icons.Default.Settings)

    // Sub-screens
    object ImportWizard : Screen("import_wizard", R.string.import_wizard_title, Icons.Default.TableChart)
    object DataGrid : Screen("data_grid/{worksheetId}?rowId={rowId}", R.string.grid_title_suffix, Icons.Default.TableChart) {
        fun createRoute(worksheetId: Long, rowId: Long? = null): String {
            return if (rowId != null && rowId > 0) {
                "data_grid/$worksheetId?rowId=$rowId"
            } else {
                "data_grid/$worksheetId?rowId=0"
            }
        }
    }
    object Results : Screen("results", R.string.results_title, Icons.AutoMirrored.Filled.CompareArrows)
    object ProcessResults : Screen("process_results", R.string.results_title, Icons.AutoMirrored.Filled.CompareArrows)
}

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    dashboardViewModel: DashboardViewModel,
    importViewModel: ImportViewModel,
    dataGridViewModel: DataGridViewModel,
    comparisonViewModel: ComparisonViewModel,
    settingsViewModel: SettingsViewModel,
    workbookRepository: WorkbookRepository,
    isDarkTheme: Boolean,
    onExitApp: () -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val comparisonUiState by comparisonViewModel.uiState.collectAsState()
    val isComparisonRunning = comparisonUiState.isRunning || comparisonUiState.currentStep is ComparisonStep.Running
    val mainRoutes = listOf(Screen.Dashboard.route, Screen.Comparison.route)
    val showBottomBar = (currentRoute in mainRoutes) && !isComparisonRunning

    var sheetPickerDialogWorksheets by remember { mutableStateOf<List<WorksheetEntity>?>(null) }
    var sheetPickerDialogWbName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    viewModel = dashboardViewModel,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { settingsViewModel.toggleThemeQuick() },
                    onNavigateToImport = {
                        importViewModel.resetWizard()
                        navController.navigate(Screen.ImportWizard.route)
                    },
                    onNavigateToWorksheet = { wsId, targetRowId ->
                        navController.navigate(Screen.DataGrid.createRoute(wsId, targetRowId))
                    },
                    onNavigateToWorkbookSheets = { wbId ->
                        scope.launch {
                            val sheets = workbookRepository.getWorksheets(wbId).first()
                            val wb = workbookRepository.getWorkbook(wbId)
                            if (sheets.size == 1) {
                                navController.navigate(Screen.DataGrid.createRoute(sheets.first().id))
                            } else if (sheets.isNotEmpty()) {
                                sheetPickerDialogWbName = wb?.name ?: ""
                                sheetPickerDialogWorksheets = sheets
                            }
                        }
                    },
                    onNavigateToSavedComparison = { compId ->
                        comparisonViewModel.loadSavedComparison(compId)
                        navController.navigate(Screen.Results.route)
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    },
                    onExitApp = onExitApp
                )
            }

            composable(Screen.ImportWizard.route) {
                ImportWizardScreen(
                    viewModel = importViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onImportSuccess = { wbId ->
                        scope.launch {
                            val sheets = workbookRepository.getWorksheets(wbId).first()
                            if (sheets.isNotEmpty()) {
                                navController.navigate(Screen.DataGrid.createRoute(sheets.first().id)) {
                                    popUpTo(Screen.Dashboard.route)
                                }
                            } else {
                                navController.popBackStack()
                            }
                        }
                    }
                )
            }

            composable(
                route = Screen.DataGrid.route,
                arguments = listOf(
                    navArgument("worksheetId") { type = NavType.LongType },
                    navArgument("rowId") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                )
            ) { backStackEntry ->
                val wsId = backStackEntry.arguments?.getLong("worksheetId") ?: 0L
                val rowId = backStackEntry.arguments?.getLong("rowId") ?: 0L
                DataGridScreen(
                    worksheetId = wsId,
                    targetRowId = if (rowId > 0) rowId else null,
                    viewModel = dataGridViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Comparison.route) {
                ComparisonScreen(
                    viewModel = comparisonViewModel,
                    onNavigateBack = {
                        comparisonViewModel.resetToStart()
                        navController.popBackStack()
                    },
                    onNavigateToResults = {
                        navController.navigate(Screen.Results.route)
                    },
                    onNavigateToProcessResults = {
                        navController.navigate(Screen.ProcessResults.route)
                    }
                )
            }

            composable(Screen.Results.route) {
                ResultsScreen(
                    viewModel = comparisonViewModel,
                    onNavigateBack = {
                        comparisonViewModel.resetToStart()
                        navController.popBackStack(Screen.Comparison.route, inclusive = true)
                        navController.navigate(Screen.Dashboard.route) {
                            popUpTo(Screen.Dashboard.route) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToProcessResults = {
                        navController.navigate(Screen.ProcessResults.route)
                    }
                )
            }

            composable(Screen.ProcessResults.route) {
                ProcessResultsScreen(
                    viewModel = comparisonViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToHome = {
                        comparisonViewModel.resetToStart()
                        navController.navigate(Screen.Dashboard.route) {
                            popUpTo(Screen.Dashboard.route) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }

        AnimatedVisibility(
            visible = showBottomBar,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            CustomFloatingCenterBottomBar(
                currentRoute = currentRoute,
                onNavigateToDashboard = {
                    if (currentRoute != Screen.Dashboard.route) {
                        navController.navigate(Screen.Dashboard.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                onNavigateToImport = {
                    importViewModel.resetWizard()
                    navController.navigate(Screen.ImportWizard.route)
                },
                onNavigateToComparison = {
                    comparisonViewModel.resetToStart()
                    if (currentRoute != Screen.Comparison.route) {
                        navController.navigate(Screen.Comparison.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        }
    }

    sheetPickerDialogWorksheets?.let { sheets ->
        WorksheetSelectionDialog(
            workbookName = sheetPickerDialogWbName,
            worksheets = sheets,
            onSelectSheet = { ws ->
                sheetPickerDialogWorksheets = null
                navController.navigate(Screen.DataGrid.createRoute(ws.id))
            },
            onDismiss = { sheetPickerDialogWorksheets = null }
        )
    }
}

/**
 * Custom Floating Center Bottom Navigation Bar
 * Features:
 * - Clean home tab (Right / Start in RTL)
 * - Prominent floating / elevated center action button for Import with emerald gradient & glow
 * - Comparison tab (Left / End in RTL)
 * - Removes settings tab (as requested, since settings is directly in top app bar)
 */
@Composable
private fun CustomFloatingCenterBottomBar(
    currentRoute: String?,
    onNavigateToDashboard: () -> Unit,
    onNavigateToImport: () -> Unit,
    onNavigateToComparison: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .height(62.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(28.dp),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 6.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Home Tab
                val isHomeSelected = currentRoute == Screen.Dashboard.route
                BottomBarItem(
                    title = stringResource(R.string.nav_dashboard),
                    icon = Icons.Default.Home,
                    isSelected = isHomeSelected,
                    onClick = onNavigateToDashboard,
                    testTag = "nav_item_dashboard",
                    modifier = Modifier.weight(1f)
                )

                // Placeholder space for the floating center button
                Spacer(modifier = Modifier.weight(0.9f))

                // Comparison Tab
                val isCompSelected = currentRoute == Screen.Comparison.route
                BottomBarItem(
                    title = stringResource(R.string.nav_comparison),
                    icon = Icons.AutoMirrored.Filled.CompareArrows,
                    isSelected = isCompSelected,
                    onClick = onNavigateToComparison,
                    testTag = "nav_item_comparison",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Prominent Floating Center Action Button
        Box(
            modifier = Modifier
                .offset(y = (-14).dp)
                .size(56.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    spotColor = ExcelGreen.copy(alpha = 0.5f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ExcelGreen,
                            ExcelGreen.copy(alpha = 0.88f)
                        )
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onNavigateToImport
                )
                .testTag("nav_item_center_import"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.nav_import),
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isSelected) activeColor else inactiveColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            ),
            color = if (isSelected) activeColor else inactiveColor,
            maxLines = 1
        )
    }
}

