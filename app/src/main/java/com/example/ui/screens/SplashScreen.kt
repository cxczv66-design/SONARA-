package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.ui.components.SonaraLogoEmblem
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraTextPrimary
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val latestOnFinished by rememberUpdatedState(onFinished)
    var isAnimatingDots by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(1500L)
        isAnimatingDots = false
        latestOnFinished()
    }

    val context = LocalContext.current
    val splashImageRequest = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.art_splash_listener)
            .size(560, 660)
            .precision(Precision.INEXACT)
            .crossfade(140)
            .build()
    }

    val dotOffsets = if (isAnimatingDots) {
        val transition = rememberInfiniteTransition(label = "splash_dots")
        List(4) { idx ->
            transition.animateFloat(
                initialValue = 0f,
                targetValue = -14f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 520,
                        delayMillis = idx * 120,
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_$idx"
            ).value
        }
    } else {
        List(4) { 0f }
    }

    val dotCoreBrush = remember {
        Brush.radialGradient(colors = listOf(SonaraCyanGlow, SonaraElectricBlue))
    }
    val dotHaloBrush = remember {
        Brush.radialGradient(
            colors = listOf(SonaraElectricBlue.copy(alpha = 0.55f), Color.Transparent)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Blurred headphone listener silhouette decoded asynchronously off the main thread
        AsyncImage(
            model = splashImageRequest,
            contentDescription = stringResource(R.string.cd_splash_listener),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.92f)
                .height(410.dp)
                .padding(bottom = 24.dp)
                .alpha(0.92f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(64.dp))

            SonaraLogoEmblem(
                size = 168.dp,
                glowIntensity = 1.2f
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.brand_sonara),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 34.sp,
                    letterSpacing = 9.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = SonaraTextPrimary
            )

            Spacer(modifier = Modifier.weight(1f))

            // 4 animated bouncing electric-blue loading dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 40.dp)
            ) {
                dotOffsets.forEach { offsetY ->
                    Box(
                        modifier = Modifier
                            .offset(y = offsetY.dp)
                            .size(24.dp)
                            .background(dotHaloBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(dotCoreBrush)
                        )
                    }
                }
            }
        }
    }
}
