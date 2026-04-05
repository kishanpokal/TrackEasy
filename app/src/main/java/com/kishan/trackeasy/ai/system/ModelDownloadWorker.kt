package com.kishan.trackeasy.ai.system

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * WorkManager [CoroutineWorker] that downloads the AI model file.
 *
 * Key design decisions:
 *  â€¢ Runs as an **expedited / foreground** work so it survives app minimization
 *    and process death.
 *  â€¢ Shows a persistent notification with download progress.
 *  â€¢ Writes progress to SharedPreferences so the UI can observe it
 *    (cheap polling with a LaunchedEffect timer).
 *  â€¢ On failure: partial file is deleted; status set to "failed".
 *  â€¢ On success: status set to "done" and Firestore updated.
 */
class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_MODEL_URL      = "model_url"
        const val KEY_MODEL_FILENAME = "model_filename"
        const val KEY_UID            = "uid"

        const val PREFS_NAME            = "ai_model_prefs"
        const val KEY_DOWNLOAD_PROGRESS = "ai_download_progress"
        const val KEY_DOWNLOAD_STATUS   = "ai_download_status"
        const val DOWNLOAD_WORK_TAG     = "ai_model_download"

        private const val CHANNEL_ID   = "ai_download_channel"
        private const val NOTIFICATION_ID = 42

        /** Enqueue a one-time download request. */
        fun enqueue(
            context: Context,
            modelUrl: String,
            modelFileName: String,
            uid: String
        ) {
            val data = workDataOf(
                KEY_MODEL_URL      to modelUrl,
                KEY_MODEL_FILENAME to modelFileName,
                KEY_UID            to uid
            )

            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(data)
                .addTag(DOWNLOAD_WORK_TAG)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    DOWNLOAD_WORK_TAG,
                    ExistingWorkPolicy.KEEP,   // don't restart if already running
                    request
                )
        }

        /** Cancel any running download. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context)
                .cancelUniqueWork(DOWNLOAD_WORK_TAG)
        }
    }

    private val prefs = applicationContext.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    // â”€â”€ Entry point â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val modelUrl      = inputData.getString(KEY_MODEL_URL)      ?: return@withContext Result.failure()
        val modelFileName = inputData.getString(KEY_MODEL_FILENAME) ?: return@withContext Result.failure()
        val uid           = inputData.getString(KEY_UID)            ?: return@withContext Result.failure()

        setStatus("downloading")
        setProgress(0)

        try {
            // Show foreground notification
            setForeground(createForegroundInfo(0))

            val destFile = ModelTierSystem.getModelFile(applicationContext, modelFileName)
            
            var connection: HttpURLConnection? = null
            var currentUrl = modelUrl
            var redirects = 0
            
            while (redirects < 5) {
                val url = URL(currentUrl)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout    = 60_000
                    instanceFollowRedirects = false // Handle cross-domain redirects manually
                    setRequestProperty("User-Agent", "TrackEasy/1.0 (Android; ModelDownloader)")
                    setRequestProperty("Accept-Encoding", "identity") // avoid gzip for correct length
                }
                connection.connect()
                
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_TEMP || 
                    code == HttpURLConnection.HTTP_MOVED_PERM || 
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 || code == 308) {
                    val location = connection.getHeaderField("Location")
                    if (location != null) {
                        currentUrl = location
                        redirects++
                        continue
                    }
                }
                break
            }
            
            if (connection == null || connection.responseCode !in 200..299) {
                throw Exception("Failed with HTTP code ${connection?.responseCode}")
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L

            connection.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytes: Int
                    while (input.read(buffer).also { bytes = it } != -1) {
                        // Check if worker was cancelled
                        if (isStopped) {
                            destFile.delete()
                            setStatus("idle")
                            setProgress(0)
                            return@withContext Result.failure()
                        }

                        output.write(buffer, 0, bytes)
                        downloadedBytes += bytes

                        if (totalBytes > 0) {
                            val progress = ((downloadedBytes.toFloat() / totalBytes) * 100).toInt()
                            setProgress(progress)

                            // Update notification every ~2%
                            if (progress % 2 == 0) {
                                setForeground(createForegroundInfo(progress))
                            }
                        }
                    }
                }
            }

            // Verify downloaded file based on some minimal size (e.g. 1MB)
            if (!destFile.exists() || destFile.length() < 1024 * 1024) {
                destFile.delete()
                setStatus("failed")
                return@withContext Result.failure()
            }

            // Mark done
            setProgress(100)
            setStatus("done")

            // Update Firestore
            val consent = ModelConsentManager(applicationContext, uid)
            consent.recordDownloadComplete()

            Result.success()
        } catch (e: Exception) {
            // Clean up partial file
            try {
                val modelFile = ModelTierSystem.getModelFile(applicationContext, modelFileName)
                if (modelFile.exists()) modelFile.delete()
            } catch (_: Exception) {}

            setStatus("failed")
            Result.failure()
        }
    }

    // â”€â”€ Notification (foreground service info) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private fun createForegroundInfo(progress: Int): ForegroundInfo {
        createNotificationChannel()

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading AI Model")
            .setContentText(if (progress < 100) "Progress: $progress%" else "Download complete")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, progress == 0)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AI Model Download",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress while downloading the AI model"
            }
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    // â”€â”€ Progress helpers (shared via SharedPreferences) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private fun setProgress(progress: Int) {
        prefs.edit().putInt(KEY_DOWNLOAD_PROGRESS, progress).apply()
    }

    private fun setStatus(status: String) {
        prefs.edit().putString(KEY_DOWNLOAD_STATUS, status).apply()
    }
}

