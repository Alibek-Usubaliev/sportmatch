package com.sportmatch.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Venue(
    val id: String,
    val name: String,
    val address: String,
    val city: String
) {
    val displayAddress: String
        get() = listOf(address, city).filter(String::isNotBlank).joinToString(", ")
}
