package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.FirestoreSyncRepository
import com.example.cloud.observeFirebaseAuthState
import com.example.cloud.signOutFromFirebase
import com.example.security.BiometricHelper
import com.example.tools.PermissionInspector
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.components.AppLockScreen
import com.example.ui.components.TelemetryHeaderBar
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyDataScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMid
import com.example.ui.theme.SlateIce
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

enum class JarvisTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    CHAT("chat", "Chat", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    PERMISSIONS("permissions", "Access", Icons.Filled.Security, Icons.Outlined.Security),
    MY_DATA("my_data", "My Data", Icons.Filled.FolderShared, Icons.Outlined.FolderShared),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun JarvisApp(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val currentUser by observeFirebaseAuthState().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = {})
        return
    }

    val signedInUser = currentUser!!
    val uid = signedInUser.uid
    val accountName = signedInUser.displayName ?: "Jarvis User"
    val accountEmail = signedInUser.email ?: ""

    key(uid) {
        val cloudViewModel: CloudSyncViewModel = viewModel(
            key = uid,
            factory = viewModelFactory {
                initializer {
                    val db = FirebaseFirestore.getInstance(
                        context.applicationContext.getString(R.string.firestore_database_id)
                    )
                    CloudSyncViewModel(
                        repository = FirestoreSyncRepository(db),
                        currentUserId = uid
                    )
                }
            }
        )
        AuthenticatedJarvisApp(
            viewModel = viewModel,
            cloudViewModel = cloudViewModel,
            accountName = accountName,
            accountEmail = accountEmail
        )
    }
}

