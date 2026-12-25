package com.cleanspace.app.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What lies behind a glass bar: [glassSource] records it, [glass] shows it blurred. */
class GlassBackdrop(internal val layer: GraphicsLayer) {
    internal var position by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** Height of a glass bar lying over the current screen. Lists add it at their end so nothing stays hidden. */
val LocalGlassBarHeight = compositionLocalOf<Dp> { 0.dp }

/** Marks the content that shines through. The glass itself must not be inside it. */
fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier = this
    .onGloballyPositioned { backdrop.position = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/** Frosted glass over [backdrop]. Android 11 cannot blur, so there the surface is simply solid. */
@Composable
fun Modifier.glass(backdrop: GlassBackdrop, shape: Shape): Modifier {
    val blurred = rememberGraphicsLayer()
    val base = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    var position by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { position = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            var canBlur = false
            drawIntoCanvas { canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.nativeCanvas.isHardwareAccelerated }
            // Covers the sharp content below; the blurred copy goes on top.
            drawRect(base)
            if (canBlur) {
                val radius = 24.dp.toPx()
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                val shift = backdrop.position - position
                blurred.record { translate(shift.x, shift.y) { drawLayer(backdrop.layer) } }
                drawLayer(blurred)
            }
            // Dark enough that labels stay readable over bright photos.
            val alpha = if (canBlur) 0.58f else 1f
            drawRect(Brush.linearGradient(listOf(Color(0xFF35599B).copy(alpha = alpha), surface.copy(alpha = alpha), Color(0xFF1D4470).copy(alpha = alpha))))
        }
        .border(1.dp, glassEdge, shape)
}

/** Light catches the upper edge of glass. */
private val glassEdge = Brush.verticalGradient(listOf(Color(0xFFD6ECFF).copy(alpha = 0.42f), Color(0xFFBFD9FF).copy(alpha = 0.14f)))

/** Round controls on top of photos and videos. A playing video cannot be blurred, so these are only translucent. */
val MediaGlassColor = Color(0xFF0A1230).copy(alpha = 0.58f)
val MediaGlassBorder = BorderStroke(1.dp, glassEdge)
