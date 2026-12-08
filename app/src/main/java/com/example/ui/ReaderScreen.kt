package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.tts.TextSegment
import com.example.tts.TtsPlaybackState
import com.example.ui.theme.LoraReadingFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_SPEED = 0.6f
private const val MAX_SPEED = 2.2f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    playbackState: TtsPlaybackState,
    fontSizeSp: Int,
    onNavigateBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekToSegment: (index: Int, playImmediately: Boolean) -> Unit,
    onPreviewSpeed: (Float) -> Unit,
    onCommitSpeed: (Float) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onOpenVoices: () -> Unit,
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    val density = LocalDensity.current
    val segments = playbackState.segments
    val safeCount = segments.size.coerceAtLeast(1)

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = playbackState.currentIndex.coerceIn(0, safeCount - 1)
    )
    val isDragged by listState.interactionSource.collectIsDraggedAsState()

    // Tracks user-initiated scroll (drag + fling) without colliding with automatic TTS auto-scroll
    var userScrollActive by remember { mutableStateOf(false) }

    LaunchedEffect(isDragged) {
        if (isDragged) {
            userScrollActive = true
        }
    }

    // Slider visual state synced cleanly with controller
    var sliderSpeed by remember { mutableFloatStateOf(playbackState.speechRate.coerceIn(MIN_SPEED, MAX_SPEED)) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    LaunchedEffect(playbackState.speechRate) {
        if (!isDraggingSlider) {
            sliderSpeed = playbackState.speechRate.coerceIn(MIN_SPEED, MAX_SPEED)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "voice_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val activeGlowColor = MaterialTheme.colorScheme.primary.copy(
        alpha = if (playbackState.isPlaying) pulseAlpha else 0.03f
    )
    val bgColor = MaterialTheme.colorScheme.background

    Scaffold(
        containerColor = bgColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(activeGlowColor, Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.36f),
                            radius = size.minDimension * 0.78f
                        ),
                        radius = size.minDimension * 0.78f,
                        center = Offset(size.width * 0.5f, size.height * 0.36f)
                    )
                }
                .padding(innerPadding)
        ) {
            val viewportHeightPx = with(density) { maxHeight.toPx() }
            val focalY = viewportHeightPx * 0.36f
            val topListPadding = (maxHeight * 0.28f).coerceAtLeast(116.dp)
            val bottomListPadding = (maxHeight * 0.46f).coerceAtLeast(220.dp)
            val centerScrollOffsetPx = with(density) {
                (maxHeight * 0.24f).roundToPx()
            }

            // Compute which sentence is aligned with the focal reading band in real time
            val centeredIndex by remember(focalY) {
                derivedStateOf {
                    val info = listState.layoutInfo
                    val items = info.visibleItemsInfo
                    if (items.isEmpty()) return@derivedStateOf playbackState.currentIndex
                    val targetY = info.viewportStartOffset + focalY
                    items.minByOrNull { item ->
                        val itemCenter = item.offset + item.size / 2f
                        abs(itemCenter - targetY)
                    }?.index ?: playbackState.currentIndex
                }
            }

            // When user scrolls vertically while paused -> live-select the restart sentence
            LaunchedEffect(userScrollActive, playbackState.isPlaying) {
                if (userScrollActive && !playbackState.isPlaying) {
                    snapshotFlow { centeredIndex }
                        .distinctUntilChanged()
                        .collect { idx ->
                            if (segments.isNotEmpty() && idx in segments.indices) {
                                onSeekToSegment(idx, false)
                            }
                        }
                }
            }

            // When user finishes vertical swipe/fling -> jump playback smoothly if playing, or finalize paused selection
            LaunchedEffect(listState) {
                snapshotFlow { listState.isScrollInProgress }
                    .distinctUntilChanged()
                    .collect { scrolling ->
                        if (!scrolling && userScrollActive) {
                            userScrollActive = false
                            val target = centeredIndex.coerceIn(0, (segments.size - 1).coerceAtLeast(0))
                            if (segments.isNotEmpty() && target != playbackState.currentIndex) {
                                onSeekToSegment(target, playbackState.isPlaying)
                            }
                        }
                    }
            }

            // Auto-scroll smoothly when TTS advances automatically (never fights user drag)
            LaunchedEffect(playbackState.currentIndex, segments.size) {
                if (!userScrollActive && segments.isNotEmpty()) {
                    val target = playbackState.currentIndex.coerceIn(0, segments.lastIndex)
                    listState.animateScrollToItem(
                        index = target,
                        scrollOffset = -centerScrollOffsetPx
                    )
                }
            }

            val highlightedIndex = if (userScrollActive) {
                centeredIndex.coerceIn(0, (segments.size - 1).coerceAtLeast(0))
            } else {
                playbackState.currentIndex.coerceIn(0, (segments.size - 1).coerceAtLeast(0))
            }

            // Full-Text Continuous Vertical Stream
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = topListPadding,
                    bottom = bottomListPadding,
                    start = 20.dp,
                    end = 20.dp
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        // Tap anywhere on empty area: pause if playing, resume from selected point if paused
                        onTogglePlayPause()
                    }
                    .testTag("reader_continuous_list")
            ) {
                itemsIndexed(
                    items = segments,
                    key = { _, item -> item.index }
                ) { index, segment ->
                    ContinuousSentenceRow(
                        segment = segment,
                        isActive = index == highlightedIndex,
                        isAlreadyRead = index < highlightedIndex,
                        isPlaying = playbackState.isPlaying && !userScrollActive,
                        isPausedSelection = !playbackState.isPlaying && index == highlightedIndex,
                        activeWordStart = if (index == playbackState.currentIndex && !userScrollActive) {
                            playbackState.activeWordStart
                        } else -1,
                        activeWordEnd = if (index == playbackState.currentIndex && !userScrollActive) {
                            playbackState.activeWordEnd
                        } else -1,
                        fontSizeSp = fontSizeSp,
                        onTapSentence = {
                            if (playbackState.isPlaying) {
                                // Single tap while playing stops/pauses immediately
                                onTogglePlayPause()
                            } else {
                                // While paused, tapping a sentence starts reading right from that exact point
                                onSeekToSegment(index, true)
                            }
                        }
                    )
                }
            }

            // Top Minimal Header + Smooth Fade Edge
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                bgColor,
                                bgColor.copy(alpha = 0.94f),
                                bgColor.copy(alpha = 0.55f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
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

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "${(highlightedIndex + 1).coerceAtMost(safeCount)} / $safeCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when {
                                userScrollActive -> "Rilascia per posizionarti qui"
                                playbackState.isPlaying -> stringResource(R.string.reader_tap_to_pause_hint)
                                else -> stringResource(R.string.reader_paused_scroll_hint)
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
                val progress = if (segments.isEmpty()) 0f else (highlightedIndex + 1f) / segments.size.toFloat()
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
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Bottom Floating Modern Control Dock with Elegant Speed Slider
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                bgColor.copy(alpha = 0.85f),
                                bgColor
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.widthIn(max = 540.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Row 1: Core Transport + Voices & Share
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = onOpenVoices,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("reader_voices_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = stringResource(R.string.nav_voices),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                                        .size(58.dp)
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
                                        modifier = Modifier.size(30.dp)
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

                            IconButton(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, playbackState.fullText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                },
                                modifier = Modifier
                                    .size(48.dp)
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

                        // Row 2: Modern Sleek Speed Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = stringResource(R.string.reader_speed),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )

                            Slider(
                                value = sliderSpeed,
                                onValueChange = { raw ->
                                    isDraggingSlider = true
                                    val snapped = (raw * 20f).roundToInt() / 20f
                                    sliderSpeed = snapped
                                    onPreviewSpeed(snapped)
                                },
                                onValueChangeFinished = {
                                    isDraggingSlider = false
                                    onCommitSpeed(sliderSpeed)
                                },
                                valueRange = MIN_SPEED..MAX_SPEED,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("reader_speed_slider")
                            )

                            // Monospace speed value badge (tap to reset cleanly to 1.0x)
                            val isDefaultSpeed = abs(sliderSpeed - 1.0f) < 0.03f
                            Surface(
                                onClick = {
                                    sliderSpeed = 1.0f
                                    onCommitSpeed(1.0f)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDefaultSpeed) {
                                    MaterialTheme.colorScheme.surfaceContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isDefaultSpeed) {
                                        MaterialTheme.colorScheme.outlineVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier.testTag("reader_speed_value_badge")
                            ) {
                                Text(
                                    text = "%.2fx".format(sliderSpeed),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDefaultSpeed) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinuousSentenceRow(
    segment: TextSegment,
    isActive: Boolean,
    isAlreadyRead: Boolean,
    isPlaying: Boolean,
    isPausedSelection: Boolean,
    activeWordStart: Int,
    activeWordEnd: Int,
    fontSizeSp: Int,
    onTapSentence: () -> Unit,
) {
    val targetAlpha = when {
        isActive -> 1.0f
        isAlreadyRead -> 0.34f
        else -> 0.62f
    }
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(220),
        label = "sentence_alpha"
    )

    val containerBg by animateColorAsState(
        targetValue = when {
            isPausedSelection -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            isActive -> MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
            else -> Color.Transparent
        },
        animationSpec = tween(220),
        label = "sentence_bg"
    )

    val accentBarColor by animateColorAsState(
        targetValue = when {
            isActive && isPlaying -> MaterialTheme.colorScheme.primary
            isPausedSelection -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else -> Color.Transparent
        },
        animationSpec = tween(200),
        label = "accent_bar"
    )

    val highlightColor = MaterialTheme.colorScheme.primary
    val baseTextColor = MaterialTheme.colorScheme.onBackground.copy(alpha = animatedAlpha)

    val annotatedText = remember(
        segment.text,
        isActive,
        activeWordStart,
        activeWordEnd,
        highlightColor,
        baseTextColor
    ) {
        buildAnnotatedString {
            append(segment.text)
            if (
                isActive &&
                activeWordStart >= 0 &&
                activeWordEnd > activeWordStart &&
                activeWordEnd <= segment.text.length
            ) {
                addStyle(
                    style = SpanStyle(
                        color = highlightColor,
                        fontWeight = FontWeight.SemiBold,
                        background = highlightColor.copy(alpha = 0.16f)
                    ),
                    start = activeWordStart,
                    end = activeWordEnd
                )
            }
        }
    }

    val topSpacer = if (segment.startsNewParagraph) 18.dp else 4.dp

    Column(
        modifier = Modifier
            .widthIn(max = 620.dp)
            .fillMaxWidth()
            .padding(top = topSpacer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(containerBg)
                .clickable(onClick = onTapSentence)
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .testTag("reader_sentence_${segment.index}"),
            verticalAlignment = Alignment.Top
        ) {
            // Subtle vertical reading rail beside active sentence
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .width(3.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(accentBarColor)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = annotatedText,
                    fontFamily = LoraReadingFamily,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.46f).sp,
                    color = baseTextColor,
                )

                if (isPausedSelection) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tocca per ripartire da qui",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
