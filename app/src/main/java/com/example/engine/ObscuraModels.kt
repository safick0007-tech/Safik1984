package com.example.engine

enum class BrowserProfile(
    val label: String,
    val shortLabel: String,
    val userAgent: String,
    val secChUa: String,
    val platform: String
) {
    DESKTOP_CHROME(
        label = "Desktop Chrome",
        shortLabel = "Chrome",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
        secChUa = "\"Chromium\";v=\"134\", \"Google Chrome\";v=\"134\", \"Not:A-Brand\";v=\"24\"",
        platform = "\"Windows\""
    ),
    ANDROID_MOBILE(
        label = "Android Mobile",
        shortLabel = "Android",
        userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36",
        secChUa = "\"Chromium\";v=\"134\", \"Google Chrome\";v=\"134\", \"Not:A-Brand\";v=\"24\"",
        platform = "\"Android\""
    ),
    STEALTH_BOT(
        label = "Stealth Bot",
        shortLabel = "Stealth",
        userAgent = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36 ObscuraStealth/2.4",
        secChUa = "\"Not_A Brand\";v=\"8\", \"Chromium\";v=\"134\"",
        platform = "\"Linux\""
    )
}

enum class ViewportMode(val label: String) {
    RENDERED_HTML("Rendered HTML"),
    STEALTH_READER("Stealth Reader")
}

enum class EmulationViewport(val label: String, val maxWidthDp: Int?) {
    MOBILE("Mobile", 390),
    TABLET("Tablet", 768),
    DESKTOP("Desktop", null)
}

enum class ColorSchemeEmulation(val label: String) {
    DARK("Dark"),
    LIGHT("Light")
}

data class EmulationConfig(
    val viewport: EmulationViewport = EmulationViewport.MOBILE,
    val colorScheme: ColorSchemeEmulation = ColorSchemeEmulation.DARK,
    val reducedMotion: Boolean = false
)

enum class TransportMode(val label: String, val subtitle: String) {
    AUTO_CORS_BYPASS("Auto CORS-Bypass", "Jina Reader + AllOrigins + AI Fallback"),
    READER_PROXY("Reader Proxy", "r.jina.ai clean stealth reader"),
    DIRECT("Direct", "Native OkHttp stealth fetch"),
    CUSTOM_SERVER("Custom Obscura Server", "Remote Obscura CDP/MCP proxy endpoint")
}

enum class LogStage(val tag: String) {
    SSRF("SSRF"),
    STEALTH("STEALTH"),
    INTERCEPT("INTERCEPT"),
    ROBOTS("ROBOTS"),
    NET("NET"),
    ADBLOCK("ADBLOCK"),
    DOM("DOM"),
    AI_FALLBACK("AI-GROUND"),
    READY("READY"),
    ERROR("ALERT")
}

data class SessionLogEvent(
    val id: Long = System.nanoTime(),
    val timestamp: String,
    val stage: LogStage,
    val message: String,
    val isWarning: Boolean = false,
    val isError: Boolean = false
)

enum class FetchSource(val badge: String) {
    JINA_AND_ALLORIGINS("JINA + ALLORIGINS"),
    JINA_READER("JINA READER"),
    ALLORIGINS_RAW("ALLORIGINS RAW"),
    DIRECT_STEALTH("DIRECT STEALTH"),
    CUSTOM_PROXY("OBSCURA SERVER"),
    AI_GROUNDED_FALLBACK("GEMINI SEARCH FALLBACK")
}

data class FetchedPage(
    val requestedUrl: String,
    val finalUrl: String,
    val title: String,
    val rawHtml: String,
    val sanitizedHtml: String,
    val cleanMarkdown: String,
    val fetchSource: FetchSource,
    val statusCode: Int,
    val blockedTrackersCount: Int,
    val blockedTrackersList: List<String>,
    val robotsStatus: String,
    val latencyMs: Long,
    val fetchedAt: Long = System.currentTimeMillis()
)

data class DomMatch(
    val index: Int,
    val tagName: String,
    val idAttr: String,
    val classAttr: String,
    val textPreview: String,
    val outerHtml: String,
    val attributesSummary: String
)

data class AccessibilityNode(
    val role: String,
    val name: String,
    val tag: String,
    val depth: Int,
    val detail: String = ""
)

data class ExtractedLink(val text: String, val href: String)
data class ExtractedImage(val alt: String, val src: String)
data class ExtractedHeading(val level: Int, val text: String)
data class ExtractedTable(val headers: List<String>, val rows: List<List<String>>)

data class ExtractedDataBundle(
    val links: List<ExtractedLink> = emptyList(),
    val emails: List<String> = emptyList(),
    val images: List<ExtractedImage> = emptyList(),
    val tables: List<ExtractedTable> = emptyList(),
    val headings: List<ExtractedHeading> = emptyList(),
    val customAiJson: String = ""
)

data class JsConsoleEntry(
    val id: Long = System.nanoTime(),
    val expression: String,
    val output: String,
    val isError: Boolean = false,
    val timestamp: String
)

data class McpMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val pageUrl: String = "",
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val timestamp: String
)

enum class BatchStatus { PENDING, RUNNING, DONE, BLOCKED, FAILED }

data class BatchItemResult(
    val url: String,
    val status: BatchStatus = BatchStatus.PENDING,
    val title: String = "",
    val fetchSource: String = "",
    val markdown: String = "",
    val aiSummary: String = "",
    val errorMessage: String = ""
)

enum class WorkflowActionType(val label: String, val paramHint: String) {
    NAVIGATE("Navigate", "https://news.ycombinator.com"),
    WAIT("Wait (ms)", "800"),
    CSS_QUERY("Query CSS Selector", "a.titleline, h1, h2"),
    AI_EXTRACT("AI Extract", "Extract top 5 items with titles and links as JSON"),
    EXPORT("Export Report", "workflow_report.json")
}

data class WorkflowStep(
    val id: Long = System.nanoTime(),
    val action: WorkflowActionType,
    val parameter: String
)

data class WorkflowRunLog(
    val stepIndex: Int,
    val action: WorkflowActionType,
    val parameter: String,
    val success: Boolean,
    val output: String
)

enum class InterceptorRuleType(val label: String) {
    BLOCK_DOMAIN("Block Domain"),
    BLOCK_KEYWORD("Block Keyword"),
    ADD_HEADER("Add Header")
}

enum class MainTab(val title: String) {
    BROWSER("Browser"),
    INSPECT("Inspect"),
    EXTRACT("Extract"),
    STEALTH("Stealth"),
    AUTOMATE("Automate")
}
