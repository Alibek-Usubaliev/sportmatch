package com.sportmatch.domain.tournament

import com.sportmatch.domain.model.PlayoffRound
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentFormat
import com.sportmatch.domain.model.TournamentMatch
import com.sportmatch.domain.model.TournamentStatus
import kotlin.random.Random

class ScheduleException(message: String) : IllegalArgumentException(message)

object TournamentEngine {
    data class Standing(
        val team: String,
        val played: Int,
        val wins: Int,
        val draws: Int,
        val losses: Int,
        val goalsFor: Int,
        val goalsAgainst: Int
    ) {
        val points: Int get() = wins * 3 + draws
        val goalDifference: Int get() = goalsFor - goalsAgainst
    }

    data class Schedule(
        val matches: List<TournamentMatch>,
        val playoff: List<PlayoffRound>?,
        val status: String
    )

    fun standings(teams: List<String>, matches: List<TournamentMatch>): List<Standing> {
        val rows = teams.associateWith { MutableList(5) { 0 } }
        matches.forEach { match ->
            val a = match.scoreA
            val b = match.scoreB
            val rowA = rows[match.teamA]
            val rowB = rows[match.teamB]
            if (a == null || b == null || rowA == null || rowB == null) return@forEach
            rowA[0] += 1; rowB[0] += 1
            rowA[3] += a; rowA[4] += b
            rowB[3] += b; rowB[4] += a
            when {
                a > b -> rowA[1] += 1
                a < b -> rowB[1] += 1
                else -> { rowA[2] += 1; rowB[2] += 1 }
            }
        }
        return teams.map { team ->
            val row = rows.getValue(team)
            val played = row[0]
            val wins = row[1]
            val draws = row[2]
            Standing(team, played, wins, draws, played - wins - draws, row[3], row[4])
        }.sortedWith(
            compareByDescending<Standing> { it.points }
                .thenByDescending { it.goalDifference }
                .thenByDescending { it.goalsFor }
                .thenBy { it.team }
        )
    }

    fun roundRobin(teams: List<String>): List<TournamentMatch> {
        val slots: MutableList<String?> = teams.toMutableList()
        if (slots.size % 2 == 1) slots.add(null)
        val n = slots.size
        val matches = mutableListOf<TournamentMatch>()
        repeat(n - 1) { round ->
            for (i in 0 until n / 2) {
                val a = slots[i]
                val b = slots[n - 1 - i]
                if (a != null && b != null) {
                    matches += TournamentMatch(
                        id = "rr-$round-$i",
                        round = "Тур ${round + 1}",
                        teamA = a,
                        teamB = b
                    )
                }
            }
            slots.add(1, slots.removeAt(n - 1))
        }
        return matches
    }

    fun drawPlayoff(teams: List<String>, random: Random): List<PlayoffRound> {
        if (teams.size < 2) throw ScheduleException("Для запуска нужно минимум 2 команды.")
        val shuffled = teams.shuffled(random)
        val half = nextPowerOfTwo(shuffled.size) / 2
        return buildBracket((0 until half).map { shuffled[it] to shuffled.getOrNull(half + it) })
    }

    fun playoffFromStandings(standings: List<Standing>): List<PlayoffRound> {
        if (standings.size < 2) throw ScheduleException("Для плей-офф нужно минимум 2 команды.")
        val size = if (standings.size >= 4) 4 else 2
        val top = standings.take(size).map { it.team }
        return buildBracket((0 until size / 2).map { top[it] to top[size - 1 - it] })
    }

    fun startSchedule(tournament: Tournament, random: Random = Random.Default): Result<Schedule> = try {
        val teams = tournament.teamNames
        if (tournament.status != TournamentStatus.DRAFT) {
            throw ScheduleException("Турнир уже запущен.")
        }
        if (teams.size < 2) throw ScheduleException("Для запуска нужно минимум 2 команды.")
        Result.success(
            when (tournament.format) {
                TournamentFormat.KNOCKOUT -> Schedule(emptyList(), drawPlayoff(teams, random), TournamentStatus.ACTIVE)
                TournamentFormat.LEAGUE,
                TournamentFormat.GROUPS_KNOCKOUT -> Schedule(roundRobin(teams), null, TournamentStatus.ACTIVE)
            }
        )
    } catch (exception: ScheduleException) {
        Result.failure(exception)
    }

    fun isLeagueStageComplete(matches: List<TournamentMatch>): Boolean =
        matches.isNotEmpty() && matches.all { it.scoreA != null && it.scoreB != null }

    fun canStartPlayoffStage(tournament: Tournament): Boolean =
        tournament.format == TournamentFormat.GROUPS_KNOCKOUT &&
            tournament.status == TournamentStatus.ACTIVE &&
            tournament.playoffBracket == null &&
            isLeagueStageComplete(tournament.matches)

    fun startPlayoffStage(tournament: Tournament): Result<List<PlayoffRound>> = try {
        if (!canStartPlayoffStage(tournament)) {
            throw ScheduleException("Сначала нужно завершить все матчи группового этапа.")
        }
        Result.success(playoffFromStandings(standings(tournament.teamNames, tournament.matches)))
    } catch (exception: ScheduleException) {
        Result.failure(exception)
    }

