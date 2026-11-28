package com.example.engine

import java.net.URI
import java.util.Locale

sealed interface SsrfCheckResult {
    data class Allowed(val normalizedUrl: String, val host: String) : SsrfCheckResult
    data class Blocked(
        val inputUrl: String,
        val reason: String,
        val ruleId: String
    ) : SsrfCheckResult
}

/**
 * Built-in SSRF Guard (obscura-ssrf):
 * Normalizes URLs with auto-HTTPS and blocks loopback, RFC1918 private networks,
 * cloud metadata link-local addresses, local/internal domains, and dangerous schemes.
 */
object ObscuraSsrfGuard {

    private val dangerousSchemes = setOf(
        "file", "javascript", "data", "ftp", "gopher", "dict", "ldap", "ldaps", "content", "chrome"
    )

    private val ipv4Regex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun evaluate(rawInput: String): SsrfCheckResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return SsrfCheckResult.Blocked(
                inputUrl = rawInput,
                reason = "Target URL cannot be empty.",
                ruleId = "SSRF-EMPTY"
            )
        }

        val lower = trimmed.lowercase(Locale.US)
        for (scheme in dangerousSchemes) {
            if (lower.startsWith("$scheme:")) {
                return SsrfCheckResult.Blocked(
                    inputUrl = trimmed,
                    reason = "Protocol '$scheme://' is prohibited by obscura-ssrf.",
                    ruleId = "SSRF-SCHEME-${scheme.uppercase(Locale.US)}"
                )
            }
        }

        val withScheme = when {
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            trimmed.contains(" ") || !trimmed.contains(".") -> {
                // Treat non-URL search queries as a safe DuckDuckGo / Wikipedia lookup or HTTPS host
                if (lower == "localhost" || lower.startsWith("localhost:") || lower.startsWith("localhost/")) {
                    "http://$trimmed"
                } else {
                    val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
                    "https://en.wikipedia.org/w/index.php?search=$encoded"
                }
            }
            else -> "https://$trimmed"
        }

        val uri = try {
            URI(withScheme)
        } catch (e: Exception) {
            return SsrfCheckResult.Blocked(
                inputUrl = trimmed,
                reason = "Malformed URL syntax: ${e.localizedMessage ?: "invalid URI"}",
                ruleId = "SSRF-MALFORMED"
            )
        }

        val scheme = uri.scheme?.lowercase(Locale.US) ?: ""
        if (scheme != "http" && scheme != "https") {
            return SsrfCheckResult.Blocked(
                inputUrl = trimmed,
                reason = "Only HTTP/HTTPS schemes are permitted (found '$scheme').",
                ruleId = "SSRF-SCHEME-INVALID"
            )
        }

        val rawHost = uri.host?.lowercase(Locale.US)?.trim('[', ']') ?: ""
        if (rawHost.isEmpty()) {
            return SsrfCheckResult.Blocked(
                inputUrl = trimmed,
                reason = "Target URL is missing a valid hostname.",
                ruleId = "SSRF-NO-HOST"
            )
        }

        // Block localhost & internal DNS suffixes
        if (rawHost == "localhost" ||
            rawHost.endsWith(".localhost") ||
            rawHost.endsWith(".local") ||
            rawHost.endsWith(".internal") ||
            rawHost == "metadata.google.internal" ||
            rawHost == "ip6-localhost" ||
            rawHost == "ip6-loopback"
        ) {
            return SsrfCheckResult.Blocked(
                inputUrl = trimmed,
                reason = "Blocked internal/loopback hostname '$rawHost'.",
                ruleId = "SSRF-LOOPBACK-HOST"
            )
        }

        // Block IPv6 loopback / private / link-local
        if (rawHost == "::1" ||
            rawHost == "::" ||
            rawHost.startsWith("fe80:") ||
            rawHost.startsWith("fc") ||
            rawHost.startsWith("fd") ||
            rawHost.startsWith("::ffff:127.") ||
            rawHost.startsWith("::ffff:10.") ||
            rawHost.startsWith("::ffff:192.168.")
        ) {
            return SsrfCheckResult.Blocked(
                inputUrl = trimmed,
                reason = "Blocked private/loopback IPv6 target '$rawHost'.",
                ruleId = "SSRF-IPV6-PRIVATE"
            )
        }

        // Block private/loopback/metadata IPv4 ranges
        val ipMatch = ipv4Regex.matchEntire(rawHost)
        if (ipMatch != null) {
            val a = ipMatch.groupValues[1].toIntOrNull() ?: 999
            val b = ipMatch.groupValues[2].toIntOrNull() ?: 999
            val c = ipMatch.groupValues[3].toIntOrNull() ?: 999
            val d = ipMatch.groupValues[4].toIntOrNull() ?: 999
            if (a > 255 || b > 255 || c > 255 || d > 255) {
                return SsrfCheckResult.Blocked(
                    inputUrl = trimmed,
                    reason = "Invalid IPv4 octets in '$rawHost'.",
                    ruleId = "SSRF-IPV4-INVALID"
                )
            }
            val blockReason = when {
                a == 127 -> "Loopback range 127.0.0.0/8 blocked ($rawHost)."
                a == 10 -> "RFC1918 private network 10.0.0.0/8 blocked ($rawHost)."
                a == 192 && b == 168 -> "RFC1918 private network 192.168.0.0/16 blocked ($rawHost)."
                a == 172 && b in 16..31 -> "RFC1918 private network 172.16.0.0/12 blocked ($rawHost)."
                a == 169 && b == 254 -> "Cloud metadata / link-local 169.254.0.0/16 blocked ($rawHost)."
                a == 0 -> "Zero-network 0.0.0.0/8 blocked ($rawHost)."
                a == 100 && b in 64..127 -> "CGNAT private range 100.64.0.0/10 blocked ($rawHost)."
                else -> null
            }
            if (blockReason != null) {
                return SsrfCheckResult.Blocked(
                    inputUrl = trimmed,
                    reason = blockReason,
                    ruleId = "SSRF-IPV4-PRIVATE"
                )
            }
        }

        // Block hex/decimal obfuscated IPs like http://2130706433 or http://0x7f000001
        if (rawHost.all { it.isDigit() } || rawHost.startsWith("0x")) {
            return SsrfCheckResult.Blocked(
                inputUrl = trimmed,
                reason = "Obfuscated numeric/hex IP address '$rawHost' blocked.",
                ruleId = "SSRF-OBFUSCATED-IP"
            )
        }

        // Auto-upgrade bare HTTP to HTTPS for public hosts unless explicitly testing HTTP
        val finalUrl = if (scheme == "http") {
            "https://" + withScheme.removePrefix("http://")
        } else {
            withScheme
        }

        return SsrfCheckResult.Allowed(normalizedUrl = finalUrl, host = rawHost)
    }
}
