package com.kishan.trackeasy.notifications.checkers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.notifications.NotificationEngine
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * GoalNotificationChecker
 *
 * Production-grade goal notification evaluator.
 *
 * Rules:
 * - Fire-once logic handled ONLY by NotificationEngine
 * - Progress notifications trigger on milestone crossing
 * - Completion fires once and stops further checks
 * - Inactivity fires once per 7+ day window
 */
class GoalNotificationChecker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val tag = "GoalNotificationChecker"

    override suspend fun doWork(): Result {
        Log.d(tag, "GoalNotificationChecker STARTED")

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Log.d(tag, "No user logged in, skipping")
            return Result.success()
        }

        val db = FirebaseFirestore.getInstance()

        // 🔒 Global notification toggle
        val userSnap = db.collection("users").document(uid).get().await()
        if (userSnap.getBoolean("notificationsEnabled") == false) {
            Log.d(tag, "Notifications disabled by user")
            return Result.success()
        }

        val goalsSnap = db.collection("users")
            .document(uid)
            .collection("goals")
            .get()
            .await()

        for (goalDoc in goalsSnap.documents) {
            try {
                evaluateGoal(
                    uid = uid,
                    goalId = goalDoc.id,
                    goal = goalDoc.data ?: emptyMap()
                )
            } catch (e: Exception) {
                Log.e(tag, "Error processing goal ${goalDoc.id}", e)
            }
        }

        return Result.success()
    }

    /* -------------------------------------------------- */

    private suspend fun evaluateGoal(
        uid: String,
        goalId: String,
        goal: Map<String, Any>
    ) {
        val name = goal["name"] as? String ?: return
        val targetAmount = (goal["targetAmount"] as? Number)?.toDouble() ?: return
        val targetDateMillis = (goal["targetDate"] as? Number)?.toLong() ?: return

        if (targetAmount <= 0) return

        val now = LocalDate.now(ZoneId.systemDefault())
        val targetDate = Instant.ofEpochMilli(targetDateMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

        val daysLeft = ChronoUnit.DAYS.between(now, targetDate)

        // 🔹 Load contributions
        val contributionsSnap = FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .collection("contributions")
            .whereEqualTo("goalId", goalId)
            .get()
            .await()

        var totalSaved = 0.0
        var lastContributionMillis: Long? = null

        for (doc in contributionsSnap.documents) {
            val amount = (doc["amount"] as? Number)?.toDouble() ?: 0.0
            totalSaved += amount

            val date = (doc["date"] as? Number)?.toLong()
            if (date != null && (lastContributionMillis == null || date > lastContributionMillis)) {
                lastContributionMillis = date
            }
        }

        val percent = ((totalSaved / targetAmount) * 100).toInt()

        /* ================================
           1️⃣ GOAL COMPLETED (STOP ALL)
           ================================ */
        if (totalSaved >= targetAmount) {
            NotificationEngine.goalCompleted(
                context = applicationContext,
                goalId = goalId,
                goalName = name
            )
            return // ⛔ Stop further notifications
        }

        /* ================================
           2️⃣ DEADLINE REMINDERS
           ================================ */
        when (daysLeft) {
            10L, 5L, 0L -> {
                NotificationEngine.goalDeadlineReminder(
                    applicationContext,
                    goalId,
                    name,
                    daysLeft.toInt()
                )
            }
        }

        /* ================================
           3️⃣ PROGRESS MILESTONES
           Fires when crossing threshold
           ================================ */
        when {
            percent in 50..54 -> {
                NotificationEngine.goalProgress(
                    applicationContext,
                    goalId,
                    name,
                    50
                )
            }

            percent in 80..84 -> {
                NotificationEngine.goalProgress(
                    applicationContext,
                    goalId,
                    name,
                    80
                )
            }

            percent in 95..99 -> {
                NotificationEngine.goalProgress(
                    applicationContext,
                    goalId,
                    name,
                    95
                )
            }
        }

        /* ================================
           4️⃣ INACTIVITY (7+ DAYS)
           ================================ */
        if (lastContributionMillis != null) {
            val lastDate = Instant.ofEpochMilli(lastContributionMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()

            val inactiveDays = ChronoUnit.DAYS.between(lastDate, now)
            if (inactiveDays >= 7) {
                NotificationEngine.goalInactivity(
                    applicationContext,
                    goalId,
                    name,
                    inactiveDays.toInt()
                )
            }
        }
    }
}
