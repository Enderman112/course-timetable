package com.enderman112.course.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.enderman112.course.AppViewModel
import com.enderman112.course.update.UpdateViewModel
import com.enderman112.course.ui.theme.CourseTheme

private object Routes {
    const val HOME = "home"
    const val IMPORT = "import"
    const val IMPORT_PASTE = "import/paste"
    const val IMPORT_BYO = "import/byo"
    const val IMPORT_SCHOOLS = "import/schools"
    const val IMPORT_DIRECT = "import/direct/{adapterId}"
    const val REVIEW = "review"
    const val SETTINGS = "settings"
    const val PERIODS = "periods"
    const val PERIOD_SCHEDULES = "period_schedules"
    const val PERIOD_SCHEDULE_EDITOR = "period_schedule_editor/{scheduleId}/{copyFromId}"
    const val TIMETABLES = "timetables"
    const val TIMETABLE_EDITOR = "timetable_editor/{timetableId}/{copyFromId}"
    const val BYO_CONFIG = "byo_config"
    const val ADAPT_HELP = "adapt_help"
    const val COURSE_EDIT = "course_edit/{courseId}"
    fun courseEdit(courseId: Long) = "course_edit/$courseId"
    fun importDirect(adapterId: String) = "import/direct/${Uri.encode(adapterId)}"
    fun periodScheduleEditor(scheduleId: Long?, copyFromId: Long?) =
        "period_schedule_editor/${scheduleId ?: -1L}/${copyFromId ?: -1L}"
    fun timetableEditor(timetableId: Long?, copyFromId: Long?) =
        "timetable_editor/${timetableId ?: -1L}/${copyFromId ?: -1L}"
}

/**
 * 单一 Activity / 单一共享 AppViewModel 的导航壳。
 * 所有导入入口都导航到同一个 Review 目的地，再由 ImportReviewScreen 的确认动作写库。
 */
