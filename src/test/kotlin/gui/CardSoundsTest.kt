package gui

import entity.Card
import entity.CardColor
import entity.CardType
import entity.GameState
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import javax.sound.sampled.AudioSystem
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests the [CardSounds] and that a click on a card plays the sound of its color.
 */
class CardSoundsTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    /** The sound files that were played during a test, in the order of the clicks. */
    private val played = mutableListOf<String>()

    /** The state of the running game. */
    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    /** One card of every color. */
    private val cards = listOf(
        Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1),
        Card(CardColor.BLUE, CardType.SAILOR, strength = 1),
        Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1),
        Card(CardColor.WHITE, CardType.JACK_OF_ALL_TRADES, strength = 1, price = 2),
        Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
    )

    /** The expected sound of every card in [cards], written out so a wrong sound for a color is found. */
    private val sounds = listOf(
        "sounds/card/green_jungle.wav",
        "sounds/card/blue_water.wav",
        "sounds/card/yellow_coins.wav",
        "sounds/card/white_magic.wav",
        "sounds/card/purple_power.wav"
    )

    /** The shop is the only pane that contains the button "Kaufen". */
    private val shop: Pane<*>
        get() = scene.components.filterIsInstance<Pane<*>>()
            .first { pane -> pane.components.any { it is Button && it.text == "Kaufen" } }

    /** Starts a game with one card of every color and only remembers the sounds. */
    @BeforeTest
    fun startGame() {
        CardSounds.player = { played.add(it) }
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions
        )
        state.currentPlayer.cards = cards
        scene.refreshAfterCardPlayed()
    }

    /** Plays real sounds again. */
    @AfterTest
    fun resetPlayer() {
        CardSounds.player = CardSounds::playLoud
    }

    /**
     * Clicks a component with the left mouse button.
     *
     * @param view The component to click.
     */
    private fun click(view: ComponentView) =
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))

    /** Opens the shop with a click on the button "Markt". */
    private fun openShop() = click(scene.components.filterIsInstance<Button>().first { it.text == "Markt" })

    /** Every color has its own readable sound that takes at most one second. */
    @Test
    fun testEveryColorHasItsOwnShortSound() {
        assertEquals(CardColor.values().size, sounds.distinct().size)
        for (sound in sounds) {
            AudioSystem.getAudioInputStream(checkNotNull(javaClass.getResource("/$sound"))).use {
                val seconds = it.frameLength / it.format.frameRate
                assertTrue(seconds > 0 && seconds <= 1, sound)
            }
        }
    }

    /** Every click on a hand card plays the sound of its color. */
    @Test
    fun testHandCardsPlayTheirSound() {
        val hand = scene.components.filterIsInstance<Pane<*>>()
            .first { pane -> pane.components.size == cards.size && pane.components.all { it is CardView } }

        hand.components.toList().forEach { click(it) }

        assertEquals(sounds, played)
    }

    /** In the shop the hand cards play their sound as well. */
    @Test
    fun testShopHandCardsPlayTheirSound() {
        openShop()

        shop.components.filterIsInstance<CardView>().filter { it.posX >= 1190 }.forEach { click(it) }

        assertEquals(sounds, played)
    }

    /** A stack of the market plays the sound of its top card, a locked stack of the supply plays nothing. */
    @Test
    fun testOnlyBuyableStacksPlayASound() {
        cards.forEachIndexed { index, card -> state.shopSlots[index] = mutableListOf(card) }
        openShop()
        val stacks = shop.components.filterIsInstance<CardView>().filter { it.posX < 1190 }

        val lockedStacks = stacks.filter { it.posY == 80.0 }
        assertTrue(lockedStacks.isNotEmpty())
        lockedStacks.forEach { click(it) }
        assertTrue(played.isEmpty())

        stacks.filter { it.posY == 565.0 }.sortedBy { it.posX }.take(cards.size).forEach { click(it) }
        assertEquals(sounds, played)
    }
}
