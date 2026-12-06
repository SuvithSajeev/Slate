/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.ReminderCadenceMode
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderCadenceEditor(
    config: ReminderCadenceConfig,
    onConfigChange: (ReminderCadenceConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.inactivePillBg)
                .border(1.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                ReminderCadenceMode.MILESTONE_OFFSETS to "Milestones",
                ReminderCadenceMode.REPEATING_INTERVAL to "Every Xh",
                ReminderCadenceMode.OFF_AT_DEADLINE_ONLY to "At Deadline"
            ).forEach { (mode, label) ->
                val selected = config.mode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) tokens.activePillBg else Color.Transparent)
                        .clickable {
                            SlateHaptics.tick(view)
                            onConfigChange(config.copy(mode = mode))
                        }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) tokens.activePillFg else tokens.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        when (config.mode) {
            ReminderCadenceMode.MILESTONE_OFFSETS -> {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderCadenceConfig.PRESET_MILESTONE_CHOICES.forEach { (mins, label) ->
                        val active = config.milestoneOffsetMinutes.contains(mins)
                        CadenceChip(
                            label = label,
                            selected = active,
                            onClick = {
                                SlateHaptics.tick(view)
                                val current = config.milestoneOffsetMinutes.toMutableList()
                                if (active) {
                                    if (current.size > 1) current.remove(mins)
                                } else {
                                    current.add(mins)
                                }
                                onConfigChange(
                                    config.copy(
                                        milestoneOffsetMinutes = current.distinct().sortedDescending()
                                    )
                                )
                            }
                        )
                    }
                }
                Text(
                    text = "Alerts before deadline + Due now (${config.milestoneOffsetMinutes.sortedDescending().joinToString(", ") { formatOffsetShort(it) }}). Unset times default to 09:00 AM.",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }

            ReminderCadenceMode.REPEATING_INTERVAL -> {
                val isOff = config.repeatIntervalHours <= 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0, 1, 2, 3, 4, 5, 6, 8, 12, 24).forEach { hrs ->
                        CadenceChip(
                            label = if (hrs == 0) "Off" else "Every ${hrs}h",
                            selected = if (hrs == 0) isOff else config.repeatIntervalHours == hrs,
                            onClick = {
                                SlateHaptics.tick(view)
                                onConfigChange(config.copy(repeatIntervalHours = hrs))
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.inactivePillBg)
                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Custom interval (1–24h)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = tokens.textSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isOff) tokens.cardSurfaceElevated.copy(alpha = 0.45f)
                                    else tokens.cardSurfaceElevated
                                )
                                .border(1.dp, tokens.subtleBorder, CircleShape)
                                .clickable(enabled = !isOff) {
                                    SlateHaptics.tick(view)
                                    val next = (config.repeatIntervalHours - 1).coerceIn(0, 24)
                                    onConfigChange(config.copy(repeatIntervalHours = next))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Decrease interval",
                                tint = if (isOff) tokens.textMuted.copy(alpha = 0.45f) else tokens.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = if (isOff) "Off" else "${config.repeatIntervalHours}h",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isOff) tokens.textMuted else tokens.accent
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(tokens.cardSurfaceElevated)
                                .border(1.dp, tokens.subtleBorder, CircleShape)
                                .clickable {
                                    SlateHaptics.tick(view)
                                    val next = if (isOff) 1 else (config.repeatIntervalHours + 1).coerceIn(1, 24)
                                    onConfigChange(config.copy(repeatIntervalHours = next))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Increase interval",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (isOff) {
                        "Recurring interval reminders are turned off."
                    } else {
                        "Schedules alerts every ${config.repeatIntervalHours}h up to deadline (max ${config.maxAlarmsPerItem} alarms per item)."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }

            ReminderCadenceMode.OFF_AT_DEADLINE_ONLY -> {
                Text(
                    text = "Fires a single notification right at the due date/time (defaults to 09:00 AM if no time chosen).",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }
    }
}

@Composable
fun ReminderCadenceOverrideSelector(
    overrideConfig: ReminderCadenceConfig?,
    globalConfig: ReminderCadenceConfig,
    onOverrideChange: (ReminderCadenceConfig?) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val isCustom = overrideConfig != null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reminder Cadence",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.textPrimary
            )
            Text(
                text = if (!isCustom) {
                    "Global (${summarizeCadenceShort(globalConfig)})"
                } else {
                    "Custom (${summarizeCadenceShort(overrideConfig!!)})"
                },
                style = MaterialTheme.typography.labelSmall,
                color = tokens.accent
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CadenceChip(
                label = "Global Default",
                selected = !isCustom,
                onClick = {
                    SlateHaptics.tick(view)
                    onOverrideChange(null)
                }
            )
            CadenceChip(
                label = "Custom Schedule",
                selected = isCustom,
                onClick = {
                    SlateHaptics.tick(view)
                    if (!isCustom) {
                        onOverrideChange(globalConfig)
                    }
                }
            )
        }

        if (overrideConfig != null) {
            ReminderCadenceEditor(
                config = overrideConfig,
                onConfigChange = onOverrideChange
            )
        }
    }
}

@Composable
private fun CadenceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) tokens.activePillBg else tokens.inactivePillBg)
            .border(
                width = 1.dp,
                color = if (selected) tokens.activePillBg else tokens.subtleBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) tokens.activePillFg else tokens.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatOffsetShort(minutes: Int): String =
    if (minutes >= 60 && minutes % 60 == 0) "${minutes / 60}h" else "${minutes}m"

private fun summarizeCadenceShort(config: ReminderCadenceConfig): String = when (config.mode) {
    ReminderCadenceMode.MILESTONE_OFFSETS ->
        config.milestoneOffsetMinutes.sortedDescending().joinToString("/") { formatOffsetShort(it) }
    ReminderCadenceMode.REPEATING_INTERVAL ->
        if (config.repeatIntervalHours <= 0) "Off" else "Every ${config.repeatIntervalHours}h"
    ReminderCadenceMode.OFF_AT_DEADLINE_ONLY -> "At deadline"
}
