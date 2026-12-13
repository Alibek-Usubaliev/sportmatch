package com.sportmatch.domain.repository

import com.sportmatch.domain.model.PlayoffRound
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentMatch
import com.sportmatch.domain.model.TournamentRegistration

interface TournamentRepository {
    suspend fun getTournaments(): List<Tournament>
    suspend fun createTournament(newTournament: Tournament): Result<Unit>
    suspend fun updateTournament(tournament: Tournament): Result<Unit>
    suspend fun deleteTournament(tournamentId: String): Result<Unit>
    suspend fun saveSchedule(
        tournamentId: String,
        matches: List<TournamentMatch>,
        playoff: List<PlayoffRound>?,
        status: String
    ): Result<Unit>
    suspend fun registerTeam(
        tournament: Tournament,
        slotNumber: Int?,
        teamName: String,
        players: List<String>,
        receipt: ReceiptFile?
    ): Result<Unit>
    suspend fun getRegistrations(): List<TournamentRegistration>
    suspend fun resolvePlayerNames(playerIds: List<String>): Map<String, String>
}

class TournamentNotificationException(cause: Throwable) : IllegalStateException(
    "Чемпионат создан, но уведомление не удалось записать или отправить.",
    cause
)
