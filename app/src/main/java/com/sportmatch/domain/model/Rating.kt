package com.sportmatch.domain.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "ratings")
data class Rating(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    @SerialName("game_id") @ColumnInfo(name = "game_id") val gameId: String,
    @SerialName("rater_user_id") @ColumnInfo(name = "rater_user_id") val ratedByUserId: String,
    @SerialName("rated_user_id") @ColumnInfo(name = "rated_user_id") val ratedUserId: String,
    @SerialName("score") @ColumnInfo(name = "score") val score: Int,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String? = null
)