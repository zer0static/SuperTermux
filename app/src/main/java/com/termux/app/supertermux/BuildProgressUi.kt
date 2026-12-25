package com.termux.app.supertermux

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BuildProgressView(
    progress: Float,
    prefs: ProgressPrefs,
    modifier: Modifier = Modifier,
) {
    val p = progress.coerceIn(0f, 1f)
    val track = prefs.color.copy(alpha = 0.22f)
    val stroke = with(LocalDensity.current) {
        Stroke(width = prefs.thicknessDp.dp.toPx(), cap = StrokeCap.Round)
    }
    when (prefs.style) {
        ProgressStyle.Bar -> LinearProgressIndicator(
            progress = { p },
            modifier = modifier,
            color = prefs.color,
            trackColor = track,
            strokeCap = StrokeCap.Round,
        )
        ProgressStyle.WavyBar -> LinearWavyProgressIndicator(
            progress = { p },
            modifier = modifier,
            color = prefs.color,
            trackColor = track,
            stroke = stroke,
            trackStroke = stroke,
            amplitude = { 1f },
            waveSpeed = if (prefs.animateWave) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
        )
        ProgressStyle.Ring -> CircularProgressIndicator(
            progress = { p },
            modifier = modifier.size(96.dp),
            color = prefs.color,
            strokeWidth = prefs.thicknessDp.dp,
            trackColor = track,
            strokeCap = StrokeCap.Round,
        )
        ProgressStyle.WavyRing -> CircularWavyProgressIndicator(
            progress = { p },
            modifier = modifier,
            color = prefs.color,
            trackColor = track,
            stroke = stroke,
            trackStroke = stroke,
            amplitude = { 1f },
            waveSpeed = if (prefs.animateWave) WavyProgressIndicatorDefaults.CircularWavelength else 0.dp,
        )
    }
}
