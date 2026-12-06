/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.srm.academia.data.model.AppModule
import com.srm.academia.data.model.AppTab
import com.srm.academia.data.model.MoneyTab
import com.srm.academia.data.model.TasksTab
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import kotlinx.coroutines.delay

object DockLayoutPolicy {
    fun isCompactPillModule(module: AppModule): Boolean =
        module == AppModule.TASKS || module == AppModule.MONEY
}

private fun AppTab.icon(): ImageVector = when (this) {
    AppTab.DASHBOARD -> Icons.Rounded.Home
    AppTab.ATTENDANCE -> Icons.Rounded.BarChart
    AppTab.PLANNER -> Icons.Rounded.CalendarMonth
    AppTab.MARKS -> Icons.Rounded.School
    AppTab.MESS_MENU -> Icons.Rounded.Restaurant
}

private fun AppTab.dockLabel(): String = when (this) {
    AppTab.DASHBOARD -> "Overview"
    AppTab.ATTENDANCE -> "Attendance"
    AppTab.PLANNER -> "Calendar"
    AppTab.MARKS -> "Marks"
    AppTab.MESS_MENU -> "Mess Menu"
}

private fun MoneyTab.icon(): ImageVector = when (this) {
    MoneyTab.OVERVIEW -> Icons.Rounded.AccountBalanceWallet
    MoneyTab.LEDGER -> Icons.Rounded.ReceiptLong
    MoneyTab.SPLITS -> Icons.Rounded.Group
}

private fun TasksTab.icon(): ImageVector = when (this) {
    TasksTab.MY_TASKS -> Icons.Rounded.CheckCircle
    TasksTab.STARRED -> Icons.Rounded.Star
    TasksTab.UPCOMING -> Icons.Rounded.EventAvailable
}

@Composable
private fun FrostedDockSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    borderBrush: Brush? = null,
    borderColor: Color? = null,
    fillColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalSrmTokens.current
    val effectiveFill = fillColor ?: tokens.navPillBackground
    val effectiveBorderBrush = borderBrush ?: Brush.verticalGradient(
        colors = listOf(
            borderColor ?: tokens.cardBorder,
            borderColor ?: tokens.subtleBorder
        )
    )
    Box(
        modifier = modifier
            .shadow(
                elevation = if (tokens.isDark) 18.dp else 12.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (tokens.isDark) 0.45f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (tokens.isDark) 0.45f else 0.08f),
                clip = false
            )
            .clip(shape)
            .border(1.dp, effectiveBorderBrush, shape)
    ) {
        // Frosted liquid glass layer blurred on Android 12+ behind crisp foreground icons
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(effectiveFill)
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(20.dp)
                    } else {
                        Modifier
                    }
                )
        )
        content()
    }
}

