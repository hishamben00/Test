package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AppSettingsState
import com.example.core.LocalStrings
import com.example.core.PreferencesManager
import com.example.core.configureAppCheck
import com.example.core.stringsFor
import com.example.data.AlertDispatchRepository
import com.example.data.AuthAndUserRepository
import com.example.data.OperationsRepository
import com.example.model.AccountStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.service.NotificationHelper
import com.example.ui.admin.AdminWorkspace
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PendingOrBlockedScreen
import com.example.ui.auth.RegistrationScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOutUser
import com.example.ui.components.AlertDetailSheet
import com.example.ui.components.SettingsDialog
import com.example.ui.components.TestModeTopBanner
import com.example.ui.dispatcher.DispatcherWorkspace
import com.example.ui.personnel.PersonnelWorkspace
import com.example.ui.theme.SmartPagerTheme
import com.example.ui.theme.TestModeBannerBg
import com.example.ui.theme.TestModeBannerText
import com.example.viewmodel.SmartPagerViewModel
import com.example.viewmodel.WorkspaceMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST be installed before any FirebaseFirestore or Firebase.ai calls
        configureAppCheck(this, intent)
        NotificationHelper.ensureChannels(this)
        enableEdgeToEdge()

        val prefs = PreferencesManager(applicationContext)

        setContent {
            val settings by prefs.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettingsState())
            val scope = rememberCoroutineScope()
            val strings = remember(settings.language) { stringsFor(settings.language) }

            CompositionLocalProvider(LocalStrings provides strings) {
                SmartPagerTheme(
                    themeMode = settings.themeMode,
                    language = settings.language
                ) {
                    SmartPagerRootApp(
                        settings = settings,
                        onSelectLanguage = { lang -> scope.launch { prefs.setLanguage(lang) } },
                        onSelectTheme = { mode -> scope.launch { prefs.setThemeMode(mode) } }
                    )
                }
            }
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun SmartPagerRootApp(
    settings: AppSettingsState,
    onSelectLanguage: (com.example.core.AppLanguage) -> Unit,
    onSelectTheme: (com.example.core.ThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var checkingAutoSignIn by remember { mutableStateOf(Firebase.auth.currentUser == null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { checkingAutoSignIn = false },
                onUnauthenticated = { checkingAutoSignIn = false },
                scope = scope
            )
        } else {
            checkingAutoSignIn = false
        }
    }

    if (checkingAutoSignIn) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        AuthScreen(
            currentLanguage = settings.language,
            onSelectLanguage = onSelectLanguage,
            onAuthSuccess = {}
        )
    } else {
        key(signedInUser.uid) {
            AuthenticatedSmartPagerShell(
                appContext = context.applicationContext,
                firebaseUser = signedInUser,
                settings = settings,
                onSelectLanguage = onSelectLanguage,
                onSelectTheme = onSelectTheme,
                onSignOut = {
                    signOutUser(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedSmartPagerShell(
    appContext: Context,
    firebaseUser: FirebaseUser,
    settings: AppSettingsState,
    onSelectLanguage: (com.example.core.AppLanguage) -> Unit,
    onSelectTheme: (com.example.core.ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalStrings.current
    val vm: SmartPagerViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                SmartPagerViewModel(
                    appContext = appContext,
                    currentUserId = firebaseUser.uid,
                    userRepo = AuthAndUserRepository(db),
                    opsRepo = OperationsRepository(db),
                    alertRepo = AlertDispatchRepository(db)
                )
            }
        }
    )

    val userState by vm.currentUserState.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()
    val unitsState by vm.unitsState.collectAsStateWithLifecycle()
    val soundProfiles by vm.soundProfiles.collectAsStateWithLifecycle()
    val systemSettings by vm.systemSettings.collectAsStateWithLifecycle()
    val directoryUsers by vm.directoryUsers.collectAsStateWithLifecycle()
    val alertsState by vm.alertsState.collectAsStateWithLifecycle()
    val dutyAssignments by vm.dutyAssignments.collectAsStateWithLifecycle()
    val devicesHealth by vm.devicesHealth.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val selectedWorkspace by vm.selectedWorkspace.collectAsStateWithLifecycle()
    val testModeActive by vm.testModeActive.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val clockText by vm.clockText.collectAsStateWithLifecycle()
    val selectedAlertId by vm.selectedAlertId.collectAsStateWithLifecycle()
    val selectedRecipients by vm.selectedAlertRecipients.collectAsStateWithLifecycle()
    val selectedEvents by vm.selectedAlertEvents.collectAsStateWithLifecycle()
    val selectedAudio by vm.selectedAlertAudio.collectAsStateWithLifecycle()
    val pendingAudioRetry by vm.pendingAudioRetry.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearStatusMessage()
        }
    }

    when (val uState = userState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text(strings.loading, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(uState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                            Text(strings.signOut)
                        }
                    }
                }
            }
        }

        is UiState.Success -> {
            val profile = uState.data
            if (profile == null) {
                RegistrationScreen(
                    email = firebaseUser.email.orEmpty(),
                    isBusy = isBusy,
                    errorMessage = statusMessage,
                    onSubmit = { fn, ln, phone, otpOk, termsVer ->
                        vm.registerProfile(fn, ln, phone, otpOk, termsVer)
                    },
                    onSignOut = onSignOut
                )
            } else if (profile.accountStatus == AccountStatus.PENDING_APPROVAL) {
                PendingOrBlockedScreen(
                    isPending = true,
                    userName = profile.fullName,
                    onRefreshDeviceHealth = { vm.refreshDeviceHealth() },
                    onSignOut = onSignOut
                )
            } else if (profile.accountStatus == AccountStatus.SUSPENDED || profile.accountStatus == AccountStatus.BLOCKED) {
                PendingOrBlockedScreen(
                    isPending = false,
                    userName = profile.fullName,
                    onRefreshDeviceHealth = { vm.refreshDeviceHealth() },
                    onSignOut = onSignOut
                )
            } else {
                OperationalMainScaffold(
                    profile = profile,
                    selectedWorkspace = selectedWorkspace,
                    testModeActive = testModeActive,
                    isOnline = isOnline,
                    clockText = clockText,
                    units = (unitsState as? UiState.Success)?.data ?: emptyList(),
                    alerts = (alertsState as? UiState.Success)?.data ?: emptyList(),
                    directoryUsers = directoryUsers,
                    soundProfiles = soundProfiles,
                    dutyAssignments = dutyAssignments,
                    devicesHealth = devicesHealth,
                    auditLogs = auditLogs,
                    systemSettings = systemSettings,
                    snackbarHostState = snackbarHostState,
                    vm = vm,
                    onOpenSettings = { showSettingsDialog = true }
                )

                val allAlerts = (alertsState as? UiState.Success)?.data ?: emptyList()
                val activeAlert = allAlerts.firstOrNull { it.id == selectedAlertId }
                if (activeAlert != null) {
                    BackHandler { vm.selectAlert(null) }
                    AlertDetailSheet(
                        alert = activeAlert,
                        currentUser = profile,
                        recipients = selectedRecipients,
                        events = selectedEvents,
                        audioAttachments = selectedAudio,
                        audioManager = vm.audioManager,
                        canRetryAudio = pendingAudioRetry?.alert?.id == activeAlert.id,
                        onRetryAudio = { vm.retryPendingAudioUpload() },
                        onStopSound = { vm.stopAlertSound(activeAlert.id) },
                        onAcknowledge = { vm.acknowledgeAlert(activeAlert) },
                        onLifecycleAction = { msgType, newStatus, addr, instr, summary ->
                            vm.updateAlertLifecycle(activeAlert, msgType, newStatus, addr, instr, summary)
                        },
                        onDismiss = { vm.selectAlert(null) }
                    )
                }
            }
        }
    }

    if (showSettingsDialog) {
        SettingsDialog(
            currentLanguage = settings.language,
            currentTheme = settings.themeMode,
            onSelectLanguage = onSelectLanguage,
            onSelectTheme = onSelectTheme,
            onSignOut = onSignOut,
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OperationalMainScaffold(
    profile: UserProfile,
    selectedWorkspace: WorkspaceMode?,
    testModeActive: Boolean,
    isOnline: Boolean,
    clockText: String,
    units: List<com.example.model.InterventionUnit>,
    alerts: List<com.example.model.EmergencyAlert>,
    directoryUsers: List<UserProfile>,
    soundProfiles: List<com.example.model.SoundProfile>,
    dutyAssignments: List<com.example.model.DutyAssignment>,
    devicesHealth: List<com.example.model.DeviceHealth>,
    auditLogs: List<com.example.model.AuditLog>,
    systemSettings: com.example.model.SystemSettings,
    snackbarHostState: SnackbarHostState,
    vm: SmartPagerViewModel,
    onOpenSettings: () -> Unit
) {
    val strings = LocalStrings.current

    // Strict role gating for workspace navigation
    val allowedWorkspaces = remember(profile.role) {
        when (profile.userRole) {
            UserRole.SUPER_ADMIN, UserRole.ADMIN -> listOf(
                WorkspaceMode.ADMIN,
                WorkspaceMode.DISPATCHER,
                WorkspaceMode.PERSONNEL
            )
            UserRole.DISPATCHER -> listOf(
                WorkspaceMode.DISPATCHER,
                WorkspaceMode.PERSONNEL
            )
            UserRole.PERSONNEL -> listOf(WorkspaceMode.PERSONNEL)
        }
    }

    val activeMode = selectedWorkspace?.takeIf { it in allowedWorkspaces } ?: allowedWorkspaces.first()

    // Non-default workspace back navigation to primary mode
    if (activeMode != allowedWorkspaces.first()) {
        BackHandler { vm.selectWorkspace(allowedWorkspaces.first()) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    if (testModeActive) {
                        TestModeTopBanner()
                    }
                    TopAppBar(
                        title = {
                            Column {
                                Text(strings.appTitle, maxLines = 1)
                                Text(
                                    text = "${profile.fullName} • ${profile.role}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        },
                        actions = {
                            if (profile.userRole == UserRole.ADMIN || profile.userRole == UserRole.SUPER_ADMIN) {
                                Surface(
                                    color = if (testModeActive) TestModeBannerBg else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = { vm.setTestMode(!testModeActive) },
                                    modifier = Modifier.padding(end = 6.dp).testTag("topbar_test_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Science,
                                            contentDescription = strings.adminTestMode,
                                            tint = if (testModeActive) TestModeBannerText else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (testModeActive) {
                                            Text("TEST", style = MaterialTheme.typography.labelSmall, color = TestModeBannerText, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("topbar_settings_btn")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = strings.settingsTitle)
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen && allowedWorkspaces.size > 1) {
                    NavigationBar {
                        allowedWorkspaces.forEach { mode ->
                            val (label, icon) = workspaceLabelAndIcon(mode, strings)
                            NavigationBarItem(
                                selected = activeMode == mode,
                                onClick = { vm.selectWorkspace(mode) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_mode_${mode.name.lowercase()}")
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
                if (isWideScreen && allowedWorkspaces.size > 1) {
                    NavigationRail {
                        Spacer(Modifier.height(12.dp))
                        allowedWorkspaces.forEach { mode ->
                            val (label, icon) = workspaceLabelAndIcon(mode, strings)
                            NavigationRailItem(
                                selected = activeMode == mode,
                                onClick = { vm.selectWorkspace(mode) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeMode) {
                        WorkspaceMode.ADMIN -> AdminWorkspace(
                            currentUser = profile,
                            users = directoryUsers.ifEmpty { listOf(profile) },
                            units = units,
                            soundProfiles = soundProfiles,
                            alerts = alerts,
                            dutyAssignments = dutyAssignments,
                            devices = devicesHealth,
                            auditLogs = auditLogs,
                            systemSettings = systemSettings,
                            testModeActive = testModeActive,
                            isWideScreen = isWideScreen,
                            onSelectAlert = { vm.selectAlert(it.id) },
                            onSaveUser = { t, fn, ln, ph, r, st, mem, man, duty, multi, tgt, mod, can ->
                                vm.adminSaveUser(t, fn, ln, ph, r, st, mem, man, duty, multi, tgt, mod, can)
                            },
                            onDeleteUser = { vm.adminDeleteUser(it) },
                            onSaveUnit = { id, n, c, g, ord, act, arch, col, snd, mand ->
                                vm.adminSaveUnit(id, n, c, g, ord, act, arch, col, snd, mand)
                            },
                            onDeleteUnit = { vm.adminDeleteUnit(it) },
                            onCreateSound = { n, d, t, rep -> vm.adminCreateSound(n, d, t, rep) },
                            onPreviewSound = { vm.previewSound(it) },
                            onAssignDuty = { u, un, d, w -> vm.adminAssignDuty(u, un, d, w) },
                            onReviewDuty = { assn, st -> vm.adminReviewDuty(assn, st) },
                            onRefreshDeviceHealth = { vm.refreshDeviceHealth() },
                            onUpdateSettings = { ret, dup, otp -> vm.adminUpdateSettings(ret, dup, otp) },
                            onToggleTestMode = { vm.setTestMode(it) },
                            onRunTestDrill = { vm.runComprehensiveTestDrill(it) }
                        )

                        WorkspaceMode.DISPATCHER -> DispatcherWorkspace(
                            currentUser = profile,
                            units = units,
                            alerts = alerts,
                            directoryUsers = directoryUsers,
                            clockText = clockText,
                            isOnline = isOnline,
                            audioManager = vm.audioManager,
                            findDuplicateAlert = { vm.findRecentDuplicateAlert(it) },
                            onDispatchAlert = { primary, tgtUnits, expUsers, addr, land, acc, lat, lng, instr, voice, useAi ->
                                vm.dispatchAlert(primary, tgtUnits, expUsers, addr, land, acc, lat, lng, instr, voice, useAi)
                            },
                            onSelectAlert = { vm.selectAlert(it.id) },
                            isWideScreen = isWideScreen
                        )

                        WorkspaceMode.PERSONNEL -> PersonnelWorkspace(
                            currentUser = profile,
                            units = units,
                            alerts = alerts,
                            dutyAssignments = dutyAssignments,
                            devices = devicesHealth,
                            onSelectAlert = { vm.selectAlert(it.id) },
                            onStopSound = { vm.stopAlertSound(it) },
                            onAcknowledge = { vm.acknowledgeAlert(it) },
                            onUpdateSubscriptions = { subs, avail -> vm.updatePersonalSubscriptions(subs, avail) },
                            onRequestShift = { u, date, win -> vm.requestAvailabilityShift(u, date, win) },
                            onRefreshDeviceHealth = { vm.refreshDeviceHealth() }
                        )
                    }
                }
            }
        }
    }
}

private fun workspaceLabelAndIcon(
    mode: WorkspaceMode,
    strings: com.example.core.AppStrings
) = when (mode) {
    WorkspaceMode.ADMIN -> strings.workspaceAdmin to Icons.Filled.AdminPanelSettings
    WorkspaceMode.DISPATCHER -> strings.workspaceDispatcher to Icons.Filled.Campaign
    WorkspaceMode.PERSONNEL -> strings.workspacePersonnel to Icons.Filled.NotificationsActive
}
