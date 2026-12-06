/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.domain

import androidx.annotation.Keep
import com.srm.academia.data.model.TaskRecurrence
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

@Keep
@Serializable
enum class ReminderCadenceMode(val label: String, val subtitle: String) {
    MILESTONE_OFFSETS(
        "Milestone Offsets",
        "Alerts at chosen times before deadline (default 24h, 12h, 6h, 1h)"
    ),
    REPEATING_INTERVAL(
        "Repeating Interval",
        "Alerts repeatedly at a fixed hour interval up to deadline"
    ),
    OFF_AT_DEADLINE_ONLY(
        "At Deadline Only",
        "Single alert right when the item is due"
    )
}

@Keep
@Serializable
data class ReminderCadenceConfig(
    val mode: ReminderCadenceMode = ReminderCadenceMode.MILESTONE_OFFSETS,
    val milestoneOffsetMinutes: List<Int> = DEFAULT_MILESTONE_MINUTES,
    val repeatIntervalHours: Int = 5,
    val maxAlarmsPerItem: Int = DEFAULT_MAX_ALARMS_PER_ITEM
) {
    companion object {
        val DEFAULT_MILESTONE_MINUTES: List<Int> = listOf(24 * 60, 12 * 60, 6 * 60, 60)
        val PRESET_MILESTONE_CHOICES: List<Pair<Int, String>> = listOf(
            48 * 60 to "48h",
            24 * 60 to "24h",
            12 * 60 to "12h",
            6 * 60 to "6h",
            3 * 60 to "3h",
            60 to "1h",
            30 to "30m"
        )
        const val DEFAULT_MAX_ALARMS_PER_ITEM = 20
        const val DEFAULT_TIME_OF_DAY_MINUTES = 9 * 60
    }
}

data class ScheduledTriggerSlot(
    val triggerEpochMs: Long,
    val countdownLabel: String,
    val slotKey: String
)

/**
 * Pure-Kotlin deadline notification scheduler calculator shared by Tasks and Money modules.
 */
object ReminderCadenceEngine {

