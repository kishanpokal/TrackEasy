package com.kishan.trackeasy.ai.engine

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.kishan.trackeasy.ai.system.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Wraps the MediaPipe on-device LLM Inference API (v0.10.33+).
 *
 * Uses the new Session-based architecture:
 * - LlmInference: engine-level (model path, max tokens)
 * - LlmInferenceSession: session-level (topK, temperature, etc.)
 */
class LlmInferenceEngine(private val context: Context) {

    companion object {
        private const val TAG = "LlmEngine"

        fun buildFinancePromptStatic(
                intent: String,
                anonymizedSummary: String,
                userQuery: String,
                additionalContext: String = ""
        ): String =
                buildFinancePromptInternal(intent, anonymizedSummary, userQuery, additionalContext)

        private fun buildFinancePromptInternal(
                intent: String,
                anonymizedSummary: String,
                userQuery: String,
                additionalContext: String = ""
        ): String {
            return """You are TrackEasy AI, a smart personal finance assistant built into a mobile app.
You have access to the user's anonymized financial data shown below.
ALWAYS be concise (2-4 sentences). NEVER repeat numbers from the data — interpret them.
Be encouraging and actionable. Use simple language.

Financial Data: $anonymizedSummary
${if (additionalContext.isNotEmpty()) "Extra Context: $additionalContext" else ""}
User said: "$userQuery"
Intent: $intent

Respond with helpful, personalized financial advice based on the data above:"""
        }

        fun buildBudgetAdvisorPrompt(anonymizedSummary: String): String {
            return """You are TrackEasy AI. The user wants a personalized budget plan.
$anonymizedSummary

Suggest a practical monthly budget using the 50/30/20 rule.
Customize the category suggestions based on their actual spending habits.
Keep it to 3-4 sentences. Be specific and actionable."""
        }

        fun buildFullReportPrompt(anonymizedSummary: String): String {
            return """You are TrackEasy AI analyzing a user's complete month.
$anonymizedSummary

Write a 4-sentence monthly review:
- Sentence 1: Overall assessment (healthy/needs attention)
- Sentence 2: The one category that stands out most
- Sentence 3: How their savings rate compares to the 20% goal
- Sentence 4: One concrete recommendation for next month
Be personal and encouraging. Do not mention exact numbers."""
        }

        fun buildComparisonPrompt(anonymizedSummary: String): String {
            return """You are TrackEasy AI comparing two time periods.
$anonymizedSummary

In 2-3 sentences, explain what drove the difference and whether the trend is positive or concerning.
Give one recommendation based on this comparison."""
        }

        fun buildPredictionPrompt(anonymizedSummary: String): String {
            return """You are TrackEasy AI predicting next month's expenses.
$anonymizedSummary

In 2-3 sentences: explain the prediction, name the biggest variable, and suggest how to come in under budget next month."""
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
                    throw Exception(
                            "Model file missing or too small at $modelPath (exists=${modelFile.exists()}, size=${modelFile.length()})"
                    )
                }

                Log.d(TAG, "File size verified: ${modelFile.length()} bytes")

                // Engine-level options (model loading)
                val engineOptions =
                        LlmInference.LlmInferenceOptions.builder()
                                .setModelPath(modelPath)
                                .setMaxTokens(2048)
                                .build()

                Log.d(TAG, "Creating LlmInference engine...")
                val engine = LlmInference.createFromOptions(context, engineOptions)
                llmInference = engine

                // Session-level options (sampling parameters)
                val sessionOptions =
                        LlmInferenceSession.LlmInferenceSessionOptions.builder()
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

    // -- Generate response with 15-second timeout --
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
        try {
            llmSession = null
        } catch (_: Exception) {}
        try {
            llmInference?.close()
        } catch (_: Exception) {}
        llmInference = null
        isReady = false
    }

    // -- Prompt builder (instance version) --
    fun buildFinancePrompt(
            intent: String,
            anonymizedSummary: String,
            userQuery: String,
            additionalContext: String = ""
    ): String {
        return buildFinancePromptInternal(intent, anonymizedSummary, userQuery, additionalContext)
    }
}
