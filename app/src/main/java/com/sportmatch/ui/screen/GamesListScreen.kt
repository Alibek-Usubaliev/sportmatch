package com.sportmatch.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.SportType
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.viewmodel.GameViewModel
import java.time.format.DateTimeFormatter
import java.time.LocalDateTime
import kotlinx.coroutines.delay

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun GamesListScreen(navController: NavHostController) {
    val viewModel: GameViewModel = hiltViewModel()
    val games by viewModel.games.collectAsState()
    val error by viewModel.error.collectAsState()
    val isLoading by viewModel.isLoadingGames.collectAsState()
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedSport by remember { mutableStateOf<SportType?>(null) }
    var currentTime by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        viewModel.loadActiveGames()
        while (true) {
            delay(60_000L)
            currentTime = LocalDateTime.now()
        }
    }

    val filteredGames = games.filter { game ->
        game.matchStartAt.isAfter(currentTime) &&
            game.registrationDeadline.isAfter(currentTime) &&
            (searchQuery.isEmpty() ||
                game.title.contains(searchQuery, ignoreCase = true) ||
                game.location.contains(searchQuery, ignoreCase = true) ||
                game.sport.displayName(context).contains(searchQuery, ignoreCase = true))
    }.filter { game ->
        selectedSport == null || game.sport == selectedSport
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Поиск игры или площадки…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSport == null,
                    onClick = { selectedSport = null },
                    label = { Text("Все") }
                )
                SportType.values().forEach { sport ->
                    FilterChip(
                        selected = selectedSport == sport,
                        onClick = { selectedSport = sport },
                        label = { Text(sport.displayName(context)) }
                    )
                }
            }
            error?.let {
                Column {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    Button(onClick = viewModel::loadActiveGames) { Text("Повторить") }
                }
            }
            if (isLoading && filteredGames.isEmpty()) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else if (filteredGames.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (searchQuery.isBlank() && selectedSport == null) "Сейчас нет доступных игр" else "Игры не найдены",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Измените фильтр или попробуйте позже.", color = SportMatchColors.Muted)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredGames, key = { it.id }) { game ->
                        GameCard(game = game, onClick = {
                            navController.navigate("game_detail/${game.id}")
                        })
                    }
                }
            }
        }
    }
}

@Composable
fun GameCard(game: Game, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card),
        shape = MaterialTheme.shapes.large
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(color = Color(0xFFECFDF5), shape = CircleShape) {
                        Text(
                            "${game.sport.icon} ${game.sport.displayName(LocalContext.current)}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            color = SportMatchColors.EmeraldDark,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(color = Color(0xFFF1F5F9), shape = CircleShape) {
                        Text(
                            if (game.isRandomTeams) "⚖️ Баланс по рейтингу" else "⚽ Ручной подбор команд",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            color = SportMatchColors.Muted,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatAmount(game.pricePerSlot, game.currency),
                        color = SportMatchColors.EmeraldDark,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text("за 1 место", color = SportMatchColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                game.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2
            )
            Text("📍 ${game.location}", color = SportMatchColors.Muted, maxLines = 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "📅 ${game.matchStartAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd • HH:mm"))}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Запись до ${game.registrationDeadline.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SportMatchColors.Muted
                )
            }
            Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Занято мест: ${game.maxPlayers - game.freeSpots}/${game.maxPlayers}",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Свободно: ${game.freeSpots.coerceAtLeast(0)}",
                        color = SportMatchColors.EmeraldDark,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            LinearProgressIndicator(
                progress = {
                    ((game.maxPlayers - game.freeSpots).toFloat() / game.maxPlayers.coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth(),
                color = SportMatchColors.Emerald
            )
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = game.isRegistrationOpen()
            ) {
                Text(
                    if (game.isRegistrationOpen()) "Записаться • ${formatAmount(game.pricePerSlot, game.currency)}"
                    else if (game.freeSpots <= 0) "Мест нет"
                    else "Регистрация закрыта"
                )
            }
        }
    }
}