    fun resolveDeadlineEpochMillis(
        dueDateMillis: Long,
        reminderTimeMinutes: Int?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = Instant.ofEpochMilli(dueDateMillis).atZone(zoneId).toLocalDate()
        val effectiveMinutes = (reminderTimeMinutes ?: ReminderCadenceConfig.DEFAULT_TIME_OF_DAY_MINUTES)
            .coerceIn(0, 23 * 60 + 59)
        val time = LocalTime.of(effectiveMinutes / 60, effectiveMinutes % 60)
        return localDate.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun formatCountdownLabel(minutesBeforeDeadline: Long): String {
        if (minutesBeforeDeadline <= 0L) return "Due now"
        return when {
            minutesBeforeDeadline % 60L == 0L -> "${minutesBeforeDeadline / 60L}h left"
            minutesBeforeDeadline < 60L -> "${minutesBeforeDeadline}m left"
            else -> {
                val hrs = minutesBeforeDeadline / 60L
                val rem = minutesBeforeDeadline % 60L
                "${hrs}h ${rem}m left"
            }
        }
    }

    fun computeTriggers(
        deadlineEpochMs: Long,
        config: ReminderCadenceConfig,
        nowEpochMs: Long
    ): List<ScheduledTriggerSlot> {
        if (deadlineEpochMs <= nowEpochMs) return emptyList()
        val cap = config.maxAlarmsPerItem.coerceIn(1, ReminderCadenceConfig.DEFAULT_MAX_ALARMS_PER_ITEM)

        return when (config.mode) {
            ReminderCadenceMode.OFF_AT_DEADLINE_ONLY -> {
                listOf(ScheduledTriggerSlot(deadlineEpochMs, "Due now", "due"))
            }

            ReminderCadenceMode.MILESTONE_OFFSETS -> {
                val offsets = config.milestoneOffsetMinutes
                    .filter { it > 0 }
                    .distinct()
                    .sortedDescending()

                val dueSlot = ScheduledTriggerSlot(deadlineEpochMs, "Due now", "due")
                val preCap = (cap - 1).coerceAtLeast(0)
                val futureMilestones = offsets
                    .mapNotNull { mins ->
                        val trigger = deadlineEpochMs - mins * 60_000L
                        if (trigger > nowEpochMs) {
                            ScheduledTriggerSlot(
                                triggerEpochMs = trigger,
                                countdownLabel = formatCountdownLabel(mins.toLong()),
                                slotKey = "m_$mins"
                            )
                        } else {
                            null
                        }
                    }
                    .take(preCap)

                (futureMilestones.sortedBy { it.triggerEpochMs } + dueSlot)
                    .distinctBy { it.triggerEpochMs }
                    .take(cap)
            }

            ReminderCadenceMode.REPEATING_INTERVAL -> {
                if (config.repeatIntervalHours <= 0) return emptyList()
                val intervalHrs = config.repeatIntervalHours.coerceIn(1, 24)
                val stepMs = intervalHrs * 3_600_000L
                val dueSlot = ScheduledTriggerSlot(deadlineEpochMs, "Due now", "due")
                val preCap = (cap - 1).coerceAtLeast(0)
                val collected = mutableListOf<ScheduledTriggerSlot>()
                var k = 1
                while (collected.size < preCap) {
                    val trigger = deadlineEpochMs - k * stepMs
                    if (trigger <= nowEpochMs) break
                    val minsBefore = k.toLong() * intervalHrs * 60L
                    collected += ScheduledTriggerSlot(
                        triggerEpochMs = trigger,
                        countdownLabel = formatCountdownLabel(minsBefore),
                        slotKey = "r_${k * intervalHrs}"
                    )
                    k++
                }
                (collected.sortedBy { it.triggerEpochMs } + dueSlot)
                    .distinctBy { it.triggerEpochMs }
                    .take(cap)
            }
        }
    }

    /**
     * Generates repeating reminders up to a fixed deadline when a task has a [TaskRecurrence]
     * configured. Reminders stop once [deadlineEpochMs] is reached (or when the task is completed).
     */
    fun computeRecurrenceTriggers(
        deadlineEpochMs: Long,
        recurrence: TaskRecurrence,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        maxSlots: Int = 16
    ): List<ScheduledTriggerSlot> {
        if (recurrence == TaskRecurrence.NONE || deadlineEpochMs <= nowEpochMs) return emptyList()
        val dueZdt = Instant.ofEpochMilli(deadlineEpochMs).atZone(zoneId)
        val dueDate = dueZdt.toLocalDate()
        val alertTime = dueZdt.toLocalTime()
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()

        val dates = mutableListOf<java.time.LocalDate>()
        when (recurrence) {
            TaskRecurrence.NONE -> Unit
            TaskRecurrence.DAILY -> {
                var d = today
                while (!d.isAfter(dueDate) && dates.size < 60) {
                    dates += d
                    d = d.plusDays(1)
                }
            }
            TaskRecurrence.WEEKDAYS -> {
                var d = today
                while (!d.isAfter(dueDate) && dates.size < 90) {
                    if (d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY) {
                        dates += d
                    }
                    d = d.plusDays(1)
                }
            }
            TaskRecurrence.WEEKLY -> {
                var k = 0L
                while (k < 52L) {
                    val d = dueDate.minusWeeks(k)
                    if (d.isBefore(today)) break
                    dates += d
                    k++
                }
                dates.sort()
            }
            TaskRecurrence.MONTHLY -> {
                var k = 0L
                while (k < 24L) {
                    val d = dueDate.minusMonths(k)
                    if (d.isBefore(today)) break
                    dates += d
                    k++
                }
                dates.sort()
            }
        }

        return dates.asSequence()
            .distinct()
            .mapNotNull { date ->
                val triggerMs = date.atTime(alertTime).atZone(zoneId).toInstant().toEpochMilli()
                if (triggerMs > nowEpochMs && triggerMs <= deadlineEpochMs) {
                    val minsBefore = ((deadlineEpochMs - triggerMs) / 60_000L).coerceAtLeast(0L)
                    ScheduledTriggerSlot(
                        triggerEpochMs = triggerMs,
                        countdownLabel = formatCountdownLabel(minsBefore),
                        slotKey = "rec_${recurrence.name}_${date}"
                    )
                } else {
                    null
                }
            }
            .take(maxSlots.coerceIn(1, 20))
            .toList()
    }
}
