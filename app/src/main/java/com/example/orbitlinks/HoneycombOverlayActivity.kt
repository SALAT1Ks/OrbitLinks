package com.example.orbitlinks

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.LinkItem
import com.example.orbitlinks.data.LinksRepository
import com.example.orbitlinks.ui.theme.OrbitLinksTheme
import com.example.orbitlinks.util.HexLayoutMath
import com.example.orbitlinks.util.UrlHelper
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.function.Consumer
import kotlin.math.min

class HoneycombOverlayActivity : ComponentActivity() {

    private var blurEnabledState by mutableStateOf(false)
    private var blurListener: Consumer<Boolean>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
        )

        setupWindowBlur()

        val repository = LinksRepository.getInstance(applicationContext)

        setContent {
            OrbitLinksTheme {
                val appState by produceState<AppState?>(initialValue = null, repository) {
                    repository.appStateFlow.collect { value = it }
                }

                HoneycombOverlayScreen(
                    appState = appState,
                    isBlurEnabled = blurEnabledState,
                    onOpenLink = { link ->
                        startActivity(LaunchLinkActivity.createIntent(this, link.id))
                        finishWithoutTransition()
                    },
                    onOpenSettings = { openAddDialog ->
                        startActivity(
                            MainActivity.createIntent(
                                context = this,
                                openAddDialog = openAddDialog,
                            )
                        )
                        finishWithoutTransition()
                    },
                    onDismiss = {
                        finishWithoutTransition()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        blurListener?.let { listener ->
            runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
        }
        blurListener = null
        super.onDestroy()
    }

    private fun setupWindowBlur() {
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply {
            blurBehindRadius = BLUR_RADIUS_PX
        }
        window.setBackgroundBlurRadius(BLUR_RADIUS_PX)

        blurEnabledState = runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
        val listener = Consumer<Boolean> { enabled ->
            blurEnabledState = enabled
        }
        blurListener = listener
        runCatching {
            windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
        }
    }

    private fun finishWithoutTransition() {
        finish()
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
    }

    companion object {
        private const val BLUR_RADIUS_PX = 60

        fun createIntent(context: Context): Intent {
            return Intent(context, HoneycombOverlayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
        }
    }
}

@Composable
private fun HoneycombOverlayScreen(
    appState: AppState?,
    isBlurEnabled: Boolean,
    onOpenLink: (LinkItem) -> Unit,
    onOpenSettings: (openAddDialog: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val enterProgress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    fun dismissSmoothly(afterDismiss: () -> Unit) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            enterProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            )
            afterDismiss()
        }
    }

    BackHandler(enabled = !isClosing) {
        dismissSmoothly(onDismiss)
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = when {
            isClosing -> 0f
            isBlurEnabled -> if (isDark) 0.34f else 0.22f
            else -> if (isDark) 0.74f else 0.62f
        },
        animationSpec = tween(180),
        label = "scrimAlpha",
    )

    val scrimColor = if (isDark) {
        Color.Black.copy(alpha = scrimAlpha)
    } else {
        Color(0xFF0E141F).copy(alpha = scrimAlpha)
    }

    val bgInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor)
            .clickable(
                interactionSource = bgInteraction,
                indication = null,
            ) {
                dismissSmoothly(onDismiss)
            },
    ) {
        if (appState != null) {
            if (appState.links.isEmpty()) {
                EmptyOverlayCard(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            val p = enterProgress.value
                            scaleX = 0.88f + 0.12f * p
                            scaleY = 0.88f + 0.12f * p
                            alpha = p
                        },
                    onAddFirstLink = {
                        dismissSmoothly { onOpenSettings(true) }
                    },
                )
            } else {
                HoneycombField(
                    links = appState.links,
                    showLabels = appState.settings.showLabelsInOverlay,
                    enterProgress = { enterProgress.value },
                    onLinkClick = { link ->
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        dismissSmoothly { onOpenLink(link) }
                    },
                )
            }
        }

        // Bottom translucent pill for Settings
        BottomSettingsPill(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .graphicsLayer {
                    val p = enterProgress.value
                    translationY = (1f - p) * 48f
                    alpha = p
                },
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                dismissSmoothly { onOpenSettings(false) }
            },
        )
    }
}

