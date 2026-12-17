package com.example.orbitlinks

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.orbitlinks.data.LinksRepository
import com.example.orbitlinks.util.UrlHelper
import kotlinx.coroutines.launch

object LinkLauncher {

    fun launch(
        context: Context,
        rawUrl: String,
        browserPackage: String?,
        googleAuthUser: String?,
    ): Boolean {
        val normalized = UrlHelper.normalizeUrl(rawUrl)
        if (normalized.isBlank()) {
            Toast.makeText(context, "Некорректная ссылка", Toast.LENGTH_SHORT).show()
            return false
        }

        val finalUri = UrlHelper.buildLaunchUri(normalized, googleAuthUser)
        val targetPackage = browserPackage?.trim()?.takeIf { it.isNotEmpty() }

        val viewIntent = Intent(Intent.ACTION_VIEW, finalUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }

        return try {
            context.startActivity(viewIntent)
            true
        } catch (_: ActivityNotFoundException) {
            if (targetPackage != null) {
                val fallbackIntent = Intent(Intent.ACTION_VIEW, finalUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                Toast.makeText(
                    context,
                    "Выбранный браузер недоступен — открыто в системном",
                    Toast.LENGTH_SHORT,
                ).show()
                try {
                    context.startActivity(fallbackIntent)
                    true
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "На устройстве не найден браузер", Toast.LENGTH_SHORT).show()
                    false
                }
            } else {
                Toast.makeText(context, "На устройстве не найден браузер", Toast.LENGTH_SHORT).show()
                false
            }
        }
    }
}

class LaunchLinkActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        super.onCreate(savedInstanceState)

        val linkId = intent.getStringExtra(EXTRA_LINK_ID)
            ?: intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() }

        if (linkId.isNullOrBlank()) {
            finishSilently()
            return
        }

        lifecycleScope.launch {
            try {
                val repository = LinksRepository.getInstance(applicationContext)
                val item = repository.getLinkById(linkId)
                if (item != null) {
                    LinkLauncher.launch(
                        context = this@LaunchLinkActivity,
                        rawUrl = item.url,
                        browserPackage = item.browserPackage,
                        googleAuthUser = item.googleAuthUser,
                    )
                } else {
                    Toast.makeText(
                        this@LaunchLinkActivity,
                        "Ссылка не найдена",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                finishSilently()
            }
        }
    }

    private fun finishSilently() {
        finish()
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
    }

    companion object {
        const val EXTRA_LINK_ID = "extra_link_id"

        fun createIntent(context: Context, linkId: String): Intent {
            return Intent(context, LaunchLinkActivity::class.java).apply {
                putExtra(EXTRA_LINK_ID, linkId)
                data = Uri.fromParts("orbitlinks", "launch", linkId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
        }
    }
}
