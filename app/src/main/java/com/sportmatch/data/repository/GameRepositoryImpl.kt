package com.sportmatch.data.repository

import android.util.Log
import com.sportmatch.data.ReceiptStorage
import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.AppSettings
import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.MatchFriend
import com.sportmatch.domain.model.GameDateTime
import com.sportmatch.domain.model.MyBooking
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.domain.model.Venue
import com.sportmatch.domain.repository.GameRepository
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId

class GameRepositoryImpl : GameRepository {

    override suspend fun createGameWithPayment(
        game: Game,
        receiptBytes: ByteArray,
        receiptContentType: String,
        paymentCardNumber: String,
        paymentAmount: Double
    ): Result<String> {
        return try {
            val supabase = SupabaseClient.getInstance()
            val user = supabase.auth.currentUserOrNull()
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы создать игру."))
            if (isOwner(supabase, user.id)) {
                return Result.failure(IllegalAccessException("Владельцу приложения не требуется оплачивать создание игры."))
            }
            val appSettings = supabase.from("app_settings")
                .select {
                    filter {
                        eq("id", "default")
                    }
                }
                .decodeList<AppSettings>()
                .firstOrNull()
                ?: return Result.failure(
                    IllegalStateException(
                        "Настройки оплаты не найдены в Supabase (app_settings, id=default)."
                    )
                )
            if (paymentCardNumber != appSettings.cardNumber ||
                paymentAmount.toBigDecimal().compareTo(appSettings.gameCreationPrice.toBigDecimal()) != 0
            ) {
                return Result.failure(IllegalStateException("Реквизиты или цена оплаты изменились. Обновите экран и проверьте чек заново."))
            }
            val receiptHash = ReceiptStorage.sha256(receiptBytes)

            val receiptUrl = ReceiptStorage.upload(user.id, receiptBytes, receiptContentType)

            val adminName = resolveDisplayName(
                supabase,
                user.id,
                user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull,
                user.email
            )
            val createdGame = insertGame(supabase, game, user.id, adminName, receiptUrl)
            try {
                supabase.from("game_payments").insert(buildJsonObject {
                    put("user_id", user.id)
                    put("game_id", createdGame.id)
                    put("amount", paymentAmount)
                    put("card_number", paymentCardNumber)
                    put("receipt_url", receiptUrl)
                    put("receipt_hash", receiptHash)
                    put("recognized_text", "")
                    put("status", "pending")
                })
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                try {
                    supabase.from("games").delete {
                        filter {
                            eq("id", createdGame.id)
                        }
                    }
                } catch (cleanupException: Exception) {
                    exception.addSuppressed(cleanupException)
                }
                throw exception
            }
            Result.success(createdGame.id)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun createGameWithoutPayment(game: Game): Result<String> {
        return try {
            val supabase = SupabaseClient.getInstance()
            val user = supabase.auth.currentUserOrNull()
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы создать игру."))
            if (!isOwner(supabase, user.id)) {
                val fee = supabase.from("app_settings")
                    .select { filter { eq("id", "default") } }
                    .decodeList<AppSettings>()
                    .firstOrNull()
                    ?.gameCreationPrice
                    ?: return Result.failure(IllegalStateException("Настройки оплаты не найдены."))
                if (fee > 0) {
                    return Result.failure(IllegalAccessException("Создание игры требует оплаты комиссии владельцу."))
                }
            }
            val adminName = resolveDisplayName(
                supabase,
                user.id,
                user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull,
                user.email
            )
            val createdGame = insertGame(supabase, game, user.id, adminName)
            Result.success(createdGame.id)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun updateGame(game: Game): Result<Unit> {
        return try {
            val supabase = SupabaseClient.getInstance()
            val user = supabase.auth.currentUserOrNull()
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы изменить игру."))
            if (game.adminId != user.id) {
                return Result.failure(IllegalAccessException("Изменить игру может только её организатор."))
            }
            saveVenueIfNew(supabase, game)
            val updated = supabase.from("games").update(gamePayload(game)) {
                filter {
                    eq("id", game.id)
                    eq("admin_id", user.id)
                }
                select()
            }.decodeList<CreatedGameId>()
            if (updated.isEmpty()) {
                Result.failure(IllegalStateException("Игра не обновлена. Проверьте права организатора."))
            } else {
                Result.success(Unit)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun updateGameStatus(gameId: String, status: String): Result<Unit> {
        return try {
            require(status in setOf("open", Game.STATUS_IN_PROGRESS, Game.STATUS_COMPLETED)) {
                "Недопустимый статус игры."
            }
            val userId = SupabaseClient.getInstance().auth.currentUserOrNull()?.id
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы изменить статус игры."))
            val updated = SupabaseClient.getInstance().from("games").update(
                buildJsonObject { put("status", status) }
            ) {
                filter {
                    eq("id", gameId)
                    eq("admin_id", userId)
                }
                select()
            }.decodeList<CreatedGameId>()
            if (updated.isEmpty()) {
                Result.failure(IllegalStateException("Статус игры не обновлён. Проверьте права организатора."))
            } else {
                Result.success(Unit)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override fun searchVenues(query: String): Flow<List<Venue>> = flow {
        val normalizedQuery = query.trim()
        if (normalizedQuery.length < 2) {
            emit(emptyList())
            return@flow
        }
        val venues = SupabaseClient.getInstance().from("venues")
            .select()
            .decodeList<Venue>()
            .filter { it.name.contains(normalizedQuery, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
            .take(10)
        emit(venues)
    }

    override fun getActiveGames(): Flow<List<Game>> = flow {
        val supabase = SupabaseClient.getInstance()
        emit(loadActiveGamesWithTimeout())
        while (true) {
            val channel = supabase.channel("games-changes")
            val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "games"
            }
            val connected = try {
                withTimeoutOrNull(10_000L) { channel.subscribe() } != null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                Log.w("GameRepository", "Realtime unavailable; retrying with polling.")
                false
            }
            try {
                if (connected) {
                    emit(loadActiveGamesWithTimeout())
                    changes.catch {
                        Log.w("GameRepository", "Realtime disconnected; retrying with polling.")
                    }.collect { emit(loadActiveGamesWithTimeout()) }
                }
            } finally {
                withContext(NonCancellable) {
                    try {
                        withTimeoutOrNull(5_000L) { channel.unsubscribe() }
                    } catch (exception: Exception) {
                        Log.w("GameRepository", "Unable to close realtime channel.")
                    }
                }
            }
            delay(30_000L)
            emit(loadActiveGamesWithTimeout())
        }
    }

    override fun getGameById(gameId: String): Flow<Game?> = flow {
        val supabase = SupabaseClient.getInstance()
        val games = supabase.from("games")
            .select {
                filter {
                    eq("id", gameId)
                }
            }
            .decodeList<Game>()
        emit(attachPublicParticipants(games).firstOrNull())
    }

    override fun getMyGameBooking(gameId: String, userId: String): Flow<Booking?> = flow {
        val bookings = SupabaseClient.getInstance().from("bookings").select {
            filter {
                eq("game_id", gameId)
                eq("user_id", userId)
            }
        }.decodeList<Booking>()
        emit(bookings.firstOrNull())
    }

    override fun findFriendByShortId(shortId: String): Flow<MatchFriend?> = flow {
        require(shortId.matches(Regex("[A-Za-z]{2}\\d{4}"))) {
            "Введите короткий ID в формате двух букв и четырёх цифр."
        }
        val friend = SupabaseClient.getInstance().postgrest.rpc(
            "lookup_match_friend",
            buildJsonObject { put("p_public_id", shortId.uppercase()) }
        ).decodeList<MatchFriend>().firstOrNull()
        emit(friend)
    }

    override fun joinGame(
        gameId: String,
        slots: Int,
        guestName: String?,
        friendUserId: String?,
        receipt: ReceiptFile?
    ): Flow<Booking> = flow {
        val supabase = SupabaseClient.getInstance()
        val user = supabase.auth.currentUserOrNull()
            ?: error("User not authenticated")
        val userName = resolveDisplayName(
            supabase,
            user.id,
            user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull,
            user.email
        )
        val receiptUrl = receipt?.let { ReceiptStorage.upload(user.id, it.bytes, it.contentType) }

        supabase.postgrest.rpc(
            "create_match_booking",
            buildJsonObject {
                put("p_game_id", gameId)
                put("p_slots", slots)
                put("p_guest_name", guestName)
                put("p_friend_user_id", friendUserId)
                put("p_receipt_url", receiptUrl)
            }
        )

        val booking = supabase.from("bookings").select {
            filter {
                eq("game_id", gameId)
                eq("user_id", user.id)
            }
            order("created_at", Order.DESCENDING)
            limit(1)
        }.decodeList<Booking>().firstOrNull()
            ?: error("Бронирование создано, но сохранённую заявку не удалось загрузить")
        emit(booking)
    }

    override fun cancelBooking(bookingId: String): Flow<Unit> = flow {
        SupabaseClient.getInstance().from("bookings").delete {
            filter {
                eq("id", bookingId)
            }
        }
        emit(Unit)
    }

    override fun getMyBookings(userId: String): Flow<List<MyBooking>> = flow {
        val bookings = SupabaseClient.getInstance().from("bookings")
            .select(Columns.raw("id,game_id,slots_count,payment_status,amount,currency,games(*)")) {
                filter {
                    eq("user_id", userId)
                }
            }
            .decodeList<MyBooking>()
        emit(bookings)
    }

    override fun getPendingGameCreations(): Flow<List<Game>> = flow {
        val games = SupabaseClient.getInstance().from("games")
            .select {
                filter {
                    eq("payment_status", "pending")
                    eq("status", Game.STATUS_PENDING_PAYMENT)
                }
            }
            .decodeList<Game>()
        emit(games)
    }

    override fun getMyCreatedGames(userId: String): Flow<List<Game>> = flow {
        val games = SupabaseClient.getInstance().from("games")
            .select(Columns.raw("*,bookings(*)")) {
                filter {
                    eq("admin_id", userId)
                }
            }
            .decodeList<Game>()
        emit(games)
    }

    override fun deleteGame(gameId: String): Flow<Unit> = flow {
        SupabaseClient.getInstance().from("games").delete {
            filter {
                eq("id", gameId)
            }
        }
        emit(Unit)
    }

    private suspend fun loadActiveGames(): List<Game> {
        val supabase = SupabaseClient.getInstance()
        val openGames = supabase.from("games")
            .select {
                filter {
                    eq("status", "open")
                }
            }
            .decodeList<Game>()
        val runningGames = supabase.from("games")
            .select {
                filter {
                    eq("status", Game.STATUS_IN_PROGRESS)
                }
            }
            .decodeList<Game>()
        val now = LocalDateTime.now()
        val activeGames = (openGames.filter { it.matchStartAt.isAfter(now) && it.registrationDeadline.isAfter(now) } +
            runningGames).distinctBy(Game::id)
        return attachPublicParticipants(activeGames)
    }

    private suspend fun attachPublicParticipants(games: List<Game>): List<Game> {
        if (games.isEmpty()) return games
        val gameIds = games.map(Game::id).toSet()
        val participants = SupabaseClient.getInstance().from("game_participants")
            .select {
                filter {
                    isIn("game_id", gameIds.toList())
                }
            }
            .decodeList<PublicGameParticipant>()
            .filter { it.gameId in gameIds }
            .groupBy(PublicGameParticipant::gameId)

        return games.map { game ->
            val bookings = participants[game.id].orEmpty().mapIndexed { index, participant ->
                Booking(
                    id = "${game.id}:participant:$index",
                    gameId = game.id,
                    userId = "",
                    userName = participant.participantName,
                    guestName = null,
                    slotsCount = 1,
                    paid = participant.status == Booking.STATUS_CONFIRMED,
                    paymentStatus = participant.status
                ).apply { participantNickname = participant.nickname }
            }
            game.copy(bookedPlayers = bookings)
        }
    }

    private suspend fun loadActiveGamesWithTimeout(): List<Game> =
        withTimeoutOrNull(30_000L) { loadActiveGames() }
            ?: throw IOException("Сервер не ответил вовремя при загрузке игр.")

    private suspend fun insertGame(
        supabase: io.github.jan.supabase.SupabaseClient,
        game: Game,
        userId: String,
        adminName: String,
        feeReceiptUrl: String? = null
    ): CreatedGameId {
        saveVenueIfNew(supabase, game)
        val created = supabase.from("games")
        .insert(gamePayload(game, userId, adminName, feeReceiptUrl, status = "open")) {
            select()
        }
        .decodeSingle<CreatedGameId>()
        if (created.adminId != userId) {
            throw IllegalStateException("Игра сохранена без привязки к текущему организатору.")
        }
        return created
    }

    private fun gamePayload(
        game: Game,
        userId: String? = null,
        adminName: String? = null,
        feeReceiptUrl: String? = null,
        status: String? = null
    ) = buildJsonObject {
            if (userId != null) put("admin_id", userId)
            if (adminName != null) put("admin_name", adminName)
            put("sport", game.sport.name.lowercase())
            put("title", game.title)
            put("location", game.location)
            put("venue_name", game.venueName)
            put("venue_address", game.venueAddress)
            put("venue_city", game.venueCity)
            put("match_start_at", GameDateTime.formatForDatabase(game.matchStartAt, ZoneId.systemDefault()))
            put("registration_deadline", GameDateTime.formatForDatabase(game.registrationDeadline, ZoneId.systemDefault()))
            put("max_players", game.maxPlayers)
            put("total_cost", game.totalCost)
            put("price_per_slot", game.pricePerSlot)
            put("admin_card_number", game.adminCardNumber)
            put("is_random_teams", game.isRandomTeams)
            put("currency", game.currency.trim())
            if (status != null) put("status", status)
            if (feeReceiptUrl != null) put("creator_fee_receipt_url", feeReceiptUrl)
        }

    private suspend fun saveVenueIfNew(
        supabase: io.github.jan.supabase.SupabaseClient,
        game: Game
    ) {
        val name = game.venueName?.trim().orEmpty()
        if (name.isBlank()) return
        val address = game.venueAddress?.trim().orEmpty()
        val city = game.venueCity?.trim().orEmpty()
        val matches = supabase.from("venues").select().decodeList<Venue>()
        if (matches.any {
                it.name.equals(name, ignoreCase = true) &&
                    it.address.equals(address, ignoreCase = true) &&
                    it.city.equals(city, ignoreCase = true)
            }) return
        try {
            supabase.from("venues").insert(buildJsonObject {
                put("name", name)
                put("address", address)
                put("city", city)
            })
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            val savedByAnotherUser = supabase.from("venues").select().decodeList<Venue>().any {
                it.name.equals(name, ignoreCase = true) &&
                    it.address.equals(address, ignoreCase = true) &&
                    it.city.equals(city, ignoreCase = true)
            }
            if (!savedByAnotherUser) throw exception
        }
    }

    private suspend fun isOwner(
        supabase: io.github.jan.supabase.SupabaseClient,
        userId: String
    ): Boolean = supabase.from("profiles")
        .select {
            filter {
                eq("id", userId)
            }
        }
        .decodeList<GameOwnerFlag>()
        .firstOrNull()
        ?.isOwner == true

    private suspend fun resolveDisplayName(
        supabase: io.github.jan.supabase.SupabaseClient,
        userId: String,
        metadataName: String?,
        email: String?
    ): String {
        val profileName = supabase.from("profiles")
            .select {
                filter {
                    eq("id", userId)
                }
            }
            .decodeList<GameCreatorProfile>()
            .firstOrNull()
            ?.name
            ?.trim()
            ?.takeIf(String::isNotEmpty)

        return profileName
            ?: metadataName?.trim()?.takeIf(String::isNotEmpty)
            ?: email?.substringBefore('@')?.trim()?.takeIf(String::isNotEmpty)
            ?: "Игрок"
    }
}

@Serializable
private data class GameOwnerFlag(
    @SerialName("is_owner") val isOwner: Boolean = false
)

@Serializable
private data class CreatedGameId(
    @SerialName("id") val id: String,
    @SerialName("admin_id") val adminId: String? = null
)

@Serializable
private data class GameCreatorProfile(
    val name: String? = null
)

@Serializable
private data class PublicGameParticipant(
    @SerialName("game_id") val gameId: String,
    @SerialName("participant_name") val participantName: String,
    @SerialName("nickname") val nickname: String? = null,
    @SerialName("status") val status: String
)
