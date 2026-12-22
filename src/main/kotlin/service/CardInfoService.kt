package service

import entity.Card
import entity.CardColor
import entity.CardInfo
import entity.CardType
import entity.DoradoGame
import entity.Player
import entity.PurchaseHint

/**
 * Service that describes the purple action cards (texts from docs/Spielregeln.md, section 8)
 * and computes what a card would bring the current player right now.
 *
 * @property rootService The [RootService] that holds the current game.
 */
class CardInfoService(private val rootService: RootService) {

    /**
     * Describes a purple action card.
     *
     * @param card The card to describe, in the hand or in the shop.
     *
     * @return The description, or null if the card is not a purple action card.
     */
    fun describe(card: Card): CardInfo? {
        if (card.color != CardColor.PURPLE) return null
        val (effect, tip) = TEXTS[card.type] ?: return null
        val liveHint = rootService.currentGame?.let { liveHint(card, it) }
        return CardInfo(nameOf(card.type), card.price, card.isOneTime, effect, tip, liveHint)
    }

    /**
     * Describes a purple card in the shop, together with whether it can be bought now.
     *
     * @param card The top card of the stack.
     * @param fromSupply True for a stack of the supply above the market, false for a stack of the market.
     * @param payment The hand cards the player has chosen to pay with.
     *
     * @return The description with its purchase hint, or null if the card is not a purple action card.
     */
    fun describeInShop(card: Card, fromSupply: Boolean, payment: List<Card>): CardInfo? =
        describe(card)?.copy(purchase = purchaseHint(card, fromSupply, payment))

    /**
     * Checks if the current player can buy [card], in the same order as [GameService.buyCard].
     *
     * @param card The top card of a stack in the shop.
     * @param fromSupply True for a stack of the supply.
     * @param payment The hand cards the player has chosen to pay with.
     *
     * @return The hint, or null without a running game.
     */
    private fun purchaseHint(card: Card, fromSupply: Boolean, payment: List<Card>): PurchaseHint? {
        val player = rootService.currentGame?.currentState?.currentPlayer ?: return null
        val shopService = rootService.shopService
        val coins = shopService.availableCoins(payment)
        return when {
            player.hasBoughtCard -> PurchaseHint("SCHON GEKAUFT", false)
            fromSupply && !shopService.isSupplyOpen() -> PurchaseHint("GESPERRT", false)
            coins >= card.price -> PurchaseHint("KAUFBAR · ${coinText(coins)} VON ${card.price}", true)
            else -> PurchaseHint("ES FEHLEN ${coinText(card.price - coins)} MÜNZEN", false)
        }
    }

    /**
     * Formats a number of coins with a German comma.
     *
     * @param coins The number of coins, which can end with a half coin.
     *
     * @return For example "4" or "1,5".
     */
    private fun coinText(coins: Double): String =
        if (coins % 1.0 == 0.0) "${coins.toInt()}" else "$coins".replace('.', ',')

    /**
     * Returns the German name of a card type, as it is printed on the card.
     *
     * @param type The type of the card.
     *
     * @return The name of the card.
     */
    fun nameOf(type: CardType): String = NAMES.getValue(type)

    /**
     * Computes what [card] would bring the current player in the running [game].
     *
     * @param card The purple card.
     * @param game The running game.
     *
     * @return One short sentence, or null if there is nothing to say for this card.
     */
    private fun liveHint(card: Card, game: DoradoGame): String? {
        val state = game.currentState
        val player = state.currentPlayer
        return when (card.type) {
            CardType.CARTOGRAPHER -> drawHint(player, 2)
            CardType.COMPASS -> drawHint(player, 3)
            CardType.TRANSMITTER -> {
                val best = (state.shopSlots + state.shopSupply).mapNotNull { it.lastOrNull() }.maxByOrNull { it.price }
                if (best == null) "Der Shop ist leer."
                else "Teuerste Karte im Shop: ${nameOf(best.type)} für ${best.price} Münzen."
            }
            CardType.SCIENTIST, CardType.TRAVEL_LOG -> {
                // purple cards have no strength, they are never a weak card to remove
                val weakest = player.cards.filter { it.color != CardColor.PURPLE }.minByOrNull { it.strength }
                if (weakest == null) "Du hast gerade keine Karte zum Entfernen."
                else "Schwächste Handkarte: ${nameOf(weakest.type)} (Stärke ${weakest.strength})."
            }
            CardType.NATIVE -> nativeHint(game, player)
            else -> null
        }
    }

