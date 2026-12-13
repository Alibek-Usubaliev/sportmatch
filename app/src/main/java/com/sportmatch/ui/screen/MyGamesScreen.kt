package com.sportmatch.ui.screen

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.TournamentRegistration
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.component.paymentReviewItems
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.GameViewModel
import com.sportmatch.ui.viewmodel.PaymentReviewViewModel
import com.sportmatch.ui.screen.Screen

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun MyGamesScreen(navController: NavHostController) {
    val viewModel: GameViewModel = hiltViewModel()
    val reviewViewModel: PaymentReviewViewModel = hiltViewModel()
    val myBookings by viewModel.myBookings.collectAsState()
    val myCreatedGames by viewModel.myCreatedGames.collectAsState()
    val error by viewModel.error.collectAsState()
    val bookingActions by viewModel.bookingManagementState.collectAsState()
    val review by reviewViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cancellationTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var gameCancellationTarget by remember { mutableStateOf<Game?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadMyGames()
        reviewViewModel.load()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadMyGames()
                reviewViewModel.load()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(review.message) {
        review.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            reviewViewModel.consumeMessage()
            viewModel.loadMyGames()
        }
    }

    SportMatchTheme {
        Scaffold { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                (error ?: review.error)?.let { message ->
                    item(key = "error") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(message, color = MaterialTheme.colorScheme.error)
                            Button(onClick = {
                                viewModel.loadMyGames()
                                reviewViewModel.load()
                            }) { Text("Повторить") }
                        }
                    }
                }

                paymentReviewItems(review, reviewViewModel)

                if (review.myRegistrations.isNotEmpty()) {
                    item(key = "registrations-title") {
                        SectionTitle("Мои заявки в чемпионатах")
                    }
                    items(review.myRegistrations, key = { "my-reg-${it.registration.id}" }) { item ->
                        val registration = item.registration
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card),
                            shape = RoundedCornerShape(28.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA7F3D0))
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val statusColor = when {
                                    registration.isApproved -> SportMatchColors.EmeraldDark
                                    registration.isPending -> Color(0xFF92400E)
                                    else -> MaterialTheme.colorScheme.error
                                }
                                Surface(
                                    color = when {
                                        registration.isApproved -> Color(0xFFECFDF5)
                                        registration.isPending -> Color(0xFFFFFBEB)
                                        else -> Color(0xFFFFF1F2)
                                    },
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(
                                        "${registrationBadge(registration)} • ${formatAmount(registration.feePaid, registration.currency)}",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        color = statusColor,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                }
                                Text(
                                    "Команда «${registration.teamName}»",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                                )
                                Text(item.tournamentTitle, color = SportMatchColors.Muted)
                                Text("Взнос: ${formatAmount(registration.feePaid, registration.currency)}")
                                if (registration.squadPlayers.isNotEmpty()) {
                                    Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(22.dp)) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "Состав (${registration.squadPlayers.size} игроков):",
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                            )
                                            Text(
                                                registration.squadPlayers.joinToString(", "),
                                                color = SportMatchColors.Muted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "bookings-title") {
                    SectionTitle("Мои записи")
                }
                if (myBookings.isEmpty()) {
                    item(key = "bookings-empty") {
                        EmptyBookingsCard(
                            onGames = { navController.navigate(Screen.GAMES) },
                            onTournaments = { navController.navigate(Screen.CHAMPIONSHIP) }
                        )
                    }
                } else {
                    items(myBookings, key = { "booking-${it.id}" }) { booking ->
                        val game = booking.game
                        val bookingLines = buildList {
                            game?.let {
                                add("${it.sport.icon} ${it.sport.displayName(context)}")
                                add("📅 ${it.matchStartAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}")
                                add("📍 ${it.location}")
                            }
                            add("Мест: ${booking.slotsCount}")
                            add(
                                "💰 ${formatAmount(
                                    booking.amount.takeIf { it > 0 } ?: (game?.pricePerSlot ?: 0.0) * booking.slotsCount,
                                    booking.currency ?: game?.currency.orEmpty()
                                )}"
                            )
                            add(bookingStatus(booking.paymentStatus))
                            if (game == null) add("Детали матча временно недоступны.")
                            else add("Нажмите, чтобы открыть детали игры")
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InfoCard(
                                title = game?.title ?: "Запись на игру",
                                lines = bookingLines,
                                modifier = Modifier.clickable {
                                    navController.navigate("game_detail/${booking.gameId}")
                                }
                            )
                            TextButton(
                                onClick = { cancellationTarget = booking.id to (game?.title ?: "игру") },
                                enabled = bookingActions.cancellingBookingId == null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (bookingActions.cancellingBookingId == booking.id) "Отмена записи…" else "Отменить запись",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                item(key = "created-title") {
                    SectionTitle("Созданные игры")
                }
                if (myCreatedGames.isEmpty()) {
                    item(key = "created-empty") {
                        Text("Вы ещё не создали ни одной игры.", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    items(myCreatedGames, key = { "created-${it.id}" }) { game ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InfoCard(
                                title = game.title,
                                lines = listOf(
                                    "📅 ${game.matchStartAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}",
                                    "👥 Игроков: ${game.bookedPlayers.sumOf { it.slotsCount }} / ${game.maxPlayers}",
                                    gameStatus(game)
                                ),
                                modifier = Modifier.clickable {
                                    navController.navigate("game_detail/${game.id}")
                                }
                            )
                            TextButton(
                                onClick = { gameCancellationTarget = game },
                                enabled = bookingActions.deletingGameId == null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (bookingActions.deletingGameId == game.id) "Отмена игры…" else "Отменить игру",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    cancellationTarget?.let { (bookingId, title) ->
        AlertDialog(
            onDismissRequest = {
                if (bookingActions.cancellingBookingId == null) cancellationTarget = null
            },
            title = { Text("Отменить запись?") },
            text = { Text("Вы действительно хотите отменить запись на «$title»?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelBooking(bookingId)
                        cancellationTarget = null
                    },
                    enabled = bookingActions.cancellingBookingId == null
                ) { Text("Отменить") }
            },
            dismissButton = {
                TextButton(
                    onClick = { cancellationTarget = null },
                    enabled = bookingActions.cancellingBookingId == null
                ) { Text("Оставить") }
            }
        )
    }

    gameCancellationTarget?.let { game ->
        AlertDialog(
            onDismissRequest = {
                if (bookingActions.deletingGameId == null) gameCancellationTarget = null
            },
            title = { Text("Отменить игру?") },
            text = { Text("Игра «${game.title}» будет удалена, участники получат уведомление.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteGame(game.id)
                        gameCancellationTarget = null
                    },
                    enabled = bookingActions.deletingGameId == null,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Отменить игру")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { gameCancellationTarget = null },
                    enabled = bookingActions.deletingGameId == null
                ) {
                    Text("Назад")
                }
            }
        )
    }
}

@Composable
private fun InfoCard(title: String, lines: List<String>, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
            )
            lines.forEach {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = SportMatchColors.Muted)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
        color = SportMatchColors.Muted
    )
}

@Composable
private fun EmptyBookingsCard(onGames: () -> Unit, onTournaments: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("📅", style = MaterialTheme.typography.headlineMedium)
            Text("У вас пока нет активных записей", style = MaterialTheme.typography.titleMedium)
            Text(
                "Запишитесь на матч во вкладке «Игры» или заявите команду в «Чемпионат».",
                color = SportMatchColors.Muted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onGames) { Text("К играм") }
                Button(onClick = onTournaments) { Text("К турнирам") }
            }
        }
    }
}

private fun bookingStatus(status: String): String = when (status) {
    Booking.STATUS_CONFIRMED -> "✅ Оплата подтверждена организатором"
    else -> "⏳ Ожидает подтверждения оплаты организатором"
}

private fun registrationBadge(registration: TournamentRegistration): String = when {
    registration.isApproved -> "🏆 Заявка принята"
    registration.isPending -> "⏳ Заявка на проверке"
    else -> "❌ Заявка отклонена"
}

private fun gameStatus(game: Game): String = when (game.status) {
    Game.STATUS_PENDING_PAYMENT -> "⏳ Ожидает подтверждения оплаты владельцем"
    "rejected" -> "❌ Отклонена владельцем"
    "open" -> "✅ Опубликована"
    Game.STATUS_IN_PROGRESS -> "🏃 Идёт"
    Game.STATUS_COMPLETED -> "✅ Завершена"
    "closed" -> "🔒 Регистрация закрыта"
    else -> game.status
}
