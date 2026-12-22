package gui

import entity.CardType
import tools.aqua.bgw.visual.ImageVisual

/**
 * Picture that holds all cards in 4 rows with up to 6 cards each. The first row holds
 * Forscher, Matrose, Reisende and the back side, the other rows hold the cards of the shop.
 */
private const val CARDS_FILE = "card_images.png"

/** Width of one card in [CARDS_FILE] in pixels. */
private const val IMG_WIDTH = 500

/** Height of one card in [CARDS_FILE] in pixels. */
private const val IMG_HEIGHT = 700

/** Column of the back side in [CARDS_FILE]. */
private const val BACK_COLUMN = 3
/** Row of the back side in [CARDS_FILE]. */
private const val BACK_ROW = 0

/**
 * Provides access to the card pictures in src/main/resources/card_images.png.
 *
 * The picture holds the 21 different cards and the back side.
 * The returned [ImageVisual] objects of [frontImageFor] and [backImage] are 500x700 pixels.
 */
class CardImageLoader {

    /** Column in [CARDS_FILE] for every card type that already has a picture. */
    private val columns = mapOf(
        CardType.RESEARCHER to 0,
        CardType.SAILOR to 1,
        CardType.TRAVELER to 2,
        CardType.SCOUT to 0,
        CardType.PHOTOGRAPHER to 1,
        CardType.JACK_OF_ALL_TRADES to 2,
        CardType.TRAILBLAZER to 3,
        CardType.TREASURE_CHEST to 4,
        CardType.TRANSMITTER to 5,
        CardType.SCIENTIST to 0,
        CardType.CARTOGRAPHER to 1,
        CardType.PROP_PLANE to 2,
        CardType.ADVENTURER to 3,
        CardType.MILLIONAIRE to 4,
        CardType.PIONEER to 5,
        CardType.NATIVE to 0,
        CardType.COMPASS to 1,
        CardType.CAPTAIN to 2,
        CardType.JOURNALIST to 3,
        CardType.GIANT_MACHETE to 4,
        CardType.TRAVEL_LOG to 5,
    )

    /** Row in [CARDS_FILE] for every card type that already has a picture. */
    private val rows = mapOf(
        CardType.RESEARCHER to 0,
        CardType.SAILOR to 0,
        CardType.TRAVELER to 0,
        CardType.SCOUT to 1,
        CardType.PHOTOGRAPHER to 1,
        CardType.JACK_OF_ALL_TRADES to 1,
        CardType.TRAILBLAZER to 1,
        CardType.TREASURE_CHEST to 1,
        CardType.TRANSMITTER to 1,
        CardType.SCIENTIST to 2,
        CardType.CARTOGRAPHER to 2,
        CardType.PROP_PLANE to 2,
        CardType.ADVENTURER to 2,
        CardType.MILLIONAIRE to 2,
        CardType.PIONEER to 2,
        CardType.NATIVE to 3,
        CardType.COMPASS to 3,
        CardType.CAPTAIN to 3,
        CardType.JOURNALIST to 3,
        CardType.GIANT_MACHETE to 3,
        CardType.TRAVEL_LOG to 3,
    )

    /**
     * Provides the back side of a card.
     */
    val backImage: ImageVisual get() = getImageByCoords(BACK_COLUMN, BACK_ROW)

    /**
     * Provides the front side of a card with the given [type].
     *
     * @param type The type of the card whose picture is needed.
     *
     * @return The picture of the card.
     *
     * @throws IllegalArgumentException if there is no picture for [type] yet.
     */
    fun frontImageFor(type: CardType): ImageVisual {
        val column = requireNotNull(columns[type]) { "There is no picture for $type yet." }
        val row = requireNotNull(rows[type]) { "There is no picture for $type yet." }
        return getImageByCoords(column, row)
    }

    /**
     * Retrieves from the full raster image [CARDS_FILE] the sub-image in the given [column] and [row].
     *
     * @param column Column in the raster image, starting at 0.
     * @param row ROw in the raster image, starting at 0.
     *
     * @return The picture in this column.
     */
    private fun getImageByCoords(column: Int, row: Int) = ImageVisual(
        CARDS_FILE,
        IMG_WIDTH,
        IMG_HEIGHT,
        column * IMG_WIDTH,
        row* IMG_HEIGHT
    )
}
