package gui.background

import tools.aqua.bgw.animation.Animation
import tools.aqua.bgw.animation.FadeAnimation
import tools.aqua.bgw.animation.MovementAnimation
import tools.aqua.bgw.animation.ParallelAnimation
import tools.aqua.bgw.animation.RotationAnimation
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.AnimationInterpolation
import tools.aqua.bgw.core.Scene
import tools.aqua.bgw.visual.ImageVisual

/**
 * The small animations of the jungle behind the board.
 *
 * Every animated thing is its own picture on top of the background picture.
 * All these pictures are in the folder background in the resources.
 * The pictures are labels and not tokens, so they are never mistaken for game pieces like the player figures.
 * BGW draws the whole scene again every time an animation ends, and while it draws, all other animations stop
 * for a moment. So all pictures move in one shared rhythm: everything moves forward at the same time and then
 * back at the same time. The scene is only drawn again at the turning point, where every picture stands still anyway.
 * The pictures are only decoration and have no effect on the game.
 *
 * @property scene The scene that plays the animations, the game scene or the end scene.
 */
class BackgroundAnimations(private val scene: Scene<*>) {

    /** Light rays that shine through the trees, they get a bit brighter and darker. */
    private val lightRays = picture("light_rays.png", 0, 0, 1920, 1080, opacity = RAYS_LOW)

    /** A second layer of the same light rays, so they stay well visible on the bright background. */
    private val moreLightRays = picture("light_rays.png", 0, 0, 1920, 1080, opacity = RAYS_LOW)

    /** Fog that drifts slowly along the bottom of the screen. */
    private val fog = picture("fog.png", -300, 800, 2400, 300)

    /** Soft glow around the sun above the temple. */
    private val sunGlow = picture("sun_glow.png", 1625, 118, 240, 240, opacity = GLOW_LOW)

    /** A second layer of the glow around the sun, so the sun shines stronger. */
    private val moreSunGlow = picture("sun_glow.png", 1625, 118, 240, 240, opacity = GLOW_LOW)

    /** Bright sparkle in the middle of the sun, it does not move. */
    private val sunGlint = picture("sun_glint.png", 1625, 118, 240, 240, opacity = 0.8)

    /** Light that glides up and down the stairs of the temple. */
    private val stairGlow = picture("temple_stair_glow.png", 1686, 580, 120, 90, opacity = 0.6)

    /** Light in the door of the temple, it shines when the stair light is at the top. */
    private val doorGlow = picture("temple_door_glow.png", 1690, 309, 110, 120, opacity = DOOR_LOW)

    /** The monkey that swings on its vine. */
    private val monkey = picture("monkey.png", -124, 172, 400, 400).apply { rotation = -5.0 }

    /** The head of the toucan, it nods slowly. */
    private val toucanHead = picture("toucan_head.png", 88, 108, 180, 180).apply { rotation = -4.0 }

    /** The tail of the cat on the branch. */
    private val catTail = picture("cat_tail.png", 49, 522, 140, 140).apply { rotation = -12.0 }

    /** Three butterflies that fly slowly back and forth near the board. */
    private val butterflies = listOf(
        picture("butterfly_blue.png", 834, 587, 52, 52),
        picture("butterfly_orange.png", 1199, 877, 52, 52),
        picture("butterfly_pink.png", 1304, 733, 52, 52)
    )

    /**
     * Fireflies that glow and fade, half of them get brighter while the other half gets darker.
     * Each one also drifts slowly a little way in its own direction and back.
     */
    private val fireflies = listOf(
        74 to 264, 204 to 434, 54 to 604, 124 to 864, 1604 to 724,
        1764 to 654, 1834 to 924, 784 to 664, 1014 to 24, 524 to 4
    ).mapIndexed { index, (x, y) ->
        picture("firefly.png", x, y, 72, 72, opacity = if (index % 2 == 0) DIM else BRIGHT)
    }

    /** A leaf that floats in the air on the left side. */
    private val leaf = picture("falling_leaf.png", 240, 300, 60, 60)

    /** All pictures in the order they are drawn, the first one is the lowest. */
    val pictures: List<Label> =
        listOf(lightRays, moreLightRays, fog, sunGlow, moreSunGlow, sunGlint, stairGlow, doorGlow) +
            listOf(monkey, toucanHead, catTail) +
            butterflies + fireflies + leaf

