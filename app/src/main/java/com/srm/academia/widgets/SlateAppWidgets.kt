/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.srm.academia.BuildConfig
import com.srm.academia.MainActivity
import com.srm.academia.R
import com.srm.academia.data.calendar.GoogleCalendarBridge
import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.local.AcademiaDatabase
import com.srm.academia.data.local.PortalSessionStore
import com.srm.academia.data.local.PortalSyncCoordinator
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.remote.SilentSessionStatus
import com.srm.academia.data.remote.SrmAcademiaScraper
import com.srm.academia.data.repository.MoneyRepository
import com.srm.academia.data.repository.TasksRepository
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.notifications.TaskAlarmScheduler
import com.srm.academia.ui.components.DayOrderScheduleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

object SlateWidgetUpdater {

    const val ACTION_COMPLETE_TASK_FROM_WIDGET = "${BuildConfig.APPLICATION_ID}.action.WIDGET_COMPLETE_TASK"
    const val ACTION_WIDGET_REFRESH_PORTAL = "${BuildConfig.APPLICATION_ID}.action.WIDGET_REFRESH_PORTAL"
    const val EXTRA_WIDGET_TASK_ID = "extra_widget_task_id"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun updateAllWidgets(context: Context) {
        updateAll(context)
    }

    /**
     * Immediately queries [AppWidgetManager] for all 5 Slate widget providers, resolves active Theme.kt tokens
     * via [WidgetThemeResolver], pushes updated [RemoteViews] directly, and sends broadcast updates.
     */
    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val palette = WidgetThemeResolver.resolve(appContext)

        // Update synchronous SharedPreferences-backed widgets (Tasks & Money) instantaneously
        runCatching {
            val tasksRepo = TasksRepository.getInstance(appContext)
            updateTasksWidgets(appContext, manager, tasksRepo.tasksFlow.value, palette = palette)
        }
        runCatching {
            val moneyRepo = MoneyRepository.getInstance(appContext)
            updateMoneyWidgets(
                appContext,
                manager,
                moneyRepo.walletBalancesFlow.value,
                moneyRepo.splitsFlow.value,
                palette = palette
            )
        }

