package com.sportmatch.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserTest {
    @Test
    fun fallbackReadableIdUsesTwoLettersAndFourDigits() {
        val readableId = User(id = "f1f273e7-c234-4be2-91fa-1234567890ab").readableId

        assertTrue(readableId.matches(Regex("[A-Z]{2}\\d{4}")))
    }

    @Test
    fun validPublicIdIsDisplayedUppercase() {
        assertEquals("SM1234", User(id = "user", publicId = "sm1234").readableId)
    }

    @Test
    fun legacyPublicIdFallsBackToShortFormat() {
        val readableId = User(id = "f1f273e7-c234-4be2-91fa-1234567890ab", publicId = "SM-OLD")
            .readableId

        assertTrue(readableId.matches(Regex("[A-Z]{2}\\d{4}")))
    }
}
