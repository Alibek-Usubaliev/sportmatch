package com.sportmatch.domain.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "bookings")
data class Booking(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    @SerialName("game_id") @ColumnInfo(name = "game_id") val gameId: String,
    @SerialName("user_id") @ColumnInfo(name = "user_id") val userId: String,
    @SerialName("user_name") @ColumnInfo(name = "user_name") val userName: String?,
    @SerialName("guest_name") @ColumnInfo(name = "guest_name") val guestName: String?,
    @SerialName("slots_count") @ColumnInfo(name = "slots_count") val slotsCount: Int = 1,
    @SerialName("paid") @ColumnInfo(name = "paid") val paid: Boolean = false,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String? = null,
    @SerialName("payment_status") @ColumnInfo(name = "payment_status") val paymentStatus: String = STATUS_PENDING,
    @SerialName("receipt_url") @ColumnInfo(name = "receipt_url") val receiptUrl: String? = null,
    @SerialName("amount") @ColumnInfo(name = "amount") val amount: Double = 0.0,
    @SerialName("currency") @ColumnInfo(name = "currency") val currency: String? = null
) {
    @Ignore
    @kotlinx.serialization.Transient
    var participantNickname: String? = null

    val isPending: Boolean get() = paymentStatus == STATUS_PENDING
    val isConfirmed: Boolean get() = paymentStatus == STATUS_CONFIRMED

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_CONFIRMED = "confirmed"
    }
}