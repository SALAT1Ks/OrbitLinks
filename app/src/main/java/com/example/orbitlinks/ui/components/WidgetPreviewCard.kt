package com.example.orbitlinks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.orbitlinks.R
import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.LinkItem
import com.example.orbitlinks.util.HexLayoutMath
import com.example.orbitlinks.util.UrlHelper
import java.io.File

@Composable
fun WidgetPreviewCard(
    appState: AppState,
    onHubClick: () -> Unit,
    onSlotClick: (LinkItem) -> Unit,
    onEmptySlotClick: (slotIndex: Int) -> Unit,
    onSwapSlots: (slotA: Int, slotB: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val slotLinks = remember(appState.links, appState.widgetSlots) { appState.slotLinks() }
    val pinnedCount = slotLinks.count { it != null }

    var isRearranging by remember { mutableStateOf(false) }
    var selectedSourceSlot by remember { mutableStateOf<Int?>(null) }

    val wallpaperGradient = if (isDark) {
        listOf(
            scheme.primaryContainer.copy(alpha = 0.55f),
            Color(0xFF0F172A),
            scheme.tertiaryContainer.copy(alpha = 0.45f),
        )
    } else {
        listOf(
            scheme.primaryContainer.copy(alpha = 0.85f),
            scheme.secondaryContainer.copy(alpha = 0.75f),
            scheme.tertiaryContainer.copy(alpha = 0.80f),
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(wallpaperGradient))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Превью виджета 2×2",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface.copy(alpha = 0.88f),
                    )
                    Text(
                        text = "$pinnedCount/6 на виджете",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurface.copy(alpha = 0.65f),
                    )
                }

                FilterChip(
                    selected = isRearranging,
                    onClick = {
                        isRearranging = !isRearranging
                        selectedSourceSlot = null
                    },
                    label = {
                        Text(if (isRearranging) "Готово" else "Расставить")
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isRearranging) Icons.Rounded.Check else Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val glassBase = if (isDark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
            val glassColor = glassBase.copy(alpha = appState.settings.backgroundAlpha.coerceIn(0f, 1f))

            BoxWithConstraints(
                modifier = Modifier
                    .size(176.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(glassColor),
            ) {
                val widthDp = maxWidth.value
                val heightDp = maxHeight.value
                val geometry = remember(widthDp, heightDp) {
                    HexLayoutMath.widgetSevenSlotGeometry(
                        width = widthDp,
                        height = heightDp,
                        outerPadding = 10f,
                        ringToDiameterRatio = 1.15f,
                    )
                }

                val circleDp = geometry.circleDiameter.dp
                val half = geometry.circleDiameter * 0.5f

                // Center Hub (transparent without gray background)
                Box(
                    modifier = Modifier
                        .offset(
                            x = (geometry.hubCenter.first - half).dp,
                            y = (geometry.hubCenter.second - half).dp,
                        )
                        .size(circleDp)
                        .clip(CircleShape)
                        .clickable(enabled = !isRearranging, onClick = onHubClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_orbit_hub),
                        contentDescription = "Открыть облако",
                        tint = if (isDark) Color.White.copy(alpha = 0.92f) else scheme.onSurface,
                        modifier = Modifier.size(circleDp * 0.84f),
                    )
                }

                // 6 outer slots
                for (index in 0 until AppState.WIDGET_SLOT_COUNT) {
                    val center = geometry.outerCenters[index]
                    val link = slotLinks.getOrNull(index)
                    val slotX = (center.first - half).dp
                    val slotY = (center.second - half).dp
                    val isSelectedForSwap = isRearranging && selectedSourceSlot == index

                    val handleSlotTap = {
                        if (isRearranging) {
                            val source = selectedSourceSlot
                            if (source == null) {
                                if (link != null) {
                                    selectedSourceSlot = index
                                }
                            } else if (source == index) {
                                selectedSourceSlot = null
                            } else {
                                onSwapSlots(source, index)
                                selectedSourceSlot = null
                            }
                        } else {
                            if (link != null) {
                                onSlotClick(link)
                            } else {
                                onEmptySlotClick(index)
                            }
                        }
                    }

                    if (link != null) {
                        val iconFile = remember(link.iconPath) {
                            link.iconPath?.let(::File)?.takeIf { it.exists() && it.isFile }
                        }
                        val monogram = remember(link.title, link.url) {
                            UrlHelper.monogramLetters(link.title, link.url)
                        }

                        Box(
                            modifier = Modifier
                                .offset(x = slotX, y = slotY)
                                .size(circleDp)
                                .clip(CircleShape)
                                .background(Color(link.accentColor))
                                .then(
                                    if (isSelectedForSwap) {
                                        Modifier.border(2.5.dp, scheme.primary, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(onClick = handleSlotTap),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (iconFile != null) {
                                AsyncImage(
                                    model = iconFile,
                                    contentDescription = link.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = monogram,
                                    color = Color.White,
                                    fontSize = if (monogram.length > 1) 14.sp else 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else {
                        val dashColor = when {
                            isRearranging && selectedSourceSlot != null -> scheme.primary.copy(alpha = 0.85f)
                            isDark -> Color.White.copy(alpha = 0.28f)
                            else -> Color.White.copy(alpha = 0.48f)
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = slotX, y = slotY)
                                .size(circleDp)
                                .clip(CircleShape)
                                .background(
                                    if (isRearranging && selectedSourceSlot != null) {
                                        scheme.primary.copy(alpha = 0.16f)
                                    } else if (isDark) {
                                        Color.White.copy(alpha = 0.12f)
                                    } else {
                                        Color.White.copy(alpha = 0.20f)
                                    }
                                )
                                .drawBehind {
                                    drawCircle(
                                        color = dashColor,
                                        style = Stroke(
                                            width = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(
                                                floatArrayOf(5.dp.toPx(), 4.dp.toPx())
                                            ),
                                        ),
                                    )
                                }
                                .clickable(onClick = handleSlotTap),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Слот ${AppState.slotLabel(index)}",
                                tint = if (isDark) Color.White.copy(alpha = 0.80f) else scheme.onSurfaceVariant,
                                modifier = Modifier.size(circleDp * 0.44f),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val hintText = when {
                isRearranging && selectedSourceSlot == null ->
                    "Нажмите на иконку, которую хотите перенести"
                isRearranging && selectedSourceSlot != null ->
                    "Нажмите на любую ячейку (${AppState.slotLabel(selectedSourceSlot!!)} → ...)"
                else ->
                    "Нажмите на «+» для добавления в конкретный слот или на центр для 120 Гц облака"
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface.copy(alpha = 0.74f),
            )
        }
    }
}
