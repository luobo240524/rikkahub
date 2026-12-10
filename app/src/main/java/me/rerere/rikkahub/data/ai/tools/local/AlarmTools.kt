package me.rerere.rikkahub.data.ai.tools.local

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import java.util.Calendar
import java.util.Locale

private fun jsonInt(args: JsonObject, key: String): Int? =
    (args[key] as? JsonPrimitive)?.intOrNull

private fun jsonStr(args: JsonObject, key: String): String =
    (args[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

private fun jsonStrList(args: JsonObject, key: String): List<String> =
    (args[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

/** 「周一/星期三/Sunday/Mon」等写法统一映射到 AlarmClock 周常量；无法识别返回 null */
private fun weekdayConstant(raw: String): String? {
    val text = raw.trim().lowercase(Locale.ROOT)
    val prefix = mapOf(
        "mon" to AlarmClock.MONDAY,
        "tue" to AlarmClock.TUESDAY,
        "wed" to AlarmClock.WEDNESDAY,
        "thu" to AlarmClock.THURSDAY,
        "fri" to AlarmClock.FRIDAY,
        "sat" to AlarmClock.SATURDAY,
        "sun" to AlarmClock.SUNDAY,
    )
    for ((p, c) in prefix) if (text.startsWith(p)) return c
    val cn = mapOf(
        '一' to AlarmClock.MONDAY,
        '二' to AlarmClock.TUESDAY,
        '三' to AlarmClock.WEDNESDAY,
        '四' to AlarmClock.THURSDAY,
        '五' to AlarmClock.FRIDAY,
        '六' to AlarmClock.SATURDAY,
        '日' to AlarmClock.SUNDAY,
        '天' to AlarmClock.SUNDAY,
    )
    return cn.entries.firstOrNull { text.contains(it.key) }?.value
}

/**
 * alarm_set：调系统时钟 App 定闹钟（ACTION_SET_ALARM）。
 * 支持绝对时间 hour/minute 或相对时间 minutes_from_now，可带 label 备注与 days 周重复。
 */
internal fun buildAlarmSetTool(context: Context): Tool = Tool(
    name = "alarm_set",
    description = "Set an alarm in the system clock app (Android ACTION_SET_ALARM). Supports absolute " +
        "time (hour 0-23, minute 0-59) or relative time (minutes_from_now, wins if both are given), " +
        "an optional label, and optional weekly repeat days (MON/TUE/WED/THU/FRI/SAT/SUN, e.g. " +
        "[\"MON\",\"FRI\"] or 周一). Use only when the user asks you to set an alarm.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("hour", buildJsonObject {
                    put("type", "integer")
                    put("description", "Alarm hour in 24h format, 0-23. Required unless minutes_from_now is given")
                })
                put("minute", buildJsonObject {
                    put("type", "integer")
                    put("description", "Alarm minute, 0-59, default 0 when only hour is given")
                })
                put("minutes_from_now", buildJsonObject {
                    put("type", "integer")
                    put("description", "Relative minutes from now, e.g. 30 for half an hour later. " +
                        "Use this when the user says 'in X minutes' instead of hour/minute. Wins if hour is also given")
                })
                put("label", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional label shown with the alarm, e.g. 起床")
                })
                put("days", buildJsonObject {
                    put("type", "array")
                    put("description", "Optional weekly repeat days, e.g. [\"MON\",\"FRI\"] or 周一; omit for one-time alarm")
                    put("items", buildJsonObject { put("type", "string") })
                })
                put("skip_ui", buildJsonObject {
                    put("type", "boolean")
                    put("description", "true (default) = set silently without opening the clock app UI")
                })
            },
            required = listOf(),
        )
    },
    systemPrompt = { _, _ ->
        "alarm_set 调系统时钟 App 定闹钟：绝对时间给 hour/minute（24 小时制），相对时间给 minutes_from_now，" +
            "两者都缺会报错；可加 label 备注与 days 周重复（周一..周日均可识别）。" +
            "只在用户明确要求定闹钟时调用，别拿它当普通提醒（普通提醒用唤醒事项）；" +
            "用户口头说的「明早七点半」要先换算成 24 小时制数字再传参。"
    },
    execute = { args ->
        val obj = args as? JsonObject
        val response = if (obj == null) {
            buildJsonObject {
                put("ok", false)
                put("error", "bad_args")
            }
        } else {
            val label = jsonStr(obj, "label")
            val rawDays = jsonStrList(obj, "days")
            val days = rawDays.mapNotNull { weekdayConstant(it) }.distinct()
            val invalidDays = rawDays.filter { weekdayConstant(it) == null }
            val skipUi = (obj["skip_ui"] as? JsonPrimitive)?.booleanOrNull ?: true
            val relMinutes = jsonInt(obj, "minutes_from_now")
            val hourArg = jsonInt(obj, "hour")
            val minuteArg = jsonInt(obj, "minute") ?: 0
            val (hour, minute, mode) = when {
                relMinutes != null -> {
                    val cal = Calendar.getInstance()
                    cal.add(Calendar.MINUTE, relMinutes.coerceIn(1, 10080))
                    Triple(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), "relative")
                }
                hourArg != null -> Triple(hourArg, minuteArg, "absolute")
                else -> Triple(null, null, "missing")
            }
            val hourOk = hour == null || hour in 0..23
            val minuteOk = minute == null || minute in 0..59
            when {
                hour == null -> buildJsonObject {
                    put("ok", false)
                    put("error", "no_time")
                    put("message", "需要 hour+minute 或 minutes_from_now 之一")
                }
                !hourOk || !minuteOk -> buildJsonObject {
                    put("ok", false)
                    put("error", "bad_time")
                    put("message", "hour 0-23, minute 0-59")
                }
                else -> {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        if (days.isNotEmpty()) putExtra(AlarmClock.EXTRA_DAYS, ArrayList(days))
                        putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val resolved = runCatching {
                        intent.resolveActivity(context.packageManager)
                    }.getOrNull()
                    if (resolved == null) {
                        buildJsonObject {
                            put("ok", false)
                            put("error", "no_clock_app")
                            put("message", "设备上没有处理 SET_ALARM 的时钟应用")
                        }
                    } else {
                        val started = runCatching { context.startActivity(intent) }
                        if (started.isFailure) {
                            buildJsonObject {
                                put("ok", false)
                                put("error", "start_failed")
                                put("message", started.exceptionOrNull()?.message ?: "startActivity failed")
                            }
                        } else {
                            buildJsonObject {
                                put("ok", true)
                                put("hour", hour)
                                put("minute", minute)
                                if (label.isNotBlank()) put("label", label)
                                put("mode", mode)
                                if (days.isNotEmpty()) put("repeat_days", buildJsonArray {
                                    days.forEach { add(JsonPrimitive(it)) }
                                })
                                if (invalidDays.isNotEmpty()) put("ignored_days", buildJsonArray {
                                    invalidDays.forEach { add(JsonPrimitive(it)) }
                                })
                                put("skip_ui", skipUi)
                            }
                        }
                    }
                }
            }
        }
        listOf(UIMessagePart.Text(response.toString()))
    }
)
