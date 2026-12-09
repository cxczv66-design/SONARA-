package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.ui.components.SonaraLogoEmblem
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary

@Composable
fun WelcomeScreen(
    isArabic: Boolean,
    onToggleLanguage: () -> Unit,
    onGetStarted: () -> Unit
) {
    var activeDot by remember { mutableIntStateOf(0) }
    val headlines = listOf(
        stringResource(R.string.welcome_headline),
        stringResource(R.string.welcome_headline_2),
        stringResource(R.string.welcome_headline_3)
    )
    val subtitles = listOf(
        stringResource(R.string.welcome_subtitle),
        stringResource(R.string.welcome_subtitle_2),
        stringResource(R.string.welcome_subtitle_3)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top logo + EN / العربية toggle pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SonaraLogoEmblem(size = 44.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.brand_sonara),
                    style = MaterialTheme.typography.titleLarge.copy(
                        letterSpacing = 4.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = SonaraTextPrimary
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("language_toggle_pill")
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x3CFFFFFF), Color(0x18FFFFFF))
                        )
                    )
                    .border(1.dp, SonaraGlassBorder, RoundedCornerShape(50))
                    .clickable(onClick = onToggleLanguage)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.language_toggle_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = SonaraTextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.6f))

        // Edge-less cinematic listener visual decoded asynchronously off Main thread
        val context = LocalContext.current
        val welcomeArtRequest = remember(context) {
            ImageRequest.Builder(context)
                .data(R.drawable.art_welcome_listener)
                .size(680, 480)
                .precision(Precision.INEXACT)
                .crossfade(150)
                .build()
        }
        AsyncImage(
            model = welcomeArtRequest,
            contentDescription = stringResource(R.string.cd_welcome_listener),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(275.dp)
        )

        Spacer(modifier = Modifier.weight(0.4f))

        Text(
            text = headlines[activeDot],
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold
            ),
            color = SonaraTextPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = subtitles[activeDot],
            style = MaterialTheme.typography.bodyLarge,
            color = SonaraTextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 3-dot indicator (interactive)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { index ->
                val isSelected = index == activeDot
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(if (isSelected) 26.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) SonaraElectricBlue else Color.White.copy(alpha = 0.42f)
                        )
                        .clickable { activeDot = index }
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Primary CTA: Glowing Electric-Blue Get Started pill for instant one-tap entry
        Button(
            onClick = onGetStarted,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(54.dp)
                .testTag("welcome_get_started_button")
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(50),
                    ambientColor = SonaraElectricBlue,
                    spotColor = SonaraElectricBlue
                ),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = SonaraElectricBlue,
                contentColor = Color.White
            ),
            border = BorderStroke(1.dp, SonaraCyanGlow.copy(alpha = 0.7f))
        ) {
            Text(
                text = stringResource(R.string.welcome_get_started),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
