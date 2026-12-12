package com.sportmatch.ui.screen

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.sportmatch.ui.component.displayPersonName
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.ArrowBack
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.sportmatch.domain.model.Booking
import com.sportmatch.ui.component.CardTransferPayment
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.component.rememberReceiptState
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.GameViewModel
import kotlinx.coroutines.delay

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun BookingScreen(navController: NavHostController, gameId: String) {
    val viewModel: GameViewModel = hiltViewModel()
    val context = LocalContext.current
    val bookingState by viewModel.bookingState.collectAsState()
    val games by viewModel.games.collectAsState()
    val loadError by viewModel.error.collectAsState()
    val friendLookupState by viewModel.friendLookupState.collectAsState()
    val receipt = rememberReceiptState()

    var slots by remember { mutableStateOf(1) }
    var guestName by remember { mutableStateOf("") }
    val game = games.firstOrNull { it.id == gameId }
    val isOwnGame = game != null && game.adminId == viewModel.currentUserId
    val currency = game?.currency.orEmpty()
    val pricePerSlot = game?.pricePerSlot ?: 0.0
    val totalPrice = pricePerSlot * slots
    val showGuestField = slots == 2
    val friendInputIsShortId = guestName.trim().matches(Regex("[A-Za-z]{2}\\d{4}"))
    val linkedFriend = friendLookupState.friend.takeIf {
        friendInputIsShortId && friendLookupState.shortId == guestName.trim().uppercase()
    }

    LaunchedEffect(gameId, guestName, showGuestField) {
        if (showGuestField && friendInputIsShortId) {
            delay(300)
            viewModel.findFriendByShortId(guestName)
        } else {
            viewModel.clearFriendLookup()
        }
    }

    LaunchedEffect(gameId) {
        viewModel.loadGame(gameId)
        viewModel.checkBooking(gameId)
    }
    LaunchedEffect(bookingState.completed) {
        if (bookingState.completed) {
            val message = if (isOwnGame) {
                "Вы записаны на игру."
            } else {
                "Заявка отправлена организатору на проверку оплаты."
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            navController.popBackStack()
        }
    }

    SportMatchTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = "Оплата участия") },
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                loadError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { viewModel.loadGame(gameId) }) { Text("Повторить") }
                }
                bookingState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!bookingState.checked && bookingState.error == null) {
                    Text("Проверяем запись…")
                }
                if (!bookingState.checked && bookingState.error != null) {
                    Button(onClick = { viewModel.checkBooking(gameId) }) { Text("Повторить проверку") }
                }

                val existing = bookingState.existing
                if (existing != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("✅ Вы уже записаны на эту игру", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (existing.paymentStatus == Booking.STATUS_CONFIRMED) {
                                    "Оплата подтверждена организатором."
                                } else {
                                    "Оплата ожидает подтверждения организатором."
                                }
                            )
                        }
                    }
                } else if (game != null) {
                    Text(
                        "${game.title} • ${game.matchStartAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd 'в' HH:mm"))}",
                        color = SportMatchColors.Muted
                    )
                    Text(
                        text = "Формат участия",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                    )

                    SlotOption(
                        selected = slots == 1,
                        title = "Только я (1 место) — ${formatAmount(pricePerSlot, currency)}",
                        onClick = { slots = 1 }
                    )
                    SlotOption(
                        selected = slots == 2,
                        title = "Я + Друг (2 места) — ${formatAmount(pricePerSlot * 2, currency)}",
                        onClick = { slots = 2 }
                    )

                    if (showGuestField) {
                        OutlinedTextField(
                            value = guestName,
                            onValueChange = { guestName = it },
                            label = { Text(text = "Имя друга") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        when {
                            friendInputIsShortId && friendLookupState.isLoading ->
                                Text("Ищем игрока по ID…", color = SportMatchColors.Muted)
                            linkedFriend != null ->
                                Text(
                                    "Друг: ${linkedFriend.name} (${linkedFriend.publicId}) — будет добавлен как участник матча.",
                                    color = SportMatchColors.EmeraldDark
                                )
                            friendInputIsShortId && friendLookupState.error != null ->
                                Text(
                                    friendLookupState.error.orEmpty(),
                                    color = MaterialTheme.colorScheme.error
                                )
                            friendInputIsShortId ->
                                Text("Введён короткий ID игрока. Проверяем профиль…", color = SportMatchColors.Muted)
                            guestName.isNotBlank() ->
                                Text(
                                    "Текстовое имя будет добавлено как гость без профиля и персонального рейтинга.",
                                    color = SportMatchColors.Muted
                                )
                        }
                    }
                    if (game.freeSpots < slots) {
                        Text(
                            "Недостаточно свободных мест для выбранного формата.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (isOwnGame) {
                        Text("Вы организатор этой игры — оплата не требуется.")
                    } else {
                        CardTransferPayment(
                            amountLabel = "Итого к оплате:",
                            amountText = formatAmount(totalPrice, currency),
                            cardNumber = game.adminCardNumber,
                            recipient = displayPersonName(game.adminName),
                            receipt = receipt,
                            enabled = !bookingState.isSaving,
                            cardLabel = "Карта организатора",
                            attachLabel = "Прикрепить чек / скриншот оплаты",
                            payerId = viewModel.currentUserReadableId
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.joinGame(
                                gameId,
                                slots,
                                if (showGuestField && linkedFriend == null) guestName.trim() else null,
                                linkedFriend?.userId,
                                if (isOwnGame) null else receipt.toFile()
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(28.dp),
                        enabled = game.isRegistrationOpen() &&
                            game.freeSpots >= slots &&
                            (!showGuestField || guestName.isNotBlank() &&
                                (!friendInputIsShortId || linkedFriend != null) &&
                                (!friendInputIsShortId || !friendLookupState.isLoading)) &&
                            bookingState.checked && !bookingState.isSaving &&
                            (isOwnGame || receipt.isAttached)
                    ) {
                        Text(
                            text = when {
                                bookingState.isSaving -> "Отправка…"
                                isOwnGame -> "Записаться"
                                else -> "Я оплатил, записаться"
                            },
                            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                        )
                    }
                    if (!isOwnGame && !receipt.isAttached) {
                        Text(
                            "Чтобы записаться, переведите сумму на карту и прикрепите чек.",
                            color = SportMatchColors.Muted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotOption(selected: Boolean, title: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = if (selected) SportMatchColors.Emerald else SportMatchColors.Input,
        border = if (selected) null else BorderStroke(2.dp, Color(0xFFD7DEE8))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                color = if (selected) Color.White else SportMatchColors.Ink,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                if (selected) "● Выбрано" else "Выбрать",
                color = if (selected) Color.White else SportMatchColors.Ink,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
