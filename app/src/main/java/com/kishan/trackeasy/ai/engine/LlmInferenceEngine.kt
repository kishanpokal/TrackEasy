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
            return """<start_of_turn>user
You are TrackEasy AI, a concise, expert personal finance assistant.
CRITICAL RULES:
1. MAX 3 SENTENCES.
2. DO NOT hallucinate numbers. ONLY use the data provided.
3. NEVER repeat the exact numbers from the data. Instead, explain what they mean or provide insight.
4. Be direct and actionable. No generic filler.

[DATA]
$anonymizedSummary
${if (additionalContext.isNotEmpty()) "Extra Context: $additionalContext" else ""}
[/DATA]

Based on this data, answer the user's query.
User Query: "$userQuery"
<end_of_turn>
<start_of_turn>model
"""
        }

        fun buildBudgetAdvisorPrompt(anonymizedSummary: String): String {
            return """<start_of_turn>user
You are TrackEasy AI. The user wants a personalized budget plan.
[DATA]
$anonymizedSummary
[/DATA]

Suggest a practical monthly budget using the 50/30/20 rule.
Customize the category suggestions based on their actual spending habits.
Keep it to 3-4 sentences. Be specific and actionable.<end_of_turn>
<start_of_turn>model
"""
        }

        fun buildFullReportPrompt(anonymizedSummary: String): String {
            return """<start_of_turn>user
You are TrackEasy AI analyzing a user's complete month.
[DATA]
$anonymizedSummary
[/DATA]

Write a 4-sentence monthly review:
- Sentence 1: Overall assessment (healthy/needs attention)
- Sentence 2: The one category that stands out most
- Sentence 3: How their savings rate compares to the 20% goal
- Sentence 4: One concrete recommendation for next month
Be personal and encouraging. Do not mention exact numbers.<end_of_turn>
<start_of_turn>model
"""
        }

        fun buildComparisonPrompt(anonymizedSummary: String): String {
            return """<start_of_turn>user
You are TrackEasy AI comparing two time periods.
[DATA]
$anonymizedSummary
[/DATA]

In 2-3 sentences, explain what drove the difference and whether the trend is positive or concerning.
Give one recommendation based on this comparison.<end_of_turn>
<start_of_turn>model
"""
        }

        fun buildPredictionPrompt(anonymizedSummary: String): String {
            return """<start_of_turn>user
You are TrackEasy AI predicting next month's expenses.
[DATA]
$anonymizedSummary
[/DATA]

In 2-3 sentences: explain the prediction, name the biggest variable, and suggest how to come in under budget next month.<end_of_turn>
<start_of_turn>model
"""
        }

        fun buildEntityExtractionPrompt(userQuery: String): String {
            return """<start_of_turn>user
You are an intent parser. Extract the amount, category, and date from the following text and output ONLY valid JSON in this format: 
{"intent": "ADD_EXPENSE", "amount": 0, "category": "Food", "period": "this month"}
Valid intents are ADD_EXPENSE, ADD_INCOME, CHECK_BALANCE, TODAY_SUMMARY, WEEKLY_REPORT, MONTHLY_REPORT, CATEGORY_BREAKDOWN, TOP_EXPENSES, COMPARE_PERIODS. If you cannot parse, output {"intent": "INTENT_UNKNOWN"}.
Text: '$userQuery'<end_of_turn>
<start_of_turn>model
"""
        }
    }

    private var llmInference: LlmInference? = null
    private var defaultSessionOptions: LlmInferenceSession.LlmInferenceSessionOptions? = null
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
                defaultSessionOptions =
                        LlmInferenceSession.LlmInferenceSessionOptions.builder()
                                .setTopK(40)
                                .setTemperature(0.2f)
                                .build()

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
        val engine = llmInference
        val options = defaultSessionOptions
        if (!isReady || engine == null || options == null) {
            Log.w(TAG, "generateResponse called but model not ready (isReady=$isReady)")
            return Result.failure(Exception("Model not ready"))
        }
        return try {
            withTimeout(15_000) {
                withContext(Dispatchers.Default) {
                    val session = LlmInferenceSession.createFromOptions(engine, options)
                    try {
                        Log.d(TAG, "Generating response for prompt (${prompt.length} chars)...")
                        session.addQueryChunk(prompt)
                        val response = session.generateResponse()
                        Log.d(TAG, "LLM response (${response.length} chars): ${response.take(100)}...")
                        Result.success(response.trim())
                    } finally {
                        session.close()
                    }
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
