package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.local.ThemeMode
import com.example.data.model.ViolationType
import com.example.ui.navigation.ExamRoutes
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.ConnectivityCheckScreen
import com.example.ui.screens.ExamLockdownScreen
import com.example.ui.screens.StudentLoginScreen
import com.example.ui.theme.ExamGuardTheme
import com.example.ui.viewmodel.ExamViewModel

class MainActivity : ComponentActivity() {

    private val examViewModel: ExamViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by examViewModel.themeMode.collectAsStateWithLifecycle()
            val isDarkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        lightScrim = AndroidColor.TRANSPARENT,
                        darkScrim = AndroidColor.TRANSPARENT,
                    ) { isDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        lightScrim = AndroidColor.TRANSPARENT,
                        darkScrim = AndroidColor.TRANSPARENT,
                    ) { isDarkTheme },
                )
            }

            ExamGuardTheme(darkTheme = isDarkTheme) {
                ExamGuardApp(
                    viewModel = examViewModel,
                    isDarkTheme = isDarkTheme,
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (examViewModel.sessionState.value.isLockdownActive) {
            examViewModel.recordViolation(
                type = ViolationType.APP_SWITCH_ATTEMPT,
                details = "Terdeteksi tombol Home atau perpindahan tugas (onUserLeaveHint) saat ujian terkunci."
            )
        }
    }
}

@Composable
fun ExamGuardApp(
    viewModel: ExamViewModel,
    isDarkTheme: Boolean,
) {
    val navController = rememberNavController()
    val schoolConfig by viewModel.schoolConfig.collectAsStateWithLifecycle()
    val students by viewModel.students.collectAsStateWithLifecycle()
    val cheatLogs by viewModel.cheatLogs.collectAsStateWithLifecycle()
    val session by viewModel.sessionState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = ExamRoutes.LOGIN,
    ) {
        composable(ExamRoutes.LOGIN) {
            StudentLoginScreen(
                schoolConfig = schoolConfig,
                students = students,
                nisInput = session.nisInput,
                verifiedStudent = session.verifiedStudent,
                selectedMode = session.selectedMode,
                isSyncing = session.isSyncing,
                syncOutcome = session.syncOutcome,
                isDarkTheme = isDarkTheme,
                onToggleTheme = viewModel::setDarkThemeEnabled,
                onNisChange = viewModel::onNisInputChanged,
                onSelectMode = viewModel::selectExamMode,
                onProceedToConnectivity = {
                    if (session.verifiedStudent != null) {
                        navController.navigate(ExamRoutes.CONNECTIVITY)
                    }
                },
                onSyncNow = viewModel::syncWithServer,
                onAutoSyncResume = { viewModel.autoSyncIfDue() },
                onVerifyAdminPassword = viewModel::verifyAdminPassword,
                onOpenAdminDashboard = {
                    navController.navigate(ExamRoutes.ADMIN_DASHBOARD)
                },
            )
        }

        composable(ExamRoutes.CONNECTIVITY) {
            val student = session.verifiedStudent
            LaunchedEffect(student) {
                if (student == null) {
                    navController.popBackStack(ExamRoutes.LOGIN, inclusive = false)
                }
            }
            if (student != null) {
                ConnectivityCheckScreen(
                    schoolConfig = schoolConfig,
                    student = student,
                    selectedMode = session.selectedMode,
                    networkStatus = session.networkStatus,
                    simulation = session.simulation,
                    targetMoodleUrl = viewModel.resolveCurrentMoodleUrl(),
                    onSelectMode = viewModel::selectExamMode,
                    onCheckConnectivity = viewModel::checkConnectivity,
                    onToggleSimulation = viewModel::toggleSimulationMode,
                    onUpdateSimulationNetwork = viewModel::updateSimulationNetwork,
                    onStartExamLockdown = {
                        viewModel.startExamLockdown()
                        navController.navigate(ExamRoutes.EXAM_LOCKDOWN)
                    },
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }

        composable(ExamRoutes.EXAM_LOCKDOWN) {
            val student = session.verifiedStudent
            LaunchedEffect(student) {
                if (student == null) {
                    navController.popBackStack(ExamRoutes.LOGIN, inclusive = false)
                }
            }
            if (student != null) {
                ExamLockdownScreen(
                    schoolConfig = schoolConfig,
                    student = student,
                    selectedMode = session.selectedMode,
                    targetMoodleUrl = viewModel.resolveCurrentMoodleUrl(),
                    simulation = session.simulation,
                    sessionViolationCount = session.sessionViolationCount,
                    latestViolationAlert = session.latestViolationAlert,
                    isDarkTheme = isDarkTheme,
                    onRecordViolation = viewModel::recordViolation,
                    onDismissViolationAlert = viewModel::dismissViolationAlert,
                    onPeriodicNetworkCheck = viewModel::checkConnectivity,
                    onVerifyProctorPassword = viewModel::verifyProctorExitPassword,
                    onAuthorizedExit = {
                        viewModel.endExamLockdown()
                        navController.popBackStack(ExamRoutes.LOGIN, inclusive = false)
                    },
                )
            }
        }

        composable(ExamRoutes.ADMIN_DASHBOARD) {
            AdminDashboardScreen(
                schoolConfig = schoolConfig,
                students = students,
                cheatLogs = cheatLogs,
                isSyncing = session.isSyncing,
                syncOutcome = session.syncOutcome,
                exportedBundleJson = session.exportedBundleJson,
                exportedLogsJson = session.exportedLogsJson,
                feedbackMessage = session.adminFeedbackMessage,
                onClearFeedback = viewModel::clearAdminFeedback,
                onSaveConfig = viewModel::saveSchoolConfig,
                onUpsertStudent = viewModel::upsertStudent,
                onDeleteStudent = viewModel::deleteStudent,
                onImportStudentsCsv = viewModel::importStudentsCsv,
                onExportLogsJson = viewModel::generateExportLogsJson,
                onBuildLogsJson = viewModel::buildExportLogsJson,
                onImportLogsJson = viewModel::importCheatLogsFromJson,
                onPullLogsFromServer = viewModel::pullCheatLogsFromServer,
                onPullLogsQuietly = viewModel::pullCheatLogsQuietly,
                onClearCheatLogs = viewModel::clearAllCheatLogs,
                onSyncNow = viewModel::syncWithServer,
                onGenerateBundle = viewModel::generateExportBundleJson,
                onBuildBundleJson = viewModel::buildConfigBundleJson,
                onApplyBundleJson = viewModel::importBundleJson,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
