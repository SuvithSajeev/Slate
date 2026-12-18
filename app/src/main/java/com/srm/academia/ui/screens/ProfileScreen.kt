/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateBadgeAvatar
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.SlateTopBarTitle
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.theme.ThemePreset

@Composable
fun ProfileScreen(
    profile: StudentProfile,
    isSampleData: Boolean,
    themePreset: ThemePreset = ThemePreset.ROYAL_VIOLET,
    attendancePct: Double = 0.0,
    projectedSgpa: Double = 0.0,
    coursesCount: Int = 0,
    onBack: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onLogoClick: () -> Unit = {},
    onLogOut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current
    val view = LocalView.current
    var showLogOutDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = layout.screenHorizontalPadding,
            end = layout.screenHorizontalPadding,
            top = 8.dp,
            bottom = dockClearance
        ),
        verticalArrangement = Arrangement.spacedBy(layout.sectionGap)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircleGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = {
                        SlateHaptics.tick(view)
                        onBack()
                    },
                    size = 36.dp,
                    iconSize = 17.dp
                )
                SlateTopBarTitle(
                    title = "Student Profile",
                    color = tokens.textPrimary,
                    maxFontSp = 18f,
                    minFontSp = 13f,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SlateTopBarActions(
                        primaryIcon = Icons.Rounded.Sync,
                        primaryContentDescription = "Sync Profile",
                        onPrimaryClick = onOpenSync,
                        onOpenSettings = onOpenSettings,
                        onNavigateHome = onNavigateHome
                    )
                }
            }
        }

        // Reference-Style Identity Header directly on canvas (no outer box wrapper)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SlateBadgeAvatar(
                    themePreset = themePreset,
                    onClick = {
                        SlateHaptics.tick(view)
                        onLogoClick()
                    },
                    size = 72.dp,
                    logoSize = 34.dp,
                    contentDescription = "Slate Identity"
                )

                Spacer(modifier = Modifier.height(10.dp))
                SlateTopBarTitle(
                    title = profile.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.textPrimary,
                    maxFontSp = 20f,
                    minFontSp = 14f
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = profile.registerNumber,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.accent
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        text = if (isSampleData) "Guest Mode" else profile.semester.ifBlank { "1st Year" },
                        tone = PillTone.ACCENT
                    )
                    StatusPill(
                        text = if (isSampleData) "Not Signed In" else "Verified Portal",
                        tone = if (isSampleData) PillTone.BORDERLINE else PillTone.SAFE,
                        leadingDot = true
                    )
                }
            }
        }

        // Reference-Style 3-Up Tonal Stat Strip
        item {
            val attText = if (attendancePct > 0.0) {
                String.format(java.util.Locale.US, "%.1f%%", attendancePct)
            } else {
                "--"
            }
            val sgpaText = if (projectedSgpa > 0.0) {
                String.format(java.util.Locale.US, "%.2f", projectedSgpa)
            } else {
                "--"
            }
            val coursesText = if (coursesCount > 0) "$coursesCount" else "--"

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(layout.itemGap)
            ) {
                com.srm.academia.ui.components.BentoTile(
                    modifier = Modifier.weight(1f),
                    containerColor = tokens.bentoMintContainer,
                    contentColor = tokens.onBentoMint,
                    borderColor = tokens.bentoMintBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Attendance",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.onBentoMint.copy(alpha = 0.74f),
                            maxLines = 1
                        )
                        Text(
                            text = attText,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.onBentoMint,
                            maxLines = 1
                        )
                    }
                }
                com.srm.academia.ui.components.BentoTile(
                    modifier = Modifier.weight(1f),
                    containerColor = tokens.bentoInfoContainer,
                    contentColor = tokens.onBentoInfo,
                    borderColor = tokens.bentoInfoBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Est. SGPA",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.onBentoInfo.copy(alpha = 0.74f),
                            maxLines = 1
                        )
                        Text(
                            text = sgpaText,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.onBentoInfo,
                            maxLines = 1
                        )
                    }
                }
                com.srm.academia.ui.components.BentoTile(
                    modifier = Modifier.weight(1f),
                    containerColor = tokens.bentoWarmContainer,
                    contentColor = tokens.onBentoWarm,
                    borderColor = tokens.bentoWarmBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Courses",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.onBentoWarm.copy(alpha = 0.74f),
                            maxLines = 1
                        )
                        Text(
                            text = coursesText,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.onBentoWarm,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Academic Details Card
        item {
            ProfileSectionCard(
                title = "Academic Information",
                rows = listOf(
                    ProfileField(
                        icon = Icons.Rounded.AccountBalance,
                        label = "Institution Name",
                        value = profile.institutionName.ifBlank { "SRM Institute of Science and Technology" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.School,
                        label = "Degree / Branch",
                        value = listOf(profile.program, profile.department)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                            .ifBlank { "—" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.Badge,
                        label = "Class & Section",
                        value = profile.classSection.ifBlank { profile.batch.ifBlank { "—" } }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.School,
                        label = "Semester",
                        value = profile.semester.ifBlank { "—" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.SupervisorAccount,
                        label = "Faculty Advisor",
                        value = profile.facultyAdvisor.ifBlank { "—" }
                    )
                )
            )
        }

        // Personal & Contact Info Card
        item {
            ProfileSectionCard(
                title = "Personal & Contact",
                rows = listOf(
                    ProfileField(
                        icon = Icons.Rounded.Person,
                        label = "Gender",
                        value = profile.gender.ifBlank { "—" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.Cake,
                        label = "Date of Birth",
                        value = profile.dateOfBirth.ifBlank { "—" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.Email,
                        label = "Email",
                        value = profile.email.ifBlank { "—" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.Call,
                        label = "Phone Number",
                        value = profile.phoneNumber.ifBlank { "—" }
                    )
                )
            )
        }

        // Parent / Guardian Info Card
        item {
            ProfileSectionCard(
                title = "Parent / Guardian Info",
                rows = listOf(
                    ProfileField(
                        icon = Icons.Rounded.FamilyRestroom,
                        label = "Parent / Guardian Name",
                        value = profile.parentName.ifBlank { "—" }
                    ),
                    ProfileField(
                        icon = Icons.Rounded.Call,
                        label = "Parent / Guardian Contact",
                        value = profile.parentPhone.ifBlank { "—" }
                    )
                )
            )
        }

        item(key = "disclaimer_caption") {
            SlateDisclaimerCaption(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp)
            )
        }

        item(key = "profile_logout_button") {
            OutlinedButton(
                onClick = {
                    SlateHaptics.heavy(view)
                    showLogOutDialog = true
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = SemanticColors.LowRed
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Log Out",
                    color = SemanticColors.LowRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showLogOutDialog) {
        Dialog(
            onDismissRequest = { showLogOutDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            OpaqueDialogContainer(onDismiss = { showLogOutDialog = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Log Out?",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Log out and clear academic data? Your Money and Tasks data will be preserved.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showLogOutDialog = false }) {
                            Text("Cancel", color = tokens.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                SlateHaptics.heavy(view)
                                showLogOutDialog = false
                                onLogOut()
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SemanticColors.LowRed,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Log Out")
                        }
                    }
                }
            }
        }
    }
}

private data class ProfileField(
    val icon: ImageVector,
    val label: String,
    val value: String
)

@Composable
private fun ProfileSectionCard(
    title: String,
    rows: List<ProfileField>
) {
    val tokens = LocalSrmTokens.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = KospixDisplayFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = tokens.textPrimary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        com.srm.academia.ui.components.GroupedListContainer {
            rows.forEachIndexed { index, field ->
                com.srm.academia.ui.components.GroupedListRow(
                    title = field.value,
                    subtitle = field.label,
                    leadingIcon = field.icon,
                    leadingTint = tokens.accent,
                    showDivider = index < rows.lastIndex,
                    showChevron = false
                )
            }
        }
    }
}
