package com.kinetix.app.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class TriggerType {
    TIME_INTERVAL,
    BATTERY_LEVEL,
    BOOT_COMPLETED,
    NETWORK_CHANGE,
    APP_LAUNCH,
    SMS_RECEIVED,
    MANUAL_BUBBLE
}

enum class ConditionType {
    AND_GATE,
    OR_GATE,
    NOT_GATE,
    BATTERY_BELOW,
    BATTERY_ABOVE,
    WIFI_CONNECTED,
    SCREEN_ON,
    TIME_WINDOW
}

enum class ActionType {
    TOGGLE_WIFI,
    SHIZUKU_SHELL,
    TERMUX_SCRIPT,
    SHOW_BUBBLE,
    POST_NOTIFICATION,
    DEFERRED_HTTP
}

enum class NodeKind {
    TRIGGER,
    CONDITION,
    ACTION
}

/**
 * Top-level automation workflow container. Acts as the root of a DAG
 * linking Triggers -> Conditions -> Actions via [WorkflowEdgeEntity].
 */
@Entity(tableName = "workflows")
data class WorkflowEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val isEnabled: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "triggers",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowEntity::class,
            parentColumns = ["id"],
            childColumns = ["workflowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workflowId"), Index("type")]
)
data class TriggerEntity(
    @PrimaryKey val id: String,
    val workflowId: String,
    val type: TriggerType,
    val label: String,
    /** JSON-encoded configuration, e.g. {"packageName":"com.nytimes.games.wordle"} or {"minBattery":20} */
    val configJson: String,
    val posX: Float,
    val posY: Float
)

@Entity(
    tableName = "conditions",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowEntity::class,
            parentColumns = ["id"],
            childColumns = ["workflowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workflowId")]
)
data class ConditionEntity(
    @PrimaryKey val id: String,
    val workflowId: String,
    val type: ConditionType,
    val label: String,
    /** JSON-encoded parameters, e.g. {"threshold":30} or {"startHour":22,"endHour":7} */
    val configJson: String,
    val posX: Float,
    val posY: Float
)

@Entity(
    tableName = "actions",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowEntity::class,
            parentColumns = ["id"],
            childColumns = ["workflowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workflowId")]
)
data class ActionEntity(
    @PrimaryKey val id: String,
    val workflowId: String,
    val type: ActionType,
    val label: String,
    /** JSON-encoded payload, e.g. {"command":"settings put global airplane_mode_on 0"} */
    val configJson: String,
    val isDeferred: Boolean,
    val posX: Float,
    val posY: Float
)

/**
 * Directed edge in a workflow's DAG: sourceNode -> targetNode.
 */
@Entity(
    tableName = "workflow_edges",
    foreignKeys = [
        ForeignKey(
            entity = WorkflowEntity::class,
            parentColumns = ["id"],
            childColumns = ["workflowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workflowId"), Index("sourceNodeId"), Index("targetNodeId")]
)
data class WorkflowEdgeEntity(
    @PrimaryKey val id: String,
    val workflowId: String,
    val sourceNodeId: String,
    val sourceKind: NodeKind,
    val targetNodeId: String,
    val targetKind: NodeKind
)

@Entity(
    tableName = "execution_logs",
    indices = [Index("workflowId"), Index("timestampEpochMs")]
)
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workflowId: String,
    val status: String,
    val message: String,
    val timestampEpochMs: Long
)

data class WorkflowWithGraph(
    @Embedded val workflow: WorkflowEntity,
    @Relation(parentColumn = "id", entityColumn = "workflowId")
    val triggers: List<TriggerEntity>,
    @Relation(parentColumn = "id", entityColumn = "workflowId")
    val conditions: List<ConditionEntity>,
    @Relation(parentColumn = "id", entityColumn = "workflowId")
    val actions: List<ActionEntity>,
    @Relation(parentColumn = "id", entityColumn = "workflowId")
    val edges: List<WorkflowEdgeEntity>
)
