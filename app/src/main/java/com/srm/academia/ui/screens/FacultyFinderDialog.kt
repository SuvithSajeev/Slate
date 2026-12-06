/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.srm.academia.domain.FacultyProfile
import com.srm.academia.domain.FacultyUiState
import com.srm.academia.domain.PortalUrlSecurity
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateMorphLoader
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import kotlinx.coroutines.delay

@Composable
fun FacultyFinderDialog(
    facultyUiState: FacultyUiState,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    onRetryDirectoryLoad: () -> Unit,
    onSelectFaculty: (FacultyProfile) -> Unit,
    onClearSelectedFaculty: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current

    var copiedNotice by remember { mutableStateOf(false) }

    val selectedFaculty = facultyUiState.selectedFaculty
    val displayedResults = facultyUiState.results
    val isBusy = facultyUiState.isLoadingDirectory

    LaunchedEffect(copiedNotice) {
        if (copiedNotice) {
            delay(1800)
            copiedNotice = false
        }
    }

    val fieldFill = if (tokens.isDark) OpaqueModalTokens.DarkFieldFill else OpaqueModalTokens.LightFieldFill
    val cardBorder = if (tokens.isDark) OpaqueModalTokens.DarkBorder else OpaqueModalTokens.LightBorder

    Dialog(
        onDismissRequest = {
            if (selectedFaculty != null) {
                onClearSelectedFaculty()
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        OpaqueDialogContainer(
            onDismiss = {
                if (selectedFaculty != null) {
                    onClearSelectedFaculty()
                } else {
                    onDismiss()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .imePadding(),
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (selectedFaculty != null) {
                            CircleGlassIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to search",
                                onClick = {
                                    SlateHaptics.tick(view)
                                    onClearSelectedFaculty()
                                },
                                size = 34.dp,
                                iconSize = 16.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonSearch,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedFaculty != null) "Faculty Details" else "SRM Faculty Finder",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${facultyUiState.enrolledCount} Your Course")
                                    when {
                                        facultyUiState.directoryCount > 0 ->
                                            append(" • ${facultyUiState.directoryCount} Directory")
                                        isBusy ->
                                            append(" • Loading directory...")
                                        else ->
                                            append(" • SRMIST Directory")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    CircleGlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close Faculty Finder",
                        onClick = {
                            SlateHaptics.tick(view)
                            onDismiss()
                        },
                        size = 34.dp,
                        iconSize = 16.dp
                    )
                }

                if (selectedFaculty == null) {
                    // Search Bar with non-jumping subtle inline SlateMorphLoader
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(
                                text = "Search name, dept, cabin, or course",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                if (isBusy) {
                                    SlateMorphLoader(size = 18.dp, showSoftGlow = false)
                                }
                                if (searchQuery.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = tokens.textMuted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable {
                                                SlateHaptics.tick(view)
                                                onQueryChange("")
                                            }
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(OpaqueModalTokens.FieldCornerRadius),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = fieldFill,
                            unfocusedContainerColor = fieldFill,
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = cardBorder,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (facultyUiState.directoryLoadError != null && !isBusy) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(fieldFill)
                                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    SlateHaptics.tick(view)
                                    onRetryDirectoryLoad()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (facultyUiState.enrolledCount > 0) {
                                    "Offline or directory unreachable • Showing saved faculty"
                                } else {
                                    "Offline or directory unreachable"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.accent,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else if (isBusy && displayedResults.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(fieldFill)
                                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SlateMorphLoader(size = 14.dp, showSoftGlow = false)
                            Text(
                                text = "Loading full SRMIST faculty directory...",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (displayedResults.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(fieldFill)
                                .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBusy) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SlateMorphLoader(size = 36.dp)
                                    Text(
                                        text = "Loading SRMIST faculty directory...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (searchQuery.isBlank()) "No Faculty Loaded Yet" else "No matching faculty found",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = if (searchQuery.isBlank()) {
                                            "Tap Retry to load the SRMIST directory or sync SRM Academia for Your Course professors & FA."
                                        } else {
                                            "Try searching by name, department, designation, cabin, or course."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(min = 120.dp, max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = displayedResults,
                                key = { "${it.source}_${it.normalizedKey}" }
                            ) { fac ->
                                FacultyResultCard(
                                    faculty = fac,
                                    fieldFill = fieldFill,
                                    cardBorder = cardBorder,
                                    onClick = {
                                        SlateHaptics.click(view)
                                        onSelectFaculty(fac)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    FacultyDetailCard(
                        fac = selectedFaculty,
                        isLoadingDetails = facultyUiState.isLoadingDetails,
                        copiedNotice = copiedNotice,
                        fieldFill = fieldFill,
                        cardBorder = cardBorder,
                        onCopyEmail = { email ->
                            SlateHaptics.confirm(view)
                            clipboard.setText(AnnotatedString(email))
                            copiedNotice = true
                        },
                        onOpenProfile = { profileUrl ->
                            SlateHaptics.click(view)
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(profileUrl))
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }

                SlateDisclaimerCaption(
                    modifier = Modifier.fillMaxWidth(),
                    fontSizeSp = 10f,
                    lineHeightSp = 14f
                )
            }
        }
    }
}

@Composable
private fun FacultyResultCard(
    faculty: FacultyProfile,
    fieldFill: androidx.compose.ui.graphics.Color,
    cardBorder: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = fieldFill,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = faculty.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val primaryMeta = buildList {
                    if (faculty.courseContext.isNotBlank()) add(faculty.courseContext)
                    if (faculty.slot.isNotBlank()) add("Slot ${faculty.slot}")
                    if (faculty.room.isNotBlank()) add(faculty.room)
                }.joinToString(" • ")

                val secondaryMeta = listOf(faculty.designation, faculty.department)
                    .filter { it.isNotBlank() && !it.equals("Course Faculty", ignoreCase = true) }
                    .joinToString(" • ")

                val subLine = primaryMeta.ifBlank { secondaryMeta }.ifBlank { faculty.campusCabin }
                if (subLine.isNotBlank()) {
                    Text(
                        text = subLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (primaryMeta.isNotBlank() && secondaryMeta.isNotBlank()) {
                    Text(
                        text = secondaryMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(
                text = if (faculty.isYourCourse) FacultyProfile.SOURCE_YOUR_COURSE else "Directory",
                tone = if (faculty.isYourCourse) PillTone.ACCENT else PillTone.NEUTRAL
            )
        }
    }
}

@Composable
private fun FacultyDetailCard(
    fac: FacultyProfile,
    isLoadingDetails: Boolean,
    copiedNotice: Boolean,
    fieldFill: androidx.compose.ui.graphics.Color,
    cardBorder: androidx.compose.ui.graphics.Color,
    onCopyEmail: (String) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fieldFill)
            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = fac.name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                text = if (fac.isYourCourse) FacultyProfile.SOURCE_YOUR_COURSE else "SRMIST",
                tone = if (fac.isYourCourse) PillTone.ACCENT else PillTone.NEUTRAL
            )
        }

        if (isLoadingDetails) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SlateMorphLoader(size = 18.dp, showSoftGlow = false)
                Text(
                    text = "Fetching official SRMIST profile...",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }

        if (fac.designation.isNotBlank()) {
            Text(
                text = fac.designation,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = tokens.accent
            )
        }
        if (fac.department.isNotBlank()) {
            FacultyMetaRow(icon = Icons.Rounded.School, label = fac.department)
        }
        if (fac.courseContext.isNotBlank()) {
            FacultyMetaRow(icon = Icons.Rounded.School, label = "Teaching: ${fac.courseContext}")
        }
        if (fac.slot.isNotBlank() || fac.room.isNotBlank()) {
            val slotRoom = listOfNotNull(
                fac.slot.takeIf { it.isNotBlank() }?.let { "Slot $it" },
                fac.room.takeIf { it.isNotBlank() }?.let { "Room $it" }
            ).joinToString(" • ")
            FacultyMetaRow(icon = Icons.Rounded.Schedule, label = slotRoom)
        }
        if (fac.campusCabin.isNotBlank()) {
            FacultyMetaRow(icon = Icons.Rounded.LocationOn, label = fac.campusCabin)
        }
        if (fac.email.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.accent.copy(alpha = 0.10f))
                    .clickable { onCopyEmail(fac.email) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = fac.email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Email", tint = tokens.accent, modifier = Modifier.size(14.dp))
                    Text(
                        text = if (copiedNotice) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        if (fac.phone.isNotBlank()) {
            FacultyMetaRow(icon = Icons.Rounded.Phone, label = fac.phone)
        }

        if (fac.profileUrl.isNotBlank() && PortalUrlSecurity.isTrustedDirectoryUrl(fac.profileUrl)) {
            Button(
                onClick = { onOpenProfile(fac.profileUrl) },
                shape = RoundedCornerShape(50),
                contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Open Official SRMIST Profile",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FacultyMetaRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    val tokens = LocalSrmTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary
        )
    }
}
