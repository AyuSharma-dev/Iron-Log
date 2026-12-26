package com.ironlog.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ironlog.app.ui.components.HubSyncDialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ironlog.app.AppContainer
import com.ironlog.app.core.toIso
import com.ironlog.app.core.toLocalDateOrNull
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.ui.screens.CoachScreen
import com.ironlog.app.ui.screens.CoachViewModel
import com.ironlog.app.ui.screens.HistoryScreen
import com.ironlog.app.ui.screens.HistoryViewModel
import com.ironlog.app.ui.screens.MonthScreen
import com.ironlog.app.ui.screens.MonthViewModel
import com.ironlog.app.ui.screens.BadgesScreen
import com.ironlog.app.ui.screens.BadgesViewModel
import com.ironlog.app.ui.screens.PersonalRecordsScreen
import com.ironlog.app.ui.screens.PersonalRecordsViewModel
import com.ironlog.app.ui.screens.ProgressScreen
import com.ironlog.app.ui.screens.ProgressViewModel
import com.ironlog.app.ui.screens.TemplateEditorScreen
import com.ironlog.app.ui.screens.TemplateEditorViewModel
import com.ironlog.app.ui.screens.TemplatesScreen
import com.ironlog.app.ui.screens.TemplatesViewModel
import com.ironlog.app.ui.screens.TodayScreen
import com.ironlog.app.ui.screens.TodayViewModel
import com.ironlog.app.ui.screens.WorkoutEditorScreen
import com.ironlog.app.ui.screens.WorkoutEditorViewModel
import com.ironlog.app.ui.theme.TextTertiary
import java.time.LocalDate

private object Routes {
    const val TODAY = "today"
    const val HISTORY = "history"
    const val PROGRESS = "progress"
    const val COACH = "coach"
    const val MONTH = "month/{yearMonth}"
    const val WORKOUT = "workout/{date}?bodyPart={bodyPart}&start={start}"
    const val TEMPLATES = "templates"
    const val RECORDS = "records"
    const val BADGES = "badges"
    const val TEMPLATE_EDIT = "template/{templateId}"

    /** A null id opens the editor for a brand-new template. */
    fun templateEdit(id: Long?) = "template/${id ?: -1L}"

    fun month(yearMonth: String) = "month/$yearMonth"

