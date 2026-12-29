package com.stash.app.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Shared 4dp-based spacing scale used across screens and components. */
object StashSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 40.dp
}

/** Shared corner radii so cards, media, inputs and sheets feel like one system. */
object StashRadius {
    val small = 12.dp
    val input = 16.dp
    val media = 18.dp
    val card = 22.dp
    val large = 24.dp
    val sheet = 28.dp
    val pill = 50.dp
}

val StashShapes = Shapes(
    extraSmall = RoundedCornerShape(StashRadius.small),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(StashRadius.media),
    large = RoundedCornerShape(StashRadius.card),
    extraLarge = RoundedCornerShape(StashRadius.sheet),
)

/** Short, light motion tokens shared by the app. */
object StashMotion {
    const val FAST = 150
    const val STANDARD = 220
    const val SLOW = 320

    fun <T> fastSpec(): TweenSpec<T> = tween(durationMillis = FAST, easing = FastOutSlowInEasing)
    fun <T> standardSpec(): TweenSpec<T> = tween(durationMillis = STANDARD, easing = FastOutSlowInEasing)
    fun <T> slowSpec(): TweenSpec<T> = tween(durationMillis = SLOW, easing = FastOutSlowInEasing)

    val pressSpring: SpringSpec<Float> = spring(dampingRatio = 0.72f, stiffness = 520f)
    val gentleSpring: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 300f)
}

/** Crisp low-opacity card edge instead of heavy shadows. */
val ColorScheme.cardBorder: BorderStroke
    get() = BorderStroke(1.dp, outline.copy(alpha = 0.50f))

val ColorScheme.subtleBorder: BorderStroke
    get() = BorderStroke(1.dp, outline.copy(alpha = 0.32f))

/** Lightweight press feedback for clickable surfaces. */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = StashMotion.pressSpring,
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
