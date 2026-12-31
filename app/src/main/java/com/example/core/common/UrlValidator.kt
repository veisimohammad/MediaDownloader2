package com.example.core.common

import java.net.URI

sealed interface UrlValidationResult {
    data class Valid(val normalizedUrl: String, val host: String, val scheme: String) : UrlValidationResult
    data class Invalid(val reason: String) : UrlValidationResult
}

object UrlValidator {
    private val dangerousSchemes = setOf("javascript", "file", "content", "data", "intent", "ftp")
    private const val MAX_URL_LENGTH = 2048

    fun validate(rawInput: String): UrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("Empty URL")
        }
        if (trimmed.length > MAX_URL_LENGTH) {
            return UrlValidationResult.Invalid("URL too long")
        }
        if (trimmed.any { it == '\n' || it == '\r' || it == '\u0000' }) {
            return UrlValidationResult.Invalid("Control characters in URL")
        }

        val withScheme = if (trimmed.contains("://")) {
            trimmed
        } else if (trimmed.startsWith("www.", ignoreCase = true) || trimmed.contains('.')) {
            "https://$trimmed"
        } else {
            return UrlValidationResult.Invalid("Missing scheme or domain")
        }

        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme in dangerousSchemes || (scheme != "http" && scheme != "https")) {
                return UrlValidationResult.Invalid("Unsupported scheme: $scheme")
            }
            val host = uri.host?.lowercase().orEmpty()
            if (host.isBlank() || !host.contains('.') && host != "localhost") {
                return UrlValidationResult.Invalid("Invalid host")
            }
            // Reject control/shell injection characters in URL path/query is already handled since we never invoke shells.
            UrlValidationResult.Valid(
                normalizedUrl = uri.toASCIIString(),
                host = host,
                scheme = scheme
            )
        } catch (e: Exception) {
            UrlValidationResult.Invalid(e.message ?: "Malformed URL")
        }
    }

    fun extractFirstUrlFromText(text: String): String? {
        val regex = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.value?.trimEnd('.', ',', ';', ')', ']')
    }

    fun sanitizeFileName(rawName: String, fallback: String = "media_download"): String {
        val decoded = runCatching {
            java.net.URLDecoder.decode(rawName, Charsets.UTF_8.name())
        }.getOrDefault(rawName)

        val cleaned = decoded
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""[<>:"/\\|?*\x00-\x1F]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimStart('.')
            .take(120)

        return if (cleaned.isBlank()) fallback else cleaned
    }
}
