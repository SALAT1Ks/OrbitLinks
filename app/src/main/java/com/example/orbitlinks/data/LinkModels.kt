package com.example.orbitlinks.data

import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.abs

@Serializable
data class LinkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val iconPath: String? = null,
    val accentColor: Long = OrbitPalette.DEFAULT_ACCENT_COLOR,
    val browserPackage: String? = null,
    val googleAuthUser: String? = null,
    val order: Int = 0,
)

@Serializable
data class WidgetSettings(
    val backgroundAlpha: Float = 0.35f,
    val showLabelsInOverlay: Boolean = true,
)

data class AppState(
    val links: List<LinkItem> = emptyList(),
    val widgetSlots: List<String?> = List(WIDGET_SLOT_COUNT) { null },
    val settings: WidgetSettings = WidgetSettings(),
) {
    fun slotLinks(): List<LinkItem?> {
        val byId = links.associateBy { it.id }
        return List(WIDGET_SLOT_COUNT) { slotIndex ->
            widgetSlots.getOrNull(slotIndex)?.let { byId[it] }
        }
    }

    fun slotIndexOf(linkId: String): Int? {
        val idx = widgetSlots.indexOf(linkId)
        return idx.takeIf { it in 0 until WIDGET_SLOT_COUNT }
    }

    fun firstFreeSlot(): Int? {
        val idx = widgetSlots.indexOfFirst { it == null }
        return idx.takeIf { it in 0 until WIDGET_SLOT_COUNT }
    }

    companion object {
        const val WIDGET_SLOT_COUNT = 6

        private val slotNames = listOf(
            "Верх",
            "Право-верх",
            "Право-низ",
            "Низ",
            "Лево-низ",
            "Лево-верх",
        )

        fun slotLabel(slotIndex: Int): String = slotNames.getOrElse(slotIndex) { "Слот ${slotIndex + 1}" }
    }
}

object OrbitPalette {
    const val DEFAULT_ACCENT_COLOR: Long = 0xFF3B82F6L

    val accents: List<Long> = listOf(
        0xFF3B82F6L, // Cobalt Blue
        0xFF6366F1L, // Indigo
        0xFF8B5CF6L, // Violet
        0xFFEC4899L, // Rose
        0xFFEF4444L, // Coral Red
        0xFFF59E0BL, // Amber
        0xFF10B981L, // Emerald
        0xFF06B6D4L, // Cyan
    )

    fun accentForKey(key: String): Long {
        if (key.isBlank()) return DEFAULT_ACCENT_COLOR
        val idx = abs(key.lowercase().hashCode()) % accents.size
        return accents[idx]
    }
}
