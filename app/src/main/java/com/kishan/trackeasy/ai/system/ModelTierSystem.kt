package com.kishan.trackeasy.ai.system

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.StatFs
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.legacy.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import java.io.File

enum class ModelTier {
    PRIMARY,
    FALLBACK,
    RULE_ONLY
}

data class ModelSpec(
        val tier: ModelTier,
        val displayName: String,
        val fileName: String,
        val downloadUrl: String,
        val sizeMB: Int,
        val description: String,
        val minRamGb: Double,
        val minStorageGb: Double
)

object ModelTierSystem {

    val PRIMARY_SPEC =
            ModelSpec(
                    tier = ModelTier.PRIMARY,
                    displayName = "Gemma 3 1B-Full AI",
                    fileName = "gemma3-1b-it-int4.task",
                    downloadUrl =
                            "https://github.com/kishanpokal/Models/releases/download/V-1.0.0/gemma3-1b-it-int4.task",
                    sizeMB = 892,
                    description =
                            "Most intelligent. Best financial insights and natural conversation.",
                    minRamGb = 4.0,
                    minStorageGb = 1.5
            )

    val FALLBACK_SPEC =
            ModelSpec(
                    tier = ModelTier.FALLBACK,
                    displayName = "Gemma 3 270M-Lite AI",
                    fileName = "gemma3-270m-it-q8.task",
                    downloadUrl =
                            "https://github.com/kishanpokal/Models/releases/download/V-1.0.0/gemma3-270m-it-q8.task",
                    sizeMB = 240,
                    description = "Fast and efficient. Great for common finance queries.",
                    minRamGb = 2.0,
                    minStorageGb = 0.5
            )

    val RULE_ONLY_SPEC =
            ModelSpec(
                    tier = ModelTier.RULE_ONLY,
                    displayName = "Smart Rules” No Download",
                    fileName = "",
                    downloadUrl = "",
                    sizeMB = 0,
                    description = "Instant responses. Works offline. No storage needed.",
                    minRamGb = 0.0,
                    minStorageGb = 0.0
            )

    fun getAvailableTiers(context: Context): List<ModelSpec> {
        val ram = getRamGb(context)
        val storage = getFreeStorageGb(context)
        val isApi28Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        val available = mutableListOf<ModelSpec>()
        if (isApi28Plus && ram >= 4.0 && storage >= 1.5) available.add(PRIMARY_SPEC)
        if (isApi28Plus && ram >= 2.0 && storage >= 0.5) available.add(FALLBACK_SPEC)
        available.add(RULE_ONLY_SPEC)

        return available
    }

    fun getRecommendedTier(context: Context): ModelSpec {
        val tiers = getAvailableTiers(context)
        return when {
            tiers.any { it.tier == ModelTier.PRIMARY } -> PRIMARY_SPEC
            tiers.any { it.tier == ModelTier.FALLBACK } -> FALLBACK_SPEC
            else -> RULE_ONLY_SPEC
        }
    }

    private fun getRamGb(context: Context): Double {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mem = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        return mem.totalMem / (1024.0 * 1024.0 * 1024.0)
    }

    private fun getFreeStorageGb(context: Context): Double {
        val stat = StatFs(context.filesDir.absolutePath)
        return stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
    }

    fun getModelFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "ai_models")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName)
    }

    fun isModelDownloaded(context: Context, spec: ModelSpec): Boolean {
        if (spec.tier == ModelTier.RULE_ONLY) return true
        val file = getModelFile(context, spec.fileName)
        return file.exists() && file.length() > 10 * 1024 * 1024
    }

    /**
     * Validates that the file is a plausible .task bundle.
     * Note: MediaPipe .task files may have metadata prepended before zip content,
     * so we cannot simply check the first 4 bytes for the ZIP magic number.
     * Instead we just verify the file is large enough and let MediaPipe handle
     * format validation when it loads the model.
     */
    fun isValidTaskFile(file: File): Boolean {
        return file.exists() && file.length() > 1024
    }

    fun deleteModel(context: Context, spec: ModelSpec): Boolean {
        return try {
            getModelFile(context, spec.fileName).delete()
        } catch (_: Exception) {
            false
        }
    }

    fun isMeteredNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.isActiveNetworkMetered
    }

    fun saveChosenTier(context: Context, uid: String, tier: ModelTier) {
        context.getSharedPreferences("ai_model_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("chosen_tier_$uid", tier.name)
                .apply()
    }

    fun getChosenTier(context: Context, uid: String): ModelTier? {
        val saved =
                context.getSharedPreferences("ai_model_prefs", Context.MODE_PRIVATE)
                        .getString("chosen_tier_$uid", null)
        return saved?.let { runCatching { ModelTier.valueOf(it) }.getOrNull() }
    }
}
