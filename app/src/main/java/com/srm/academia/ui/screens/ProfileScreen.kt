/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateBadgeAvatar
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.ThemePreset

@Composable
fun ProfileScreen(
    profile: StudentProfile,
    isSampleData: Boolean,
    themePreset: ThemePreset = ThemePreset.ROYAL_VIOLET,
    onBack: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onLogoClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    size = 38.dp,
                    iconSize = 18.dp
                )
                Text(
                    text = "Student Profile",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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

        // Hero Identity Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                hasAmbientGlow = true,
                glowOffsetFactor = Offset(0.5f, 0.1f)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SlateBadgeAvatar(
                        themePreset = themePreset,
                        onClick = {
                            SlateHaptics.tick(view)
                            onLogoClick()
                        },
                        size = 74.dp,
                        logoSize = 36.dp,
                        contentDescription = "Slate Identity"
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = profile.registerNumber,
                        style = MaterialTheme.typography.titleMedium,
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
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))
            rows.forEachIndexed { index, field ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = field.icon,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = field.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                        Text(
                            text = field.value,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                    }
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                }
            }
        }
    }
}
