package entity

/**
 * Entity class that tells the player in the shop whether a card can be bought right now.
 *
 * @property text A short text for the player, for example "KAUFBAR · 4 VON 4" or "ES FEHLEN 2 MÜNZEN".
 * @property canBuy True if the current player can buy the card now.
 */
data class PurchaseHint(val text: String, val canBuy: Boolean)
