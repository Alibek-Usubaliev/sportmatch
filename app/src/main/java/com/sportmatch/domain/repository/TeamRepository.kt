package com.sportmatch.domain.repository

import com.sportmatch.domain.model.TeamAssignment
import kotlinx.coroutines.flow.Flow

interface TeamRepository {
    fun randomizeTeams(gameId: String, participants: List<TeamAssignment>): Flow<List<TeamAssignment>>
    fun getTeamAssignments(gameId: String): Flow<List<TeamAssignment>>
    fun saveTeamAssignments(gameId: String, assignments: List<TeamAssignment>): Flow<Unit>
}