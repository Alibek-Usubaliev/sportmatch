package com.sportmatch.domain.repository

import com.sportmatch.domain.model.LeaderboardEntry
import com.sportmatch.domain.model.Rating
import kotlinx.coroutines.flow.Flow

interface RatingRepository {
    fun ratePlayer(gameId: String, ratedUserId: String, score: Int): Flow<Unit>
    fun getRatingsForGame(gameId: String): Flow<List<Rating>>
    fun getRatingsForPlayer(userId: String): Flow<List<Rating>>
    fun getGameWinners(gameId: String): Flow<Set<String>>
    suspend fun setGameWinners(gameId: String, winnerUserIds: Set<String>): Result<Unit>
    fun getUserRating(userId: String): Flow<Double>
    suspend fun getLeaderboard(): List<LeaderboardEntry>
}