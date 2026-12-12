package com.sportmatch.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.sportmatch.ui.component.displayPersonName
import com.sportmatch.ui.theme.SportMatchColors
import java.time.format.DateTimeFormatter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.ArrowBack
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.SportType
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.GameViewModel
import com.sportmatch.ui.viewmodel.RatingViewModel
import java.time.LocalDateTime

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun GameDetailScreen(navController: NavHostController, gameId: String) {
    val viewModel: GameViewModel = hiltViewModel()
    val ratingViewModel: RatingViewModel = hiltViewModel()
    val games by viewModel.games.collectAsState()
    val error by viewModel.error.collectAsState()
    val ratingState by ratingViewModel.uiState.collectAsState()
    val bookingState by viewModel.bookingState.collectAsState()
    val isUpdatingGameStatus by viewModel.isUpdatingGameStatus.collectAsState()
    val game = games.find { it.id == gameId }
    val isOrganizer = game?.adminId == viewModel.currentUserId
    val currentUserNickname = viewModel.currentUserNickname
    val canRate = isOrganizer || game?.bookedPlayers?.any {
        it.participantNickname == currentUserNickname && it.isConfirmed
    } == true
    var selectedWinners by remember(gameId) { mutableStateOf<Set<String>>(emptySet()) }
    val backStackEntry by navController.currentBackStackEntryAsState()

    LaunchedEffect(gameId) { viewModel.loadGame(gameId) }
    LaunchedEffect(gameId, backStackEntry?.destination?.route, viewModel.currentUserId) {
        if (backStackEntry?.destination?.route == "game_detail/{gameId}" &&
            viewModel.currentUserId != null
        ) {
            viewModel.checkBooking(gameId)
        }
    }
    LaunchedEffect(gameId, game?.status) {
        if (game?.status == Game.STATUS_IN_PROGRESS || game?.status == Game.STATUS_COMPLETED) {
            ratingViewModel.loadRatingsForGame(gameId)
        }
    }
    LaunchedEffect(gameId, ratingState.gameWinners) {
        selectedWinners = ratingState.gameWinners
    }

    if (game == null) {
        SportMatchTheme {
            Scaffold(
                topBar = { TopAppBar(title = { Text(text = "Игра") }) }
            ) { padding ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding)
                ) {
                    Text(text = error ?: "Загрузка игры…", style = MaterialTheme.typography.titleLarge)
                    if (error != null) {
                        Button(onClick = { viewModel.loadGame(gameId) }) { Text("Повторить") }
                    }
                }
            }
        }
        return
    }

    SportMatchTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = game.title) },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.ArrowBack,
                                contentDescription = "Назад"
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd • HH:mm")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    text = when (game.status) {
                        Game.STATUS_IN_PROGRESS -> "Игра проводится"
                        Game.STATUS_COMPLETED -> "Игра завершена"
                        "closed" -> "Регистрация закрыта"
                        else -> "Регистрация открыта"
                    },
                    color = SportMatchColors.EmeraldDark,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                if (isOrganizer) {
                    if (game.status == "open" || game.status == "closed") {
                        OutlinedButton(
                            onClick = { navController.navigate("edit_game/$gameId") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Изменить игру")
                        }
                    }
                    when (game.status) {
                        "open", "closed" -> Button(
                            onClick = { viewModel.updateGameStatus(gameId, Game.STATUS_IN_PROGRESS) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isUpdatingGameStatus && game.bookedPlayers.sumOf { it.slotsCount } > 0
                        ) {
                            Text(
                                when {
                                    isUpdatingGameStatus -> "Запуск…"
                                    game.bookedPlayers.sumOf { it.slotsCount } == 0 -> "Нет участников для начала"
                                    else -> "Начать игру"
                                }
                            )
                        }
                        Game.STATUS_IN_PROGRESS -> Button(
                            onClick = { viewModel.updateGameStatus(gameId, Game.STATUS_COMPLETED) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isUpdatingGameStatus
                        ) {
                            Text(if (isUpdatingGameStatus) "Завершение…" else "Завершить игру")
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(color = Color(0xFFECFDF5), shape = CircleShape) {
                                Text(
                                    "${game.sport.icon} ${game.sport.displayName(context)}",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    color = SportMatchColors.EmeraldDark,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    formatAmount(game.pricePerSlot, game.currency),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SportMatchColors.EmeraldDark,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text("за 1 место", style = MaterialTheme.typography.bodySmall, color = SportMatchColors.Muted)
                            }
                        }
                        Text(game.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        Text("📍 ${game.location}", color = SportMatchColors.Muted)
                        Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(22.dp)) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailRow("📅 Начало", game.matchStartAt.format(dateFormat))
                                DetailRow("🔒 Запись до", game.registrationDeadline.format(dateFormat))
                                DetailRow("💰 Стоимость игры", formatAmount(game.totalCost, game.currency))
                                DetailRow("🎫 Свободно", "${game.freeSpots.coerceAtLeast(0)} / ${game.maxPlayers}")
                                DetailRow("👤 Организатор", displayPersonName(game.adminName))
                                DetailRow("🎲 Рандом команд", if (game.isRandomTeams) "Включён" else "Выключен")
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "УЧАСТНИКИ (${game.bookedPlayers.sumOf { it.slotsCount }})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SportMatchColors.Muted
                        )
                        if (game.bookedPlayers.isEmpty()) {
                            Text("Пока никто не записан. Станьте первым!", color = SportMatchColors.Muted)
                        }
                        game.bookedPlayers.forEachIndexed { index, participant ->
                            val guest = participant.guestName?.takeIf { it.isNotBlank() }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${index + 1}. ${displayPersonName(participant.userName)}",
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (guest != null) {
                                        Text("+ друг: $guest", color = SportMatchColors.Muted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Text(
                                    if (participant.isConfirmed) "✅ ${participant.slotsCount} мест." else "⏳ ${participant.slotsCount} мест.",
                                    color = if (participant.isConfirmed) SportMatchColors.EmeraldDark else Color(0xFF92400E),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (canRate &&
                    (game.status == Game.STATUS_IN_PROGRESS || game.status == Game.STATUS_COMPLETED)
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Оценки игроков",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            ratingState.ratingError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                            }
                            val rateablePlayers = game.bookedPlayers
                                .filter { it.isConfirmed && it.participantNickname != null && it.participantNickname != currentUserNickname }
                                .distinctBy { it.participantNickname }
                            if (rateablePlayers.isEmpty()) {
                                Text("Пока нет подтверждённых участников для оценки.", color = SportMatchColors.Muted)
                            }
                            rateablePlayers.forEach { participant ->
                                val savedRating = ratingState.ratingsForGame.firstOrNull {
                                    it.ratedUserId == participant.participantNickname &&
                                        it.ratedByUserId == currentUserNickname
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(displayPersonName(participant.userName), fontWeight = FontWeight.Bold)
                                    if (savedRating != null) {
                                        Text(
                                            "Ваша оценка: ${savedRating.score} / 10",
                                            color = SportMatchColors.EmeraldDark
                                        )
                                    } else {
                                        var score by remember(gameId, currentUserNickname, participant.participantNickname) {
                                            mutableIntStateOf(10)
                                        }
                                        Text("Оценка: $score / 10")
                                        Slider(
                                            value = score.toFloat(),
                                            onValueChange = { score = it.toInt() },
                                            valueRange = 1f..10f,
                                            steps = 8,
                                            enabled = ratingState.savingRatedUserId == null
                                        )
                                        Button(
                                            onClick = {
                                                participant.participantNickname?.let { nickname ->
                                                    ratingViewModel.ratePlayer(gameId, nickname, score)
                                                }
                                            },
                                            enabled = ratingState.savingRatedUserId == null,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                if (ratingState.savingRatedUserId == participant.participantNickname) {
                                                    "Сохранение оценки…"
                                                } else {
                                                    "Выставить оценку"
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (isOrganizer && game.status == Game.STATUS_COMPLETED) {
                                    Text(
                                        "Отметьте победителей матча",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    game.bookedPlayers
                                        .filter { it.isConfirmed && it.participantNickname != null }
                                        .distinctBy { it.participantNickname }
                                        .forEach { participant ->
                                            val participantNickname = participant.participantNickname ?: return@forEach
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = participantNickname in selectedWinners,
                                                    onCheckedChange = { selected ->
                                                        selectedWinners = if (selected) {
                                                            selectedWinners + participantNickname
                                                        } else {
                                                            selectedWinners - participantNickname
                                                        }
                                                    },
                                                    enabled = !ratingState.isSavingGameWinners
                                                )
                                                Text(
                                                    displayPersonName(participant.userName),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    Button(
                                        onClick = {
                                            ratingViewModel.saveGameWinners(gameId, selectedWinners)
                                        },
                                        enabled = !ratingState.isSavingGameWinners,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            if (ratingState.isSavingGameWinners) {
                                                "Сохраняем победителей…"
                                            } else {
                                                "Сохранить победителей"
                                            }
                                        )
                                    }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (viewModel.currentUserId == null) {
                            navController.navigate(Screen.PROFILE)
                        } else {
                            navController.navigate("booking/$gameId")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    enabled = game.isRegistrationOpen() &&
                        (viewModel.currentUserId == null ||
                            bookingState.checked && bookingState.existing == null &&
                            !bookingState.isSaving && bookingState.error == null)
                ) {
                    Text(
                        text = when {
                            !game.isRegistrationOpen() -> "Регистрация закрыта"
                            bookingState.existing != null -> "Вы уже записаны"
                            viewModel.currentUserId != null && !bookingState.checked -> "Проверка записи…"
                            viewModel.currentUserId == null -> "Войти, чтобы записаться"
                            else -> "Записаться на матч"
                        },
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = SportMatchColors.Muted)
        Text(value, fontWeight = FontWeight.Bold)
    }
}