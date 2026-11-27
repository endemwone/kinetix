package com.kinetix.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.app.data.db.ActionType
import com.kinetix.app.data.db.ConditionType
import com.kinetix.app.data.db.TriggerType
import com.kinetix.app.data.db.WorkflowWithGraph
import com.kinetix.app.ui.ActionDraft
import com.kinetix.app.ui.theme.AmberAccent
import com.kinetix.app.ui.theme.LavenderAccent
import com.kinetix.app.ui.theme.MintAccent
import com.kinetix.app.ui.theme.Obsidian
import com.kinetix.app.ui.theme.PureBlack
import com.kinetix.app.ui.theme.SurfaceBorder
import com.kinetix.app.ui.theme.SurfaceDark
import com.kinetix.app.ui.theme.TextPrimary
import com.kinetix.app.ui.theme.TextSecondary
import kotlin.math.roundToInt

private enum class PickerKind { NONE, TRIGGER, CONDITION, ACTION }

private fun jsonStr(raw: String, key: String, fallback: String = ""): String =
    Regex(""""$key"\s*:\s*"([^"]*)"""").find(raw)?.groupValues?.getOrNull(1) ?: fallback

private fun jsonInt(raw: String, key: String, fallback: Int): Int =
    Regex(""""$key"\s*:\s*(\d+)""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallback

private fun jsonBool(raw: String, key: String, fallback: Boolean): Boolean =
    Regex(""""$key"\s*:\s*(true|false)""").find(raw)?.groupValues?.getOrNull(1)?.toBooleanStrictOrNull() ?: fallback

private fun escapeJson(v: String): String = v.replace("\\", "\\\\").replace("\"", "\\\"")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleBuilderScreen(
    editingWorkflow: WorkflowWithGraph?,
    registerSaveAction: (() -> Unit) -> Unit = {},
    onSave: (
        existingId: String?,
        name: String,
        description: String,
        triggerType: TriggerType,
        triggerConfig: String,
        conditionType: ConditionType?,
        conditionConfig: String,
        actionDrafts: List<ActionDraft>
    ) -> Unit
) {
    var name by remember(editingWorkflow) {
        mutableStateOf(editingWorkflow?.workflow?.name ?: "New Profile")
    }
    var description by remember(editingWorkflow) {
        mutableStateOf(editingWorkflow?.workflow?.description ?: "Tasker-style ECA automation")
    }

    // WHEN (Trigger) state
    var triggerType by remember(editingWorkflow) {
        mutableStateOf(editingWorkflow?.triggers?.firstOrNull()?.type ?: TriggerType.APP_LAUNCH)
    }
    val initialTrigJson = editingWorkflow?.triggers?.firstOrNull()?.configJson.orEmpty()
    var trigPackage by remember(editingWorkflow) { mutableStateOf(jsonStr(initialTrigJson, "packageName", "com.nytimes.games.wordle")) }
    var trigBattery by remember(editingWorkflow) { mutableFloatStateOf(jsonInt(initialTrigJson, "threshold", 25).toFloat()) }
    var trigSmsKeyword by remember(editingWorkflow) { mutableStateOf(jsonStr(initialTrigJson, "keyword", "")) }

    // IF (Condition) state
    var conditionType by remember(editingWorkflow) {
        mutableStateOf(editingWorkflow?.conditions?.firstOrNull()?.type)
    }
    val initialCondJson = editingWorkflow?.conditions?.firstOrNull()?.configJson.orEmpty()
    var condBattery by remember(editingWorkflow) { mutableFloatStateOf(jsonInt(initialCondJson, "threshold", 30).toFloat()) }
    var condStartHour by remember(editingWorkflow) { mutableStateOf(jsonInt(initialCondJson, "startHour", 22).toString()) }
    var condEndHour by remember(editingWorkflow) { mutableStateOf(jsonInt(initialCondJson, "endHour", 7).toString()) }

    // THEN (Multi-step Task Actions)
    val actionSteps = remember(editingWorkflow) {
        mutableStateListOf<ActionDraft>().apply {
            val existing = editingWorkflow?.actions.orEmpty()
            if (existing.isNotEmpty()) {
                existing.forEach { add(ActionDraft(it.type, it.configJson, it.isDeferred)) }
            } else {
                add(ActionDraft(ActionType.SHIZUKU_SHELL, """{"command":"svc wifi disable"}""", false))
            }
        }
    }

    var activePicker by remember { mutableStateOf(PickerKind.NONE) }
    var editingActionIndex by remember { mutableStateOf(0) }

    val triggerSave = {
        val finalTrigJson = when (triggerType) {
            TriggerType.APP_LAUNCH -> """{"packageName":"${escapeJson(trigPackage.trim())}"}"""
            TriggerType.BATTERY_LEVEL -> """{"threshold":${trigBattery.roundToInt()}}"""
            TriggerType.SMS_RECEIVED -> """{"keyword":"${escapeJson(trigSmsKeyword.trim())}"}"""
            else -> "{}"
        }
        val finalCondJson = when (conditionType) {
            ConditionType.BATTERY_BELOW, ConditionType.BATTERY_ABOVE ->
                """{"threshold":${condBattery.roundToInt()}}"""
            ConditionType.TIME_WINDOW ->
                """{"startHour":${condStartHour.toIntOrNull() ?: 22},"endHour":${condEndHour.toIntOrNull() ?: 7}}"""
            else -> "{}"
        }
        onSave(
            editingWorkflow?.workflow?.id,
            name.ifBlank { "Untitled Profile" },
            description,
            triggerType,
            finalTrigJson,
            conditionType,
            finalCondJson,
            actionSteps.toList()
        )
    }
    registerSaveAction(triggerSave)

    Surface(color = PureBlack, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "PROFILE & TASK BUILDER",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Profile Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 1. WHEN (Trigger)
            EcaSectionCard(
                badge = "1. WHEN (EVENT TRIGGER)",
                accent = LavenderAccent,
                selectedType = triggerType.name,
                onPickType = { activePicker = PickerKind.TRIGGER }
            ) {
                when (triggerType) {
                    TriggerType.APP_LAUNCH -> {
                        OutlinedTextField(
                            value = trigPackage,
                            onValueChange = { trigPackage = it },
                            label = { Text("Target App Package") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "Wordle" to "com.nytimes.games.wordle",
                                "YouTube" to "com.google.android.youtube",
                                "Chrome" to "com.android.chrome",
                                "Settings" to "com.android.settings"
                            ).forEach { (label, pkg) ->
                                FilterChip(
                                    selected = trigPackage == pkg,
                                    onClick = { trigPackage = pkg },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    TriggerType.BATTERY_LEVEL -> {
                        Text("Trigger at Battery <= ${trigBattery.roundToInt()}%", color = TextPrimary, fontSize = 13.sp)
                        Slider(
                            value = trigBattery,
                            onValueChange = { trigBattery = it },
                            valueRange = 5f..95f
                        )
                    }
                    TriggerType.SMS_RECEIVED -> {
                        OutlinedTextField(
                            value = trigSmsKeyword,
                            onValueChange = { trigSmsKeyword = it },
                            label = { Text("Message Keyword (non-OTP)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> {
                        Text("Fires automatically on ${triggerType.name} event.", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }

            // 2. IF (Condition Gate)
            EcaSectionCard(
                badge = "2. IF (CONDITION GATE)",
                accent = AmberAccent,
                selectedType = conditionType?.name ?: "ALWAYS (NO CONDITION)",
                onPickType = { activePicker = PickerKind.CONDITION }
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        null,
                        ConditionType.BATTERY_BELOW,
                        ConditionType.WIFI_CONNECTED,
                        ConditionType.TIME_WINDOW,
                        ConditionType.AND_GATE,
                        ConditionType.OR_GATE,
                        ConditionType.NOT_GATE
                    ).forEach { pill ->
                        FilterChip(
                            selected = conditionType == pill,
                            onClick = { conditionType = pill },
                            label = { Text(pill?.name ?: "ALWAYS", fontSize = 11.sp) }
                        )
                    }
                }
                when (conditionType) {
                    ConditionType.BATTERY_BELOW, ConditionType.BATTERY_ABOVE -> {
                        Spacer(Modifier.height(6.dp))
                        Text("Battery Threshold: ${condBattery.roundToInt()}%", color = TextPrimary, fontSize = 13.sp)
                        Slider(
                            value = condBattery,
                            onValueChange = { condBattery = it },
                            valueRange = 5f..95f
                        )
                    }
                    ConditionType.TIME_WINDOW -> {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = condStartHour,
                                onValueChange = { condStartHour = it.filter(Char::isDigit).take(2) },
                                label = { Text("Start Hr (0-23)") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = condEndHour,
                                onValueChange = { condEndHour = it.filter(Char::isDigit).take(2) },
                                label = { Text("End Hr (0-23)") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> Unit
                }
            }

            // 3. THEN (Multi-step Task Actions)
            Text(
                text = "3. THEN (TASK STEPS)",
                color = MintAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )

            actionSteps.forEachIndexed { idx, draft ->
                ActionStepCard(
                    stepNumber = idx + 1,
                    draft = draft,
                    canRemove = actionSteps.size > 1,
                    onPickType = {
                        editingActionIndex = idx
                        activePicker = PickerKind.ACTION
                    },
                    onUpdate = { updated -> actionSteps[idx] = updated },
                    onRemove = { actionSteps.removeAt(idx) }
                )
            }

            OutlinedButton(
                onClick = {
                    actionSteps.add(
                        ActionDraft(
                            ActionType.POST_NOTIFICATION,
                            """{"title":"Kinetix","body":"Task step completed"}""",
                            false
                        )
                    )
                },
                border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = MintAccent)
                Text(" Add Task Step", color = MintAccent, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = {
                    val finalTrigJson = when (triggerType) {
                        TriggerType.APP_LAUNCH -> """{"packageName":"${escapeJson(trigPackage.trim())}"}"""
                        TriggerType.BATTERY_LEVEL -> """{"threshold":${trigBattery.roundToInt()}}"""
                        TriggerType.SMS_RECEIVED -> """{"keyword":"${escapeJson(trigSmsKeyword.trim())}"}"""
                        else -> "{}"
                    }
                    val finalCondJson = when (conditionType) {
                        ConditionType.BATTERY_BELOW, ConditionType.BATTERY_ABOVE ->
                            """{"threshold":${condBattery.roundToInt()}}"""
                        ConditionType.TIME_WINDOW ->
                            """{"startHour":${condStartHour.toIntOrNull() ?: 22},"endHour":${condEndHour.toIntOrNull() ?: 7}}"""
                        else -> "{}"
                    }
                    onSave(
                        editingWorkflow?.workflow?.id,
                        name.ifBlank { "Untitled Profile" },
                        description,
                        triggerType,
                        finalTrigJson,
                        conditionType,
                        finalCondJson,
                        actionSteps.toList()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = LavenderAccent, contentColor = Obsidian),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Save Profile & Sync to :engine", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (activePicker != PickerKind.NONE) {
        ModalBottomSheet(
            onDismissRequest = { activePicker = PickerKind.NONE },
            containerColor = SurfaceDark
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (activePicker) {
                    PickerKind.TRIGGER -> TriggerType.entries.forEach { entry ->
                        SheetOption(entry.name, LavenderAccent) {
                            triggerType = entry
                            activePicker = PickerKind.NONE
                        }
                    }
                    PickerKind.CONDITION -> {
                        SheetOption("ALWAYS (No Condition)", TextSecondary) {
                            conditionType = null
                            activePicker = PickerKind.NONE
                        }
                        ConditionType.entries.forEach { entry ->
                            SheetOption(entry.name, AmberAccent) {
                                conditionType = entry
                                activePicker = PickerKind.NONE
                            }
                        }
                    }
                    PickerKind.ACTION -> ActionType.entries.forEach { entry ->
                        SheetOption(entry.name, MintAccent) {
                            val defaultCfg = when (entry) {
                                ActionType.SHIZUKU_SHELL -> """{"command":"svc wifi disable"}"""
                                ActionType.TOGGLE_WIFI -> """{"enabled":true}"""
                                ActionType.TERMUX_SCRIPT -> """{"scriptPath":"/data/data/com.termux/files/home/kinetix.sh"}"""
                                ActionType.SHOW_BUBBLE -> """{"title":"Quick Macro","command":"svc wifi enable"}"""
                                ActionType.POST_NOTIFICATION -> """{"title":"Kinetix","body":"Profile triggered"}"""
                                ActionType.DEFERRED_HTTP -> """{"url":"https://httpbin.org/get"}"""
                            }
                            actionSteps[editingActionIndex] = actionSteps[editingActionIndex].copy(
                                type = entry,
                                configJson = defaultCfg,
                                isDeferred = entry == ActionType.DEFERRED_HTTP
                            )
                            activePicker = PickerKind.NONE
                        }
                    }
                    PickerKind.NONE -> Unit
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ActionStepCard(
    stepNumber: Int,
    draft: ActionDraft,
    canRemove: Boolean,
    onPickType: () -> Unit,
    onUpdate: (ActionDraft) -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Step $stepNumber • ${draft.type.name}",
                    color = MintAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onPickType() }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Change",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clickable { onPickType() }
                            .padding(end = 8.dp)
                    )
                    if (canRemove) {
                        IconButton(onClick = onRemove) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Step", tint = TextSecondary)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            when (draft.type) {
                ActionType.SHIZUKU_SHELL -> {
                    val cmd = jsonStr(draft.configJson, "command", "svc wifi disable")
                    OutlinedTextField(
                        value = cmd,
                        onValueChange = { onUpdate(draft.copy(configJson = """{"command":"${escapeJson(it)}"}""")) },
                        label = { Text("Shizuku Shell Command") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf("svc wifi disable", "svc wifi enable", "am force-stop com.nytimes.games.wordle").forEach { preset ->
                            FilterChip(
                                selected = cmd == preset,
                                onClick = { onUpdate(draft.copy(configJson = """{"command":"$preset"}""")) },
                                label = { Text(preset.take(22), fontSize = 10.sp) }
                            )
                        }
                    }
                }
                ActionType.TOGGLE_WIFI -> {
                    val enabled = jsonBool(draft.configJson, "enabled", true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (enabled) "Turn Wi-Fi ON" else "Turn Wi-Fi OFF", color = TextPrimary, fontSize = 13.sp)
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onUpdate(draft.copy(configJson = """{"enabled":$it}""")) }
                        )
                    }
                }
                ActionType.TERMUX_SCRIPT -> {
                    val path = jsonStr(draft.configJson, "scriptPath", "/data/data/com.termux/files/home/kinetix.sh")
                    OutlinedTextField(
                        value = path,
                        onValueChange = { onUpdate(draft.copy(configJson = """{"scriptPath":"${escapeJson(it)}"}""")) },
                        label = { Text("Termux Script Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ActionType.POST_NOTIFICATION, ActionType.SHOW_BUBBLE -> {
                    val title = jsonStr(draft.configJson, "title", "Kinetix")
                    val bodyOrCmd = if (draft.type == ActionType.SHOW_BUBBLE) {
                        jsonStr(draft.configJson, "command", "")
                    } else {
                        jsonStr(draft.configJson, "body", "Profile executed")
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            val key2 = if (draft.type == ActionType.SHOW_BUBBLE) "command" else "body"
                            onUpdate(draft.copy(configJson = """{"title":"${escapeJson(it)}","$key2":"${escapeJson(bodyOrCmd)}"}"""))
                        },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = bodyOrCmd,
                        onValueChange = {
                            val key2 = if (draft.type == ActionType.SHOW_BUBBLE) "command" else "body"
                            onUpdate(draft.copy(configJson = """{"title":"${escapeJson(title)}","$key2":"${escapeJson(it)}"}"""))
                        },
                        label = { Text(if (draft.type == ActionType.SHOW_BUBBLE) "Shell Command" else "Notification Message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ActionType.DEFERRED_HTTP -> {
                    val url = jsonStr(draft.configJson, "url", "https://httpbin.org/get")
                    OutlinedTextField(
                        value = url,
                        onValueChange = { onUpdate(draft.copy(configJson = """{"url":"${escapeJson(it)}"}""", isDeferred = true)) },
                        label = { Text("Webhook / HTTP GET URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Defer via WorkManager", color = TextSecondary, fontSize = 12.sp)
                Switch(checked = draft.isDeferred, onCheckedChange = { onUpdate(draft.copy(isDeferred = it)) })
            }
        }
    }
}

@Composable
private fun EcaSectionCard(
    badge: String,
    accent: Color,
    selectedType: String,
    onPickType: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPickType() }
            ) {
                Text(badge, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Change: $selectedType", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SheetOption(label: String, accent: Color, onClick: () -> Unit) {
    Surface(
        color = Obsidian,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(14.dp)
        )
    }
}