@Composable
fun CourseNav() {
    val navController = rememberNavController()
    val viewModel: AppViewModel = hiltViewModel()
    val updateViewModel: UpdateViewModel = hiltViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = current,
            actionLabel = null,
            withDismissAction = true,
            duration = SnackbarDuration.Short,
        )
        viewModel.consumeMessage()
    }

    val goBack: () -> Unit = { navController.popBackStack() }
    val goReviewFromImport: () -> Unit = {
        navController.navigate(Routes.REVIEW) {
            popUpTo(Routes.IMPORT) { inclusive = false }
            launchSingleTop = true
        }
    }
    val goHomeClean: () -> Unit = {
        navController.navigate(Routes.HOME) {
            popUpTo(Routes.HOME) { inclusive = true }
            launchSingleTop = true
        }
    }
    val goByoFromDirect: () -> Unit = {
        navController.navigate(Routes.IMPORT_BYO) {
            popUpTo(Routes.IMPORT) { inclusive = false }
            launchSingleTop = true
        }
    }

    CourseTheme(themeMode = settings.themeMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(Routes.HOME) {
                    key(settings.activeTimetableId) {
                        HomeScreen(
                            viewModel = viewModel,
                            onImport = { navController.navigate(Routes.IMPORT) },
                            onAdd = { navController.navigate(Routes.courseEdit(-1L)) },
                            onEdit = { course -> navController.navigate(Routes.courseEdit(course.id)) },
                            onSettings = { navController.navigate(Routes.SETTINGS) },
                        )
                    }
                }

                composable(Routes.IMPORT) {
                    ImportScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onDirect = { navController.navigate(Routes.IMPORT_SCHOOLS) },
                        onPaste = { navController.navigate(Routes.IMPORT_PASTE) },
                        onByo = { navController.navigate(Routes.IMPORT_BYO) },
                        onManual = { navController.navigate(Routes.courseEdit(-1L)) },
                        onReview = goReviewFromImport,
                    )
                }

                composable(Routes.IMPORT_SCHOOLS) {
                    SchoolPickerScreen(
                        schools = viewModel.adapterConfigs,
                        onBack = goBack,
                        onSchool = { school -> navController.navigate(Routes.importDirect(school.id)) },
                        onAdaptHelp = { navController.navigate(Routes.ADAPT_HELP) },
                        onByo = goByoFromDirect,
                    )
                }

                composable(
                    route = Routes.IMPORT_DIRECT,
                    arguments = listOf(
                        navArgument("adapterId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    ZhengWebScreen(
                        viewModel = viewModel,
                        adapter = viewModel.adapterById(entry.arguments?.getString("adapterId")),
                        onBack = goBack,
                        onReview = goReviewFromImport,
                        onByoFallback = goByoFromDirect,
                    )
                }

                composable(Routes.IMPORT_PASTE) {
                    PasteImportScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onReview = goReviewFromImport,
                    )
                }

                composable(Routes.IMPORT_BYO) {
                    ByoImportScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onReview = goReviewFromImport,
                        onManual = { navController.navigate(Routes.courseEdit(-1L)) },
                        onConfig = { navController.navigate(Routes.BYO_CONFIG) },
                    )
                }

                composable(Routes.REVIEW) {
                    ImportReviewScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onDone = goHomeClean,
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onPeriods = { navController.navigate(Routes.PERIODS) },
                        onPeriodSchedules = { navController.navigate(Routes.PERIOD_SCHEDULES) },
                        onTimetables = { navController.navigate(Routes.TIMETABLES) },
                        onByo = { navController.navigate(Routes.BYO_CONFIG) },
                        onHelp = { navController.navigate(Routes.ADAPT_HELP) },
                        onOpenReview = { navController.navigate(Routes.REVIEW) },
                        onCheckUpdate = { updateViewModel.checkForUpdate(manual = true) },
                    )
                }

                composable(Routes.PERIODS) {
                    PeriodSettingsScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onSchedules = { navController.navigate(Routes.PERIOD_SCHEDULES) },
                    )
                }

                composable(Routes.PERIOD_SCHEDULES) {
                    PeriodSchedulesScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onCreate = { copyFromId ->
                            navController.navigate(Routes.periodScheduleEditor(null, copyFromId))
                        },
                        onEdit = { id ->
                            navController.navigate(Routes.periodScheduleEditor(id, null))
                        },
                    )
                }

                composable(
                    route = Routes.PERIOD_SCHEDULE_EDITOR,
                    arguments = listOf(
                        navArgument("scheduleId") { type = NavType.LongType },
                        navArgument("copyFromId") { type = NavType.LongType },
                    ),
                ) { entry ->
                    PeriodScheduleEditorScreen(
                        viewModel = viewModel,
                        scheduleId = entry.arguments?.getLong("scheduleId")?.takeIf { it >= 0 },
                        copyFromId = entry.arguments?.getLong("copyFromId")?.takeIf { it >= 0 },
                        onBack = goBack,
                    )
                }

                composable(Routes.TIMETABLES) {
                    TimetableVersionsScreen(
                        viewModel = viewModel,
                        onBack = goBack,
                        onCreate = { copyFromId ->
                            navController.navigate(Routes.timetableEditor(null, copyFromId))
                        },
                        onEdit = { id ->
                            navController.navigate(Routes.timetableEditor(id, null))
                        },
                    )
                }

                composable(
                    route = Routes.TIMETABLE_EDITOR,
                    arguments = listOf(
                        navArgument("timetableId") { type = NavType.LongType },
                        navArgument("copyFromId") { type = NavType.LongType },
                    ),
                ) { entry ->
                    TimetableEditorScreen(
                        viewModel = viewModel,
                        timetableId = entry.arguments?.getLong("timetableId")?.takeIf { it >= 0 },
                        copyFromId = entry.arguments?.getLong("copyFromId")?.takeIf { it >= 0 },
                        onBack = goBack,
                    )
                }

                composable(Routes.BYO_CONFIG) {
                    ByoConfigScreen(viewModel = viewModel, onBack = goBack)
                }

                composable(Routes.ADAPT_HELP) {
                    AdaptHelpScreen(viewModel = viewModel, onBack = goBack)
                }

                composable(
                    route = Routes.COURSE_EDIT,
                    arguments = listOf(
                        navArgument("courseId") { type = NavType.LongType },
                    ),
                ) { entry ->
                    val courseId = entry.arguments?.getLong("courseId") ?: -1L
                    CourseEditorScreen(
                        viewModel = viewModel,
                        courseId = courseId,
                        onBack = goBack,
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            )
            UpdateDialogHost(updateViewModel)
        }
    }
}
