package gui.components

import entity.Card
import gui.GuiConstants.GOLD
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual

internal const val CARD_QUANTITY_BADGE_FILE = "shop/stack_badge.png"

/** Counts equal cards in the order of their first occurrence. */
internal fun List<Card>.cardGroups(): List<Map.Entry<Card, Int>> = groupingBy { it }.eachCount().entries.toList()

/** Creates the quantity badge placed over a group of identical cards. */
internal fun cardQuantityBadge(x: Double, y: Double, size: Double, count: Int): Label = Label(
    posX = x, posY = y, width = size, height = size, text = "×$count",
    font = Font(size = (size * BADGE_FONT_RATIO).toInt(), fontWeight = Font.FontWeight.BOLD, color = GOLD),
    visual = ImageVisual(CARD_QUANTITY_BADGE_FILE)
)

private const val BADGE_FONT_RATIO = 0.48
