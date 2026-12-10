package com.swipy.gallery.cleaner.photos

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.swipy.gallery.cleaner.photos.ui.screens.AboutSupportScreen
import com.swipy.gallery.cleaner.photos.ui.screens.FinalReviewScreen
import com.swipy.gallery.cleaner.photos.ui.screens.HomeScreen
import com.swipy.gallery.cleaner.photos.ui.screens.SummaryScreen
import com.swipy.gallery.cleaner.photos.ui.screens.SwipeScreen
import com.swipy.gallery.cleaner.photos.ui.screens.VideoSplashScreen
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyTheme
import com.swipy.gallery.cleaner.photos.viewmodel.GalleryViewModel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            SwipyTheme {
                val navController = rememberNavController()
                val viewModel: GalleryViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                val cumulativeStats by viewModel.cumulativeStats.collectAsState()
                val selectedLanguage by viewModel.selectedLanguage.collectAsState()
                val updateSnackbarHost = remember { SnackbarHostState() }
                val coroutineScope = rememberCoroutineScope()
                val appUpdateManager = remember { AppUpdateManagerFactory.create(this@MainActivity) }
                val lifecycleOwner = LocalLifecycleOwner.current

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    if (hasMediaPermission()) {
                        viewModel.onPermissionGranted()
                    }
                }

                val deleteConfirmLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == RESULT_OK) {
                        viewModel.onSystemDeleteConfirmed {
                            navController.navigate("summary") {
                                popUpTo("home") { inclusive = false }
                            }
                        }
                    } else {
                        viewModel.onSystemDeleteCancelled()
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
                        viewModel.onPermissionGranted()
                    }
                }

                LaunchedEffect(uiState.pendingDeleteIntentSender) {
                    val sender = uiState.pendingDeleteIntentSender ?: return@LaunchedEffect
                    deleteConfirmLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(navController = navController, startDestination = "splash") {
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
                                onSelectLanguage = viewModel::setAppLanguage,
                                onRequestPermission = {
                                    permissionLauncher.launch(requiredMediaPermissions())
                                },
                                onSelectFilter = viewModel::selectFilter,
                                onSelectSortOrder = viewModel::selectSortOrder,
                                onStartSwiping = {
                                    viewModel.startSession {
                                        navController.navigate("swipe")
                                    }
                                },
                                onOpenAbout = {
                                    navController.navigate("about")
                                },
                                onClearError = viewModel::clearError
                            )
                        }

                        composable("about") {
                            AboutSupportScreen(
                                selectedLanguage = selectedLanguage,
                                onSelectLanguage = viewModel::setAppLanguage,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("swipe") {
                            SwipeScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSwipeLeftDelete = viewModel::swipeLeftToDelete,
                                onSwipeRightKeep = viewModel::swipeRightToKeep,
                                onUndo = viewModel::undoLastSwipe,
                                onOpenReview = {
                                    navController.navigate("review")
                                }
                            )
                        }

                        composable("review") {
                            FinalReviewScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onToggleRescue = viewModel::toggleRescuePhoto,
                                onConfirmDelete = {
                                    viewModel.executeDeletion {
                                        navController.navigate("summary") {
                                            popUpTo("home") { inclusive = false }
                                        }
                                    }
                                },
                                onClearError = viewModel::clearError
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
