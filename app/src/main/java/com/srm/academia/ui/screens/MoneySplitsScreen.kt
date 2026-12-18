/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.KospixCurrencyText
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.ui.viewmodel.FriendSplitSummary
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.ui.viewmodel.MoneyUiState
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun MoneySplitsScreen(
    uiState: MoneyUiState,
    themePreset: ThemePreset,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onOpenAddSplit: (existing: SplitItem?, prefillFriend: String?) -> Unit,
    onRequestSettleFriend: (FriendSplitSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val today = remember { LocalDate.now() }
    val expandedFriends = remember { mutableStateMapOf<String, Boolean>() }
    var showSettledHistory by remember { mutableStateOf(false) }

    val unsettledSplits = remember(uiState.splits) { uiState.splits.filterNot { it.isSettled } }
    val settledSplits = remember(uiState.splits) {
        uiState.splits.filter { it.isSettled }.sortedByDescending { it.settledAt ?: it.createdAt }
    }

    // Group unsettled splits case-insensitively by normalized friend name
    val friendSummaries = remember(unsettledSplits) {
        unsettledSplits
            .groupBy { it.friendName.trim().lowercase() }
            .map { (normalizedKey, group) ->
                val sortedItems = group.sortedByDescending { it.createdAt }
                val bestDisplayName = sortedItems
                    .map { it.friendName.trim() }
                    .firstOrNull { name -> name.firstOrNull()?.isUpperCase() == true }
                    ?: sortedItems.first().friendName.trim()
                val net = sortedItems.sumOf { item ->
                    if (item.direction == SplitDirection.OWED_TO_ME) item.amount else -item.amount
                }
                FriendSplitSummary(
                    normalizedKey = normalizedKey,
                    displayName = bestDisplayName,
                    items = sortedItems,
                    netBalance = net
                )
            }
            .sortedByDescending { abs(it.netBalance) }
    }

    val totalOwedToMe = remember(unsettledSplits) {
        unsettledSplits.filter { it.direction == SplitDirection.OWED_TO_ME }.sumOf { it.amount }
    }
    val totalIOwe = remember(unsettledSplits) {
        unsettledSplits.filter { it.direction == SplitDirection.I_OWE }.sumOf { it.amount }
    }

    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current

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
        // Header
        item {
            SlateScreenHeader(
                title = "Friend Splits",
                subtitle = "${friendSummaries.size} active friends • Tap to manage IOUs",
                themePreset = themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Add,
                    primaryContentDescription = "Add Split",
                    onPrimaryClick = { onOpenAddSplit(null, null) },
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // 2-Up Tonal KPI Strip: Owed to You | You Owe
        item {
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
                            text = "Owed to You",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onBentoMint.copy(alpha = 0.74f)
                        )
                        KospixCurrencyText(
                            amountText = MoneyFormatters.formatInr(totalOwedToMe),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxFontSp = 20f,
                            minFontSp = 13f,
                            color = tokens.onBentoMint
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
                            text = "You Owe",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onBentoWarm.copy(alpha = 0.74f)
                        )
                        KospixCurrencyText(
                            amountText = MoneyFormatters.formatInr(totalIOwe),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxFontSp = 20f,
                            minFontSp = 13f,
                            color = tokens.onBentoWarm
                        )
                    }
                }
            }
        }

        if (friendSummaries.isEmpty()) {
            item {
                com.srm.academia.ui.components.SlateEmptyStateCard(
                    icon = Icons.Rounded.Group,
                    title = "All settled up",
                    subtitle = "Tap + above to split a canteen bill or add an IOU."
                )
            }
        } else {
            items(friendSummaries, key = { it.normalizedKey }) { summary ->
                val isExpanded = expandedFriends[summary.normalizedKey] == true
                val netLabel = when {
                    summary.netBalance > 0.005 -> "Owes you ${MoneyFormatters.formatInr(summary.netBalance)}"
                    summary.netBalance < -0.005 -> "You owe ${MoneyFormatters.formatInr(-summary.netBalance)}"
                    else -> "Balanced ₹0"
                }
                val netTone = when {
                    summary.netBalance > 0.005 -> PillTone.SAFE
                    summary.netBalance < -0.005 -> PillTone.LOW
                    else -> PillTone.NEUTRAL
                }

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                    onClick = { expandedFriends[summary.normalizedKey] = !isExpanded }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = 0.78f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(tokens.inactivePillBg)
                                    .border(1.dp, tokens.accent.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = summary.displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${summary.items.size} open ${if (summary.items.size == 1) "entry" else "entries"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(text = netLabel, tone = netTone)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(color = tokens.subtleBorder)

                                summary.items.forEach { item ->
                                    val isOwedToMe = item.direction == SplitDirection.OWED_TO_ME
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.listPillSurface)
                                            .clickable { onOpenAddSplit(item, null) }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.description,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append(MoneyFormatters.formatRelativeDate(item.createdAt, today))
                                                    item.dueDateMillis?.let { due ->
                                                        append(" • Due ")
                                                        append(MoneyFormatters.formatRelativeDate(due, today))
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.textMuted
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = (if (isOwedToMe) "+" else "-") + MoneyFormatters.formatInr(item.amount),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isOwedToMe) {
                                                if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
                                            } else {
                                                if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                                            }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            SlateHaptics.tick(view)
                                            onOpenAddSplit(null, summary.displayName)
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, tokens.cardBorder)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add Split", color = tokens.textPrimary, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            SlateHaptics.confirm(view)
                                            onRequestSettleFriend(summary)
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.activePillBg,
                                            contentColor = tokens.activePillFg
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Settle Up", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Settled History Section
        if (settledSplits.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showSettledHistory = !showSettledHistory }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Settled History (${settledSplits.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textSecondary
                    )
                    Icon(
                        imageVector = if (showSettledHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = tokens.textSecondary
                    )
                }
            }

            if (showSettledHistory) {
                item(key = "settled_group") {
                    com.srm.academia.ui.components.GroupedListContainer {
                        settledSplits.forEachIndexed { idx, settled ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenAddSplit(settled, null) }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${settled.friendName} • ${settled.description}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Settled • ${MoneyFormatters.formatRelativeDate(settled.settledAt ?: settled.createdAt, today)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.textMuted
                                        )
                                    }
                                    Text(
                                        text = MoneyFormatters.formatInr(settled.amount),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = tokens.textMuted
                                    )
                                }
                                if (idx < settledSplits.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = tokens.groupedDivider,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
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
