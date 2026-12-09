package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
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
import kotlinx.coroutines.launch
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
        item(key = "home_header") {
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
        item(key = "home_moods") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(moods, key = { it.first.name }) { (mood, label) ->
                    SonaraFilterChip(
                        label = label,
                        selected = uiState.selectedMood == mood,
                        onClick = { onSelectMood(mood) },
                        modifier = Modifier.testTag("mood_chip_${mood.name.lowercase()}")
                    )
                }
            }
        }

        // 5-Card 3D Fanned Overlapping Frosted-Glass Carousel (Hardware-Accelerated HorizontalPager)
        item(key = "home_carousel") {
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

    val clampedInitial = selectedIndex.coerceIn(0, cards.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = clampedInitial,
        pageCount = { cards.size }
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedIndex, cards.size) {
        val target = selectedIndex.coerceIn(0, cards.lastIndex)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage in cards.indices && pagerState.settledPage != selectedIndex) {
            onSelectIndex(pagerState.settledPage)
        }
    }

    BoxWithConstraints(
        modifier = modifier.height(276.dp),
        contentAlignment = Alignment.Center
    ) {
        val cardWidth = 196.dp
        val cardHeight = 258.dp
        val horizontalSidePadding = ((maxWidth - cardWidth) / 2f).coerceAtLeast(24.dp)

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            contentPadding = PaddingValues(horizontal = horizontalSidePadding),
            pageSpacing = 0.dp,
            key = { index -> cards[index].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val card = cards[page]
            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val absOffset = abs(pageOffset)
            val fraction = absOffset.coerceIn(0f, 1.5f) / 1.5f
            val scale = lerp(1.0f, 0.78f, fraction)
            val cardAlpha = lerp(1.0f, 0.72f, fraction)
            val rotY = if (absOffset < 0.02f) 0f else (pageOffset * 12f).coerceIn(-18f, 18f)
            val shape = RoundedCornerShape(20.dp)
            val isCentered = page == pagerState.currentPage

            Box(
                modifier = Modifier
                    .zIndex(10f - absOffset)
                    .size(width = cardWidth, height = cardHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        if (rotY != 0f) {
                            rotationY = rotY
                            cameraDistance = 12f * density
                        }
                        alpha = cardAlpha
                        translationX = pageOffset * 28.dp.toPx()
                    }
                    .then(
                        if (absOffset < 0.35f) {
                            Modifier.shadow(
                                elevation = 10.dp,
                                shape = shape,
                                ambientColor = Color.Black,
                                spotColor = Color.Black
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x46FFFFFF), Color(0x36141E2B))
                        )
                    )
                    .border(1.dp, SonaraGlassBorder, shape)
                    .clickable {
                        if (isCentered) {
                            onPlayCard(card)
                        } else {
                            scope.launch { pagerState.animateScrollToPage(page) }
                        }
                    }
                    .testTag("carousel_card_$page")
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
