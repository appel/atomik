package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.R
import com.example.ui.theme.LocalSwissClockColors

/**
 * Swiss Railway (SBB / Mondaine) inspired high-precision analog clock face.
 *
 * Features a clean brushed bezel, 60 stark rectangular baton indices (12 bold hour markers and
 * 48 minute ticks), broad counterweighted hour and minute hands, and the signature vermilion-red
 * sweeping second hand with a circular lollipop paddle.
 */
@Composable
fun SwissAnalogClock(
    snapshot: FormattedClockSnapshot,
    modifier: Modifier = Modifier
) {
    val swissColors = LocalSwissClockColors.current
    val spokenTime = buildString {
        append("${snapshot.hours}:${snapshot.minutes}:${snapshot.seconds}")
        if (snapshot.amPm != null) {
            append(" ${snapshot.amPm}")
        }
    }
    val accessibilityLabel = stringResource(R.string.content_desc_analog_clock, spokenTime)

    val hourPath = remember { Path() }
    val minutePath = remember { Path() }
    val secondShaftPath = remember { Path() }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = accessibilityLabel }
            .testTag("swiss_analog_clock_face")
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // 1. Outer metallic case bezel
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(swissColors.bezelTop, swissColors.bezelBottom),
                start = Offset(center.x - radius, center.y - radius),
                end = Offset(center.x + radius, center.y + radius)
            ),
            radius = radius,
            center = center
        )

        // 2. Recessed dark inner collar gasket (matches authentic station clock housing)
        val innerRimRadius = radius * 0.955f
        drawCircle(
            color = swissColors.bezelInnerRim,
            radius = innerRimRadius,
            center = center
        )

        // 3. Matte dial face with subtle inner depth gradient
        val dialRadius = radius * 0.922f
        drawCircle(
            color = swissColors.dialFace,
            radius = dialRadius,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Transparent,
                    swissColors.handShadow.copy(alpha = swissColors.handShadow.alpha * 0.55f)
                ),
                center = center,
                radius = dialRadius
            ),
            radius = dialRadius,
            center = center
        )

        // 4. 60 perimeter rectangular indices (12 bold hour batons + 48 minute ticks)
        val outerTickRadius = dialRadius * 0.945f
        val hourTickLength = dialRadius * 0.228f
        val hourTickWidth = dialRadius * 0.068f
        val minuteTickLength = dialRadius * 0.072f
        val minuteTickWidth = dialRadius * 0.025f

        for (i in 0 until 60) {
            val isHour = i % 5 == 0
            val tickWidth = if (isHour) hourTickWidth else minuteTickWidth
            val tickLength = if (isHour) hourTickLength else minuteTickLength

            rotate(degrees = i * 6f, pivot = center) {
                drawRect(
                    color = swissColors.indexAndHands,
                    topLeft = Offset(
                        x = center.x - tickWidth / 2f,
                        y = center.y - outerTickRadius
                    ),
                    size = Size(width = tickWidth, height = tickLength)
                )
            }
        }

        val shadowOffset = Offset(dialRadius * 0.014f, dialRadius * 0.022f)

        // 5. Hour hand (broad, subtly tapered baton with tail counterweight)
        drawTaperedBatonHand(
            path = hourPath,
            center = center,
            angleDegrees = snapshot.hourAngleDegrees,
            tipLength = dialRadius * 0.585f,
            tailLength = dialRadius * 0.235f,
            tipWidth = dialRadius * 0.072f,
            tailWidth = dialRadius * 0.094f,
            color = swissColors.indexAndHands,
            shadowColor = swissColors.handShadow,
            shadowOffset = shadowOffset
        )

        // 6. Minute hand (long bold baton reaching into minute tick ring)
        drawTaperedBatonHand(
            path = minutePath,
            center = center,
            angleDegrees = snapshot.minuteAngleDegrees,
            tipLength = dialRadius * 0.862f,
            tailLength = dialRadius * 0.235f,
            tipWidth = dialRadius * 0.052f,
            tailWidth = dialRadius * 0.070f,
            color = swissColors.indexAndHands,
            shadowColor = swissColors.handShadow,
            shadowOffset = shadowOffset
        )

        // 7. Signature Swiss Railway vermilion-red lollipop second hand
        drawSwissSecondHand(
            path = secondShaftPath,
            center = center,
            angleDegrees = snapshot.secondAngleDegrees,
            dialRadius = dialRadius,
            redColor = swissColors.secondHandRed,
            centerPinColor = swissColors.centerPin,
            shadowColor = swissColors.handShadow,
            shadowOffset = Offset(dialRadius * 0.018f, dialRadius * 0.028f)
        )

        // Subtle outer rim crispness stroke
        drawCircle(
            color = swissColors.bezelInnerRim.copy(alpha = 0.28f),
            radius = radius - 0.5f,
            center = center,
            style = Stroke(width = 1f)
        )
    }
}

private fun DrawScope.drawTaperedBatonHand(
    path: Path,
    center: Offset,
    angleDegrees: Float,
    tipLength: Float,
    tailLength: Float,
    tipWidth: Float,
    tailWidth: Float,
    color: Color,
    shadowColor: Color,
    shadowOffset: Offset
) {
    path.reset()
    path.moveTo(center.x - tipWidth / 2f, center.y - tipLength)
    path.lineTo(center.x + tipWidth / 2f, center.y - tipLength)
    path.lineTo(center.x + tailWidth / 2f, center.y + tailLength)
    path.lineTo(center.x - tailWidth / 2f, center.y + tailLength)
    path.close()

    // Soft cast shadow on dial (zero allocations per frame)
    translate(
        left = shadowOffset.x,
        top = shadowOffset.y
    ) {
        rotate(degrees = angleDegrees, pivot = center) {
            drawPath(path = path, color = shadowColor)
        }
    }

    rotate(degrees = angleDegrees, pivot = center) {
        drawPath(path = path, color = color)
    }
}

private fun DrawScope.drawSwissSecondHand(
    path: Path,
    center: Offset,
    angleDegrees: Float,
    dialRadius: Float,
    redColor: Color,
    centerPinColor: Color,
    shadowColor: Color,
    shadowOffset: Offset
) {
    val tipLength = dialRadius * 0.875f
    val tailLength = dialRadius * 0.275f
    val tipWidth = dialRadius * 0.015f
    val tailWidth = dialRadius * 0.028f

    path.reset()
    path.moveTo(center.x - tipWidth / 2f, center.y - tipLength)
    path.lineTo(center.x + tipWidth / 2f, center.y - tipLength)
    path.lineTo(center.x + tailWidth / 2f, center.y + tailLength)
    path.lineTo(center.x - tailWidth / 2f, center.y + tailLength)
    path.close()

    // Cast shadow for second needle
    translate(
        left = shadowOffset.x,
        top = shadowOffset.y
    ) {
        rotate(degrees = angleDegrees, pivot = center) {
            drawPath(path = path, color = shadowColor)
        }
    }

    // Crisp tapered red second needle
    rotate(degrees = angleDegrees, pivot = center) {
        drawPath(path = path, color = redColor)
    }

    // Center pivot hub cap
    drawCircle(
        color = redColor,
        radius = dialRadius * 0.032f,
        center = center
    )
    drawCircle(
        color = centerPinColor,
        radius = dialRadius * 0.012f,
        center = center
    )
}
