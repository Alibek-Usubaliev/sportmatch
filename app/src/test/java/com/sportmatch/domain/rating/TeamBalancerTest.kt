package com.sportmatch.domain.rating

import com.sportmatch.domain.model.LeaderboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamBalancerTest {
    private fun players(vararg ratings: Double) =
        ratings.mapIndexed { index, rating -> LeaderboardEntry(id = "p$index", name = "P$index", rating = rating) }

    @Test
    fun splitsEvenPoolIntoEqualSizedBalancedTeams() {
        val teams = TeamBalancer.balance(players(9.0, 8.0, 7.0, 6.0, 5.0, 4.0))
        assertEquals(3, teams.teamA.size)
        assertEquals(3, teams.teamB.size)
        assertTrue(Math.abs(teams.averageA - teams.averageB) <= 1.0)
        assertEquals(6, (teams.teamA + teams.teamB).map { it.id }.toSet().size)
    }

    @Test
    fun oddPoolDiffersByAtMostOnePlayer() {
        val teams = TeamBalancer.balance(players(9.0, 8.0, 7.0, 6.0, 5.0))
        assertEquals(5, teams.teamA.size + teams.teamB.size)
        assertTrue(Math.abs(teams.teamA.size - teams.teamB.size) <= 1)
    }

    @Test
    fun usesOnlyTopPlayersWithinLimit() {
        val teams = TeamBalancer.balance(players(1.0, 2.0, 3.0, 4.0, 5.0, 6.0), limit = 4)
        val ids = (teams.teamA + teams.teamB).map { it.rating }.toSet()
        assertEquals(setOf(6.0, 5.0, 4.0, 3.0), ids)
    }

    @Test
    fun emptyPoolGivesEmptyTeams() {
        val teams = TeamBalancer.balance(emptyList())
        assertTrue(teams.teamA.isEmpty() && teams.teamB.isEmpty())
        assertEquals(0.0, teams.averageA, 0.0)
    }
}
