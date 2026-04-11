package com.kishan.trackeasy.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class WidgetUpdateWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val repo = WidgetDataRepository(context)
            val prefs = WidgetPreferences(context)

            val snapshot = repo.fetchSnapshot().getOrNull()

            if (snapshot != null) {
                prefs.cacheSnapshot(snapshot)
            }

            // Update all 3 widget types
            BalanceWidget().apply {
                GlanceAppWidgetManager(context).getGlanceIds(BalanceWidget::class.java)
                    .forEach { id -> update(context, id) }
            }
            BudgetWidget().apply {
                GlanceAppWidgetManager(context).getGlanceIds(BudgetWidget::class.java)
                    .forEach { id -> update(context, id) }
            }
            QuickActionsWidget().apply {
                GlanceAppWidgetManager(context).getGlanceIds(QuickActionsWidget::class.java)
                    .forEach { id -> update(context, id) }
            }

            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
