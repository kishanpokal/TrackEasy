package com.kishan.trackeasy.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.tasks.await

class OcrResetWorker(appContext: Context, params: WorkerParameters) :
        CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "OcrResetWorker"
    }

    override suspend fun doWork(): Result {
        return try {
            Log.d(TAG, "Starting monthly OCR limit reset")
            val auth = FirebaseAuth.getInstance()
            val db = FirebaseFirestore.getInstance()
            val uid = auth.currentUser?.uid

            if (uid != null) {
                val doc = db.collection("users").document(uid).get().await()
                val userType = doc.getString("userType") ?: "normal"

                if (!userType.equals("pro", ignoreCase = true)) {
                    val currentMonth =
                            SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())
                    db.collection("users")
                            .document(uid)
                            .update(mapOf(
                                "scanCount" to 0,
                                "adsWatchedThisMonth" to 0,
                                "scanResetMonth" to currentMonth
                            ))
                            .await()
                    Log.d(TAG, "Successfully reset OCR limit for user $uid")
                } else {
                    Log.d(TAG, "User $uid is pro, no limit reset needed")
                }
            } else {
                Log.d(TAG, "No user logged in, skipping OCR limit reset")
            }
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reset OCR limit", e)
            Result.retry()
        }
    }
}
