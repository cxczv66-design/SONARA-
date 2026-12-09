package com.example.ui.components

import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.ui.theme.SonaraCrimson
import com.example.ui.theme.SonaraCrimsonWarm
import com.example.ui.theme.SonaraDeepCyan
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraObsidian

@Composable
fun SonaraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val textureBrush = remember(context) {
        val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.bg_crystal_texture)
        if (bitmap != null) {
            val shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            ShaderBrush(shader)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SonaraObsidian)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Base obsidian vertical gradient
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070A10),
                        Color(0xFF05070B),
                        Color(0xFF080C12)
                    )
                )
            )

            // Left fiery red-orange ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SonaraCrimson.copy(alpha = 0.85f),
                        SonaraCrimsonWarm.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(-w * 0.08f, h * 0.54f),
                    radius = w * 0.92f
                ),
                center = Offset(-w * 0.08f, h * 0.54f),
                radius = w * 0.92f
            )

            // Lower-left secondary crimson bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFD92B1C).copy(alpha = 0.60f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.06f, h * 0.86f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.06f, h * 0.86f),
                radius = w * 0.72f
            )

            // Right electric cyan-blue ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SonaraElectricBlue.copy(alpha = 0.80f),
                        SonaraDeepCyan.copy(alpha = 0.48f),
                        Color.Transparent
                    ),
                    center = Offset(w * 1.08f, h * 0.52f),
                    radius = w * 0.95f
                ),
                center = Offset(w * 1.08f, h * 0.52f),
                radius = w * 0.95f
            )

            // Upper-right cool cyan tint
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SonaraDeepCyan.copy(alpha = 0.52f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.88f, h * 0.16f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.88f, h * 0.16f),
                radius = w * 0.65f
            )

            // Subtle dark vignette at top edge for status bar legibility
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x8A04060A),
                        Color.Transparent,
                        Color(0x6604060A)
                    )
                )
            )

            // Frosted crystal texture overlay
            if (textureBrush != null) {
                drawRect(
                    brush = textureBrush,
                    alpha = 0.85f
                )
            }
        }

        content()
    }
}
