package com.example.engine

import android.util.Log
import com.example.data.InterceptorRuleEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "ObscuraNetworkEngine"

data class NetworkFetchConfig(
    val profile: BrowserProfile = BrowserProfile.ANDROID_MOBILE,
    val transportMode: TransportMode = TransportMode.AUTO_CORS_BYPASS,
    val customServerUrl: String = "",
    val stealthModeEnabled: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val obeyRobotsTxt: Boolean = false,
    val interceptorRules: List<InterceptorRuleEntity> = emptyList(),
    val cookieHeader: String = ""
)

sealed interface NetworkFetchOutcome {
    data class Success(val page: FetchedPage) : NetworkFetchOutcome
    data class SsrfBlocked(val blocked: SsrfCheckResult.Blocked) : NetworkFetchOutcome
    data class InterceptBlocked(val rulePattern: String, val url: String) : NetworkFetchOutcome
    data class Error(val message: String, val url: String) : NetworkFetchOutcome
}

/**
 * Multi-Layer Smart Fetch & Bypass Engine (obscura-net):
 * 1. SSRF Guard (obscura-ssrf)
 * 2. Request Interceptor rules (interceptor.rs)
 * 3. Optional robots.txt check
 * 4. Primary Live Fetch via r.jina.ai + api.allorigins.win (or Direct / Custom Server)
 * 5. Ad & Tracker Blocklist HTML sanitizer
 * 6. Automatic Gemini Search Grounding fallback when direct/proxy fetch is blocked
 */
