package ru.icasi.weighttracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.ui.components.formatWeight
import ru.icasi.weighttracker.ui.screens.DashboardScreen
import ru.icasi.weighttracker.ui.screens.DevicesScreen
import ru.icasi.weighttracker.ui.screens.HistoryChartScreen
import ru.icasi.weighttracker.ui.screens.ProfileScreen
import ru.icasi.weighttracker.ui.theme.WeightTrackerTheme
import ru.icasi.weighttracker.ui.viewmodel.AppViewModelFactory
import ru.icasi.weighttracker.ui.viewmodel.DashboardViewModel
import ru.icasi.weighttracker.ui.viewmodel.DevicesViewModel
import ru.icasi.weighttracker.ui.viewmodel.HistoryViewModel
import ru.icasi.weighttracker.ui.viewmodel.ProfileViewModel

private enum class AppDestination(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Главная", Icons.Default.Home),
    DEVICES("devices", "Весы", Icons.Default.Bluetooth),
    HISTORY("history", "График", Icons.AutoMirrored.Filled.ShowChart),
    PROFILE("profile", "Профиль", Icons.Default.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as WeightTrackerApplication).container
        setContent {
            WeightTrackerTheme {
                WeightTrackerAppContent(container = appContainer)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeightTrackerAppContent(container: AppContainer) {
    val navController = rememberNavController()
    val factory = remember(container) { AppViewModelFactory(container) }
    val dashboardVm: DashboardViewModel = viewModel(factory = factory)
    val devicesVm: DevicesViewModel = viewModel(factory = factory)
    val historyVm: HistoryViewModel = viewModel(factory = factory)
    val profileVm: ProfileViewModel = viewModel(factory = factory)

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(container) {
        container.autoRecorder.recordedEvents.collect { measurement ->
            val unit = dashboardVm.uiState.value.profile.unit
            snackbarHostState.showSnackbar(
                message = "Записано взвешивание: ${formatWeight(measurement.weightKg, unit)}"
            )
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentTitle = AppDestination.entries.firstOrNull { it.route == currentRoute }?.title ?: "ВесыТрекер"

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text(currentTitle) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            WeightTrackerBottomBar(
                currentRoute = currentRoute,
                onSelectRoute = ::navigateSingleTop
            )
        }
    ) { innerPadding ->
        WeightTrackerNavHost(
            navController = navController,
            dashboardVm = dashboardVm,
            devicesVm = devicesVm,
            historyVm = historyVm,
            profileVm = profileVm,
            snackbarHostState = snackbarHostState,
            scope = scope,
            onNavigate = ::navigateSingleTop,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun WeightTrackerBottomBar(
    currentRoute: String?,
    onSelectRoute: (String) -> Unit
) {
    NavigationBar {
        for (dest in AppDestination.entries) {
            NavigationBarItem(
                selected = currentRoute == dest.route,
                onClick = { onSelectRoute(dest.route) },
                icon = { Icon(dest.icon, contentDescription = dest.title) },
                label = { Text(dest.title) }
            )
        }
    }
}

@Composable
private fun WeightTrackerNavHost(
    navController: androidx.navigation.NavHostController,
    dashboardVm: DashboardViewModel,
    devicesVm: DevicesViewModel,
    historyVm: HistoryViewModel,
    profileVm: ProfileViewModel,
    snackbarHostState: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = AppDestination.DASHBOARD.route,
        modifier = modifier
    ) {
        composable(AppDestination.DASHBOARD.route) {
            DashboardScreen(
                viewModel = dashboardVm,
                onNavigateToDevices = { onNavigate(AppDestination.DEVICES.route) },
                onNavigateToHistory = { onNavigate(AppDestination.HISTORY.route) }
            )
        }
        composable(AppDestination.DEVICES.route) {
            DevicesScreen(
                viewModel = devicesVm,
                onWeighInStarted = { onNavigate(AppDestination.DASHBOARD.route) }
            )
        }
        composable(AppDestination.HISTORY.route) {
            HistoryChartScreen(
                viewModel = historyVm,
                onShowUndoDelete = {
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = "Запись удалена",
                            actionLabel = "Отменить",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            historyVm.undoLastDelete()
                        }
                    }
                }
            )
        }
        composable(AppDestination.PROFILE.route) {
            ProfileScreen(
                viewModel = profileVm,
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
            )
        }
    }
}
