package com.example.hifa.franco.calegari

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.hifa.franco.calegari.core.notifications.CalendarReminderScheduler
import com.example.hifa.franco.calegari.core.notifications.NotificationHelper
import com.example.hifa.franco.calegari.core.notifications.PartnerNotificationsScheduler
import com.example.hifa.franco.calegari.ui.components.AppUpdateDialog
import com.example.hifa.franco.calegari.ui.components.ConnectivitySyncBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.screens.agenda.AgendaScreen
import com.example.hifa.franco.calegari.ui.screens.auth.AuthScreen
import com.example.hifa.franco.calegari.ui.screens.dashboard.DashboardScreen
import com.example.hifa.franco.calegari.ui.screens.economy.EconomyScreen
import com.example.hifa.franco.calegari.ui.screens.hub.*
import com.example.hifa.franco.calegari.ui.screens.onboarding.CoupleLinkScreen
import com.example.hifa.franco.calegari.ui.screens.onboarding.CoupleProfileScreen
import com.example.hifa.franco.calegari.ui.screens.profile.BugReportScreen
import com.example.hifa.franco.calegari.ui.screens.profile.ProfileSettingsScreen
import com.example.hifa.franco.calegari.ui.theme.HifaTheme
import com.example.hifa.franco.calegari.ui.viewmodel.AppGate
import com.example.hifa.franco.calegari.ui.viewmodel.SessionViewModel

private data class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val mainTabs = listOf(
    MainTab("dashboard", "Inicio", Icons.Rounded.Home),
    MainTab("economy", "Economía", Icons.Rounded.AccountBalanceWallet),
    MainTab("agenda", "Agenda", Icons.Rounded.Checklist),
    MainTab("nosotros", "Nosotros", Icons.Rounded.Favorite),
    MainTab("profile", "Perfil", Icons.Rounded.Person)
)

private val mainTabRoutes = mainTabs.map { it.route }.toSet()

class MainActivity : ComponentActivity() {
    private val deepLinkPairCode = MutableStateFlow<String?>(null)
    private val shortcutTargetRoute = MutableStateFlow<String?>(null)
    private val openUpdatePrompt = MutableStateFlow(false)

