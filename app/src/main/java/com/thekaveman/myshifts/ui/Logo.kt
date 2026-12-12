package com.thekaveman.myshifts.ui

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thekaveman.myshifts.R
import kotlinx.coroutines.launch
import kotlin.math.PI

/** Brand colors (our own red and navy). */
object Brand {
    val Red = Color(0xFFC62F3A)
    val RedOnDark = Color(0xFFE5525C)
    val Navy = Color(0xFF1B2F5E)
    val NavyLoad = Color(0xFF24427F)
    val FrameOnDark = Color(0xFFC9D3E6)
    val Wood = Color(0xFFA9784A)
}

data class LogoColors(
    val body: Color,
    val frame: Color,
    val wheel: Color,
    val load: Color,
    val loadText: Color,
    val wood: Color = Brand.Wood,
    /** Hub and spoke color, drawn only when the wheels are animated. */
    val hub: Color = body,
)

/** Logo width and height in grid units. Everything below is drawn on this grid. */
const val LOGO_W = 120f
const val LOGO_H = 52f

private val BarlowCondensed = FontFamily(Font(R.font.barlow_condensed_extrabold, FontWeight.ExtraBold))

/**
 * Title-bar logo: a forklift carrying two pallets, labelled PALLET and SHIFTS.
 * Uses the dark- or light-theme colors from the current surface.
 */
@Composable
fun PalletShiftsLogo(modifier: Modifier = Modifier, height: Dp = 48.dp) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val colors = remember(dark) {
        if (dark) LogoColors(Brand.RedOnDark, Brand.FrameOnDark, Brand.FrameOnDark, Brand.NavyLoad, Color.White)
        else LogoColors(Brand.Red, Brand.Navy, Brand.Navy, Brand.NavyLoad, Color.White)
    }
    val measurer = rememberTextMeasurer()
    val guard = remember { Path() }
    Canvas(
        modifier
            .height(height)
            .aspectRatio(LOGO_W / LOGO_H)
            .semantics { contentDescription = "Pallet Shifts" }
    ) {
        drawPalletShifts(size.height / LOGO_H, colors, measurer, guard)
    }
}

/**
 * Draws the logo with its top-left at the current origin, [s] pixels per grid unit.
 * [lift] raises the carriage, forks, pallets and loads by that many grid units.
 * [wheelDegrees], when set, draws hubs and spokes turned by that angle.
 */
fun DrawScope.drawPalletShifts(
    s: Float,
    c: LogoColors,
    measurer: TextMeasurer,
    guard: Path,
    lift: Float = 0f,
    wheelDegrees: Float? = null,
) {
    fun box(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 0f) =
        drawRoundRect(color, Offset(x * s, y * s), Size(w * s, h * s), CornerRadius(r * s))

    // Chassis: overhead guard, body, wheels, mast.
    guard.reset()
    guard.moveTo(10 * s, 29 * s); guard.lineTo(13 * s, 11 * s)
    guard.lineTo(28 * s, 11 * s); guard.lineTo(31 * s, 29 * s)
    drawPath(guard, c.frame, style = Stroke(width = 2.5f * s, join = StrokeJoin.Round))
    box(2f, 28f, 33f, 14f, c.body, 4f)
    for (cx in floatArrayOf(10f, 27f)) {
        val center = Offset(cx * s, 45 * s)
        drawCircle(c.wheel, 6 * s, center)
        if (wheelDegrees != null) {
            rotate(wheelDegrees, center) {
                drawRect(c.hub, Offset(center.x - 4.4f * s, center.y - 0.6f * s), Size(8.8f * s, 1.2f * s))
            }
            drawCircle(c.hub, 1.8f * s, center)
        }
    }
    box(37f, 1f, 3f, 50f, c.frame, 1f)

    // Everything the forks carry moves up together.
    translate(top = -lift * s) {
        box(41f, 14f, 2f, 34f, c.frame)
        box(42f, 46f, 76f, 2.5f, c.frame, 1.2f)
        box(45f, 43f, 72f, 3f, c.wood)
        box(45f, 41f, 72f, 2f, c.wood)
        box(46f, 24f, 70f, 17f, c.load, 2f)
        label("SHIFTS", 81.5f, 32.5f, s, c.loadText, measurer)
        box(45f, 21f, 72f, 3f, c.wood)
        box(46f, 4f, 70f, 17f, c.load, 2f)
        label("PALLET", 81.5f, 12.5f, s, c.loadText, measurer)
    }
}

/** Condensed caps centered on (cx, cy) in grid units. */
private fun DrawScope.label(text: String, cx: Float, cy: Float, s: Float, color: Color, measurer: TextMeasurer) {
    val layout = measurer.measure(
        text,
        TextStyle(
            fontFamily = BarlowCondensed,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (14f * s).toSp(),
            letterSpacing = (1f * s).toSp(),
            color = color,
        ),
    )
    drawText(layout, topLeft = Offset(cx * s - layout.size.width / 2f, cy * s - layout.size.height / 2f))
}

/**
 * The title-bar logo with an easter egg: tap it and the forklift lifts its load, drives off the right
 * edge, comes back in from the left and sets it down.
 */
@Composable
fun TappableLogo(modifier: Modifier = Modifier, height: Dp = 48.dp) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val colors = remember(dark) {
        if (dark) LogoColors(Brand.RedOnDark, Brand.FrameOnDark, Brand.FrameOnDark, Brand.NavyLoad, Color.White)
        else LogoColors(Brand.Red, Brand.Navy, Brand.Navy, Brand.NavyLoad, Color.White)
    }
    val measurer = rememberTextMeasurer()
    val guard = remember { Path() }
    val scope = rememberCoroutineScope()
    val lift = remember { Animatable(0f) }
    val drive = remember { Animatable(0f) } // pixels; resets to 0 after the lap
    var lapStart by remember { mutableFloatStateOf(0f) } // where it re-enters, so the wheels keep turning one way
    var driving by remember { mutableStateOf(false) }
    val screenWidth = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }

    Canvas(
        modifier
            .height(height)
            .aspectRatio(LOGO_W / LOGO_H)
            .semantics { contentDescription = "Pallet Shifts" }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (driving) return@clickable
                driving = true
                scope.launch {
                    try {
                        lift.animateTo(LIFT, tween(350, easing = FastOutSlowInEasing))
                        drive.animateTo(screenWidth, tween(900, easing = FastOutLinearInEasing))
                        lapStart = screenWidth
                        drive.snapTo(-screenWidth)
                        drive.animateTo(0f, tween(1000, easing = LinearOutSlowInEasing))
                        lapStart = 0f
                        lift.animateTo(0f, tween(350, easing = FastOutSlowInEasing))
                    } finally {
                        drive.snapTo(0f)
                        lift.snapTo(0f)
                        lapStart = 0f
                        driving = false
                    }
                }
            },
    ) {
        val s = size.height / LOGO_H
        val dx = drive.value
        // Distance covered: the first leg forward, then the second leg from the left edge.
        val travelled = if (lapStart != 0f) lapStart + (dx + lapStart) else dx
        val wheels = if (driving) travelled / (6f * s) * 180f / PI.toFloat() else null
        translate(left = dx) {
            drawPalletShifts(s, colors, measurer, guard, lift = lift.value, wheelDegrees = wheels)
        }
    }
}

private const val LIFT = 6f
