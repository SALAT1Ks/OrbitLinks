package com.example.orbitlinks.util

import android.net.Uri
import java.net.URI
import java.util.Locale

object UrlHelper {

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")

    fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        return if (schemeRegex.matches(trimmed)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun extractHost(rawUrl: String): String {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isEmpty()) return ""
        return runCatching {
            URI(normalized).host?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()
        }.getOrDefault("")
    }

    fun displayDomain(rawUrl: String): String {
        val host = extractHost(rawUrl)
        return host.removePrefix("www.")
    }

    fun isGoogleDomain(host: String): Boolean {
        val clean = host.lowercase(Locale.ROOT).trimEnd('.')
        if (clean.isEmpty()) return false
        return clean == "google.com" ||
            clean.endsWith(".google.com") ||
            clean == "youtube.com" ||
            clean.endsWith(".youtube.com") ||
            clean == "youtu.be"
    }

    fun buildLaunchUri(rawUrl: String, googleAuthUser: String?): Uri {
        val normalized = normalizeUrl(rawUrl)
        val uri = Uri.parse(normalized)
        val authUser = googleAuthUser?.trim()?.takeIf { it.isNotEmpty() } ?: return uri
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()
        if (!isGoogleDomain(host) || uri.isOpaque) {
            return uri
        }

        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            if (!name.equals("authuser", ignoreCase = true)) {
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
        }
        builder.appendQueryParameter("authuser", authUser)
        return builder.build()
    }

    fun suggestTitle(rawUrl: String): String {
        val domain = displayDomain(rawUrl)
        if (domain.isEmpty()) return ""
        val label = when {
            domain.endsWith(".google.com") -> domain.removeSuffix(".google.com").substringAfterLast('.')
            else -> domain.substringBefore('.')
        }
        if (label.isEmpty()) return domain
        return label.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
        }
    }

    fun monogramLetters(title: String, rawUrl: String): String {
        val source = title.trim().ifEmpty { displayDomain(rawUrl) }
        if (source.isEmpty()) return "?"
        val words = source.split(Regex("[\\s._-]+")).filter { it.isNotEmpty() }
        val chars = when {
            words.size >= 2 -> "${words[0].first()}${words[1].first()}"
            source.length >= 2 -> source.take(2)
            else -> source.take(1)
        }
        return chars.uppercase(Locale.getDefault())
    }
}
