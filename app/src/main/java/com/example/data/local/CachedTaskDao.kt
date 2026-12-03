package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedTaskDao {
    @Query("SELECT * FROM cached_tasks WHERE teamId = :teamId ORDER BY updatedAtSeconds DESC")
    fun observeTasksForTeam(teamId: String): Flow<List<CachedTaskEntity>>

    @Query("SELECT * FROM cached_tasks WHERE teamId = :teamId AND cachedForUid = :cachedForUid ORDER BY updatedAtSeconds DESC")
    fun observeTasksForTeamAndUser(teamId: String, cachedForUid: String): Flow<List<CachedTaskEntity>>

    @Query("SELECT * FROM cached_tasks WHERE teamId = :teamId ORDER BY updatedAtSeconds DESC")
    suspend fun getTasksForTeam(teamId: String): List<CachedTaskEntity>

    @Query("SELECT * FROM cached_tasks WHERE teamId = :teamId AND cachedForUid = :cachedForUid ORDER BY updatedAtSeconds DESC")
    suspend fun getTasksForTeamAndUser(teamId: String, cachedForUid: String): List<CachedTaskEntity>

    @Query("SELECT * FROM cached_tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: String): CachedTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<CachedTaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: CachedTaskEntity)

    @Query("DELETE FROM cached_tasks WHERE teamId = :teamId")
    suspend fun clearTasksForTeam(teamId: String)

    @Query("DELETE FROM cached_tasks WHERE teamId = :teamId AND cachedForUid = :cachedForUid")
    suspend fun clearTasksForTeamAndUser(teamId: String, cachedForUid: String)

    @Transaction
    suspend fun replaceTasksForTeamAndUser(
        teamId: String,
        cachedForUid: String,
        tasks: List<CachedTaskEntity>
    ) {
        clearTasksForTeamAndUser(teamId, cachedForUid)
        if (tasks.isNotEmpty()) {
            insertTasks(tasks)
        }
    }
}
