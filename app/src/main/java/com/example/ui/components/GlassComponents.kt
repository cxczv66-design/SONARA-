package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.annotation.DrawableRes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.model.ArtworkUrlHelper
import com.example.model.MiniPlayerMode
import com.example.model.TrackItem
import com.example.ui.theme.SonaraCrimson
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraGlassFillBottom
import com.example.ui.theme.SonaraGlassFillDark
import com.example.ui.theme.SonaraGlassFillTop
import com.example.ui.theme.SonaraGlassSubtleBorder
import com.example.ui.theme.SonaraTextMuted
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SonaraArtworkImage(
    artworkUrl: String?,
    @DrawableRes fallbackRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxSizePx: Int = 544
) {
    val candidates = remember(artworkUrl) { ArtworkUrlHelper.candidateUrls(artworkUrl) }
    var candidateIndex by remember(artworkUrl) { mutableIntStateOf(0) }

    if (candidates.isNotEmpty() && candidateIndex < candidates.size) {
        val context = LocalContext.current
        val activeUrl = candidates[candidateIndex]
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(activeUrl)
                .size(maxSizePx)
                .precision(Precision.INEXACT)
                .crossfade(160)
                .placeholder(fallbackRes)
                .error(fallbackRes)
                .build(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            onError = {
                candidateIndex += 1
            },
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(id = fallbackRes),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

@Composable
fun SonaraLogoEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    glowIntensity: Float = 1f
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val radius = w * 0.42f
        val strokeW = (w * 0.048f).coerceAtLeast(1.8f)

        val dualBrush = Brush.linearGradient(
            colors = listOf(
                SonaraCyanGlow,
                Color(0xFFEBF7FF),
                Color(0xFFFF8F73),
                SonaraCrimson
            ),
            start = Offset(0f, cy),
            end = Offset(w, cy)
        )

        // Soft outer ring bloom
        if (glowIntensity > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SonaraElectricBlue.copy(alpha = 0.25f * glowIntensity),
                        SonaraCrimson.copy(alpha = 0.16f * glowIntensity),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(cx, cy)
            )
        }

        // Split outer glass circle arcs
        drawArc(
            brush = dualBrush,
            startAngle = -168f,
            sweepAngle = 156f,
            useCenter = false,
            topLeft = Offset(cx - radius, cy - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
        drawArc(
            brush = dualBrush,
            startAngle = 12f,
            sweepAngle = 156f,
            useCenter = false,
            topLeft = Offset(cx - radius, cy - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )

        // Continuous waveform + musical note silhouette
        val wavePath = Path().apply {
            moveTo(w * 0.04f, cy)
            lineTo(w * 0.20f, cy)
            cubicTo(w * 0.24f, cy, w * 0.25f, cy - h * 0.14f, w * 0.28f, cy - h * 0.14f)
            cubicTo(w * 0.31f, cy - h * 0.14f, w * 0.31f, cy + h * 0.22f, w * 0.34f, cy + h * 0.22f)
            cubicTo(w * 0.38f, cy + h * 0.22f, w * 0.39f, cy - h * 0.28f, w * 0.43f, cy - h * 0.28f)
            cubicTo(w * 0.47f, cy - h * 0.28f, w * 0.47f, cy + h * 0.12f, w * 0.51f, cy + h * 0.12f)
            cubicTo(w * 0.54f, cy + h * 0.12f, w * 0.55f, cy - h * 0.08f, w * 0.58f, cy - h * 0.08f)
            cubicTo(w * 0.62f, cy - h * 0.08f, w * 0.62f, cy + h * 0.06f, w * 0.66f, cy + h * 0.06f)
            lineTo(w * 0.78f, cy + h * 0.04f)
            cubicTo(w * 0.82f, cy + h * 0.02f, w * 0.83f, cy, w * 0.96f, cy)
        }
        drawPath(
            path = wavePath,
            brush = dualBrush,
            style = Stroke(width = strokeW * 0.95f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Musical eighth note integrated on right side
        val noteX = w * 0.64f
        val noteStemTop = cy - h * 0.24f
        val noteHeadCx = w * 0.57f
        val noteHeadCy = cy + h * 0.20f

        val notePath = Path().apply {
            moveTo(noteHeadCx + w * 0.07f, noteHeadCy - h * 0.02f)
            lineTo(noteHeadCx + w * 0.07f, noteStemTop)
            cubicTo(
                noteHeadCx + w * 0.14f,
                noteStemTop + h * 0.04f,
                noteHeadCx + w * 0.18f,
                noteStemTop + h * 0.12f,
                noteHeadCx + w * 0.13f,
                noteStemTop + h * 0.19f
            )
        }
        drawPath(
            path = notePath,
            brush = dualBrush,
            style = Stroke(width = strokeW * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawOval(
            brush = dualBrush,
            topLeft = Offset(noteHeadCx - w * 0.055f, noteHeadCy - h * 0.045f),
            size = Size(w * 0.13f, h * 0.095f),
            style = Stroke(width = strokeW)
        )
    }
}

@Composable
fun SonaraGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    isHighlighted: Boolean = false,
    darkGlass: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (isHighlighted) {
        Brush.linearGradient(
            colors = listOf(SonaraCyanGlow, SonaraElectricBlue, SonaraCyanGlow)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                SonaraGlassBorder,
                SonaraGlassSubtleBorder,
                SonaraGlassBorder.copy(alpha = 0.25f)
            )
        )
    }

    val fillBrush = if (isHighlighted) {
        Brush.verticalGradient(
            colors = listOf(
                SonaraElectricBlue.copy(alpha = 0.26f),
                SonaraGlassFillDark.copy(alpha = 0.65f)
            )
        )
    } else if (darkGlass) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0x5217202C),
                Color(0x420A1018)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(SonaraGlassFillTop, SonaraGlassFillBottom)
        )
    }

    val glowModifier = if (isHighlighted) {
        Modifier.shadow(
            elevation = 14.dp,
            shape = shape,
            ambientColor = SonaraElectricBlue,
            spotColor = SonaraElectricBlue
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(glowModifier)
            .clip(shape)
            .background(fillBrush)
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                brush = borderBrush,
                shape = shape
            )
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun SonaraCircleIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    val shape = CircleShape
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (highlighted) {
                        listOf(SonaraElectricBlue.copy(alpha = 0.35f), SonaraElectricBlue.copy(alpha = 0.18f))
                    } else {
                        listOf(Color(0x40FFFFFF), Color(0x18FFFFFF))
                    }
                )
            )
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) SonaraElectricBlue else SonaraGlassBorder,
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun SonaraAvatarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showOnlineBadge: Boolean = true,
    avatarUrl: String? = null,
    avatarRes: Int = R.drawable.art_profile_alex
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0x38FFFFFF))
                .border(1.2.dp, SonaraGlassBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SonaraArtworkImage(
                artworkUrl = avatarUrl,
                fallbackRes = avatarRes,
                contentDescription = stringResource(R.string.cd_profile_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (showOnlineBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-1).dp, y = 2.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(SonaraCyanGlow)
                    .border(1.5.dp, Color(0xFF0A111A), CircleShape)
            )
        }
    }
}

