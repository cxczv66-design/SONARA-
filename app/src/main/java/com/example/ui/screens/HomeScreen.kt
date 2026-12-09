package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.model.FeaturedCarouselCard
import com.example.model.MiniPlayerMode
import com.example.model.MoodFilter
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraAvatarButton
import com.example.ui.components.SonaraFilterChip
import com.example.ui.components.SonaraGlassCard
import com.example.ui.components.SonaraLogoEmblem
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.viewmodel.HomeUiState
import kotlin.math.abs

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    isArabic: Boolean,
    avatarUrl: String? = null,
    onSelectMood: (MoodFilter) -> Unit,
    onSelectCarouselCard: (Int) -> Unit,
    onPlayFeaturedCard: (FeaturedCarouselCard) -> Unit,
    onOpenCollection: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit,
    onScrollStateChanged: (MiniPlayerMode) -> Unit,
    bottomContentPadding: PaddingValues
) {
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 80
        }
    }

    LaunchedEffect(isScrolled) {
        onScrollStateChanged(
            if (isScrolled) MiniPlayerMode.COMPACT_SCROLL else MiniPlayerMode.DOCKED_ABOVE_NAV
        )
    }

    val moods = listOf(
        MoodFilter.ALL to stringResource(R.string.mood_all),
        MoodFilter.CHILL to stringResource(R.string.mood_chill),
        MoodFilter.FOCUS to stringResource(R.string.mood_focus),
        MoodFilter.NIGHT_DRIVE to stringResource(R.string.mood_night_drive)
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 10.dp,
            bottom = bottomContentPadding.calculateBottomPadding()
        )
    ) {
        // Header: SONARA emblem + title + avatar + search
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SonaraLogoEmblem(size = 42.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.brand_sonara),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        letterSpacing = 2.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = SonaraTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                SonaraAvatarButton(
                    onClick = onOpenSettings,
                    avatarUrl = avatarUrl,
                    modifier = Modifier.testTag("home_avatar_button")
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("home_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.nav_search),
                        tint = SonaraTextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Mood Filter Pills
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(moods) { (mood, label) ->
                    SonaraFilterChip(
                        label = label,
                        selected = uiState.selectedMood == mood,
                        onClick = { onSelectMood(mood) },
                        modifier = Modifier.testTag("mood_chip_${mood.name.lowercase()}")
                    )
                }
            }
        }

        // 5-Card 3D Fanned Overlapping Frosted-Glass Carousel
        item {
            FannedGlassCarousel(
                cards = uiState.carouselCards,
                selectedIndex = uiState.selectedCarouselIndex,
                onSelectIndex = onSelectCarouselCard,
                onPlayCard = onPlayFeaturedCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
            )
        }

        // Jump Back In Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.home_jump_back_in),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary
                )
                Text(
                    text = stringResource(R.string.action_see_all),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = SonaraTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenLibrary)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Jump Back In Horizontal Square Cards
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.jumpBackItems, key = { it.id }) { item ->
                    SonaraGlassCard(
                        cornerRadius = 18.dp,
                        onClick = { onOpenCollection(item.collectionId) },
                        contentPadding = PaddingValues(8.dp),
                        modifier = Modifier
                            .width(136.dp)
                            .testTag("jump_back_${item.id}")
                    ) {
                        Column {
                            SonaraArtworkImage(
                                artworkUrl = item.artworkUrl,
                                fallbackRes = item.artworkRes,
                                contentDescription = if (isArabic) item.titleAr else item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.25f)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isArabic) item.titleAr else item.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = SonaraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FannedGlassCarousel(
    cards: List<FeaturedCarouselCard>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onPlayCard: (FeaturedCarouselCard) -> Unit,
    modifier: Modifier = Modifier
) {
    if (cards.isEmpty()) return
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .height(278.dp)
            .pointerInput(selectedIndex, cards.size) {
                detectHorizontalDragGestures(
                    onDragEnd = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                        if (dragAccum > 70f && selectedIndex > 0) {
                            onSelectIndex(selectedIndex - 1)
                            dragAccum = 0f
                        } else if (dragAccum < -70f && selectedIndex < cards.lastIndex) {
                            onSelectIndex(selectedIndex + 1)
                            dragAccum = 0f
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        cards.forEachIndexed { index, card ->
            val rel = index - selectedIndex
            val absRel = abs(rel)
            if (absRel <= 2) {
                val scale by animateFloatAsState(
                    targetValue = when (absRel) {
                        0 -> 1.0f
                        1 -> 0.87f
                        else -> 0.74f
                    },
                    animationSpec = spring(stiffness = 380f),
                    label = "card_scale_$index"
                )
                val offsetX by animateDpAsState(
                    targetValue = when (rel) {
                        -2 -> (-114).dp
                        -1 -> (-64).dp
                        0 -> 0.dp
                        1 -> 64.dp
                        else -> 114.dp
                    },
                    animationSpec = spring(stiffness = 380f),
                    label = "card_x_$index"
                )
                val rotationY by animateFloatAsState(
                    targetValue = (rel * -10f).coerceIn(-18f, 18f),
                    animationSpec = spring(stiffness = 380f),
                    label = "card_rot_$index"
                )
                val cardAlpha by animateFloatAsState(
                    targetValue = when (absRel) {
                        0 -> 1.0f
                        1 -> 0.90f
                        else -> 0.74f
                    },
                    label = "card_alpha_$index"
                )

                val cardWidth = 192.dp
                val cardHeight = 258.dp
                val shape = RoundedCornerShape(20.dp)

                Box(
                    modifier = Modifier
                        .offset(x = offsetX)
                        .zIndex((10 - absRel).toFloat())
                        .size(width = cardWidth, height = cardHeight)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.rotationY = rotationY
                            alpha = cardAlpha
                            cameraDistance = 12f * density
                        }
                        .shadow(
                            elevation = if (rel == 0) 20.dp else 8.dp,
                            shape = shape,
                            ambientColor = Color.Black,
                            spotColor = Color.Black
                        )
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x46FFFFFF), Color(0x36141E2B))
                            )
                        )
                        .border(1.dp, SonaraGlassBorder, shape)
                        .clickable {
                            if (rel == 0) onPlayCard(card) else onSelectIndex(index)
                        }
                        .testTag("carousel_card_$index")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SonaraArtworkImage(
                            artworkUrl = card.artworkUrl,
                            fallbackRes = card.artworkRes,
                            contentDescription = card.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 12.dp)
                        ) {
                            Text(
                                text = card.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = SonaraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = card.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
