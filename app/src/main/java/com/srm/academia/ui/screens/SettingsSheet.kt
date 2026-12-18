/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.ui.components.DayOrderScheduleMode
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.InAppLogoMode
import com.srm.academia.ui.components.LauncherIconMode
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.ReminderCadenceEditor
import com.srm.academia.ui.components.SlateBadgeAvatar
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateLogo
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.AppearanceMode
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.ui.viewmodel.AcademiaUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    uiState: AcademiaUiState,
    onDismiss: () -> Unit,
    onSelectAppearanceMode: (AppearanceMode) -> Unit,
    onSelectTheme: (ThemePreset) -> Unit,
    onSelectInAppLogoMode: (InAppLogoMode) -> Unit = {},
    onSelectLauncherIconMode: (LauncherIconMode) -> Unit = {},
    onToggleHapticFeedback: (Boolean) -> Unit = {},
    onSelectDayOrderScheduleMode: (DayOrderScheduleMode) -> Unit = {},
    onTogglePreClassReminders: (Boolean) -> Unit,
    onToggleOngoingClassNotification: (Boolean) -> Unit,
    onToggleAttendanceUpdates: (Boolean) -> Unit = {},
    onToggleTaskMoneyDeadlines: (Boolean) -> Unit = {},
    onToggleBackgroundKeepAlive: (Boolean) -> Unit = {},
    onNotificationPermissionGranted: () -> Unit = {},
    onSendTestClassNotification: () -> Unit,
    onSaveSemesterStartDate: (String) -> Unit,
    onSaveCustomApiUrl: (String) -> Unit,
    onFetchCustomApiNow: (String) -> Unit,
    onFetchCustomMessNow: (String) -> Unit,
    onOpenSyncDialog: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onBackupVaultNow: () -> Unit = {},
    onRestoreFromVault: () -> Unit = {},
    onSaveGlobalReminderCadence: (ReminderCadenceConfig) -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onSignOutAndWipe: () -> Unit = {},
    onResetMoneyData: () -> Unit = {},
    onResetTasksData: () -> Unit = {},
    onResetSample: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val view = LocalView.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customUrlDraft by remember(uiState.customApiBaseUrl) { mutableStateOf(uiState.customApiBaseUrl) }
    var semStartDraft by remember(uiState.semesterStartDateIso) { mutableStateOf(uiState.semesterStartDateIso) }
    var pendingTestAfterPermission by remember { mutableStateOf(false) }
    var showConfirmWipeDialog by remember { mutableStateOf(false) }
    var showConfirmResetMoneyDialog by remember { mutableStateOf(false) }
    var showConfirmResetTasksDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onNotificationPermissionGranted()
            if (pendingTestAfterPermission) {
                onSendTestClassNotification()
            }
        }
        pendingTestAfterPermission = false
    }

    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val modalSurface = tokens.modalSurface

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = modalSurface,
        contentColor = tokens.textPrimary,
        scrimColor = OpaqueModalTokens.Scrim,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = layout.screenHorizontalPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SlateBadgeAvatar(
                    themePreset = uiState.themePreset,
                    size = 36.dp,
                    logoSize = 19.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = KospixDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = tokens.textPrimary
                    )
                    val isGuest = uiState.snapshot.isSampleData || uiState.snapshot.attendance.isEmpty()
                    Text(
                        text = if (isGuest) "SRM Student • Not Signed In" else "${uiState.snapshot.profile.name} • ${uiState.snapshot.profile.registerNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Theme & Color Engine Section (Independent Appearance Mode + Accent Color)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Theme & Color",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }

                    // Control 1: 3-Segment Liquid Glass Appearance Mode Selector
                    Text(
                        text = "Appearance Mode",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.inactivePillBg)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppearanceMode.entries.forEach { mode ->
                            val isSelected = uiState.appearanceMode == mode
                            val modeIcon = when (mode) {
                                AppearanceMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                AppearanceMode.DARK -> Icons.Rounded.DarkMode
                                AppearanceMode.LIGHT -> Icons.Rounded.LightMode
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) tokens.activePillBg else Color.Transparent
                                    )
                                    .clickable { onSelectAppearanceMode(mode) }
                                    .padding(horizontal = 6.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = mode.displayName,
                                    tint = if (isSelected) tokens.activePillFg else tokens.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = mode.displayName.removeSuffix(" Mode"),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 11.sp
                                    ),
                                    color = if (isSelected) tokens.activePillFg else tokens.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Control 2: 7 Smooth Liquid Gradient Accent Options
                    Text(
                        text = "Accent Color",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textSecondary
                    )
                    Text(
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            "Works across both Dark & Light mode. Auto tracks Samsung One UI wallpaper colors."
                        } else {
                            "Works across both Dark & Light mode (Dynamic Auto requires Android 12+)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )

                    com.srm.academia.ui.components.GroupedListContainer {
                        ThemePreset.entries.forEachIndexed { idx, preset ->
                            val isSelected = uiState.themePreset == preset
                            val swatchBrush = when (preset) {
                                ThemePreset.AUTO -> Brush.linearGradient(
                                    listOf(tokens.accent, tokens.heroGradientEnd)
                                )
                                ThemePreset.MONOCHROME -> if (tokens.isDark) {
                                    Brush.linearGradient(listOf(Color(0xFF26262C), Color(0xFF121216)))
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE6E8EF)))
                                }
                                else -> Brush.linearGradient(listOf(preset.primary, preset.secondary))
                            }
                            val swatchBase = when (preset) {
                                ThemePreset.AUTO -> tokens.accent
                                ThemePreset.MONOCHROME -> if (tokens.isDark) Color(0xFF26262C) else Color(0xFFFFFFFF)
                                else -> preset.primary
                            }
                            val checkTint = if (swatchBase.luminance() > 0.55f) {
                                Color(0xFF09080D)
                            } else {
                                Color.White
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isSelected) tokens.accent.copy(alpha = if (tokens.isDark) 0.14f else 0.10f)
                                            else Color.Transparent
                                        )
                                        .clickable { onSelectTheme(preset) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(swatchBrush)
                                            .border(
                                                1.dp,
                                                if (tokens.isDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.14f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = checkTint,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.textSecondary
                                        )
                                    }
                                }
                                if (idx < ThemePreset.entries.lastIndex) {
                                    androidx.compose.material3.HorizontalDivider(
                                        thickness = 1.dp,
                                        color = tokens.groupedDivider,
                                        modifier = Modifier.padding(start = 52.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // App Icon & Logo Dual Theme Switcher + Haptic Feedback
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SlateLogo(
                            themePreset = uiState.themePreset,
                            size = 24.dp,
                            logoModeOverride = uiState.inAppLogoMode
                        )
                        Text(
                            text = "App Icon & Logo",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }

                    Text(
                        text = "In-App Logo Badge",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.inactivePillBg)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InAppLogoMode.entries.forEach { mode ->
                            val selected = uiState.inAppLogoMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) tokens.activePillBg else Color.Transparent)
                                    .clickable {
                                        SlateHaptics.tick(view)
                                        onSelectInAppLogoMode(mode)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.displayName,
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

                    Text(
                        text = "Home Screen App Icon",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LauncherIconMode.entries.forEach { iconMode ->
                            val selected = uiState.launcherIconMode == iconMode
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) tokens.activePillBg else tokens.inactivePillBg)
                                    .border(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        SlateHaptics.confirm(view)
                                        onSelectLauncherIconMode(iconMode)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (iconMode == LauncherIconMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                    contentDescription = null,
                                    tint = if (selected) tokens.activePillFg else tokens.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = iconMode.displayName,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) tokens.activePillFg else tokens.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Haptic Feedback",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Tactile ticks for dock, pills, and confirmations",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                        Switch(
                            checked = uiState.hapticFeedbackEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    SlateHaptics.setEnabled(true)
                                    SlateHaptics.confirm(view)
                                }
                                onToggleHapticFeedback(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent
                            )
                        )
                    }
                }
            }

            // Academic Calendar & Semester Start Date
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Academic Term & Day Order",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.inactivePillBg)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DayOrderScheduleMode.entries.forEach { schedMode ->
                            val selected = uiState.dayOrderScheduleMode == schedMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) tokens.activePillBg else Color.Transparent)
                                    .clickable {
                                        SlateHaptics.tick(view)
                                        onSelectDayOrderScheduleMode(schedMode)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = schedMode.displayName,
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
                    Text(
                        text = uiState.dayOrderScheduleMode.description,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.accent
                    )
                    Text(
                        text = if (uiState.semesterStartDateIso.isBlank()) {
                            "Anchored to Dec 4, 2026 = DO 2. Classes end Mon Dec 7, 2026 (DO 3). Enter a new Semester Start Date (YYYY-MM-DD) when the next term begins."
                        } else {
                            "New Semester Start Date active: ${uiState.semesterStartDateIso} (Day Order 1). Clear to revert to 1st-Year Dec 7 cutoff."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )

                    OutlinedTextField(
                        value = semStartDraft,
                        onValueChange = { semStartDraft = it },
                        label = { Text("YYYY-MM-DD (e.g. 2027-01-05)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.subtleBorder,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary,
                            focusedLabelColor = tokens.accent,
                            unfocusedLabelColor = tokens.textSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                semStartDraft = ""
                                onSaveSemesterStartDate("")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder)
                        ) {
                            Text("Reset Dec 7", color = tokens.textPrimary)
                        }
                        Button(
                            onClick = { onSaveSemesterStartDate(semStartDraft) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Text("Save Date")
                        }
                    }
                }
            }

            // Class Reminders & Live Ongoing Class Notification
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Notifications & Reminders",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }
                    Text(
                        text = "Schedules 1-hour pre-class alerts, live countdown class bars, attendance diffs, and multi-stage Task & Money deadlines. Skips weekends and holidays automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Class Reminders (1h before)",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Alert 60 min before merged class blocks with room & faculty",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                        Switch(
                            checked = uiState.preClassRemindersEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    SlateHaptics.tick(view)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !ClassNotificationScheduler.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                onTogglePreClassReminders(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent,
                                uncheckedThumbColor = tokens.textSecondary,
                                uncheckedTrackColor = tokens.inactivePillBg
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Live Class Timer Bar",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Silent countdown & progress bar from class start to end",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                        Switch(
                            checked = uiState.ongoingClassNotificationEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    SlateHaptics.tick(view)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !ClassNotificationScheduler.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                onToggleOngoingClassNotification(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent,
                                uncheckedThumbColor = tokens.textSecondary,
                                uncheckedTrackColor = tokens.inactivePillBg
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Attendance Updates",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Alert only when course present or absent hours change",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                        Switch(
                            checked = uiState.attendanceUpdatesEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    SlateHaptics.tick(view)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !ClassNotificationScheduler.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                onToggleAttendanceUpdates(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent,
                                uncheckedThumbColor = tokens.textSecondary,
                                uncheckedTrackColor = tokens.inactivePillBg
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Task & Money Deadlines",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Multi-stage milestone & interval alerts for tasks, bills & splits",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                        Switch(
                            checked = uiState.taskMoneyDeadlinesEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    SlateHaptics.tick(view)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !ClassNotificationScheduler.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                onToggleTaskMoneyDeadlines(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent,
                                uncheckedThumbColor = tokens.textSecondary,
                                uncheckedTrackColor = tokens.inactivePillBg
                            )
                        )
                    }

                    Button(
                        onClick = {
                            SlateHaptics.confirm(view)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !ClassNotificationScheduler.hasNotificationPermission(context)
                            ) {
                                pendingTestAfterPermission = true
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSendTestClassNotification()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.activePillBg,
                            contentColor = tokens.activePillFg
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Send Test Notification (1 min)",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        !ClassNotificationScheduler.canScheduleExactAlarms(context)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder)
                        ) {
                            Text("Allow Exact Class Alarms", color = tokens.textPrimary)
                        }
                    }

                    val notifReady = remember(uiState.showSettingsSheet) {
                        ClassNotificationScheduler.hasNotificationPermission(context)
                    }
                    val exactReady = remember(uiState.showSettingsSheet) {
                        ClassNotificationScheduler.canScheduleExactAlarms(context)
                    }
                    OutlinedButton(
                        onClick = {
                            SlateHaptics.tick(view)
                            onOpenPermissions()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, tokens.cardBorder)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (notifReady && exactReady) {
                                "Permissions (All Ready)"
                            } else {
                                "Permissions (Action Needed)"
                            },
                            color = tokens.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Global Task & Money Reminder Schedule
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Reminder Schedule",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary
                            )
                        }
                        TextButton(
                            onClick = {
                                SlateHaptics.tick(view)
                                onSaveGlobalReminderCadence(ReminderCadenceConfig())
                            }
                        ) {
                            Text(
                                text = "Default",
                                color = tokens.accent,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Text(
                        text = "Applies to Task deadlines, Bills & Friend Splits (unless customized on an item).",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    ReminderCadenceEditor(
                        config = uiState.globalReminderCadence,
                        onConfigChange = { updated ->
                            onSaveGlobalReminderCadence(updated)
                        }
                    )
                }
            }

            // Custom JSON API Base URL (Optional)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Api,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Custom JSON API Base URL",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }
                    Text(
                        text = "Optional: point to an external or local REST API (e.g. The Campus Web JSON endpoint) to fetch attendance, marks, planner, and /mess JSON directly. Leave blank to use sp.srmist.edu.in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )

                    OutlinedTextField(
                        value = customUrlDraft,
                        onValueChange = { customUrlDraft = it },
                        label = { Text("https://api.example.com or http://192.168.1.10:3000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.subtleBorder,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary,
                            focusedLabelColor = tokens.accent,
                            unfocusedLabelColor = tokens.textSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveCustomApiUrl(customUrlDraft) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder)
                        ) {
                            Text("Save URL", color = tokens.textPrimary)
                        }
                        Button(
                            onClick = {
                                onSaveCustomApiUrl(customUrlDraft)
                                onFetchCustomApiNow(customUrlDraft)
                                onDismiss()
                            },
                            enabled = customUrlDraft.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Text("Fetch JSON")
                        }
                    }
                    if (customUrlDraft.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onSaveCustomApiUrl(customUrlDraft)
                                onFetchCustomMessNow(customUrlDraft)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder)
                        ) {
                            Text("Fetch Hostel Mess Menu JSON (/mess)", color = tokens.textPrimary)
                        }
                    }
                }
            }

            // SRM Sync & Offline JSON Import/Export
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Offline Cache & Sync",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        StatusPill(
                            text = if (uiState.snapshot.isSampleData || uiState.snapshot.attendance.isEmpty()) "Guest" else "Synced",
                            tone = if (uiState.snapshot.isSampleData || uiState.snapshot.attendance.isEmpty()) PillTone.BORDERLINE else PillTone.SAFE
                        )
                    }

                    val syncTimeLabel = remember(uiState.snapshot.lastSyncedEpochMs) {
                        if (uiState.snapshot.lastSyncedEpochMs <= 0L) "Never"
                        else SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
                            .format(Date(uiState.snapshot.lastSyncedEpochMs))
                    }
                    Text(
                        text = "Last updated: $syncTimeLabel • Passwords are never saved. Export saves full Slate JSON (Portal, Tasks, Money & Mess).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Background Session Keep-Alive",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Pings sp.srmist.edu.in every ~15m during daytime; pauses on timeout. Android Doze / One UI / OEM battery savers may delay pings unless Slate is set to Unrestricted battery.",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                        Switch(
                            checked = uiState.backgroundKeepAliveEnabled,
                            onCheckedChange = { enabled ->
                                SlateHaptics.tick(view)
                                onToggleBackgroundKeepAlive(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent,
                                uncheckedThumbColor = tokens.textSecondary,
                                uncheckedTrackColor = tokens.inactivePillBg
                            )
                        )
                    }

                    val diag = uiState.sessionDiagnostics
                    val nowMs = System.currentTimeMillis()
                    val sessionAgeText = if (diag.sessionIssuedAtMs <= 0L) {
                        "—"
                    } else {
                        val mins = ((nowMs - diag.sessionIssuedAtMs).coerceAtLeast(0L)) / 60_000L
                        if (mins < 60L) "${mins}m" else "${mins / 60L}h ${mins % 60L}m"
                    }
                    val lastPingText = if (diag.lastPingEpochMs <= 0L) {
                        "—"
                    } else {
                        SimpleDateFormat("hh:mm a", Locale.US).format(Date(diag.lastPingEpochMs))
                    }
                    val outcomeText = diag.lastPingOutcome.ifBlank { "—" }
                    val netText = diag.lastNetworkType.ifBlank { "—" }
                    Text(
                        text = "Session age: $sessionAgeText • Last ping: $lastPingText • Outcome: $outcomeText • Net: $netText",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )

                    Button(
                        onClick = {
                            onDismiss()
                            onOpenSyncDialog()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        )
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sync via Student Portal (sp.srmist.edu.in)")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportJson,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.textPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Full JSON", color = tokens.textPrimary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onImportJson,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.textPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import JSON", color = tokens.textPrimary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            SlateHaptics.heavy(view)
                            showConfirmWipeDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp), tint = SemanticColors.LowRed)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sign Out & Wipe Portal Data",
                            color = SemanticColors.LowRed,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Data & Vault Backup Card (Crash/Update-Proof Persistence)
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Data & Vault Backup",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Auto-saved to Documents/Slate",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent
                            )
                        }
                        if (uiState.lastVaultBackupMs > 0L) {
                            val formattedTime = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                                .format(Date(uiState.lastVaultBackupMs))
                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }

                    Text(
                        text = "Tasks, lists, expenses, friend splits, bill reminders, wallet balances, and Mess Menu mirror atomically to Documents/Slate/slate_vault_backup.json and auto-restore after reinstalls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onBackupVaultNow,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.accent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup Now", color = tokens.textPrimary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onRestoreFromVault,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.RestorePage, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.textPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Vault", color = tokens.textPrimary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Independent Module Data Reset Card
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Module Data Reset",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Independently clear Money or Tasks records without affecting your Academic data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                SlateHaptics.heavy(view)
                                showConfirmResetMoneyDialog = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Reset Money Data",
                                color = SemanticColors.LowRed,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                SlateHaptics.heavy(view)
                                showConfirmResetTasksDialog = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Reset Tasks Data",
                                color = SemanticColors.LowRed,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            SlateDisclaimerCaption(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp)
            )
        }
    }

    if (showConfirmWipeDialog) {
        Dialog(
            onDismissRequest = { showConfirmWipeDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            OpaqueDialogContainer(onDismiss = { showConfirmWipeDialog = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Sign Out & Wipe Portal Data?",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Clears saved SRM cookies, credentials, attendance, marks, and timetable from this device while preserving your Tasks, Money splits, and Mess edits.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showConfirmWipeDialog = false }) {
                            Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                SlateHaptics.heavy(view)
                                showConfirmWipeDialog = false
                                onSignOutAndWipe()
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SemanticColors.LowRed,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Sign Out", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (showConfirmResetMoneyDialog) {
        Dialog(
            onDismissRequest = { showConfirmResetMoneyDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            OpaqueDialogContainer(onDismiss = { showConfirmResetMoneyDialog = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Reset Money Data?",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Clears all expenses, friend splits, budgets, bill reminders, and wallet balances. Your Academic and Tasks data will not be affected.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showConfirmResetMoneyDialog = false }) {
                            Text("Cancel", color = tokens.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                SlateHaptics.heavy(view)
                                showConfirmResetMoneyDialog = false
                                onResetMoneyData()
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SemanticColors.LowRed,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Reset Money")
                        }
                    }
                }
            }
        }
    }

    if (showConfirmResetTasksDialog) {
        Dialog(
            onDismissRequest = { showConfirmResetTasksDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            OpaqueDialogContainer(onDismiss = { showConfirmResetTasksDialog = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Reset Tasks Data?",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Clears all tasks, custom lists, subtasks, and task reminders. Your Academic and Money data will not be affected.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showConfirmResetTasksDialog = false }) {
                            Text("Cancel", color = tokens.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                SlateHaptics.heavy(view)
                                showConfirmResetTasksDialog = false
                                onResetTasksData()
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SemanticColors.LowRed,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Reset Tasks")
                        }
                    }
                }
            }
        }
    }
}
