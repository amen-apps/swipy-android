package com.swipy.gallery.cleaner.photos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.swipy.gallery.cleaner.photos.notifications.CleanupNotificationHelper
import com.swipy.gallery.cleaner.photos.ui.components.GithubUpdateDialog
import com.swipy.gallery.cleaner.photos.ui.screens.AboutSupportScreen
import com.swipy.gallery.cleaner.photos.ui.screens.FinalReviewScreen
import com.swipy.gallery.cleaner.photos.ui.screens.HomeScreen
import com.swipy.gallery.cleaner.photos.ui.screens.SummaryScreen
import com.swipy.gallery.cleaner.photos.ui.screens.SwipeScreen
import com.swipy.gallery.cleaner.photos.ui.screens.VideoSplashScreen
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyTheme
import com.swipy.gallery.cleaner.photos.viewmodel.GalleryViewModel
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {

    private val galleryViewModel: GalleryViewModel by viewModels()
    private var launchToSmartFiltersSignal by mutableStateOf(false)

    private fun requiredMediaPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    private fun hasMediaPermission(): Boolean {
        val fullGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
        val selectedGranted = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
        return fullGranted || selectedGranted
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CleanupNotificationHelper.EXTRA_OPEN_SMART_FILTERS, false) == true) {
            intent.removeExtra(CleanupNotificationHelper.EXTRA_OPEN_SMART_FILTERS)
            galleryViewModel.onOpenedFromNotification()
            launchToSmartFiltersSignal = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        CleanupNotificationHelper.ensureNotificationChannel(this)
        handleNotificationIntent(intent)

        val openedFromNotification =
            galleryViewModel.uiState.value.openSmartFiltersPending || launchToSmartFiltersSignal

        setContent {
            SwipyTheme {
                val navController = rememberNavController()
                val uiState by galleryViewModel.uiState.collectAsState()
                val cumulativeStats by galleryViewModel.cumulativeStats.collectAsState()
                val selectedLanguage by galleryViewModel.selectedLanguage.collectAsState()
                val remindersEnabled by galleryViewModel.remindersEnabled.collectAsState()
                val hasPromptedNotificationPermission by galleryViewModel
                    .hasPromptedNotificationPermission.collectAsState()
                val githubUpdateState by galleryViewModel.githubUpdateState.collectAsState()

                val updateSnackbarHost = remember { SnackbarHostState() }
                val coroutineScope = rememberCoroutineScope()
                val appUpdateManager = remember { AppUpdateManagerFactory.create(this@MainActivity) }
                val lifecycleOwner = LocalLifecycleOwner.current
                var pendingInstallApk by remember { mutableStateOf<File?>(null) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    if (hasMediaPermission()) {
                        galleryViewModel.onPermissionGranted()
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    galleryViewModel.markNotificationPermissionPrompted()
                    if (granted) {
                        galleryViewModel.syncNotificationScheduleIfPermitted()
                    }
                }

                val unknownSourcesLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    val apkToInstall = pendingInstallApk
                    if (apkToInstall != null && packageManager.canRequestPackageInstalls()) {
                        pendingInstallApk = null
                        runCatching {
                            startActivity(galleryViewModel.buildApkInstallIntent(apkToInstall))
                        }
                    }
                }

                fun launchApkInstall(apkFile: File) {
                    if (!packageManager.canRequestPackageInstalls()) {
                        pendingInstallApk = apkFile
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:$packageName")
                        )
                        unknownSourcesLauncher.launch(settingsIntent)
                    } else {
                        runCatching {
                            startActivity(galleryViewModel.buildApkInstallIntent(apkFile))
                        }
                    }
                }

                val deleteConfirmLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == RESULT_OK) {
                        galleryViewModel.onSystemDeleteConfirmed {
                            navController.navigate("summary") {
                                popUpTo("home") { inclusive = false }
                            }
                        }
                    } else {
                        galleryViewModel.onSystemDeleteCancelled()
                    }
                }

                val appUpdateLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { /* Play Core handles update result */ }

                fun promptCompleteUpdate() {
                    val message = getString(R.string.update_ready_message)
                    val action = getString(R.string.update_restart)
                    coroutineScope.launch {
                        val result = updateSnackbarHost.showSnackbar(
                            message = message,
                            actionLabel = action,
                            duration = SnackbarDuration.Indefinite
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            appUpdateManager.completeUpdate()
                        }
                    }
                }

                DisposableEffect(lifecycleOwner, appUpdateManager) {
                    val installListener = InstallStateUpdatedListener { state ->
                        if (state.installStatus() == InstallStatus.DOWNLOADED) {
                            promptCompleteUpdate()
                        }
                    }
                    appUpdateManager.registerListener(installListener)

                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
                                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                                    promptCompleteUpdate()
                                } else if (info.updateAvailability() ==
                                    UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
                                    info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                                ) {
                                    appUpdateManager.startUpdateFlowForResult(
                                        info,
                                        appUpdateLauncher,
                                        AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                                    )
                                }
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)

                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        appUpdateManager.unregisterListener(installListener)
                    }
                }

                LaunchedEffect(Unit) {
                    galleryViewModel.checkForGithubUpdate()
                    appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
                        if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                        ) {
                            appUpdateManager.startUpdateFlowForResult(
                                info,
                                appUpdateLauncher,
                                AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                            )
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    if (hasMediaPermission()) {
                        galleryViewModel.onPermissionGranted()
                    }
                }

                // Request Android 13+ POST_NOTIFICATIONS cleanly once gallery access is granted
                LaunchedEffect(uiState.hasPermission, hasPromptedNotificationPermission, remindersEnabled) {
                    if (uiState.hasPermission &&
                        remindersEnabled &&
                        !hasPromptedNotificationPermission &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !CleanupNotificationHelper.hasNotificationPermission(this@MainActivity)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (uiState.hasPermission && remindersEnabled) {
                        galleryViewModel.syncNotificationScheduleIfPermitted()
                    }
                }

                LaunchedEffect(launchToSmartFiltersSignal) {
                    if (launchToSmartFiltersSignal) {
                        launchToSmartFiltersSignal = false
                        navController.navigate("home") {
                            popUpTo(navController.graph.startDestinationId) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }

                LaunchedEffect(uiState.pendingDeleteIntentSender) {
                    val sender = uiState.pendingDeleteIntentSender ?: return@LaunchedEffect
                    deleteConfirmLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }

                val startDestination = if (openedFromNotification) "home" else "splash"

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(navController = navController, startDestination = startDestination) {
                        composable("splash") {
                            VideoSplashScreen(
                                onFinished = {
                                    navController.navigate("home") {
                                        popUpTo("splash") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable("home") {
                            HomeScreen(
                                uiState = uiState,
                                cumulativeStats = cumulativeStats,
                                selectedLanguage = selectedLanguage,
                                onSelectLanguage = galleryViewModel::setAppLanguage,
                                onRequestPermission = {
                                    permissionLauncher.launch(requiredMediaPermissions())
                                },
                                onSelectFilter = galleryViewModel::selectFilter,
                                onSelectSortOrder = galleryViewModel::selectSortOrder,
                                onStartSwiping = { forceRescan ->
                                    galleryViewModel.startSession(forceAiRescan = forceRescan) {
                                        navController.navigate("swipe")
                                    }
                                },
                                onConsumeNotificationJump = galleryViewModel::consumeOpenSmartFiltersPending,
                                onOpenAbout = {
                                    navController.navigate("about")
                                },
                                onClearError = galleryViewModel::clearError
                            )
                        }

                        composable("about") {
                            AboutSupportScreen(
                                selectedLanguage = selectedLanguage,
                                remindersEnabled = remindersEnabled,
                                onSelectLanguage = galleryViewModel::setAppLanguage,
                                onToggleReminders = galleryViewModel::setRemindersEnabled,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("swipe") {
                            SwipeScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSwipeLeftDelete = galleryViewModel::swipeLeftToDelete,
                                onSwipeRightKeep = galleryViewModel::swipeRightToKeep,
                                onUndo = galleryViewModel::undoLastSwipe,
                                onOpenReview = {
                                    navController.navigate("review")
                                }
                            )
                        }

                        composable("review") {
                            FinalReviewScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onToggleRescue = galleryViewModel::toggleRescuePhoto,
                                onConfirmDelete = {
                                    galleryViewModel.executeDeletion {
                                        navController.navigate("summary") {
                                            popUpTo("home") { inclusive = false }
                                        }
                                    }
                                },
                                onClearError = galleryViewModel::clearError
                            )
                        }

                        composable("summary") {
                            SummaryScreen(
                                summary = uiState.lastSummary,
                                onReturnHome = {
                                    navController.popBackStack("home", inclusive = false)
                                }
                            )
                        }
                    }

                    GithubUpdateDialog(
                        state = githubUpdateState,
                        onStartDownload = {
                            galleryViewModel.startGithubUpdateDownload { apkFile ->
                                launchApkInstall(apkFile)
                            }
                        },
                        onCancelDownload = galleryViewModel::cancelGithubUpdateDownload,
                        onInstallApk = ::launchApkInstall,
                        onOpenReleasePage = { url ->
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        onDismiss = galleryViewModel::dismissGithubUpdateDialog
                    )

                    SnackbarHost(
                        hostState = updateSnackbarHost,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                    )
                }
            }
        }
    }
}
