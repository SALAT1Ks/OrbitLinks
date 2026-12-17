package com.example.orbitlinks.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri

data class BrowserInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    val isDefault: Boolean,
)

class BrowserRepository(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager

    fun getInstalledBrowsers(): List<BrowserInfo> {
        val httpsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        val httpIntent = Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE)

        val defaultFlags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        val allFlags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())

        val defaultPackage = packageManager.resolveActivity(httpsIntent, defaultFlags)
            ?.activityInfo
            ?.packageName

        val resolved = LinkedHashMap<String, BrowserInfo>()
        val candidates = packageManager.queryIntentActivities(httpsIntent, allFlags) +
            packageManager.queryIntentActivities(httpIntent, allFlags)

        for (resolveInfo in candidates) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == appContext.packageName || pkg == "android") continue
            if (resolved.containsKey(pkg)) continue

            val label = resolveInfo.loadLabel(packageManager).toString().trim()
                .takeIf { it.isNotEmpty() } ?: pkg
            val icon = runCatching { resolveInfo.loadIcon(packageManager) }
                .getOrElse { packageManager.defaultActivityIcon }

            resolved[pkg] = BrowserInfo(
                packageName = pkg,
                label = label,
                icon = icon,
                isDefault = pkg == defaultPackage,
            )
        }

        return resolved.values.sortedWith(
            compareByDescending<BrowserInfo> { it.isDefault }
                .thenBy { it.label.lowercase() }
        )
    }
}
