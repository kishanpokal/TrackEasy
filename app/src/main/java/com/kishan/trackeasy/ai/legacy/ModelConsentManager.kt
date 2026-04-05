package com.kishan.trackeasy.ai.legacy

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Handles consent recording (SharedPreferences + Firestore) and download
 * state management.  The actual download is done by [ModelDownloadWorker]
 * so it survives app minimization / closure.
 */
class ModelConsentManager(
    private val context: Context,
    private val uid: String
) {
    private val db    = FirebaseFirestore.getInstance()
    private val prefs = context.getSharedPreferences(ModelManager.PREFS_NAME, Context.MODE_PRIVATE)

    // â”€â”€ Consent check (instant, offline-safe) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun hasConsented(): Boolean = prefs.getBoolean("ai_consented_$uid", false)

    // â”€â”€ Tier / file helpers â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun getSavedModelTier(): String  = prefs.getString("ai_model_tier_$uid", "") ?: ""
    fun getSavedModelFile(): String  = prefs.getString("ai_model_file_$uid", "") ?: ""
    fun isDownloadComplete(): Boolean = prefs.getBoolean("ai_model_downloaded_$uid", false)

    // â”€â”€ Record consent (local + Firestore) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    suspend fun recordConsent(tier: ModelTier, modelFileName: String) {
        prefs.edit()
            .putBoolean("ai_consented_$uid", true)
            .putString("ai_model_tier_$uid", tier.name)
            .putString("ai_model_file_$uid", modelFileName)
            .apply()

        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "aiModelConsented"  to true,
                    "aiModelTier"       to tier.name.lowercase(),
                    "aiConsentTimestamp" to Timestamp.now()
                )
            ).await()
        } catch (_: Exception) {
            // Non-fatal â€” local pref is the source of truth
        }
    }

    // â”€â”€ Mark download done â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    suspend fun recordDownloadComplete() {
        prefs.edit().putBoolean("ai_model_downloaded_$uid", true).apply()
        setDownloadStatus("done")
        try {
            db.collection("users").document(uid).update(
                mapOf("aiModelDownloaded" to true)
            ).await()
        } catch (_: Exception) {}
    }

    // â”€â”€ Mark download cleared / model deleted â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    suspend fun recordModelDeleted() {
        prefs.edit()
            .putBoolean("ai_model_downloaded_$uid", false)
            .apply()
        setDownloadStatus("idle")
        setDownloadProgress(0)

        try {
            db.collection("users").document(uid).update(
                mapOf("aiModelDownloaded" to false)
            ).await()
        } catch (_: Exception) {}
    }

    // â”€â”€ Download progress helpers (shared between Worker / UI) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun getDownloadProgress(): Int =
        prefs.getInt(ModelManager.KEY_DOWNLOAD_PROGRESS, 0)

    fun setDownloadProgress(progress: Int) {
        prefs.edit().putInt(ModelManager.KEY_DOWNLOAD_PROGRESS, progress).apply()
    }

    fun getDownloadStatus(): String =
        prefs.getString(ModelManager.KEY_DOWNLOAD_STATUS, "idle") ?: "idle"

    fun setDownloadStatus(status: String) {
        prefs.edit().putString(ModelManager.KEY_DOWNLOAD_STATUS, status).apply()
    }
}

