package com.kishan.trackeasy.ai.engine

import com.kishan.trackeasy.ai.system.*
import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Wraps the MediaPipe on-device LLM Inference API (v0.10.33+).
 *
 * Uses the new Session-based architecture:
 *   - LlmInference: engine-level (model path, max tokens)
 *   - LlmInferenceSession: session-level (topK, temperature, etc.)
 */
class LlmInferenceEngine(private val context: Context) {

    companion object {
        private const val TAG = "LlmEngine"

        fun buildFinancePromptStatic(
            intent: String,
            anonymizedSummary: String,
            userQuery: String
        ): String = buildFinancePromptInternal(intent, anonymizedSummary, userQuery)

        private fun buildFinancePromptInternal(
            intent: String,
            anonymizedSummary: String,
            userQuery: String
        ): String {
            return """You are a helpful personal finance assistant inside a mobile app called TrackEasy. Answer briefly (2-3 sentences max).
Context: $anonymizedSummary
User asked: $userQuery
Intent detected: $intent
Give a helpful, encouraging response. Do not repeat the numbers back. Focus on actionable advice."""
        }
    }

    private var llmInference: LlmInference? = null
    private var llmSession: LlmInferenceSession? = null
    private var isReady = false

    // -- Initialize once after model download --
    suspend fun initialize(modelFileName: String): Result<Unit> {
        return try {
            withContext(Dispatchers.IO) {
                val modelFile = ModelTierSystem.getModelFile(context, modelFileName)
                val modelPath = modelFile.absolutePath
                Log.d(TAG, "Initializing model: $modelPath")
                Log.d(TAG, "File exists: ${modelFile.exists()}, size: ${modelFile.length()} bytes")

                if (!modelFile.exists() || modelFile.length() < 1024) {
                    throw Exception("Model file missing or too small at $modelPath (exists=${modelFile.exists()}, size=${modelFile.length()})")
                }

                Log.d(TAG, "File size verified: ${modelFile.length()} bytes")

                // Engine-level options (model loading)
                val engineOptions = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(256)
                    .build()

                Log.d(TAG, "Creating LlmInference engine...")
                val engine = LlmInference.createFromOptions(context, engineOptions)
                llmInference = engine

                // Session-level options (sampling parameters)
                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTopK(40)
                    .setTemperature(0.2f)
                    .build()

                Log.d(TAG, "Creating LlmInferenceSession...")
                llmSession = LlmInferenceSession.createFromOptions(engine, sessionOptions)

                isReady = true
                Log.d(TAG, "Model loaded successfully! isReady=true")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Model init FAILED: ${e.message}", e)
            isReady = false
            Result.failure(e)
        }
    }

    fun isReady(): Boolean = isReady

    // -- Generate response with 10-second timeout --
    suspend fun generateResponse(prompt: String): Result<String> {
        val session = llmSession
        if (!isReady || session == null) {
            Log.w(TAG, "generateResponse called but model not ready (isReady=$isReady)")
            return Result.failure(Exception("Model not ready"))
        }
        return try {
            withTimeout(15_000) {
                withContext(Dispatchers.Default) {
                    Log.d(TAG, "Generating response for prompt (${prompt.length} chars)...")
                    session.addQueryChunk(prompt)
                    val response = session.generateResponse()
                    Log.d(TAG, "LLM response (${response.length} chars): ${response.take(100)}...")
                    Result.success(response.trim())
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "generateResponse failed: ${e.message}")
            Result.failure(e)
        }
    }

    // -- Release model resources --
    fun release() {
        try { llmSession = null } catch (_: Exception) {}
        try { llmInference?.close() } catch (_: Exception) {}
        llmInference = null
        isReady = false
    }

    // -- Prompt builder (instance version) --
    fun buildFinancePrompt(intent: String, anonymizedSummary: String, userQuery: String): String {
        return buildFinancePromptInternal(intent, anonymizedSummary, userQuery)
    }
}

