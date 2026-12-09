package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.ui.theme.SonaraCrimson
import com.example.ui.theme.SonaraCrimsonWarm
import com.example.ui.theme.SonaraDeepCyan
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraObsidian
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Volatile
private var cachedCrystalTextureBrush: ShaderBrush? = null

@Composable
fun SonaraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val textureBrush by produceState<ShaderBrush?>(initialValue = cachedCrystalTextureBrush, context) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                cachedCrystalTextureBrush ?: runCatching {
                    val opts = BitmapFactory.Options().apply {
                        inScaled = false
                        inSampleSize = 2
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeResource(context.resources, R.drawable.bg_crystal_texture, opts)?.let { bitmap ->
                        val shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                        ShaderBrush(shader).also { cachedCrystalTextureBrush = it }
                    }
                }.getOrNull()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SonaraObsidian)
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer()
                .drawWithCache {
                    val w = size.width
                    val h = size.height

                    val baseBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF070A10),
                            Color(0xFF05070B),
                            Color(0xFF080C12)
                        )
                    )

                    val leftGlowCenter = Offset(-w * 0.08f, h * 0.54f)
                    val leftGlowRadius = (w * 0.92f).coerceAtLeast(1f)
                    val leftGlowBrush = Brush.radialGradient(
                        colors = listOf(
                            SonaraCrimson.copy(alpha = 0.85f),
                            SonaraCrimsonWarm.copy(alpha = 0.45f),
                            Color.Transparent
                        ),
                        center = leftGlowCenter,
                        radius = leftGlowRadius
                    )

                    val lowerLeftCenter = Offset(w * 0.06f, h * 0.86f)
                    val lowerLeftRadius = (w * 0.72f).coerceAtLeast(1f)
                    val lowerLeftBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFD92B1C).copy(alpha = 0.60f),
                            Color.Transparent
                        ),
                        center = lowerLeftCenter,
                        radius = lowerLeftRadius
                    )

                    val rightGlowCenter = Offset(w * 1.08f, h * 0.52f)
                    val rightGlowRadius = (w * 0.95f).coerceAtLeast(1f)
                    val rightGlowBrush = Brush.radialGradient(
                        colors = listOf(
                            SonaraElectricBlue.copy(alpha = 0.80f),
                            SonaraDeepCyan.copy(alpha = 0.48f),
                            Color.Transparent
                        ),
                        center = rightGlowCenter,
                        radius = rightGlowRadius
                    )

                    val upperRightCenter = Offset(w * 0.88f, h * 0.16f)
                    val upperRightRadius = (w * 0.65f).coerceAtLeast(1f)
                    val upperRightBrush = Brush.radialGradient(
                        colors = listOf(
                            SonaraDeepCyan.copy(alpha = 0.52f),
                            Color.Transparent
                        ),
                        center = upperRightCenter,
                        radius = upperRightRadius
                    )

                    val vignetteBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x8A04060A),
                            Color.Transparent,
                            Color(0x6604060A)
                        )
                    )

                    val activeTextureBrush = textureBrush

                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        drawCircle(brush = leftGlowBrush, center = leftGlowCenter, radius = leftGlowRadius)
                        drawCircle(brush = lowerLeftBrush, center = lowerLeftCenter, radius = lowerLeftRadius)
                        drawCircle(brush = rightGlowBrush, center = rightGlowCenter, radius = rightGlowRadius)
                        drawCircle(brush = upperRightBrush, center = upperRightCenter, radius = upperRightRadius)
                        drawRect(brush = vignetteBrush)
                        if (activeTextureBrush != null) {
                            drawRect(brush = activeTextureBrush, alpha = 0.85f)
                        }
                    }
                }
        )

        content()
    }
}
