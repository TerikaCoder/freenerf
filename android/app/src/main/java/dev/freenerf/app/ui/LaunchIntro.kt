package dev.freenerf.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.freenerf.app.R
import kotlinx.coroutines.delay

@Composable
fun LaunchIntro(iconResource: Int, onFinished: () -> Unit) {
    var revealIcon by remember { mutableStateOf(false) }
    val reveal by animateFloatAsState(
        targetValue = if (revealIcon) 1f else 0f,
        animationSpec = tween(650),
        label = "launch-icon-reveal",
    )
    val rain = rememberInfiniteTransition(label = "launch-rain")
    val rainProgress by rain.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "launch-rain-progress",
    )

    LaunchedEffect(Unit) {
        delay(400)
        revealIcon = true
        delay(1_150)
        onFinished()
    }

    val background = MaterialTheme.colorScheme.surface
    val rainColor = MaterialTheme.colorScheme.primary
    val lightningColor = MaterialTheme.colorScheme.tertiary
    Box(
        Modifier
            .fillMaxSize()
            .background(background)
            .clickable(onClick = onFinished),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val dropHeight = 24.dp.toPx()
            val dropSpacing = 18.dp.toPx()
            for (index in 0 until 44) {
                val x = size.width * ((index * 47 % 101) / 100f)
                val phase = (rainProgress + index * 0.173f) % 1f
                val y = phase * (size.height + dropHeight) - dropHeight
                drawLine(
                    color = rainColor.copy(alpha = 0.12f + (index % 4) * 0.035f),
                    start = androidx.compose.ui.geometry.Offset(x, y),
                    end = androidx.compose.ui.geometry.Offset(x - dropSpacing * 0.32f, y + dropHeight),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }

            if (reveal < 0.9f) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val boltWidth = 46.dp.toPx()
                val boltHeight = 132.dp.toPx()
                val bolt = Path().apply {
                    moveTo(centerX + boltWidth * 0.12f, centerY - boltHeight)
                    lineTo(centerX - boltWidth * 0.48f, centerY - boltHeight * 0.18f)
                    lineTo(centerX - boltWidth * 0.04f, centerY - boltHeight * 0.18f)
                    lineTo(centerX - boltWidth * 0.2f, centerY + boltHeight * 0.55f)
                    lineTo(centerX + boltWidth * 0.52f, centerY - boltHeight * 0.34f)
                    lineTo(centerX + boltWidth * 0.12f, centerY - boltHeight * 0.34f)
                    close()
                }
                drawPath(
                    path = bolt,
                    color = lightningColor.copy(alpha = 1f - reveal),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(iconResource),
                contentDescription = "FreeNerf lightning app icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        alpha = reveal
                        val scale = 0.62f + reveal * 0.38f
                        scaleX = scale
                        scaleY = scale
                    },
            )
            Text(
                "FreeNerf",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.graphicsLayer { alpha = reveal },
            )
        }
    }
}

