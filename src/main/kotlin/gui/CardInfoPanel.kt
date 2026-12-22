package gui

import entity.CardInfo
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.style.BorderRadius
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.Visual

/**
 * Panel that describes a purple action card: name, picture, price, effect, live hint and tip.
 * While it is hidden it lies outside the screen, so it cannot catch a click.
 */
class CardInfoPanel : Pane<ComponentView>(
    posX = HIDDEN_X,
    posY = 0,
    width = WIDTH,
    height = HEIGHT,
    visual = Visual.EMPTY
) {

    /** The description that is shown, or null while the panel is hidden. */
    var shownInfo: CardInfo? = null
        private set

    private val portrait = plate(PORTRAIT_X, PORTRAIT_Y, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, Visual.EMPTY)

    private val title = text(TEXT_X, 16, 200, 30, 22, GOLD, Alignment.CENTER_LEFT, bold = true)

    private val kind = text(TEXT_X, 46, 200, 22, 13, LILAC, Alignment.CENTER_LEFT, italic = true)

    private val price = text(COIN_X, COIN_Y, COIN_SIZE, COIN_SIZE, 22, DARK_BROWN, Alignment.CENTER, bold = true)

    /** Red for a one-time card, green for a card that stays in the deck. */
    private val badge = plate(16, BADGE_Y, BADGE_WIDTH, BADGE_HEIGHT, Visual.EMPTY)
    private val badgeText = text(16, BADGE_Y, BADGE_WIDTH, BADGE_HEIGHT, 12, WHITE, Alignment.CENTER, bold = true)

    /** Only in the shop: green if the card can be bought, else red. */
    private val purchase = plate(PURCHASE_X, BADGE_Y, PURCHASE_WIDTH, BADGE_HEIGHT, Visual.EMPTY)
    private val purchaseText =
        text(PURCHASE_X, BADGE_Y, PURCHASE_WIDTH, BADGE_HEIGHT, 12, WHITE, Alignment.CENTER, bold = true)

    private val effect = text(16, EFFECT_Y, INNER_WIDTH, EFFECT_HEIGHT, 15, WHITE, Alignment.TOP_LEFT)

    /** Background of the live hint, empty without a hint. */
    private val liveBand = plate(LIVE_X, LIVE_Y, LIVE_WIDTH, LIVE_HEIGHT, Visual.EMPTY)
    private val liveAccent = plate(LIVE_X, LIVE_Y, 4, LIVE_HEIGHT, Visual.EMPTY)
    private val live = text(LIVE_X + 14, LIVE_Y, LIVE_WIDTH - 22, LIVE_HEIGHT, 13, MINT, Alignment.CENTER_LEFT, true)

    private val tip = text(16, TIP_Y, INNER_WIDTH, TIP_HEIGHT, 13, LIGHT_GOLD, Alignment.TOP_LEFT, italic = true)

    init {
        addFrame()
        addHeader()
        add(text(16, SECTION_Y, 80, 16, 11, GOLD, Alignment.CENTER_LEFT, bold = true).apply { text = "WIRKUNG" })
        add(plate(84, SECTION_Y + 8, FRAME_WIDTH - 100, 1, ColorVisual(GOLD).apply { transparency = 0.6 }))
        listOf(badge, badgeText, purchase, purchaseText, effect, liveBand, liveAccent, live, tip).forEach { add(it) }
    }

    /** Adds the shadow, the golden frame and the corner diamonds. */
    private fun addFrame() {
        add(plate(SHADOW_X, SHADOW_Y, FRAME_WIDTH, FRAME_HEIGHT, rounded(Color(0, 0, 0), RADIUS, SHADOW_TRANSPARENCY)))
        add(plate(0, 0, FRAME_WIDTH, FRAME_HEIGHT, rounded(GOLD, RADIUS)))
        add(plate(3, 3, FRAME_WIDTH - 6, FRAME_HEIGHT - 6, rounded(DARK_BROWN, RADIUS - 3)))
        add(plate(5, 5, FRAME_WIDTH - 10, FRAME_HEIGHT - 10, rounded(LIGHT_GOLD, RADIUS - 5)))
        add(plate(BODY, BODY, FRAME_WIDTH - 2 * BODY, FRAME_HEIGHT - 2 * BODY, rounded(DARK_PURPLE, RADIUS - 6)))
        val far = FRAME_WIDTH - CORNER_INSET
        val bottom = FRAME_HEIGHT - CORNER_INSET
        listOf(CORNER_INSET to CORNER_INSET, far to CORNER_INSET, CORNER_INSET to bottom, far to bottom)
            .forEach { (x, y) -> add(diamond(x, y, 12)) }
    }

    /** Adds the header with the picture, the name and the price coin. */
    private fun addHeader() {
        add(
            plate(
                BODY, BODY, FRAME_WIDTH - 2 * BODY, HEADER_HEIGHT,
                ColorVisual(PURPLE).apply { style.borderRadius = BorderRadius(RADIUS - 6, RADIUS - 6, 0, 0) }
            )
        )
        add(plate(BODY, BODY + HEADER_HEIGHT, FRAME_WIDTH - 2 * BODY, 2, ColorVisual(GOLD)))
        add(plate(PORTRAIT_X - 2, PORTRAIT_Y - 2, PORTRAIT_WIDTH + 4, PORTRAIT_HEIGHT + 4, rounded(GOLD, 5.0)))
        add(portrait)
        add(title)
        add(kind)
        add(plate(COIN_X - 3, COIN_Y - 3, COIN_SIZE + 6, COIN_SIZE + 6, circle(DARK_BROWN)))
        add(plate(COIN_X, COIN_Y, COIN_SIZE, COIN_SIZE, circle(GOLD)))
        add(plate(COIN_X + 6, COIN_Y + 6, COIN_SIZE - 12, COIN_SIZE - 12, circle(LIGHT_GOLD)))
        add(price)
    }

    /**
     * Shows a description with the upper left corner at the given place.
     *
     * @param info The description of the card under the mouse.
     * @param art The picture of the card, shown small in the header.
     * @param x The left edge of the panel, in the coordinates of its parent.
     * @param y The upper edge of the panel, in the coordinates of its parent.
     */
    fun show(info: CardInfo, art: Visual, x: Double, y: Double) {
        portrait.visual = art
        title.text = info.name
        kind.text = "Aktionskarte"
        price.text = "${info.price}"
        badge.visual = rounded(if (info.isOneTime) CRIMSON else TEAL, BADGE_HEIGHT / 2)
        badgeText.text = if (info.isOneTime) "EINMAL-KARTE" else "BLEIBT IM DECK"
        val buy = info.purchase
        val buyColor = if (buy?.canBuy == true) GREEN else DARK_RED
        purchase.visual = if (buy == null) Visual.EMPTY else rounded(buyColor, BADGE_HEIGHT / 2)
        purchaseText.text = buy?.text ?: ""
        effect.text = info.effect
        val hint = info.liveHint
        live.text = if (hint == null) "" else "Jetzt: $hint"
        liveBand.visual = if (hint == null) Visual.EMPTY else rounded(LIVE_BACKGROUND, 8.0)
        liveAccent.visual = if (hint == null) {
            Visual.EMPTY
        } else {
            ColorVisual(MINT).apply { style.borderRadius = BorderRadius(8, 0, 0, 8) }
        }
        tip.text = "Tipp: ${info.tip}"
        shownInfo = info
        posX = x
        posY = y
    }

    /** Moves the panel out of the screen. */
    fun hide() {
        shownInfo = null
        posX = HIDDEN_X
    }

    /** A label without text that only shows [visual]. */
    private fun plate(x: Number, y: Number, width: Number, height: Number, visual: Visual) =
        Label(x, y, width, height, visual = visual)

    /** A small golden square turned by 45 degrees, centered on the given point. */
    private fun diamond(centerX: Number, centerY: Number, size: Int) = Label(
        centerX.toDouble() - size / 2.0, centerY.toDouble() - size / 2.0, size, size,
        visual = rounded(GOLD, 2.0)
    ).apply { rotation = 45.0 }

    /** A label for one of the texts of the panel. */
    @Suppress("LongParameterList")
    private fun text(
        x: Number, y: Number, width: Number, height: Number, size: Int, color: Color,
        alignment: Alignment, bold: Boolean = false, italic: Boolean = false
    ) = Label(
        x, y, width, height,
        alignment = alignment,
        isWrapText = true,
        font = Font(
            size = size,
            color = color,
            fontWeight = if (bold) Font.FontWeight.BOLD else Font.FontWeight.NORMAL,
            fontStyle = if (italic) Font.FontStyle.ITALIC else Font.FontStyle.NORMAL
        )
    )

    /** A color with rounded corners and, if wanted, a little transparency. */
    private fun rounded(color: Color, radius: Double, transparency: Double = 1.0) =
        ColorVisual(color).apply {
            style.borderRadius = BorderRadius(radius)
            this.transparency = transparency
        }

    /** A color drawn as a circle. */
    private fun circle(color: Color) = ColorVisual(color).apply { style.borderRadius = BorderRadius.FULL }

    /** The size and the colors of the panel. */
    companion object {
        /** The width of the panel, with its shadow. */
        const val WIDTH = 346.0

        /** The height of the panel, with its shadow. */
        const val HEIGHT = 326.0

        private const val HIDDEN_X = -2000.0
        private const val SHADOW_X = 6.0
        private const val SHADOW_Y = 8.0
        private const val SHADOW_TRANSPARENCY = 0.45
        private const val FRAME_WIDTH = WIDTH - SHADOW_X
        private const val FRAME_HEIGHT = HEIGHT - SHADOW_Y
        private const val RADIUS = 18.0
        private const val BODY = 6.0
        private const val CORNER_INSET = 10.0
        private const val INNER_WIDTH = FRAME_WIDTH - 32
        private const val HEADER_HEIGHT = 76.0
        private const val PORTRAIT_X = 16.0
        private const val PORTRAIT_Y = 13.0
        private const val PORTRAIT_WIDTH = 44.0
        private const val PORTRAIT_HEIGHT = 62.0
        private const val TEXT_X = 72.0
        private const val COIN_SIZE = 40.0
        private const val COIN_X = FRAME_WIDTH - 62
        private const val COIN_Y = 24.0
        private const val BADGE_Y = 94.0
        private const val BADGE_WIDTH = 132.0
        private const val BADGE_HEIGHT = 24.0
        private const val PURCHASE_WIDTH = 170.0
        private const val PURCHASE_X = FRAME_WIDTH - 16 - PURCHASE_WIDTH
        private const val SECTION_Y = 126.0
        private const val EFFECT_Y = 146.0
        private const val EFFECT_HEIGHT = 66.0
        private const val LIVE_X = 14.0
        private const val LIVE_Y = 214.0
        private const val LIVE_WIDTH = FRAME_WIDTH - 2 * LIVE_X
        private const val LIVE_HEIGHT = 48.0
        private const val TIP_Y = 268.0
        private const val TIP_HEIGHT = 40.0

        private val WHITE = Color(255, 255, 255)
        private val GOLD = Color(212, 175, 90)
        private val LIGHT_GOLD = Color(240, 215, 150)
        private val DARK_BROWN = Color(60, 35, 20)
        private val LILAC = Color(210, 180, 235)
        private val MINT = Color(150, 235, 190)
        private val CRIMSON = Color(150, 40, 55)
        private val TEAL = Color(30, 115, 100)
        private val GREEN = Color(60, 150, 75)
        private val DARK_RED = Color(115, 45, 45)
        private val PURPLE = Color(106, 52, 140)
        private val DARK_PURPLE = Color(45, 22, 62)
        private val LIVE_BACKGROUND = Color(28, 12, 40)
    }
}