    fun setLeagueScore(
        matches: List<TournamentMatch>,
        matchId: String,
        scoreA: Int,
        scoreB: Int
    ): Result<List<TournamentMatch>> {
        validateScore(scoreA, scoreB)?.let { return Result.failure(ScheduleException(it)) }
        if (matches.none { it.id == matchId }) return Result.failure(ScheduleException("Матч не найден."))
        return Result.success(matches.map { if (it.id == matchId) it.copy(scoreA = scoreA, scoreB = scoreB) else it })
    }

    fun setPlayoffScore(
        rounds: List<PlayoffRound>,
        matchId: String,
        scoreA: Int,
        scoreB: Int
    ): Result<List<PlayoffRound>> {
        validateScore(scoreA, scoreB)?.let { return Result.failure(ScheduleException(it)) }
        if (scoreA == scoreB) {
            return Result.failure(ScheduleException("В плей-офф ничья невозможна. Укажите победителя."))
        }
        val roundIndex = rounds.indexOfFirst { round -> round.matches.any { it.id == matchId } }
        if (roundIndex < 0) return Result.failure(ScheduleException("Матч не найден."))
        val matchIndex = rounds[roundIndex].matches.indexOfFirst { it.id == matchId }
        val match = rounds[roundIndex].matches[matchIndex]
        if (match.bye || match.teamA == null || match.teamB == null) {
            return Result.failure(ScheduleException("Соперники в этом матче ещё не определены."))
        }
        val next = rounds.getOrNull(roundIndex + 1)?.matches?.getOrNull(matchIndex / 2)
        if (next != null && (next.scoreA != null || next.scoreB != null)) {
            return Result.failure(ScheduleException("Результат нельзя изменить: следующий матч уже сыгран."))
        }
        val updated = rounds.toMutableList()
        updated[roundIndex] = rounds[roundIndex].copy(
            matches = rounds[roundIndex].matches.map {
                if (it.id == matchId) it.copy(scoreA = scoreA, scoreB = scoreB) else it
            }
        )
        return Result.success(advance(updated))
    }

    fun champion(rounds: List<PlayoffRound>?): String? =
        rounds?.lastOrNull()?.matches?.singleOrNull()?.let(::winner)

    fun completionStatus(
        format: TournamentFormat,
        matches: List<TournamentMatch>,
        playoff: List<PlayoffRound>?
    ): String {
        val finished = when (format) {
            TournamentFormat.KNOCKOUT -> champion(playoff) != null
            TournamentFormat.LEAGUE -> isLeagueStageComplete(matches)
            TournamentFormat.GROUPS_KNOCKOUT -> champion(playoff) != null
        }
        return if (finished) TournamentStatus.COMPLETED else TournamentStatus.ACTIVE
    }

    fun validateScore(scoreA: Int, scoreB: Int): String? =
        if (scoreA < 0 || scoreB < 0) "Счёт не может быть отрицательным." else null

    private fun buildBracket(pairs: List<Pair<String, String?>>): List<PlayoffRound> {
        val rounds = mutableListOf(
            PlayoffRound(
                name = roundName(pairs.size),
                matches = pairs.mapIndexed { index, (a, b) ->
                    TournamentMatch(
                        id = "po-0-$index",
                        round = roundName(pairs.size),
                        teamA = a,
                        teamB = b,
                        bye = b == null
                    )
                }
            )
        )
        var count = pairs.size / 2
        var roundIndex = 1
        while (count >= 1) {
            rounds += PlayoffRound(
                name = roundName(count),
                matches = (0 until count).map {
                    TournamentMatch(id = "po-$roundIndex-$it", round = roundName(count))
                }
            )
            count /= 2
            roundIndex += 1
        }
        return advance(rounds)
    }

    internal fun advance(rounds: List<PlayoffRound>): List<PlayoffRound> {
        val result = rounds.toMutableList()
        for (index in 1 until result.size) {
            val previous = result[index - 1].matches
            result[index] = result[index].copy(
                matches = result[index].matches.mapIndexed { matchIndex, match ->
                    val a = previous.getOrNull(matchIndex * 2)?.let(::winner)
                    val b = previous.getOrNull(matchIndex * 2 + 1)?.let(::winner)
                    val unchanged = a == match.teamA && b == match.teamB
                    match.copy(
                        teamA = a,
                        teamB = b,
                        scoreA = if (unchanged) match.scoreA else null,
                        scoreB = if (unchanged) match.scoreB else null
                    )
                }
            )
        }
        return result
    }

    private fun winner(match: TournamentMatch): String? {
        if (match.bye) return match.teamA
        val a = match.scoreA ?: return null
        val b = match.scoreB ?: return null
        return when {
            a > b -> match.teamA
            b > a -> match.teamB
            else -> null
        }
    }

    private fun nextPowerOfTwo(value: Int): Int {
        var size = 2
        while (size < value) size *= 2
        return size
    }

    private fun roundName(matchCount: Int): String = if (matchCount == 1) "Финал" else "1/$matchCount финала"
}
