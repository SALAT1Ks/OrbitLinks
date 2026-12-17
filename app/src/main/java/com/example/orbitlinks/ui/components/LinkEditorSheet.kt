package com.example.orbitlinks.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import com.example.orbitlinks.LinkLauncher
import com.example.orbitlinks.R
import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.BrowserInfo
import com.example.orbitlinks.data.LinkItem
import com.example.orbitlinks.data.OrbitPalette
import com.example.orbitlinks.ui.LinkEditorUiState
import com.example.orbitlinks.util.HexLayoutMath
import com.example.orbitlinks.util.UrlHelper
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LinkEditorSheet(
    state: LinkEditorUiState,
    slotLinks: List<LinkItem?>,
    browsers: List<BrowserInfo>,
    onDismiss: () -> Unit,
    onUrlChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onAccentChange: (Long) -> Unit,
    onBrowserChange: (String?) -> Unit,
    onAuthUserChange: (String) -> Unit,
    onWidgetSlotChange: (Int?) -> Unit,
    onFetchFavicon: () -> Unit,
    onPickGalleryUri: (android.net.Uri) -> Unit,
    onUseMonogram: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var browserMenuExpanded by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickGalleryUri(uri)
        }
    }

    val iconFile = remember(state.iconPath) {
        state.iconPath?.let(::File)?.takeIf { it.exists() && it.isFile }
    }
    val monogram = remember(state.title, state.url) {
        UrlHelper.monogramLetters(state.title, state.url)
    }
    val hasValidUrl = UrlHelper.extractHost(state.url).isNotBlank()
    val selectedBrowser = remember(state.browserPackage, browsers) {
        browsers.firstOrNull { it.packageName == state.browserPackage }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (state.isNew) "Новая ссылка" else "Редактировать ссылку",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!state.isNew) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Icon preview & quick icon actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color(state.accentColor)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (iconFile != null) {
                        AsyncImage(
                            model = iconFile,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = monogram,
                            color = Color.White,
                            fontSize = if (monogram.length > 1) 22.sp else 26.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (state.isFetchingIcon) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AssistChip(
                            onClick = onFetchFavicon,
                            label = { Text("Фавиконка") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                        AssistChip(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            label = { Text("Галерея") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                        if (state.iconPath != null) {
                            AssistChip(
                                onClick = onUseMonogram,
                                label = { Text("Буквы") },
                            )
                        }
                    }
                    state.iconStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Accent color palette for monogram fallback
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OrbitPalette.accents.forEach { colorHex ->
                    val selected = state.accentColor == colorHex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(colorHex))
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        width = 2.5.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape,
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onAccentChange(colorHex) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.url,
                onValueChange = onUrlChange,
                label = { Text("URL сайта") },
                placeholder = { Text("https://mail.google.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                trailingIcon = {
                    if (state.url.isNotEmpty()) {
                        IconButton(onClick = { onUrlChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                        }
                    }
                },
            )

            OutlinedTextField(
                value = state.title,
                onValueChange = onTitleChange,
                label = { Text("Название") },
                placeholder = { Text("Подставится автоматически из домена") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
            )

            // Visual 6-slot hex picker for 2x2 widget placement
            HexSlotPickerCard(
                editingLinkId = state.linkId,
                selectedSlot = state.targetWidgetSlot,
                originalSlot = state.originalWidgetSlot,
                slotLinks = slotLinks,
                onSelectSlot = onWidgetSlotChange,
            )

            // Browser picker with real browser icons
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { browserMenuExpanded = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (selectedBrowser != null) {
                            BrowserDrawableIcon(
                                browser = selectedBrowser,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Браузер для запуска",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = selectedBrowser?.label
                                    ?: state.browserPackage
                                    ?: "Системный браузер (по умолчанию)",
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                        )
                    }
                }

                DropdownMenu(
                    expanded = browserMenuExpanded,
                    onDismissRequest = { browserMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        text = { Text("Системный браузер (по умолчанию)") },
                        onClick = {
                            onBrowserChange(null)
                            browserMenuExpanded = false
                        },
                    )

                    browsers.forEach { browser ->
                        DropdownMenuItem(
                            leadingIcon = {
                                BrowserDrawableIcon(
                                    browser = browser,
                                    modifier = Modifier.size(24.dp),
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = if (browser.isDefault) {
                                            "${browser.label} (по умолчанию)"
                                        } else {
                                            browser.label
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = browser.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            onClick = {
                                onBrowserChange(browser.packageName)
                                browserMenuExpanded = false
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.googleAuthUser,
                onValueChange = onAuthUserChange,
                label = { Text("Google аккаунт (authuser)") },
                placeholder = { Text("0, 1 или user@gmail.com") },
                supportingText = {
                    Text("Опционально. Для google.com и youtube.com добавит ?authuser=...")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        LinkLauncher.launch(
                            context = context,
                            rawUrl = state.url,
                            browserPackage = state.browserPackage,
                            googleAuthUser = state.googleAuthUser,
                        )
                    },
                    enabled = hasValidUrl,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Проверить")
                }

                Button(
                    onClick = onSave,
                    enabled = hasValidUrl,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Сохранить")
                }
            }
        }
    }
}

@Composable
private fun HexSlotPickerCard(
    editingLinkId: String,
    selectedSlot: Int?,
    originalSlot: Int?,
    slotLinks: List<LinkItem?>,
    onSelectSlot: (Int?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val displacedLink = selectedSlot?.let { slotLinks.getOrNull(it) }?.takeIf { it.id != editingLinkId }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .size(112.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHighest),
            ) {
                val widthDp = maxWidth.value
                val heightDp = maxHeight.value
                val geometry = remember(widthDp, heightDp) {
                    HexLayoutMath.widgetSevenSlotGeometry(
                        width = widthDp,
                        height = heightDp,
                        outerPadding = 8f,
                        ringToDiameterRatio = 1.15f,
                    )
                }
                val circleDp = geometry.circleDiameter.dp
                val half = geometry.circleDiameter * 0.5f

                // Non-clickable center hub indicator
                Box(
                    modifier = Modifier
                        .offset(
                            x = (geometry.hubCenter.first - half).dp,
                            y = (geometry.hubCenter.second - half).dp,
                        )
                        .size(circleDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_orbit_hub),
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(circleDp * 0.84f),
                    )
                }

                for (slotIndex in 0 until AppState.WIDGET_SLOT_COUNT) {
                    val center = geometry.outerCenters[slotIndex]
                    val occupant = slotLinks.getOrNull(slotIndex)?.takeIf { it.id != editingLinkId }
                    val isSelected = selectedSlot == slotIndex

                    Box(
                        modifier = Modifier
                            .offset(
                                x = (center.first - half).dp,
                                y = (center.second - half).dp,
                            )
                            .size(circleDp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected -> scheme.primary
                                    occupant != null -> Color(occupant.accentColor)
                                    else -> scheme.surfaceContainerLow
                                }
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(2.dp, scheme.onPrimaryContainer, CircleShape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectSlot(slotIndex) },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isSelected -> {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = AppState.slotLabel(slotIndex),
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(circleDp * 0.52f),
                                )
                            }
                            occupant != null -> {
                                val occupantFile = remember(occupant.iconPath) {
                                    occupant.iconPath?.let(::File)?.takeIf { it.exists() && it.isFile }
                                }
                                if (occupantFile != null) {
                                    AsyncImage(
                                        model = occupantFile,
                                        contentDescription = occupant.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .alpha(0.65f),
                                    )
                                } else {
                                    Text(
                                        text = UrlHelper.monogramLetters(occupant.title, occupant.url),
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = AppState.slotLabel(slotIndex),
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(circleDp * 0.45f),
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Позиция в виджете 2×2",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        selectedSlot == null ->
                            "Только в сотовом облаке"
                        displacedLink != null && originalSlot != null ->
                            "${AppState.slotLabel(selectedSlot)} • поменяется с «${displacedLink.title}»"
                        displacedLink != null ->
                            "${AppState.slotLabel(selectedSlot)} • заменит «${displacedLink.title}» на виджете"
                        else ->
                            "Слот: ${AppState.slotLabel(selectedSlot)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )

                FilterChip(
                    selected = selectedSlot == null,
                    onClick = { onSelectSlot(null) },
                    label = { Text("Только в облаке") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun BrowserDrawableIcon(
    browser: BrowserInfo,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(browser.packageName) {
        browser.icon.toBitmap(width = 72, height = 72).asImageBitmap()
    }
    Image(
        bitmap = imageBitmap,
        contentDescription = browser.label,
        modifier = modifier.clip(CircleShape),
    )
}
