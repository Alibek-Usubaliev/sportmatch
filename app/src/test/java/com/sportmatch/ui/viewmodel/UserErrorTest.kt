package com.sportmatch.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.IOException

class UserErrorTest {
    @Test
    fun sanitizesUnexpectedBookingExceptionDetails() {
        val error = IllegalStateException(
            "Authorization: Bearer secret https://example.test apikey=private"
        )
        assertEquals(
            "Сервер отклонил бронирование: Authorization: Bearer [скрыто] [адрес скрыт] apikey=[скрыто]",
            userError(error, "Не удалось создать бронь.", booking = true)
        )
    }

    @Test
    fun hidesNetworkExceptionDetails() {
        val error = IOException("Authorization: Bearer secret https://example.test")
        assertEquals(
            "Не удалось связаться с сервером. Проверьте соединение и повторите попытку.",
            userError(error, "Ошибка")
        )
    }

    @Test
    fun sanitizesUnexpectedServerDetails() {
        val details = safeServerDetails(
            "Authorization: Bearer secret apikey=private https://example.test/path"
        )

        assertNotNull(details)
        assertFalse(details!!.contains("secret"))
        assertFalse(details.contains("private"))
        assertFalse(details.contains("example.test"))
        assertEquals("Authorization: Bearer [скрыто] apikey=[скрыто] [адрес скрыт]", details)
    }

    @Test
    fun showsSanitizedBookingDetailsForNonRestExceptions() {
        val error = IllegalStateException("Database rejected insert at https://example.test/booking")

        assertEquals(
            "Сервер отклонил бронирование: Database rejected insert at [адрес скрыт]",
            userError(error, "Не удалось создать бронь.", booking = true)
        )
    }

    @Test
    fun showsSanitizedServerDetailsWhenRequested() {
        val error = IllegalStateException(
            "Database rejected winner list. apikey=private https://example.test/path"
        )

        assertEquals(
            "Сервер отклонил запрос: Database rejected winner list. apikey=[скрыто] [адрес скрыт]",
            userError(error, "Не удалось сохранить победителей.", includeServerDetails = true)
        )
    }
}
