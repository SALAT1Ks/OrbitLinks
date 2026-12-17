package com.example.orbitlinks.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.example.orbitlinks.util.UrlHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.TimeUnit

class FaviconManager(context: Context) {

    private val appContext = context.applicationContext

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val faviconsDir: File
        get() = File(appContext.filesDir, FAVICONS_DIR).apply { mkdirs() }

    /**
     * Tries to resolve a high-resolution icon from HTML link tags (apple-touch-icon / icon),
     * falling back to Google S2 / DuckDuckGo / root favicon.ico, and stores a ready-to-draw
     * circular PNG in internal storage (`filesDir/favicons/`).
     */
    suspend fun fetchAndSaveFavicon(linkId: String, rawUrl: String): String? =
        withContext(Dispatchers.IO) {
            val normalizedUrl = UrlHelper.normalizeUrl(rawUrl)
            val parsed = runCatching { URI(normalizedUrl) }.getOrNull() ?: return@withContext null
            val host = parsed.host?.takeIf { it.isNotBlank() } ?: return@withContext null
            val scheme = parsed.scheme ?: "https"
            val origin = "$scheme://$host" + if (parsed.port > 0) ":${parsed.port}" else ""

            val htmlCandidates = discoverIconsFromHtml(normalizedUrl)
            val fallbackCandidates = listOf(
                "https://www.google.com/s2/favicons?domain=${Uri.encode(host)}&sz=128",
                "$origin/apple-touch-icon.png",
                "$origin/apple-touch-icon-precomposed.png",
                "https://icons.duckduckgo.com/ip3/${Uri.encode(host)}.ico",
                "$origin/favicon.ico",
            )

            val allCandidates = (htmlCandidates + fallbackCandidates).distinct()
            var bestFallbackBitmap: Bitmap? = null

            for (candidateUrl in allCandidates) {
                val bitmap = loadBitmapViaCoil(candidateUrl) ?: continue
                if (bitmap.width >= 48 && bitmap.height >= 48) {
                    return@withContext saveCircularBitmap(
                        linkId = linkId,
                        source = bitmap,
                        addBackingForTransparency = true,
                    )
                }
                if (bestFallbackBitmap == null || bitmap.width > bestFallbackBitmap.width) {
                    bestFallbackBitmap = bitmap
                }
            }

            bestFallbackBitmap?.let { fallback ->
                saveCircularBitmap(
                    linkId = linkId,
                    source = fallback,
                    addBackingForTransparency = true,
                )
            }
        }

    suspend fun savePickedImage(linkId: String, galleryUri: Uri): String? =
        withContext(Dispatchers.IO) {
            val bitmap = loadBitmapViaCoil(galleryUri) ?: return@withContext null
            saveCircularBitmap(
                linkId = linkId,
                source = bitmap,
                addBackingForTransparency = false,
            )
        }

    private suspend fun loadBitmapViaCoil(data: Any): Bitmap? {
        val loader = SingletonImageLoader.get(appContext)
        val request = ImageRequest.Builder(appContext)
            .data(data)
            .allowHardware(false)
            .size(256)
            .build()
        val result = runCatching { loader.execute(request) }.getOrNull()
        return if (result is SuccessResult) {
            runCatching { result.image.toBitmap() }.getOrNull()
        } else {
            null
        }
    }

    private fun saveCircularBitmap(
        linkId: String,
        source: Bitmap,
        addBackingForTransparency: Boolean,
    ): String? {
        val circular = IconBitmapRenderer.createCircularPngBitmap(
            source = source,
            outputSizePx = ICON_OUTPUT_PX,
            addBackingForTransparency = addBackingForTransparency,
        )
        val outFile = File(faviconsDir, "$linkId.png")
        val tmpFile = File(faviconsDir, "$linkId.png.tmp")
        return runCatching {
            FileOutputStream(tmpFile).use { stream ->
                circular.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            outFile.absolutePath
        }.also {
            circular.recycle()
        }.getOrNull()
    }

    private fun discoverIconsFromHtml(pageUrl: String): List<String> {
        val request = Request.Builder()
            .url(pageUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 16; SM-S926B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            )
            .build()

        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.isNotEmpty() && !contentType.contains("html", ignoreCase = true)) {
                    return@use emptyList()
                }
                val finalUrl = response.request.url.toString()
                val body = readHeadSnippet(response.body.charStream())
                parseIconLinks(body, finalUrl)
            }
        }.getOrDefault(emptyList())
    }

    private fun readHeadSnippet(charStream: java.io.Reader, maxChars: Int = 131_072): String {
        val sb = StringBuilder(minOf(maxChars, 16_384))
        val buffer = CharArray(4096)
        charStream.use { reader ->
            while (sb.length < maxChars) {
                val read = reader.read(buffer, 0, minOf(buffer.size, maxChars - sb.length))
                if (read <= 0) break
                sb.append(buffer, 0, read)
                if (sb.indexOf("</head>", ignoreCase = true) >= 0) break
            }
        }
        return sb.toString()
    }

    internal fun parseIconLinks(html: String, baseUrl: String): List<String> {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
        val linkTagRegex = Regex("<link\\b([^>]*)/?>", RegexOption.IGNORE_CASE)
        val attrRegex = Regex(
            """([a-zA-Z_:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))"""
        )

        data class ScoredCandidate(val url: String, val score: Int)

        val candidates = ArrayList<ScoredCandidate>()
        for (match in linkTagRegex.findAll(html)) {
            val attrsRaw = match.groupValues[1]
            val attrs = HashMap<String, String>()
            for (attrMatch in attrRegex.findAll(attrsRaw)) {
                val key = attrMatch.groupValues[1].lowercase()
                val value = attrMatch.groupValues[2].ifEmpty {
                    attrMatch.groupValues[3].ifEmpty { attrMatch.groupValues[4] }
                }
                attrs[key] = value
            }

            val rel = attrs["rel"]?.lowercase().orEmpty()
            val href = attrs["href"]?.trim().orEmpty()
            if (href.isEmpty() || href.startsWith("data:")) continue

            val relScore = when {
                "apple-touch-icon" in rel -> 1000
                rel.split(Regex("\\s+")).any { it == "icon" } || "shortcut icon" in rel -> 600
                else -> 0
            }
            if (relScore == 0) continue

            val type = attrs["type"]?.lowercase().orEmpty()
            if (type.contains("svg") || href.endsWith(".svg", ignoreCase = true)) continue

            val sizeScore = parseMaxSize(attrs["sizes"])
            val resolved = runCatching { baseUri.resolve(href).toString() }.getOrNull() ?: continue
            candidates.add(ScoredCandidate(url = resolved, score = relScore + sizeScore))
        }

        return candidates
            .sortedByDescending { it.score }
            .map { it.url }
            .distinct()
    }

    private fun parseMaxSize(sizesAttr: String?): Int {
        if (sizesAttr.isNullOrBlank()) return 0
        val dimRegex = Regex("(\\d+)x(\\d+)", RegexOption.IGNORE_CASE)
        return dimRegex.findAll(sizesAttr)
            .mapNotNull { m -> m.groupValues[1].toIntOrNull() }
            .maxOrNull() ?: 0
    }

    companion object {
        const val FAVICONS_DIR = "favicons"
        private const val ICON_OUTPUT_PX = 192
    }
}
