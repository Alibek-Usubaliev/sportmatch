package com.sportmatch.data.repository

import android.util.Log
import com.sportmatch.BuildConfig
import com.sportmatch.data.ReceiptStorage
import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.PlayoffRound
import com.sportmatch.domain.model.PrizeMode
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.domain.model.MatchFriend
import com.sportmatch.domain.model.TournamentFormat
import com.sportmatch.domain.model.TournamentMatch
import com.sportmatch.domain.model.TournamentRegistration
import com.sportmatch.domain.model.TournamentSport
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.repository.TournamentRepository
import com.sportmatch.domain.repository.TournamentNotificationException
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

class TournamentRepositoryImpl : TournamentRepository {
    companion object {
        private const val TAG = "TournamentRepository"
    }

    override suspend fun getTournaments(): List<Tournament> =
        SupabaseClient.getInstance()
            .from("tournaments")
            .select {
                order("created_at", Order.DESCENDING)
            }
            .decodeList()

    override suspend fun createTournament(newTournament: Tournament): Result<Unit> {
        return try {
            val supabase = SupabaseClient.getInstance()
            val user = supabase.auth.currentUserOrNull()
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы создать турнир."))
            val userId = user.id
            val ownerProfile = supabase.from("profiles")
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeList<OwnerProfileFlag>()
                .firstOrNull()
            if (ownerProfile?.isOwner != true) {
                return Result.failure(IllegalAccessException("Создавать чемпионаты может только владелец приложения."))
            }

            val createdTournament = supabase.from("tournaments").insert(
                newTournament.toInsertPayload(userId, includeTeamsCount = true)
            ) {
                select()
            }.decodeSingle<TournamentCreatedId>()

            val notificationTitle = "Новый чемпионат"
            val notificationBody = "Создан чемпионат: ${newTournament.title}"
            try {
                sendChampionshipNotificationIfConfigured(
                    notificationTitle,
                    notificationBody,
                    createdTournament.id
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                throw TournamentNotificationException(exception)
            }
            Result.success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun updateTournament(tournament: Tournament): Result<Unit> {
        return try {
            val id = tournament.id ?: return Result.failure(IllegalArgumentException("Турнир не найден."))
            val userId = SupabaseClient.getInstance().auth.currentUserOrNull()?.id
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт."))
            val updated = SupabaseClient.getInstance().from("tournaments").update(
                tournament.toInsertPayload(userId, includeTeamsCount = true, includeCreator = false)
            ) {
                filter { eq("id", id) }
                select()
            }.decodeList<TournamentCreatedId>()
            if (updated.isEmpty()) {
                Result.failure(IllegalStateException("Турнир не обновлён."))
            } else {
                Result.success(Unit)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun deleteTournament(tournamentId: String): Result<Unit> = try {
        SupabaseClient.getInstance().postgrest.rpc(
            "delete_tournament",
            buildJsonObject { put("p_tournament_id", tournamentId) }
        )
        Result.success(Unit)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (exception: Exception) {
        Result.failure(exception)
    }

    override suspend fun saveSchedule(
        tournamentId: String,
        matches: List<TournamentMatch>,
        playoff: List<PlayoffRound>?,
        status: String
    ): Result<Unit> {
        return try {
            val json = SupabaseClient.responseJson
            val updated = SupabaseClient.getInstance().from("tournaments").update(
                buildJsonObject {
                    put("matches", json.encodeToJsonElement(ListSerializer(TournamentMatch.serializer()), matches))
                    put(
                        "playoff_bracket",
                        playoff?.let { json.encodeToJsonElement(ListSerializer(PlayoffRound.serializer()), it) }
                            ?: JsonNull
                    )
                    put("status", status)
                }
            ) {
                filter { eq("id", tournamentId) }
                select()
            }.decodeList<TournamentCreatedId>()
            if (updated.isEmpty()) {
                Result.failure(IllegalStateException("Турнир не обновлён."))
            } else {
                Result.success(Unit)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun registerTeam(
        tournament: Tournament,
        slotNumber: Int?,
        teamName: String,
        players: List<String>,
        receipt: ReceiptFile?
    ): Result<Unit> {
        return try {
            val supabase = SupabaseClient.getInstance()
            val user = supabase.auth.currentUserOrNull()
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы записать команду."))
            val tournamentId = tournament.id
                ?: return Result.failure(IllegalArgumentException("Турнир не найден."))
            val receiptPath = receipt?.let { ReceiptStorage.upload(user.id, it.bytes, it.contentType) }
            supabase.from("tournament_registrations").insert(
                buildJsonObject {
                    put("tournament_id", tournamentId)
                    put("user_id", user.id)
                    put("team_name", teamName.trim())
                    put("squad_players", JsonArray(players.map { JsonPrimitive(it) }))
                    put("fee_paid", tournament.entryFee)
                    put("currency", tournament.currency)
                    put("status", TournamentRegistration.STATUS_PENDING)
                    if (slotNumber != null) put("slot_number", slotNumber)
                    if (receiptPath != null) put("receipt_url", receiptPath)
                }
            ) {
                select()
            }.decodeSingle<TournamentRegistration>()
            Result.success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun resolvePlayerNames(playerIds: List<String>): Map<String, String> {
        val supabase = SupabaseClient.getInstance()
        val resolved = mutableMapOf<String, String>()
        playerIds.distinct().forEach { playerId ->
            val normalized = playerId.trim().uppercase()
            if (!normalized.matches(Regex("[A-Z]{2}[0-9]{4}"))) {
                resolved[playerId] = playerId.trim()
                return@forEach
            }
            runCatching {
                supabase.postgrest.rpc(
                    "lookup_match_friend",
                    buildJsonObject { put("p_public_id", normalized) }
                ).decodeList<MatchFriend>().firstOrNull()
            }.getOrNull()?.let { friend ->
                resolved[playerId] = friend.name.trim().ifBlank { playerId.trim() }
            } ?: run {
                resolved[playerId] = playerId.trim()
            }
        }
        return resolved
    }

    override suspend fun getRegistrations(): List<TournamentRegistration> =
        SupabaseClient.getInstance()
            .from("tournament_registrations")
            .select {
                order("created_at", Order.DESCENDING)
            }
            .decodeList()

    private suspend fun sendChampionshipNotificationIfConfigured(
            title: String,
            body: String,
            tournamentId: String
        ) {
            val endpoint = BuildConfig.CHAMPIONSHIP_NOTIFICATION_ENDPOINT.trim()
            if (endpoint.isEmpty()) {
                Log.i(TAG, "Championship notification event saved; no delivery endpoint is configured.")
                return
            }

            val supabase = SupabaseClient.getInstance()
            val accessToken = supabase.auth.currentSessionOrNull()?.accessToken
                ?: error("Нет активной сессии для вызова endpoint уведомлений.")
            val payload = buildJsonObject {
                put("topic", "all_users")
                put("title", title)
                put("body", body)
                put("tournament_id", tournamentId)
            }.toString()

            withContext(Dispatchers.IO) {
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 15_000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("apikey", SupabaseClient.ANON_KEY)
                    connection.setRequestProperty("Authorization", "Bearer $accessToken")
                    connection.outputStream.use { output ->
                        output.write(payload.toByteArray(Charsets.UTF_8))
                    }
                    val responseCode = connection.responseCode
                    if (responseCode !in 200..299) {
                        val responseText = connection.errorStream?.bufferedReader()?.use { it.readText() }
                        error("Endpoint уведомлений вернул HTTP $responseCode: ${responseText.orEmpty()}")
                    }
                } finally {
                    connection.disconnect()
            }
        }
    }

    @Serializable
    private data class TournamentCreatedId(
        @SerialName("id") val id: String
    )

    @Serializable
    private data class OwnerProfileFlag(
        @SerialName("is_owner") val isOwner: Boolean = false
    )

    private fun Tournament.toInsertPayload(
        userId: String,
        includeTeamsCount: Boolean,
        includeCreator: Boolean = true
    ) = buildJsonObject {
        put("title", title)
        put("venue", venue)
        put("currency", currency.trim())
        put("entry_fee", entryFee)
        put("prize_mode", if (prizeMode == PrizeMode.SINGLE) "single" else "top3")
        put("prize_1st", prize1st?.let { JsonPrimitive(it) } ?: JsonNull)
        put("prize_2nd", prize2nd?.let { JsonPrimitive(it) } ?: JsonNull)
        put("prize_3rd", prize3rd?.let { JsonPrimitive(it) } ?: JsonNull)
        put("prize_total", prizeTotal?.let { JsonPrimitive(it) } ?: JsonNull)
        put("sport_type", sportType.serializedValue)
        put("format", format.serializedValue)
        put("status", status)
        put("courts_count", courtsCount)
        put("match_duration_min", matchDurationMin)
        put("break_duration_min", breakDurationMin)
        put("start_date", startDate?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
        put(
            "registration_deadline",
            registrationDeadline?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull
        )
        if (includeCreator) put("created_by", userId)
        if (includeTeamsCount) teamsCount?.let { put("teams_count", it) }
    }

    private val TournamentSport.serializedValue: String
        get() = when (this) {
            TournamentSport.FOOTBALL -> "football"
            TournamentSport.BASKETBALL -> "basketball"
            TournamentSport.VOLLEYBALL -> "volleyball"
        }

    private val TournamentFormat.serializedValue: String
        get() = when (this) {
            TournamentFormat.LEAGUE -> "league"
            TournamentFormat.KNOCKOUT -> "knockout"
            TournamentFormat.GROUPS_KNOCKOUT -> "groups_knockout"
        }
}
