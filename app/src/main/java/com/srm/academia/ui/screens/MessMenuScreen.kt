/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DinnerDining
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FreeBreakfast
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MessMealType
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.HeroGradientCard
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.viewmodel.AcademiaUiState
import java.time.LocalDate
import java.time.LocalTime

private val DAY_PILL_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessMenuScreen(
    uiState: AcademiaUiState,
    onOpenMessEditor: (dayOfWeek: Int, mealType: MessMealType) -> Unit,
    onResetMessMenu: () -> Unit,
    onFetchCustomMess: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val todayDow = remember { LocalDate.now().dayOfWeek.value }
    val activeWindow = remember {
        SrmMessMenuProvider.resolveActiveMealWindow(LocalTime.now(), todayDow)
    }
    var selectedDay by remember { mutableIntStateOf(todayDow) }

    val activeHeroMenu = remember(uiState.weeklyMessMenu, activeWindow.menuDayOfWeek) {
        uiState.weeklyMessMenu.firstOrNull { it.dayOfWeek == activeWindow.menuDayOfWeek }
            ?: SrmMessMenuProvider.defaultWeeklyMenu().first { it.dayOfWeek == activeWindow.menuDayOfWeek }
    }
    val heroItems = remember(activeHeroMenu, activeWindow.mealType) {
        activeHeroMenu.itemsFor(activeWindow.mealType)
    }
    val selectedDayMenu = remember(uiState.weeklyMessMenu, selectedDay) {
        uiState.weeklyMessMenu.firstOrNull { it.dayOfWeek == selectedDay }
            ?: SrmMessMenuProvider.defaultWeeklyMenu().first { it.dayOfWeek == selectedDay }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Screen Header
        item {
            SlateScreenHeader(
                title = "Hostel Mess",
                subtitle = "SRM KTR Weekly Menu",
                themePreset = uiState.themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Sync,
                    primaryContentDescription = "Sync Mess Menu",
                    onPrimaryClick = {
                        if (uiState.customApiBaseUrl.isNotBlank()) onFetchCustomMess() else onOpenSync()
                    },
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // Now Serving / Up Next Hero Bento Card
        item {
            val heroDayLabel = SrmMessMenuProvider.dayName(activeWindow.menuDayOfWeek) +
                if (activeWindow.isTomorrow) " (Tomorrow)" else " (Today)"

            HeroGradientCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(18.dp)
            ) {
                val heroInkBrush = remember(tokens.heroInkGradientStart, tokens.heroInkGradientEnd) {
                    Brush.linearGradient(
                        colors = listOf(tokens.heroInkGradientStart, tokens.heroInkGradientEnd)
                    )
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(tokens.heroChipBg)
                                .border(
                                    1.dp,
                                    tokens.heroChipBorder,
                                    RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (activeWindow.isLiveNow) {
                                            if (tokens.heroIsDarkFill) SemanticColors.SafeGreenText
                                            else SemanticColors.SafeGreenTextLight
                                        } else {
                                            tokens.heroChipText
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeWindow.badgeText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = tokens.heroChipText,
                                maxLines = 1
                            )
                        }

                        Surface(
                            onClick = { onOpenMessEditor(activeWindow.menuDayOfWeek, activeWindow.mealType) },
                            shape = RoundedCornerShape(50),
                            color = tokens.heroChipBg,
                            border = BorderStroke(1.dp, tokens.heroChipBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit Active Meal",
                                    tint = tokens.heroChipText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    color = tokens.heroChipText
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (activeWindow.isLiveNow) {
                            "Now Serving • ${activeWindow.mealType.label}"
                        } else {
                            "Next Meal • ${activeWindow.mealType.label}"
                        },
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            brush = heroInkBrush
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$heroDayLabel • ${activeWindow.mealType.timeWindowLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        heroItems.forEach { dish ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.heroChipBg)
                                    .border(
                                        1.dp,
                                        tokens.heroChipBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = dish,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.heroChipText
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-Width Mon – Sun Day Selector Pill Row (uniform height & baseline across all 7 days)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..7).forEach { dow ->
                    val isSelected = dow == selectedDay
                    val isToday = dow == todayDow
                    Surface(
                        onClick = { selectedDay = dow },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(
                            width = 1.dp,
                            color = when {
                                isSelected -> tokens.activePillBg
                                isToday -> tokens.accent.copy(alpha = 0.55f)
                                else -> tokens.subtleBorder
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = DAY_PILL_LABELS[dow - 1],
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = if (isSelected) tokens.activePillFg else tokens.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isToday && isSelected -> tokens.activePillFg
                                            isToday -> tokens.accent
                                            else -> Color.Transparent
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Selected Day Heading
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${SrmMessMenuProvider.dayName(selectedDay)}'s Menu",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                if (selectedDay == todayDow) {
                    StatusPill(text = "Today", tone = PillTone.ACCENT, leadingDot = true)
                } else {
                    Text(
                        text = "Jump to Today",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accent,
                        modifier = Modifier.clickable { selectedDay = todayDow }
                    )
                }
            }
        }

        // Breakfast, Lunch, Snacks, Dinner Bento Cards
        items(MessMealType.entries, key = { it.name }) { mealType ->
            val dishes = selectedDayMenu.itemsFor(mealType)
            val isHighlighted = selectedDay == activeWindow.menuDayOfWeek && mealType == activeWindow.mealType
            val statusBadge = if (isHighlighted) {
                if (activeWindow.isLiveNow) "Live Now" to PillTone.SAFE else "Up Next" to PillTone.ACCENT
            } else {
                null
            }

            MealBentoCard(
                mealType = mealType,
                dishes = dishes,
                highlighted = isHighlighted,
                badge = statusBadge,
                onEditClick = { onOpenMessEditor(selectedDay, mealType) }
            )
        }

        // Manage & Sync Footer Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Custom Menu & Offline Sync",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Tap any meal's Edit icon to customize dishes offline. Changes persist across restarts and sync with your Custom JSON API Base URL if configured in Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetMessMenu,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset KTR Default", color = tokens.textPrimary, fontSize = 12.sp)
                        }
                        if (uiState.customApiBaseUrl.isNotBlank()) {
                            Button(
                                onClick = onFetchCustomMess,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.onAccent
                                ),
                                contentPadding = PaddingValues(vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync /mess", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item(key = "disclaimer_caption") {
            SlateDisclaimerCaption(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealBentoCard(
    mealType: MessMealType,
    dishes: List<String>,
    highlighted: Boolean,
    badge: Pair<String, PillTone>?,
    onEditClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        hasAmbientGlow = highlighted,
        glowOffsetFactor = Offset(0.85f, 0.15f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.inactivePillBg)
                            .border(
                                1.dp,
                                if (highlighted) tokens.accent else tokens.subtleBorder,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = mealType.icon(),
                            contentDescription = null,
                            tint = if (highlighted) tokens.activePillBg else tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = mealType.label,
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary
                            )
                            if (badge != null) {
                                StatusPill(
                                    text = badge.first,
                                    tone = badge.second,
                                    leadingDot = badge.second == PillTone.SAFE
                                )
                            }
                        }
                        Text(
                            text = mealType.timeWindowLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
                CircleGlassIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Edit ${mealType.label}",
                    onClick = onEditClick,
                    size = 34.dp,
                    iconSize = 16.dp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dishes.forEach { dish ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.listPillSurface)
                            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = dish,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditMessMenuDialog(
    dayOfWeek: Int,
    mealType: MessMealType,
    currentItems: List<String>,
    hasCustomApi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onResetAll: () -> Unit,
    onFetchCustomApi: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    var draft by remember(dayOfWeek, mealType, currentItems) {
        mutableStateOf(currentItems.joinToString(", "))
    }
    val fieldBg = if (tokens.isDark) OpaqueModalTokens.DarkFieldFill else OpaqueModalTokens.LightFieldFill

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        OpaqueDialogContainer(
            onDismiss = {
                SlateHaptics.click(view)
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Edit ${SrmMessMenuProvider.dayName(dayOfWeek)} ${mealType.label}",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Separate dishes with commas. Saved offline automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Dishes (comma-separated)") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(OpaqueModalTokens.FieldCornerRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary,
                        focusedLabelColor = tokens.accent,
                        unfocusedLabelColor = tokens.textSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (hasCustomApi) {
                    OutlinedButton(
                        onClick = {
                            SlateHaptics.click(view)
                            onFetchCustomApi()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, tokens.cardBorder)
                    ) {
                        Text(
                            text = "Sync Live Mess JSON (/mess)",
                            color = tokens.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                // Dedicated full-width Reset row above primary actions (never squishes Save!)
                OutlinedButton(
                    onClick = {
                        SlateHaptics.heavy(view)
                        onResetAll()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Reset KTR Default",
                        color = tokens.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            SlateHaptics.click(view)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, tokens.cardBorder),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding
                    ) {
                        Text(
                            text = "Cancel",
                            color = tokens.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = {
                            SlateHaptics.confirm(view)
                            onSave(draft)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.activePillBg,
                            contentColor = tokens.activePillFg
                        )
                    ) {
                        Text(
                            text = "Save",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun DayMessMenu.itemsFor(mealType: MessMealType): List<String> = when (mealType) {
    MessMealType.BREAKFAST -> breakfast
    MessMealType.LUNCH -> lunch
    MessMealType.SNACKS -> snacks
    MessMealType.DINNER -> dinner
}

private fun MessMealType.icon(): ImageVector = when (this) {
    MessMealType.BREAKFAST -> Icons.Rounded.FreeBreakfast
    MessMealType.LUNCH -> Icons.Rounded.LunchDining
    MessMealType.SNACKS -> Icons.Rounded.LocalCafe
    MessMealType.DINNER -> Icons.Rounded.DinnerDining
}
