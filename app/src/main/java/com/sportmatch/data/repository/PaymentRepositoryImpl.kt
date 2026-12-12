package com.sportmatch.data.repository

import com.sportmatch.data.ReceiptStorage
import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.repository.PaymentRepository
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class PaymentRepositoryImpl : PaymentRepository {
    override suspend fun reviewGameCreation(gameId: String, approve: Boolean) {
        SupabaseClient.getInstance().postgrest.rpc(
            "review_game_creation",
            buildJsonObject {
                put("p_game_id", gameId)
                put("p_approve", approve)
            }
        )
    }

    override suspend fun reviewBookingPayment(bookingId: String, approve: Boolean) {
        SupabaseClient.getInstance().postgrest.rpc(
            "review_booking_payment",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_approve", approve)
            }
        )
    }

    override suspend fun reviewTournamentRegistration(registrationId: String, approve: Boolean) {
        SupabaseClient.getInstance().postgrest.rpc(
            "review_tournament_registration",
            buildJsonObject {
                put("p_registration_id", registrationId)
                put("p_approve", approve)
            }
        )
    }

    override suspend fun downloadReceipt(path: String): ByteArray = ReceiptStorage.download(path)
}
