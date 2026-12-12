package com.sportmatch.domain.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "team_assignments")
data class TeamAssignment(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    @SerialName("game_id") @ColumnInfo(name = "game_id") val gameId: String,
    @SerialName("user_id") @ColumnInfo(name = "user_id") val userId: String,
    @SerialName("user_name") @ColumnInfo(name = "user_name") val userName: String,
    @SerialName("rating") @ColumnInfo(name = "rating") val rating: Double,
    @SerialName("team_number") @ColumnInfo(name = "team_number") val teamNumber: Int,
    @SerialName("assigned_at") @ColumnInfo(name = "assigned_at") val assignedAt: String? = null
)