@Composable
private fun AuthenticatedJarvisApp(
    viewModel: JarvisViewModel,
    cloudViewModel: CloudSyncViewModel,
    accountName: String,
    accountEmail: String
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: JarvisTab.HOME.route
    val cloudSyncState by cloudViewModel.uiState.collectAsStateWithLifecycle()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val aiUiState by viewModel.aiUiState.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val notesTodos by viewModel.notesTodos.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val geminiAudits by viewModel.geminiAudits.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isScreenReading by viewModel.isScreenReading.collectAsStateWithLifecycle()
    val isWakeWordListening by viewModel.isWakeWordListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val flashlightOn by viewModel.flashlightOn.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val lockError by viewModel.lockError.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val syncedHashes = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(
        accountName,
        settings.workoutStreak,
        settings.lastWorkoutDate,
        settings.preferredLanguage
    ) {
        delay(300)
        val profileKey = "profile"
        val profileHash = listOf(
            accountName,
            settings.workoutStreak,
            settings.lastWorkoutDate,
            settings.preferredLanguage
        ).hashCode()
        if (syncedHashes[profileKey] != profileHash) {
            syncedHashes[profileKey] = profileHash
            cloudViewModel.syncProfile(
                displayName = accountName,
                workoutStreak = settings.workoutStreak,
                lastWorkoutDate = settings.lastWorkoutDate,
                preferredLanguage = settings.preferredLanguage
            )
        }
    }

    LaunchedEffect(notesTodos) {
        delay(300)
        notesTodos.forEach { item ->
            val keyName = "note_${item.id}"
            val h = item.hashCode()
            if (syncedHashes[keyName] != h) {
                syncedHashes[keyName] = h
                cloudViewModel.syncNote(item)
            }
        }
    }

    LaunchedEffect(alarms) {
        delay(300)
        alarms.forEach { alarm ->
            val keyName = "alarm_${alarm.id}"
            val h = alarm.hashCode()
            if (syncedHashes[keyName] != h) {
                syncedHashes[keyName] = h
                cloudViewModel.syncAlarm(alarm)
            }
        }
    }

    LaunchedEffect(chats) {
        delay(300)
        chats.takeLast(50).forEach { chat ->
            val keyName = "chat_${chat.id}"
            val h = chat.hashCode()
            if (syncedHashes[keyName] != h) {
                syncedHashes[keyName] = h
                cloudViewModel.syncChat(chat)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    // Ask for POST_NOTIFICATIONS and Exact Alarms cleanly once unlocked (app still works if denied)
    var askedStartupNotif by remember { mutableStateOf(false) }
    val exactAlarmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }
    LaunchedEffect(isLocked) {
        if (!isLocked && !askedStartupNotif) {
            askedStartupNotif = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !PermissionInspector.isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
            ) {
                try {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (_: Exception) {
                }
            }
            if (!PermissionInspector.canScheduleExactAlarms(context)) {
                val res = snackbarHostState.showSnackbar(
                    message = "Allow Exact Alarms so reminders & timers fire on time",
                    actionLabel = "Allow",
                    withDismissAction = true
                )
                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    try {
                        exactAlarmLauncher.launch(PermissionInspector.openExactAlarmSettingsIntent(context))
                    } catch (_: Exception) {
                        try {
                            exactAlarmLauncher.launch(PermissionInspector.openAppSettingsIntent(context))
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val canUseBiometric = remember(activity, settings.biometricEnabled) {
        activity != null && settings.biometricEnabled && BiometricHelper.canAuthenticateBiometric(activity)
    }

    fun triggerBiometric() {
        if (activity != null && canUseBiometric) {
            BiometricHelper.showBiometricPrompt(
                activity = activity,
                onSuccess = { viewModel.unlockWithBiometric() },
                onFallbackToPin = {},
                onError = { msg -> viewModel.setLockError(msg) }
            )
        }
    }

    LaunchedEffect(isLocked) {
        if (isLocked && canUseBiometric) {
            triggerBiometric()
        }
    }

    if (isLocked) {
        AppLockScreen(
            canUseBiometric = canUseBiometric,
            hasPin = settings.hasPinConfigured,
            errorMessage = lockError,
            onUnlockWithPin = { viewModel.unlockWithPin(it) },
            onRequestBiometric = { triggerBiometric() }
        )
        return
    }

    if (pendingConfirmation != null) {
        ActionConfirmationDialog(
            request = pendingConfirmation!!,
            onConfirm = { viewModel.resolveConfirmation(true) },
            onCancel = { viewModel.resolveConfirmation(false) }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_jarvis_hud_bg_1796191401285),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.35f)
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 640.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = NavyMid.copy(alpha = 0.95f),
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            JarvisTab.entries.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    alwaysShowLabel = true,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(JarvisTab.HOME.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CyanGlow,
                                        selectedTextColor = CyanGlow,
                                        unselectedIconColor = SlateIce,
                                        unselectedTextColor = SlateIce,
                                        indicatorColor = CyanGlow.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = NavyMid.copy(alpha = 0.92f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            JarvisTab.entries.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(JarvisTab.HOME.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CyanGlow,
                                        selectedTextColor = CyanGlow,
                                        unselectedIconColor = SlateIce,
                                        unselectedTextColor = SlateIce,
                                        indicatorColor = CyanGlow.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        TelemetryHeaderBar(
                            isPaused = settings.isPaused,
                            isMicActive = isListening || isWakeWordListening,
                            isScreenReadingActive = isScreenReading,
                            onTogglePause = { viewModel.togglePauseJarvis() }
                        )

                        NavHost(
                            navController = navController,
                            startDestination = JarvisTab.HOME.route,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            composable(JarvisTab.HOME.route) {
                                HomeScreen(
                                    orbState = orbState,
                                    aiUiState = aiUiState,
                                    partialTranscript = partialTranscript,
                                    latestReply = chats.lastOrNull { it.role == "jarvis" },
                                    activeAlarms = alarms.filter { it.isActive },
                                    callState = callState,
                                    flashlightOn = flashlightOn,
                                    isPaused = settings.isPaused,
                                    workoutStreak = settings.workoutStreak,
                                    onOrbTap = { viewModel.toggleVoiceCapture() },
                                    onQuickCommand = { cmd -> viewModel.sendUserMessage(cmd) },
                                    onToggleFlashlight = { viewModel.toggleFlashlightQuick() },
                                    onLogWorkout = { viewModel.logWorkoutToday() },
                                    onOpenChat = {
                                        navController.navigate(JarvisTab.CHAT.route) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            composable(JarvisTab.CHAT.route) {
                                ChatScreen(
                                    messages = chats,
                                    aiUiState = aiUiState,
                                    isListening = isListening,
                                    partialTranscript = partialTranscript,
                                    preferredLanguage = settings.preferredLanguage,
                                    isPaused = settings.isPaused,
                                    onLanguageChange = { viewModel.setPreferredLanguage(it) },
                                    onSendMessage = { viewModel.sendUserMessage(it) },
                                    onToggleMic = { viewModel.toggleVoiceCapture() }
                                )
                            }
                            composable(JarvisTab.PERMISSIONS.route) {
                                PermissionsScreen(
                                    permissions = permissions,
                                    onRefreshPermissions = { viewModel.refreshPermissions() }
                                )
                            }
                            composable(JarvisTab.MY_DATA.route) {
                                val cloudSummary = when (val st = cloudSyncState) {
                                    is CloudSyncUiState.Ready -> "${st.notesCount} notes • ${st.alarmsCount} alarms • ${st.chatsCount} chats"
                                    is CloudSyncUiState.Loading -> "connecting..."
                                    is CloudSyncUiState.Error -> "sync error"
                                }
                                MyDataScreen(
                                    chats = chats,
                                    notesTodos = notesTodos,
                                    alarms = alarms,
                                    actionLogs = actionLogs,
                                    geminiAudits = geminiAudits,
                                    onToggleTodo = { viewModel.toggleTodo(it) },
                                    onToggleAlarm = { viewModel.toggleAlarm(it) },
                                    onDeleteChat = { chat ->
                                        viewModel.deleteChat(chat) {
                                            cloudViewModel.deleteChat(chat.id)
                                        }
                                    },
                                    onDeleteNoteTodo = { note ->
                                        viewModel.deleteNoteTodo(note) {
                                            cloudViewModel.deleteNote(note.id)
                                        }
                                    },
                                    onDeleteAlarm = { alarm ->
                                        viewModel.deleteAlarm(alarm) {
                                            cloudViewModel.deleteAlarm(alarm.id)
                                        }
                                    },
                                    onDeleteActionLog = { viewModel.deleteActionLog(it) },
                                    onDeleteGeminiAudit = { viewModel.deleteGeminiAudit(it) },
                                    onClearAll = {
                                        viewModel.clearAllMyData {
                                            cloudViewModel.clearCloudData()
                                        }
                                    },
                                    onBuildExportJson = { viewModel.buildExportJson() },
                                    cloudSyncSummary = cloudSummary
                                )
                            }
                            composable(JarvisTab.SETTINGS.route) {
                                SettingsScreen(
                                    settings = settings,
                                    isDefaultDialer = PermissionInspector.isDefaultDialer(context),
                                    isWakeWordListening = isWakeWordListening,
                                    accountName = accountName,
                                    accountEmail = accountEmail,
                                    cloudSyncState = cloudSyncState,
                                    onSyncNow = {
                                        cloudViewModel.syncAllToCloud(
                                            displayName = accountName,
                                            workoutStreak = settings.workoutStreak,
                                            lastWorkoutDate = settings.lastWorkoutDate,
                                            preferredLanguage = settings.preferredLanguage,
                                            notes = notesTodos,
                                            alarms = alarms,
                                            chats = chats
                                        )
                                    },
                                    onSignOut = {
                                        signOutFromFirebase(
                                            credentialManager = credentialManager,
                                            scope = scope
                                        )
                                    },
                                    onTogglePause = { viewModel.togglePauseJarvis() },
                                    onToggleSpokenReplies = { viewModel.setSpokenReplies(it) },
                                    onToggleWakeWord = { viewModel.setWakeWordEnabled(it) },
                                    onToggleFloatingOrb = { viewModel.setFloatingOrbEnabled(it) },
                                    onToggleSkipBanking = { viewModel.setSkipBankingApps(it) },
                                    onToggleAppLock = { viewModel.setAppLockEnabled(it) },
                                    onToggleBiometric = { viewModel.setBiometricEnabled(it) },
                                    onSavePin = { viewModel.savePin(it) },
                                    onLogWorkoutToday = { viewModel.logWorkoutToday() },
                                    onRefreshPermissions = { viewModel.refreshPermissions() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