        // Update Room/DataStore-backed Portal widgets cleanly on IO
        scope.launch {
            val latestPalette = WidgetThemeResolver.resolve(appContext)
            val snapshot = runCatching {
                AcademiaDatabase.getInstance(appContext).academiaDao().observeSnapshot().firstOrNull()
            }.getOrNull()
            val prefs = PreferencesManager(appContext)
            val menu = runCatching { prefs.messMenuFlow.firstOrNull().orEmpty() }.getOrDefault(emptyList())
            val semStart = runCatching {
                SrmDayOrderEngine.parseIsoDateOrNull(prefs.semesterStartDateFlow.firstOrNull())
            }.getOrNull()
            val scheduleMode = runCatching {
                prefs.dayOrderScheduleModeFlow.firstOrNull()
            }.getOrNull() ?: DayOrderScheduleMode.FIRST_YEAR_DEC4
            val calEvents = GoogleCalendarBridge.queryUpcomingWidgetEvents(appContext)

            updateMessWidgets(appContext, manager, menu, palette = latestPalette)
            updateDayOrderWidgets(appContext, manager, snapshot, semStart, calendarEvents = calEvents, scheduleMode = scheduleMode, palette = latestPalette)
            updateDashboardWidgets(appContext, manager, snapshot, menu, semStart, calendarEvents = calEvents, scheduleMode = scheduleMode, palette = latestPalette)
        }
    }

    private fun applyWidgetShellTheme(
        views: RemoteViews,
        @Suppress("UNUSED_PARAMETER") rootId: Int,
        gradientId: Int,
        strokeId: Int,
        palette: WidgetThemePalette
    ) {
        views.setInt(android.R.id.background, "setBackgroundResource", palette.outerBgRes)
        views.setImageViewResource(gradientId, palette.outerGradientMaskRes)
        views.setInt(gradientId, "setColorFilter", palette.gradientTintColorInt)
        views.setImageViewResource(strokeId, palette.outerStrokeMaskRes)
        views.setInt(strokeId, "setColorFilter", palette.outerStrokeColorInt)
    }

    internal fun updateMessWidgets(
        context: Context,
        manager: AppWidgetManager,
        menu: List<com.srm.academia.data.model.DayMessMenu>,
        widgetIds: IntArray? = null,
        palette: WidgetThemePalette = WidgetThemeResolver.resolve(context)
    ) {
        val ids = widgetIds ?: manager.getAppWidgetIds(ComponentName(context, MessAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val model = WidgetContentBuilder.buildMessWidget(menu)

        val rowIds = intArrayOf(R.id.widget_mess_row_0, R.id.widget_mess_row_1, R.id.widget_mess_row_2, R.id.widget_mess_row_3)
        val dotIds = intArrayOf(R.id.widget_mess_dot_0, R.id.widget_mess_dot_1, R.id.widget_mess_dot_2, R.id.widget_mess_dot_3)
        val mealTextIds = intArrayOf(R.id.widget_mess_meal_0, R.id.widget_mess_meal_1, R.id.widget_mess_meal_2, R.id.widget_mess_meal_3)
        val dishTextIds = intArrayOf(R.id.widget_mess_dish_0, R.id.widget_mess_dish_1, R.id.widget_mess_dish_2, R.id.widget_mess_dish_3)

        ids.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val isCompact2x1 = minHeight < 105

            val views = RemoteViews(context.packageName, R.layout.widget_mess).apply {
                applyWidgetShellTheme(
                    views = this,
                    rootId = R.id.widget_mess_root,
                    gradientId = R.id.widget_mess_bg_gradient,
                    strokeId = R.id.widget_mess_bg_stroke,
                    palette = palette
                )
                setInt(R.id.widget_mess_logo, "setColorFilter", palette.accentColorInt)
                setTextViewText(R.id.widget_mess_header, model.headerLabel)
                setTextColor(R.id.widget_mess_header, palette.textSecondaryInt)

                setInt(R.id.widget_mess_badge_bg, "setColorFilter", palette.accentColorInt)
                setTextViewText(R.id.widget_mess_badge, model.badgeShort)
                setTextColor(R.id.widget_mess_badge, palette.onAccentColorInt)

                model.rows.forEachIndexed { idx, row ->
                    setTextViewText(mealTextIds[idx], row.shortTitle)
                    setTextViewText(dishTextIds[idx], row.dishesSummary)
                    setInt(
                        rowIds[idx],
                        "setBackgroundResource",
                        if (row.isHighlighted) palette.activeRowBgRes else palette.innerBgRes
                    )
                    setViewVisibility(dotIds[idx], if (row.isHighlighted) View.VISIBLE else View.GONE)
                    setInt(dotIds[idx], "setColorFilter", palette.accentColorInt)
                    setTextColor(
                        mealTextIds[idx],
                        if (row.isHighlighted) palette.textPrimaryInt else palette.textSecondaryInt
                    )
                    setTextColor(
                        dishTextIds[idx],
                        if (row.isHighlighted) palette.textPrimaryInt else palette.textMutedInt
                    )
                    setViewVisibility(
                        rowIds[idx],
                        if (isCompact2x1 && !row.isHighlighted) View.GONE else View.VISIBLE
                    )
                }

                setOnClickPendingIntent(
                    R.id.widget_mess_root,
                    buildNavigationPendingIntent(context, 91_001 + appWidgetId, "PORTAL", "MESS_MENU")
                )
            }
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    internal fun updateDayOrderWidgets(
        context: Context,
        manager: AppWidgetManager,
        snapshot: com.srm.academia.data.model.AcademiaSnapshot?,
        semStart: java.time.LocalDate?,
        widgetIds: IntArray? = null,
        calendarEvents: List<SyncedCalendarEvent> = emptyList(),
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4,
        palette: WidgetThemePalette = WidgetThemeResolver.resolve(context)
    ) {
        val ids = widgetIds ?: manager.getAppWidgetIds(ComponentName(context, DayOrderAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val model = WidgetContentBuilder.buildDayOrderWidget(
            snapshot = snapshot,
            semesterStartDate = semStart,
            calendarEvents = calendarEvents,
            scheduleMode = scheduleMode
        )
        val pillBgIds = intArrayOf(R.id.widget_do_pill_1, R.id.widget_do_pill_2, R.id.widget_do_pill_3)
        val dayIds = intArrayOf(R.id.widget_do_p1_day, R.id.widget_do_p2_day, R.id.widget_do_p3_day)
        val dotIds = intArrayOf(R.id.widget_do_p1_dot, R.id.widget_do_p2_dot, R.id.widget_do_p3_dot)
        val valIds = intArrayOf(R.id.widget_do_p1_val, R.id.widget_do_p2_val, R.id.widget_do_p3_val)

        ids.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val isCompact2x1 = minHeight < 105

            val views = RemoteViews(context.packageName, R.layout.widget_day_order).apply {
                applyWidgetShellTheme(
                    views = this,
                    rootId = R.id.widget_day_order_root,
                    gradientId = R.id.widget_do_bg_gradient,
                    strokeId = R.id.widget_do_bg_stroke,
                    palette = palette
                )
                setInt(R.id.widget_do_logo, "setColorFilter", palette.accentColorInt)
                setTextViewText(R.id.widget_do_date_label, model.dateLabel)
                setTextColor(R.id.widget_do_date_label, palette.textSecondaryInt)

                setTextViewText(R.id.widget_do_watermark, model.dayNumberWatermark)
                setTextColor(R.id.widget_do_watermark, palette.watermarkInt)

                setTextViewText(R.id.widget_do_status_headline, model.headline)
                setTextColor(R.id.widget_do_status_headline, palette.textPrimaryInt)

                setTextViewText(R.id.widget_do_next_accent, model.nextAccentLine)
                setTextColor(R.id.widget_do_next_accent, palette.accentReadableTextInt)

                setTextViewText(R.id.widget_do_class_meta, model.metaLine)
                setTextColor(R.id.widget_do_class_meta, palette.textSecondaryInt)

                model.outlookPills.forEachIndexed { idx, pill ->
                    if (idx < dayIds.size) {
                        setInt(
                            pillBgIds[idx],
                            "setBackgroundResource",
                            if (pill.hasCalendarEvent) palette.activeRowBgRes else palette.innerBgRes
                        )
                        setTextViewText(dayIds[idx], pill.dayShort)
                        setTextColor(
                            dayIds[idx],
                            if (pill.hasCalendarEvent) palette.accentReadableTextInt else palette.textSecondaryInt
                        )
                        setInt(dotIds[idx], "setColorFilter", palette.accentColorInt)
                        setViewVisibility(dotIds[idx], if (pill.hasCalendarEvent) View.VISIBLE else View.GONE)
                        setTextViewText(valIds[idx], pill.valueLabel)
                        setTextColor(
                            valIds[idx],
                            if (pill.isWorkingDay || pill.hasCalendarEvent) palette.accentReadableTextInt else palette.textMutedInt
                        )
                    }
                }
                setViewVisibility(R.id.widget_do_outlook_row, if (isCompact2x1) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.widget_do_class_meta, if (isCompact2x1) View.GONE else View.VISIBLE)

                setOnClickPendingIntent(
                    R.id.widget_day_order_root,
                    buildNavigationPendingIntent(context, 92_001 + appWidgetId, "PORTAL", "PLANNER")
                )
            }
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    internal fun updateDashboardWidgets(
        context: Context,
        manager: AppWidgetManager,
        snapshot: com.srm.academia.data.model.AcademiaSnapshot?,
        menu: List<com.srm.academia.data.model.DayMessMenu>,
        semStart: java.time.LocalDate?,
        widgetIds: IntArray? = null,
        calendarEvents: List<SyncedCalendarEvent> = emptyList(),
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4,
        palette: WidgetThemePalette = WidgetThemeResolver.resolve(context)
    ) {
        val ids = widgetIds ?: manager.getAppWidgetIds(ComponentName(context, PortalDashboardAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val model = WidgetContentBuilder.buildDashboardWidget(
            snapshot = snapshot,
            menu = menu,
            semesterStartDate = semStart,
            calendarEvents = calendarEvents,
            scheduleMode = scheduleMode
        )

        ids.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
            val isTall4x3Plus = minHeight >= 155

            val views = RemoteViews(context.packageName, R.layout.widget_portal_dashboard).apply {
                applyWidgetShellTheme(
                    views = this,
                    rootId = R.id.widget_dashboard_root,
                    gradientId = R.id.widget_dash_bg_gradient,
                    strokeId = R.id.widget_dash_bg_stroke,
                    palette = palette
                )
                setInt(R.id.widget_dash_logo, "setColorFilter", palette.accentColorInt)
                setInt(R.id.widget_dash_refresh_btn, "setBackgroundResource", palette.innerBgRes)
                setInt(R.id.widget_dash_refresh_btn, "setColorFilter", palette.accentReadableTextInt)

                setTextViewText(R.id.widget_dash_title, model.studentFirstName)
                setTextColor(R.id.widget_dash_title, palette.textPrimaryInt)
                setTextViewText(R.id.widget_dash_sync_label, model.syncLabel)
                setTextColor(R.id.widget_dash_sync_label, palette.textSecondaryInt)

                setInt(R.id.widget_dash_tile_1, "setBackgroundResource", palette.innerBgRes)
                setInt(R.id.widget_dash_tile_2, "setBackgroundResource", palette.innerBgRes)
                setInt(R.id.widget_dash_tile_3, "setBackgroundResource", palette.innerBgRes)
                setTextColor(R.id.widget_dash_m1_lbl, palette.textSecondaryInt)
                setTextColor(R.id.widget_dash_m2_lbl, palette.textSecondaryInt)
                setTextColor(R.id.widget_dash_m3_lbl, palette.textSecondaryInt)

                setTextViewText(R.id.widget_dash_m1_val, model.overallPctStr)
                setTextColor(R.id.widget_dash_m1_val, palette.textPrimaryInt)
                setTextViewText(R.id.widget_dash_m2_val, model.subjectCountStr)
                setTextColor(R.id.widget_dash_m2_val, palette.textPrimaryInt)
                setTextViewText(R.id.widget_dash_m3_val, model.below75CountStr)
                setTextColor(
                    R.id.widget_dash_m3_val,
                    if (model.hasBelow75) palette.negativeInt else palette.positiveInt
                )

                setInt(R.id.widget_dash_status_banner, "setBackgroundResource", palette.activeRowBgRes)
                setInt(R.id.widget_dash_accent_bar, "setColorFilter", palette.accentColorInt)
                setTextViewText(R.id.widget_dash_banner_title, model.bannerTitle)
                setTextColor(R.id.widget_dash_banner_title, palette.textPrimaryInt)
                setTextViewText(R.id.widget_dash_banner_sub, model.bannerSub)
                setTextColor(R.id.widget_dash_banner_sub, palette.accentReadableTextInt)

                setInt(R.id.widget_dash_schedule_list, "setBackgroundResource", palette.innerBgRes)
                setTextViewText(R.id.widget_dash_sched_1, model.scheduleLine1)
                setTextColor(R.id.widget_dash_sched_1, palette.textPrimaryInt)
                setTextViewText(R.id.widget_dash_sched_2, model.scheduleLine2)
                setTextColor(R.id.widget_dash_sched_2, palette.textSecondaryInt)

                setViewVisibility(R.id.widget_dash_schedule_list, if (isTall4x3Plus) View.VISIBLE else View.GONE)

                setOnClickPendingIntent(
                    R.id.widget_dashboard_root,
                    buildNavigationPendingIntent(context, 93_001 + appWidgetId, "PORTAL", "DASHBOARD")
                )
                setOnClickPendingIntent(
                    R.id.widget_dash_refresh_btn,
                    PendingIntent.getBroadcast(
                        context,
                        93_501 + appWidgetId,
                        Intent(context, PortalDashboardAppWidgetProvider::class.java).apply {
                            action = ACTION_WIDGET_REFRESH_PORTAL
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    internal fun updateTasksWidgets(
        context: Context,
        manager: AppWidgetManager,
        tasks: List<com.srm.academia.data.model.TaskItem>,
        widgetIds: IntArray? = null,
        palette: WidgetThemePalette = WidgetThemeResolver.resolve(context)
    ) {
        val ids = widgetIds ?: manager.getAppWidgetIds(ComponentName(context, TasksAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val model = WidgetContentBuilder.buildTasksWidget(tasks)

        val rowIds = intArrayOf(
            R.id.widget_task_row_0,
            R.id.widget_task_row_1,
            R.id.widget_task_row_2,
            R.id.widget_task_row_3,
            R.id.widget_task_row_4
        )
        val checkIds = intArrayOf(
            R.id.widget_task_check_0,
            R.id.widget_task_check_1,
            R.id.widget_task_check_2,
            R.id.widget_task_check_3,
            R.id.widget_task_check_4
        )
        val titleIds = intArrayOf(
            R.id.widget_task_title_0,
            R.id.widget_task_title_1,
            R.id.widget_task_title_2,
            R.id.widget_task_title_3,
            R.id.widget_task_title_4
        )
        val metaIds = intArrayOf(
            R.id.widget_task_meta_0,
            R.id.widget_task_meta_1,
            R.id.widget_task_meta_2,
            R.id.widget_task_meta_3,
            R.id.widget_task_meta_4
        )

        ids.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val maxRows = when {
                minHeight < 95 -> 1
                minHeight < 170 -> 3
                else -> 5
            }

            val views = RemoteViews(context.packageName, R.layout.widget_tasks).apply {
                applyWidgetShellTheme(
                    views = this,
                    rootId = R.id.widget_tasks_root,
                    gradientId = R.id.widget_tasks_bg_gradient,
                    strokeId = R.id.widget_tasks_bg_stroke,
                    palette = palette
                )
                setInt(R.id.widget_tasks_dot, "setColorFilter", palette.accentColorInt)
                setTextColor(R.id.widget_tasks_header, palette.textSecondaryInt)

                setInt(R.id.widget_tasks_count, "setBackgroundResource", palette.innerBgRes)
                setTextViewText(R.id.widget_tasks_count, model.totalPendingCount.toString())
                setTextColor(R.id.widget_tasks_count, palette.textPrimaryInt)

                setInt(R.id.widget_tasks_add_bg, "setColorFilter", palette.accentColorInt)
                setTextColor(R.id.widget_tasks_add_plus, palette.onAccentColorInt)

                setInt(R.id.widget_tasks_empty_box, "setBackgroundResource", palette.innerBgRes)
                setTextColor(R.id.widget_tasks_empty_title, palette.textPrimaryInt)
                setTextColor(R.id.widget_tasks_empty_sub, palette.textSecondaryInt)

                if (model.rows.isEmpty()) {
                    setViewVisibility(R.id.widget_tasks_empty_box, View.VISIBLE)
                    setViewVisibility(R.id.widget_tasks_list_container, View.GONE)
                } else {
                    setViewVisibility(R.id.widget_tasks_empty_box, View.GONE)
                    setViewVisibility(R.id.widget_tasks_list_container, View.VISIBLE)
                    for (i in rowIds.indices) {
                        val row = model.rows.getOrNull(i)
                        if (row != null && i < maxRows) {
                            setViewVisibility(rowIds[i], View.VISIBLE)
                            setInt(rowIds[i], "setBackgroundResource", palette.innerBgRes)
                            setInt(checkIds[i], "setColorFilter", palette.accentColorInt)
                            setTextViewText(titleIds[i], row.title)
                            setTextColor(titleIds[i], palette.textPrimaryInt)
                            setTextViewText(metaIds[i], row.metaLabel)
                            setViewVisibility(metaIds[i], if (row.metaLabel.isBlank()) View.GONE else View.VISIBLE)
                            setTextColor(
                                metaIds[i],
                                if (row.isOverdue) palette.negativeInt else palette.accentReadableTextInt
                            )
                            val completeIntent = Intent(context, TasksAppWidgetProvider::class.java).apply {
                                action = ACTION_COMPLETE_TASK_FROM_WIDGET
                                putExtra(EXTRA_WIDGET_TASK_ID, row.taskId)
                            }
                            val completePending = PendingIntent.getBroadcast(
                                context,
                                94_500 + appWidgetId * 10 + i,
                                completeIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                            setOnClickPendingIntent(checkIds[i], completePending)
                        } else {
                            setViewVisibility(rowIds[i], View.GONE)
                        }
                    }
                }

                setOnClickPendingIntent(
                    R.id.widget_tasks_root,
                    buildNavigationPendingIntent(context, 94_001 + appWidgetId, "TASKS", null)
                )
                setOnClickPendingIntent(
                    R.id.widget_tasks_add_btn,
                    buildQuickActionPendingIntent(context, 94_201 + appWidgetId, "TASKS", MainActivity.EXTRA_OPEN_TASK_QUICK_ADD)
                )
            }
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    internal fun updateMoneyWidgets(
        context: Context,
        manager: AppWidgetManager,
        wallets: com.srm.academia.data.model.WalletBalances,
        splits: List<com.srm.academia.data.model.SplitItem>,
        widgetIds: IntArray? = null,
        palette: WidgetThemePalette = WidgetThemeResolver.resolve(context)
    ) {
        val ids = widgetIds ?: manager.getAppWidgetIds(ComponentName(context, MoneyAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val model = WidgetContentBuilder.buildMoneyWidget(wallets, splits)

        ids.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
            val showSplitsRow = minHeight >= 105
            val showFriendDetail = minWidth >= 215

            val views = RemoteViews(context.packageName, R.layout.widget_money).apply {
                applyWidgetShellTheme(
                    views = this,
                    rootId = R.id.widget_money_root,
                    gradientId = R.id.widget_money_bg_gradient,
                    strokeId = R.id.widget_money_bg_stroke,
                    palette = palette
                )
                setInt(R.id.widget_money_dot, "setColorFilter", palette.accentColorInt)
                setTextColor(R.id.widget_money_header, palette.textSecondaryInt)
                setInt(R.id.widget_money_add_bg, "setColorFilter", palette.accentColorInt)
                setTextColor(R.id.widget_money_add_plus, palette.onAccentColorInt)

                setTextViewText(R.id.widget_money_total, model.totalFormatted)
                setTextColor(R.id.widget_money_total, palette.textPrimaryInt)

                setInt(R.id.widget_money_upi_tile, "setBackgroundResource", palette.innerBgRes)
                setTextColor(R.id.widget_money_upi_lbl, palette.textSecondaryInt)
                setTextViewText(R.id.widget_money_upi, model.upiFormatted)
                setTextColor(R.id.widget_money_upi, palette.textPrimaryInt)

                setInt(R.id.widget_money_cash_tile, "setBackgroundResource", palette.innerBgRes)
                setTextColor(R.id.widget_money_cash_lbl, palette.textSecondaryInt)
                setTextViewText(R.id.widget_money_cash, model.cashFormatted)
                setTextColor(R.id.widget_money_cash, palette.textPrimaryInt)

                setInt(R.id.widget_money_collect_tile, "setBackgroundResource", palette.innerBgRes)
                setTextColor(R.id.widget_money_collect_lbl, palette.textSecondaryInt)
                setTextViewText(R.id.widget_money_collect, model.collectFormatted)
                setTextColor(R.id.widget_money_collect, palette.positiveInt)
                setTextViewText(R.id.widget_money_collect_friend, model.topCollectFriend)
                setTextColor(R.id.widget_money_collect_friend, palette.textSecondaryInt)

                setInt(R.id.widget_money_pay_tile, "setBackgroundResource", palette.innerBgRes)
                setTextColor(R.id.widget_money_pay_lbl, palette.textSecondaryInt)
                setTextViewText(R.id.widget_money_pay, model.payFormatted)
                setTextColor(R.id.widget_money_pay, palette.negativeInt)
                setTextViewText(R.id.widget_money_pay_friend, model.topPayFriend)
                setTextColor(R.id.widget_money_pay_friend, palette.textSecondaryInt)

                setViewVisibility(R.id.widget_money_splits_row, if (showSplitsRow) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widget_money_collect_friend, if (showFriendDetail) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widget_money_pay_friend, if (showFriendDetail) View.VISIBLE else View.GONE)

                setOnClickPendingIntent(
                    R.id.widget_money_root,
                    buildNavigationPendingIntent(context, 95_001 + appWidgetId, "MONEY", null)
                )
                setOnClickPendingIntent(
                    R.id.widget_money_add_btn,
                    buildQuickActionPendingIntent(context, 95_201 + appWidgetId, "MONEY", MainActivity.EXTRA_OPEN_MONEY_QUICK_LOG)
                )
            }
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun buildNavigationPendingIntent(
        context: Context,
        requestCode: Int,
        targetModule: String,
        targetTabName: String?
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TARGET_MODULE, targetModule)
            if (targetTabName != null) {
                putExtra(MainActivity.EXTRA_TARGET_PORTAL_TAB, targetTabName)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildQuickActionPendingIntent(
        context: Context,
        requestCode: Int,
        targetModule: String,
        extraBooleanFlag: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TARGET_MODULE, targetModule)
            putExtra(extraBooleanFlag, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class SlateWidgetThemeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_CONFIGURATION_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED -> SlateWidgetUpdater.updateAll(context)
        }
    }
}

class MessAppWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val menu = runCatching { PreferencesManager(appContext).messMenuFlow.firstOrNull().orEmpty() }
                    .getOrDefault(emptyList())
                SlateWidgetUpdater.updateMessWidgets(appContext, appWidgetManager, menu, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}

class DayOrderAppWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = runCatching {
                    AcademiaDatabase.getInstance(appContext).academiaDao().observeSnapshot().firstOrNull()
                }.getOrNull()
                val prefs = PreferencesManager(appContext)
                val semStart = runCatching {
                    SrmDayOrderEngine.parseIsoDateOrNull(prefs.semesterStartDateFlow.firstOrNull())
                }.getOrNull()
                val scheduleMode = runCatching {
                    prefs.dayOrderScheduleModeFlow.firstOrNull()
                }.getOrNull() ?: DayOrderScheduleMode.FIRST_YEAR_DEC4
                val calEvents = GoogleCalendarBridge.queryUpcomingWidgetEvents(appContext)
                SlateWidgetUpdater.updateDayOrderWidgets(
                    appContext,
                    appWidgetManager,
                    snapshot,
                    semStart,
                    appWidgetIds,
                    calendarEvents = calEvents,
                    scheduleMode = scheduleMode
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}

class PortalDashboardAppWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == SlateWidgetUpdater.ACTION_WIDGET_REFRESH_PORTAL) {
            val pendingResult = goAsync()
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val sessionStore = PortalSessionStore(appContext)
                    val dao = AcademiaDatabase.getInstance(appContext).academiaDao()
                    val profile = dao.observeProfile().firstOrNull()
                    if (!PortalSyncCoordinator.mutex.isLocked &&
                        sessionStore.cookieJar.hasSavedSession() &&
                        profile != null &&
                        !profile.isSampleData
                    ) {
                        PortalSyncCoordinator.mutex.withLock {
                            val prefs = PreferencesManager(appContext)
                            val customApiUrl = prefs.customApiBaseUrlFlow.firstOrNull().orEmpty()
                            val result = SrmAcademiaScraper().trySilentSessionSync(
                                cookieJar = sessionStore.cookieJar,
                                fallbackUserId = profile.registerNumber,
                                savedCredentials = sessionStore.getSavedCredentials(),
                                customApiBaseUrl = customApiUrl
                            )
                            if (result.status == SilentSessionStatus.SYNCED && result.snapshot != null &&
                                (result.snapshot.attendance.isNotEmpty() || result.snapshot.marks.isNotEmpty())
                            ) {
                                dao.replaceSnapshot(result.snapshot)
                                prefs.setLastPortalSyncMs(System.currentTimeMillis())
                                ClassNotificationScheduler.rescheduleFromDatabase(appContext)
                            }
                        }
                    }
                    SlateWidgetUpdater.updateAll(appContext)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = runCatching {
                    AcademiaDatabase.getInstance(appContext).academiaDao().observeSnapshot().firstOrNull()
                }.getOrNull()
                val prefs = PreferencesManager(appContext)
                val menu = runCatching { prefs.messMenuFlow.firstOrNull().orEmpty() }.getOrDefault(emptyList())
                val semStart = runCatching {
                    SrmDayOrderEngine.parseIsoDateOrNull(prefs.semesterStartDateFlow.firstOrNull())
                }.getOrNull()
                val scheduleMode = runCatching {
                    prefs.dayOrderScheduleModeFlow.firstOrNull()
                }.getOrNull() ?: DayOrderScheduleMode.FIRST_YEAR_DEC4
                val calEvents = GoogleCalendarBridge.queryUpcomingWidgetEvents(appContext)
                SlateWidgetUpdater.updateDashboardWidgets(
                    appContext,
                    appWidgetManager,
                    snapshot,
                    menu,
                    semStart,
                    appWidgetIds,
                    calendarEvents = calEvents,
                    scheduleMode = scheduleMode
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}

class TasksAppWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == SlateWidgetUpdater.ACTION_COMPLETE_TASK_FROM_WIDGET) {
            val taskId = intent.getStringExtra(SlateWidgetUpdater.EXTRA_WIDGET_TASK_ID).orEmpty()
            if (taskId.isNotBlank()) {
                val appContext = context.applicationContext
                val repo = TasksRepository.getInstance(appContext)
                repo.toggleComplete(taskId)
                TaskAlarmScheduler.rescheduleAll(appContext)
                SlateWidgetUpdater.updateAll(appContext)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val tasks = TasksRepository.getInstance(appContext).tasksFlow.value
        SlateWidgetUpdater.updateTasksWidgets(appContext, appWidgetManager, tasks, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}

class MoneyAppWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val repo = MoneyRepository.getInstance(appContext)
        SlateWidgetUpdater.updateMoneyWidgets(
            appContext,
            appWidgetManager,
            repo.walletBalancesFlow.value,
            repo.splitsFlow.value,
            appWidgetIds
        )
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}
