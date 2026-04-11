package com.kishan.trackeasy.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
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
                val snapshotJson = Gson().toJson(snapshot)
                val manager = GlanceAppWidgetManager(context)

                // Update Balance
                manager.getGlanceIds(BalanceWidget::class.java).forEach { id ->
                    updateAppWidgetState(context, id) { state ->
                        state[stringPreferencesKey("snapshot")] = snapshotJson
                    }
                    BalanceWidget().update(context, id)
                }
                // Update Budget
                manager.getGlanceIds(BudgetWidget::class.java).forEach { id ->
                    updateAppWidgetState(context, id) { state ->
                        state[stringPreferencesKey("snapshot")] = snapshotJson
                    }
                    BudgetWidget().update(context, id)
                }
                // Update QuickActions
                manager.getGlanceIds(QuickActionsWidget::class.java).forEach { id ->
                    updateAppWidgetState(context, id) { state ->
                        state[stringPreferencesKey("snapshot")] = snapshotJson
                    }
                    QuickActionsWidget().update(context, id)
                }
            }

            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
