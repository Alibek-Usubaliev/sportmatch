package com.sportmatch.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MatchFriend(
    @SerialName("user_id") val userId: String,
    val name: String,
    @SerialName("public_id") val publicId: String
)
