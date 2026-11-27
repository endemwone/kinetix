package com.kinetix.app.engine

import com.kinetix.app.data.db.ActionEntity
import com.kinetix.app.data.db.ConditionEntity
import com.kinetix.app.data.db.ConditionType
import com.kinetix.app.data.db.NodeKind
import com.kinetix.app.data.db.TriggerEntity
import com.kinetix.app.data.db.TriggerType
import com.kinetix.app.data.db.WorkflowEdgeEntity
import com.kinetix.app.data.db.WorkflowWithGraph

data class TriggerEvent(
    val type: TriggerType,
    val payload: Map<String, String> = emptyMap()
)

data class SystemSnapshot(
    val batteryPct: Int,
    val isWifiConnected: Boolean,
    val isScreenOn: Boolean,
    val hourOfDay: Int,
    val foregroundPackage: String? = null
)

/**
 * Pure-Kotlin DAG evaluator for Event-Condition-Action (ECA) workflows.
 * Traverses Trigger -> Condition* -> Action edges without blocking or Android framework coupling.
 */
object EcaGraphEvaluator {

    fun evaluate(
        graph: WorkflowWithGraph,
        event: TriggerEvent,
        snapshot: SystemSnapshot
    ): List<ActionEntity> {
        if (!graph.workflow.isEnabled) return emptyList()

        val matchingTriggers = graph.triggers.filter { triggerMatches(it, event) }
        if (matchingTriggers.isEmpty()) return emptyList()

        val outgoingEdges = graph.edges.groupBy { it.sourceNodeId }
        val incomingEdges = graph.edges.groupBy { it.targetNodeId }
        val conditionsById = graph.conditions.associateBy { it.id }
        val actionsById = graph.actions.associateBy { it.id }

        val triggeredActions = linkedMapOf<String, ActionEntity>()
        val conditionMemo = mutableMapOf<String, Boolean>()
        val activeSources = mutableSetOf<String>().apply {
            matchingTriggers.forEach { add(it.id) }
        }

        // BFS from matching triggers across the DAG
        val queue = ArrayDeque<String>(matchingTriggers.map { it.id })
        val visited = mutableSetOf<String>()

        while (queue.isNotEmpty()) {
            val currentId = queue.removeFirst()
            if (!visited.add(currentId)) continue

            val edges = outgoingEdges[currentId].orEmpty()
            for (edge in edges) {
                when (edge.targetKind) {
                    NodeKind.CONDITION -> {
                        val condition = conditionsById[edge.targetNodeId] ?: continue
                        val passed = evaluateCondition(
                            condition = condition,
                            incoming = incomingEdges[condition.id].orEmpty(),
                            activeSources = activeSources,
                            snapshot = snapshot,
                            memo = conditionMemo
                        )
                        if (passed) {
                            activeSources.add(condition.id)
                            queue.addLast(condition.id)
                        }
                    }
                    NodeKind.ACTION -> {
                        val action = actionsById[edge.targetNodeId] ?: continue
                        triggeredActions[action.id] = action
                    }
                    NodeKind.TRIGGER -> Unit
                }
            }
        }

        return triggeredActions.values.toList()
    }

    private fun triggerMatches(trigger: TriggerEntity, event: TriggerEvent): Boolean {
        if (trigger.type != event.type) return false
        val config = parseFlatJson(trigger.configJson)

        return when (trigger.type) {
            TriggerType.APP_LAUNCH -> {
                val targetPkg = config["packageName"].orEmpty()
                targetPkg.isEmpty() || targetPkg == event.payload["packageName"]
            }
            TriggerType.BATTERY_LEVEL -> {
                val threshold = config["threshold"]?.toIntOrNull() ?: 20
                val current = event.payload["batteryPct"]?.toIntOrNull() ?: return false
                current <= threshold
            }
            TriggerType.SMS_RECEIVED -> {
                val keyword = config["keyword"].orEmpty()
                val body = event.payload["body"].orEmpty()
                keyword.isEmpty() || body.contains(keyword, ignoreCase = true)
            }
            else -> true
        }
    }

    private fun evaluateCondition(
        condition: ConditionEntity,
        incoming: List<WorkflowEdgeEntity>,
        activeSources: Set<String>,
        snapshot: SystemSnapshot,
        memo: MutableMap<String, Boolean>
    ): Boolean {
        memo[condition.id]?.let { return it }
        val config = parseFlatJson(condition.configJson)

        val result = when (condition.type) {
            ConditionType.AND_GATE -> incoming.isNotEmpty() && incoming.all { it.sourceNodeId in activeSources }
            ConditionType.OR_GATE -> incoming.any { it.sourceNodeId in activeSources }
            ConditionType.NOT_GATE -> incoming.none { it.sourceNodeId in activeSources }
            ConditionType.BATTERY_BELOW -> snapshot.batteryPct < (config["threshold"]?.toIntOrNull() ?: 30)
            ConditionType.BATTERY_ABOVE -> snapshot.batteryPct > (config["threshold"]?.toIntOrNull() ?: 80)
            ConditionType.WIFI_CONNECTED -> snapshot.isWifiConnected
            ConditionType.SCREEN_ON -> snapshot.isScreenOn
            ConditionType.TIME_WINDOW -> {
                val start = config["startHour"]?.toIntOrNull() ?: 0
                val end = config["endHour"]?.toIntOrNull() ?: 23
                if (start <= end) {
                    snapshot.hourOfDay in start..end
                } else {
                    snapshot.hourOfDay >= start || snapshot.hourOfDay <= end
                }
            }
        }
        memo[condition.id] = result
        return result
    }

    private fun parseFlatJson(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        val regex = Regex(""""([^"]+)"\s*:\s*(?:"([^"]*)"|(-?\d+(?:\.\d+)?|true|false))""")
        for (match in regex.findAll(raw)) {
            val key = match.groupValues[1]
            val strVal = match.groupValues[2]
            val primVal = match.groupValues[3]
            result[key] = strVal.ifEmpty { primVal }
        }
        return result
    }
}