    /**
     * Builds the hint for a card that draws [count] cards.
     *
     * @param player The current player.
     * @param count How many cards the card draws.
     *
     * @return One short sentence about the draw stack.
     */
    private fun drawHint(player: Player, count: Int): String {
        val drawable = player.drawStack.size
        val withDiscard = drawable + player.discardStack.size
        return when {
            drawable >= count -> "Du ziehst jetzt $count von ${cards(drawable)} in deinem Nachziehstapel."
            withDiscard >= count ->
                "Nur noch ${cards(drawable)} im Nachziehstapel, dann wird dein Ablagestapel gemischt."
            else -> "Du hast nur noch ${cards(withDiscard)} zum Ziehen."
        }
    }

    /**
     * Tells what the native could do for the current player.
     *
     * @param game The running game.
     * @param player The current player.
     *
     * @return One short sentence, or null if the game has no board.
     */
    private fun nativeHint(game: DoradoGame, player: Player): String? {
        if (game.boardFields.isEmpty()) return null
        val targets = rootService.actionCardService.nativeTargets()
        val own = game.currentState.figurePositions.filterKeys { it.color == player.color }.values
        val reachable = targets.count { target ->
            own.any { rootService.movementService.canReach(game, it, target) }
        }
        return when {
            targets.isEmpty() -> "Gerade ist kein Nachbarfeld frei."
            reachable == 0 -> "Du könntest jetzt eine Barrikade räumen."
            reachable == 1 -> "Deine Figuren könnten jetzt 1 Nachbarfeld erreichen."
            else -> "Deine Figuren könnten jetzt $reachable Nachbarfelder erreichen."
        }
    }

    /**
     * Writes "1 Karte" or "n Karten".
     *
     * @param count The number of cards.
     *
     * @return For example "1 Karte" or "3 Karten".
     */
    private fun cards(count: Int) = if (count == 1) "1 Karte" else "$count Karten"

    /** The texts and names of the cards. */
    private companion object {
        /** The effect and the tip of every purple card type. */
        val TEXTS = mapOf(
            CardType.TRANSMITTER to Pair(
                "Nimm dir gratis eine Karte aus dem Shop. " +
                    "Sie kommt auf deinen Ablagestapel und zählt nicht als Kauf.",
                "Hol dir die teure Karte, die du dir sonst nicht leisten kannst."
            ),
            CardType.CARTOGRAPHER to Pair(
                "Ziehe 2 Karten. Du darfst sie noch in diesem Zug spielen.",
                "Spiele ihn zuerst, dann hast du mehr Auswahl für deinen Zug."
            ),
            CardType.COMPASS to Pair(
                "Ziehe 3 Karten. Du darfst sie noch in diesem Zug spielen.",
                "Er wirkt nur einmal, heb ihn für einen wichtigen Zug auf."
            ),
            CardType.SCIENTIST to Pair(
                "Ziehe 1 Karte. Danach darfst du 1 Handkarte für immer aus dem Spiel entfernen.",
                "Entferne schwache Startkarten, so wird dein Deck stärker."
            ),
            CardType.TRAVEL_LOG to Pair(
                "Ziehe 2 Karten. Danach darfst du bis zu 2 Handkarten für immer aus dem Spiel entfernen.",
                "Ideal, um dein Deck schnell von schwachen Karten zu befreien."
            ),
            CardType.NATIVE to Pair(
                "Ziehe auf ein Nachbarfeld, egal was es verlangt, oder räume eine Barrikade. " +
                    "Berge und besetzte Felder gehen nicht.",
                "Perfekt für ein Feld, für das dir die passenden Karten fehlen."
            )
        )

        /** The German name of every card type, as in the card overview of the rules. */
        val NAMES = mapOf(
            CardType.RESEARCHER to "Forscher",
            CardType.SCOUT to "Kundschafter",
            CardType.TRAILBLAZER to "Entdecker",
            CardType.PIONEER to "Pionier",
            CardType.GIANT_MACHETE to "Mächtige Machete",
            CardType.SAILOR to "Matrose",
            CardType.CAPTAIN to "Kapitän",
            CardType.TRAVELER to "Reisende",
            CardType.PHOTOGRAPHER to "Fotografin",
            CardType.JOURNALIST to "Journalistin",
            CardType.TREASURE_CHEST to "Schatztruhe",
            CardType.MILLIONAIRE to "Millionärin",
            CardType.JACK_OF_ALL_TRADES to "Tausendsassa",
            CardType.ADVENTURER to "Abenteurerin",
            CardType.PROP_PLANE to "Propeller-Flugzeug",
            CardType.TRANSMITTER to "Fernsprech-Gerät",
            CardType.CARTOGRAPHER to "Kartograph",
            CardType.COMPASS to "Kompass",
            CardType.SCIENTIST to "Wissenschaftlerin",
            CardType.TRAVEL_LOG to "Reisetagebuch",
            CardType.NATIVE to "Ureinwohner"
        )
    }
}
