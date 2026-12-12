package com.sportmatch.data

import com.sportmatch.domain.model.AppSettings
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.LeaderboardEntry
import com.sportmatch.domain.model.PrizeMode
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentFormat
import com.sportmatch.domain.model.TournamentRegistration
import com.sportmatch.domain.model.TournamentSport
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.typeOf

class SupabaseSerializationTest {
    @Serializable
    data class OwnerFlag(val is_owner: Boolean)

    @Serializable
    data class CreatedId(val id: String)

    @Test
    fun sdkSerializerDecodesCompleteOwnerAndInsertResponses() {
        val serializer = SupabaseClient.responseSerializer
        val owner = serializer.decode<List<OwnerFlag>>(
            typeOf<List<OwnerFlag>>(),
            """[{"id":"user-1","is_owner":true,"email":"owner@example.test"}]"""
        )
        val created = serializer.decode<CreatedId>(
            typeOf<CreatedId>(),
            """{"id":"created-1","title":"Match","created_at":"2026-01-01T00:00:00Z"}"""
        )
        assertTrue(owner.single().is_owner)
        assertEquals("created-1", created.id)
    }

    @Test
    fun sdkSerializerDecodesTournamentGameAndSettingsResponses() {
        val serializer = SupabaseClient.responseSerializer
        val tournament = serializer.decode<Tournament>(
            typeOf<Tournament>(),
            """{"id":"t1","title":"Cup","venue":"Court","sport_type":"football","format":"league","status":"draft","courts_count":1,"match_duration_min":15,"break_duration_min":5,"teams_count":4,"team_slots":[{"number":1,"result":null},{"number":2,"result":3}],"extra_column":true}"""
        )
        val game = serializer.decode<Game>(
            typeOf<Game>(),
            """{"id":"g1","admin_id":"u1","admin_name":"Admin","sport":"basketball","title":"Game","location":"Court","match_start_at":"2026-11-29T02:13:00+06:00","registration_deadline":"2026-11-29T01:58:00+06:00","max_players":4,"total_cost":100,"price_per_slot":25,"admin_card_number":"123","bookings":[],"extra_column":"value"}"""
        )
        val settings = serializer.decode<AppSettings>(
            typeOf<AppSettings>(),
            """{"id":"default","card_number":"old","game_creation_price":1,"owner_card_number":"123","owner_card_holder":"Ivan I.","creation_fee":100,"creation_fee_currency":"KZT","currency":"USD","updated_at":"2026-01-01T00:00:00Z"}"""
        )
        assertEquals(TournamentSport.FOOTBALL, tournament.sportType)
        assertEquals(TournamentFormat.LEAGUE, tournament.format)
        assertEquals(4, tournament.teamsCount)
        assertEquals("Court", tournament.venue)
        assertEquals(2, tournament.teamSlots?.size)
        assertEquals(1, tournament.teamSlots?.first()?.number)
        assertEquals("g1", game.id)
        assertEquals("сом", game.currency)
        assertEquals("123", settings.cardNumber)
        assertEquals("Ivan I.", settings.cardHolder)
        assertEquals(100.0, settings.gameCreationPrice, 0.0)
        assertEquals("KZT", settings.feeCurrency)
        assertEquals("USD", settings.currency)
    }

