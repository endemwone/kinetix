package com.kinetix.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkflowDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflow(workflow: WorkflowEntity)

    @Query("SELECT * FROM workflows ORDER BY updatedAtEpochMs DESC")
    fun observeAllWorkflows(): Flow<List<WorkflowEntity>>

    @Transaction
    @Query("SELECT * FROM workflows ORDER BY updatedAtEpochMs DESC")
    fun observeAllWorkflowGraphs(): Flow<List<WorkflowWithGraph>>

    @Transaction
    @Query("SELECT * FROM workflows WHERE isEnabled = 1")
    suspend fun getEnabledWorkflowGraphs(): List<WorkflowWithGraph>

    @Transaction
    @Query("SELECT * FROM workflows ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllWorkflowGraphs(): List<WorkflowWithGraph>

    @Transaction
    @Query("SELECT * FROM workflows WHERE id = :workflowId")
    suspend fun getWorkflowGraph(workflowId: String): WorkflowWithGraph?

    @Query("UPDATE workflows SET isEnabled = :enabled, updatedAtEpochMs = :updatedAt WHERE id = :workflowId")
    suspend fun setWorkflowEnabled(workflowId: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM workflows WHERE id = :workflowId")
    suspend fun deleteWorkflow(workflowId: String)
}

@Dao
interface TriggerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTriggers(triggers: List<TriggerEntity>)

    @Query("SELECT * FROM triggers WHERE type = :type")
    suspend fun getTriggersByType(type: TriggerType): List<TriggerEntity>

    @Query("SELECT DISTINCT type FROM triggers INNER JOIN workflows ON triggers.workflowId = workflows.id WHERE workflows.isEnabled = 1")
    suspend fun getActiveTriggerTypes(): List<TriggerType>

    @Query("DELETE FROM triggers WHERE workflowId = :workflowId")
    suspend fun deleteForWorkflow(workflowId: String)
}

@Dao
interface ConditionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConditions(conditions: List<ConditionEntity>)

    @Query("SELECT * FROM conditions WHERE workflowId = :workflowId")
    suspend fun getConditionsForWorkflow(workflowId: String): List<ConditionEntity>

    @Query("DELETE FROM conditions WHERE workflowId = :workflowId")
    suspend fun deleteForWorkflow(workflowId: String)
}

@Dao
interface ActionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActions(actions: List<ActionEntity>)

    @Query("SELECT * FROM actions WHERE workflowId = :workflowId")
    suspend fun getActionsForWorkflow(workflowId: String): List<ActionEntity>

    @Query("DELETE FROM actions WHERE workflowId = :workflowId")
    suspend fun deleteForWorkflow(workflowId: String)
}

@Dao
interface WorkflowEdgeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEdges(edges: List<WorkflowEdgeEntity>)

    @Query("SELECT * FROM workflow_edges WHERE workflowId = :workflowId")
    suspend fun getEdgesForWorkflow(workflowId: String): List<WorkflowEdgeEntity>

    @Query("DELETE FROM workflow_edges WHERE workflowId = :workflowId")
    suspend fun deleteForWorkflow(workflowId: String)
}

@Dao
interface ExecutionLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ExecutionLogEntity)

    @Query("SELECT * FROM execution_logs ORDER BY timestampEpochMs DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int): Flow<List<ExecutionLogEntity>>

    @Query("SELECT * FROM execution_logs ORDER BY timestampEpochMs DESC LIMIT :limit")
    suspend fun getRecentLogs(limit: Int): List<ExecutionLogEntity>

    @Query("DELETE FROM execution_logs WHERE id NOT IN (SELECT id FROM execution_logs ORDER BY timestampEpochMs DESC LIMIT 200)")
    suspend fun pruneOldLogs()

    @Query("DELETE FROM execution_logs")
    suspend fun clearAllLogs()
}
