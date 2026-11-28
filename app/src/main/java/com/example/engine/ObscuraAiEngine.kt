package com.example.engine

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
private const val MODEL_FLASH = "gemini-3.8-flash"

/**
 * Obscura MCP Agent & Automatic Search-Grounded Fallback Engine backed by Firebase AI Logic.
 * Supports Bangla & English natural language commands, structured JSON extraction,
 * batch page summarization, and automatic Google Search Grounding fallback.
 */
class ObscuraAiEngine {

    private fun verifyFirebaseInitialized() {
        val ready = runCatching { FirebaseApp.getInstance() }.isSuccess
        if (!ready) {
            throw IllegalStateException(
                "FirebaseApp is not initialized. Ensure app/google-services.json is included in your GitHub/Codemagic build before assembling the APK."
            )
        }
    }

    private val mcpAgentModel by lazy {
        verifyFirebaseInitialized()
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH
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
            val response = withTimeout(60_000L) {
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
            Result.failure(Exception("AI Search Fallback timed out after 60s."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Grounded fallback failed for $url", e)
            Result.failure(e)
        }
    }

    /**
     * Streams an MCP Agent response in Bangla or English grounded on the active page's
     * Markdown, DOM metadata, and extracted links. Automatically falls back to unary
     * generateContent if SSE streaming stalls on mobile/emulator proxies.
     */
    fun streamMcpCommand(
        command: String,
        activePage: FetchedPage?,
        extractedData: ExtractedDataBundle
    ): Flow<String> = flow {
        val pageContext = if (activePage != null) {
            val linksSample = extractedData.links.take(30)
                .joinToString("\n") { "- [${it.text}](${it.href})" }
            """
            ACTIVE PAGE URL: ${activePage.finalUrl}
            PAGE TITLE: ${activePage.title}
            FETCH LAYER: ${activePage.fetchSource.badge}
            MARKDOWN CONTENT (truncated to 12,000 chars):
            ${activePage.cleanMarkdown.take(12_000)}

            EXTRACTED LINKS SAMPLE:
            $linksSample
            """.trimIndent()
        } else {
            "NO ACTIVE PAGE LOADED YET. Reply conversationally, explain how to use Obscura MCP Agent, or answer the user's question directly."
        }

        val prompt = """
            You are Obscura MCP Agent (obscura-mcp), a tactical browser intelligence assistant inside Obscura AI Browser.
            You fluently understand and respond in BOTH Bangla (বাংলা) and English — always match the user's language!
            If the user writes in Bangla (e.g. "এই পেজ থেকে সব লিংক ও দাম বের করো"), reply cleanly in Bangla.
            If the user asks for JSON, tables, or structured extraction, output clean, well-formatted Markdown or JSON.

            $pageContext

            USER COMMAND:
            $command
        """.trimIndent()

        val accumulated = StringBuilder()
        var streamStalled = false

        try {
            withTimeout(20_000L) {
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
                Log.w(TAG, "SSE stream produced no chunks within 20s; falling back to unary generateContent", e)
                streamStalled = true
            } else {
                Log.w(TAG, "SSE stream timed out after partial output; keeping received text", e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isBlank()) {
                Log.w(TAG, "SSE stream failed before first chunk (${e.localizedMessage}); trying unary generateContent", e)
                streamStalled = true
            } else {
                throw e
            }
        }

        if (streamStalled && accumulated.isBlank()) {
            try {
                val response = withTimeout(45_000L) {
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
                Log.e(TAG, "MCP Agent unary fallback also timed out", e)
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
    suspend fun extractCustomJson(instruction: String, activePage: FetchedPage): Result<String> {
        val prompt = """
            Extract structured JSON from the following webpage according to the user's request.
            Output ONLY raw valid JSON (object or array).
            URL: ${activePage.finalUrl}
            TITLE: ${activePage.title}
            REQUEST: $instruction

            PAGE CONTENT:
            ${activePage.cleanMarkdown.take(14_000)}
        """.trimIndent()

        return try {
            val response = withTimeout(60_000L) {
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
            Result.failure(Exception("JSON extraction timed out after 60s."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "JSON extraction failed", e)
            Result.failure(e)
        }
    }

    /**
     * Concise AI summary used by Batch URL Runner and Automation Workflow AI Extract steps.
     */
    suspend fun summarizeOrExtract(instruction: String, url: String, contentText: String): Result<String> {
        val prompt = """
            Target URL: $url
            Task: $instruction
            Content:
            ${contentText.take(10_000)}
        """.trimIndent()

        return try {
            val response = withTimeout(60_000L) {
                mcpAgentModel.generateContent(prompt)
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) Result.success(text)
            else Result.failure(IllegalStateException("Empty AI output."))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI batch/workflow call timed out", e)
            Result.failure(Exception("AI task timed out after 60s."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI batch/workflow call failed", e)
            Result.failure(e)
        }
    }
}