@Composable
fun FloatingPillNavBar(
    activeModule: AppModule,
    activePortalTab: AppTab,
    activeMoneyTab: MoneyTab,
    activeTasksTab: TasksTab,
    isModuleMenuOpen: Boolean,
    onSelectPortalTab: (AppTab) -> Unit,
    onSelectMoneyTab: (MoneyTab) -> Unit,
    onSelectTasksTab: (TasksTab) -> Unit,
    onToggleModuleMenu: () -> Unit,
    onSelectModule: (AppModule) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val isCompactModule = DockLayoutPolicy.isCompactPillModule(activeModule)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 14.dp),
        horizontalAlignment = Alignment.End
    ) {
        // Staggered vertical stack of 62.dp logo-only circular module switcher buttons
        AnimatedVisibility(
            visible = isModuleMenuOpen,
            enter = fadeIn(animationSpec = tween(180)) +
                scaleIn(
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                    initialScale = 0.55f
                ) +
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it / 2 }
                ),
            exit = fadeOut(animationSpec = tween(150)) +
                scaleOut(animationSpec = tween(140), targetScale = 0.65f) +
                slideOutVertically(
                    animationSpec = tween(160),
                    targetOffsetY = { it / 2 }
                )
        ) {
            LaunchedEffect(isModuleMenuOpen) {
                if (isModuleMenuOpen) {
                    SlateHaptics.tick(view)
                }
            }
            Column(
                modifier = Modifier.padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.End
            ) {
                StaggeredModuleCircle(
                    staggerDelayMs = 90L,
                    icon = Icons.Rounded.TaskAlt,
                    contentDescription = "Tasks & Reminders",
                    isActive = activeModule == AppModule.TASKS,
                    onClick = {
                        SlateHaptics.tick(view)
                        onSelectModule(AppModule.TASKS)
                    }
                )
                StaggeredModuleCircle(
                    staggerDelayMs = 45L,
                    icon = Icons.Rounded.CurrencyRupee,
                    contentDescription = "Money & Splits",
                    isActive = activeModule == AppModule.MONEY,
                    onClick = {
                        SlateHaptics.tick(view)
                        onSelectModule(AppModule.MONEY)
                    }
                )
                StaggeredModuleCircle(
                    staggerDelayMs = 0L,
                    icon = Icons.Rounded.School,
                    contentDescription = "Student Portal",
                    isActive = activeModule == AppModule.PORTAL,
                    onClick = {
                        SlateHaptics.tick(view)
                        onSelectModule(AppModule.PORTAL)
                    }
                )
            }
        }

        // Split Dock: Full-width for 5-tab Portal; Tight Left-Aligned wrapContentWidth for 3-tab Tasks/Money
        // Right 62.dp circular 4-square mode switcher stays fixed on the right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedDockSurface(
                shape = RoundedCornerShape(50),
                borderColor = tokens.navDockBorder,
                modifier = if (isCompactModule) {
                    Modifier
                        .wrapContentWidth(Alignment.Start)
                        .height(62.dp)
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                } else {
                    Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                        .height(62.dp)
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                }
            ) {
                Row(
                    modifier = if (isCompactModule) {
                        Modifier
                            .height(62.dp)
                            .padding(horizontal = 10.dp)
                    } else {
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp)
                    },
                    horizontalArrangement = if (isCompactModule) {
                        Arrangement.spacedBy(8.dp)
                    } else {
                        Arrangement.SpaceEvenly
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (activeModule) {
                        AppModule.PORTAL -> {
                            AppTab.entries.forEach { tab ->
                                DockTabIconButton(
                                    icon = tab.icon(),
                                    contentDescription = tab.dockLabel(),
                                    isSelected = tab == activePortalTab,
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        onSelectPortalTab(tab)
                                    }
                                )
                            }
                        }
                        AppModule.MONEY -> {
                            MoneyTab.entries.forEach { tab ->
                                DockTabIconButton(
                                    icon = tab.icon(),
                                    contentDescription = tab.label,
                                    isSelected = tab == activeMoneyTab,
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        onSelectMoneyTab(tab)
                                    }
                                )
                            }
                        }
                        AppModule.TASKS -> {
                            TasksTab.entries.forEach { tab ->
                                DockTabIconButton(
                                    icon = tab.icon(),
                                    contentDescription = tab.label,
                                    isSelected = tab == activeTasksTab,
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        onSelectTasksTab(tab)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (isCompactModule) {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Right Detached 62.dp Circular Module Switcher Button
            val switcherInteraction = remember { MutableInteractionSource() }
            FrostedDockSurface(
                shape = CircleShape,
                modifier = Modifier
                    .bouncyPress(enabled = true)
                    .size(62.dp)
                    .clickable(
                        interactionSource = switcherInteraction,
                        indication = null,
                        onClick = onToggleModuleMenu
                    ),
                borderColor = if (isModuleMenuOpen) tokens.accent.copy(alpha = 0.65f) else tokens.navDockBorder
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = if (isModuleMenuOpen) "Close Modes Menu" else "Switch Mode",
                        tint = if (isModuleMenuOpen) tokens.accent else tokens.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabIconButton(
    icon: ImageVector,
    contentDescription: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val itemTint by animateColorAsState(
        targetValue = if (isSelected) tokens.accent else tokens.navInactiveTint,
        animationSpec = tween(180),
        label = "dockTint"
    )
    val backdropColor by animateColorAsState(
        targetValue = if (isSelected) {
            tokens.accent.copy(alpha = 0.22f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(180),
        label = "dockBackdrop"
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dockScale"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .bouncyPress(enabled = true)
            .size(44.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(backdropColor)
            .then(
                if (isSelected) {
                    Modifier.border(
                        1.dp,
                        tokens.accent.copy(alpha = 0.42f),
                        CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = itemTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun StaggeredModuleCircle(
    staggerDelayMs: Long,
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val slideProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (staggerDelayMs > 0L) delay(staggerDelayMs)
        slideProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val specularBrush = if (isActive) {
        Brush.verticalGradient(
            colors = listOf(
                tokens.accent.copy(alpha = 0.75f),
                tokens.accent.copy(alpha = 0.35f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                tokens.cardBorder,
                tokens.subtleBorder
            )
        )
    }

    val circleInteraction = remember { MutableInteractionSource() }
    FrostedDockSurface(
        shape = CircleShape,
        borderBrush = specularBrush,
        modifier = Modifier
            .bouncyPress(enabled = true)
            .size(62.dp)
            .graphicsLayer {
                alpha = slideProgress.value.coerceIn(0f, 1f)
                translationY = (1f - slideProgress.value) * 32.dp.toPx()
            }
            .clickable(
                interactionSource = circleInteraction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isActive) Modifier.background(tokens.accent.copy(alpha = 0.16f))
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) tokens.accent else tokens.textPrimary,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