    /** True as soon as the animations run, so they are never started twice. */
    private var started = false

    /** True if the next half moves everything forward, false if it moves everything back. */
    private var forward = true

    /**
     * Starts the animations. Calling it again does nothing.
     */
    fun start() {
        if (started) return
        started = true
        playNextHalf()
    }

    /**
     * Moves all pictures forward or back at the same time, and starts the other half when this one is done.
     * A new animation is made every time, because a finished animation can not be played again.
     */
    private fun playNextHalf() {
        val way = if (forward) 1 else -1
        forward = !forward

        val parts = mutableListOf(
            fade(lightRays, RAYS_LOW, 1.0, way),
            fade(moreLightRays, RAYS_LOW, 1.0, way),
            move(fog, 120 * way, 0),
            fade(sunGlow, GLOW_LOW, 1.0, way),
            fade(moreSunGlow, GLOW_LOW, 1.0, way),
            move(stairGlow, 0, -235 * way),
            fade(doorGlow, DOOR_LOW, DOOR_HIGH, way),
            turn(monkey, 10.0 * way),
            turn(toucanHead, 8.0 * way),
            turn(catTail, 24.0 * way),
            move(leaf, 30 * way, 20 * way)
        )
        for ((index, butterfly) in butterflies.withIndex()) {
            val side = if (index % 2 == 0) 1 else -1
            parts += move(butterfly, 24 * side * way, -14 * way)
        }
        for ((index, firefly) in fireflies.withIndex()) {
            parts += fade(firefly, DIM, BRIGHT, if (index % 2 == 0) way else -way)
            val (driftX, driftY) = FIREFLY_DRIFT[index]
            parts += move(firefly, driftX * way, driftY * way)
        }

        val half = ParallelAnimation(parts)
        half.onFinished = { playNextHalf() }
        scene.playAnimation(half)
    }

    /** Fades [view] from [low] to [high] if [way] is 1, and back from [high] to [low] if [way] is -1. */
    private fun fade(view: Label, low: Double, high: Double, way: Int): Animation =
        if (way > 0) {
            FadeAnimation(view, low, high, HALF_ROUND, AnimationInterpolation.SMOOTH, true)
        } else {
            FadeAnimation(view, high, low, HALF_ROUND, AnimationInterpolation.SMOOTH, true)
        }

    /** Moves [view] by [byX] and [byY]. */
    private fun move(view: Label, byX: Int, byY: Int): Animation =
        MovementAnimation(view, byX, byY, HALF_ROUND, AnimationInterpolation.SMOOTH, true)

    /** Turns [view] by [angle] degrees. */
    private fun turn(view: Label, angle: Double): Animation =
        RotationAnimation(view, angle, HALF_ROUND, AnimationInterpolation.SMOOTH, true)

    /**
     * Makes one picture of the decoration.
     *
     * @param file The picture file in the background folder of the resources.
     * @param posX The left side of the picture.
     * @param posY The top side of the picture.
     * @param width The width of the picture.
     * @param height The height of the picture.
     * @param opacity How visible the picture is at the start, 1 means fully visible.
     *
     * @return The picture as a label that can be animated.
     */
    private fun picture(
        file: String, posX: Int, posY: Int, width: Int, height: Int, opacity: Double = 1.0
    ): Label = Label(
        posX = posX,
        posY = posY,
        width = width,
        height = height,
        visual = ImageVisual(FOLDER + file)
    ).apply { this.opacity = opacity }

    /** Folder of the pictures, the length of one half round in milliseconds and the brightness of the lights. */
    private companion object {
        const val FOLDER = "background/"
        const val HALF_ROUND = 6000
        const val DIM = 0.3
        const val BRIGHT = 1.0
        const val RAYS_LOW = 0.6
        const val GLOW_LOW = 0.7
        const val DOOR_LOW = 0.3
        const val DOOR_HIGH = 0.9

        /** How far each firefly drifts in one half round, in the same order as the fireflies. */
        val FIREFLY_DRIFT = listOf(
            30 to -20, -25 to 15, 20 to -25, -35 to 10, 25 to -15,
            -20 to 20, 35 to -10, -30 to 25, 20 to -20, -25 to 15
        )
    }
}
