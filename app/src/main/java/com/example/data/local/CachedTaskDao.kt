package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedTaskDao {
    @Query("SELECT * FROM cached_tasks WHERE teamId = :teamId ORDER BY updatedAtSeconds DESC")
    fun observeTasksForTeam(teamId: String): Flow<List<CachedTaskEntity>>

    @Query("SELECT * FROM cached_tasks WHERE teamId = :teamId ORDER BY updatedAtSeconds DESC")
    suspend fun getTasksForTeam(teamId: String): List<CachedTaskEntity>

    @Query("SELECT * FROM cached_tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: String): CachedTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<CachedTaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: CachedTaskEntity)

    @Query("DELETE FROM cached_tasks WHERE teamId = :teamId")
    suspend fun clearTasksForTeam(teamId: String)
}
