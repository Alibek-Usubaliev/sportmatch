package com.sportmatch.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TournamentRegistration(
    val id: String,
    @SerialName("tournament_id") val tournamentId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("captain_id") val captainId: String = "",
    @SerialName("team_name") val teamName: String,
    @SerialName("squad_players") val squadPlayers: List<String> = emptyList(),
    @SerialName("fee_paid") val feePaid: Double = 0.0,
    val currency: String = "сом",
    @SerialName("receipt_url") val receiptUrl: String? = null,
    @SerialName("slot_number") val slotNumber: Int? = null,
    val status: String = STATUS_PENDING,
    @SerialName("created_at") val createdAt: String? = null
) {
    val isApproved: Boolean get() = status == STATUS_APPROVED || status == LEGACY_STATUS_CONFIRMED
    val isPending: Boolean get() = status == STATUS_PENDING
    val isRejected: Boolean get() = status == STATUS_REJECTED

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_REJECTED = "rejected"
        private const val LEGACY_STATUS_CONFIRMED = "confirmed"
    }
}

@Serializable
data class LeaderboardEntry(
    val id: String,
    val name: String = "Игрок",
    val rating: Double = 5.0,
    @SerialName("matches_played") val matchesPlayed: Int = 0,
    val wins: Int = 0,
    @SerialName("short_id") val shortId: String? = null
) {
    val winRatePercent: Int
        get() = if (matchesPlayed <= 0) 0 else Math.round(wins * 100.0 / matchesPlayed).toInt()
}

@Serializable
data class MyBooking(
    val id: String,
    @SerialName("game_id") val gameId: String,
    @SerialName("slots_count") val slotsCount: Int = 1,
    @SerialName("payment_status") val paymentStatus: String = Booking.STATUS_PENDING,
    val amount: Double = 0.0,
    val currency: String? = null,
    @SerialName("games") val game: Game? = null
)
