package com.sportmatch.domain.repository

interface PaymentRepository {
    suspend fun reviewGameCreation(gameId: String, approve: Boolean)
    suspend fun reviewBookingPayment(bookingId: String, approve: Boolean)
    suspend fun reviewTournamentRegistration(registrationId: String, approve: Boolean)
    suspend fun downloadReceipt(path: String): ByteArray
}
