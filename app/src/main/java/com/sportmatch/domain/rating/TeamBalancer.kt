package com.sportmatch.domain.rating

import com.sportmatch.domain.model.LeaderboardEntry

object TeamBalancer {
    data class Teams(
        val teamA: List<LeaderboardEntry>,
        val teamB: List<LeaderboardEntry>
    ) {
        val averageA: Double get() = teamA.map { it.rating }.average().takeIf { !it.isNaN() } ?: 0.0
        val averageB: Double get() = teamB.map { it.rating }.average().takeIf { !it.isNaN() } ?: 0.0
    }

    fun balance(players: List<LeaderboardEntry>, limit: Int = 10): Teams {
        val pool = players.sortedByDescending { it.rating }.take(limit)
        val capacity = (pool.size + 1) / 2
        val a = mutableListOf<LeaderboardEntry>()
        val b = mutableListOf<LeaderboardEntry>()
        pool.forEach { player ->
            val sumA = a.sumOf { it.rating }
            val sumB = b.sumOf { it.rating }
            val toA = when {
                a.size >= capacity -> false
                b.size >= capacity -> true
                sumA != sumB -> sumA < sumB
                else -> a.size <= b.size
            }
            if (toA) a += player else b += player
        }
        return Teams(a, b)
    }
}
