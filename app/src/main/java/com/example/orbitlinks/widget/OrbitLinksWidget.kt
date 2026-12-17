package com.example.orbitlinks.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import com.example.orbitlinks.HoneycombOverlayActivity
import com.example.orbitlinks.LaunchLinkActivity
import com.example.orbitlinks.MainActivity
import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.IconBitmapRenderer
import com.example.orbitlinks.data.LinksRepository
import com.example.orbitlinks.util.HexLayoutMath
import kotlin.math.roundToInt

class OrbitLinksWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = LinksRepository.getInstance(context)
        val initialState = repository.getSnapshot()

        provideContent {
            val state by repository.appStateFlow.collectAsState(initial = initialState)
            GlanceTheme {
                OrbitLinksWidgetContent(
                    context = context,
                    state = state,
                )
            }
        }
    }
}

@Composable
private fun OrbitLinksWidgetContent(
    context: Context,
    state: AppState,
) {
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

    val scheme = remember(isDark) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }

    val bgAlpha = state.settings.backgroundAlpha.coerceIn(0f, 1f)
    val cardBaseColor = if (isDark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
    val cardBackgroundColor = cardBaseColor.copy(alpha = bgAlpha)

    val hubIconArgb = if (isDark) 0xEBFFFFFF.toInt() else scheme.onSurface.toArgb()
    val ghostFillArgb = if (isDark) 0x1EFFFFFF else 0x29FFFFFF
    val ghostBorderArgb = if (isDark) 0x42FFFFFF else 0x52FFFFFF
    val ghostPlusArgb = if (isDark) 0xCCFFFFFF.toInt() else scheme.onSurfaceVariant.toArgb()

    val widthDp = size.width.value.coerceAtLeast(100f)
    val heightDp = size.height.value.coerceAtLeast(100f)
    val geometry = remember(widthDp, heightDp) {
        HexLayoutMath.widgetSevenSlotGeometry(
            width = widthDp,
            height = heightDp,
            outerPadding = 8f,
            ringToDiameterRatio = 1.15f,
        )
    }

    val circleDpFloat = geometry.circleDiameter
    val circleDp = circleDpFloat.dp
    val circlePx = (circleDpFloat * density).roundToInt().coerceIn(56, 128)
    val halfCircle = circleDpFloat * 0.5f

    val hubBitmap = remember(circlePx, hubIconArgb) {
        IconBitmapRenderer.renderHubBitmap(
            context = context,
            sizePx = circlePx,
            iconTintColor = hubIconArgb,
        )
    }

    val ghostBitmap = remember(circlePx, ghostFillArgb, ghostBorderArgb, ghostPlusArgb) {
        IconBitmapRenderer.renderGhostSlotBitmap(
            sizePx = circlePx,
            fillColor = ghostFillArgb,
            borderColor = ghostBorderArgb,
            plusColor = ghostPlusArgb,
        )
    }

    val slotLinks = remember(state.links, state.widgetSlots) { state.slotLinks() }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(26.dp)
            .background(cardBackgroundColor),
        contentAlignment = Alignment.TopStart,
    ) {
        // Central hub button -> opens HoneycombOverlayActivity
        val hubLeft = (geometry.hubCenter.first - halfCircle).coerceAtLeast(0f).dp
        val hubTop = (geometry.hubCenter.second - halfCircle).coerceAtLeast(0f).dp
        Box(
            modifier = GlanceModifier.padding(start = hubLeft, top = hubTop),
        ) {
            Image(
                provider = ImageProvider(hubBitmap),
                contentDescription = "Открыть сотовое облако",
                modifier = GlanceModifier
                    .size(circleDp)
                    .cornerRadius(circleDp / 2)
                    .clickable(
                        actionStartActivity(
                            HoneycombOverlayActivity.createIntent(context)
                        )
                    ),
            )
        }

        // 6 outer hexagon slots mapped directly from state.widgetSlots
        for (slotIndex in 0 until AppState.WIDGET_SLOT_COUNT) {
            val center = geometry.outerCenters[slotIndex]
            val slotLeft = (center.first - halfCircle).coerceAtLeast(0f).dp
            val slotTop = (center.second - halfCircle).coerceAtLeast(0f).dp
            val link = slotLinks.getOrNull(slotIndex)

            Box(
                modifier = GlanceModifier.padding(start = slotLeft, top = slotTop),
            ) {
                if (link != null) {
                    val iconBitmap = remember(
                        link.id,
                        link.iconPath,
                        link.title,
                        link.url,
                        link.accentColor,
                        circlePx,
                    ) {
                        IconBitmapRenderer.renderWidgetLinkBitmap(
                            link = link,
                            sizePx = circlePx,
                        )
                    }

                    Image(
                        provider = ImageProvider(iconBitmap),
                        contentDescription = link.title,
                        modifier = GlanceModifier
                            .size(circleDp)
                            .cornerRadius(circleDp / 2)
                            .clickable(
                                actionStartActivity(
                                    LaunchLinkActivity.createIntent(context, link.id)
                                )
                            ),
                    )
                } else {
                    Image(
                        provider = ImageProvider(ghostBitmap),
                        contentDescription = "Добавить в слот ${AppState.slotLabel(slotIndex)}",
                        modifier = GlanceModifier
                            .size(circleDp)
                            .cornerRadius(circleDp / 2)
                            .clickable(
                                actionStartActivity(
                                    MainActivity.createIntent(
                                        context = context,
                                        openAddDialog = true,
                                        slotIndex = slotIndex,
                                    )
                                )
                            ),
                    )
                }
            }
        }
    }
}
