package gui

import entity.CardType
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Tests for the [CardImageLoader] and the picture card_images.png.
 */
class CardImageLoaderTest {

    /**
     * The picture holds 4 rows with 6 places of 500x700 pixels and is not bigger than 10 MB.
     */
    @Test
    fun testPictureSize() {
        val stream = assertNotNull(javaClass.classLoader.getResourceAsStream("card_images.png"))
        val bytes = stream.use { it.readBytes() }
        val image = ImageIO.read(bytes.inputStream())

        assertEquals(6 * 500, image.width)
        assertEquals(4 * 700, image.height)
        assertTrue(bytes.size <= 10_000_000)
    }

    /**
     * Every card of the start deck and the back side have a picture.
     */
    @Test
    fun testStartDeckCardsHavePictures() {
        val loader = CardImageLoader()

        assertNotNull(loader.frontImageFor(CardType.RESEARCHER))
        assertNotNull(loader.frontImageFor(CardType.SAILOR))
        assertNotNull(loader.frontImageFor(CardType.TRAVELER))
        assertNotNull(loader.backImage)
    }

    /**
     * Every card of the shop slots has a picture.
     */
    @Test
    fun testShopSlotsCardsHavePictures() {
        val loader = CardImageLoader()

        assertNotNull(loader.frontImageFor(CardType.SCOUT))
        assertNotNull(loader.frontImageFor(CardType.PHOTOGRAPHER))
        assertNotNull(loader.frontImageFor(CardType.JACK_OF_ALL_TRADES))
        assertNotNull(loader.frontImageFor(CardType.TRAILBLAZER))
        assertNotNull(loader.frontImageFor(CardType.TREASURE_CHEST))
        assertNotNull(loader.frontImageFor(CardType.TRANSMITTER))
    }

    /**
     * Every card of the shop supply has a picture.
     */
    @Test
    fun testShopSupplyCardsHavePictures() {
        val loader = CardImageLoader()

        assertNotNull(loader.frontImageFor(CardType.SCIENTIST))
        assertNotNull(loader.frontImageFor(CardType.CARTOGRAPHER))
        assertNotNull(loader.frontImageFor(CardType.PROP_PLANE))
        assertNotNull(loader.frontImageFor(CardType.ADVENTURER))
        assertNotNull(loader.frontImageFor(CardType.MILLIONAIRE))
        assertNotNull(loader.frontImageFor(CardType.PIONEER))
        assertNotNull(loader.frontImageFor(CardType.NATIVE))
        assertNotNull(loader.frontImageFor(CardType.COMPASS))
        assertNotNull(loader.frontImageFor(CardType.CAPTAIN))
        assertNotNull(loader.frontImageFor(CardType.JOURNALIST))
        assertNotNull(loader.frontImageFor(CardType.GIANT_MACHETE))
        assertNotNull(loader.frontImageFor(CardType.TRAVEL_LOG))
    }

    /**
     * Every card shows its own part of the picture, and this part is really painted.
     */
    @Test
    fun testEveryCardHasItsOwnPicture() {
        val loader = CardImageLoader()
        val sheet = ImageIO.read(checkNotNull(javaClass.getResource("/card_images.png")))
        val pictures = CardType.values().map { loader.frontImageFor(it) } + loader.backImage

        assertEquals(pictures.size, pictures.map { it.offsetX to it.offsetY }.distinct().size)
        for (picture in pictures) {
            val middle = sheet.getRGB(picture.offsetX + picture.width / 2, picture.offsetY + picture.height / 2)
            assertEquals(255, middle ushr 24)
        }
    }
}
