package com.example.orbitlinks

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.BrowserInfo
import com.example.orbitlinks.data.LinkItem
import com.example.orbitlinks.ui.MainViewModel
import com.example.orbitlinks.ui.components.AppearanceSheet
import com.example.orbitlinks.ui.components.BrowserDrawableIcon
import com.example.orbitlinks.ui.components.LinkEditorSheet
import com.example.orbitlinks.ui.components.WidgetPreviewCard
import com.example.orbitlinks.ui.theme.OrbitLinksTheme
import com.example.orbitlinks.util.UrlHelper
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentAction(intent)
        lifecycleScope.launch {
            runCatching { com.example.orbitlinks.widget.OrbitLinksWidget().updateAll(applicationContext) }
        }

        setContent {
            OrbitLinksTheme {
                OrbitLinksMainScreen(
                    viewModel = viewModel,
                    onOpenOverlay = {
                        startActivity(HoneycombOverlayActivity.createIntent(this))
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentAction(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBrowsers()
    }

    private fun handleIntentAction(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_ADD_DIALOG, false) == true) {
            val slot = intent.getIntExtra(EXTRA_TARGET_SLOT, -1)
                .takeIf { it in 0 until AppState.WIDGET_SLOT_COUNT }
            intent.removeExtra(EXTRA_OPEN_ADD_DIALOG)
            intent.removeExtra(EXTRA_TARGET_SLOT)
            viewModel.openAddLinkEditor(preselectedSlot = slot)
        }
    }

    companion object {
        private const val EXTRA_OPEN_ADD_DIALOG = "extra_open_add_dialog"
        private const val EXTRA_TARGET_SLOT = "extra_target_slot"

        fun createIntent(
            context: Context,
            openAddDialog: Boolean = false,
            slotIndex: Int = -1,
        ): Intent {
            return Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_ADD_DIALOG, openAddDialog)
                if (slotIndex in 0 until AppState.WIDGET_SLOT_COUNT) {
                    putExtra(EXTRA_TARGET_SLOT, slotIndex)
                }
                if (openAddDialog && slotIndex >= 0) {
                    data = Uri.fromParts("orbitlinks", "add", slotIndex.toString())
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrbitLinksMainScreen(
    viewModel: MainViewModel,
    onOpenOverlay: () -> Unit,
) {
    val appState by viewModel.appState.collectAsStateWithLifecycle()
    val browsers by viewModel.installedBrowsers.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val showAppearance by viewModel.showAppearanceSheet.collectAsStateWithLifecycle()

    val browserMap = remember(browsers) { browsers.associateBy { it.packageName } }
    val slotLinks = remember(appState.links, appState.widgetSlots) { appState.slotLinks() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "OrbitLinks",
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Сотовый 2×2 виджет и 120 Гц облако",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenOverlay) {
                        Icon(
                            painter = painterResource(R.drawable.ic_orbit_hub),
                            contentDescription = "Открыть сотовое облако",
                        )
                    }
                    IconButton(onClick = viewModel::openAppearanceSheet) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Настройки вида",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.openAddLinkEditor() }) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Добавить ссылку",
                )
            }
        },
    ) { innerPadding ->
        val links = appState.links

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "widget_preview") {
                WidgetPreviewCard(
                    appState = appState,
                    onHubClick = onOpenOverlay,
                    onSlotClick = { viewModel.openEditLinkEditor(it) },
                    onEmptySlotClick = { slot -> viewModel.openAddLinkEditor(preselectedSlot = slot) },
                    onSwapSlots = viewModel::swapWidgetSlots,
                )
            }

            if (links.isEmpty()) {
                item(key = "empty_state") {
                    EmptyLinksStateCard(
                        onAddClick = { viewModel.openAddLinkEditor() },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                item(key = "header_links") {
                    SectionHeader(
                        title = "Все ссылки (${links.size})",
                        subtitle = "Порядок для облака; слот виджета настраивается",
                    )
                }

                itemsIndexed(
                    items = links,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val assignedSlot = appState.slotIndexOf(item.id)
                    LinkListItemCard(
                        item = item,
                        index = index,
                        totalCount = links.size,
                        assignedSlot = assignedSlot,
                        browserInfo = item.browserPackage?.let { browserMap[it] },
                        onClick = { viewModel.openEditLinkEditor(item) },
                        onMoveUp = { viewModel.moveLinkUp(index) },
                        onMoveDown = { viewModel.moveLinkDown(index) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    editorState?.let { state ->
        LinkEditorSheet(
            state = state,
            slotLinks = slotLinks,
            browsers = browsers,
            onDismiss = viewModel::dismissEditor,
            onUrlChange = viewModel::onEditorUrlChange,
            onTitleChange = viewModel::onEditorTitleChange,
            onAccentChange = viewModel::onEditorAccentChange,
            onBrowserChange = viewModel::onEditorBrowserChange,
            onAuthUserChange = viewModel::onEditorAuthUserChange,
            onWidgetSlotChange = viewModel::onEditorWidgetSlotChange,
            onFetchFavicon = { viewModel.fetchFaviconNow(isAutomatic = false) },
            onPickGalleryUri = viewModel::importGalleryIcon,
            onUseMonogram = viewModel::useMonogramIcon,
            onSave = viewModel::saveEditor,
            onDelete = { viewModel.deleteLink(state.linkId) },
        )
    }

    if (showAppearance) {
        AppearanceSheet(
            settings = appState.settings,
            onAlphaChange = viewModel::updateBackgroundAlpha,
            onShowLabelsChange = viewModel::updateShowLabelsInOverlay,
            onOpenOverlay = onOpenOverlay,
            onDismiss = viewModel::dismissAppearanceSheet,
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkListItemCard(
    item: LinkItem,
    index: Int,
    totalCount: Int,
    assignedSlot: Int?,
    browserInfo: BrowserInfo?,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val iconFile = remember(item.iconPath) {
        item.iconPath?.let(::File)?.takeIf { it.exists() && it.isFile }
    }
    val monogram = remember(item.title, item.url) {
        UrlHelper.monogramLetters(item.title, item.url)
    }
    val domain = remember(item.url) {
        UrlHelper.displayDomain(item.url).ifBlank { item.url }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = if (assignedSlot != null) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(item.accentColor)),
                contentAlignment = Alignment.Center,
            ) {
                if (iconFile != null) {
                    AsyncImage(
                        model = iconFile,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = monogram,
                        color = Color.White,
                        fontSize = if (monogram.length > 1) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.title.ifBlank { domain },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = domain,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (assignedSlot != null) {
                        SlotBadge(slotIndex = assignedSlot)
                    }

                    BrowserBadge(
                        browserInfo = browserInfo,
                        fallbackPackage = item.browserPackage,
                    )

                    val authUser = item.googleAuthUser?.trim()?.takeIf { it.isNotEmpty() }
                    if (authUser != null) {
                        AuthUserBadge(authUser = authUser)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        LinkLauncher.launch(
                            context = context,
                            rawUrl = item.url,
                            browserPackage = item.browserPackage,
                            googleAuthUser = item.googleAuthUser,
                        )
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Открыть",
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Выше",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = index < totalCount - 1,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Ниже",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotBadge(slotIndex: Int) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GridView,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = AppState.slotLabel(slotIndex),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BrowserBadge(
    browserInfo: BrowserInfo?,
    fallbackPackage: String?,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (browserInfo != null) {
                BrowserDrawableIcon(
                    browser = browserInfo,
                    modifier = Modifier.size(14.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = browserInfo?.label ?: fallbackPackage ?: "Системный",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AuthUserBadge(authUser: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "authuser=$authUser",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyLinksStateCard(
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Добавьте ваши веб-ссылки",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Нажмите на любой «+» на превью выше или кнопку внизу, чтобы разместить ссылку в нужный слот виджета 2×2.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onAddClick) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Добавить ссылку")
            }
        }
    }
}
