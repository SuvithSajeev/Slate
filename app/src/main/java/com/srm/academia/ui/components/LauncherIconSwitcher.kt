/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.srm.academia.BuildConfig
import com.srm.academia.R
import kotlinx.serialization.Serializable

@Serializable
enum class InAppLogoMode(val displayName: String, val subtitle: String) {
    AUTO("Auto", "Follows Light / Dark mode"),
    LIGHT_BADGE("Black on White", "Crisp black S on white badge"),
    DARK_BADGE("White on Black", "Crisp white S on black badge")
}

@Serializable
enum class LauncherIconMode(val displayName: String, val aliasSuffix: String) {
    DARK("Dark Icon", "com.srm.academia.LauncherDarkAlias"),
    LIGHT("Light Icon", "com.srm.academia.LauncherLightAlias")
}

@Serializable
enum class DayOrderScheduleMode(val displayName: String, val description: String) {
    FIRST_YEAR_DEC4(
        "1st Year Sem 1",
        "Dec 4 = DO2 • Dec 7 = DO3 Last Day • Dec 8+ = Classes Ended"
    ),
    STANDARD_MANUAL(
        "Standard / Manual",
        "Follows configured Semester Start Date without 1st-year cutoff"
    )
}

object SlateLogoResolver {

    /**
     * Pure-Kotlin resolver returning whether the white-badge-with-black-S drawable should be used
     * given [mode] and active theme darkness [isDarkMode].
     */
    fun shouldUseLightBadge(mode: InAppLogoMode, isDarkMode: Boolean): Boolean = when (mode) {
        InAppLogoMode.AUTO -> !isDarkMode
        InAppLogoMode.LIGHT_BADGE -> true
        InAppLogoMode.DARK_BADGE -> false
    }

    fun resolveLogoDrawableRes(mode: InAppLogoMode, isDarkMode: Boolean): Int =
        if (shouldUseLightBadge(mode, isDarkMode)) {
            R.drawable.ic_slate_logo_light
        } else {
            R.drawable.ic_slate_logo_dark
        }
}

object LauncherIconSwitcher {

    fun switchLauncherIcon(context: Context, mode: LauncherIconMode): Boolean {
        return runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val pkg = appContext.packageName.ifBlank { BuildConfig.APPLICATION_ID }
            val darkComponent = ComponentName(pkg, LauncherIconMode.DARK.aliasSuffix)
            val lightComponent = ComponentName(pkg, LauncherIconMode.LIGHT.aliasSuffix)

            val (enableComp, disableComp) = if (mode == LauncherIconMode.LIGHT) {
                lightComponent to darkComponent
            } else {
                darkComponent to lightComponent
            }

            pm.setComponentEnabledSetting(
                enableComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                disableComp,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            true
        }.getOrDefault(false)
    }

    fun detectActiveMode(context: Context): LauncherIconMode {
        return runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val pkg = appContext.packageName.ifBlank { BuildConfig.APPLICATION_ID }
            val state = pm.getComponentEnabledSetting(
                ComponentName(pkg, LauncherIconMode.LIGHT.aliasSuffix)
            )
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                LauncherIconMode.LIGHT
            } else {
                LauncherIconMode.DARK
            }
        }.getOrDefault(LauncherIconMode.DARK)
    }
}
