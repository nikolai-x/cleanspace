package com.cleanspace.app.ui.components

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Night sky behind every screen: deep blue with a soft glow at the top and bottom. */
@Composable
fun CalmBackdrop(modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.background
    Box(
        modifier.fillMaxSize().drawWithCache {
            val sky = Brush.verticalGradient(0f to Color(0xFF16275A), 0.38f to Color(0xFF0E1A40), 0.85f to base)
            val top = Brush.radialGradient(
                listOf(Color(0xFF2E9BD6).copy(alpha = 0.26f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.04f), radius = size.width * 0.9f
            )
            val bottom = Brush.radialGradient(
                listOf(Color(0xFF1FB6A6).copy(alpha = 0.14f), Color.Transparent),
                center = Offset(size.width * 0.2f, size.height), radius = size.width * 0.9f
            )
            onDrawBehind {
                drawRect(sky)
                drawRect(top)
                drawRect(bottom)
            }
        }
    )
}

/** Stars as fractions of width and height, with a size in dp. None behind the page title. */
private val stars = listOf(
    Triple(0.05f, 0.05f, 1f), Triple(0.27f, 0.04f, 1.2f), Triple(0.52f, 0.07f, 1f), Triple(0.57f, 0.27f, 1.2f),
    Triple(0.62f, 0.13f, 0.8f), Triple(0.68f, 0.05f, 1.3f), Triple(0.82f, 0.04f, 0.9f), Triple(0.97f, 0.08f, 1.1f),
    Triple(0.55f, 0.40f, 0.7f), Triple(0.98f, 0.42f, 0.8f)
)

/** Ridges from far to near: height of each point as a fraction of the picture. */
private val ridges = listOf(
    listOf(0.60f, 0.52f, 0.57f, 0.46f, 0.55f, 0.49f, 0.58f, 0.50f, 0.56f) to Color(0xFF2C5C97),
    listOf(0.62f, 0.66f, 0.58f, 0.65f, 0.60f, 0.68f, 0.59f, 0.64f, 0.57f) to Color(0xFF1C3F78),
    listOf(0.70f, 0.74f, 0.71f, 0.77f, 0.72f, 0.75f, 0.70f, 0.75f, 0.72f) to Color(0xFF12295A)
)

/** Mountains before sunrise, fading out into the backdrop. */
@Composable
fun DawnScenery(modifier: Modifier = Modifier, height: Dp = 190.dp) {
    Box(
        modifier.fillMaxWidth().height(height).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val w = size.width
            val h = size.height
            val sky = Brush.verticalGradient(
                0f to Color(0xFF132255), 0.30f to Color(0xFF1F4C8F), 0.46f to Color(0xFF3F8DB4), 0.58f to Color(0xFFF2B48A),
                endY = h
            )
            val sun = Brush.radialGradient(
                listOf(Color(0xFFFFE3B8).copy(alpha = 0.95f), Color(0xFFFFB98A).copy(alpha = 0.45f), Color.Transparent),
                center = Offset(w * 0.62f, h * 0.56f), radius = w * 0.30f
            )
            val paths = ridges.map { (points, color) ->
                val step = w / (points.size - 1)
                val path = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * points[0])
                    for (i in 1 until points.size) {
                        val x0 = step * (i - 1)
                        val x1 = step * i
                        cubicTo(x0 + step * 0.45f, h * points[i - 1], x1 - step * 0.45f, h * points[i], x1, h * points[i])
                    }
                    lineTo(w, h)
                    close()
                }
                path to Brush.verticalGradient(listOf(color, Color(0xFF0F1D46)), startY = h * 0.46f, endY = h)
            }
            val fade = Brush.verticalGradient(0.66f to Color.Black, 1f to Color.Transparent, endY = h)
            onDrawBehind {
                drawRect(sky)
                stars.forEach { (x, y, r) -> drawCircle(Color.White.copy(alpha = 0.75f), r.dp.toPx(), Offset(w * x, h * y)) }
                drawRect(sun)
                paths.forEach { (path, brush) -> drawPath(path, brush) }
                drawRect(fade, blendMode = BlendMode.DstIn)
            }
        }
    )
}

/** A glass ball filled like water: how full the phone is. The mint layer on top is what could be freed. */
@Composable
fun StorageOrb(usedFraction: Float, reclaimableFraction: Float, modifier: Modifier = Modifier, diameter: Dp = 124.dp) {
    val used = usedFraction.coerceIn(0f, 1f)
    val freeable = if (reclaimableFraction > 0f) reclaimableFraction.coerceIn(0.07f, 1f).coerceAtMost(used) else 0f
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2 * 0.9f
            drawCircle(
                Brush.radialGradient(0.8f to Color(0xFF38C6F4).copy(alpha = 0.42f), 1f to Color.Transparent, center = center, radius = size.minDimension / 2 * 1.08f),
                radius = size.minDimension / 2 * 1.08f, center = center
            )
            val ball = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
            // Even a full phone keeps a little air, so the surface of the water stays visible.
            fun levelY(fraction: Float) = center.y + r - 2 * r * (fraction * 0.94f)
            fun wave(y: Float, phase: Double) = Path().apply {
                val left = center.x - r
                moveTo(left, center.y + r)
                lineTo(left, y)
                for (i in 0..40) {
                    val t = i / 40f
                    lineTo(left + 2 * r * t, y + (sin(t * 2 * PI + phase) * r * 0.05f).toFloat())
                }
                lineTo(center.x + r, center.y + r)
                close()
            }
            clipPath(ball) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1B2F66), Color(0xFF0B1536))))
                if (freeable > 0f) {
                    drawPath(wave(levelY(used), 0.6), Brush.verticalGradient(listOf(Color(0xFF9BF6CF), Color(0xFF35CFA0))))
                }
                drawPath(
                    wave(levelY(used - freeable), 2.2),
                    Brush.verticalGradient(listOf(Color(0xFF2FA9E8), Color(0xFF1D5FD6), Color(0xFF152F8C)), startY = levelY(used), endY = center.y + r)
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.38f), Color.Transparent),
                        center = Offset(center.x - r * 0.42f, center.y - r * 0.52f), radius = r * 0.62f
                    )
                )
                drawRect(
                    Brush.radialGradient(0.72f to Color.Transparent, 1f to Color(0xFF061030).copy(alpha = 0.55f), center = center, radius = r)
                )
            }
            drawCircle(
                Brush.verticalGradient(listOf(Color(0xFFD4F4FF), Color(0xFF49A8E6).copy(alpha = 0.5f))),
                radius = r, center = center, style = Stroke(2.dp.toPx())
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("${Math.round(used * 100)}%", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Text("full", style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}
