package com.kinetix.app

import com.kinetix.app.data.db.ActionEntity
import com.kinetix.app.data.db.ActionType
import com.kinetix.app.data.db.ConditionEntity
import com.kinetix.app.data.db.ConditionType
import com.kinetix.app.data.db.NodeKind
import com.kinetix.app.data.db.TriggerEntity
import com.kinetix.app.data.db.TriggerType
import com.kinetix.app.data.db.WorkflowEdgeEntity
import com.kinetix.app.data.db.WorkflowEntity
import com.kinetix.app.data.db.WorkflowWithGraph
import com.kinetix.app.engine.EcaGraphEvaluator
import com.kinetix.app.engine.SystemSnapshot
import com.kinetix.app.engine.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EcaGraphEvaluatorTest {

    private fun baseWorkflow(id: String = "wf_1", enabled: Boolean = true) = WorkflowEntity(
        id = id,
        name = "Test Workflow",
        description = "Test",
        isEnabled = enabled,
        createdAtEpochMs = 1000L,
        updatedAtEpochMs = 1000L
    )

    @Test
    fun `evaluates matching trigger and passing condition to fire action`() {
        val trigger = TriggerEntity(
            "t_1", "wf_1", TriggerType.APP_LAUNCH, "Launch Wordle",
            """{"packageName":"com.nytimes.games.wordle"}""", 0f, 0f
        )
        val cond = ConditionEntity(
            "c_1", "wf_1", ConditionType.BATTERY_BELOW, "Battery < 30%",
            """{"threshold":30}""", 0f, 0f
        )
        val action = ActionEntity(
            "a_1", "wf_1", ActionType.SHIZUKU_SHELL, "Force Stop",
            """{"command":"am force-stop com.nytimes.games.wordle"}""", false, 0f, 0f
        )
        val edges = listOf(
            WorkflowEdgeEntity("e_1", "wf_1", "t_1", NodeKind.TRIGGER, "c_1", NodeKind.CONDITION),
            WorkflowEdgeEntity("e_2", "wf_1", "c_1", NodeKind.CONDITION, "a_1", NodeKind.ACTION)
        )
        val graph = WorkflowWithGraph(baseWorkflow(), listOf(trigger), listOf(cond), listOf(action), edges)

        val actions = EcaGraphEvaluator.evaluate(
            graph,
            TriggerEvent(TriggerType.APP_LAUNCH, mapOf("packageName" to "com.nytimes.games.wordle")),
            SystemSnapshot(batteryPct = 20, isWifiConnected = true, isScreenOn = true, hourOfDay = 14)
        )
        assertEquals(listOf("a_1"), actions.map { it.id })
    }

    @Test
    fun `AND_GATE requires all incoming branches to be active`() {
        val t1 = TriggerEntity("t_1", "wf_1", TriggerType.APP_LAUNCH, "App", """{"packageName":"pkg.a"}""", 0f, 0f)
        val cBat = ConditionEntity("c_bat", "wf_1", ConditionType.BATTERY_BELOW, "Bat<30", """{"threshold":30}""", 0f, 0f)
        val cWifi = ConditionEntity("c_wifi", "wf_1", ConditionType.WIFI_CONNECTED, "WiFi", "{}", 0f, 0f)
        val cAnd = ConditionEntity("c_and", "wf_1", ConditionType.AND_GATE, "AND", "{}", 0f, 0f)
        val a1 = ActionEntity("a_1", "wf_1", ActionType.POST_NOTIFICATION, "Notify", "{}", false, 0f, 0f)

        val edges = listOf(
            WorkflowEdgeEntity("e1", "wf_1", "t_1", NodeKind.TRIGGER, "c_bat", NodeKind.CONDITION),
            WorkflowEdgeEntity("e2", "wf_1", "t_1", NodeKind.TRIGGER, "c_wifi", NodeKind.CONDITION),
            WorkflowEdgeEntity("e3", "wf_1", "c_bat", NodeKind.CONDITION, "c_and", NodeKind.CONDITION),
            WorkflowEdgeEntity("e4", "wf_1", "c_wifi", NodeKind.CONDITION, "c_and", NodeKind.CONDITION),
            WorkflowEdgeEntity("e5", "wf_1", "c_and", NodeKind.CONDITION, "a_1", NodeKind.ACTION)
        )
        val graph = WorkflowWithGraph(baseWorkflow(), listOf(t1), listOf(cBat, cWifi, cAnd), listOf(a1), edges)
        val event = TriggerEvent(TriggerType.APP_LAUNCH, mapOf("packageName" to "pkg.a"))

        // Only battery passes, WiFi is off -> AND_GATE blocks
        val blocked = EcaGraphEvaluator.evaluate(
            graph, event,
            SystemSnapshot(batteryPct = 15, isWifiConnected = false, isScreenOn = true, hourOfDay = 12)
        )
        assertTrue(blocked.isEmpty())

        // Both pass -> AND_GATE fires
        val fired = EcaGraphEvaluator.evaluate(
            graph, event,
            SystemSnapshot(batteryPct = 15, isWifiConnected = true, isScreenOn = true, hourOfDay = 12)
        )
        assertEquals(1, fired.size)
    }

    @Test
    fun `OR_GATE fires when at least one incoming branch passes`() {
        val t1 = TriggerEntity("t_1", "wf_1", TriggerType.MANUAL_BUBBLE, "Bubble", "{}", 0f, 0f)
        val cBat = ConditionEntity("c_bat", "wf_1", ConditionType.BATTERY_BELOW, "Bat<30", """{"threshold":30}""", 0f, 0f)
        val cWifi = ConditionEntity("c_wifi", "wf_1", ConditionType.WIFI_CONNECTED, "WiFi", "{}", 0f, 0f)
        val cOr = ConditionEntity("c_or", "wf_1", ConditionType.OR_GATE, "OR", "{}", 0f, 0f)
        val a1 = ActionEntity("a_1", "wf_1", ActionType.POST_NOTIFICATION, "Notify", "{}", false, 0f, 0f)

        val edges = listOf(
            WorkflowEdgeEntity("e1", "wf_1", "t_1", NodeKind.TRIGGER, "c_bat", NodeKind.CONDITION),
            WorkflowEdgeEntity("e2", "wf_1", "t_1", NodeKind.TRIGGER, "c_wifi", NodeKind.CONDITION),
            WorkflowEdgeEntity("e3", "wf_1", "c_bat", NodeKind.CONDITION, "c_or", NodeKind.CONDITION),
            WorkflowEdgeEntity("e4", "wf_1", "c_wifi", NodeKind.CONDITION, "c_or", NodeKind.CONDITION),
            WorkflowEdgeEntity("e5", "wf_1", "c_or", NodeKind.CONDITION, "a_1", NodeKind.ACTION)
        )
        val graph = WorkflowWithGraph(baseWorkflow(), listOf(t1), listOf(cBat, cWifi, cOr), listOf(a1), edges)

        val fired = EcaGraphEvaluator.evaluate(
            graph,
            TriggerEvent(TriggerType.MANUAL_BUBBLE),
            SystemSnapshot(batteryPct = 90, isWifiConnected = true, isScreenOn = true, hourOfDay = 12)
        )
        assertEquals(1, fired.size)
    }

    @Test
    fun `NOT_GATE blocks when incoming branch is active`() {
        val t1 = TriggerEntity("t_1", "wf_1", TriggerType.MANUAL_BUBBLE, "Bubble", "{}", 0f, 0f)
        val cNot = ConditionEntity("c_not", "wf_1", ConditionType.NOT_GATE, "NOT", "{}", 0f, 0f)
        val a1 = ActionEntity("a_1", "wf_1", ActionType.POST_NOTIFICATION, "Notify", "{}", false, 0f, 0f)

        val edges = listOf(
            WorkflowEdgeEntity("e1", "wf_1", "t_1", NodeKind.TRIGGER, "c_not", NodeKind.CONDITION),
            WorkflowEdgeEntity("e2", "wf_1", "c_not", NodeKind.CONDITION, "a_1", NodeKind.ACTION)
        )
        val graph = WorkflowWithGraph(baseWorkflow(), listOf(t1), listOf(cNot), listOf(a1), edges)

        val blocked = EcaGraphEvaluator.evaluate(
            graph,
            TriggerEvent(TriggerType.MANUAL_BUBBLE),
            SystemSnapshot(batteryPct = 50, isWifiConnected = false, isScreenOn = true, hourOfDay = 12)
        )
        assertTrue(blocked.isEmpty())
    }

    @Test
    fun `cycle and disconnected nodes are handled safely without infinite loops`() {
        val t1 = TriggerEntity("t_1", "wf_1", TriggerType.MANUAL_BUBBLE, "Bubble", "{}", 0f, 0f)
        val c1 = ConditionEntity("c_1", "wf_1", ConditionType.SCREEN_ON, "Screen On", "{}", 0f, 0f)
        val c2 = ConditionEntity("c_2", "wf_1", ConditionType.WIFI_CONNECTED, "WiFi", "{}", 0f, 0f)
        val a1 = ActionEntity("a_1", "wf_1", ActionType.POST_NOTIFICATION, "Connected", "{}", false, 0f, 0f)
        val aDisconnected = ActionEntity("a_disc", "wf_1", ActionType.POST_NOTIFICATION, "Orphan", "{}", false, 0f, 0f)

        val edges = listOf(
            WorkflowEdgeEntity("e1", "wf_1", "t_1", NodeKind.TRIGGER, "c_1", NodeKind.CONDITION),
            WorkflowEdgeEntity("e2", "wf_1", "c_1", NodeKind.CONDITION, "c_2", NodeKind.CONDITION),
            WorkflowEdgeEntity("e3", "wf_1", "c_2", NodeKind.CONDITION, "c_1", NodeKind.CONDITION), // cycle!
            WorkflowEdgeEntity("e4", "wf_1", "c_2", NodeKind.CONDITION, "a_1", NodeKind.ACTION)
        )
        val graph = WorkflowWithGraph(
            baseWorkflow(),
            listOf(t1),
            listOf(c1, c2),
            listOf(a1, aDisconnected),
            edges
        )

        val fired = EcaGraphEvaluator.evaluate(
            graph,
            TriggerEvent(TriggerType.MANUAL_BUBBLE),
            SystemSnapshot(batteryPct = 50, isWifiConnected = true, isScreenOn = true, hourOfDay = 12)
        )
        assertEquals(listOf("a_1"), fired.map { it.id })
    }
}
