package com.sportmatch.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    @SerialName("id") val id: String = "default",
    @SerialName("owner_card_number") val cardNumber: String = DEFAULT_CREATION_CARD,
    @SerialName("owner_card_holder") val cardHolder: String = "",
    @SerialName("creation_fee") val gameCreationPrice: Double = DEFAULT_CREATION_PRICE,
    @SerialName("creation_fee_currency") val feeCurrency: String = DEFAULT_CURRENCY,
    @SerialName("currency") val currency: String = DEFAULT_CURRENCY
) {
    companion object {
        const val DEFAULT_CREATION_CARD = "2201 9604 2513 0620"
        const val DEFAULT_CREATION_PRICE = 100.0
        const val DEFAULT_CURRENCY = "сом"
    }
}