@Composable
private fun HoneycombField(
    links: List<LinkItem>,
    showLabels: Boolean,
    enterProgress: () -> Float,
    onLinkClick: (LinkItem) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val decaySpec = rememberSplineBasedDecay<Float>()

    val panX = remember { Animatable(0f) }
    val panY = remember { Animatable(0f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        val baseIconDp = 64.dp
        val baseIconPx = with(density) { baseIconDp.toPx() }
        val hexSpacingPx = baseIconPx * 1.18f
        val focusRadiusPx = min(widthPx, heightPx) * 0.46f

        val hexPositions = remember(links.size, hexSpacingPx) {
            HexLayoutMath.hexSpiralPositions(count = links.size, spacing = hexSpacingPx)
        }

        val bounds = remember(hexPositions, baseIconPx) {
            if (hexPositions.isEmpty()) {
                FloatArray(4)
            } else {
                var minX = 0f
                var maxX = 0f
                var minY = 0f
                var maxY = 0f
                for (p in hexPositions) {
                    if (p.x < minX) minX = p.x
                    if (p.x > maxX) maxX = p.x
                    if (p.y < minY) minY = p.y
                    if (p.y > maxY) maxY = p.y
                }
                val slack = baseIconPx * 0.45f
                floatArrayOf(-maxX - slack, -minX + slack, -maxY - slack, -minY + slack)
            }
        }

        val minBoundX = bounds[0]
        val maxBoundX = bounds[1]
        val minBoundY = bounds[2]
        val maxBoundY = bounds[3]
        val overscrollPx = baseIconPx * 1.25f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(minBoundX, maxBoundX, minBoundY, maxBoundY) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        scope.launch {
                            panX.stop()
                            panY.stop()
                        }

                        var initialDeltaX = 0f
                        var initialDeltaY = 0f
                        val dragStart = awaitTouchSlopOrCancellation(down.id) { change, over ->
                            change.consume()
                            initialDeltaX = over.x
                            initialDeltaY = over.y
                        } ?: return@awaitEachGesture

                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(dragStart.uptimeMillis, dragStart.position)

                        val startX = applyRubberBand(
                            current = panX.value,
                            delta = initialDeltaX,
                            min = minBoundX,
                            max = maxBoundX,
                        )
                        val startY = applyRubberBand(
                            current = panY.value,
                            delta = initialDeltaY,
                            min = minBoundY,
                            max = maxBoundY,
                        )
                        scope.launch {
                            panX.updateBounds(null, null)
                            panY.updateBounds(null, null)
                            panX.snapTo(startX)
                            panY.snapTo(startY)
                        }

                        drag(dragStart.id) { change ->
                            val delta = change.positionChange()
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            val nextX = applyRubberBand(
                                current = panX.value,
                                delta = delta.x,
                                min = minBoundX,
                                max = maxBoundX,
                            )
                            val nextY = applyRubberBand(
                                current = panY.value,
                                delta = delta.y,
                                min = minBoundY,
                                max = maxBoundY,
                            )

                            scope.launch {
                                panX.updateBounds(null, null)
                                panY.updateBounds(null, null)
                                panX.snapTo(nextX)
                                panY.snapTo(nextY)
                            }
                        }

                        val velocity = velocityTracker.calculateVelocity()
                        val vx = velocity.x.coerceIn(-7500f, 7500f)
                        val vy = velocity.y.coerceIn(-7500f, 7500f)

                        scope.launch {
                            coroutineScope {
                                launch {
                                    flingAndSettle(
                                        anim = panX,
                                        velocity = vx,
                                        minBound = minBoundX,
                                        maxBound = maxBoundX,
                                        overscroll = overscrollPx,
                                        decaySpec = decaySpec,
                                    )
                                }
                                launch {
                                    flingAndSettle(
                                        anim = panY,
                                        velocity = vy,
                                        minBound = minBoundY,
                                        maxBound = maxBoundY,
                                        overscroll = overscrollPx,
                                        decaySpec = decaySpec,
                                    )
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            links.forEachIndexed { index, link ->
                val hex = hexPositions[index]
                HoneycombIconNode(
                    link = link,
                    baseX = hex.x,
                    baseY = hex.y,
                    showLabel = showLabels,
                    focusRadiusPx = focusRadiusPx,
                    panX = { panX.value },
                    panY = { panY.value },
                    enterProgress = enterProgress,
                    onClick = { onLinkClick(link) },
                )
            }
        }
    }
}

@Composable
private fun HoneycombIconNode(
    link: LinkItem,
    baseX: Float,
    baseY: Float,
    showLabel: Boolean,
    focusRadiusPx: Float,
    panX: () -> Float,
    panY: () -> Float,
    enterProgress: () -> Float,
    onClick: () -> Unit,
) {
    val iconInteraction = remember { MutableInteractionSource() }
    val cachedIconFile = remember(link.iconPath) {
        link.iconPath?.let(::File)?.takeIf { it.exists() && it.isFile }
    }
    val monogram = remember(link.title, link.url) {
        UrlHelper.monogramLetters(link.title, link.url)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer {
                val p = enterProgress()
                val sx = baseX + panX()
                val sy = baseY + panY()
                val fish = HexLayoutMath.fisheyeMetrics(
                    offsetX = sx,
                    offsetY = sy,
                    focusRadius = focusRadiusPx,
                    minScale = 0.45f,
                    maxScale = 1.15f,
                )
                translationX = (sx - sx * fish.inwardPull) * p
                translationY = (sy - sy * fish.inwardPull) * p
                scaleX = fish.scale * (0.4f + 0.6f * p)
                scaleY = fish.scale * (0.4f + 0.6f * p)
                alpha = fish.alpha * p
            },
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(Color(link.accentColor))
                .clickable(
                    interactionSource = iconInteraction,
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (cachedIconFile != null) {
                AsyncImage(
                    model = cachedIconFile,
                    contentDescription = link.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = monogram,
                    color = Color.White,
                    fontSize = if (monogram.length > 1) 20.sp else 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (showLabel) {
            Text(
                text = link.title.ifBlank { UrlHelper.displayDomain(link.url) },
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 22.dp)
                    .requiredWidth(84.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.34f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun BottomSettingsPill(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.18f),
        contentColor = Color.White,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = Color.White.copy(alpha = 0.28f),
        ),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Настройки",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun EmptyOverlayCard(
    modifier: Modifier = Modifier,
    onAddFirstLink: () -> Unit,
) {
    Surface(
        modifier = modifier
            .padding(horizontal = 32.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = Color.White.copy(alpha = 0.22f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Облако пока пусто",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Добавьте веб-ссылки, чтобы запускать их в нужном браузере прямо с рабочего стола.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onAddFirstLink) {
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

private fun applyRubberBand(
    current: Float,
    delta: Float,
    min: Float,
    max: Float,
): Float {
    val proposed = current + delta
    return when {
        proposed < min -> {
            if (delta < 0f) current + delta * 0.32f else proposed
        }
        proposed > max -> {
            if (delta > 0f) current + delta * 0.32f else proposed
        }
        else -> proposed
    }
}

private suspend fun flingAndSettle(
    anim: Animatable<Float, *>,
    velocity: Float,
    minBound: Float,
    maxBound: Float,
    overscroll: Float,
    decaySpec: androidx.compose.animation.core.DecayAnimationSpec<Float>,
) {
    val outOfBounds = anim.value < minBound || anim.value > maxBound
    if (!outOfBounds && kotlin.math.abs(velocity) > 80f) {
        anim.updateBounds(minBound - overscroll, maxBound + overscroll)
        anim.animateDecay(velocity, decaySpec)
    }
    anim.updateBounds(null, null)
    val clamped = anim.value.coerceIn(minBound, maxBound)
    if (anim.value != clamped) {
        anim.animateTo(
            targetValue = clamped,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
}
