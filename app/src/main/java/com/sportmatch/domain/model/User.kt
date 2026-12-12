package com.sportmatch.domain.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.absoluteValue

@Serializable
@Entity(tableName = "profiles")
data class User(
    @PrimaryKey val id: String,
    @SerialName("email") @ColumnInfo(name = "email") val email: String? = null,
    @SerialName("name") @ColumnInfo(name = "name") val name: String? = null,
    @SerialName("age") @ColumnInfo(name = "age") val age: Int? = null,
    @SerialName("rating") @ColumnInfo(name = "rating") val rating: Double? = null,
    @SerialName("fcm_token") @ColumnInfo(name = "fcm_token") val fcmToken: String? = null,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String? = null,
    @SerialName("is_owner") @ColumnInfo(name = "is_owner") val isOwner: Boolean = false,
    @SerialName("matches_played") @ColumnInfo(name = "matches_played") val matchesPlayed: Int = 0,
    @SerialName("wins") @ColumnInfo(name = "wins") val wins: Int = 0,
    @SerialName("phone") @ColumnInfo(name = "phone") val phone: String? = null,
    @SerialName("player_position") @ColumnInfo(name = "player_position") val playerPosition: String? = null,
    @SerialName("public_id") @ColumnInfo(name = "public_id") val publicId: String? = null,
    @SerialName("nickname") @ColumnInfo(name = "nickname") val nickname: String? = null
) {
    val readableId: String
        get() = publicId?.trim()?.uppercase()?.takeIf { it.matches(Regex("[A-Z]{2}\\d{4}")) }
            ?: id.takeIf { it.isNotBlank() }
                ?.let { "SM${(it.hashCode().toLong().absoluteValue % 10_000L).toString().padStart(4, '0')}" }
            ?: "ID не назначен"

    companion object {
        val empty = User(id = "", email = null, name = null, age = null)
    }
}