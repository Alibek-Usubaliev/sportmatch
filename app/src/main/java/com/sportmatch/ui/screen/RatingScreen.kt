package com.sportmatch.ui.screen

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.hilt.navigation.compose.hiltViewModel
import com.sportmatch.ui.viewmodel.ProfileViewModel
import com.sportmatch.domain.model.LeaderboardEntry
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.LeaderboardSort
import com.sportmatch.ui.viewmodel.RatingViewModel
import java.util.Locale

private fun Double.rating(): String = "%.1f".format(this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatingScreen() {
    val viewModel: RatingViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsState()
    val profileViewModel: ProfileViewModel = hiltViewModel()
    val profile by profileViewModel.user.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    fun copyPlayerId(shortId: String) {
        clipboardManager.setText(AnnotatedString(shortId))
        Toast.makeText(context, "ID скопирован", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(Unit) {
        viewModel.load()
        profileViewModel.loadUser()
    }

    SportMatchTheme {
        Scaffold { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.error?.let { error ->
                    item(key = "error") {
                        Column {
                            Text(error, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = viewModel::load) { Text("Повторить") }
                        }
                    }
                }

                item(key = "me") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "ВАШ ПРОФИЛЬ ИГРОКА",
                                style = MaterialTheme.typography.labelMedium,
                                color = SportMatchColors.EmeraldDark
                            )
                            val me = state.me
                            if (me == null) {
                                Text(
                                    if (state.isLoading) "Загрузка…" else "Рейтинг пока недоступен.",
                                    color = SportMatchColors.Muted
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${me.name}${profile?.age?.let { ", $it лет" }.orEmpty()}",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            "${Locale.getDefault().displayCountry.ifBlank { "Регион не указан" }} • Личный рейтинг эффективности",
                                            color = SportMatchColors.Muted
                                        )
                                    }
                                    Surface(
                                        color = Color(0xFFECFDF5),
                                        shape = RoundedCornerShape(24.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA7F3D0))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                me.rating.rating(),
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = SportMatchColors.EmeraldDark,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text("/ 10.0", color = SportMatchColors.EmeraldDark)
                                        }
                                    }
                                }
                                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(22.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        Stat("Матчей", me.matchesPlayed.toString())
                                        Stat("Побед", "${me.winRatePercent}%")
                                        Stat("Всего побед", me.wins.toString())
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "balancer") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("⚖️ Сбалансированные составы по рейтингу", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Делит игроков ближайшего матча на 2 равные по силе команды.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SportMatchColors.Muted
                            )
                            Button(
                                onClick = viewModel::balanceTeams,
                                enabled = state.visibleEntries.size >= 2,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Сформировать 2 равные команды") }
                            state.balanced?.let { teams ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TeamColumn("Команда А", teams.averageA, teams.teamA, Color(0xFFD1FAE5), Modifier.weight(1f))
                                    TeamColumn("Команда Б", teams.averageB, teams.teamB, Color(0xFFE2E8F0), Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.search,
                            onValueChange = viewModel::setSearch,
                            label = { Text("Поиск игрока") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LeaderboardSort.values().forEach { option ->
                                FilterChip(
                                    selected = state.sort == option,
                                    onClick = { viewModel.setSort(option) },
                                    label = { Text(option.label) }
                                )
                            }
                        }
                    }
                }

                item(key = "leaderboard-title") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("ТАБЛИЦА ЛИДЕРОВ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Игроков: ${state.visibleEntries.size}", color = SportMatchColors.Muted)
                        }
                    }
                }
                if (state.isLoading && state.entries.isEmpty()) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                itemsIndexed(state.visibleEntries, key = { _, entry -> "player-${entry.id}" }) { index, entry ->
                    LeaderboardRow(
                        index + 1,
                        entry,
                        entry.id == state.currentUserId,
                        onClick = { viewModel.openPlayerDetails(entry) },
                        onCopyId = ::copyPlayerId
                    )
                }
            }
        }
    }

    state.selectedPlayer?.let { player ->
        AlertDialog(
            onDismissRequest = viewModel::closePlayerDetails,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(player.name, fontWeight = FontWeight.ExtraBold)
                    player.shortId?.let { CopyablePlayerId(it, onClick = { copyPlayerId(it) }) }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Текущий рейтинг: ${player.rating.rating()} / 10")
                    Text("Сыграно матчей: ${player.matchesPlayed}")
                    Text("Побед: ${player.wins} (${player.winRatePercent}%)")
                    Text("Полученные оценки:")
                    when {
                        state.isLoadingPlayerRatings -> CircularProgressIndicator()
                        state.playerRatingsError != null -> Text(
                            state.playerRatingsError.orEmpty(),
                            color = MaterialTheme.colorScheme.error
                        )
                        state.receivedRatings.isEmpty() -> Text(
                            "Оценок пока нет.",
                            color = SportMatchColors.Muted
                        )
                        else -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            state.receivedRatings.forEach { rating ->
                                Text("★ ${rating.score} / 10")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::closePlayerDetails) { Text("Закрыть") }
            }
        )
    }
}

@Composable
private fun CopyablePlayerId(shortId: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        color = Color(0xFFEFF6FF),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                shortId,
                style = MaterialTheme.typography.labelSmall,
                color = SportMatchColors.EmeraldDark,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Скопировать ID",
                modifier = Modifier.size(14.dp),
                tint = SportMatchColors.EmeraldDark
            )
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = SportMatchColors.Muted)
        Text(value, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TeamColumn(
    title: String,
    average: Double,
    players: List<LeaderboardEntry>,
    background: Color,
    modifier: Modifier
) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = background)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("$title  ★ ${average.rating()}", fontWeight = FontWeight.Bold)
            players.forEach { player ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(player.name, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(player.rating.rating(), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    position: Int,
    entry: LeaderboardEntry,
    isMe: Boolean,
    onClick: () -> Unit,
    onCopyId: (String) -> Unit
) {
    val badge = when (position) {
        1 -> "🥇"
        2 -> "🥈"
        3 -> "🥉"
        else -> "#$position"
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (isMe) Color(0xFFF0FDF8) else SportMatchColors.Card),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                badge,
                modifier = Modifier.padding(end = 4.dp),
                fontWeight = FontWeight.Bold,
                color = if (position > 3) SportMatchColors.Muted else SportMatchColors.Ink
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (isMe) "${entry.name} (Вы)" else entry.name,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                entry.shortId?.let { CopyablePlayerId(it, onClick = { onCopyId(it) }) }
                Text(
                    "${entry.matchesPlayed} игр • ${entry.winRatePercent}% побед",
                    style = MaterialTheme.typography.bodySmall,
                    color = SportMatchColors.Muted
                )
            }
            Surface(color = Color(0xFFF1F5F9), shape = CircleShape) {
                Text(
                    "★ ${entry.rating.rating()}",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
