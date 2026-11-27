package com.kinetix.app.data.db

import androidx.room.TypeConverter

class KinetixTypeConverters {
    @TypeConverter
    fun fromTriggerType(value: TriggerType): String = value.name

    @TypeConverter
    fun toTriggerType(value: String): TriggerType = TriggerType.valueOf(value)

    @TypeConverter
    fun fromConditionType(value: ConditionType): String = value.name

    @TypeConverter
    fun toConditionType(value: String): ConditionType = ConditionType.valueOf(value)

    @TypeConverter
    fun fromActionType(value: ActionType): String = value.name

    @TypeConverter
    fun toActionType(value: String): ActionType = ActionType.valueOf(value)

    @TypeConverter
    fun fromNodeKind(value: NodeKind): String = value.name

    @TypeConverter
    fun toNodeKind(value: String): NodeKind = NodeKind.valueOf(value)
}
