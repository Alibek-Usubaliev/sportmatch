package com.sportmatch.data.repository

import com.sportmatch.domain.model.TeamAssignment
import com.sportmatch.domain.repository.TeamRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.random.Random

class TeamRepositoryImpl : TeamRepository {

    override fun randomizeTeams(gameId: String, participants: List<TeamAssignment>): Flow<List<TeamAssignment>> = flow {
        // Сортируем по рейтингу для сбалансированного распределения ( snake draft )
        val sorted = participants.sortedByDescending { it.rating }
        val teamCount = 2 // мини-футбол: 2 команды, можно параметризировать
        val result = mutableListOf<TeamAssignment>()

        var teamIndex = 0
        var direction = 1 // 1 = вперёд, -1 = назад (змея)

        sorted.forEachIndexed { index, participant ->
            val assignment = participant.copy(teamNumber = teamIndex + 1)
            result.add(assignment)

            // Змеиная рандомизация: 0,1,2,...,n-1,n-1,...,0,0,1,...
            if (direction == 1) {
                teamIndex++
                if (teamIndex >= teamCount) {
                    teamIndex = teamCount - 1
                    direction = -1
                }
            } else {
                teamIndex--
                if (teamIndex < 0) {
                    teamIndex = 0
                    direction = 1
                }
            }
        }

        emit(result)
    }

    override fun getTeamAssignments(gameId: String): Flow<List<TeamAssignment>> = flow {
        emit(emptyList())
    }

    override fun saveTeamAssignments(gameId: String, assignments: List<TeamAssignment>): Flow<Unit> = flow {
        emit(Unit)
    }
}