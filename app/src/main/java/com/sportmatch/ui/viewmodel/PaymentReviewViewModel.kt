package com.sportmatch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.TournamentRegistration
import com.sportmatch.domain.model.TournamentStatus
import com.sportmatch.domain.repository.AuthRepository
import com.sportmatch.domain.repository.GameRepository
import com.sportmatch.domain.repository.PaymentRepository
import com.sportmatch.domain.repository.TournamentRepository
import com.sportmatch.domain.tournament.TournamentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PaymentReviewViewModel @Inject constructor(
    private val gameRepository: GameRepository,
    private val tournamentRepository: TournamentRepository,
    private val paymentRepository: PaymentRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    data class RegistrationItem(val registration: TournamentRegistration, val tournamentTitle: String)
    data class BookingItem(val booking: Booking, val gameTitle: String, val currency: String)

    data class UiState(
        val isOwner: Boolean = false,
        val isLoading: Boolean = false,
        val pendingGames: List<Game> = emptyList(),
        val pendingRegistrations: List<RegistrationItem> = emptyList(),
        val pendingBookings: List<BookingItem> = emptyList(),
        val myRegistrations: List<RegistrationItem> = emptyList(),
        val busyId: String? = null,
        val error: String? = null,
        val message: String? = null
    ) {
        val hasReviewItems: Boolean
            get() = pendingGames.isNotEmpty() || pendingRegistrations.isNotEmpty() || pendingBookings.isNotEmpty()
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun load(clearError: Boolean = true) {
        val userId = authRepository.getCurrentUser()?.id
        if (userId == null) {
            _uiState.value = UiState(error = "Войдите в аккаунт, чтобы увидеть заявки.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = if (clearError) null else _uiState.value.error
            )
            try {
                val profile = networkRequest { authRepository.loadCurrentUserProfile() }
                val isOwner = profile?.isOwner == true
                val tournaments = networkRequest { tournamentRepository.getTournaments() }
                val titles = tournaments.associate { it.id.orEmpty() to it.title }
                val ownedTournamentIds = tournaments
                    .filter { it.createdBy == userId }
                    .mapNotNull { it.id }
                    .toSet()
                val registrations = networkRequest { tournamentRepository.getRegistrations() }
                    .map { RegistrationItem(it, titles[it.tournamentId] ?: "Турнир") }
                val createdGames = networkRequest { gameRepository.getMyCreatedGames(userId).first() }
                val pendingGames = if (isOwner) {
                    networkRequest { gameRepository.getPendingGameCreations().first() }
                } else {
                    emptyList()
                }
                _uiState.value = _uiState.value.copy(
                    isOwner = isOwner || ownedTournamentIds.isNotEmpty(),
                    isLoading = false,
                    pendingGames = pendingGames.filter { !it.creatorFeeReceiptUrl.isNullOrBlank() },
                    pendingRegistrations = if (isOwner || ownedTournamentIds.isNotEmpty()) {
                        registrations.filter {
                            it.registration.status == TournamentRegistration.STATUS_PENDING &&
                                (isOwner || it.registration.tournamentId in ownedTournamentIds)
                        }
                    } else {
                        emptyList()
                    },
                    myRegistrations = registrations.filter { it.registration.userId == userId },
                    pendingBookings = createdGames.flatMap { game ->
                        game.bookedPlayers
                            .filter { it.isPending && it.userId != userId && !it.receiptUrl.isNullOrBlank() }
                            .map { BookingItem(it, game.title, game.currency) }
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = userError(exception, "Не удалось загрузить заявки на проверку.")
                )
            }
        }
    }

    fun reviewGame(gameId: String, approve: Boolean) {
        if (approve && _uiState.value.pendingGames.none {
                it.id == gameId && !it.creatorFeeReceiptUrl.isNullOrBlank()
            }) {
            rejectMissingReceipt()
            return
        }
        act(
            id = gameId,
            failure = "Не удалось обработать оплату создания игры.",
            success = if (approve) "Оплата подтверждена, игра опубликована." else "Игра отклонена."
        ) { paymentRepository.reviewGameCreation(gameId, approve) }
    }

    fun reviewBooking(bookingId: String, approve: Boolean) {
        if (approve && _uiState.value.pendingBookings.none {
                it.booking.id == bookingId && !it.booking.receiptUrl.isNullOrBlank()
            }) {
            rejectMissingReceipt()
            return
        }
        act(
            id = bookingId,
            failure = "Не удалось обработать оплату участия.",
            success = if (approve) "Оплата участия подтверждена." else "Заявка отклонена, место освобождено."
        ) { paymentRepository.reviewBookingPayment(bookingId, approve) }
    }

    fun reviewRegistration(registration: TournamentRegistration, approve: Boolean) {
        if (_uiState.value.pendingRegistrations.none {
                it.registration.id == registration.id
            }) {
            _uiState.value = _uiState.value.copy(error = "Заявка команды уже обработана или недоступна.")
            return
        }
        act(
            id = registration.id,
            failure = "Не удалось обработать заявку команды.",
            success = if (approve) "Команда принята в турнир." else "Заявка команды отклонена."
        ) {
            paymentRepository.reviewTournamentRegistration(registration.id, approve)
            if (approve) startScheduleIfFull(registration.tournamentId)
        }
    }

    private fun rejectMissingReceipt() {
        _uiState.value = _uiState.value.copy(error = "Нельзя подтвердить оплату: к заявке не прикреплён чек.")
    }

    private suspend fun startScheduleIfFull(tournamentId: String) {
        val tournament = tournamentRepository.getTournaments().firstOrNull { it.id == tournamentId } ?: return
        val capacity = tournament.teamsCount ?: return
        if (tournament.status != TournamentStatus.DRAFT || tournament.teamNames.size < capacity) return
        val plan = TournamentEngine.startSchedule(tournament).getOrNull() ?: return
        tournamentRepository.saveSchedule(tournamentId, plan.matches, plan.playoff, plan.status).getOrThrow()
    }

    suspend fun receiptBytes(path: String): ByteArray? = try {
        networkRequest { paymentRepository.downloadReceipt(path) }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }

    fun consumeMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    private fun act(id: String, failure: String, success: String, block: suspend () -> Unit) {
        if (_uiState.value.busyId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busyId = id, error = null, message = null)
            try {
                networkRequest { block() }
                _uiState.value = _uiState.value.copy(message = success)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(error = userError(exception, failure))
            } finally {
                _uiState.value = _uiState.value.copy(busyId = null)
            }
            load(clearError = false)
        }
    }
}
