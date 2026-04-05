package com.kishan.trackeasy.ai.legacy

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.StatFs
import java.io.File

// â”€â”€ Tier the device can support â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
enum class LegacyModelTier { PRIMARY, FALLBACK, UNSUPPORTED }

data class LegacyDeviceCheckResult(
    val tier: LegacyModelTier,
    val modelFileName: String,   // exact filename to download
    val modelSizeMB: Int,        // shown in consent UI
    val reason: String           // shown to user if UNSUPPORTED
)

/**
 * Handles device-capability checks, model file paths, and network state.
 *
 * Rules:
 *  â€¢ checkDevice() NEVER throws â€” always returns a DeviceCheckResult.
 *  â€¢ Model files always live under context.filesDir/models/ (private).
 *  â€¢ No READ/WRITE_EXTERNAL_STORAGE permission needed.
 */
object ModelManager {

    // â”€â”€ Model constants â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    const val PRIMARY_MODEL    = "gemma-2b-it-cpu-int4.bin"
    const val FALLBACK_MODEL   = "gemma-2b-it-cpu-int4.bin"
    const val PRIMARY_SIZE_MB  = 1284   // ~1.35 GB
    const val FALLBACK_SIZE_MB = 1284

    const val PRIMARY_URL  =
        "https://github.com/kishanpokal/Models/releases/download/V-1.0.0/gemma-2b-it-cpu-int4.bin"
    const val FALLBACK_URL =
        "https://github.com/kishanpokal/Models/releases/download/V-1.0.0/gemma-2b-it-cpu-int4.bin"

    // WorkManager unique-work tag so we can observe / cancel from anywhere
    const val DOWNLOAD_WORK_TAG = "ai_model_download"

    // SharedPreferences key for download progress (0-100)
    const val PREFS_NAME                 = "ai_model_prefs"
    const val KEY_DOWNLOAD_PROGRESS      = "ai_download_progress"
    const val KEY_DOWNLOAD_STATUS         = "ai_download_status"   // "idle"|"downloading"|"done"|"failed"

    // â”€â”€ Device capability check â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun checkDevice(context: Context): LegacyDeviceCheckResult {
        try {
            // Check 1 â€” API level (MediaPipe requires API 28+)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                return LegacyDeviceCheckResult(
                    LegacyModelTier.UNSUPPORTED, "", 0,
                    "On-device AI requires Android 9 or higher. " +
                        "Your AI assistant uses smart rules instead."
                )
            }

            // Check 2 â€” Total RAM via ActivityManager
            val am  = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mem = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mem)
            val totalRamGb = mem.totalMem / (1024.0 * 1024.0 * 1024.0)

            if (totalRamGb < 2.0) {
                return LegacyDeviceCheckResult(
                    LegacyModelTier.UNSUPPORTED, "", 0,
                    "On-device AI requires at least 2 GB RAM. " +
                        "Your AI assistant uses smart rules instead."
                )
            }

            // Check 3 â€” Free internal storage via StatFs
            val stat = StatFs(context.filesDir.absolutePath)
            val freeStorageGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)

            return when {
                totalRamGb >= 4.0 && freeStorageGb >= 1.5 ->
                    LegacyDeviceCheckResult(LegacyModelTier.PRIMARY, PRIMARY_MODEL, PRIMARY_SIZE_MB, "")

                totalRamGb >= 2.0 && freeStorageGb >= 0.5 ->
                    LegacyDeviceCheckResult(LegacyModelTier.FALLBACK, FALLBACK_MODEL, FALLBACK_SIZE_MB, "")

                freeStorageGb < 0.5 ->
                    LegacyDeviceCheckResult(
                        LegacyModelTier.UNSUPPORTED, "", 0,
                        "Not enough storage for AI model. Free up at least 500 MB and try again."
                    )

                else ->
                    LegacyDeviceCheckResult(
                        LegacyModelTier.UNSUPPORTED, "", 0,
                        "Your device does not meet the requirements for on-device AI."
                    )
            }
        } catch (_: Exception) {
            // Safety net â€” never crash
            return LegacyDeviceCheckResult(
                LegacyModelTier.UNSUPPORTED, "", 0,
                "Unable to determine device capabilities."
            )
        }
    }

    // â”€â”€ Model file helpers â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun getModelFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName)
    }

    fun isModelDownloaded(context: Context, fileName: String): Boolean {
        val file = getModelFile(context, fileName)
        return file.exists() && file.length() > 1024 * 1024  // > 1 MB = valid
    }

    fun deleteModel(context: Context, fileName: String): Boolean {
        return try {
            getModelFile(context, fileName).delete()
        } catch (_: Exception) {
            false
        }
    }

    // â”€â”€ Network helpers â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    fun isOnMeteredNetwork(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.isActiveNetworkMetered
        } catch (_: Exception) {
            false   // fail-open = assume Wi-Fi
        }
    }

    /** Return the correct download URL for a given model file name. */
    fun downloadUrlFor(fileName: String): String = when (fileName) {
        PRIMARY_MODEL  -> PRIMARY_URL
        FALLBACK_MODEL -> FALLBACK_URL
        else           -> PRIMARY_URL
    }
}

