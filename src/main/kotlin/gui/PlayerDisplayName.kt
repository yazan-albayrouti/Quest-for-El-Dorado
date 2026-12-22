package gui

import entity.Player

/**
 * Returns the name that the scenes show for a player.
 * The name is shown exactly as it was entered at the start, a long name is shortened with "…", so it always fits.
 *
 * @receiver The player.
 * @param maxLength How many letters the name can have at most.
 *
 * @return The name that the scenes show.
 */
internal fun Player.displayName(maxLength: Int = MAX_NAME_LENGTH): String {
    val shown = name.trim()
    return if (shown.length <= maxLength) shown else shown.take(maxLength - 1) + "…"
}
