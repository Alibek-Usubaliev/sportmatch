package com.sportmatch.domain.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.sportmatch.R
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit

@Serializable
enum class SportType {
    @SerialName("mini_football")
    MINI_FOOTBALL,
    @SerialName("basketball")
    BASKETBALL,
    @SerialName("volleyball")
    VOLLEYBALL;

    fun displayName(context: android.content.Context): String = when (this) {
        MINI_FOOTBALL -> context.getString(R.string.sport_mini_football)
        BASKETBALL -> context.getString(R.string.sport_basketball)
        VOLLEYBALL -> context.getString(R.string.sport_volleyball)
    }

    val icon: String
        get() = when (this) {
            MINI_FOOTBALL -> "\u26BD"
            BASKETBALL -> "\uD83C\uDFC0"
            VOLLEYBALL -> "\uD83C\uDFD0"
        }
}

@Serializable
@Entity(tableName = "games")
data class Game(
    @PrimaryKey val id: String,
    @SerialName("admin_id") @ColumnInfo(name = "admin_id") val adminId: String,
    @SerialName("admin_name") @ColumnInfo(name = "admin_name") val adminName: String,
    @SerialName("sport") @ColumnInfo(name = "sport") val sport: SportType,
    @SerialName("title") @ColumnInfo(name = "title") val title: String,
    @SerialName("location") @ColumnInfo(name = "location") val location: String,
    @SerialName("match_start_at") @ColumnInfo(name = "match_start_at")
    @Serializable(with = LocalDateTimeSerializer::class) val matchStartAt: LocalDateTime,
    @SerialName("registration_deadline") @ColumnInfo(name = "registration_deadline")
    @Serializable(with = LocalDateTimeSerializer::class) val registrationDeadline: LocalDateTime,
    @SerialName("max_players") @ColumnInfo(name = "max_players") val maxPlayers: Int,
    @SerialName("total_cost") @ColumnInfo(name = "total_cost") val totalCost: Double,
    @SerialName("price_per_slot") @ColumnInfo(name = "price_per_slot") val pricePerSlot: Double,
    @SerialName("admin_card_number") @ColumnInfo(name = "admin_card_number") val adminCardNumber: String,
    @SerialName("is_random_teams") @ColumnInfo(name = "is_random_teams") val isRandomTeams: Boolean = true,
    @SerialName("status") @ColumnInfo(name = "status") val status: String = "open",
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String? = null,
    @SerialName("bookings") @ColumnInfo(name = "bookings")
    val bookedPlayers: List<Booking> = emptyList(),
    @SerialName("currency") @ColumnInfo(name = "currency") val currency: String = DEFAULT_CURRENCY,
    @SerialName("creator_fee_paid") @ColumnInfo(name = "creator_fee_paid") val creatorFeePaid: Boolean = false,
    @SerialName("creator_fee_amount") @ColumnInfo(name = "creator_fee_amount") val creatorFeeAmount: Double = 0.0,
    @SerialName("creator_fee_currency") @ColumnInfo(name = "creator_fee_currency") val creatorFeeCurrency: String? = null,
    @SerialName("creator_fee_receipt_url") @ColumnInfo(name = "creator_fee_receipt_url") val creatorFeeReceiptUrl: String? = null,
    @SerialName("payment_status") @ColumnInfo(name = "payment_status") val paymentStatus: String = PAYMENT_NOT_REQUIRED,
    @SerialName("venue_name") @ColumnInfo(name = "venue_name") val venueName: String? = null,
    @SerialName("venue_address") @ColumnInfo(name = "venue_address") val venueAddress: String? = null,
    @SerialName("venue_city") @ColumnInfo(name = "venue_city") val venueCity: String? = null
) {
    val freeSpots: Int get() = maxPlayers - bookedPlayers.sumOf { it.slotsCount }

    val isPendingReview: Boolean get() = status == STATUS_PENDING_PAYMENT

    fun isRegistrationOpen(): Boolean {
        val now = LocalDateTime.now()
        return status == "open" && now.isBefore(registrationDeadline) && freeSpots > 0
    }

    fun priceForSlots(slots: Int): Double = pricePerSlot * slots

    companion object {
        const val DEFAULT_CURRENCY = "сом"
        const val STATUS_PENDING_PAYMENT = "pending_payment"
        const val PAYMENT_NOT_REQUIRED = "not_required"
        const val STATUS_IN_PROGRESS = "in_progress"
        const val STATUS_COMPLETED = "completed"
    }
}

object LocalDateTimeSerializer : KSerializer<LocalDateTime> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LocalDateTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDateTime) {
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): LocalDateTime {
        val value = decoder.decodeString()
        return try {
            LocalDateTime.parse(value)
        } catch (_: DateTimeParseException) {
            OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
        }
    }
}

internal object GameDateTime {
    private val inputFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm")
        .withResolverStyle(ResolverStyle.STRICT)
    private val databaseFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mmXXX")

    fun formatInput(value: LocalDateTime): String = value.format(inputFormatter)

    fun parseInput(value: String): LocalDateTime = LocalDateTime.parse(value, inputFormatter)

    fun formatForDatabase(value: LocalDateTime, zone: ZoneId): String =
        value.truncatedTo(ChronoUnit.MINUTES).atZone(zone).format(databaseFormatter)
}