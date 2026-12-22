package gui

import entity.Card
import entity.CardColor

/** Plays a short sound for a clicked card. Every card color has its own sound. */
internal object CardSounds {

    /** Resource directory containing the card sound files. */
    private const val FOLDER = "sounds/card/"

    /** Louder than the other effects, so the sounds are heard over the background music. */
    private const val GAIN_DB = -3f

    /** Plays a sound file, the tests replace it to see which sound was played. */
    var player: (String) -> Unit = ::playLoud

    /**
     * Plays the sound that belongs to the color of the card.
     *
     * @param card The clicked card.
     */
    fun play(card: Card) = player(fileFor(card.color))

    /**
     * Plays a sound file loud enough for the game.
     *
     * @param fileName The path to the WAV resource.
     */
    fun playLoud(fileName: String) = AudioPlayback.playEffect(fileName, GAIN_DB)

    /**
     * Plays the green card sound as a replaceable volume preview.
     *
     * @param playback The effect playback used by the settings menu.
     */
    fun previewGreen(playback: AudioPlayback) = playback.playPreview(fileFor(CardColor.GREEN), GAIN_DB)

    /**
     * Returns the sound of a card color.
     *
     * @param color The color of the card.
     *
     * @return The name of the WAV resource.
     */
    fun fileFor(color: CardColor): String = FOLDER + when (color) {
        CardColor.GREEN -> "green_jungle.wav"
        CardColor.BLUE -> "blue_water.wav"
        CardColor.YELLOW -> "yellow_coins.wav"
        CardColor.WHITE -> "white_magic.wav"
        CardColor.PURPLE -> "purple_power.wav"
    }
}
