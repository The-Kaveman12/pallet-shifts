package com.thekaveman.myshifts.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.delay
import kotlin.math.PI

/** The launcher icon's colors: white forklift, navy body and loads, on brand red. */
private val IntroColors = LogoColors(
    body = Brand.NavyLoad,
    frame = Color.White,
    wheel = Color.White,
    load = Brand.NavyLoad,
    loadText = Color.White,
    hub = Brand.NavyLoad,
)

/** How far the forks lift, in logo grid units. */
private const val LIFT = 7f

/**
 * Cold-start intro: the forklift drives in from the left (wheels turning with the distance),
 * lifts the PALLET / SHIFTS loads, then the red screen fades to reveal the app underneath.
 * About 1.5 s. Calls [onFinished] when it's fully faded. With system animations off it ends at once.
 */
@Composable
fun IntroAnimation(onFinished: () -> Unit) {
    val drive = remember { Animatable(0f) } // 0 = off screen left, 1 = centered
    val lift = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val measurer = rememberTextMeasurer()
    val guard = remember { Path() }

    LaunchedEffect(Unit) {
        drive.animateTo(1f, tween(durationMillis = 700, easing = FastOutSlowInEasing))
        lift.animateTo(
            LIFT,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        )
        delay(150)
        fade.animateTo(0f, tween(durationMillis = 320, easing = LinearEasing))
        onFinished()
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .alpha(fade.value)
            .semantics { contentDescription = "Pallet Shifts" }
    ) {
        drawRect(Brand.Red)
        // Logo about 70% of the narrower side, centered (allowing for the lift above it).
        val s = minOf(size.width * 0.7f / LOGO_W, size.height * 0.5f / LOGO_H)
        val logoW = LOGO_W * s
        val restX = (size.width - logoW) / 2f
        val startX = -logoW - 16f
        val x = startX + (restX - startX) * drive.value
        // Center the logo plus the room the loads lift into above it.
        val y = (size.height - LOGO_H * s) / 2f + LIFT * s / 2f
        // Rolling without slipping: angle = distance / radius (wheel radius is 6 units).
        val travelled = x - startX
        val wheelDegrees = (travelled / (6f * s) * 180f / PI.toFloat())
        translate(left = x, top = y) {
            drawPalletShifts(s, IntroColors, measurer, guard, lift = lift.value, wheelDegrees = wheelDegrees)
        }
    }
}
