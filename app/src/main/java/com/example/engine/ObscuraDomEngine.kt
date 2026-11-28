package com.example.engine

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

data class AdBlockResult(
    val sanitizedHtml: String,
    val blockedCount: Int,
    val blockedMatches: List<String>
)

/**
 * Obscura DOM, CSS Selector (selector.rs), Accessibility Tree (accessibility.rs),
 * Ad/Tracker Stripper, Markdown Converter, and Structured Data Extractor.
 */
object ObscuraDomEngine {

    private val defaultTrackerSignatures = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googleadservices.com",
        "facebook.net",
        "fbevents.js",
        "connect.facebook",
        "hotjar.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "scorecardresearch.com",
        "adservice.google",
        "ads-twitter.com",
        "amazon-adsystem.com",
        "quantserve.com",
        "mixpanel.com",
        "segment.io",
        "clarity.ms"
    )

    private val emailRegex = Regex("""[a-zA-Z0-9._%+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]{2,}""")

    fun stripAdsAndTrackers(
        html: String,
        baseUrl: String,
        extraBlockedKeywords: List<String> = emptyList()
    ): AdBlockResult {
        if (html.isBlank()) return AdBlockResult("", 0, emptyList())
        val doc = Jsoup.parse(html, baseUrl)
        val blocked = mutableListOf<String>()
        val signatures = (defaultTrackerSignatures + extraBlockedKeywords.map { it.lowercase(Locale.US) })
            .filter { it.isNotBlank() }

        // Strip matching scripts, iframes, links, and tracking pixels
        doc.select("script, iframe, noscript, img, link, ins").forEach { el ->
            val src = el.attr("src").lowercase(Locale.US)
            val href = el.attr("href").lowercase(Locale.US)
            val dataSrc = el.attr("data-src").lowercase(Locale.US)
            val inlineCode = el.data().lowercase(Locale.US)
            val classAttr = el.className().lowercase(Locale.US)
            val idAttr = el.id().lowercase(Locale.US)

            val matchedSig = signatures.firstOrNull { sig ->
                src.contains(sig) || href.contains(sig) || dataSrc.contains(sig) || inlineCode.contains(sig)
            }

            val isAdSlot = el.tagName() == "ins" && classAttr.contains("adsbygoogle") ||
                (el.tagName() == "img" && (el.attr("width") == "1" || el.attr("height") == "1")) ||
                (el.tagName() == "iframe" && (classAttr.contains("ad-") || idAttr.contains("google_ads")))

            if (matchedSig != null) {
                blocked.add("${el.tagName()}: $matchedSig")
                el.remove()
            } else if (isAdSlot) {
                blocked.add("${el.tagName()}: ad-slot/pixel")
                el.remove()
            }
        }

        return AdBlockResult(
            sanitizedHtml = doc.outerHtml(),
            blockedCount = blocked.size,
            blockedMatches = blocked.distinct().take(40)
        )
    }

    fun extractTitle(html: String, fallbackUrl: String): String {
        if (html.isBlank()) return fallbackUrl
        val doc = Jsoup.parse(html, fallbackUrl)
        return doc.title().trim().ifEmpty {
            doc.selectFirst("h1")?.text()?.trim().orEmpty().ifEmpty { fallbackUrl }
        }
    }

    /**
     * CSS Selector Tester (selector.rs)
     */
    fun queryCssSelector(html: String, baseUrl: String, selector: String): Result<List<DomMatch>> {
        val cleanSelector = selector.trim()
        if (cleanSelector.isEmpty()) return Result.success(emptyList())
        if (html.isBlank()) return Result.success(emptyList())

        return try {
            val doc = Jsoup.parse(html, baseUrl)
            val elements = doc.select(cleanSelector)
            val matches = elements.take(150).mapIndexed { index, el ->
                val attrs = el.attributes().asList()
                    .take(6)
                    .joinToString(" ") { "${it.key}=\"${it.value.take(48)}\"" }
                DomMatch(
                    index = index + 1,
                    tagName = el.tagName(),
                    idAttr = el.id(),
                    classAttr = el.className(),
                    textPreview = el.text().trim().take(240),
                    outerHtml = el.outerHtml().take(1200),
                    attributesSummary = attrs
                )
            }
            Result.success(matches)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid CSS selector '$cleanSelector': ${e.message}"))
        }
    }

    /**
     * Accessibility Tree Viewer (accessibility.rs)
     */
    fun buildAccessibilityTree(html: String, baseUrl: String): List<AccessibilityNode> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        val nodes = mutableListOf<AccessibilityNode>()

        fun walk(el: Element, depth: Int) {
            if (nodes.size >= 220) return
            val tag = el.tagName().lowercase(Locale.US)
            if (tag in setOf("script", "style", "noscript", "svg", "path", "meta", "link")) return

            val explicitRole = el.attr("role").trim()
            val ariaLabel = el.attr("aria-label").trim()
            val altText = el.attr("alt").trim()
            val titleAttr = el.attr("title").trim()

            val inferredRole = explicitRole.ifEmpty {
                when (tag) {
                    "header" -> "banner"
                    "nav" -> "navigation"
                    "main" -> "main"
                    "aside" -> "complementary"
                    "footer" -> "contentinfo"
                    "article" -> "article"
                    "section" -> if (ariaLabel.isNotEmpty()) "region" else ""
                    "form" -> "form"
                    "h1", "h2", "h3", "h4", "h5", "h6" -> "heading (level ${tag.drop(1)})"
                    "a" -> if (el.hasAttr("href")) "link" else ""
                    "button" -> "button"
                    "input" -> "input:${el.attr("type").ifEmpty { "text" }}"
                    "select" -> "combobox"
                    "textarea" -> "textbox"
                    "table" -> "table"
                    "ul", "ol" -> "list"
                    "img" -> if (altText.isNotEmpty() || ariaLabel.isNotEmpty()) "img" else ""
                    else -> ""
                }
            }

            var nextDepth = depth
            if (inferredRole.isNotEmpty()) {
                val ownLabel = when {
                    ariaLabel.isNotEmpty() -> ariaLabel
                    altText.isNotEmpty() -> altText
                    tag in setOf("h1", "h2", "h3", "h4", "h5", "h6", "a", "button") -> el.text().trim()
                    tag == "input" -> el.attr("placeholder").ifEmpty { el.attr("name") }
                    titleAttr.isNotEmpty() -> titleAttr
                    else -> el.ownText().trim()
                }.take(110)

                val detail = when (tag) {
                    "a" -> el.absUrl("href").ifEmpty { el.attr("href") }.take(72)
                    "form" -> el.attr("action").take(64)
                    else -> el.id().takeIf { it.isNotEmpty() }?.let { "#$it" }.orEmpty()
                }

                nodes.add(
                    AccessibilityNode(
                        role = inferredRole,
                        name = ownLabel.ifEmpty { "(landmark)" },
                        tag = tag,
                        depth = depth.coerceAtMost(5),
                        detail = detail
                    )
                )
                nextDepth = depth + 1
            }

            el.children().forEach { child -> walk(child, nextDepth) }
        }

        val body = doc.body()
        nodes.add(
            AccessibilityNode(
                role = "RootWebArea",
                name = doc.title().ifBlank { baseUrl },
                tag = "document",
                depth = 0,
                detail = baseUrl
            )
        )
        body?.children()?.forEach { walk(it, 1) }
        return nodes
    }

    /**
     * Structured Data Extractor (Links, Emails, Images, Tables, Headings)
     */
    fun extractStructuredData(html: String, baseUrl: String, markdownFallback: String = ""): ExtractedDataBundle {
        if (html.isBlank()) {
            val emails = emailRegex.findAll(markdownFallback).map { it.value }.distinct().toList()
            return ExtractedDataBundle(emails = emails)
        }
        val doc: Document = Jsoup.parse(html, baseUrl)

        val links = doc.select("a[href]")
            .mapNotNull { el ->
                val href = el.absUrl("href").ifBlank { el.attr("href").trim() }
                if (href.isBlank() || href.startsWith("javascript:")) null
                else ExtractedLink(
                    text = el.text().trim().ifEmpty { el.attr("aria-label").trim().ifEmpty { href } }.take(120),
                    href = href
                )
            }
            .distinctBy { it.href }
            .take(200)

        val mailtoEmails = doc.select("a[href^=mailto:]")
            .map { it.attr("href").removePrefix("mailto:").substringBefore("?").trim() }
        val textEmails = emailRegex.findAll(doc.text() + "\n" + markdownFallback).map { it.value }.toList()
        val emails = (mailtoEmails + textEmails).filter { it.contains("@") }.distinct().take(100)

        val images = doc.select("img[src]")
            .mapNotNull { el ->
                val src = el.absUrl("src").ifBlank { el.attr("src").trim() }
                if (src.isBlank() || src.startsWith("data:image/gif")) null
                else ExtractedImage(
                    alt = el.attr("alt").trim().ifEmpty { "Image" }.take(100),
                    src = src
                )
            }
            .distinctBy { it.src }
            .take(120)

        val headings = doc.select("h1, h2, h3, h4, h5, h6")
            .mapNotNull { el ->
                val text = el.text().trim()
                if (text.isBlank()) null
                else ExtractedHeading(
                    level = el.tagName().drop(1).toIntOrNull() ?: 2,
                    text = text.take(160)
                )
            }
            .take(120)

        val tables = doc.select("table").take(15).mapNotNull { table ->
            val headers = table.select("thead th, tr:first-child th").map { it.text().trim() }
                .filter { it.isNotEmpty() }
            val rows = table.select("tr").mapNotNull { row ->
                val cells = row.select("td").map { it.text().trim() }
                if (cells.isEmpty()) null else cells
            }.take(50)
            if (headers.isEmpty() && rows.isEmpty()) null else ExtractedTable(headers, rows)
        }

        return ExtractedDataBundle(
            links = links,
            emails = emails,
            images = images,
            tables = tables,
            headings = headings
        )
    }

    /**
     * Clean Markdown Extractor (obscura-js/markdown)
     */
    fun htmlToCleanMarkdown(html: String, baseUrl: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parse(html, baseUrl)
        doc.select("script, style, noscript, svg, nav, footer, aside, iframe, form").remove()
        val root = doc.selectFirst("article, main, [role=main]") ?: doc.body() ?: return ""

        val sb = StringBuilder()
        val title = doc.title().trim()
        if (title.isNotEmpty()) {
            sb.append("# ").append(title).append("\n\n")
            sb.append("> Source: ").append(baseUrl).append("\n\n")
        }

        root.select("h1, h2, h3, h4, p, li, pre, blockquote, tr").forEach { el ->
            val text = el.text().trim()
            if (text.isEmpty()) return@forEach
            when (el.tagName().lowercase(Locale.US)) {
                "h1" -> sb.append("# ").append(text).append("\n\n")
                "h2" -> sb.append("## ").append(text).append("\n\n")
                "h3" -> sb.append("### ").append(text).append("\n\n")
                "h4" -> sb.append("#### ").append(text).append("\n\n")
                "p" -> if (text.length > 2) sb.append(text).append("\n\n")
                "li" -> sb.append("- ").append(text).append("\n")
                "blockquote" -> sb.append("> ").append(text).append("\n\n")
                "pre" -> sb.append("```\n").append(el.text()).append("\n```\n\n")
                "tr" -> {
                    val cells = el.select("th, td").map { it.text().trim() }
                    if (cells.isNotEmpty()) {
                        sb.append("| ").append(cells.joinToString(" | ")).append(" |\n")
                    }
                }
            }
        }

        val result = sb.toString().trim()
        return if (result.length > 60) result else doc.body()?.text()?.trim().orEmpty()
    }

    /**
     * Synthesizes clean HTML from Markdown when only Jina Reader or AI Grounding returned content.
     */
    fun markdownToPreviewHtml(title: String, url: String, markdown: String, badge: String): String {
        val escapedLines = markdown.lines().joinToString("\n") { line ->
            val esc = escapeHtml(line)
            when {
                line.startsWith("### ") -> "<h3>${escapeHtml(line.removePrefix("### "))}</h3>"
                line.startsWith("## ") -> "<h2>${escapeHtml(line.removePrefix("## "))}</h2>"
                line.startsWith("# ") -> "<h1>${escapeHtml(line.removePrefix("# "))}</h1>"
                line.startsWith("- ") || line.startsWith("* ") -> "<li>${escapeHtml(line.drop(2))}</li>"
                line.startsWith("> ") -> "<blockquote>${escapeHtml(line.removePrefix("> "))}</blockquote>"
                line.isBlank() -> "<br/>"
                else -> "<p>$esc</p>"
            }
        }
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>${escapeHtml(title)}</title>
            </head>
            <body>
              <article>
                <div class="obscura-badge">${escapeHtml(badge)} · ${escapeHtml(url)}</div>
                $escapedLines
              </article>
            </body>
            </html>
        """.trimIndent()
    }

    /**
     * Injects emulation CSS (Dark/Light color-scheme, reduced motion, responsive image bounds)
     * into fetched HTML for the Sandboxed Rendered View.
     */
    fun buildSandboxedPreviewHtml(
        sanitizedHtml: String,
        baseUrl: String,
        emulation: EmulationConfig
    ): String {
        val isDark = emulation.colorScheme == ColorSchemeEmulation.DARK
        val bg = if (isDark) "#0B111C" else "#FFFFFF"
        val fg = if (isDark) "#E5EEF8" else "#111827"
        val link = if (isDark) "#00E5FF" else "#0284C7"
        val border = if (isDark) "#1E2D42" else "#CBD5E1"
        val motionCss = if (emulation.reducedMotion) {
            "*, *::before, *::after { animation-duration: 0.001ms !important; animation-iteration-count: 1 !important; transition-duration: 0.001ms !important; scroll-behavior: auto !important; }"
        } else ""

        val injectedHead = """
            <base href="${escapeHtml(baseUrl)}" />
            <meta name="color-scheme" content="${if (isDark) "dark" else "light"}" />
            <style>
              :root { color-scheme: ${if (isDark) "dark" else "light"}; }
              html, body {
                background-color: $bg !important;
                color: $fg !important;
                font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                line-height: 1.6;
                padding: 12px;
                margin: 0;
                word-wrap: break-word;
                overflow-x: hidden;
              }
              a { color: $link !important; }
              img, video, iframe { max-width: 100% !important; height: auto !important; border-radius: 8px; }
              pre, code { background: ${if (isDark) "#131D2E" else "#F1F5F9"}; padding: 4px 6px; border-radius: 6px; overflow-x: auto; }
              table { border-collapse: collapse; width: 100%; margin: 12px 0; }
              th, td { border: 1px solid $border; padding: 6px 8px; text-align: left; }
              blockquote { border-left: 3px solid $link; margin: 10px 0; padding-left: 12px; opacity: 0.9; }
              .obscura-badge { font-family: monospace; font-size: 11px; color: $link; margin-bottom: 12px; padding: 6px 10px; border: 1px solid $border; border-radius: 8px; }
              $motionCss
            </style>
        """.trimIndent()

        val doc = Jsoup.parse(sanitizedHtml, baseUrl)
        // Strip inline event handlers for sandbox safety
        doc.select("script").remove()
        doc.head().prepend(injectedHead)
        return doc.outerHtml()
    }

    private fun escapeHtml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