class ObscuraNetworkEngine(
    private val aiEngine: ObscuraAiEngine
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun nowStamp(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    suspend fun fetchUrl(
        rawUrl: String,
        config: NetworkFetchConfig,
        onLog: (SessionLogEvent) -> Unit
    ): NetworkFetchOutcome = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        fun emit(stage: LogStage, msg: String, warn: Boolean = false, err: Boolean = false) {
            onLog(SessionLogEvent(timestamp = nowStamp(), stage = stage, message = msg, isWarning = warn, isError = err))
        }

        // 1. SSRF Guard
        emit(LogStage.SSRF, "Evaluating target against obscura-ssrf rules: $rawUrl")
        val ssrf = ObscuraSsrfGuard.evaluate(rawUrl)
        if (ssrf is SsrfCheckResult.Blocked) {
            emit(LogStage.ERROR, "BLOCKED [${ssrf.ruleId}]: ${ssrf.reason}", err = true)
            return@withContext NetworkFetchOutcome.SsrfBlocked(ssrf)
        }
        val allowed = ssrf as SsrfCheckResult.Allowed
        val targetUrl = allowed.normalizedUrl
        emit(LogStage.SSRF, "PASS -> $targetUrl (host=${allowed.host})")

        // 2. Stealth Profile & Request Interceptor
        if (config.stealthModeEnabled) {
            emit(LogStage.STEALTH, "Profile=${config.profile.label} | Fingerprint & Sec-CH-UA spoofed")
        } else {
            emit(LogStage.STEALTH, "Stealth spoofing disabled (standard UA)", warn = true)
        }

        val activeRules = config.interceptorRules.filter { it.isEnabled }
        val blockedRule = activeRules.firstOrNull { rule ->
            when (rule.type) {
                InterceptorRuleType.BLOCK_DOMAIN.name ->
                    allowed.host.contains(rule.pattern.trim().lowercase(Locale.US))
                InterceptorRuleType.BLOCK_KEYWORD.name ->
                    targetUrl.lowercase(Locale.US).contains(rule.pattern.trim().lowercase(Locale.US))
                else -> false
            }
        }
        if (blockedRule != null) {
            emit(LogStage.INTERCEPT, "Blocked by rule (${blockedRule.type}): '${blockedRule.pattern}'", err = true)
            return@withContext NetworkFetchOutcome.InterceptBlocked(blockedRule.pattern, targetUrl)
        }

        val customHeaders = activeRules
            .filter { it.type == InterceptorRuleType.ADD_HEADER.name && it.pattern.isNotBlank() }
            .associate { it.pattern.trim() to it.headerValue.trim() }
        if (customHeaders.isNotEmpty()) {
            emit(LogStage.INTERCEPT, "Injected ${customHeaders.size} custom header(s)")
        }

        // 3. Optional robots.txt check
        var robotsStatus = "Bypassed (Off)"
        if (config.obeyRobotsTxt) {
            val robotsResult = checkRobotsTxt(targetUrl, config)
            robotsStatus = robotsResult.second
            if (!robotsResult.first) {
                emit(LogStage.ROBOTS, "robots.txt Disallow matched for path ($robotsStatus)", warn = true)
            } else {
                emit(LogStage.ROBOTS, "robots.txt check: $robotsStatus")
            }
        }

        // 4. Primary Live Fetch by Transport Mode
        var rawHtml = ""
        var readerMarkdown = ""
        var httpStatus = 0
        var source = FetchSource.DIRECT_STEALTH
        val encodedUrl = URLEncoder.encode(targetUrl, "UTF-8")

        try {
            when (config.transportMode) {
                TransportMode.AUTO_CORS_BYPASS -> {
                    emit(LogStage.NET, "Dispatching dual bypass: r.jina.ai + api.allorigins.win")
                    coroutineScope {
                        val jinaDeferred = async {
                            httpGet("https://r.jina.ai/$targetUrl", config, customHeaders, acceptMarkdown = true)
                        }
                        val allOriginsDeferred = async {
                            httpGet("https://api.allorigins.win/raw?url=$encodedUrl", config, customHeaders)
                        }
                        val jinaRes = jinaDeferred.await()
                        val allOriginsRes = allOriginsDeferred.await()

                        if (jinaRes.isSuccess && jinaRes.body.length > 80 && !looksBlocked(jinaRes.body)) {
                            readerMarkdown = jinaRes.body
                            httpStatus = jinaRes.code
                            emit(LogStage.NET, "r.jina.ai OK (${jinaRes.body.length} chars)")
                        } else {
                            emit(LogStage.NET, "r.jina.ai partial/unavailable (${jinaRes.code})", warn = true)
                        }

                        if (allOriginsRes.isSuccess && allOriginsRes.body.length > 100 && !looksBlocked(allOriginsRes.body)) {
                            rawHtml = allOriginsRes.body
                            if (httpStatus == 0) httpStatus = allOriginsRes.code
                            emit(LogStage.NET, "allorigins raw DOM OK (${allOriginsRes.body.length} chars)")
                        } else {
                            emit(LogStage.NET, "allorigins throttled (${allOriginsRes.code}), attempting direct stealth fetch", warn = true)
                            val directRes = httpGet(targetUrl, config, customHeaders)
                            if (directRes.isSuccess && directRes.body.length > 100 && !looksBlocked(directRes.body)) {
                                rawHtml = directRes.body
                                if (httpStatus == 0) httpStatus = directRes.code
                                emit(LogStage.NET, "Direct stealth DOM OK (${directRes.body.length} chars)")
                            }
                        }

                        source = when {
                            readerMarkdown.isNotBlank() && rawHtml.isNotBlank() -> FetchSource.JINA_AND_ALLORIGINS
                            readerMarkdown.isNotBlank() -> FetchSource.JINA_READER
                            rawHtml.isNotBlank() -> FetchSource.ALLORIGINS_RAW
                            else -> FetchSource.AI_GROUNDED_FALLBACK
                        }
                    }
                }

                TransportMode.READER_PROXY -> {
                    emit(LogStage.NET, "Routing through r.jina.ai stealth reader proxy")
                    val jinaRes = httpGet("https://r.jina.ai/$targetUrl", config, customHeaders, acceptMarkdown = true)
                    if (jinaRes.isSuccess && jinaRes.body.length > 60 && !looksBlocked(jinaRes.body)) {
                        readerMarkdown = jinaRes.body
                        httpStatus = jinaRes.code
                        source = FetchSource.JINA_READER
                        emit(LogStage.NET, "r.jina.ai OK (${jinaRes.body.length} chars)")
                    }
                }

                TransportMode.DIRECT -> {
                    emit(LogStage.NET, "Executing direct stealth OkHttp request")
                    val directRes = httpGet(targetUrl, config, customHeaders)
                    if (directRes.isSuccess && directRes.body.length > 80 && !looksBlocked(directRes.body)) {
                        rawHtml = directRes.body
                        httpStatus = directRes.code
                        source = FetchSource.DIRECT_STEALTH
                        emit(LogStage.NET, "Direct fetch HTTP ${directRes.code} (${directRes.body.length} chars)")
                    } else {
                        emit(LogStage.NET, "Direct fetch failed (${directRes.code}: ${directRes.error})", warn = true)
                    }
                }

                TransportMode.CUSTOM_SERVER -> {
                    val endpoint = config.customServerUrl.trim()
                    if (endpoint.isBlank()) {
                        emit(LogStage.NET, "No Custom Obscura Server URL set -> falling back to Auto Bypass", warn = true)
                        val jinaRes = httpGet("https://r.jina.ai/$targetUrl", config, customHeaders, acceptMarkdown = true)
                        if (jinaRes.isSuccess && jinaRes.body.length > 60) {
                            readerMarkdown = jinaRes.body
                            httpStatus = jinaRes.code
                            source = FetchSource.JINA_READER
                        }
                    } else {
                        val separator = if (endpoint.contains("?")) "&" else "?"
                        val customTarget = "${endpoint}${separator}url=$encodedUrl"
                        emit(LogStage.NET, "Routing via Custom Obscura CDP/MCP Server")
                        val customRes = httpGet(customTarget, config, customHeaders)
                        if (customRes.isSuccess && customRes.body.length > 40) {
                            rawHtml = customRes.body
                            httpStatus = customRes.code
                            source = FetchSource.CUSTOM_PROXY
                            emit(LogStage.NET, "Custom Server OK (${customRes.body.length} chars)")
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Primary fetch exception for $targetUrl", e)
            emit(LogStage.NET, "Primary transport error: ${e.localizedMessage ?: "network error"}", warn = true)
        }

        // 5. Layer 2: Automatic Gemini Search Grounding Fallback whenever direct/proxy fails
        var fallbackTitle: String? = null
        if (rawHtml.isBlank() && readerMarkdown.isBlank()) {
            emit(LogStage.AI_FALLBACK, "Target blocked direct/proxy fetch -> engaging Gemini Search Grounding fallback", warn = true)
            val grounded = aiEngine.fetchWithSearchGrounding(targetUrl)
            if (grounded.isSuccess) {
                val (gTitle, gMarkdown) = grounded.getOrThrow()
                fallbackTitle = gTitle
                readerMarkdown = gMarkdown
                source = FetchSource.AI_GROUNDED_FALLBACK
                httpStatus = 200
                emit(LogStage.AI_FALLBACK, "Gemini Search Grounding recovered ${gMarkdown.length} chars")
            } else {
                val errMsg = grounded.exceptionOrNull()?.localizedMessage ?: "Unable to retrieve target page."
                emit(LogStage.ERROR, "All fetch layers failed: $errMsg", err = true)
                return@withContext NetworkFetchOutcome.Error(errMsg, targetUrl)
            }
        }

        // 6. Synthesize HTML if only Markdown was returned, or Markdown if only HTML was returned
        val pageTitle = fallbackTitle
            ?: if (rawHtml.isNotBlank()) {
                ObscuraDomEngine.extractTitle(rawHtml, targetUrl)
            } else {
                extractTitleFromJina(readerMarkdown, targetUrl)
            }

        val effectiveRawHtml = rawHtml.ifBlank {
            ObscuraDomEngine.markdownToPreviewHtml(pageTitle, targetUrl, readerMarkdown, source.badge)
        }

        // 7. Ad & Tracker Blocklist Filter
        val extraKeywords = activeRules
            .filter { it.type == InterceptorRuleType.BLOCK_KEYWORD.name }
            .map { it.pattern }

        val adBlockResult = if (config.adBlockEnabled) {
            ObscuraDomEngine.stripAdsAndTrackers(effectiveRawHtml, targetUrl, extraKeywords).also {
                emit(LogStage.ADBLOCK, "Filtered ${it.blockedCount} ad/tracker node(s)")
            }
        } else {
            emit(LogStage.ADBLOCK, "Ad & Tracker Blocklist paused", warn = true)
            AdBlockResult(effectiveRawHtml, 0, emptyList())
        }

        val effectiveMarkdown = readerMarkdown.ifBlank {
            ObscuraDomEngine.htmlToCleanMarkdown(adBlockResult.sanitizedHtml, targetUrl)
        }

        emit(LogStage.DOM, "DOM parsed (${adBlockResult.sanitizedHtml.length} bytes) | Reader (${effectiveMarkdown.length} chars)")
        val elapsed = System.currentTimeMillis() - startMs
        emit(LogStage.READY, "Ready in ${elapsed}ms via ${source.badge}")

        NetworkFetchOutcome.Success(
            FetchedPage(
                requestedUrl = rawUrl,
                finalUrl = targetUrl,
                title = pageTitle,
                rawHtml = effectiveRawHtml,
                sanitizedHtml = adBlockResult.sanitizedHtml,
                cleanMarkdown = effectiveMarkdown,
                fetchSource = source,
                statusCode = if (httpStatus == 0) 200 else httpStatus,
                blockedTrackersCount = adBlockResult.blockedCount,
                blockedTrackersList = adBlockResult.blockedMatches,
                robotsStatus = robotsStatus,
                latencyMs = elapsed
            )
        )
    }

    private data class RawHttpResult(
        val isSuccess: Boolean,
        val code: Int,
        val body: String,
        val error: String = ""
    )

    private fun httpGet(
        url: String,
        config: NetworkFetchConfig,
        customHeaders: Map<String, String>,
        acceptMarkdown: Boolean = false
    ): RawHttpResult {
        return try {
            val builder = Request.Builder().url(url).get()
            if (config.stealthModeEnabled) {
                builder.header("User-Agent", config.profile.userAgent)
                builder.header("Sec-CH-UA", config.profile.secChUa)
                builder.header("Sec-CH-UA-Platform", config.profile.platform)
                builder.header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
                builder.header("DNT", "1")
            }
            if (acceptMarkdown) {
                builder.header("Accept", "text/markdown, text/plain;q=0.9, */*;q=0.8")
            } else {
                builder.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            }
            if (config.cookieHeader.isNotBlank() && !url.startsWith("https://r.jina.ai") && !url.startsWith("https://api.allorigins.win")) {
                builder.header("Cookie", config.cookieHeader)
            }
            customHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    try { builder.header(k, v) } catch (_: Exception) {}
                }
            }
            client.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                RawHttpResult(
                    isSuccess = response.isSuccessful && text.isNotBlank(),
                    code = response.code,
                    body = text,
                    error = if (response.isSuccessful) "" else response.message
                )
            }
        } catch (e: Exception) {
            RawHttpResult(false, 0, "", e.localizedMessage ?: "Connection failed")
        }
    }

    private fun checkRobotsTxt(targetUrl: String, config: NetworkFetchConfig): Pair<Boolean, String> {
        return try {
            val uri = URI(targetUrl)
            val origin = "${uri.scheme}://${uri.host}"
            val path = uri.rawPath?.ifEmpty { "/" } ?: "/"
            val res = httpGet("$origin/robots.txt", config, emptyMap())
            if (!res.isSuccess) return true to "No robots.txt (${res.code})"
            var inWildcard = false
            for (rawLine in res.body.lines()) {
                val line = rawLine.substringBefore("#").trim()
                if (line.startsWith("User-agent:", ignoreCase = true)) {
                    val ua = line.substringAfter(":").trim()
                    inWildcard = ua == "*"
                } else if (inWildcard && line.startsWith("Disallow:", ignoreCase = true)) {
                    val disallowed = line.substringAfter(":").trim()
                    if (disallowed.isNotEmpty() && path.startsWith(disallowed)) {
                        return false to "Disallowed ($disallowed)"
                    }
                }
            }
            true to "Allowed by robots.txt"
        } catch (_: Exception) {
            true to "robots.txt unreachable"
        }
    }

    private fun looksBlocked(body: String): Boolean {
        val sample = body.take(1500).lowercase(Locale.US)
        return sample.contains("just a moment...") && sample.contains("cloudflare") ||
            sample.contains("attention required! | cloudflare") ||
            sample.contains("access denied") && body.length < 1200 ||
            sample.contains("enable javascript and cookies to continue") && body.length < 2500
    }

    private fun extractTitleFromJina(markdown: String, fallbackUrl: String): String {
        val titleLine = markdown.lines().firstOrNull { it.startsWith("Title:", ignoreCase = true) }
        if (titleLine != null) {
            return titleLine.substringAfter(":").trim().ifEmpty { fallbackUrl }
        }
        val h1 = markdown.lines().firstOrNull { it.startsWith("# ") }
        return h1?.removePrefix("# ")?.trim().orEmpty().ifEmpty { fallbackUrl }
    }
}
