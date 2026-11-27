package com.kinetix.app.ui

import com.kinetix.app.data.db.ConditionEntity
import com.kinetix.app.data.db.ConditionType
import com.kinetix.app.data.db.TriggerEntity
import com.kinetix.app.data.db.TriggerType

private fun extractJsonStr(raw: String, key: String): String =
    Regex(""""$key"\s*:\s*"([^"]*)"""").find(raw)?.groupValues?.getOrNull(1).orEmpty()

private fun extractJsonInt(raw: String, key: String, fallback: Int): Int =
    Regex(""""$key"\s*:\s*(\d+)""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallback

fun TriggerEntity.toDisplayLabel(): String = when (type) {
    TriggerType.APP_LAUNCH -> {
        val pkg = extractJsonStr(configJson, "packageName")
        val shortName = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "Any App" }
        "When: App Launched • $shortName"
    }
    TriggerType.BATTERY_LEVEL -> "When: Battery <= ${extractJsonInt(configJson, "threshold", 20)}%"
    TriggerType.BOOT_COMPLETED -> "When: System Boot"
    TriggerType.NETWORK_CHANGE -> "When: Network Changed"
    TriggerType.TIME_INTERVAL -> "When: Periodic Schedule"
    TriggerType.SMS_RECEIVED -> "When: SMS Received"
    TriggerType.MANUAL_BUBBLE -> "When: Floating Bubble Tap"
}

fun ConditionEntity.toDisplayLabel(): String = when (type) {
    ConditionType.BATTERY_BELOW -> "If: Battery < ${extractJsonInt(configJson, "threshold", 30)}%"
    ConditionType.BATTERY_ABOVE -> "If: Battery > ${extractJsonInt(configJson, "threshold", 80)}%"
    ConditionType.WIFI_CONNECTED -> "If: Wi-Fi Connected"
    ConditionType.SCREEN_ON -> "If: Screen On"
    ConditionType.TIME_WINDOW -> {
        val s = extractJsonInt(configJson, "startHour", 22)
        val e = extractJsonInt(configJson, "endHour", 7)
        "If: Time $s:00–$e:00"
    }
    ConditionType.AND_GATE -> "If: All Conditions (AND)"
    ConditionType.OR_GATE -> "If: Any Condition (OR)"
    ConditionType.NOT_GATE -> "If: Negated (NOT)"
}