    private fun handleIncomingIntent(intent: Intent?) {
        val code = intent?.data?.getQueryParameter("pair")
            ?.trim()
            ?.uppercase()
            ?.takeIf { it.isNotBlank() }
        if (code != null) {
            deepLinkPairCode.value = code
        }
        val targetRoute = HifaShortcutRouter.resolveTargetRoute(intent)
        if (targetRoute != null) {
            shortcutTargetRoute.value = targetRoute
        }
        if (intent?.getBooleanExtra(NotificationHelper.EXTRA_OPEN_APP_UPDATE, false) == true) {
            openUpdatePrompt.value = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        val app = application as HifaApp

        setContent {
            val sessionVm: SessionViewModel = viewModel(
                factory = SessionViewModel.Factory(
                    app.container.repository,
                    app.container.unauthorizedInterceptor,
                    app.container.chunkedSyncManager
                )
            )
            val uiState by sessionVm.uiState.collectAsState()
            val updateState by app.container.appUpdateController.uiState.collectAsState()
            val isOnline by app.container.chunkedSyncManager.isOnline.collectAsState()
            val syncState by app.container.chunkedSyncManager.state.collectAsState()
            val incomingPairCode by deepLinkPairCode.collectAsState()
            val incomingShortcutRoute by shortcutTargetRoute.collectAsState()
            val requestOpenUpdate by openUpdatePrompt.collectAsState()
            val context = LocalContext.current
            var askedNotifPermThisSession by remember { mutableStateOf(false) }

            val notifPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(Unit) {
                app.container.appUpdateController.checkForUpdates(manual = false)
            }

            LaunchedEffect(requestOpenUpdate) {
                if (requestOpenUpdate) {
                    openUpdatePrompt.value = false
                    app.container.appUpdateController.checkForUpdates(manual = false, forceDialog = true)
                }
            }

            LaunchedEffect(incomingPairCode) {
                val code = incomingPairCode
                if (!code.isNullOrBlank()) {
                    sessionVm.setPendingInviteCode(code)
                    deepLinkPairCode.value = null
                }
            }

            LaunchedEffect(uiState.gate, uiState.user?.notifications_enabled) {
                val notifEnabled = uiState.user?.notifications_enabled == 1
                if (uiState.gate == AppGate.MAIN && notifEnabled) {
                    PartnerNotificationsScheduler.schedulePeriodic(context)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !askedNotifPermThisSession &&
                        !NotificationHelper.hasNotificationPermission(context)
                    ) {
                        askedNotifPermThisSession = true
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else if (uiState.gate == AppGate.AUTH) {
                    PartnerNotificationsScheduler.cancel(context)
                    CalendarReminderScheduler.cancelAll(context)
                } else if (!notifEnabled) {
                    PartnerNotificationsScheduler.cancel(context)
                    CalendarReminderScheduler.cancelAll(context)
                }
            }

            HifaTheme(themePreference = uiState.theme) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    when (uiState.gate) {
                        AppGate.LOADING -> {
                            HifaLoadingBox("Conectando con Hifa...")
                        }

                        AppGate.AUTH -> {
                            AuthScreen(
                                isBusy = uiState.isBusy,
                                error = uiState.error,
                                pendingInviteCode = uiState.pendingInviteCode,
                                onClearError = sessionVm::clearMessages,
                                onLogin = sessionVm::login,
                                onRegister = { firstName, lastName, age, email, password, avatarUri ->
                                    sessionVm.register(
                                        context = context,
                                        firstName = firstName,
                                        lastName = lastName,
                                        age = age,
                                        email = email,
                                        password = password,
                                        avatarUri = avatarUri
                                    )
                                }
                            )
                        }

                        AppGate.COUPLE_LINK -> {
                            val user = uiState.user
                            if (user == null) {
                                HifaLoadingBox("Cargando tu cuenta...")
                            } else {
                                CoupleLinkScreen(
                                    user = user,
                                    isBusy = uiState.isBusy,
                                    error = uiState.error,
                                    statusMessage = uiState.statusMessage,
                                    initialPartnerCode = uiState.pendingInviteCode,
                                    onClearMessages = sessionVm::clearMessages,
                                    onRegenerateCode = sessionVm::regeneratePairCode,
                                    onLinkCouple = sessionVm::linkCouple,
                                    onRefresh = sessionVm::bootstrap,
                                    onLogout = sessionVm::logout
                                )
                            }
                        }

                        AppGate.COUPLE_PROFILE -> {
                            val user = uiState.user
                            if (user == null) {
                                HifaLoadingBox("Cargando perfil...")
                            } else {
                                CoupleProfileScreen(
                                    user = user,
                                    partner = uiState.partner,
                                    couple = uiState.couple,
                                    isBusy = uiState.isBusy,
                                    error = uiState.error,
                                    statusMessage = uiState.statusMessage,
                                    onClearMessages = sessionVm::clearMessages,
                                    onRefresh = sessionVm::bootstrap,
                                    onSave = { relStart, motto, tastes ->
                                        sessionVm.saveCoupleProfile(relStart, motto, tastes)
                                    },
                                    onLogout = sessionVm::logout,
                                    isStandaloneOnboarding = true
                                )
                            }
                        }

                        AppGate.MAIN -> {
                            val user = uiState.user
                            if (user == null) {
                                HifaLoadingBox("Cargando espacio de pareja...")
                            } else {
                                val navController = rememberNavController()
                                val backStackEntry by navController.currentBackStackEntryAsState()
                                val currentDestination = backStackEntry?.destination
                                val showBottomBar = currentDestination?.route in mainTabRoutes

                                fun navigateTarget(target: String) {
                                    if (target in mainTabRoutes) {
                                        navController.navigate(target) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    } else {
                                        navController.navigate(target) {
                                            launchSingleTop = true
                                        }
                                    }
                                }

                                LaunchedEffect(incomingShortcutRoute) {
                                    val route = incomingShortcutRoute
                                    if (!route.isNullOrBlank()) {
                                        shortcutTargetRoute.value = null
                                        if (route in mainTabRoutes) {
                                            navigateTarget(route)
                                        } else {
                                            navController.navigate(route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    inclusive = false
                                                }
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                }

                                Scaffold(
                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                    bottomBar = {
                                        androidx.compose.foundation.layout.Column {
                                            ConnectivitySyncBanner(
                                                isOnline = isOnline,
                                                syncState = syncState,
                                                hasBottomNavigationBar = showBottomBar
                                            )
                                            if (showBottomBar) {
                                                NavigationBar {
                                                    mainTabs.forEach { tab ->
                                                        val selected = currentDestination?.hierarchy?.any {
                                                            it.route == tab.route
                                                        } == true
                                                        NavigationBarItem(
                                                            selected = selected,
                                                            onClick = { navigateTarget(tab.route) },
                                                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                                                            label = { Text(tab.label, maxLines = 1) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                ) { innerPadding ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(innerPadding)
                                    ) {
                                        NavHost(
                                            navController = navController,
                                            startDestination = "dashboard"
                                        ) {
                                            composable("dashboard") {
                                                DashboardScreen(
                                                    repo = app.container.repository,
                                                    currency = uiState.currency,
                                                    notifications = uiState.notifications,
                                                    unreadCount = uiState.unreadNotificationsCount,
                                                    onMarkNotificationsRead = sessionVm::markNotificationsRead,
                                                    onRefreshSession = sessionVm::bootstrap,
                                                    onNavigateToTab = { route -> navigateTarget(route) },
                                                    syncRevision = syncState.syncRevision
                                                )
                                            }
                                            composable("economy") {
                                                EconomyScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    partner = uiState.partner,
                                                    currency = uiState.currency,
                                                    syncRevision = syncState.economyProductsRevision
                                                )
                                            }
                                            composable("agenda") {
                                                AgendaScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    partner = uiState.partner,
                                                    currency = uiState.currency,
                                                    debugMode = uiState.debugMode,
                                                    syncRevision = syncState.syncRevision,
                                                    economyProductsRevision = syncState.economyProductsRevision
                                                )
                                            }
                                            composable("nosotros") {
                                                NosotrosHubScreen(
                                                    onOpenTool = { route -> navigateTarget(route) }
                                                )
                                            }
                                            composable("profile") {
                                                ProfileSettingsScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    partner = uiState.partner,
                                                    couple = uiState.couple,
                                                    isBusy = uiState.isBusy,
                                                    error = uiState.error,
                                                    statusMessage = uiState.statusMessage,
                                                    onClearMessages = sessionVm::clearMessages,
                                                    onSaveUserSettings = { fn, ln, age, email, theme, lang, curr, notif, pass, avatar ->
                                                        sessionVm.updateUserSettings(
                                                            context = context,
                                                            firstName = fn,
                                                            lastName = ln,
                                                            age = age,
                                                            email = email,
                                                            theme = theme,
                                                            language = lang,
                                                            currency = curr,
                                                            notificationsEnabled = notif,
                                                            newPassword = pass,
                                                            avatarUri = avatar
                                                        )
                                                    },
                                                    onSaveCoupleProfile = { relStart, motto, tastes ->
                                                        sessionVm.saveCoupleProfile(relStart, motto, tastes)
                                                    },
                                                    debugMode = uiState.debugMode,
                                                    onSetDebugMode = sessionVm::setDebugMode,
                                                    appUpdateController = app.container.appUpdateController,
                                                    chunkedSyncManager = app.container.chunkedSyncManager,
                                                    onOpenBugReport = { navigateTarget("bug_report") },
                                                    onRefresh = sessionVm::bootstrap,
                                                    onLogout = sessionVm::logout
                                                )
                                            }
                                            composable("bug_report") {
                                                BugReportScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    chunkedSyncManager = app.container.chunkedSyncManager,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }

                                            // Hub sub-screens
                                            composable("daily") {
                                                DailyQuestionScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    partner = uiState.partner,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("notitas") {
                                                NotitasAndNotesScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("plans") {
                                                PlansScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("roulettes") {
                                                RoulettesScreen(
                                                    repo = app.container.repository,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("kamasutra") {
                                                KamasutraGameScreen(
                                                    repo = app.container.repository,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("cravings") {
                                                CravingsScreen(
                                                    repo = app.container.repository,
                                                    user = user,
                                                    partner = uiState.partner,
                                                    currency = uiState.currency,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("goals") {
                                                GoalsScreen(
                                                    repo = app.container.repository,
                                                    currency = uiState.currency,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("capsules") {
                                                CapsulesScreen(
                                                    repo = app.container.repository,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("notebooks") {
                                                NotebooksScreen(
                                                    repo = app.container.repository,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                            composable("cycle") {
                                                CycleScreen(
                                                    repo = app.container.repository,
                                                    onBack = { navController.popBackStack() }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AppUpdateDialog(
                        state = updateState,
                        controller = app.container.appUpdateController
                    )
                }
            }
        }
    }
}