@Composable
fun SonaraFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val bgBrush = if (selected) {
        Brush.verticalGradient(
            colors = listOf(
                SonaraElectricBlue.copy(alpha = 0.34f),
                SonaraElectricBlue.copy(alpha = 0.14f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0x32FFFFFF), Color(0x14FFFFFF))
        )
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(38.dp)
            .then(
                if (selected) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = shape,
                        ambientColor = SonaraElectricBlue,
                        spotColor = SonaraElectricBlue
                    )
                } else Modifier
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) SonaraCyanGlow else SonaraGlassBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = SonaraTextPrimary,
            maxLines = 1
        )
    }
}

@Composable
fun SonaraPlayFab(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    iconSize: Dp = 28.dp
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = SonaraElectricBlue,
                spotColor = SonaraElectricBlue
            ),
        shape = CircleShape,
        color = SonaraElectricBlue,
        border = BorderStroke(1.2.dp, SonaraCyanGlow.copy(alpha = 0.75f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun SonaraEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = SonaraCyanGlow
) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(510, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq3"
    )
    val bar4 by transition.animateFloat(
        initialValue = 0.75f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq4"
    )

    val levels = if (isPlaying) listOf(bar1, bar2, bar3, bar4) else listOf(0.45f, 0.75f, 0.55f, 0.35f)
    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        levels.forEach { level ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((16.dp * level).coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun SonaraCircularProgressRing(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    ringSize: Dp = 276.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(ringSize)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val angle = atan2(offset.y - cy, offset.x - cx) * 180f / PI.toFloat()
                    val normalized = ((angle + 90f + 360f) % 360f) / 360f
                    onProgressChange(normalized.coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val angle = atan2(change.position.y - cy, change.position.x - cx) * 180f / PI.toFloat()
                    val normalized = ((angle + 90f + 360f) % 360f) / 360f
                    onProgressChange(normalized.coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            val inset = 12.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Base track ring
            drawArc(
                color = Color.White.copy(alpha = 0.16f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Glowing outer halo for active progress
            val sweep = (progress.coerceIn(0f, 1f)) * 360f
            drawArc(
                color = SonaraElectricBlue.copy(alpha = 0.32f),
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke * 2.6f, cap = StrokeCap.Round)
            )

            // Sharp electric-blue progress arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(SonaraElectricBlue, SonaraCyanGlow, SonaraElectricBlue)
                ),
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Scrub thumb dot
            val rad = ((sweep - 90f) * PI / 180.0)
            val rx = size.width / 2f + (arcSize.width / 2f) * cos(rad).toFloat()
            val ry = size.height / 2f + (arcSize.height / 2f) * sin(rad).toFloat()
            drawCircle(
                color = SonaraCyanGlow.copy(alpha = 0.4f),
                radius = 12.dp.toPx(),
                center = Offset(rx, ry)
            )
            drawCircle(
                color = Color.White,
                radius = 6.5.dp.toPx(),
                center = Offset(rx, ry)
            )
            drawCircle(
                color = SonaraElectricBlue,
                radius = 4.dp.toPx(),
                center = Offset(rx, ry)
            )
        }

        Box(
            modifier = Modifier
                .size(ringSize - 38.dp)
                .clip(CircleShape)
                .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun SonaraTopBackHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SonaraCircleIconButton(
            onClick = onBack,
            contentDescription = stringResource(R.string.cd_back),
            modifier = Modifier.testTag("back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = SonaraTextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = SonaraTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (trailing != null) {
            trailing()
        } else {
            Spacer(modifier = Modifier.size(44.dp))
        }
    }
}

@Composable
fun SonaraMiniPlayer(
    track: TrackItem?,
    isPlaying: Boolean,
    progress: Float,
    mode: MiniPlayerMode,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onCastClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (track == null) return

    AnimatedContent(
        targetState = mode,
        label = "mini_player_mode",
        modifier = modifier.fillMaxWidth()
    ) { currentMode ->
        when (currentMode) {
            MiniPlayerMode.COMPACT_SCROLL -> {
                val shape = RoundedCornerShape(50)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mini_player_compact")
                        .clip(shape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0x52C83E2B), Color(0x441B2D3E), Color(0x520A4D6E))
                            )
                        )
                        .border(1.dp, SonaraGlassBorder, shape)
                        .clickable(onClick = onExpand)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SonaraEqualizerBars(isPlaying = isPlaying, barColor = SonaraCyanGlow)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "${track.title} • ${track.artist}",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = SonaraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SonaraPlayFab(
                            isPlaying = isPlaying,
                            onClick = onPlayPause,
                            size = 38.dp,
                            iconSize = 20.dp
                        )
                        IconButton(onClick = onCastClick) {
                            Icon(
                                imageVector = Icons.Rounded.Cast,
                                contentDescription = stringResource(R.string.cd_devices),
                                tint = SonaraTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            MiniPlayerMode.ACTIVE_EXPANDED, MiniPlayerMode.DOCKED_ABOVE_NAV -> {
                val isExpanded = currentMode == MiniPlayerMode.ACTIVE_EXPANDED
                val shape = RoundedCornerShape(if (isExpanded) 22.dp else 28.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mini_player")
                        .clip(shape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0x58B43628),
                                    Color(0x501F2B38),
                                    Color(0x580F4F74)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    SonaraGlassBorder,
                                    SonaraCyanGlow.copy(alpha = 0.65f),
                                    SonaraGlassBorder
                                )
                            ),
                            shape = shape
                        )
                        .clickable(onClick = onExpand)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top subtle progress glow line
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(Color.White.copy(alpha = 0.10f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                                    .height(2.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(SonaraElectricBlue, SonaraCyanGlow)
                                        )
                                    )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = if (isExpanded) 12.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SonaraArtworkImage(
                                artworkUrl = track.artworkUrl,
                                fallbackRes = track.artworkRes,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(if (isExpanded) 46.dp else 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            if (isExpanded) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SonaraTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SonaraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Text(
                                    text = "${track.title} • ${track.artist}",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = SonaraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            IconButton(
                                onClick = onPlayPause,
                                modifier = Modifier.testTag("mini_player_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                    tint = SonaraTextPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = onNext,
                                modifier = Modifier.testTag("mini_player_next")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.cd_next),
                                    tint = SonaraTextPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = onCastClick,
                                modifier = Modifier.testTag("mini_player_cast")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cast,
                                    contentDescription = stringResource(R.string.cd_devices),
                                    tint = SonaraTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (isExpanded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.2f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(SonaraCyanGlow)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

enum class SonaraNavTab(val route: String) {
    HOME("home"),
    SEARCH("search"),
    LIBRARY("library")
}

@Composable
fun SonaraBottomNavBar(
    currentTab: SonaraNavTab,
    onSelectTab: (SonaraNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0x66B03224),
                        Color(0x5A1C2733),
                        Color(0x660D4B6E)
                    )
                )
            )
            .border(1.dp, SonaraGlassBorder, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavPillItem(
                selected = currentTab == SonaraNavTab.HOME,
                icon = Icons.Rounded.Home,
                label = stringResource(R.string.nav_home),
                testTag = "nav_home",
                onClick = { onSelectTab(SonaraNavTab.HOME) },
                modifier = Modifier.weight(1f)
            )
            NavPillItem(
                selected = currentTab == SonaraNavTab.SEARCH,
                icon = Icons.Rounded.Search,
                label = stringResource(R.string.nav_search),
                testTag = "nav_search",
                onClick = { onSelectTab(SonaraNavTab.SEARCH) },
                modifier = Modifier.weight(1f)
            )
            NavPillItem(
                selected = currentTab == SonaraNavTab.LIBRARY,
                icon = Icons.Rounded.LibraryMusic,
                label = stringResource(R.string.nav_library),
                testTag = "nav_library",
                onClick = { onSelectTab(SonaraNavTab.LIBRARY) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavPillItem(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) SonaraCyanGlow else SonaraTextSecondary
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(SonaraElectricBlue.copy(alpha = 0.28f))
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1
        )
    }
}
