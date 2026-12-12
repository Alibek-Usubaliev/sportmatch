package com.sportmatch.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.sportmatch.ui.screen.AuthScreen
import com.sportmatch.ui.screen.ChampionshipScreen
import com.sportmatch.ui.screen.CreateGameScreen
import com.sportmatch.ui.screen.GameDetailScreen
import com.sportmatch.ui.screen.GamesListScreen
import com.sportmatch.ui.screen.MyGamesScreen
import com.sportmatch.ui.screen.NotificationsScreen
import com.sportmatch.ui.screen.ProfileScreen
import com.sportmatch.ui.screen.RatingScreen
import com.sportmatch.ui.screen.BookingScreen
import com.sportmatch.ui.screen.TeamsScreen
import com.sportmatch.ui.screen.Screen
import com.sportmatch.ui.component.PrototypeNavigationBar
import com.sportmatch.ui.component.PrototypeTopBar
import com.sportmatch.ui.viewmodel.ProfileViewModel
import com.sportmatch.ui.viewmodel.AppSettingsViewModel
import com.sportmatch.ui.viewmodel.NotificationsViewModel
import com.sportmatch.ui.component.formatAmount

@Composable
fun SportMatchNavGraph() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val topLevelRoutes = setOf(
        Screen.GAMES, Screen.CHAMPIONSHIP, Screen.RATING, Screen.MY_GAMES, Screen.PROFILE
    )
    val profileViewModel: ProfileViewModel = hiltViewModel()
    val user by profileViewModel.user.collectAsState()
    val settingsViewModel: AppSettingsViewModel = hiltViewModel()
    val settingsState by settingsViewModel.uiState.collectAsState()
    val notificationsViewModel: NotificationsViewModel = hiltViewModel()
    val notificationsState by notificationsViewModel.uiState.collectAsState()
    val context = LocalContext.current
    var createTournamentRequested by remember { mutableStateOf(false) }

    LaunchedEffect(currentRoute) {
        if (currentRoute in topLevelRoutes) profileViewModel.loadUser()
        else if (currentRoute == Screen.AUTH) profileViewModel.loadUser()
    }
    LaunchedEffect(user?.id) {
        if (user != null) settingsViewModel.loadSettings()
    }
    LaunchedEffect(currentRoute, user?.id) {
        if (user != null && currentRoute != Screen.NOTIFICATIONS) notificationsViewModel.load()
    }

    Scaffold(
        topBar = {
            if (currentRoute in topLevelRoutes) {
                val actionLabel = when (currentRoute) {
                    Screen.GAMES -> "+ Создать игру"
                    Screen.CHAMPIONSHIP -> if (user?.isOwner == true) "+ Турнир" else null
                    else -> null
                }
                PrototypeTopBar(
                    route = currentRoute,
                    user = user,
                    creationFee = settingsState.settings.let {
                        formatAmount(it.gameCreationPrice, it.feeCurrency)
                    }.takeIf { settingsState.hasLoaded },
                    actionLabel = actionLabel,
                    onRoleClick = { navController.navigate(Screen.PROFILE) },
                    unreadNotificationCount = notificationsState.unreadCount,
                    onNotificationsClick = { navController.navigate(Screen.NOTIFICATIONS) },
                    onAction = {
                        when (currentRoute) {
                            Screen.GAMES -> navController.navigate(
                                if (user == null) Screen.PROFILE else Screen.CREATE_GAME
                            )
                            Screen.CHAMPIONSHIP -> createTournamentRequested = true
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (currentRoute in topLevelRoutes) {
                PrototypeNavigationBar(currentRoute) { route ->
                    navController.navigate(route) {
                        popUpTo(Screen.GAMES) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.GAMES,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding)
        ) {
            composable(Screen.AUTH) { AuthScreen(navController) }
            composable(Screen.GAMES) { GamesListScreen(navController) }
            composable(Screen.CHAMPIONSHIP) {
                ChampionshipScreen(
                    createRequested = createTournamentRequested,
                    onCreateRequestConsumed = { createTournamentRequested = false },
                    onNotOwnerCreateRequested = {
                        Toast.makeText(context, "Создавать турниры может только владелец.", Toast.LENGTH_SHORT).show()
                    },
                    onRequireAuth = { navController.navigate(Screen.PROFILE) }
                )
            }
            composable(Screen.RATING) { RatingScreen() }
            composable(Screen.CREATE_GAME) { CreateGameScreen(navController) }
            composable("edit_game/{gameId}") { entry ->
                val gameId = entry.arguments?.getString("gameId") ?: ""
                CreateGameScreen(navController, editGameId = gameId)
            }
            composable("game_detail/{gameId}") { entry ->
                val gameId = entry.arguments?.getString("gameId") ?: ""
                GameDetailScreen(navController, gameId)
            }
            composable("booking/{gameId}") { entry ->
                val gameId = entry.arguments?.getString("gameId") ?: ""
                BookingScreen(navController, gameId)
            }
            composable(Screen.MY_GAMES) { MyGamesScreen(navController) }
            composable(Screen.PROFILE) { ProfileScreen(navController) }
            composable(Screen.NOTIFICATIONS) {
                NotificationsScreen(navController, notificationsViewModel)
            }
            composable("teams/{gameId}") { entry ->
                val gameId = entry.arguments?.getString("gameId") ?: ""
                TeamsScreen(navController, gameId)
            }
        }
    }
}