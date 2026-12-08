package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.tts.TtsPlaybackState
import com.example.ui.theme.LoraReadingFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.absoluteValue

private val SPEED_STEPS = listOf(0.8f, 1.0f, 1.2f, 1.4f, 1.7f, 2.0f)

@Composable
fun ReaderScreen(
    playbackState: TtsPlaybackState,
    fontSizeSp: Int,
    onNavigateBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToSegment: (Int) -> Unit,
    onCycleSpeed: (Float) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onOpenVoices: () -> Unit,
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    var chromeVisible by remember { mutableStateOf(true) }

    val segments = playbackState.segments
    val safePageCount = segments.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = playbackState.currentIndex.coerceIn(0, safePageCount - 1),
        pageCount = { safePageCount }
    )

    // Sync TTS auto-advance -> VerticalPager smooth scroll
    LaunchedEffect(playbackState.currentIndex, segments.size) {
        if (segments.isNotEmpty()) {
            val target = playbackState.currentIndex.coerceIn(0, segments.lastIndex)
            if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    // Sync User Vertical Swipe -> TTS jump immediately
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                if (segments.isNotEmpty() && settled != playbackState.currentIndex) {
                    onJumpToSegment(settled)
                }
            }
    }

    val pulseTransition = rememberInfiniteTransition(label = "voice_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val activeGlowColor = MaterialTheme.colorScheme.primary.copy(
        alpha = if (playbackState.isPlaying) pulseAlpha else 0.04f
    )
    val bgColor = MaterialTheme.colorScheme.background

    Scaffold(
        containerColor = bgColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(activeGlowColor, Color.Transparent),
                            center = Offset(size.width / 2f, size.height * 0.45f),
                            radius = size.minDimension * 0.72f
                        ),
                        radius = size.minDimension * 0.72f,
                        center = Offset(size.width / 2f, size.height * 0.45f)
                    )
                }
                .padding(innerPadding)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    chromeVisible = !chromeVisible
                }
        ) {
            // Fullscreen Vertical-Swipe Pager
            VerticalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reader_vertical_pager"),
                contentPadding = PaddingValues(top = 104.dp, bottom = 152.dp),
                beyondViewportPageCount = 1
            ) { page ->
                val segment = segments.getOrNull(page)
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val alphaFactor = (1f - (pageOffset * 0.65f)).coerceIn(0.25f, 1f)
                val scaleFactor = (1f - (pageOffset * 0.06f)).coerceIn(0.92f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .graphicsLayer {
                            alpha = alphaFactor
                            scaleX = scaleFactor
                            scaleY = scaleFactor
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (segment != null) {
                        val isCurrentActive = page == playbackState.currentIndex
                        val highlightColor = MaterialTheme.colorScheme.primary
                        val baseColor = MaterialTheme.colorScheme.onBackground

                        val styledText = remember(
                            segment.text,
                            isCurrentActive,
                            playbackState.activeWordStart,
                            playbackState.activeWordEnd,
                            highlightColor,
                            baseColor
                        ) {
                            buildAnnotatedString {
                                append(segment.text)
                                if (
                                    isCurrentActive &&
                                    playbackState.activeWordStart >= 0 &&
                                    playbackState.activeWordEnd > playbackState.activeWordStart &&
                                    playbackState.activeWordEnd <= segment.text.length
                                ) {
                                    addStyle(
                                        style = SpanStyle(
                                            color = highlightColor,
                                            fontWeight = FontWeight.SemiBold,
                                            background = highlightColor.copy(alpha = 0.14f)
                                        ),
                                        start = playbackState.activeWordStart,
                                        end = playbackState.activeWordEnd
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .widthIn(max = 620.dp)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (page > 0) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            Text(
                                text = styledText,
                                fontFamily = LoraReadingFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.48f).sp,
                                color = baseColor,
                                textAlign = TextAlign.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reader_segment_text_$page")
                            )

                            if (page < segments.lastIndex) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Minimal Top Overlay Bar
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(bgColor, bgColor.copy(alpha = 0.85f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("reader_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.reader_back),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        // Segment counter + background playback pill
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${(playbackState.currentIndex + 1).coerceAtMost(safePageCount)} / $safePageCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (playbackState.isPlaying) {
                                    stringResource(R.string.reader_background_active)
                                } else {
                                    stringResource(R.string.reader_swipe_hint)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onChangeFontSize(fontSizeSp - 2) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("reader_font_decrease")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TextDecrease,
                                    contentDescription = stringResource(R.string.reader_font_smaller),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onChangeFontSize(fontSizeSp + 2) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("reader_font_increase")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TextIncrease,
                                    contentDescription = stringResource(R.string.reader_font_larger),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    val progress = if (segments.isEmpty()) 0f else (playbackState.currentIndex + 1f) / segments.size.toFloat()
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .height(3.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }

            // Minimal Bottom Floating Control Dock (always accessible)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, bgColor.copy(alpha = 0.92f), bgColor)
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Speed cycle pill
                        Surface(
                            onClick = {
                                val idx = SPEED_STEPS.indexOfFirst { (it - playbackState.speechRate).absoluteValue < 0.08f }
                                val nextRate = SPEED_STEPS[(idx + 1) % SPEED_STEPS.size]
                                onCycleSpeed(nextRate)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.testTag("reader_speed_button")
                        ) {
                            Text(
                                text = "%.1fx".format(playbackState.speechRate),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }

                        // Core Transport: Prev / Play-Pause / Next
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = onPrevious,
                                enabled = playbackState.currentIndex > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("reader_prev_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.reader_prev_segment),
                                    tint = if (playbackState.currentIndex > 0) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            FilledIconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .size(62.dp)
                                    .testTag("reader_play_pause_button"),
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) {
                                        stringResource(R.string.reader_pause)
                                    } else {
                                        stringResource(R.string.reader_play)
                                    },
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            IconButton(
                                onClick = onNext,
                                enabled = playbackState.currentIndex < segments.lastIndex,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("reader_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.reader_next_segment),
                                    tint = if (playbackState.currentIndex < segments.lastIndex) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        // Voice & Share quick icon
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenVoices,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("reader_voices_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = stringResource(R.string.nav_voices),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, playbackState.fullText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("reader_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.reader_share_text),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
