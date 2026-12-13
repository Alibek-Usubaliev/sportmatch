package com.sportmatch.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.MatchFriend
import com.sportmatch.domain.model.MyBooking
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.domain.model.Venue
import com.sportmatch.domain.repository.GameRepository
import com.sportmatch.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GameViewModel @Inject constructor(
    private val gameRepository: GameRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    data class GameCreationState(
        val isSaving: Boolean = false,
        val error: String? = null,
        val completed: Boolean = false,
        val pendingReview: Boolean = false
    )

    private val _games = MutableStateFlow<List<Game>>(emptyList())
    val games: StateFlow<List<Game>> = _games.asStateFlow()
    private val _isLoadingGames = MutableStateFlow(false)
    val isLoadingGames: StateFlow<Boolean> = _isLoadingGames.asStateFlow()

    private val _myBookings = MutableStateFlow<List<MyBooking>>(emptyList())
    val myBookings: StateFlow<List<MyBooking>> = _myBookings.asStateFlow()

    private val _myCreatedGames = MutableStateFlow<List<Game>>(emptyList())
    val myCreatedGames: StateFlow<List<Game>> = _myCreatedGames.asStateFlow()

    private val _creationState = MutableStateFlow(GameCreationState())
    val creationState: StateFlow<GameCreationState> = _creationState.asStateFlow()

    data class VenueSearchState(
        val suggestions: List<Venue> = emptyList(),
        val error: String? = null
    )

    private val _venueSearchState = MutableStateFlow(VenueSearchState())
    val venueSearchState: StateFlow<VenueSearchState> = _venueSearchState.asStateFlow()
    private var venueSearchJob: Job? = null
    private var currentVenueQuery = ""
    data class FriendLookupState(
        val shortId: String? = null,
        val friend: MatchFriend? = null,
        val isLoading: Boolean = false,
        val error: String? = null
    )

    private val _friendLookupState = MutableStateFlow(FriendLookupState())
    val friendLookupState: StateFlow<FriendLookupState> = _friendLookupState.asStateFlow()
    private var friendLookupJob: Job? = null
    private val _isUpdatingGameStatus = MutableStateFlow(false)
    val isUpdatingGameStatus: StateFlow<Boolean> = _isUpdatingGameStatus.asStateFlow()

    data class BookingState(
        val isSaving: Boolean = false,
        val completed: Boolean = false,
        val error: String? = null,
        val checked: Boolean = false,
        val existing: Booking? = null
    )

    private val _bookingState = MutableStateFlow(BookingState())
    val bookingState: StateFlow<BookingState> = _bookingState.asStateFlow()
    data class BookingManagementState(
        val cancellingBookingId: String? = null,
        val deletingGameId: String? = null
    )

    private val _bookingManagementState = MutableStateFlow(BookingManagementState())
    val bookingManagementState: StateFlow<BookingManagementState> = _bookingManagementState.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private var gamesJob: Job? = null

    val currentUserId: String? get() = authRepository.getCurrentUser()?.id
    val currentUserNickname: String? get() {
        val user = authRepository.getCurrentUser()
        return user?.nickname ?: user?.publicId
    }
    val currentUserReadableId: String? get() = authRepository.getCurrentUser()?.readableId

    fun loadActiveGames() {
        gamesJob?.cancel()
        _isLoadingGames.value = true
        gamesJob = viewModelScope.launch {
            _error.value = null
            try {
                gameRepository.getActiveGames().collect { games ->
                    _games.value = games
                    _isLoadingGames.value = false
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _isLoadingGames.value = false
                _error.value = userError(exception, "Не удалось загрузить игры.")
            }
        }
    }

    fun loadGame(gameId: String) {
        viewModelScope.launch {
            _error.value = null
            try {
                val game = networkRequest { gameRepository.getGameById(gameId).first() }
                _games.value = game?.let { listOf(it) } ?: emptyList()
                _error.value = if (game == null) "Игра не найдена." else null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось загрузить игру.")
            }
        }
    }

    fun loadMyGames() {
        _error.value = null
        viewModelScope.launch {
            try {
                val user = networkRequest { authRepository.restoreSession() }
                if (user == null) {
                    _myBookings.value = emptyList()
                    _myCreatedGames.value = emptyList()
                    _error.value = "Войдите в аккаунт, чтобы загрузить игры."
                    return@launch
                }
                loadMyBookings(user.id)
                loadMyCreatedGames(user.id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось восстановить сессию пользователя.")
            }
        }
    }

    fun loadMyBookings(userId: String) {
        viewModelScope.launch {
            try {
                _myBookings.value = networkRequest { gameRepository.getMyBookings(userId).first() }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось загрузить записи.")
            }
        }
    }

    fun loadMyCreatedGames(userId: String) {
        viewModelScope.launch {
            try {
                _myCreatedGames.value = networkRequest { gameRepository.getMyCreatedGames(userId).first() }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось загрузить созданные игры.")
            }
        }
    }

    fun createGameWithPayment(
        game: Game,
        receiptBytes: ByteArray,
        receiptContentType: String,
        paymentCardNumber: String,
        paymentAmount: Double
    ) {
        if (_creationState.value.isSaving) return
        viewModelScope.launch {
            _creationState.value = GameCreationState(isSaving = true)
            try {
                val result = networkRequest {
                    gameRepository.createGameWithPayment(
                        game, receiptBytes, receiptContentType,
                        paymentCardNumber, paymentAmount
                    )
                }
                result.fold(
                    onSuccess = {
                        loadMyGames()
                        _creationState.value = GameCreationState(completed = true, pendingReview = true)
                    },
                    onFailure = { exception ->
                        _creationState.value = GameCreationState(
                            error = userError(exception, "Не удалось создать игру и сохранить оплату.")
                        )
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _creationState.value = GameCreationState(
                    error = userError(exception, "Не удалось создать игру и сохранить оплату.")
                )
            } finally {
                _creationState.value = _creationState.value.copy(isSaving = false)
            }
        }
    }

    fun createGameWithoutPayment(game: Game) {
        if (_creationState.value.isSaving) return
        viewModelScope.launch {
            _creationState.value = GameCreationState(isSaving = true)
            try {
                val result = networkRequest { gameRepository.createGameWithoutPayment(game) }
                result.fold(
                    onSuccess = { createdGameId ->
                        _games.value = listOf(game.copy(id = createdGameId)) + _games.value
                        loadMyGames()
                        _creationState.value = GameCreationState(completed = true)
                    },
                    onFailure = { exception ->
                        _creationState.value = GameCreationState(
                            error = userError(exception, "Не удалось создать игру.")
                        )
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _creationState.value = GameCreationState(error = userError(exception, "Не удалось создать игру."))
            } finally {
                _creationState.value = _creationState.value.copy(isSaving = false)
            }
        }
    }

    fun updateGame(game: Game) {
        if (_creationState.value.isSaving) return
        viewModelScope.launch {
            _creationState.value = GameCreationState(isSaving = true)
            try {
                val result = networkRequest { gameRepository.updateGame(game) }
                result.fold(
                    onSuccess = {
                        _games.value = _games.value.map { if (it.id == game.id) game else it }
                        _myCreatedGames.value = _myCreatedGames.value.map { if (it.id == game.id) game else it }
                        _creationState.value = GameCreationState(completed = true)
                    },
                    onFailure = { exception ->
                        _creationState.value = GameCreationState(
                            error = userError(exception, "Не удалось изменить игру.")
                        )
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _creationState.value = GameCreationState(
                    error = userError(exception, "Не удалось изменить игру.")
                )
            } finally {
                _creationState.value = _creationState.value.copy(isSaving = false)
            }
        }
    }

    fun updateGameStatus(gameId: String, status: String) {
        if (_isUpdatingGameStatus.value) return
        viewModelScope.launch {
            _isUpdatingGameStatus.value = true
            _error.value = null
            try {
                val result = networkRequest { gameRepository.updateGameStatus(gameId, status) }
                result.fold(
                    onSuccess = { loadGame(gameId) },
                    onFailure = { exception ->
                        _error.value = userError(exception, "Не удалось изменить статус игры.")
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось изменить статус игры.")
            } finally {
                _isUpdatingGameStatus.value = false
            }
        }
    }

    fun searchVenues(query: String) {
        currentVenueQuery = query
        venueSearchJob?.cancel()
        if (query.trim().length < 2) {
            _venueSearchState.value = VenueSearchState()
            return
        }
        venueSearchJob = viewModelScope.launch {
            try {
                val venues = networkRequest { gameRepository.searchVenues(query).first() }
                if (currentVenueQuery == query) {
                    _venueSearchState.value = VenueSearchState(suggestions = venues)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                if (currentVenueQuery == query) {
                    _venueSearchState.value = VenueSearchState(
                        error = userError(exception, "Не удалось загрузить список площадок.")
                    )
                }
            }
        }
    }

    fun clearVenueSuggestions() {
        currentVenueQuery = ""
        venueSearchJob?.cancel()
        _venueSearchState.value = VenueSearchState()
    }

    fun findFriendByShortId(shortId: String) {
        val normalized = shortId.trim().uppercase()
        friendLookupJob?.cancel()
        if (!normalized.matches(Regex("[A-Z]{2}\\d{4}"))) {
            _friendLookupState.value = FriendLookupState()
            return
        }
        friendLookupJob = viewModelScope.launch {
            _friendLookupState.value = FriendLookupState(shortId = normalized, isLoading = true)
            try {
                val friend = networkRequest {
                    gameRepository.findFriendByShortId(normalized).first()
                }
                _friendLookupState.value = if (friend == null) {
                    FriendLookupState(shortId = normalized, error = "Игрок с таким ID не найден.")
                } else if (friend.userId == currentUserId) {
                    FriendLookupState(shortId = normalized, error = "Нельзя добавить себя как друга.")
                } else {
                    FriendLookupState(shortId = normalized, friend = friend)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _friendLookupState.value = FriendLookupState(
                    shortId = normalized,
                    error = userError(exception, "Не удалось найти игрока.")
                )
            }
        }
    }

    fun clearFriendLookup() {
        friendLookupJob?.cancel()
        _friendLookupState.value = FriendLookupState()
    }

    fun consumeCreationCompleted() {
        _creationState.value = GameCreationState()
    }

    fun checkBooking(gameId: String) {
        _bookingState.value = BookingState()
        val userId = authRepository.getCurrentUser()?.id
        if (userId == null) {
            _bookingState.value = BookingState(error = "Войдите в аккаунт, чтобы записаться.")
            return
        }
        viewModelScope.launch {
            try {
                val booking = networkRequest { gameRepository.getMyGameBooking(gameId, userId).first() }
                _bookingState.value = BookingState(checked = true, existing = booking)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _bookingState.value = BookingState(
                    error = userError(exception, "Не удалось проверить вашу запись.")
                )
            }
        }
    }

    fun joinGame(
        gameId: String,
        slots: Int,
        guestName: String?,
        friendUserId: String?,
        receipt: ReceiptFile?
    ) {
        if (_bookingState.value.isSaving || !_bookingState.value.checked ||
            _bookingState.value.existing != null) return
        viewModelScope.launch {
            _bookingState.value = _bookingState.value.copy(isSaving = true, error = null)
            try {
                networkRequest {
                    gameRepository.joinGame(gameId, slots, guestName, friendUserId, receipt).first()
                }
                _bookingState.value = BookingState(completed = true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                val message = userError(exception, "Не удалось создать бронь.", booking = true)
                Log.e("GameViewModel", "Booking failed: $message")
                _bookingState.value = _bookingState.value.copy(error = message)
                if (message == "Вы уже записаны на эту игру.") {
                    checkBooking(gameId)
                }
            } finally {
                _bookingState.value = _bookingState.value.copy(isSaving = false)
            }
        }
    }

    fun cancelBooking(bookingId: String) {
        if (_bookingManagementState.value.cancellingBookingId != null) return
        viewModelScope.launch {
            _error.value = null
            _bookingManagementState.value = BookingManagementState(cancellingBookingId = bookingId)
            try {
                networkRequest { gameRepository.cancelBooking(bookingId).first() }
                _myBookings.value = _myBookings.value.filterNot { it.id == bookingId }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось отменить бронь.")
            } finally {
                _bookingManagementState.value = BookingManagementState()
            }
        }
    }

    fun deleteGame(gameId: String) {
        if (_bookingManagementState.value.deletingGameId != null) return
        viewModelScope.launch {
            _error.value = null
            _bookingManagementState.value = _bookingManagementState.value.copy(deletingGameId = gameId)
            try {
                networkRequest { gameRepository.deleteGame(gameId).first() }
                _myCreatedGames.value = _myCreatedGames.value.filterNot { it.id == gameId }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось удалить игру.")
            } finally {
                _bookingManagementState.value = _bookingManagementState.value.copy(deletingGameId = null)
            }
        }
    }
}