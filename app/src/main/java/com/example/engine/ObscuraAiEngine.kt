package com.example.engine

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "ObscuraAiEngine"
private const val MODEL_ULTRA_FAST = "gemini-3.5-flash-lite"
private const val MODEL_FLASH = "gemini-3.8-flash"

/**
 * Obscura MCP Agent & Automatic Search-Grounded Fallback Engine backed by Firebase AI Logic.
 * Uses ultra-fast gemini-3.5-flash-lite for instant Bangla/English MCP chat & batch summaries,
 * and gemini-3.8-flash for Search Grounding fallback and structured JSON extraction.
 */
class ObscuraAiEngine(private val appContext: Context) {

    private fun verifyFirebaseInitialized() {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        val ready = runCatching { FirebaseApp.getInstance() }.isSuccess
        if (!ready) {
            throw IllegalStateException(
                "FirebaseApp is not initialized. Your APK was built without app/google-services.json. Copy app/google-services.json into your GitHub repo's app/ folder (or download the APK directly from AI Studio) and rebuild."
            )
        }
    }

    private val mcpAgentModel by lazy {
        verifyFirebaseInitialized()
        Firebase.ai.generativeModel(
            modelName = MODEL_ULTRA_FAST,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 1024
            }
        )
    }

    private val groundedSearchModel by lazy {
        verifyFirebaseInitialized()
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH,
            tools = listOf(Tool.googleSearch())
        )
    }

    private val jsonExtractionModel by lazy {
        verifyFirebaseInitialized()
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
            }
        )
    }

    /**
     * Layer 2 Automatic AI Fallback: Uses Gemini with Google Search Grounding
     * whenever a website blocks direct/proxy fetching so the user never sees a dead screen.
     */
    suspend fun fetchWithSearchGrounding(url: String): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val prompt = """
            You are Obscura AI Browser's Search-Grounded Stealth Fallback Engine.
            Direct HTTP/proxy fetch for this URL was blocked or returned no content: $url
            Use Google Search Grounding to retrieve accurate, up-to-date information about this exact webpage or domain.
            Return a clean, structured Markdown report with:
            - A `# Page Title` heading on line 1
            - Key overview, main content, current facts/prices/headings/links available for this URL
            - Clear bullet points and tables if relevant
            Do not apologize or mention inability to browse; provide the best grounded stealth reader brief for the target URL.
        """.trimIndent()

        try {
            val response = withTimeout(45_000L) {
                groundedSearchModel.generateContent(prompt)
            }
            val markdown = response.text?.trim().orEmpty()
            if (markdown.isNotBlank()) {
                val firstHeading = markdown.lines()
                    .firstOrNull { it.startsWith("# ") }
                    ?.removePrefix("# ")
                    ?.trim()
                    .orEmpty()
                    .ifEmpty { url }
                Result.success(firstHeading to markdown)
            } else {
                Result.failure(IllegalStateException("Search-grounded fallback returned empty content."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Grounded fallback timed out for $url", e)
            Result.failure(Exception("AI Search Fallback timed out. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Grounded fallback failed for $url", e)
            Result.failure(e)
        }
    }

    /**
     * Ultra-fast streaming MCP Agent in Bangla or English grounded on the active page's
     * Markdown and links. Uses gemini-3.5-flash-lite with a snappy 10s SSE-stall fallback.
     */
    fun streamMcpCommand(
        command: String,
        activePage: FetchedPage?,
        extractedData: ExtractedDataBundle
    ): Flow<String> = flow {
        val pageContext = if (activePage != null) {
            val linksSample = extractedData.links.take(20)
                .joinToString("\n") { "- ${it.text}: ${it.href}" }
            """
            URL: ${activePage.finalUrl}
            TITLE: ${activePage.title}
            CONTENT:
            ${activePage.cleanMarkdown.take(6_500)}
            LINKS:
            $linksSample
            """.trimIndent()
        } else {
            "No webpage is currently loaded. Answer directly and concisely."
        }

        val prompt = """
            You are Obscura MCP Agent inside Obscura AI Browser.
            Reply quickly, concisely, and accurately in the exact language the user used (Bangla or English).
            $pageContext

            USER: $command
        """.trimIndent()

        val accumulated = StringBuilder()
        var streamStalled = false

        try {
            withTimeout(10_000L) {
                mcpAgentModel.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            if (accumulated.isBlank()) {
                Log.w(TAG, "SSE stream stalled >10s; falling back to unary generateContent", e)
                streamStalled = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isBlank()) {
                Log.w(TAG, "SSE stream error (${e.localizedMessage}); trying unary generateContent", e)
                streamStalled = true
            } else {
                throw e
            }
        }

        if (streamStalled && accumulated.isBlank()) {
            try {
                val response = withTimeout(35_000L) {
                    mcpAgentModel.generateContent(prompt)
                }
                val unaryText = response.text?.trim().orEmpty()
                if (unaryText.isNotBlank()) {
                    accumulated.append(unaryText)
                    emit(unaryText)
                } else {
                    throw IllegalStateException("MCP Agent returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "MCP Agent unary fallback timed out", e)
                throw Exception("MCP Agent timed out. Please check your internet connection and retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MCP Agent unary fallback failed", e)
                throw e
            }
        } else if (accumulated.isBlank()) {
            throw IllegalStateException("MCP Agent returned an empty response.")
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Generates raw valid JSON from the active page based on a custom user extraction schema prompt.
     */
    suspend fun extractCustomJson(instruction: String, activePage: FetchedPage): Result<String> = withContext(Dispatchers.IO) {
        val prompt = """
            Extract structured JSON from this webpage. Output ONLY raw valid JSON.
            URL: ${activePage.finalUrl}
            TITLE: ${activePage.title}
            REQUEST: $instruction
            CONTENT:
            ${activePage.cleanMarkdown.take(9_000)}
        """.trimIndent()

        try {
            val response = withTimeout(45_000L) {
                jsonExtractionModel.generateContent(prompt)
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("Gemini returned empty JSON."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "JSON extraction timed out", e)
            Result.failure(Exception("JSON extraction timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "JSON extraction failed", e)
            Result.failure(e)
        }
    }

    /**
     * Ultra-fast AI summary used by Batch URL Runner and Automation Workflow AI Extract steps.
     */
    suspend fun summarizeOrExtract(instruction: String, url: String, contentText: String): Result<String> = withContext(Dispatchers.IO) {
        val prompt = """
            URL: $url
            Task: $instruction
            Content:
            ${contentText.take(6_500)}
        """.trimIndent()

        try {
            val response = withTimeout(35_000L) {
                mcpAgentModel.generateContent(prompt)
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) Result.success(text)
            else Result.failure(IllegalStateException("Empty AI output."))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI batch/workflow call timed out", e)
            Result.failure(Exception("AI task timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI batch/workflow call failed", e)
            Result.failure(e)
        }
    }
}
