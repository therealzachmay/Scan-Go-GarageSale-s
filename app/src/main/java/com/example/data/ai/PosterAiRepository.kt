package com.example.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PosterAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class PolishedPosterCopy(
    val headline: String,
    val highlights: List<String>,
    val parkingTip: String
)

class PosterAiRepository {

    private val polishSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Ultra-short 2 to 5 word uppercase street poster headline readable at 30 mph"),
            "highlights" to Schema.array(
                items = Schema.string(),
                description = "Up to 4 short 1 to 3 word highlight tags"
            ),
            "parkingTip" to Schema.string(description = "One short curbside parking or direction tip under 12 words")
        )
    )

    private fun polishConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = polishSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPolishModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = polishConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackPolishModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = polishConfig(ThinkingLevel.MINIMAL)
        )
    }

    // High-thinking coach model for deep pricing, sign placement & weather strategy
    private val primaryCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            }
        )
    }

    private val fallbackCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun polishPosterCopy(
        currentTitle: String,
        itemsNote: String,
        address: String
    ): Result<PolishedPosterCopy> {
        val prompt = """
            You are a roadside signage designer for a neighborhood garage sale app.
            Turn these host notes into an ultra-legible street poster readable by drivers passing at 30 mph.
            Keep the headline to 2 to 5 uppercase words max. Return up to 4 crisp item tags (1-3 words each).
            Host draft headline: ${currentTitle.ifBlank { "Garage Sale" }}
            Items / notes: ${itemsNote.ifBlank { "Furniture, tools, clothes, decor" }}
            Address context: ${address.ifBlank { "Residential street" }}
        """.trimIndent()

        return try {
            val jsonString = runWithFallback(primaryPolishModel, fallbackPolishModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val json = JSONObject(jsonString)
            val headline = json.optString("headline", "GARAGE SALE").trim().uppercase().take(48)
            val arr = json.optJSONArray("highlights")
            val tags = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val value = arr.optString(i).trim()
                        if (value.isNotBlank()) add(value.take(28))
                    }
                }
            }.take(4)
            val tip = json.optString("parkingTip", "").trim().take(120)
            Result.success(PolishedPosterCopy(headline, tags, tip))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Polish copy timed out", e)
            Result.failure(Exception("AI took too long to respond. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Polish copy failed", e)
            Result.failure(e)
        }
    }

    suspend fun streamStrategyAdvice(
        question: String,
        saleContext: String,
        onChunk: (String) -> Unit
    ): Result<String> {
        val prompt = """
            You are an expert garage sale host strategist for Scan & Go GarageSale's.
            Sale details: $saleContext
            Host question: $question
            Give practical, concise, well-organized advice covering sign placement, pricing tiers, timing, rain backups, and how to maximize QR scans. Keep it under 220 words.
        """.trimIndent()

        return try {
            val fullText = runWithFallback(primaryCoachModel, fallbackCoachModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
                buffer.toString()
            }
            if (fullText.isBlank()) {
                Result.failure(IllegalStateException("AI Coach returned an empty response."))
            } else {
                Result.success(fullText)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Strategy coach timed out", e)
            Result.failure(Exception("Strategy Coach timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Strategy coach failed", e)
            Result.failure(e)
        }
    }
}
