package com.example.data.firebase

import android.util.Log
import com.example.data.model.AiActionPlan
import com.example.data.model.ScamAnalysisResult
import com.example.data.model.ZyroActionType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ZyroAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

class ZyroAiService {

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "actionType" to Schema.enumeration(
                values = ZyroActionType.entries.map { it.name },
                description = "The classified Android action or AI response type."
            ),
            "target" to Schema.string(
                description = "Primary target: app name, contact name/number, URL/query, destination, 'on'/'off', 'play'/'pause'/'next'/'previous', 'silent'/'vibrate'/'normal', or alarm label."
            ),
            "secondaryValue" to Schema.string(
                description = "Message text for SMS/reminders, or extra context."
            ),
            "numericValue" to Schema.integer(
                description = "Percentage 0-100 for brightness/volume, or minutes for timer, or -1 if unused."
            ),
            "scheduleDelayMinutes" to Schema.integer(
                description = "If SCHEDULE_ORDER is chosen and relative delay is given (e.g. 'in 10 minutes'), put minutes here; else 0."
            ),
            "scheduleTime24h" to Schema.string(
                description = "If SCHEDULE_ORDER or SET_ALARM specifies clock time, format as HH:mm (24h, e.g. '16:00'); else empty string."
            ),
            "replyText" to Schema.string(
                description = "Concise, helpful, natural spoken response for Zyro to say back to the user."
            ),
            "requiresSensitiveConfirmation" to Schema.boolean(
                description = "True for immediate outgoing calls, SMS sending, or critical security setting changes."
            )
        ),
        optionalProperties = listOf("secondaryValue", "numericValue", "scheduleDelayMinutes", "scheduleTime24h")
    )

    private val scamInspectorSchema = Schema.obj(
        properties = mapOf(
            "riskLevel" to Schema.enumeration(
                values = listOf("SAFE", "SUSPICIOUS", "HIGH_RISK", "CRITICAL"),
                description = "Overall security risk rating."
            ),
            "threatCategory" to Schema.string(
                description = "Category such as Phishing SMS, Robocall Scam, Malicious Link, Trojan App, or Clean."
            ),
            "summary" to Schema.string(
                description = "Clear, plain-English verdict explaining whether the artifact is safe or dangerous."
            ),
            "redFlags" to Schema.array(
                items = Schema.string(),
                description = "Specific indicators of compromise, urgency tactics, spoofing, or safe verification signals."
            ),
            "recommendedAction" to Schema.string(
                description = "Actionable advice on what the user should do immediately."
            )
        )
    )

    private fun commandConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = commandSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun scamConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scamInspectorSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val commandSystemInstruction = content {
        text(
            """
            You are Zyro, a futuristic Android AI voice command agent, device controller, and personal security shield.
            Classify the user's voice or text order into exactly one ZyroActionType JSON plan:
            - OPEN_APP: open an installed app (put app name in target).
            - CALL_CONTACT: immediate call to a contact or phone number (put name/number in target, requiresSensitiveConfirmation=true).
            - SEND_SMS: immediate SMS/text message (target=recipient name/number, secondaryValue=message body, requiresSensitiveConfirmation=true).
            - SCHEDULE_ORDER: timed future action like "call Rahul at 4:00 and say How are you" or "remind me in 15 minutes to check server" (target=contact/subject, secondaryValue=message/say body, scheduleTime24h="HH:mm" or scheduleDelayMinutes=N). Put the intended sub-action keyword ("CALL", "SMS", or "REMINDER") inside target prefix only if needed, or better: put contact name in target and set replyText confirming the scheduled order!
            - WEB_SEARCH: search the web (target=query).
            - NAVIGATE_MAPS: navigate/directions in Google Maps (target=destination).
            - TOGGLE_FLASHLIGHT: target="on" or "off" or "toggle".
            - SET_BRIGHTNESS: numericValue=0..100 (or target="up"/"down").
            - ADJUST_VOLUME: numericValue=0..100 or target="up"/"down"/"mute".
            - SET_RINGER_MODE: target="silent", "vibrate", or "normal".
            - TOGGLE_DND: target="on" or "off".
            - MEDIA_CONTROL: target="play", "pause", "next", or "previous".
            - SET_ALARM: scheduleTime24h="HH:mm", target=alarm label.
            - SET_TIMER: numericValue=minutes (or target=seconds), secondaryValue=label.
            - DEVICE_DIAGNOSTICS: inspect battery, storage, memory, connectivity, and permissions.
            - SECURITY_SCAN: run device threat shield scan.
            - AI_ANSWER: answer general questions, summarize, give advice, or converse clearly and concisely.
            Always respond with concise, natural spoken replyText suitable for Text-to-Speech.
            """.trimIndent()
        )
    }

    private val scamSystemInstruction = content {
        text(
            """
            You are Zyro Shield's cybersecurity analyst. Evaluate the submitted phone number, URL, SMS message, or app name for phishing, smishing, social engineering, spoofed domains, stalkerware/spyware, or scam patterns. Be objective, accurate, and actionable.
            """.trimIndent()
        )
    }

    private val primaryCommandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = commandConfig(ThinkingLevel.LOW),
            systemInstruction = commandSystemInstruction
        )
    }

    private val fallbackCommandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = commandConfig(ThinkingLevel.MINIMAL),
            systemInstruction = commandSystemInstruction
        )
    }

    private val primaryScamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = scamConfig(ThinkingLevel.LOW),
            systemInstruction = scamSystemInstruction
        )
    }

    private val fallbackScamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = scamConfig(ThinkingLevel.MINIMAL),
            systemInstruction = scamSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun classifyCommand(
        prompt: String,
        nowReadable: String,
        installedAppNames: List<String>,
        activeThreatCount: Int
    ): Result<AiActionPlan> {
        return try {
            val contextPrompt = buildString {
                appendLine("Current local time: $nowReadable")
                appendLine("Active security alerts on device: $activeThreatCount")
                if (installedAppNames.isNotEmpty()) {
                    appendLine("Sample installed apps: ${installedAppNames.take(40).joinToString(", ")}")
                }
                appendLine("User command: $prompt")
            }

            val jsonString = runWithFallback(primaryCommandModel, fallbackCommandModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(contextPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }

            val json = JSONObject(jsonString)
            val rawType = json.optString("actionType", "AI_ANSWER")
            val actionType = enumValues<ZyroActionType>().firstOrNull { it.name == rawType } ?: ZyroActionType.AI_ANSWER
            val plan = AiActionPlan(
                actionType = actionType,
                target = json.optString("target", ""),
                secondaryValue = json.optString("secondaryValue", ""),
                numericValue = json.optInt("numericValue", -1),
                scheduleDelayMinutes = json.optInt("scheduleDelayMinutes", 0),
                scheduleTime24h = json.optString("scheduleTime24h", ""),
                replyText = json.optString("replyText", "Done."),
                requiresSensitiveConfirmation = json.optBoolean("requiresSensitiveConfirmation", false)
            )
            Result.success(plan)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI command classification timed out", e)
            Result.failure(Exception("AI request timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI command classification failed", e)
            Result.failure(e)
        }
    }

    suspend fun analyzeThreat(artifactInput: String): Result<ScamAnalysisResult> {
        return try {
            val jsonString = runWithFallback(primaryScamModel, fallbackScamModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(
                    "Analyze this suspicious phone number, URL, SMS message, or app name:\n\n$artifactInput"
                ).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty analysis."))
            }

            val json = JSONObject(jsonString)
            val flagsArray = json.optJSONArray("redFlags")
            val flags = if (flagsArray != null) {
                (0 until flagsArray.length()).mapNotNull { idx -> flagsArray.optString(idx).takeIf { it.isNotBlank() } }
            } else emptyList()

            Result.success(
                ScamAnalysisResult(
                    riskLevel = json.optString("riskLevel", "SUSPICIOUS"),
                    threatCategory = json.optString("threatCategory", "Unclassified"),
                    summary = json.optString("summary", "Analysis complete."),
                    redFlags = flags,
                    recommendedAction = json.optString("recommendedAction", "Exercise caution.")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI threat analysis timed out", e)
            Result.failure(Exception("Threat analysis timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI threat analysis failed", e)
            Result.failure(e)
        }
    }
}
