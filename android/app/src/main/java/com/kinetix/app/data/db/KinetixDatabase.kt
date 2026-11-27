package com.kinetix.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.withTransaction

/**
 * Standard SQLite Room database for Kinetix.
 * Configured with WAL journal mode and multi-instance invalidation so both
 * the `:ui` process and `:engine` process can safely read/write and observe Flows.
 */
@Database(
    entities = [
        WorkflowEntity::class,
        TriggerEntity::class,
        ConditionEntity::class,
        ActionEntity::class,
        WorkflowEdgeEntity::class,
        ExecutionLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(KinetixTypeConverters::class)
abstract class KinetixDatabase : RoomDatabase() {
    abstract fun workflowDao(): WorkflowDao
    abstract fun triggerDao(): TriggerDao
    abstract fun conditionDao(): ConditionDao
    abstract fun actionDao(): ActionDao
    abstract fun workflowEdgeDao(): WorkflowEdgeDao
    abstract fun executionLogDao(): ExecutionLogDao

    suspend fun saveFullWorkflow(
        workflow: WorkflowEntity,
        triggers: List<TriggerEntity>,
        conditions: List<ConditionEntity>,
        actions: List<ActionEntity>,
        edges: List<WorkflowEdgeEntity>
    ) {
        withTransaction {
            workflowDao().upsertWorkflow(workflow)
            triggerDao().deleteForWorkflow(workflow.id)
            conditionDao().deleteForWorkflow(workflow.id)
            actionDao().deleteForWorkflow(workflow.id)
            workflowEdgeDao().deleteForWorkflow(workflow.id)

            if (triggers.isNotEmpty()) triggerDao().upsertTriggers(triggers)
            if (conditions.isNotEmpty()) conditionDao().upsertConditions(conditions)
            if (actions.isNotEmpty()) actionDao().upsertActions(actions)
            if (edges.isNotEmpty()) workflowEdgeDao().upsertEdges(edges)
        }
    }

    companion object {
        private const val DB_NAME = "kinetix_eca.db"

        @Volatile
        private var INSTANCE: KinetixDatabase? = null

        fun getInstance(context: Context): KinetixDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): KinetixDatabase {
            return Room.databaseBuilder(
                appContext,
                KinetixDatabase::class.java,
                DB_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .enableMultiInstanceInvalidation()
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
