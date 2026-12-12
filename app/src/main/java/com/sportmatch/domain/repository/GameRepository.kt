package com.sportmatch.domain.repository

import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.MatchFriend
import com.sportmatch.domain.model.MyBooking
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.domain.model.Venue
import kotlinx.coroutines.flow.Flow

interface GameRepository {
    fun getActiveGames(): Flow<List<Game>>
    fun getGameById(gameId: String): Flow<Game?>
    fun getMyGameBooking(gameId: String, userId: String): Flow<Booking?>
    fun findFriendByShortId(shortId: String): Flow<MatchFriend?>
    suspend fun createGameWithPayment(
        game: Game,
        receiptBytes: ByteArray,
        receiptContentType: String,
        paymentCardNumber: String,
        paymentAmount: Double
    ): Result<String>
    suspend fun createGameWithoutPayment(game: Game): Result<String>
    suspend fun updateGame(game: Game): Result<Unit>
    suspend fun updateGameStatus(gameId: String, status: String): Result<Unit>
    fun searchVenues(query: String): Flow<List<Venue>>
    fun joinGame(
        gameId: String,
        slots: Int,
        guestName: String?,
        friendUserId: String?,
        receipt: ReceiptFile?
    ): Flow<Booking>
    fun cancelBooking(bookingId: String): Flow<Unit>
    fun getMyBookings(userId: String): Flow<List<MyBooking>>
    fun getMyCreatedGames(userId: String): Flow<List<Game>>
    fun getPendingGameCreations(): Flow<List<Game>>
    fun deleteGame(gameId: String): Flow<Unit>
}