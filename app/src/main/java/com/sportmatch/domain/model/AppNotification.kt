package com.sportmatch.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppNotification(
    val id: String,
    val title: String,
    val body: String,
    val topic: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("is_read") val isRead: Boolean = false
)
