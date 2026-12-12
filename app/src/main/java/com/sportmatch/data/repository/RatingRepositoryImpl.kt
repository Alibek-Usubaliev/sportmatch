package com.sportmatch.data.repository

import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.LeaderboardEntry
import com.sportmatch.domain.model.Rating
import com.sportmatch.domain.repository.RatingRepository
import io.github.jan.supabase.gotrue.auth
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
        val userId = SupabaseClient.getInstance().auth.currentUserOrNull()?.id
            ?: error("User not authenticated")
        require(userId != ratedUserId) { "Нельзя оценивать самого себя." }

        SupabaseClient.getInstance().from("ratings").insert(buildJsonObject {
            put("game_id", gameId)
            put("rated_user_id", ratedUserId)
            put("rater_user_id", userId)
            put("score", score)
        })
        emit(Unit)
    }

    override fun getRatingsForGame(gameId: String): Flow<List<Rating>> = flow {
        val ratings = SupabaseClient.getInstance().from("ratings")
            .select {
                filter {
                    eq("game_id", gameId)
                }
            }
            .decodeList<Rating>()
        emit(ratings)
    }

    override fun getRatingsForPlayer(userId: String): Flow<List<Rating>> = flow {
        val ratings = SupabaseClient.getInstance().from("ratings")
            .select {
                filter {
                    eq("rated_user_id", userId)
                }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            }
            .decodeList<Rating>()
        emit(ratings)
    }

    override fun getGameWinners(gameId: String): Flow<Set<String>> = flow {
        val winners = SupabaseClient.getInstance().from("game_winners")
            .select(Columns.raw("user_id")) {
                filter {
                    eq("game_id", gameId)
                }
            }
            .decodeList<GameWinnerUser>()
            .map(GameWinnerUser::userId)
            .toSet()
        emit(winners)
    }

    override suspend fun setGameWinners(gameId: String, winnerUserIds: Set<String>): Result<Unit> =
        try {
            SupabaseClient.getInstance().postgrest.rpc(
                "set_game_winners",
                buildJsonObject {
                    put("p_game_id", gameId)
                    put(
                        "p_winner_user_ids",
                        JsonArray(winnerUserIds.map(::JsonPrimitive))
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
        val scores = SupabaseClient.getInstance().from("ratings")
            .select(Columns.raw("score")) {
                filter {
                    eq("rated_user_id", userId)
                }
            }
            .decodeList<RatingScore>()
            .map(RatingScore::score)
        emit(if (scores.isEmpty()) 5.0 else scores.average())
    }

    override suspend fun getLeaderboard(): List<LeaderboardEntry> =
        SupabaseClient.getInstance().from("player_leaderboard")
            .select(Columns.raw("id,name,rating,matches_played,wins,short_id"))
            .decodeList()
}

@Serializable
private data class RatingScore(
    @SerialName("score") val score: Int
)

@Serializable
private data class GameWinnerUser(
    @SerialName("user_id") val userId: String
)
