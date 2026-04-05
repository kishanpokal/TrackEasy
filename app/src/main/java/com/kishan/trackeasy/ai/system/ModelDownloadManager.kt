package com.kishan.trackeasy.ai.system

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import android.content.Context
import android.util.Log
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class ModelDownloadManager(
    private val context: Context,
    private val uid: String
) {
    companion object {
        private const val TAG = "ModelDownload"
    }

    @Volatile
    private var isCancelled = false

    suspend fun download(
        spec: ModelSpec,
        onProgress: (percent: Int, downloadedMb: Float, totalMb: Float) -> Unit
    ): Result<Unit> {
        return try {
            val destFile = ModelTierSystem.getModelFile(context, spec.fileName)
            Log.d(TAG, "Starting download: ${spec.downloadUrl}")
            Log.d(TAG, "Destination: ${destFile.absolutePath}")

            var conn: HttpURLConnection? = null
            var currentUrl = spec.downloadUrl
            var redirects = 0

            while (redirects < 5) {
                val url = URL(currentUrl)
                conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 20_000
                conn.readTimeout = 120_000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("User-Agent", "TrackEasy-Android/1.0")
                conn.setRequestProperty("Accept-Encoding", "identity")
                conn.connect()

                val code = conn.responseCode
                Log.d(TAG, "Redirect #$redirects: HTTP $code from $currentUrl")

                if (code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 || code == 308) {
                    val location = conn.getHeaderField("Location")
                    if (location != null) {
                        currentUrl = location
                        redirects++
                        conn.disconnect()
                        continue
                    }
                }
                break
            }

            if (conn == null || conn.responseCode !in 200..299) {
                return Result.failure(Exception("Server returned HTTP ${conn?.responseCode}"))
            }

            val totalBytes = conn.contentLengthLong
            val contentType = conn.contentType ?: "unknown"
            Log.d(TAG, "Connected! totalBytes=$totalBytes, contentType=$contentType, finalUrl=$currentUrl")

            // Sanity check: if GitHub returned an HTML error page instead of the binary
            if (contentType.contains("text/html", ignoreCase = true)) {
                conn.disconnect()
                return Result.failure(Exception(
                    "Server returned HTML instead of model file. The file may not exist on the server. Content-Type: $contentType"
                ))
            }

            var downloadedBytes = 0L

            conn.inputStream.buffered(32 * 1024).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        if (isCancelled) {
                            destFile.delete()
                            return Result.failure(Exception("Download cancelled by user"))
                        }
                        output.write(buf, 0, n)
                        downloadedBytes += n
                        if (totalBytes > 0) {
                            val pct = ((downloadedBytes.toFloat() / totalBytes) * 100).toInt()
                            val dlMb = downloadedBytes / (1024f * 1024f)
                            val totMb = totalBytes / (1024f * 1024f)
                            onProgress(pct, dlMb, totMb)
                        }
                    }
                    output.flush()
                }
            }
            conn.disconnect()

            Log.d(TAG, "Download complete. Bytes written: $downloadedBytes")
            Log.d(TAG, "File exists: ${destFile.exists()}, size: ${destFile.length()} bytes")

            // Read first 4 bytes to check zip header
            if (destFile.exists() && destFile.length() >= 4) {
                val header = ByteArray(4)
                destFile.inputStream().use { it.read(header) }
                Log.d(TAG, "File header: ${header.map { "0x${(it.toInt() and 0xFF).toString(16)}" }}")
                Log.d(TAG, "Is valid zip: ${ModelTierSystem.isValidTaskFile(destFile)}")
            }

            val isValid = ModelTierSystem.isModelDownloaded(context, spec)
            Log.d(TAG, "isModelDownloaded check: $isValid (exists=${destFile.exists()}, size=${destFile.length()}, minSize=${10*1024*1024})")

            if (!isValid) {
                val reason = when {
                    !destFile.exists() -> "File does not exist after download"
                    destFile.length() <= 10 * 1024 * 1024 -> "File too small: ${destFile.length()} bytes (need >10MB)"
                    !ModelTierSystem.isValidTaskFile(destFile) -> "Not a valid .task file (zip header check failed)"
                    else -> "Unknown verification failure"
                }
                Log.e(TAG, "Verification FAILED: $reason")
                destFile.delete()
                return Result.failure(Exception("Download verification failed: $reason"))
            }

            Log.d(TAG, "Verification passed! Model ready.")
            ModelTierSystem.saveChosenTier(context, uid, spec.tier)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Download failed: ${e.message}", e)
            try {
                ModelTierSystem.getModelFile(context, spec.fileName).delete()
            } catch (_: Exception) {}
            Result.failure(e)
        }
    }

    fun cancelDownload() {
        isCancelled = true
    }
}
