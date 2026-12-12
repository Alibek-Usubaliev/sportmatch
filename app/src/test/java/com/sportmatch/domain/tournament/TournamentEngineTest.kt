package com.sportmatch.domain.tournament

import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentFormat
import com.sportmatch.domain.model.TournamentMatch
import com.sportmatch.domain.model.TournamentSlot
import com.sportmatch.domain.model.TournamentSport
import com.sportmatch.domain.model.TournamentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TournamentEngineTest {
    private fun tournament(
        format: TournamentFormat,
        teams: List<String>,
        capacity: Int = 8,
        status: String = TournamentStatus.DRAFT
    ) = Tournament(
        id = "t1",
        title = "Cup",
        sportType = TournamentSport.FOOTBALL,
        format = format,
        status = status,
        courtsCount = 1,
        matchDurationMin = 20,
        breakDurationMin = 5,
        teamsCount = capacity,
        teamSlots = (1..capacity).map { TournamentSlot(it, teamName = teams.getOrNull(it - 1)) }
    )

    @Test
    fun roundRobinPlaysEveryPairOnce() {
        listOf(4, 5, 6).forEach { size ->
            val teams = (1..size).map { "T$it" }
            val matches = TournamentEngine.roundRobin(teams)
            assertEquals(size * (size - 1) / 2, matches.size)
            val pairs = matches.map { setOf(it.teamA, it.teamB) }.toSet()
            assertEquals(matches.size, pairs.size)
        }
    }

    @Test
    fun standingsUseThreePointsAndGoalDifference() {
        val matches = listOf(
            TournamentMatch("1", teamA = "A", teamB = "B", scoreA = 3, scoreB = 0),
            TournamentMatch("2", teamA = "A", teamB = "C", scoreA = 1, scoreB = 1),
            TournamentMatch("3", teamA = "B", teamB = "C", scoreA = 2, scoreB = 0),
            TournamentMatch("4", teamA = "C", teamB = "A", scoreA = null, scoreB = null)
        )
        val table = TournamentEngine.standings(listOf("A", "B", "C"), matches)
        assertEquals(listOf("A", "B", "C"), table.map { it.team })
        assertEquals(listOf(4, 3, 1), table.map { it.points })
        assertEquals(2, table[0].played)
        assertEquals(3, table[0].goalDifference)
    }

    @Test
    fun playoffWithFullBracketHasExpectedRounds() {
        val rounds = TournamentEngine.drawPlayoff((1..8).map { "T$it" }, Random(1))
        assertEquals(listOf("1/4 финала", "1/2 финала", "Финал"), rounds.map { it.name })
        assertEquals(listOf(4, 2, 1), rounds.map { it.matches.size })
        assertTrue(rounds[0].matches.none { it.bye })
        assertEquals(8, rounds[0].matches.flatMap { listOfNotNull(it.teamA, it.teamB) }.toSet().size)
    }

    @Test
    fun playoffWithMissingTeamsGivesByesAndAdvancesThem() {
        val teams = (1..5).map { "T$it" }
        val rounds = TournamentEngine.drawPlayoff(teams, Random(7))
        assertEquals(4, rounds[0].matches.size)
        assertEquals(3, rounds[0].matches.count { it.bye })
        assertTrue(rounds[0].matches.all { it.teamA != null })
        val advanced = rounds[1].matches.flatMap { listOfNotNull(it.teamA, it.teamB) }
        assertEquals(3, advanced.size)
        assertTrue(teams.containsAll(advanced))
    }

    @Test
    fun playoffRejectsTiesAndAdvancesWinnerUntilChampion() {
        var rounds = TournamentEngine.drawPlayoff(listOf("A", "B", "C", "D"), Random(3))
        val first = rounds[0].matches[0]
        assertTrue(TournamentEngine.setPlayoffScore(rounds, first.id, 1, 1).isFailure)
        assertTrue(TournamentEngine.setPlayoffScore(rounds, first.id, -1, 1).isFailure)

        rounds = TournamentEngine.setPlayoffScore(rounds, rounds[0].matches[0].id, 2, 0).getOrThrow()
        rounds = TournamentEngine.setPlayoffScore(rounds, rounds[0].matches[1].id, 0, 1).getOrThrow()
        val finalMatch = rounds[1].matches.single()
        assertEquals(rounds[0].matches[0].teamA, finalMatch.teamA)
        assertEquals(rounds[0].matches[1].teamB, finalMatch.teamB)
        assertNull(TournamentEngine.champion(rounds))

        rounds = TournamentEngine.setPlayoffScore(rounds, finalMatch.id, 3, 2).getOrThrow()
        assertEquals(finalMatch.teamA, TournamentEngine.champion(rounds))
        assertTrue(TournamentEngine.setPlayoffScore(rounds, rounds[0].matches[0].id, 0, 5).isFailure)
    }

    @Test
    fun startScheduleBuildsScheduleByFormat() {
        val teams = listOf("A", "B", "C", "D")
        val knockout = TournamentEngine.startSchedule(tournament(TournamentFormat.KNOCKOUT, teams), Random(1)).getOrThrow()
        assertTrue(knockout.matches.isEmpty())
        assertNotNull(knockout.playoff)
        assertEquals(TournamentStatus.ACTIVE, knockout.status)

        val league = TournamentEngine.startSchedule(tournament(TournamentFormat.LEAGUE, teams)).getOrThrow()
        assertEquals(6, league.matches.size)
        assertNull(league.playoff)

        assertTrue(TournamentEngine.startSchedule(tournament(TournamentFormat.LEAGUE, listOf("A"))).isFailure)
        assertTrue(
            TournamentEngine.startSchedule(
                tournament(TournamentFormat.LEAGUE, teams, status = TournamentStatus.ACTIVE)
            ).isFailure
        )
    }

    @Test
    fun groupsFormatBuildsPlayoffFromTopFourAfterAllMatches() {
        val teams = listOf("A", "B", "C", "D")
        val base = tournament(TournamentFormat.GROUPS_KNOCKOUT, teams, capacity = 4)
        val matches = TournamentEngine.roundRobin(teams).mapIndexed { index, match ->
            match.copy(scoreA = index + 1, scoreB = 0)
        }
        val unfinished = base.copy(
            status = TournamentStatus.ACTIVE,
            matches = matches.dropLast(1) + matches.last().copy(scoreA = null, scoreB = null)
        )
        assertFalse(TournamentEngine.canStartPlayoffStage(unfinished))

        val finished = base.copy(status = TournamentStatus.ACTIVE, matches = matches)
        assertTrue(TournamentEngine.canStartPlayoffStage(finished))
        val bracket = TournamentEngine.startPlayoffStage(finished).getOrThrow()
        val standings = TournamentEngine.standings(teams, matches)
        assertEquals(standings[0].team, bracket[0].matches[0].teamA)
        assertEquals(standings[3].team, bracket[0].matches[0].teamB)
        assertEquals(standings[1].team, bracket[0].matches[1].teamA)
        assertEquals(standings[2].team, bracket[0].matches[1].teamB)
    }

    @Test
    fun leagueCompletesWhenEveryMatchHasScore() {
        val matches = TournamentEngine.roundRobin(listOf("A", "B", "C"))
        assertEquals(
            TournamentStatus.ACTIVE,
            TournamentEngine.completionStatus(TournamentFormat.LEAGUE, matches, null)
        )
        val scored = matches.map { it.copy(scoreA = 1, scoreB = 0) }
        assertEquals(
            TournamentStatus.COMPLETED,
            TournamentEngine.completionStatus(TournamentFormat.LEAGUE, scored, null)
        )
    }
}
