package com.example.orbitlinks.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import com.example.orbitlinks.widget.OrbitLinksWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

private val Context.orbitLinksDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "orbit_links_prefs"
)

class LinksRepository private constructor(private val appContext: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val appStateFlow: Flow<AppState> = appContext.orbitLinksDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val links = decodeLinks(prefs[KEY_LINKS_JSON])
            val slots = resolveSlots(prefs[KEY_WIDGET_SLOTS_JSON], links)
            val settings = decodeSettings(prefs[KEY_SETTINGS_JSON])
            AppState(links = links, widgetSlots = slots, settings = settings)
        }

    suspend fun getSnapshot(): AppState = appStateFlow.first()

    suspend fun getLinkById(id: String): LinkItem? {
        return getSnapshot().links.firstOrNull { it.id == id }
    }

    suspend fun upsertLink(
        item: LinkItem,
        targetWidgetSlot: Int? = USE_EXISTING_OR_FREE_SLOT,
    ) {
        var oldIconToDelete: String? = null
        appContext.orbitLinksDataStore.edit { prefs ->
            val current = decodeLinks(prefs[KEY_LINKS_JSON]).toMutableList()
            val existingIndex = current.indexOfFirst { it.id == item.id }
            if (existingIndex >= 0) {
                val previous = current[existingIndex]
                if (previous.iconPath != null && previous.iconPath != item.iconPath) {
                    oldIconToDelete = previous.iconPath
                }
                current[existingIndex] = item.copy(order = existingIndex)
            } else {
                current.add(item.copy(order = current.size))
            }
            val normalizedLinks = current.mapIndexed { index, link -> link.copy(order = index) }
            prefs[KEY_LINKS_JSON] = json.encodeToString(normalizedLinks)

            val slots = resolveSlots(prefs[KEY_WIDGET_SLOTS_JSON], normalizedLinks).toMutableList()
            val previousSlot = slots.indexOf(item.id).takeIf { it in 0 until AppState.WIDGET_SLOT_COUNT }

            val resolvedTargetSlot: Int? = when {
                targetWidgetSlot == USE_EXISTING_OR_FREE_SLOT -> {
                    previousSlot ?: slots.indexOfFirst { it == null }
                        .takeIf { it in 0 until AppState.WIDGET_SLOT_COUNT }
                }
                targetWidgetSlot != null && targetWidgetSlot in 0 until AppState.WIDGET_SLOT_COUNT -> {
                    targetWidgetSlot
                }
                else -> null
            }

            if (previousSlot != null && previousSlot != resolvedTargetSlot) {
                slots[previousSlot] = null
            }
            if (resolvedTargetSlot != null) {
                val displacedId = slots[resolvedTargetSlot]
                if (displacedId != null && displacedId != item.id && previousSlot != null) {
                    slots[previousSlot] = displacedId
                }
                slots[resolvedTargetSlot] = item.id
            }

            prefs[KEY_WIDGET_SLOTS_JSON] = json.encodeToString(sanitizeSlots(slots, normalizedLinks))
        }
        deleteManagedIconIfUnused(oldIconToDelete)
        notifyWidgets()
    }

    suspend fun swapWidgetSlots(slotA: Int, slotB: Int) {
        if (slotA !in 0 until AppState.WIDGET_SLOT_COUNT ||
            slotB !in 0 until AppState.WIDGET_SLOT_COUNT ||
            slotA == slotB
        ) return

        appContext.orbitLinksDataStore.edit { prefs ->
            val links = decodeLinks(prefs[KEY_LINKS_JSON])
            val slots = resolveSlots(prefs[KEY_WIDGET_SLOTS_JSON], links).toMutableList()
            val tmp = slots[slotA]
            slots[slotA] = slots[slotB]
            slots[slotB] = tmp
            prefs[KEY_WIDGET_SLOTS_JSON] = json.encodeToString(sanitizeSlots(slots, links))
        }
        notifyWidgets()
    }

    suspend fun deleteLink(id: String) {
        var removedIconPath: String? = null
        appContext.orbitLinksDataStore.edit { prefs ->
            val current = decodeLinks(prefs[KEY_LINKS_JSON])
            removedIconPath = current.firstOrNull { it.id == id }?.iconPath
            val updated = current
                .filterNot { it.id == id }
                .mapIndexed { index, link -> link.copy(order = index) }
            prefs[KEY_LINKS_JSON] = json.encodeToString(updated)

            val slots = resolveSlots(prefs[KEY_WIDGET_SLOTS_JSON], current)
                .map { slotId -> if (slotId == id) null else slotId }
            prefs[KEY_WIDGET_SLOTS_JSON] = json.encodeToString(sanitizeSlots(slots, updated))
        }
        deleteManagedIconIfUnused(removedIconPath)
        notifyWidgets()
    }

    suspend fun moveLink(fromIndex: Int, toIndex: Int) {
        var changed = false
        appContext.orbitLinksDataStore.edit { prefs ->
            val current = decodeLinks(prefs[KEY_LINKS_JSON]).toMutableList()
            if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) {
                return@edit
            }
            val moved = current.removeAt(fromIndex)
            current.add(toIndex, moved)
            val normalized = current.mapIndexed { index, link -> link.copy(order = index) }
            prefs[KEY_LINKS_JSON] = json.encodeToString(normalized)
            changed = true
        }
        if (changed) {
            notifyWidgets()
        }
    }

    suspend fun updateSettings(transform: (WidgetSettings) -> WidgetSettings) {
        appContext.orbitLinksDataStore.edit { prefs ->
            val current = decodeSettings(prefs[KEY_SETTINGS_JSON])
            val next = transform(current).let { raw ->
                raw.copy(backgroundAlpha = raw.backgroundAlpha.coerceIn(0f, 1f))
            }
            prefs[KEY_SETTINGS_JSON] = json.encodeToString(next)
        }
        notifyWidgets()
    }

    private fun decodeLinks(raw: String?): List<LinkItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<LinkItem>>(raw)
                .sortedBy { it.order }
                .mapIndexed { index, link -> link.copy(order = index) }
        }.getOrDefault(emptyList())
    }

    private fun resolveSlots(rawSlots: String?, links: List<LinkItem>): List<String?> {
        if (rawSlots == null) {
            // One-time fallback for existing installs before explicit slot placement:
            return List(AppState.WIDGET_SLOT_COUNT) { idx -> links.getOrNull(idx)?.id }
        }
        val decoded = runCatching {
            json.decodeFromString<List<String?>>(rawSlots)
        }.getOrNull() ?: List(AppState.WIDGET_SLOT_COUNT) { null }
        return sanitizeSlots(decoded, links)
    }

    private fun sanitizeSlots(slots: List<String?>, links: List<LinkItem>): List<String?> {
        val validIds = links.map { it.id }.toSet()
        val seen = HashSet<String>()
        return List(AppState.WIDGET_SLOT_COUNT) { idx ->
            val id = slots.getOrNull(idx)
            if (id != null && id in validIds && seen.add(id)) id else null
        }
    }

    private fun decodeSettings(raw: String?): WidgetSettings {
        if (raw.isNullOrBlank()) return WidgetSettings()
        return runCatching {
            json.decodeFromString<WidgetSettings>(raw)
        }.getOrDefault(WidgetSettings())
    }

    private fun deleteManagedIconIfUnused(iconPath: String?) {
        if (iconPath.isNullOrBlank()) return
        val faviconsRoot = File(appContext.filesDir, FaviconManager.FAVICONS_DIR)
        val target = File(iconPath)
        runCatching {
            if (target.exists() && target.canonicalPath.startsWith(faviconsRoot.canonicalPath)) {
                target.delete()
            }
        }
    }

    private suspend fun notifyWidgets() {
        try {
            OrbitLinksWidget().updateAll(appContext)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Widget host may not be initialized yet in unit tests or headless contexts
        }
    }

    companion object {
        const val USE_EXISTING_OR_FREE_SLOT = Int.MIN_VALUE

        private val KEY_LINKS_JSON = stringPreferencesKey("links_json")
        private val KEY_WIDGET_SLOTS_JSON = stringPreferencesKey("widget_slots_json")
        private val KEY_SETTINGS_JSON = stringPreferencesKey("widget_settings_json")

        @Volatile
        private var instance: LinksRepository? = null

        fun getInstance(context: Context): LinksRepository {
            return instance ?: synchronized(this) {
                instance ?: LinksRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
