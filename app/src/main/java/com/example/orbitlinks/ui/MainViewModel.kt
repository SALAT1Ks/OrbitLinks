package com.example.orbitlinks.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.BrowserInfo
import com.example.orbitlinks.data.BrowserRepository
import com.example.orbitlinks.data.FaviconManager
import com.example.orbitlinks.data.LinkItem
import com.example.orbitlinks.data.LinksRepository
import com.example.orbitlinks.data.OrbitPalette
import com.example.orbitlinks.util.UrlHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class LinkEditorUiState(
    val linkId: String,
    val draftToken: String,
    val isNew: Boolean,
    val title: String,
    val titleEditedManually: Boolean,
    val url: String,
    val iconPath: String?,
    val originalIconPath: String?,
    val accentColor: Long,
    val accentEditedManually: Boolean,
    val browserPackage: String?,
    val googleAuthUser: String,
    val originalWidgetSlot: Int?,
    val targetWidgetSlot: Int?,
    val isFetchingIcon: Boolean = false,
    val iconStatusMessage: String? = null,
    val autoIconOptOut: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LinksRepository.getInstance(application)
    private val browserRepository = BrowserRepository(application)
    private val faviconManager = FaviconManager(application)

    private val _pendingAlpha = MutableStateFlow<Float?>(null)

    val appState: StateFlow<AppState> = combine(
        repository.appStateFlow,
        _pendingAlpha,
    ) { state, pendingAlpha ->
        if (pendingAlpha != null) {
            state.copy(settings = state.settings.copy(backgroundAlpha = pendingAlpha))
        } else {
            state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppState(),
    )

    private val _installedBrowsers = MutableStateFlow<List<BrowserInfo>>(emptyList())
    val installedBrowsers: StateFlow<List<BrowserInfo>> = _installedBrowsers.asStateFlow()

    private val _editorState = MutableStateFlow<LinkEditorUiState?>(null)
    val editorState: StateFlow<LinkEditorUiState?> = _editorState.asStateFlow()

    private val _showAppearanceSheet = MutableStateFlow(false)
    val showAppearanceSheet: StateFlow<Boolean> = _showAppearanceSheet.asStateFlow()

    private var autoFetchJob: Job? = null
    private var alphaPersistJob: Job? = null
    private var lastAutoFetchedHost: String? = null

    init {
        refreshBrowsers()
    }

    fun refreshBrowsers() {
        viewModelScope.launch {
            val browsers = withContext(Dispatchers.IO) {
                browserRepository.getInstalledBrowsers()
            }
            _installedBrowsers.value = browsers
        }
    }

    fun openAddLinkEditor(preselectedSlot: Int? = null) {
        autoFetchJob?.cancel()
        lastAutoFetchedHost = null
        val id = UUID.randomUUID().toString()
        val resolvedSlot = preselectedSlot?.takeIf { it in 0 until AppState.WIDGET_SLOT_COUNT }
            ?: appState.value.firstFreeSlot()

        _editorState.value = LinkEditorUiState(
            linkId = id,
            draftToken = "${id}_${System.currentTimeMillis()}",
            isNew = true,
            title = "",
            titleEditedManually = false,
            url = "",
            iconPath = null,
            originalIconPath = null,
            accentColor = OrbitPalette.DEFAULT_ACCENT_COLOR,
            accentEditedManually = false,
            browserPackage = null,
            googleAuthUser = "",
            originalWidgetSlot = null,
            targetWidgetSlot = resolvedSlot,
        )
    }

    fun openEditLinkEditor(item: LinkItem) {
        autoFetchJob?.cancel()
        lastAutoFetchedHost = UrlHelper.extractHost(item.url)
        val currentSlot = appState.value.slotIndexOf(item.id)
        _editorState.value = LinkEditorUiState(
            linkId = item.id,
            draftToken = "${item.id}_${System.currentTimeMillis()}",
            isNew = false,
            title = item.title,
            titleEditedManually = true,
            url = item.url,
            iconPath = item.iconPath,
            originalIconPath = item.iconPath,
            accentColor = item.accentColor,
            accentEditedManually = true,
            browserPackage = item.browserPackage,
            googleAuthUser = item.googleAuthUser.orEmpty(),
            originalWidgetSlot = currentSlot,
            targetWidgetSlot = currentSlot,
        )
    }

    fun dismissEditor() {
        autoFetchJob?.cancel()
        val current = _editorState.value
        _editorState.value = null
        if (current != null && current.iconPath != null && current.iconPath != current.originalIconPath) {
            deleteUnusedDraftIcon(current.iconPath)
        }
    }

    fun onEditorUrlChange(rawUrl: String) {
        _editorState.update { state ->
            state ?: return@update null
            val suggestedTitle = if (!state.titleEditedManually) {
                UrlHelper.suggestTitle(rawUrl)
            } else {
                state.title
            }
            val host = UrlHelper.extractHost(rawUrl)
            val nextAccent = if (!state.accentEditedManually && host.isNotBlank()) {
                OrbitPalette.accentForKey(host)
            } else {
                state.accentColor
            }
            state.copy(
                url = rawUrl,
                title = suggestedTitle,
                accentColor = nextAccent,
            )
        }

        val snapshot = _editorState.value ?: return
        val host = UrlHelper.extractHost(rawUrl)
        if (!snapshot.autoIconOptOut &&
            host.contains('.') &&
            host != lastAutoFetchedHost &&
            snapshot.iconPath == snapshot.originalIconPath
        ) {
            autoFetchJob?.cancel()
            autoFetchJob = viewModelScope.launch {
                delay(650)
                val latest = _editorState.value ?: return@launch
                if (UrlHelper.extractHost(latest.url) == host && !latest.autoIconOptOut) {
                    fetchFaviconNow(isAutomatic = true)
                }
            }
        }
    }

    fun onEditorTitleChange(title: String) {
        _editorState.update { state ->
            state?.copy(
                title = title,
                titleEditedManually = title.isNotBlank(),
            )
        }
    }

    fun onEditorAccentChange(color: Long) {
        _editorState.update { state ->
            state?.copy(
                accentColor = color,
                accentEditedManually = true,
            )
        }
    }

    fun onEditorBrowserChange(packageName: String?) {
        _editorState.update { state ->
            state?.copy(browserPackage = packageName)
        }
    }

    fun onEditorAuthUserChange(authUser: String) {
        _editorState.update { state ->
            state?.copy(googleAuthUser = authUser)
        }
    }

    fun onEditorWidgetSlotChange(slot: Int?) {
        val validSlot = slot?.takeIf { it in 0 until AppState.WIDGET_SLOT_COUNT }
        _editorState.update { state ->
            state?.copy(targetWidgetSlot = validSlot)
        }
    }

    fun fetchFaviconNow(isAutomatic: Boolean = false) {
        val current = _editorState.value ?: return
        val host = UrlHelper.extractHost(current.url)
        if (host.isBlank()) {
            if (!isAutomatic) {
                _editorState.update {
                    it?.copy(iconStatusMessage = "Сначала введите корректный URL")
                }
            }
            return
        }

        autoFetchJob?.cancel()
        lastAutoFetchedHost = host
        val iconKey = "${current.linkId}_${System.currentTimeMillis()}"

        _editorState.update {
            it?.copy(
                isFetchingIcon = true,
                autoIconOptOut = false,
                iconStatusMessage = "Загружаем фавиконку...",
            )
        }

        viewModelScope.launch {
            val savedPath = faviconManager.fetchAndSaveFavicon(iconKey, current.url)
            _editorState.update { latest ->
                if (latest == null || latest.linkId != current.linkId) {
                    deleteUnusedDraftIcon(savedPath)
                    return@update latest
                }
                if (savedPath != null) {
                    if (latest.iconPath != null && latest.iconPath != latest.originalIconPath) {
                        deleteUnusedDraftIcon(latest.iconPath)
                    }
                    latest.copy(
                        iconPath = savedPath,
                        isFetchingIcon = false,
                        iconStatusMessage = "Фавиконка сохранена",
                    )
                } else {
                    latest.copy(
                        isFetchingIcon = false,
                        iconStatusMessage = "Иконка не найдена — будет использована монограмма",
                    )
                }
            }
        }
    }

    fun importGalleryIcon(uri: Uri) {
        val current = _editorState.value ?: return
        autoFetchJob?.cancel()
        val iconKey = "${current.linkId}_${System.currentTimeMillis()}"

        _editorState.update {
            it?.copy(
                isFetchingIcon = true,
                autoIconOptOut = true,
                iconStatusMessage = "Обрабатываем изображение...",
            )
        }

        viewModelScope.launch {
            val savedPath = faviconManager.savePickedImage(iconKey, uri)
            _editorState.update { latest ->
                if (latest == null || latest.linkId != current.linkId) {
                    deleteUnusedDraftIcon(savedPath)
                    return@update latest
                }
                if (savedPath != null) {
                    if (latest.iconPath != null && latest.iconPath != latest.originalIconPath) {
                        deleteUnusedDraftIcon(latest.iconPath)
                    }
                    latest.copy(
                        iconPath = savedPath,
                        isFetchingIcon = false,
                        iconStatusMessage = "Выбрано фото из галереи",
                    )
                } else {
                    latest.copy(
                        isFetchingIcon = false,
                        iconStatusMessage = "Не удалось прочитать изображение",
                    )
                }
            }
        }
    }

    fun useMonogramIcon() {
        autoFetchJob?.cancel()
        _editorState.update { state ->
            state ?: return@update null
            if (state.iconPath != null && state.iconPath != state.originalIconPath) {
                deleteUnusedDraftIcon(state.iconPath)
            }
            state.copy(
                iconPath = null,
                autoIconOptOut = true,
                isFetchingIcon = false,
                iconStatusMessage = "Выбрана цветная монограмма",
            )
        }
    }

    fun saveEditor() {
        val current = _editorState.value ?: return
        val normalizedUrl = UrlHelper.normalizeUrl(current.url)
        val host = UrlHelper.extractHost(normalizedUrl)
        if (normalizedUrl.isBlank() || host.isBlank()) return

        val finalTitle = current.title.trim().ifEmpty {
            UrlHelper.suggestTitle(normalizedUrl).ifEmpty { host }
        }
        val finalAuthUser = current.googleAuthUser.trim().takeIf { it.isNotEmpty() }

        val existingOrder = appState.value.links
            .firstOrNull { it.id == current.linkId }
            ?.order ?: appState.value.links.size

        val item = LinkItem(
            id = current.linkId,
            title = finalTitle,
            url = normalizedUrl,
            iconPath = current.iconPath,
            accentColor = current.accentColor,
            browserPackage = current.browserPackage,
            googleAuthUser = finalAuthUser,
            order = existingOrder,
        )

        autoFetchJob?.cancel()
        _editorState.value = null
        viewModelScope.launch {
            repository.upsertLink(
                item = item,
                targetWidgetSlot = current.targetWidgetSlot,
            )
        }
    }

    fun swapWidgetSlots(slotA: Int, slotB: Int) {
        viewModelScope.launch {
            repository.swapWidgetSlots(slotA, slotB)
        }
    }

    fun deleteLink(id: String) {
        if (_editorState.value?.linkId == id) {
            _editorState.value = null
        }
        viewModelScope.launch {
            repository.deleteLink(id)
        }
    }

    fun moveLinkUp(index: Int) {
        if (index <= 0) return
        viewModelScope.launch {
            repository.moveLink(index, index - 1)
        }
    }

    fun moveLinkDown(index: Int) {
        val count = appState.value.links.size
        if (index < 0 || index >= count - 1) return
        viewModelScope.launch {
            repository.moveLink(index, index + 1)
        }
    }

    fun openAppearanceSheet() {
        _showAppearanceSheet.value = true
    }

    fun dismissAppearanceSheet() {
        _showAppearanceSheet.value = false
    }

    fun updateBackgroundAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(0f, 0.92f)
        _pendingAlpha.value = clamped
        alphaPersistJob?.cancel()
        alphaPersistJob = viewModelScope.launch {
            delay(140)
            repository.updateSettings { it.copy(backgroundAlpha = clamped) }
            _pendingAlpha.value = null
        }
    }

    fun updateShowLabelsInOverlay(show: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(showLabelsInOverlay = show) }
        }
    }

    private fun deleteUnusedDraftIcon(path: String?) {
        if (path.isNullOrBlank()) return
        val faviconsRoot = File(getApplication<Application>().filesDir, FaviconManager.FAVICONS_DIR)
        val file = File(path)
        runCatching {
            if (file.exists() && file.canonicalPath.startsWith(faviconsRoot.canonicalPath)) {
                file.delete()
            }
        }
    }
}