    /** [start] marks a session being started now, which shows the pre-workout quote. */
    fun workout(date: String, bodyPart: BodyPart? = null, start: Boolean = false) = buildString {
        append("workout/").append(date).append("?start=").append(start)
        if (bodyPart != null) append("&bodyPart=").append(bodyPart.name)
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "Today", Icons.Filled.FitnessCenter),
    Tab(Routes.HISTORY, "History", Icons.Filled.FolderOpen),
    Tab(Routes.PROGRESS, "Progress", Icons.AutoMirrored.Filled.TrendingUp),
    Tab(Routes.COACH, "Coach", Icons.Filled.AutoAwesome)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IronLogApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // The chat's input row needs the whole space above the keyboard, so the bar steps aside while typing.
    val typingInCoach = currentRoute == Routes.COACH && WindowInsets.isImeVisible
    val showBottomBar = tabs.any { it.route == currentRoute } && !typingInCoach

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                BottomBar(navController = navController, currentRoute = currentRoute)
            }
        }
    ) { scaffoldPadding ->
        // Top-level screens are edge-to-edge lists, so they take the insets as
        // content padding rather than as a layout offset. Detail screens carry
        // their own Scaffold and handle insets themselves.
        val listPadding = PaddingValues(
            top = scaffoldPadding.calculateTopPadding() + 10.dp,
            bottom = scaffoldPadding.calculateBottomPadding() + 28.dp
        )

        NavHost(
            navController = navController,
            startDestination = Routes.TODAY,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(Routes.TODAY) {
                val vm: TodayViewModel = viewModel(
                    factory = remember {
                        viewModelFactory { initializer { TodayViewModel(container.repository) } }
                    }
                )
                var showSync by remember { mutableStateOf(false) }
                val appContext = LocalContext.current.applicationContext
                val syncScope = rememberCoroutineScope()
                if (showSync) {
                    HubSyncDialog(container.hubSync, container.repository) { showSync = false }
                }
                TodayScreen(
                    viewModel = vm,
                    onOpenSyncSettings = { showSync = true },
                    onSync = {
                        if (!container.hubSync.isConfigured) {
                            showSync = true
                        } else {
                            Toast.makeText(appContext, "Syncing…", Toast.LENGTH_SHORT).show()
                            syncScope.launch {
                                val error = container.hubSync.syncNow(container.repository)
                                Toast.makeText(appContext, error ?: "Synced to laptop", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    contentPadding = listPadding,
                    onManageTemplates = { navController.navigate(Routes.TEMPLATES) },
                    onOpenBadges = { navController.navigate(Routes.BADGES) },
                    onOpenToday = { bodyPart, start ->
                        navController.navigate(
                            Routes.workout(LocalDate.now().toIso(), bodyPart, start)
                        )
                    },
                    onOpenDay = { day -> navController.navigate(Routes.workout(day.toIso())) },
                )
            }

            composable(Routes.HISTORY) {
                val vm: HistoryViewModel = viewModel(
                    factory = remember {
                        viewModelFactory { initializer { HistoryViewModel(container.repository) } }
                    }
                )
                HistoryScreen(
                    viewModel = vm,
                    contentPadding = listPadding,
                    onOpenMonth = { navController.navigate(Routes.month(it)) }
                )
            }

            composable(Routes.PROGRESS) {
                val vm: ProgressViewModel = viewModel(
                    factory = remember {
                        viewModelFactory { initializer { ProgressViewModel(container.repository) } }
                    }
                )
                ProgressScreen(
                    viewModel = vm,
                    contentPadding = listPadding,
                    onOpenRecords = { navController.navigate(Routes.RECORDS) },
                    onOpenBadges = { navController.navigate(Routes.BADGES) }
                )
            }

            composable(Routes.COACH) {
                val vm: CoachViewModel = viewModel(
                    factory = remember {
                        viewModelFactory {
                            initializer { CoachViewModel(
                                container.repository,
                                container.coachSettings,
                                container.coachHistory,
                                container.bodyWeights
                            ) }
                        }
                    }
                )
                CoachScreen(viewModel = vm, contentPadding = listPadding)
            }

            composable(
                route = Routes.MONTH,
                arguments = listOf(navArgument("yearMonth") { type = NavType.StringType })
            ) { entry ->
                val yearMonth = entry.arguments?.getString("yearMonth").orEmpty()
                val vm: MonthViewModel = viewModel(
                    factory = remember(yearMonth) {
                        viewModelFactory {
                            initializer { MonthViewModel(container.repository, yearMonth) }
                        }
                    }
                )
                MonthScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenWorkout = { date -> navController.navigate(Routes.workout(date)) }
                )
            }

            composable(
                route = Routes.WORKOUT,
                arguments = listOf(
                    navArgument("date") { type = NavType.StringType },
                    navArgument("bodyPart") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("start") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { entry ->
                val date = entry.arguments?.getString("date")?.toLocalDateOrNull()
                    ?: LocalDate.now()
                val bodyPart = BodyPart.fromName(entry.arguments?.getString("bodyPart"))
                val startSession = entry.arguments?.getBoolean("start") ?: false

                val vm: WorkoutEditorViewModel = viewModel(
                    factory = remember(date) {
                        viewModelFactory {
                            initializer {
                                WorkoutEditorViewModel(
                                    container.repository, container.restTimer, container.bodyWeights, date
                                )
                            }
                        }
                    }
                )
                WorkoutEditorScreen(
                    viewModel = vm,
                    initialBodyPart = bodyPart,
                    showStartQuote = startSession,
                    onBack = { navController.popBackStack() },
                    onManageTemplates = { navController.navigate(Routes.TEMPLATES) }
                )
            }

            composable(Routes.RECORDS) {
                val vm: PersonalRecordsViewModel = viewModel(
                    factory = remember {
                        viewModelFactory { initializer { PersonalRecordsViewModel(container.repository) } }
                    }
                )
                PersonalRecordsScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(Routes.BADGES) {
                val vm: BadgesViewModel = viewModel(
                    factory = remember {
                        viewModelFactory { initializer { BadgesViewModel(container.repository) } }
                    }
                )
                BadgesScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(Routes.TEMPLATES) {
                val vm: TemplatesViewModel = viewModel(
                    factory = remember {
                        viewModelFactory { initializer { TemplatesViewModel(container.repository) } }
                    }
                )
                TemplatesScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.templateEdit(id)) }
                )
            }

            composable(
                route = Routes.TEMPLATE_EDIT,
                arguments = listOf(navArgument("templateId") { type = NavType.LongType })
            ) { entry ->
                val templateId = entry.arguments?.getLong("templateId")?.takeIf { it > 0 }
                val vm: TemplateEditorViewModel = viewModel(
                    factory = remember(templateId) {
                        viewModelFactory {
                            initializer { TemplateEditorViewModel(container.repository, templateId) }
                        }
                    }
                )
                TemplateEditorScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun BottomBar(navController: NavHostController, currentRoute: String?) {
    // Material 3 Expressive's flexible bar: shorter, with a pill indicator.
    ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        tabs.forEach { tab ->
            val selected = currentRoute == tab.route
            ShortNavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColorTopIconPosition = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = TextTertiary,
                    unselectedTextColor = TextTertiary,
                    selectedIndicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    }
}
