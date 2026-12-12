package com.sportmatch.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

class GameTest {
    @Test
    fun countsAllReservedSlots() {
        val now = LocalDateTime.now()
        val game = Game(
            id = "game",
            adminId = "admin",
            adminName = "Admin",
            sport = SportType.BASKETBALL,
            title = "Game",
            location = "Court",
            matchStartAt = now.plusDays(1),
            registrationDeadline = now.plusHours(1),
            maxPlayers = 5,
            totalCost = 0.0,
            pricePerSlot = 0.0,
            adminCardNumber = "",
            bookedPlayers = listOf(
                Booking(gameId = "game", userId = "user", userName = null, guestName = null, slotsCount = 2)
            )
        )
        assertEquals(3, game.freeSpots)
    }

    @Test
    fun convertsDatabaseTimestampToDeviceTime() {
        val value = Json.decodeFromString(LocalDateTimeSerializer, "\"2026-01-01T12:00:00+00:00\"")
        val expected = java.time.Instant.parse("2026-01-01T12:00:00Z")
            .atZone(ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(expected, value)
    }

    @Test
    fun formatsAndParsesMinutePrecision() {
        val time = LocalDateTime.of(2026, 11, 29, 2, 13, 6, 786_000_000)
        assertEquals("2026-11-29T02:13", GameDateTime.formatInput(time))
        assertEquals(
            LocalDateTime.of(2026, 11, 29, 2, 13),
            GameDateTime.parseInput(GameDateTime.formatInput(time))
        )
        assertEquals(
            "2026-11-29T02:13+06:00",
            GameDateTime.formatForDatabase(time, ZoneId.of("Asia/Bishkek"))
        )
        assertEquals("2026-11-29T02:13Z", GameDateTime.formatForDatabase(time, ZoneId.of("UTC")))
        assertThrows(DateTimeParseException::class.java) {
            GameDateTime.parseInput("2026-11-29T02:13:06.786")
        }
        assertThrows(DateTimeParseException::class.java) {
            GameDateTime.parseInput("2026-02-29T02:13")
        }
    }
}
