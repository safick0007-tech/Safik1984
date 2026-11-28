package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CookieEntity
import com.example.data.ExtractedItemEntity
import com.example.data.HistoryEntity
import com.example.data.InterceptorRuleEntity
import com.example.data.ObscuraDatabase
import com.example.data.ObscuraRepository
import com.example.data.ObscuraSettings
import com.example.data.ObscuraSettingsStore
import com.example.engine.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "ObscuraViewModel"

data class ObscuraUiState(
    val activeTab: MainTab = MainTab.BROWSER,
    val addressInput: String = "",
    val isLoadingPage: Boolean = false,
    val viewportMode: ViewportMode = ViewportMode.STEALTH_READER,
    val activePage: FetchedPage? = null,
    val ssrfAlert: SsrfCheckResult.Blocked? = null,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val sessionLogs: List<SessionLogEvent> = emptyList(),
    val isLiveMonitorExpanded: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    // Inspector & Accessibility & JS Console
    val cssSelectorInput: String = "a, h1, h2",
    val cssMatches: List<DomMatch> = emptyList(),
    val cssError: String? = null,
    val accessibilityTree: List<AccessibilityNode> = emptyList(),
    val jsInput: String = "document.title + ' | Links: ' + document.querySelectorAll('a').length",
    val jsConsoleLogs: List<JsConsoleEntry> = emptyList(),
    val pendingJsEvalExpression: Pair<Long, String>? = null,
    // Structured Data & AI Custom JSON
    val extractedData: ExtractedDataBundle = ExtractedDataBundle(),
    val aiJsonPrompt: String = "Extract main topic, key links, prices or stats, and a 3-bullet summary",
    val isExtractingJson: Boolean = false,
    val aiJsonError: String? = null,
    // AI MCP Command Hub
    val mcpCommandInput: String = "",
    val mcpMessages: List<McpMessage> = emptyList(),
    val isMcpStreaming: Boolean = false,
    val isMcpSheetOpen: Boolean = false,
    // Batch Processor
    val batchUrlsInput: String = "https://example.com\nhttps://news.ycombinator.com\nhttps://en.wikipedia.org/wiki/Web_scraping",
    val batchIncludeAiSummary: Boolean = true,
    val isBatchRunning: Boolean = false,
    val batchProgress: Float = 0f,
    val batchResults: List<BatchItemResult> = emptyList(),
    // Visual Automation Workflow
    val workflowSteps: List<WorkflowStep> = listOf(
        WorkflowStep(id = 1L, action = WorkflowActionType.NAVIGATE, parameter = "https://news.ycombinator.com"),
        WorkflowStep(id = 2L, action = WorkflowActionType.WAIT, parameter = "500"),
        WorkflowStep(id = 3L, action = WorkflowActionType.CSS_QUERY, parameter = "span.titleline > a"),
        WorkflowStep(id = 4L, action = WorkflowActionType.AI_EXTRACT, parameter = "Extract top 5 stories as JSON with title and url"),
        WorkflowStep(id = 5L, action = WorkflowActionType.EXPORT, parameter = "hn_top_stories.json")
    ),
    val isWorkflowRunning: Boolean = false,
    val workflowLogs: List<WorkflowRunLog> = emptyList(),
    val selectedCodegenTarget: CodegenTarget = CodegenTarget.PLAYWRIGHT
)

class ObscuraViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ObscuraDatabase.getInstance(application)
    private val settingsStore = ObscuraSettingsStore(application)
    private val repository = ObscuraRepository(database.obscuraDao(), settingsStore)
    private val aiEngine = ObscuraAiEngine(application)
    private val networkEngine = ObscuraNetworkEngine(aiEngine)

    val settings: StateFlow<ObscuraSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ObscuraSettings())

    val cookies: StateFlow<List<CookieEntity>> = repository.cookies
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val extractedVault: StateFlow<List<ExtractedItemEntity>> = repository.extractedItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val interceptorRules: StateFlow<List<InterceptorRuleEntity>> = repository.interceptorRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(ObscuraUiState())
    val uiState: StateFlow<ObscuraUiState> = _uiState.asStateFlow()

    private val navStack = mutableListOf<String>()
    private var navIndex = -1
    private var fetchJob: Job? = null
    private var mcpJob: Job? = null
    private var batchJob: Job? = null
    private var workflowJob: Job? = null

    private fun timeStamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateAddressInput(text: String) {
        _uiState.update { it.copy(addressInput = text) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null, bannerIsError = false) }
    }

    fun dismissSsrfAlert() {
        _uiState.update { it.copy(ssrfAlert = null) }
    }

    fun showNotice(message: String, isError: Boolean = false) {
        _uiState.update { it.copy(bannerMessage = message, bannerIsError = isError) }
    }

    fun setViewportMode(mode: ViewportMode) {
        _uiState.update { it.copy(viewportMode = mode) }
    }

    fun toggleLiveMonitor() {
        _uiState.update { it.copy(isLiveMonitorExpanded = !it.isLiveMonitorExpanded) }
    }

    fun navigateTo(rawUrl: String, pushHistory: Boolean = true) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    activeTab = MainTab.BROWSER,
                    addressInput = trimmed,
                    isLoadingPage = true,
                    ssrfAlert = null,
                    bannerMessage = null,
                    sessionLogs = emptyList()
                )
            }

            val currentSettings = settings.value
            val matchingCookies = buildCookieHeaderForUrl(trimmed, cookies.value)
            val fetchConfig = NetworkFetchConfig(
                profile = currentSettings.profile,
                transportMode = currentSettings.transportMode,
                customServerUrl = currentSettings.customServerUrl,
                stealthModeEnabled = currentSettings.stealthModeEnabled,
                adBlockEnabled = currentSettings.adBlockEnabled,
                obeyRobotsTxt = currentSettings.obeyRobotsTxt,
                interceptorRules = interceptorRules.value,
                cookieHeader = matchingCookies
            )

            val outcome = networkEngine.fetchUrl(trimmed, fetchConfig) { event ->
                _uiState.update { state ->
                    state.copy(sessionLogs = (state.sessionLogs + event).takeLast(60))
                }
            }

            when (outcome) {
                is NetworkFetchOutcome.SsrfBlocked -> {
                    _uiState.update {
                        it.copy(
                            isLoadingPage = false,
                            ssrfAlert = outcome.blocked,
                            isLiveMonitorExpanded = true
                        )
                    }
                }

                is NetworkFetchOutcome.InterceptBlocked -> {
                    _uiState.update {
                        it.copy(
                            isLoadingPage = false,
                            bannerMessage = "Blocked by Request Interceptor rule: '${outcome.rulePattern}'",
                            bannerIsError = true,
                            isLiveMonitorExpanded = true
                        )
                    }
                }

                is NetworkFetchOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingPage = false,
                            bannerMessage = "Fetch failed: ${outcome.message}",
                            bannerIsError = true
                        )
                    }
                }

                is NetworkFetchOutcome.Success -> {
                    val page = outcome.page
                    if (pushHistory) {
                        if (navIndex < navStack.lastIndex) {
                            navStack.subList(navIndex + 1, navStack.size).clear()
                        }
                        if (navStack.lastOrNull() != page.finalUrl) {
                            navStack.add(page.finalUrl)
                            navIndex = navStack.lastIndex
                        }
                    }

                    val structured = ObscuraDomEngine.extractStructuredData(
                        page.sanitizedHtml,
                        page.finalUrl,
                        page.cleanMarkdown
                    )
                    val a11y = ObscuraDomEngine.buildAccessibilityTree(page.sanitizedHtml, page.finalUrl)
                    val initialMatches = ObscuraDomEngine.queryCssSelector(
                        page.sanitizedHtml,
                        page.finalUrl,
                        _uiState.value.cssSelectorInput
                    ).getOrDefault(emptyList())

                    _uiState.update {
                        it.copy(
                            isLoadingPage = false,
                            addressInput = page.finalUrl,
                            activePage = page,
                            canGoBack = navIndex > 0,
                            canGoForward = navIndex < navStack.lastIndex,
                            extractedData = structured,
                            accessibilityTree = a11y,
                            cssMatches = initialMatches,
                            cssError = null,
                            bannerMessage = if (page.fetchSource == FetchSource.AI_GROUNDED_FALLBACK) {
                                "Site blocked direct fetch — automatically recovered via Gemini Search Grounding."
                            } else null,
                            bannerIsError = false
                        )
                    }

                    repository.recordHistory(
                        url = page.finalUrl,
                        title = page.title,
                        source = page.fetchSource.badge,
                        statusCode = page.statusCode,
                        blocked = page.blockedTrackersCount
                    )
                }
            }
        }
    }

    fun goBack() {
        if (navIndex > 0) {
            navIndex--
            navigateTo(navStack[navIndex], pushHistory = false)
        }
    }

    fun goForward() {
        if (navIndex < navStack.lastIndex) {
            navIndex++
            navigateTo(navStack[navIndex], pushHistory = false)
        }
    }

    fun reload() {
        val current = _uiState.value.activePage?.finalUrl ?: _uiState.value.addressInput
        if (current.isNotBlank()) navigateTo(current, pushHistory = false)
    }

    // --- Settings & Emulation ---
    fun setProfile(profile: BrowserProfile) = viewModelScope.launch { repository.setProfile(profile) }
    fun setStealthMode(enabled: Boolean) = viewModelScope.launch { repository.setStealthMode(enabled) }
    fun setAdBlock(enabled: Boolean) = viewModelScope.launch { repository.setAdBlock(enabled) }
    fun setObeyRobots(enabled: Boolean) = viewModelScope.launch { repository.setObeyRobots(enabled) }
    fun setTransportMode(mode: TransportMode) = viewModelScope.launch { repository.setTransportMode(mode) }
    fun setCustomServerUrl(url: String) = viewModelScope.launch { repository.setCustomServerUrl(url) }
    fun setEmulationViewport(vp: EmulationViewport) = viewModelScope.launch { repository.setEmulationViewport(vp) }
    fun setColorScheme(scheme: ColorSchemeEmulation) = viewModelScope.launch { repository.setColorScheme(scheme) }
    fun setReducedMotion(reduced: Boolean) = viewModelScope.launch { repository.setReducedMotion(reduced) }

    // --- DOM Inspector (selector.rs) & JS Console (obscura-js) ---
    fun updateCssSelector(selector: String) {
        _uiState.update { it.copy(cssSelectorInput = selector) }
    }

    fun runCssSelectorQuery(selectorOverride: String? = null) {
        val query = (selectorOverride ?: _uiState.value.cssSelectorInput).trim()
        val page = _uiState.value.activePage
        if (page == null) {
            _uiState.update { it.copy(cssError = "Load a webpage in Browser first to inspect DOM.") }
            return
        }
        val result = ObscuraDomEngine.queryCssSelector(page.sanitizedHtml, page.finalUrl, query)
        result.onSuccess { matches ->
            _uiState.update { it.copy(cssSelectorInput = query, cssMatches = matches, cssError = null) }
        }.onFailure { err ->
            _uiState.update { it.copy(cssSelectorInput = query, cssMatches = emptyList(), cssError = err.message) }
        }
    }

    fun updateJsInput(expr: String) {
        _uiState.update { it.copy(jsInput = expr) }
    }

    fun requestJsEval(exprOverride: String? = null) {
        val expr = (exprOverride ?: _uiState.value.jsInput).trim()
        if (expr.isEmpty()) return
        if (_uiState.value.activePage == null) {
            appendJsConsoleResult(expr, "No active DOM loaded. Open a webpage in Browser first.", isError = true)
            return
        }
        _uiState.update { it.copy(jsInput = expr, pendingJsEvalExpression = System.nanoTime() to expr) }
    }

    fun onJsEvalCompleted(expression: String, rawResult: String, isError: Boolean) {
        _uiState.update { it.copy(pendingJsEvalExpression = null) }
        appendJsConsoleResult(expression, rawResult, isError)
    }

    private fun appendJsConsoleResult(expression: String, output: String, isError: Boolean) {
        val entry = JsConsoleEntry(
            expression = expression,
            output = output,
            isError = isError,
            timestamp = timeStamp()
        )
        _uiState.update { it.copy(jsConsoleLogs = (listOf(entry) + it.jsConsoleLogs).take(40)) }
    }

    fun clearJsConsole() {
        _uiState.update { it.copy(jsConsoleLogs = emptyList()) }
    }

    // --- AI Custom JSON Extraction ---
    fun updateAiJsonPrompt(prompt: String) {
        _uiState.update { it.copy(aiJsonPrompt = prompt) }
    }

    fun runAiCustomJsonExtraction() {
        val page = _uiState.value.activePage
        if (page == null) {
            _uiState.update { it.copy(aiJsonError = "Load a webpage first before extracting JSON.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingJson = true, aiJsonError = null) }
            val result = aiEngine.extractCustomJson(_uiState.value.aiJsonPrompt, page)
            result.onSuccess { json ->
                _uiState.update {
                    it.copy(
                        isExtractingJson = false,
                        extractedData = it.extractedData.copy(customAiJson = json),
                        aiJsonError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isExtractingJson = false, aiJsonError = err.localizedMessage ?: "Extraction failed.")
                }
            }
        }
    }

    // --- AI Agent & MCP Command Hub (Bangla + English) ---
    fun updateMcpInput(text: String) {
        _uiState.update { it.copy(mcpCommandInput = text) }
    }

    fun setMcpSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isMcpSheetOpen = open) }
    }

    fun sendMcpCommand(commandOverride: String? = null) {
        val cmd = (commandOverride ?: _uiState.value.mcpCommandInput).trim()
        if (cmd.isEmpty()) return
        mcpJob?.cancel()

        val page = _uiState.value.activePage
        val userMsg = McpMessage(
            isUser = true,
            text = cmd,
            pageUrl = page?.finalUrl.orEmpty(),
            timestamp = timeStamp()
        )
        val assistantId = System.nanoTime() + 1L
        val placeholder = McpMessage(
            id = assistantId,
            isUser = false,
            text = "",
            pageUrl = page?.finalUrl.orEmpty(),
            isStreaming = true,
            timestamp = timeStamp()
        )

        _uiState.update {
            it.copy(
                mcpCommandInput = "",
                isMcpSheetOpen = true,
                isMcpStreaming = true,
                mcpMessages = it.mcpMessages + userMsg + placeholder
            )
        }

        mcpJob = viewModelScope.launch {
            try {
                aiEngine.streamMcpCommand(cmd, page, _uiState.value.extractedData).collect { partial ->
                    _uiState.update { state ->
                        state.copy(
                            mcpMessages = state.mcpMessages.map { msg ->
                                if (msg.id == assistantId) msg.copy(text = partial, isStreaming = true) else msg
                            }
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        isMcpStreaming = false,
                        mcpMessages = state.mcpMessages.map { msg ->
                            if (msg.id == assistantId) msg.copy(isStreaming = false) else msg
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MCP Agent error", e)
                val errText = e.localizedMessage ?: "MCP Agent request failed."
                _uiState.update { state ->
                    state.copy(
                        isMcpStreaming = false,
                        mcpMessages = state.mcpMessages.map { msg ->
                            if (msg.id == assistantId) {
                                msg.copy(text = "Error: $errText", isStreaming = false, isError = true)
                            } else msg
                        }
                    )
                }
            }
        }
    }

    fun clearMcpHistory() {
        mcpJob?.cancel()
        _uiState.update { it.copy(mcpMessages = emptyList(), isMcpStreaming = false) }
    }

    // --- Stealth, Interceptor, Cookie Vault, Extracted Vault ---
    fun addCookie(domain: String, name: String, value: String, secure: Boolean, httpOnly: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCookie(domain, name, value, secure, httpOnly)
            showNotice("Cookie '$name' saved to Vault")
        }
    }

    fun deleteCookie(id: Long) = viewModelScope.launch { repository.deleteCookie(id) }
    fun clearCookies() = viewModelScope.launch {
        repository.clearCookies()
        showNotice("Cookie Vault cleared")
    }

    fun clearHistory() = viewModelScope.launch {
        repository.clearHistory()
        showNotice("Browsing history cleared")
    }

    fun saveToVault(title: String, format: String, content: String, urlOverride: String? = null) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val url = urlOverride ?: _uiState.value.activePage?.finalUrl ?: "obscura://local"
            repository.saveExtractedItem(url, title, format, content)
            showNotice("Saved '$title' ($format) to Local Vault")
        }
    }

    fun deleteExtractedItem(id: Long) = viewModelScope.launch { repository.deleteExtractedItem(id) }
    fun clearExtractedVault() = viewModelScope.launch {
        repository.clearExtractedItems()
        showNotice("Extracted Vault cleared")
    }

    fun addInterceptorRule(type: InterceptorRuleType, pattern: String, headerValue: String = "") {
        if (pattern.isBlank()) return
        viewModelScope.launch {
            repository.addInterceptorRule(type, pattern, headerValue)
            showNotice("Interceptor rule added: ${type.label}")
        }
    }

    fun toggleInterceptorRule(id: Long, enabled: Boolean) = viewModelScope.launch {
        repository.toggleInterceptorRule(id, enabled)
    }

    fun deleteInterceptorRule(id: Long) = viewModelScope.launch {
        repository.deleteInterceptorRule(id)
    }

    fun exportCookiesAsJson(): String {
        val arr = JSONArray()
        cookies.value.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("domain", c.domain)
                    put("name", c.name)
                    put("value", c.value)
                    put("path", c.path)
                    put("secure", c.isSecure)
                    put("httpOnly", c.isHttpOnly)
                }
            )
        }
        return arr.toString(2)
    }

    fun exportStructuredDataAsJson(): String {
        val data = _uiState.value.extractedData
        val page = _uiState.value.activePage
        val root = JSONObject().apply {
            put("url", page?.finalUrl.orEmpty())
            put("title", page?.title.orEmpty())
            put("links", JSONArray().apply {
                data.links.forEach { l -> put(JSONObject().put("text", l.text).put("href", l.href)) }
            })
            put("emails", JSONArray(data.emails))
            put("images", JSONArray().apply {
                data.images.forEach { i -> put(JSONObject().put("alt", i.alt).put("src", i.src)) }
            })
            put("headings", JSONArray().apply {
                data.headings.forEach { h -> put(JSONObject().put("level", h.level).put("text", h.text)) }
            })
            put("tables", JSONArray().apply {
                data.tables.forEach { t ->
                    put(JSONObject().apply {
                        put("headers", JSONArray(t.headers))
                        put("rows", JSONArray().apply { t.rows.forEach { r -> put(JSONArray(r)) } })
                    })
                }
            })
            if (data.customAiJson.isNotBlank()) {
                put("aiCustomJson", data.customAiJson)
            }
        }
        return root.toString(2)
    }

    fun exportStructuredDataAsText(): String {
        val data = _uiState.value.extractedData
        val page = _uiState.value.activePage
        return buildString {
            appendLine("=== OBSCURA DATA EXTRACT ===")
            appendLine("URL: ${page?.finalUrl.orEmpty()}")
            appendLine("Title: ${page?.title.orEmpty()}")
            appendLine()
            appendLine("-- HEADINGS (${data.headings.size}) --")
            data.headings.forEach { appendLine("H${it.level}: ${it.text}") }
            appendLine()
            appendLine("-- LINKS (${data.links.size}) --")
            data.links.forEach { appendLine("${it.text} -> ${it.href}") }
            appendLine()
            appendLine("-- EMAILS (${data.emails.size}) --")
            data.emails.forEach { appendLine(it) }
            appendLine()
            appendLine("-- IMAGES (${data.images.size}) --")
            data.images.forEach { appendLine("${it.alt}: ${it.src}") }
        }
    }

    // --- Batch URL Processor (batch.rs) ---
    fun updateBatchUrlsInput(text: String) {
        _uiState.update { it.copy(batchUrlsInput = text) }
    }

    fun setBatchIncludeAiSummary(enabled: Boolean) {
        _uiState.update { it.copy(batchIncludeAiSummary = enabled) }
    }

    fun runBatchProcessor() {
        val urls = _uiState.value.batchUrlsInput
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (urls.isEmpty()) return

        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            val initial = urls.map { BatchItemResult(url = it, status = BatchStatus.PENDING) }
            _uiState.update {
                it.copy(isBatchRunning = true, batchProgress = 0f, batchResults = initial)
            }

            val currentSettings = settings.value
            val config = NetworkFetchConfig(
                profile = currentSettings.profile,
                transportMode = currentSettings.transportMode,
                customServerUrl = currentSettings.customServerUrl,
                stealthModeEnabled = currentSettings.stealthModeEnabled,
                adBlockEnabled = currentSettings.adBlockEnabled,
                obeyRobotsTxt = currentSettings.obeyRobotsTxt,
                interceptorRules = interceptorRules.value
            )

            val mutableResults = initial.toMutableList()
            for (index in urls.indices) {
                val target = urls[index]
                mutableResults[index] = mutableResults[index].copy(status = BatchStatus.RUNNING)
                _uiState.update { it.copy(batchResults = mutableResults.toList()) }

                val outcome = networkEngine.fetchUrl(target, config) { }
                val updated = when (outcome) {
                    is NetworkFetchOutcome.Success -> {
                        val page = outcome.page
                        val aiSummary = if (_uiState.value.batchIncludeAiSummary) {
                            aiEngine.summarizeOrExtract(
                                instruction = "Provide a sharp 2-3 bullet intelligence summary of this page.",
                                url = page.finalUrl,
                                contentText = page.cleanMarkdown
                            ).getOrElse { err -> "AI Summary unavailable: ${err.localizedMessage}" }
                        } else ""
                        BatchItemResult(
                            url = page.finalUrl,
                            status = BatchStatus.DONE,
                            title = page.title,
                            fetchSource = page.fetchSource.badge,
                            markdown = page.cleanMarkdown,
                            aiSummary = aiSummary
                        )
                    }
                    is NetworkFetchOutcome.SsrfBlocked -> BatchItemResult(
                        url = target,
                        status = BatchStatus.BLOCKED,
                        errorMessage = "${outcome.blocked.ruleId}: ${outcome.blocked.reason}"
                    )
                    is NetworkFetchOutcome.InterceptBlocked -> BatchItemResult(
                        url = target,
                        status = BatchStatus.BLOCKED,
                        errorMessage = "Interceptor blocked: ${outcome.rulePattern}"
                    )
                    is NetworkFetchOutcome.Error -> BatchItemResult(
                        url = target,
                        status = BatchStatus.FAILED,
                        errorMessage = outcome.message
                    )
                }

                mutableResults[index] = updated
                val progress = (index + 1).toFloat() / urls.size.toFloat()
                _uiState.update {
                    it.copy(batchResults = mutableResults.toList(), batchProgress = progress)
                }
            }

            _uiState.update { it.copy(isBatchRunning = false) }
            showNotice("Batch complete: ${mutableResults.count { it.status == BatchStatus.DONE }}/${urls.size} succeeded")
        }
    }

    fun buildCombinedBatchReportMarkdown(): String {
        val results = _uiState.value.batchResults
        return buildString {
            appendLine("# Obscura Batch Intelligence Report")
            appendLine("Generated: ${Date()}")
            appendLine("Total URLs: ${results.size}")
            appendLine()
            results.forEachIndexed { i, item ->
                appendLine("---")
                appendLine("## ${i + 1}. ${item.title.ifBlank { item.url }}")
                appendLine("- **URL:** ${item.url}")
                appendLine("- **Status:** ${item.status} (${item.fetchSource})")
                if (item.aiSummary.isNotBlank()) {
                    appendLine("\n### AI Summary\n${item.aiSummary}\n")
                }
                if (item.markdown.isNotBlank()) {
                    appendLine("\n### Extracted Markdown\n${item.markdown.take(3000)}\n")
                }
                if (item.errorMessage.isNotBlank()) {
                    appendLine("\n> Alert: ${item.errorMessage}\n")
                }
            }
        }
    }

    // --- Visual Automation Workflow Builder & Live Runner ---
    fun addWorkflowStep(action: WorkflowActionType, parameter: String) {
        val step = WorkflowStep(
            id = System.nanoTime(),
            action = action,
            parameter = parameter.ifBlank { action.paramHint }
        )
        _uiState.update { it.copy(workflowSteps = it.workflowSteps + step) }
    }

    fun updateWorkflowStep(id: Long, parameter: String) {
        _uiState.update { state ->
            state.copy(
                workflowSteps = state.workflowSteps.map {
                    if (it.id == id) it.copy(parameter = parameter) else it
                }
            )
        }
    }

    fun removeWorkflowStep(id: Long) {
        _uiState.update { state ->
            state.copy(workflowSteps = state.workflowSteps.filterNot { it.id == id })
        }
    }

    fun selectCodegenTarget(target: CodegenTarget) {
        _uiState.update { it.copy(selectedCodegenTarget = target) }
    }

    fun runWorkflowLive() {
        val steps = _uiState.value.workflowSteps
        if (steps.isEmpty()) return
        workflowJob?.cancel()
        workflowJob = viewModelScope.launch {
            _uiState.update { it.copy(isWorkflowRunning = true, workflowLogs = emptyList()) }
            var currentPage: FetchedPage? = _uiState.value.activePage
            val collectedLogs = mutableListOf<WorkflowRunLog>()
            val currentSettings = settings.value
            val config = NetworkFetchConfig(
                profile = currentSettings.profile,
                transportMode = currentSettings.transportMode,
                customServerUrl = currentSettings.customServerUrl,
                stealthModeEnabled = currentSettings.stealthModeEnabled,
                adBlockEnabled = currentSettings.adBlockEnabled,
                obeyRobotsTxt = currentSettings.obeyRobotsTxt,
                interceptorRules = interceptorRules.value
            )

            for ((idx, step) in steps.withIndex()) {
                val log = when (step.action) {
                    WorkflowActionType.NAVIGATE -> {
                        when (val res = networkEngine.fetchUrl(step.parameter, config) { }) {
                            is NetworkFetchOutcome.Success -> {
                                currentPage = res.page
                                val structured = ObscuraDomEngine.extractStructuredData(
                                    res.page.sanitizedHtml, res.page.finalUrl, res.page.cleanMarkdown
                                )
                                _uiState.update {
                                    it.copy(
                                        activePage = res.page,
                                        addressInput = res.page.finalUrl,
                                        extractedData = structured
                                    )
                                }
                                WorkflowRunLog(
                                    idx + 1, step.action, step.parameter, true,
                                    "Loaded '${res.page.title}' via ${res.page.fetchSource.badge} (${res.page.latencyMs}ms)"
                                )
                            }
                            is NetworkFetchOutcome.SsrfBlocked -> WorkflowRunLog(
                                idx + 1, step.action, step.parameter, false,
                                "SSRF BLOCKED: ${res.blocked.reason}"
                            )
                            is NetworkFetchOutcome.InterceptBlocked -> WorkflowRunLog(
                                idx + 1, step.action, step.parameter, false,
                                "Intercepted: ${res.rulePattern}"
                            )
                            is NetworkFetchOutcome.Error -> WorkflowRunLog(
                                idx + 1, step.action, step.parameter, false,
                                "Error: ${res.message}"
                            )
                        }
                    }

                    WorkflowActionType.WAIT -> {
                        val ms = (step.parameter.toLongOrNull() ?: 500L).coerceIn(50L, 5000L)
                        delay(ms)
                        WorkflowRunLog(idx + 1, step.action, "${ms}ms", true, "Waited ${ms}ms")
                    }

                    WorkflowActionType.CSS_QUERY -> {
                        val p = currentPage
                        if (p == null) {
                            WorkflowRunLog(idx + 1, step.action, step.parameter, false, "No page loaded — add a Navigate step first.")
                        } else {
                            val matches = ObscuraDomEngine.queryCssSelector(p.sanitizedHtml, p.finalUrl, step.parameter)
                            matches.fold(
                                onSuccess = { list ->
                                    val preview = list.take(5).joinToString("\n") { "• ${it.textPreview.ifBlank { it.outerHtml.take(80) }}" }
                                    WorkflowRunLog(
                                        idx + 1, step.action, step.parameter, true,
                                        "Matched ${list.size} node(s):\n$preview"
                                    )
                                },
                                onFailure = { err ->
                                    WorkflowRunLog(idx + 1, step.action, step.parameter, false, err.message ?: "Selector failed")
                                }
                            )
                        }
                    }

                    WorkflowActionType.AI_EXTRACT -> {
                        val p = currentPage
                        if (p == null) {
                            WorkflowRunLog(idx + 1, step.action, step.parameter, false, "No page loaded for AI Extract.")
                        } else {
                            val res = aiEngine.summarizeOrExtract(step.parameter, p.finalUrl, p.cleanMarkdown)
                            res.fold(
                                onSuccess = { out ->
                                    WorkflowRunLog(idx + 1, step.action, step.parameter, true, out.take(1500))
                                },
                                onFailure = { err ->
                                    WorkflowRunLog(idx + 1, step.action, step.parameter, false, err.localizedMessage ?: "AI Extract failed")
                                }
                            )
                        }
                    }

                    WorkflowActionType.EXPORT -> {
                        val combined = collectedLogs.joinToString("\n\n") {
                            "[Step ${it.stepIndex}: ${it.action.label}] (${if (it.success) "OK" else "FAIL"})\n${it.output}"
                        }
                        repository.saveExtractedItem(
                            url = currentPage?.finalUrl ?: "obscura://workflow",
                            title = step.parameter.ifBlank { "workflow_output.txt" },
                            format = "WORKFLOW",
                            content = combined.ifBlank { "Workflow finished with no prior output." }
                        )
                        WorkflowRunLog(
                            idx + 1, step.action, step.parameter, true,
                            "Saved workflow output to Local Vault (${combined.length} chars)"
                        )
                    }
                }
                collectedLogs.add(log)
                _uiState.update { it.copy(workflowLogs = collectedLogs.toList()) }
            }

            _uiState.update { it.copy(isWorkflowRunning = false) }
            showNotice("Workflow finished (${collectedLogs.count { it.success }}/${steps.size} steps OK)")
        }
    }

    private fun buildCookieHeaderForUrl(rawUrl: String, allCookies: List<CookieEntity>): String {
        if (allCookies.isEmpty()) return ""
        val host = runCatching {
            val normalized = if (rawUrl.contains("://")) rawUrl else "https://$rawUrl"
            URI(normalized).host?.lowercase(Locale.US).orEmpty()
        }.getOrDefault("")
        val matching = allCookies.filter { c ->
            c.domain == "*" || (host.isNotEmpty() && host.endsWith(c.domain.trimStart('.').lowercase(Locale.US)))
        }
        return matching.joinToString("; ") { "${it.name}=${it.value}" }
    }
}