    @Test
    fun sdkSerializerDecodesPaymentTournamentAndLeaderboardFields() {
        val serializer = SupabaseClient.responseSerializer
        val game = serializer.decode<Game>(
            typeOf<Game>(),
            """{"id":"g1","admin_id":"u1","admin_name":"Admin","sport":"basketball","title":"Game","location":"Court","match_start_at":"2026-11-29T02:13:00+06:00","registration_deadline":"2026-11-29T01:58:00+06:00","max_players":4,"total_cost":100,"price_per_slot":25,"admin_card_number":"123","status":"pending_payment","currency":"KZT","creator_fee_paid":false,"creator_fee_amount":100.00,"creator_fee_currency":"USD","creator_fee_receipt_url":"u1/r.jpg","payment_status":"pending","bookings":[{"id":"b1","game_id":"g1","user_id":"u2","user_name":"W","guest_name":null,"slots_count":2,"paid":false,"payment_status":"pending","receipt_url":"u2/b.jpg","amount":50,"currency":"KZT"}]}"""
        )
        assertEquals("KZT", game.currency)
        assertEquals("pending", game.paymentStatus)
        assertEquals(100.0, game.creatorFeeAmount, 0.0)
        assertTrue(game.isPendingReview)
        assertTrue(game.bookedPlayers.single().isPending)
        assertEquals(2, game.freeSpots)

        val tournament = serializer.decode<Tournament>(
            typeOf<Tournament>(),
            """{"id":"t1","title":"Cup","venue":"Court","sport_type":"football","format":"knockout","status":"draft","courts_count":1,"match_duration_min":15,"break_duration_min":5,"teams_count":4,"currency":"USD","entry_fee":50.00,"prize_mode":"single","prize_total":"1000","prize_1st":null,"team_slots":[{"number":1,"result":null,"team_name":"Lions","registration_id":"r1"},{"number":2,"result":null}],"matches":[],"playoff_bracket":[{"name":"Финал","matches":[{"id":"po-0-0","round":"Финал","team_a":"A","team_b":null,"bye":true}]}]}"""
        )
        assertEquals("USD", tournament.currency)
        assertEquals(50.0, tournament.entryFee, 0.0)
        assertEquals(PrizeMode.SINGLE, tournament.prizeMode)
        assertEquals("1000", tournament.prizeTotal)
        assertEquals(listOf("Lions"), tournament.teamNames)
        assertTrue(tournament.matches.isEmpty())
        assertTrue(tournament.playoffBracket!!.single().matches.single().bye)
        assertTrue(tournament.isLocked)

        val registration = serializer.decode<TournamentRegistration>(
            typeOf<TournamentRegistration>(),
            """{"id":"r1","tournament_id":"t1","user_id":"u2","team_name":"Lions","squad_players":["a","b"],"fee_paid":50,"currency":"USD","receipt_url":"u2/r.jpg","status":"pending","created_at":"2026-01-01T00:00:00Z"}"""
        )
        assertEquals(listOf("a", "b"), registration.squadPlayers)

        val entry = serializer.decode<LeaderboardEntry>(
            typeOf<LeaderboardEntry>(),
            """{"id":"u1","name":"Una","rating":7.5,"matches_played":4,"wins":3}"""
        )
        assertEquals(75, entry.winRatePercent)
    }

    @Test
    fun sdkSerializerDecodesReservedSlotsRegistrationReviewAndProfileFields() {
        val serializer = SupabaseClient.responseSerializer
        val tournament = serializer.decode<Tournament>(
            typeOf<Tournament>(),
            """{"id":"t1","title":"Cup","sport_type":"football","format":"league","status":"draft","courts_count":1,"match_duration_min":15,"break_duration_min":5,"teams_count":4,"team_slots":[{"number":1,"result":null},{"number":2,"result":null,"reserved":true,"pending_team":"Tigers","registration_id":"r2"},{"number":3,"result":null,"team_name":"Lions","registration_id":"r1"}]}"""
        )
        val slots = tournament.teamSlots!!
        assertTrue(slots[0].isFree)
        assertTrue(!slots[1].isFree)
        assertEquals("Tigers", slots[1].pendingTeam)
        assertTrue(!slots[2].isFree)
        assertEquals(listOf("Lions"), tournament.teamNames)

        val approved = serializer.decode<TournamentRegistration>(
            typeOf<TournamentRegistration>(),
            """{"id":"r1","tournament_id":"t1","user_id":"u2","team_name":"Lions","squad_players":["a"],"fee_paid":50,"currency":"USD","slot_number":3,"status":"approved"}"""
        )
        val legacy = approved.copy(status = "confirmed")
        val pending = approved.copy(status = "pending")
        assertEquals(3, approved.slotNumber)
        assertTrue(approved.isApproved)
        assertTrue(legacy.isApproved)
        assertTrue(pending.isPending && !pending.isApproved)

        val user = serializer.decode<com.sportmatch.domain.model.User>(
            typeOf<com.sportmatch.domain.model.User>(),
            """{"id":"u1","email":"a@b.c","name":"Ali","age":21,"phone":"+996","player_position":"GK","is_owner":false}"""
        )
        assertEquals("+996", user.phone)
        assertEquals("GK", user.playerPosition)
    }
}
