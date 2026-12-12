package com.sportmatch.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

@Serializable
data class Tournament(
    @SerialName("id") val id: String? = null,
    @SerialName("title") val title: String,
    @SerialName("sport_type") val sportType: TournamentSport,
    @SerialName("format") val format: TournamentFormat,
    @SerialName("status") val status: String = "draft",
    @SerialName("courts_count") val courtsCount: Int,
    @SerialName("match_duration_min") val matchDurationMin: Int,
    @SerialName("break_duration_min") val breakDurationMin: Int,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("registration_deadline") val registrationDeadline: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("teams_count") val teamsCount: Int? = null,
    @SerialName("venue") val venue: String = "",
    @SerialName("team_slots") val teamSlots: List<TournamentSlot>? = null,
    @SerialName("currency") val currency: String = "сом",
    @SerialName("entry_fee") val entryFee: Double = 0.0,
    @SerialName("prize_mode") val prizeMode: PrizeMode = PrizeMode.TOP3,
    @SerialName("prize_1st") val prize1st: String? = null,
    @SerialName("prize_2nd") val prize2nd: String? = null,
    @SerialName("prize_3rd") val prize3rd: String? = null,
    @SerialName("prize_total") val prizeTotal: String? = null,
    @SerialName("matches") val matches: List<TournamentMatch> = emptyList(),
    @SerialName("playoff_bracket") val playoffBracket: List<PlayoffRound>? = null
) {
    val teamNames: List<String>
        get() = teamSlots.orEmpty().mapNotNull { it.teamName?.trim()?.takeIf(String::isNotEmpty) }

    val hasSchedule: Boolean get() = matches.isNotEmpty() || playoffBracket != null

    val hasResults: Boolean
        get() = matches.any { it.scoreA != null || it.scoreB != null } ||
            playoffBracket.orEmpty().any { round -> round.matches.any { it.scoreA != null || it.scoreB != null } } ||
            teamSlots.orEmpty().any { it.result != null && it.result !is kotlinx.serialization.json.JsonNull }

    val isRegistrationOpen: Boolean
        get() = status == TournamentStatus.DRAFT &&
            (teamsCount == null || teamNames.size < teamsCount) &&
            !isRegistrationDeadlinePassed

    val isRegistrationDeadlinePassed: Boolean
        get() {
            val deadline = registrationDeadline ?: return false
            val instant = try {
                OffsetDateTime.parse(deadline).toInstant()
            } catch (_: DateTimeParseException) {
                return true
            }
            return !Instant.now().isBefore(instant)
        }

    val isLocked: Boolean get() = hasResults || hasSchedule || teamNames.isNotEmpty()
}

object TournamentStatus {
    const val DRAFT = "draft"
    const val ACTIVE = "active"
    const val COMPLETED = "completed"
}

@Serializable
enum class PrizeMode {
    @SerialName("top3")
    TOP3,
    @SerialName("single")
    SINGLE
}

@Serializable
data class TournamentMatch(
    val id: String,
    val round: String = "",
    @SerialName("team_a") val teamA: String? = null,
    @SerialName("team_b") val teamB: String? = null,
    @SerialName("score_a") val scoreA: Int? = null,
    @SerialName("score_b") val scoreB: Int? = null,
    val bye: Boolean = false
)

@Serializable
data class PlayoffRound(
    val name: String,
    val matches: List<TournamentMatch>
)

@Serializable
data class TournamentSlot(
    val number: Int,
    val result: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("team_name") val teamName: String? = null,
    @SerialName("registration_id") val registrationId: String? = null,
    val reserved: Boolean = false,
    @SerialName("pending_team") val pendingTeam: String? = null
) {
    val isFree: Boolean get() = teamName.isNullOrBlank() && !reserved
}

@Serializable
enum class TournamentSport {
    @SerialName("football")
    FOOTBALL,
    @SerialName("basketball")
    BASKETBALL,
    @SerialName("volleyball")
    VOLLEYBALL
}

@Serializable
enum class TournamentFormat {
    @SerialName("league")
    LEAGUE,
    @SerialName("knockout")
    KNOCKOUT,
    @SerialName("groups_knockout")
    GROUPS_KNOCKOUT
}
