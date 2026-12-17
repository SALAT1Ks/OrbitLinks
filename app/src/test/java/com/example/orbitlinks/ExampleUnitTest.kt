package com.example.orbitlinks

import com.example.orbitlinks.data.AppState
import com.example.orbitlinks.data.LinkItem
import com.example.orbitlinks.data.WidgetSettings
import com.example.orbitlinks.util.HexLayoutMath
import com.example.orbitlinks.util.UrlHelper
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class UrlHelperAndMathTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun normalizeUrl_addsHttpsWhenMissing() {
        assertEquals("https://github.com/android", UrlHelper.normalizeUrl("  github.com/android  "))
        assertEquals("http://localhost:8080", UrlHelper.normalizeUrl("http://localhost:8080"))
        assertEquals("https://mail.google.com", UrlHelper.normalizeUrl("https://mail.google.com"))
        assertEquals("", UrlHelper.normalizeUrl("   "))
    }

    @Test
    fun isGoogleDomain_matchesGoogleAndYoutubeVariants() {
        assertTrue(UrlHelper.isGoogleDomain("google.com"))
        assertTrue(UrlHelper.isGoogleDomain("mail.google.com"))
        assertTrue(UrlHelper.isGoogleDomain("docs.google.com"))
        assertTrue(UrlHelper.isGoogleDomain("youtube.com"))
        assertTrue(UrlHelper.isGoogleDomain("music.youtube.com"))
        assertTrue(UrlHelper.isGoogleDomain("youtu.be"))
        assertFalse(UrlHelper.isGoogleDomain("notgoogle.com"))
        assertFalse(UrlHelper.isGoogleDomain("github.com"))
    }

    @Test
    fun suggestTitle_extractsCleanDomainLabel() {
        assertEquals("Mail", UrlHelper.suggestTitle("https://mail.google.com/mail/u/0/"))
        assertEquals("Github", UrlHelper.suggestTitle("github.com"))
        assertEquals("Youtube", UrlHelper.suggestTitle("https://www.youtube.com/watch?v=123"))
    }

    @Test
    fun hexSpiralPositions_centerAndRingOneAreEquidistant() {
        val positions = HexLayoutMath.hexSpiralPositions(count = 19, spacing = 100f)
        assertEquals(19, positions.size)
        assertEquals(0f, positions[0].x, 0.001f)
        assertEquals(0f, positions[0].y, 0.001f)

        for (i in 1..6) {
            val dist = hypot(positions[i].x, positions[i].y)
            assertEquals(100f, dist, 0.1f)
        }
    }

    @Test
    fun widgetGeometry_keepsAllSevenCirclesInsideBounds() {
        val geom = HexLayoutMath.widgetSevenSlotGeometry(
            width = 160f,
            height = 172f,
            outerPadding = 8f,
            ringToDiameterRatio = 1.15f,
        )
        assertEquals(6, geom.outerCenters.size)
        val r = geom.circleDiameter * 0.5f
        val allCenters = listOf(geom.hubCenter) + geom.outerCenters
        for ((cx, cy) in allCenters) {
            assertTrue("Left out of bounds: ${cx - r}", cx - r >= 7.9f)
            assertTrue("Right out of bounds: ${cx + r}", cx + r <= 152.1f)
            assertTrue("Top out of bounds: ${cy - r}", cy - r >= 7.9f)
            assertTrue("Bottom out of bounds: ${cy + r}", cy + r <= 164.1f)
        }
    }

    @Test
    fun fisheyeMetrics_scalesDownSmoothlyWithDistance() {
        val center = HexLayoutMath.fisheyeMetrics(0f, 0f, focusRadius = 400f)
        val mid = HexLayoutMath.fisheyeMetrics(200f, 0f, focusRadius = 400f)
        val edge = HexLayoutMath.fisheyeMetrics(600f, 0f, focusRadius = 400f)

        assertEquals(1.15f, center.scale, 0.001f)
        assertTrue(center.scale > mid.scale)
        assertTrue(mid.scale > edge.scale)
        assertTrue(edge.scale >= 0.45f)
    }

    @Test
    fun serialization_roundTripsLinksAndSettings() {
        val original = listOf(
            LinkItem(
                id = "id-1",
                title = "Gmail",
                url = "https://mail.google.com",
                iconPath = "/data/user/0/com.example.orbitlinks/files/favicons/id-1.png",
                accentColor = 0xFFEF4444L,
                browserPackage = "com.android.chrome",
                googleAuthUser = "1",
                order = 0,
            )
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<List<LinkItem>>(encoded)
        assertEquals(original, decoded)

        val settings = WidgetSettings(backgroundAlpha = 0.42f, showLabelsInOverlay = false)
        val decodedSettings = json.decodeFromString<WidgetSettings>(json.encodeToString(settings))
        assertEquals(settings, decodedSettings)
    }

    @Test
    fun appState_resolvesCustomWidgetSlotsAndFreeSlots() {
        val linkA = LinkItem(id = "a", title = "A", url = "https://a.com", order = 0)
        val linkB = LinkItem(id = "b", title = "B", url = "https://b.com", order = 1)
        val state = AppState(
            links = listOf(linkA, linkB),
            widgetSlots = listOf(null, "b", null, "a", null, null),
        )

        val resolved = state.slotLinks()
        assertEquals(6, resolved.size)
        assertEquals(null, resolved[0])
        assertEquals(linkB, resolved[1])
        assertEquals(null, resolved[2])
        assertEquals(linkA, resolved[3])
        assertEquals(3, state.slotIndexOf("a"))
        assertEquals(1, state.slotIndexOf("b"))
        assertEquals(0, state.firstFreeSlot())
    }
}
