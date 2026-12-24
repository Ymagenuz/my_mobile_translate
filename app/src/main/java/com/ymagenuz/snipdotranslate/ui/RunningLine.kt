package com.ymagenuz.snipdotranslate.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos

// As on the desktop: how long the line takes from one end to the other, and its share of the width.
internal const val SWEEP_MS = 1800
private const val LINE_SHARE = 0.28f
private const val FADE_IN_MS = 200

// Slower, so the eye catches that the translation is complete.
private const val FADE_OUT_MS = 400

/** How far along the line is [elapsedMs] after it started, from 0 to 1 and back, slowing into each end. */
internal fun sweepPlace(elapsedMs: Long): Float = ((1 - cos(PI * elapsedMs / SWEEP_MS)) / 2).toFloat()

/**
 * A thin line that sweeps to and fro while a translation is [running]. Put where it stays in
 * view, it tells that more is coming however far the text has been scrolled. It keeps its
 * strip of space when it isn't showing, so nothing moves as it fades in and out.
 */
@Composable
fun RunningLine(running: Boolean, modifier: Modifier = Modifier) {
    val strength = animateFloatAsState(
        targetValue = if (running) 1f else 0f,
        animationSpec = tween(if (running) FADE_IN_MS else FADE_OUT_MS),
        label = "running line",
    )
    // It moves on while it fades out.
    val shown by remember { derivedStateOf { strength.value > 0f } }
    // With Android's "Remove animations" it's a still line across the whole width instead.
    val moves = ValueAnimator.areAnimatorsEnabled()
    var place by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shown, moves) {
        if (!shown || !moves) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) place = sweepPlace(withFrameMillis { it } - start)
    }

    val rule = MaterialTheme.colorScheme.tertiaryContainer
    val line = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.fillMaxWidth().height(2.dp)) {
        val alpha = strength.value
        if (alpha == 0f) return@Canvas
        val length = if (moves) size.width * LINE_SHARE else size.width
        val left = if (moves) (size.width - length) * place else 0f
        drawRect(rule, alpha = alpha)
        drawRoundRect(line, Offset(left, 0f), Size(length, size.height), CornerRadius(size.height / 2), alpha = alpha)
    }
}
