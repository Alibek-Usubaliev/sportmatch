package com.sportmatch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.AppSettings
import com.sportmatch.domain.model.PlayoffRound
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentMatch
import com.sportmatch.domain.model.TournamentRegistration
import com.sportmatch.domain.model.TournamentStatus
import com.sportmatch.domain.repository.AppSettingsRepository
import com.sportmatch.domain.repository.AuthRepository
import com.sportmatch.domain.repository.TournamentNotificationException
import com.sportmatch.domain.repository.TournamentRepository
import com.sportmatch.domain.tournament.ScheduleException
import com.sportmatch.domain.tournament.TournamentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChampionshipViewModel @Inject constructor(
    private val tournamentRepository: TournamentRepository,
    private val authRepository: AuthRepository,
    private val appSettingsRepository: AppSettingsRepository
) : ViewModel() {
    data class UiState(
        val tournaments: List<Tournament> = emptyList(),
        val myRegistrations: List<TournamentRegistration> = emptyList(),
        val visibleRegistrations: List<TournamentRegistration> = emptyList(),
        val ownerSettings: AppSettings? = null,
        val isLoading: Boolean = false,
        val isCreating: Boolean = false,
        val isRegistering: Boolean = false,
        val isScheduling: Boolean = false,
        val error: String? = null,
        val message: String? = null,
        val creationCompleted: Boolean = false,
        val registrationCompleted: Boolean = false,
        val isCheckingOwner: Boolean = true,
        val isOwner: Boolean = false,
        val isAuthenticated: Boolean = false,
        val captainId: String? = null,
        val isDeleting: Boolean = false,
        val deletionCompleted: Boolean = false
    )

    private val _uiState = MutableStateFlow(UiState(isLoading = true))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        loadOwnerAccess()
    }

    fun loadOwnerAccess() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCheckingOwner = true, error = null)
            try {
                val currentUser = authRepository.getCurrentUser()
                val isAuthenticated = currentUser != null
                val profile = networkRequest { authRepository.loadCurrentUserProfile() }
                _uiState.value = _uiState.value.copy(
                    isCheckingOwner = false,
                    isOwner = profile?.isOwner == true,
                    isAuthenticated = isAuthenticated,
                    captainId = profile?.readableId ?: currentUser?.readableId,
                    isLoading = true
                )
                loadTournaments()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isCheckingOwner = false,
                    isOwner = false,
                    isAuthenticated = authRepository.getCurrentUser() != null,
                    captainId = authRepository.getCurrentUser()?.readableId,
                    isLoading = true,
                    error = userError(exception, "Не удалось проверить права владельца.")
                )
                loadTournaments(clearError = false)
            }
        }
    }

    fun loadTournaments(clearError: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = if (clearError) null else _uiState.value.error
            )
            try {
                val tournaments = networkRequest { tournamentRepository.getTournaments() }
                    .filterNot { it.status == TournamentStatus.COMPLETED }
                _uiState.value = _uiState.value.copy(tournaments = tournaments, isLoading = false)
                loadRegistrationsAndSettings()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = userError(exception, "Не удалось загрузить турниры.")
                )
            }
        }
    }

    private suspend fun loadRegistrationsAndSettings() {
        val userId = authRepository.getCurrentUser()?.id
        var loadError: String? = null
        val registrations = try {
            networkRequest { tournamentRepository.getRegistrations() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            loadError = userError(exception, "Не удалось загрузить ваши заявки на турниры.")
            _uiState.value.visibleRegistrations
        }
        val settings = try {
            networkRequest { appSettingsRepository.getAppSettings() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            loadError = loadError ?: userError(exception, "Не удалось загрузить реквизиты оплаты владельца.")
            _uiState.value.ownerSettings
        }
        _uiState.value = _uiState.value.copy(
            myRegistrations = registrations.filter { it.userId == userId },
            visibleRegistrations = registrations,
            ownerSettings = settings,
            error = loadError ?: _uiState.value.error
        )
    }

    suspend fun resolvePlayerNames(playerIds: List<String>): Map<String, String> {
        return tournamentRepository.resolvePlayerNames(playerIds)
    }

    fun createTournament(tournament: Tournament) {
        if (_uiState.value.isCreating) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCreating = true, error = null)
            try {
                val result = networkRequest { tournamentRepository.createTournament(tournament) }
                result.fold(
                    onSuccess = {
                        _uiState.value = _uiState.value.copy(creationCompleted = true)
                        loadTournaments()
                    },
                    onFailure = { exception ->
                        if (exception is TournamentNotificationException) {
                            _uiState.value = _uiState.value.copy(
                                error = "Чемпионат создан, но уведомление не удалось отправить.",
                                creationCompleted = true
                            )
                            loadTournaments(clearError = false)
                        } else {
                            _uiState.value = _uiState.value.copy(
                                error = userError(exception, "Не удалось создать турнир.")
                            )
                        }
                    }
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(error = userError(exception, "Не удалось создать турнир."))
            } finally {
                _uiState.value = _uiState.value.copy(isCreating = false)
            }
        }
    }

    fun updateTournament(tournament: Tournament) {
        if (_uiState.value.isCreating) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCreating = true, error = null)
            try {
                networkRequest { tournamentRepository.updateTournament(tournament) }.getOrThrow()
                _uiState.value = _uiState.value.copy(creationCompleted = true)
                loadTournaments()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(error = userError(exception, "Не удалось сохранить турнир."))
            } finally {
                _uiState.value = _uiState.value.copy(isCreating = false)
            }
        }
    }

    fun deleteTournament(tournament: Tournament) {
        val tournamentId = tournament.id ?: return
        if (_uiState.value.isDeleting) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDeleting = true, error = null)
            try {
                networkRequest { tournamentRepository.deleteTournament(tournamentId) }.getOrThrow()
                _uiState.value = _uiState.value.copy(deletionCompleted = true)
                loadTournaments()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = userError(exception, "Не удалось удалить турнир.")
                )
            } finally {
                _uiState.value = _uiState.value.copy(isDeleting = false)
            }
        }
    }

    fun consumeDeletionCompleted() {
        _uiState.value = _uiState.value.copy(deletionCompleted = false)
    }

    fun registerTeam(
        tournament: Tournament,
        slotNumber: Int?,
        teamName: String,
        players: List<String>,
        receipt: ReceiptFile?
    ) {
        if (_uiState.value.isRegistering) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRegistering = true, error = null)
            try {
                networkRequest {
                    tournamentRepository.registerTeam(
                        tournament,
                        slotNumber,
                        teamName,
                        players,
                        receipt
                    )
                }.getOrThrow()
                _uiState.value = _uiState.value.copy(
                    registrationCompleted = true,
                    message = "Заявка отправлена владельцу на проверку оплаты."
                )
                loadTournaments()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = userError(exception, "Не удалось отправить заявку команды.")
                )
            } finally {
                _uiState.value = _uiState.value.copy(isRegistering = false)
            }
        }
    }

    fun startTournament(tournament: Tournament) {
        schedule("Не удалось запустить турнир.", "Турнир запущен.") {
            val id = tournament.id ?: throw ScheduleException("Турнир не найден.")
            val plan = TournamentEngine.startSchedule(tournament).getOrThrow()
            tournamentRepository.saveSchedule(id, plan.matches, plan.playoff, plan.status).getOrThrow()
        }
    }

    fun startPlayoffStage(tournament: Tournament) {
        schedule("Не удалось сформировать плей-офф.", "Плей-офф сформирован.") {
            val id = tournament.id ?: throw ScheduleException("Турнир не найден.")
            val bracket = TournamentEngine.startPlayoffStage(tournament).getOrThrow()
            tournamentRepository.saveSchedule(id, tournament.matches, bracket, tournament.status).getOrThrow()
        }
    }

    fun saveLeagueScore(tournament: Tournament, matchId: String, scoreA: Int, scoreB: Int) {
        schedule("Не удалось сохранить счёт.", "Счёт сохранён, таблица пересчитана.") {
            val id = tournament.id ?: throw ScheduleException("Турнир не найден.")
            val matches = TournamentEngine.setLeagueScore(tournament.matches, matchId, scoreA, scoreB).getOrThrow()
            val status = statusAfter(tournament, matches, tournament.playoffBracket)
            tournamentRepository.saveSchedule(id, matches, tournament.playoffBracket, status).getOrThrow()
        }
    }

    fun savePlayoffScore(tournament: Tournament, matchId: String, scoreA: Int, scoreB: Int) {
        schedule("Не удалось сохранить счёт.", "Счёт сохранён.") {
            val id = tournament.id ?: throw ScheduleException("Турнир не найден.")
            val rounds = tournament.playoffBracket ?: throw ScheduleException("Плей-офф ещё не сформирован.")
            val updated = TournamentEngine.setPlayoffScore(rounds, matchId, scoreA, scoreB).getOrThrow()
            val status = statusAfter(tournament, tournament.matches, updated)
            tournamentRepository.saveSchedule(id, tournament.matches, updated, status).getOrThrow()
        }
    }

    private fun statusAfter(
        tournament: Tournament,
        matches: List<TournamentMatch>,
        playoff: List<PlayoffRound>?
    ): String = if (tournament.status == TournamentStatus.DRAFT) {
        TournamentStatus.ACTIVE
    } else {
        TournamentEngine.completionStatus(tournament.format, matches, playoff)
    }

    private fun schedule(failure: String, success: String, block: suspend () -> Unit) {
        if (_uiState.value.isScheduling || !_uiState.value.isOwner) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScheduling = true, error = null, message = null)
            try {
                networkRequest { block() }
                _uiState.value = _uiState.value.copy(message = success)
                loadTournaments()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = if (exception is ScheduleException) exception.message ?: failure
                    else userError(exception, failure)
                )
            } finally {
                _uiState.value = _uiState.value.copy(isScheduling = false)
            }
        }
    }

    fun consumeCreationCompleted() {
        _uiState.value = _uiState.value.copy(creationCompleted = false)
    }

    fun consumeRegistrationCompleted() {
        _uiState.value = _uiState.value.copy(registrationCompleted = false)
    }

    fun consumeMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
