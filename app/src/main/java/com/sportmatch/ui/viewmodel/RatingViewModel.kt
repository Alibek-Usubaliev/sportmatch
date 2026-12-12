package com.sportmatch.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.LeaderboardEntry
import com.sportmatch.domain.model.Rating
import com.sportmatch.domain.rating.TeamBalancer
import com.sportmatch.domain.repository.AuthRepository
import com.sportmatch.domain.repository.RatingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LeaderboardSort(val label: String) {
    RATING("По рейтингу"),
    WINS("По победам"),
    MATCHES("По матчам")
}

@HiltViewModel
class RatingViewModel @Inject constructor(
    private val ratingRepository: RatingRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    data class UiState(
        val entries: List<LeaderboardEntry> = emptyList(),
        val currentUserId: String? = null,
        val isLoading: Boolean = false,
        val error: String? = null,
        val search: String = "",
        val sort: LeaderboardSort = LeaderboardSort.RATING,
        val balanced: TeamBalancer.Teams? = null,
        val ratingsForGame: List<Rating> = emptyList(),
        val savingRatedUserId: String? = null,
        val ratingError: String? = null,
        val ratedUserIdJustSubmitted: String? = null,
        val selectedPlayer: LeaderboardEntry? = null,
        val receivedRatings: List<Rating> = emptyList(),
        val isLoadingPlayerRatings: Boolean = false,
        val playerRatingsError: String? = null,
        val gameWinners: Set<String> = emptySet(),
        val isSavingGameWinners: Boolean = false
    ) {
        val me: LeaderboardEntry? get() = entries.firstOrNull { it.id == currentUserId }

        val visibleEntries: List<LeaderboardEntry>
            get() = entries
                .filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }
                .sortedWith(
                    when (sort) {
                        LeaderboardSort.RATING -> compareByDescending<LeaderboardEntry> { it.rating }
                            .thenByDescending { it.wins }
                        LeaderboardSort.WINS -> compareByDescending<LeaderboardEntry> { it.wins }
                            .thenByDescending { it.rating }
                        LeaderboardSort.MATCHES -> compareByDescending<LeaderboardEntry> { it.matchesPlayed }
                            .thenByDescending { it.rating }
                    }
                )
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null,
                currentUserId = authRepository.getCurrentUser()?.id
            )
            try {
                val entries = networkRequest { ratingRepository.getLeaderboard() }
                _uiState.value = _uiState.value.copy(entries = entries, isLoading = false)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = userError(exception, "Не удалось загрузить рейтинг игроков.")
                )
            }
        }
    }

    fun setSearch(value: String) {
        _uiState.value = _uiState.value.copy(search = value)
    }

    fun setSort(value: LeaderboardSort) {
        _uiState.value = _uiState.value.copy(sort = value)
    }

    fun balanceTeams() {
        val pool = _uiState.value.visibleEntries
        _uiState.value = _uiState.value.copy(balanced = TeamBalancer.balance(pool))
    }

    fun loadRatingsForGame(gameId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                ratingError = null,
                ratingsForGame = emptyList(),
                gameWinners = emptySet()
            )
            try {
                val ratings = networkRequest { ratingRepository.getRatingsForGame(gameId).first() }
                val winners = networkRequest { ratingRepository.getGameWinners(gameId).first() }
                _uiState.value = _uiState.value.copy(ratingsForGame = ratings, gameWinners = winners)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    ratingError = userError(exception, "Не удалось загрузить оценки игроков.")
                )
            }
        }
    }

    fun ratePlayer(gameId: String, ratedUserId: String, score: Int) {
        if (_uiState.value.savingRatedUserId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                savingRatedUserId = ratedUserId,
                ratingError = null,
                ratedUserIdJustSubmitted = null
            )
            try {
                networkRequest { ratingRepository.ratePlayer(gameId, ratedUserId, score).first() }
                val ratings = networkRequest {
                    ratingRepository.getRatingsForGame(gameId).first()
                }
                val entries = networkRequest { ratingRepository.getLeaderboard() }
                _uiState.value = _uiState.value.copy(
                    ratingsForGame = ratings,
                    entries = entries,
                    selectedPlayer = _uiState.value.selectedPlayer?.let { selected ->
                        entries.firstOrNull { it.id == selected.id }
                    },
                    ratedUserIdJustSubmitted = ratedUserId
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    ratingError = userError(exception, "Не удалось сохранить оценку игрока.")
                )
            } finally {
                _uiState.value = _uiState.value.copy(savingRatedUserId = null)
            }
        }
    }

    fun openPlayerDetails(entry: LeaderboardEntry) {
        _uiState.value = _uiState.value.copy(
            selectedPlayer = entry,
            receivedRatings = emptyList(),
            isLoadingPlayerRatings = true,
            playerRatingsError = null
        )
        viewModelScope.launch {
            try {
                val ratings = networkRequest {
                    ratingRepository.getRatingsForPlayer(entry.id).first()
                }
                if (_uiState.value.selectedPlayer?.id == entry.id) {
                    _uiState.value = _uiState.value.copy(
                        receivedRatings = ratings,
                        isLoadingPlayerRatings = false
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                if (_uiState.value.selectedPlayer?.id == entry.id) {
                    _uiState.value = _uiState.value.copy(
                        isLoadingPlayerRatings = false,
                        playerRatingsError = userError(exception, "Не удалось загрузить оценки игрока.")
                    )
                }
            }
        }
    }

    fun closePlayerDetails() {
        _uiState.value = _uiState.value.copy(
            selectedPlayer = null,
            receivedRatings = emptyList(),
            playerRatingsError = null
        )
    }

    fun saveGameWinners(gameId: String, winnerNicknames: Set<String>) {
        if (_uiState.value.isSavingGameWinners) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSavingGameWinners = true, ratingError = null)
            try {
                val result = networkRequest { ratingRepository.setGameWinners(gameId, winnerNicknames) }
                result.fold(
                    onSuccess = {
                        val savedWinners = networkRequest {
                            ratingRepository.getGameWinners(gameId).first()
                        }
                        val entries = networkRequest { ratingRepository.getLeaderboard() }
                        _uiState.value = _uiState.value.copy(
                            gameWinners = savedWinners,
                            entries = entries
                        )
                    },
                    onFailure = { exception ->
                        val message = userError(
                            exception,
                            "Не удалось сохранить победителей.",
                            includeServerDetails = true
                        )
                        Log.e("RatingViewModel", "Saving game winners failed: $message")
                        _uiState.value = _uiState.value.copy(
                            ratingError = message
                        )
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                val message = userError(
                    exception,
                    "Не удалось сохранить победителей.",
                    includeServerDetails = true
                )
                Log.e("RatingViewModel", "Saving game winners failed: $message")
                _uiState.value = _uiState.value.copy(
                    ratingError = message
                )
            } finally {
                _uiState.value = _uiState.value.copy(isSavingGameWinners = false)
            }
        }
    }
}
