package com.anas.datmatcher

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.anas.datmatcher.data.database.AppDatabase
import com.anas.datmatcher.data.repository.ComparisonRepository
import com.anas.datmatcher.data.repository.WorkbookRepository
import com.anas.datmatcher.presentation.navigation.AppNavigation
import com.anas.datmatcher.presentation.viewmodel.AppLanguage
import com.anas.datmatcher.presentation.viewmodel.AppThemeMode
import com.anas.datmatcher.presentation.viewmodel.ComparisonViewModel
import com.anas.datmatcher.presentation.viewmodel.DataGridViewModel
import com.anas.datmatcher.presentation.viewmodel.DashboardViewModel
import com.anas.datmatcher.presentation.viewmodel.ImportViewModel
import com.anas.datmatcher.presentation.viewmodel.SettingsViewModel
import com.anas.datmatcher.ui.theme.DatMatcherTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val database by lazy { AppDatabase.getInstance(applicationContext) }
    private val workbookRepository by lazy { WorkbookRepository(database) }
    private val comparisonRepository by lazy { ComparisonRepository(database) }

    private val dashboardViewModel: DashboardViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DashboardViewModel(workbookRepository, comparisonRepository) as T
            }
        }
    }

    private val importViewModel: ImportViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ImportViewModel(workbookRepository) as T
            }
        }
    }

    private val dataGridViewModel: DataGridViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DataGridViewModel(workbookRepository) as T
            }
        }
    }

    private val comparisonViewModel: ComparisonViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ComparisonViewModel(workbookRepository, comparisonRepository) as T
            }
        }
    }

    private val settingsViewModel: SettingsViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(application, workbookRepository) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settingsState by settingsViewModel.uiState.collectAsState()
            val isDark = when (settingsState.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            val currentConfig = LocalConfiguration.current
            val context = LocalContext.current

            val locale = when (settingsState.language) {
                AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
                AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
                AppLanguage.SYSTEM -> Locale.getDefault()
            }

            val isRtl = locale.language.startsWith("ar")
            val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            val localizedConfig = remember(locale, currentConfig) {
                Configuration(currentConfig).apply {
                    setLocale(locale)
                    setLayoutDirection(locale)
                }
            }
            val localizedContext = remember(locale, context) {
                context.createConfigurationContext(localizedConfig)
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection,
                LocalContext provides localizedContext,
                LocalActivityResultRegistryOwner provides this@MainActivity
            ) {
                DatMatcherTheme(darkTheme = isDark) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppNavigation(
                            dashboardViewModel = dashboardViewModel,
                            importViewModel = importViewModel,
                            dataGridViewModel = dataGridViewModel,
                            comparisonViewModel = comparisonViewModel,
                            settingsViewModel = settingsViewModel,
                            workbookRepository = workbookRepository,
                            isDarkTheme = isDark,
                            onExitApp = { finishAffinity() }
                        )
                    }
                }
            }
        }
    }
}

