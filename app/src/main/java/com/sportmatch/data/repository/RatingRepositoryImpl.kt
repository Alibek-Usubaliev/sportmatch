package com.sportmatch.data.repository

import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.LeaderboardEntry
import com.sportmatch.domain.model.Rating
import com.sportmatch.domain.repository.RatingRepository
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put

class RatingRepositoryImpl : RatingRepository {

    override fun ratePlayer(gameId: String, ratedUserId: String, score: Int): Flow<Unit> = flow {
        SupabaseClient.getInstance().postgrest.rpc(
            "rate_match_participant",
            buildJsonObject {
                put("p_game_id", gameId)
                put("p_rated_nickname", ratedUserId)
                put("p_score", score)
            }
        )
        emit(Unit)
    }

    override fun getRatingsForGame(gameId: String): Flow<List<Rating>> = flow {
        val ratings = SupabaseClient.getInstance().postgrest.rpc(
            "get_game_ratings",
            buildJsonObject { put("p_game_id", gameId) }
        ).decodeList<PublicGameRating>().map { rating ->
            Rating(
                id = rating.id,
                gameId = rating.gameId,
                ratedByUserId = rating.raterNickname,
                ratedUserId = rating.ratedNickname,
                score = rating.score,
                createdAt = rating.createdAt
            )
        }
        emit(ratings)
    }

    override fun getRatingsForPlayer(userId: String): Flow<List<Rating>> = flow {
        val ratings = SupabaseClient.getInstance().postgrest.rpc(
            "get_player_ratings",
            buildJsonObject { put("p_player_id", userId) }
        ).decodeList<PublicPlayerRating>().map { rating ->
            Rating(
                id = rating.id,
                gameId = rating.gameId,
                ratedByUserId = "",
                ratedUserId = "",
                score = rating.score,
                createdAt = rating.createdAt
            )
        }
        emit(ratings)
    }

    override fun getGameWinners(gameId: String): Flow<Set<String>> = flow {
        val winners = SupabaseClient.getInstance().postgrest.rpc(
            "get_game_winners",
            buildJsonObject { put("p_game_id", gameId) }
        ).decodeList<GameWinnerNickname>()
            .map(GameWinnerNickname::nickname)
            .toSet()
        emit(winners)
    }

    override suspend fun setGameWinners(gameId: String, winnerNicknames: Set<String>): Result<Unit> =
        try {
            SupabaseClient.getInstance().postgrest.rpc(
                "set_game_winners_by_nickname",
                buildJsonObject {
                    put("p_game_id", gameId)
                    put(
                        "p_winner_nicknames",
                        JsonArray(winnerNicknames.map(::JsonPrimitive))
                    )
                }
            )
            Result.success(Unit)
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }

    override fun getUserRating(userId: String): Flow<Double> = flow {
        val rating = SupabaseClient.getInstance().postgrest.rpc(
            "get_player_rating",
            buildJsonObject { put("p_player_id", userId) }
        ).decodeSingle<PlayerRatingValue>()
        emit(rating.rating)
    }

    override suspend fun getLeaderboard(): List<LeaderboardEntry> =
        SupabaseClient.getInstance().from("player_leaderboard")
            .select(Columns.raw("id,name,rating,matches_played,wins,short_id"))
            .decodeList()
}

@Serializable
private data class PublicGameRating(
    @SerialName("id") val id: String,
    @SerialName("game_id") val gameId: String,
    @SerialName("rater_nickname") val raterNickname: String,
    @SerialName("rated_nickname") val ratedNickname: String,
    @SerialName("score") val score: Int,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
private data class PublicPlayerRating(
    @SerialName("id") val id: String,
    @SerialName("game_id") val gameId: String,
    @SerialName("score") val score: Int,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
private data class GameWinnerNickname(
    @SerialName("nickname") val nickname: String
)

@Serializable
private data class PlayerRatingValue(
    @SerialName("rating") val rating: Double
)
