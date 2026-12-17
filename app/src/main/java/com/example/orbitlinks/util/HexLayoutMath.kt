package com.example.orbitlinks.util

import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

data class HexPosition(
    val x: Float,
    val y: Float,
    val q: Int,
    val r: Int,
)

data class WidgetHexGeometry(
    val circleDiameter: Float,
    val hubCenter: Pair<Float, Float>,
    val outerCenters: List<Pair<Float, Float>>,
)

data class FisheyeMetrics(
    val scale: Float,
    val alpha: Float,
    val inwardPull: Float,
)

object HexLayoutMath {

    private val SQRT3: Float = sqrt(3f)

    // Direction vectors around a ring starting at (q = 0, r = -ring)
    private val DQ = intArrayOf(+1, 0, -1, -1, 0, +1)
    private val DR = intArrayOf(0, +1, +1, 0, -1, -1)

    /**
     * Generates axial hex spiral positions starting at (0, 0) and winding clockwise outward.
     * Nearest-neighbor center-to-center distance equals [spacing].
     */
    fun hexSpiralPositions(count: Int, spacing: Float = 1f): List<HexPosition> {
        if (count <= 0) return emptyList()
        val out = ArrayList<HexPosition>(count)
        out.add(HexPosition(x = 0f, y = 0f, q = 0, r = 0))
        if (count == 1) return out

        var ring = 1
        while (out.size < count) {
            var q = 0
            var r = -ring
            for (side in 0 until 6) {
                for (step in 0 until ring) {
                    if (out.size >= count) return out
                    val x = spacing * (SQRT3 * 0.5f * q)
                    val y = spacing * (r + q * 0.5f)
                    out.add(HexPosition(x = x, y = y, q = q, r = r))
                    q += DQ[side]
                    r += DR[side]
                }
            }
            ring++
        }
        return out
    }

    /**
     * Computes exact positions for 1 central hub + 6 outer honeycomb circles inside [width] x [height].
     */
    fun widgetSevenSlotGeometry(
        width: Float,
        height: Float,
        outerPadding: Float,
        ringToDiameterRatio: Float = 1.15f,
    ): WidgetHexGeometry {
        val usableW = (width - outerPadding * 2f).coerceAtLeast(1f)
        val usableH = (height - outerPadding * 2f).coerceAtLeast(1f)

        val maxByHeight = usableH / (2f * ringToDiameterRatio + 1f)
        val maxByWidth = usableW / (SQRT3 * ringToDiameterRatio + 1f)
        val diameter = min(maxByHeight, maxByWidth).coerceAtLeast(12f)
        val ringRadius = diameter * ringToDiameterRatio

        val cx = width * 0.5f
        val cy = height * 0.5f

        val spiral = hexSpiralPositions(count = 7, spacing = ringRadius)
        val hub = cx to cy
        val outer = spiral.drop(1).map { pos ->
            (cx + pos.x) to (cy + pos.y)
        }

        return WidgetHexGeometry(
            circleDiameter = diameter,
            hubCenter = hub,
            outerCenters = outer,
        )
    }

    fun fisheyeMetrics(
        offsetX: Float,
        offsetY: Float,
        focusRadius: Float,
        minScale: Float = 0.45f,
        maxScale: Float = 1.15f,
    ): FisheyeMetrics {
        val safeRadius = focusRadius.coerceAtLeast(1f)
        val dist = hypot(offsetX, offsetY)
        val t = (dist / safeRadius).coerceAtLeast(0f)
        val weight = 1f / (1f + t * t * 2.1f)
        val scale = minScale + (maxScale - minScale) * weight
        val alpha = (0.38f + 0.62f * weight).coerceIn(0.35f, 1f)
        val inwardPull = (1f - scale).coerceAtLeast(0f) * 0.12f
        return FisheyeMetrics(
            scale = scale,
            alpha = alpha,
            inwardPull = inwardPull,
        )
    }
}
