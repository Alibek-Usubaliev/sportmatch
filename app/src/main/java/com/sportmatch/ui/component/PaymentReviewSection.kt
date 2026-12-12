package com.sportmatch.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.viewmodel.PaymentReviewViewModel

fun LazyListScope.paymentReviewItems(
    state: PaymentReviewViewModel.UiState,
    viewModel: PaymentReviewViewModel
) {
    if (!state.hasReviewItems) return

    item(key = "review-header") {
        Text(
            text = "Заявки на проверку оплаты",
            style = MaterialTheme.typography.titleLarge
        )
    }

    items(state.pendingGames, key = { "review-game-${it.id}" }) { game ->
        ReviewCard(
            title = "Комиссия за создание игры",
            lines = listOf(
                "Игра: ${game.title}",
                "Организатор: ${game.adminName}",
                "Сумма: ${formatAmount(game.creatorFeeAmount, game.creatorFeeCurrency ?: game.currency)}"
            ),
            receiptPath = game.creatorFeeReceiptUrl,
            viewModel = viewModel,
            busy = state.busyId != null,
            approveLabel = "Подтвердить",
            onApprove = { viewModel.reviewGame(game.id, true) },
            onReject = { viewModel.reviewGame(game.id, false) }
        )
    }

    items(state.pendingRegistrations, key = { "review-reg-${it.registration.id}" }) { item ->
        val registration = item.registration
        ReviewCard(
            title = "Взнос за турнир",
            lines = listOf(
                "Турнир: ${item.tournamentTitle}",
                "Команда: ${registration.teamName}",
                "Игроки (${registration.squadPlayers.size}): ${registration.squadPlayers.joinToString(", ")}",
                "Сумма: ${formatAmount(registration.feePaid, registration.currency)}"
            ),
            receiptPath = registration.receiptUrl,
            viewModel = viewModel,
            busy = state.busyId != null,
            approveLabel = "Подтвердить",
            onApprove = { viewModel.reviewRegistration(registration, true) },
            onReject = { viewModel.reviewRegistration(registration, false) }
        )
    }

    items(state.pendingBookings, key = { "review-booking-${it.booking.id}" }) { item ->
        val booking = item.booking
        ReviewCard(
            title = "Оплата участия в игре",
            lines = listOfNotNull(
                "Игра: ${item.gameTitle}",
                "Игрок: ${booking.userName ?: "Игрок"}",
                booking.guestName?.takeIf { it.isNotBlank() }?.let { "Друг: $it" },
                "Мест: ${booking.slotsCount}",
                "Сумма: ${formatAmount(booking.amount, booking.currency ?: item.currency)}"
            ),
            receiptPath = booking.receiptUrl,
            viewModel = viewModel,
            busy = state.busyId != null,
            approveLabel = "Подтвердить",
            onApprove = { viewModel.reviewBooking(booking.id, true) },
            onReject = { viewModel.reviewBooking(booking.id, false) }
        )
    }
}

@Composable
private fun ReviewCard(
    title: String,
    lines: List<String>,
    receiptPath: String?,
    viewModel: PaymentReviewViewModel,
    busy: Boolean,
    approveLabel: String,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            ReceiptImage(path = receiptPath, loader = viewModel::receiptBytes)
            if (receiptPath.isNullOrBlank()) {
                Text(
                    text = "Нет чека. Подтверждение оплаты недоступно.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!receiptPath.isNullOrBlank()) {
                    Button(
                        onClick = onApprove,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Text(approveLabel, maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = onReject,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Отклонить", maxLines = 1, softWrap = false, fontSize = 12.sp)
                }
            }
        }
    }
}
