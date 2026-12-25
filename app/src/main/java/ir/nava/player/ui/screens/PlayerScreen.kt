package ir.nava.player.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.LibraryStore
import ir.nava.player.playback.EqualizerController
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.components.DjLightsLayer
import ir.nava.player.ui.components.EqualizerPanel
import ir.nava.player.ui.components.PlayerCoverArt
import ir.nava.player.ui.components.KaraokeOverlay
import ir.nava.player.ui.components.NowPlayingBars
import ir.nava.player.ui.components.PlayerLyricsSection
import ir.nava.player.ui.components.PlayerOptionsSheet
import ir.nava.player.ui.components.RgbLightsLayer
import ir.nava.player.ui.components.SheetOptionRow
import ir.nava.player.ui.components.SheetTitle
import ir.nava.player.ui.components.rememberPlaybackPositionState
import ir.nava.player.ui.theme.LocalNavaGradient
import ir.nava.player.ui.theme.LocalOnNavaGradient
import ir.nava.player.ui.theme.PlayerSkin
import ir.nava.player.ui.theme.PlayerStyle
import ir.nava.player.ui.theme.layoutFor
import ir.nava.player.ui.theme.skinFor
import ir.nava.player.util.formatDuration
import ir.nava.player.util.formatSpeed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    player: PlayerViewModel,
    library: LibraryViewModel,
    onBack: () -> Unit,
    onOpenStyles: () -> Unit
) {
    val state by player.state.collectAsState()
    // Keep the ticking position in a State object and hand it to the children
    // through a lambda, so the 400 ms position tick never recomposes the whole
    // player screen (cover art, skins, lyrics and controls stay untouched).
    val positionState = rememberPlaybackPositionState(player, state.isPlaying, state.mediaId)
    val position = remember(positionState) { { positionState.value } }
    val sleepRemaining by player.sleepRemaining.collectAsState()
    val resumePrompt by player.resumePrompt.collectAsState()
    val favorites by library.favorites.collectAsState()
    val queue by player.queue.collectAsState()
    val styleId by library.playerStyle.collectAsState()
    val style = PlayerStyle.fromId(styleId)
    val layout = layoutFor(style)
    val tagTick by library.tagTick.collectAsState()
    var eqActive by remember { mutableStateOf(false) }
    var controlsExpanded by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val updateEq = {
            eqActive = runCatching { EqualizerController.snapshot().enabled }.getOrDefault(false)
        }
        EqualizerController.addListener(updateEq)
        updateEq()
        onDispose { EqualizerController.removeListener(updateEq) }
    }
    val themeMode by library.themeMode.collectAsState()
    val appDark = when (themeMode) {
        LibraryStore.THEME_DARK -> true
        LibraryStore.THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    val currentId = state.mediaId?.toLongOrNull()
    val allTracks by library.tracks.collectAsState()
    val currentTrack = remember(allTracks, currentId) {
        currentId?.let { id -> allTracks.firstOrNull { it.id == id } }
    }

    // After a tag edit the library list refreshes; push the new title/artist
    // to the queue item that is playing so the player text changes at once.
    LaunchedEffect(tagTick, allTracks) {
        if (tagTick > 0) player.refreshQueueMetadata(allTracks)
    }

    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showKaraoke by remember { mutableStateOf(false) }
    var showArt by remember { mutableStateOf(false) }
    var coverMessage by remember { mutableStateOf<String?>(null) }
    var rememberResume by remember { mutableStateOf(false) }

    // Swipe the cover sideways to go to the next / previous song.
    var swipeX by remember { mutableFloatStateOf(0f) }
    val settledSwipeX by animateFloatAsState(swipeX, label = "coverSwipe")
    val swipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }

    LaunchedEffect(coverMessage) {
        if (coverMessage != null) {
            kotlinx.coroutines.delay(2_000)
            coverMessage = null
        }
    }

    BackHandler(onBack = onBack)

    val bgColor = MaterialTheme.colorScheme.background
    val skin = skinFor(
        style = style,
        accent = MaterialTheme.colorScheme.primary,
        background = bgColor,
        onBackground = MaterialTheme.colorScheme.onBackground,
        mutedColor = MaterialTheme.colorScheme.onSurfaceVariant,
        chipColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
    PlayerSystemBars(darkSkin = skin.dark, restoreDark = appDark)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(skin.backdrop)
    ) {
        if (layout.blurBackground && !state.artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(state.artworkUri)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (layout.circularCover) 0.32f else 0.22f,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(if (layout.circularCover) 45.dp else 70.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                skin.scrim.copy(alpha = layout.scrimAlpha),
                                skin.scrim.copy(
                                    alpha = (layout.scrimAlpha + 0.4f).coerceAtMost(0.95f)
                                ),
                                skin.scrim
                            )
                        )
                    )
            )
        }

        when (style) {
            PlayerStyle.DJ -> DjLightsLayer(
                accent = MaterialTheme.colorScheme.primary,
                playing = state.isPlaying,
                modifier = Modifier.fillMaxSize()
            )
            PlayerStyle.HALO -> DjLightsLayer(
                accent = MaterialTheme.colorScheme.primary,
                playing = state.isPlaying,
                modifier = Modifier.fillMaxSize(),
                intensity = 0.45f
            )
            PlayerStyle.RGB -> RgbLightsLayer(
                playing = state.isPlaying,
                modifier = Modifier.fillMaxSize()
            )
            else -> Unit
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = "بستن",
                        tint = skin.onColor
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "در حال پخش",
                        style = MaterialTheme.typography.labelMedium,
                        color = skin.mutedColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (state.queueSize > 1) "${state.queueSize} آهنگ در صف" else "آوا",
                        style = MaterialTheme.typography.labelSmall,
                        color = skin.mutedColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(onClick = { showKaraoke = true }) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = "کارائوکه",
                        tint = skin.onColor
                    )
                }
                IconButton(onClick = onOpenStyles) {
                    Icon(
                        imageVector = Icons.Filled.Checkroom,
                        contentDescription = "سبک‌های پخش",
                        tint = skin.onColor
                    )
                }
                IconButton(onClick = { showMore = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "بیشتر",
                        tint = skin.onColor
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(state.mediaId) {
                        detectHorizontalDragGestures(
                            onDragStart = { swipeX = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                swipeX += amount
                            },
                            onDragEnd = {
                                val dx = swipeX
                                swipeX = 0f
                                when {
                                    dx < -swipeThreshold -> player.next()
                                    dx > swipeThreshold -> player.previous()
                                }
                            },
                            onDragCancel = { swipeX = 0f }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val side = minOf(maxWidth * layout.coverWidthFraction, maxHeight * 0.96f)
                PlayerCoverArt(
                    style = style,
                    artworkUri = state.artworkUri,
                    accent = MaterialTheme.colorScheme.primary,
                    corner = layout.coverCorner,
                    playing = state.isPlaying,
                    modifier = Modifier
                        .size(side)
                        .graphicsLayer {
                            translationX = settledSwipeX * 0.55f
                            rotationZ = settledSwipeX * 0.015f
                            alpha = 1f - (kotlin.math.abs(settledSwipeX) / (swipeThreshold * 4f))
                                .coerceIn(0f, 0.4f)
                        }
                        .clickable(enabled = !state.artworkUri.isNullOrBlank()) {
                            showArt = true
                        }
                )
            }

            Spacer(Modifier.height(22.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title.ifBlank { "چیزی برای پخش نیست" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = skin.onColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.artist.ifBlank { "آوا" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = skin.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                currentId?.let { id ->
                    IconButton(onClick = { library.toggleFavorite(id) }) {
                        Icon(
                            imageVector = if (favorites.contains(id)) Icons.Filled.Favorite
                            else Icons.Filled.FavoriteBorder,
                            contentDescription = "علاقه‌مندی",
                            tint = if (favorites.contains(id)) MaterialTheme.colorScheme.primary
                            else skin.mutedColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            PlayerLyricsSection(
                track = currentTrack,
                library = library,
                positionMs = position,
                onColor = skin.onColor,
                mutedColor = skin.mutedColor,
                panelColor = skin.panelColor,
                accent = MaterialTheme.colorScheme.primary,
                playing = state.isPlaying
            )

            Spacer(Modifier.height(8.dp))

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                PlayerSeekBar(
                    positionMs = position,
                    durationMs = state.durationMs,
                    skin = skin,
                    onSeek = { player.seekTo(it) }
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { player.setShuffle(!state.shuffle) }) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "تصادفی",
                        tint = if (state.shuffle) MaterialTheme.colorScheme.primary
                        else skin.mutedColor
                    )
                }
                IconButton(onClick = { player.previous() }) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "قبلی",
                        tint = skin.onColor,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .shadow(14.dp, CircleShape)
                        .clip(CircleShape)
                        .background(LocalNavaGradient.current)
                        .clickable { player.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "توقف" else "پخش",
                        tint = LocalOnNavaGradient.current,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = { player.next() }) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "بعدی",
                        tint = skin.onColor,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(onClick = { player.cycleRepeat() }) {
                    Icon(
                        imageVector = if (state.repeatMode == 2) Icons.Filled.RepeatOne
                        else Icons.Filled.Repeat,
                        contentDescription = "تکرار",
                        tint = if (state.repeatMode != 0) MaterialTheme.colorScheme.primary
                        else skin.mutedColor
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = controlsExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(skin.panelColor)
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerAction(
                            icon = Icons.Filled.Speed,
                            label = "سرعت",
                            detail = if (state.speed != 1f) formatSpeed(state.speed) else null,
                            active = state.speed != 1f,
                            skin = skin,
                            modifier = Modifier.weight(1f),
                            onClick = { showSpeed = true }
                        )
                        PlayerAction(
                            icon = Icons.Filled.Timer,
                            label = "خواب",
                            detail = if (sleepRemaining > 0) {
                                "${sleepRemaining / 60}:${(sleepRemaining % 60).toString().padStart(2, '0')}"
                            } else null,
                            active = sleepRemaining > 0,
                            skin = skin,
                            modifier = Modifier.weight(1f),
                            onClick = { showSleep = true }
                        )
                        PlayerAction(
                            icon = Icons.Filled.Tune,
                            label = "اکولایزر",
                            detail = null,
                            active = eqActive,
                            skin = skin,
                            modifier = Modifier.weight(1f),
                            onClick = { showEq = true }
                        )
                        PlayerAction(
                            icon = Icons.Filled.QueueMusic,
                            label = "صف",
                            detail = if (queue.isNotEmpty()) "${queue.size}" else null,
                            active = false,
                            skin = skin,
                            modifier = Modifier.weight(1f),
                            onClick = { showQueue = true }
                        )
                    }
                }

                Spacer(Modifier.height(if (controlsExpanded) 12.dp else 4.dp))

                // One dropdown button: the four controls live inside it and
                // the lights underneath show which ones are on.
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(skin.panelColor)
                        .clickable { controlsExpanded = !controlsExpanded }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (controlsExpanded) Icons.Filled.KeyboardArrowDown
                        else Icons.Filled.KeyboardArrowUp,
                        contentDescription = if (controlsExpanded) "بستن کنترل‌ها"
                        else "باز کردن کنترل‌ها",
                        tint = skin.onColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (controlsExpanded) "بستن کنترل‌ها" else "کنترل‌ها",
                        style = MaterialTheme.typography.labelLarge,
                        color = skin.onColor,
                        fontWeight = FontWeight.Medium
                    )
                }

                // The four status lights (with their labels) are only shown
                // while the panel is closed. Once the controls are open, their
                // own buttons already carry the speed / sleep / equalizer /
                // queue names, so repeating them underneath is not needed.
                if (!controlsExpanded) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        ControlLight(
                            label = "سرعت",
                            active = state.speed != 1f || state.pitch != 1f,
                            skin = skin,
                            rgb = style == PlayerStyle.RGB,
                            accent = MaterialTheme.colorScheme.primary
                        )
                        ControlLight(
                            label = "خواب",
                            active = sleepRemaining > 0,
                            skin = skin,
                            rgb = style == PlayerStyle.RGB,
                            accent = MaterialTheme.colorScheme.primary
                        )
                        ControlLight(
                            label = "اکولایزر",
                            active = eqActive,
                            skin = skin,
                            rgb = style == PlayerStyle.RGB,
                            accent = MaterialTheme.colorScheme.primary
                        )
                        ControlLight(
                            label = "صف",
                            active = queue.isNotEmpty(),
                            skin = skin,
                            rgb = style == PlayerStyle.RGB,
                            accent = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (coverMessage != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 120.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(
                text = coverMessage!!,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.inverseSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }

    if (showArt && !state.artworkUri.isNullOrBlank()) {
        Dialog(
            onDismissRequest = { showArt = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable { showArt = false }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(state.artworkUri)
                    .crossfade(true)
                    .build(),
                contentDescription = "کاور آلبوم",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth()
            )
            IconButton(
                onClick = { showArt = false },
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = "بستن کاور",
                    tint = Color.White
                )
            }
        }
        }
    }

    if (showSpeed) {
        val speeds = listOf(0.5f, 0.6f, 0.75f, 0.8f, 1f, 1.2f, 1.25f, 1.5f, 1.75f, 2f)
        ModalBottomSheet(
            onDismissRequest = { showSpeed = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                SheetTitle("سرعت پخش")
                speeds.forEach { speed ->
                    SheetOptionRow(
                        label = when (speed) {
                            0.5f -> "نیم برابر"
                            0.6f -> "۰٫۶ برابر"
                            0.75f -> "سه‌چهارم"
                            0.8f -> "۰٫۸ برابر"
                            1f -> "عادی"
                            1.2f -> "۱٫۲ برابر"
                            1.25f -> "۱٫۲۵ برابر"
                            1.5f -> "یک‌ونیم برابر"
                            1.75f -> "۱٫۷۵ برابر"
                            else -> "دو برابر"
                        },
                        trailing = formatSpeed(speed),
                        selected = state.speed == speed,
                        onClick = {
                            player.setSpeed(speed)
                            showSpeed = false
                        }
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "زیر و بمی صدا (مستقل از سرعت)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.9f to "۰٫۹", 1f to "عادی", 1.1f to "۱٫۱", 1.2f to "۱٫۲")
                        .forEach { (value, label) ->
                            val selected = kotlin.math.abs(state.pitch - value) < 0.01f
                            FilterChip(
                                selected = selected,
                                onClick = { player.setPitch(value) },
                                label = { Text(label) }
                            )
                        }
                }
            }
        }
    }

    if (showSleep) {
        val options = listOf(5, 10, 15, 30, 45, 60, 90, 120)
        ModalBottomSheet(
            onDismissRequest = { showSleep = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                SheetTitle(
                    title = "تایمر خواب",
                    subtitle = "پخش بعد از مدت انتخابی خودکار متوقف می‌شود."
                )
                SheetOptionRow(
                    label = "خاموش",
                    trailing = null,
                    selected = sleepRemaining == 0,
                    onClick = {
                        player.setSleepTimer(0)
                        showSleep = false
                    }
                )
                options.forEach { minutes ->
                    val label = when (minutes) {
                        5 -> "۵ دقیقه"
                        10 -> "۱۰ دقیقه"
                        15 -> "۱۵ دقیقه"
                        30 -> "۳۰ دقیقه"
                        45 -> "۴۵ دقیقه"
                        60 -> "۱ ساعت"
                        90 -> "۱ ساعت و نیم"
                        else -> "۲ ساعت"
                    }
                    SheetOptionRow(
                        label = label,
                        trailing = if (sleepRemaining > 0) {
                            "${sleepRemaining / 60}:${(sleepRemaining % 60).toString().padStart(2, '0')}"
                        } else null,
                        selected = false,
                        onClick = {
                            player.setSleepTimer(minutes)
                            showSleep = false
                        }
                    )
                }
            }
        }
    }

    if (showEq) {
        ModalBottomSheet(
            onDismissRequest = { showEq = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp)
                    .padding(bottom = 28.dp)
                    .navigationBarsPadding()
            ) {
                EqualizerPanel()
            }
        }
    }

    if (showQueue) {
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp)
                    .navigationBarsPadding()
            ) {
                SheetTitle(
                    title = "صف پخش",
                    subtitle = if (queue.isEmpty()) "صف خالی است" else "${queue.size} آهنگ"
                )
                LazyColumn(modifier = Modifier.height(420.dp)) {
                    itemsIndexed(queue, key = { index, item -> item.mediaId ?: "queue_$index" }) { index, item ->
                        val metadata = item.mediaMetadata
                        val isCurrentItem = state.mediaId != null && item.mediaId == state.mediaId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrentItem) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable {
                                    player.playQueueItem(index)
                                    showQueue = false
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrentItem) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(24.dp)
                            )
                            if (isCurrentItem) {
                                NowPlayingBars(
                                    playing = state.isPlaying,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = metadata?.title?.toString().orEmpty(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrentItem) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isCurrentItem) FontWeight.Bold
                                    else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = metadata?.artist?.toString().orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

    if (showMore) {
        PlayerOptionsSheet(
            track = currentTrack,
            player = player,
            library = library,
            onDismiss = { showMore = false },
            onOpenSpeed = {
                showMore = false
                showSpeed = true
            },
            onOpenSleep = {
                showMore = false
                showSleep = true
            },
            onOpenEq = {
                showMore = false
                showEq = true
            },
            onOpenQueue = {
                showMore = false
                showQueue = true
            }
        )
    }

    if (showKaraoke) {
        KaraokeOverlay(
            track = currentTrack,
            library = library,
            positionMs = position,
            isPlaying = state.isPlaying,
            onTogglePlay = { player.togglePlayPause() },
            onClose = { showKaraoke = false }
        )
    }

    resumePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { player.resolveResume(false, false) },
            title = { Text("ادامه از آخرین لحظه؟") },
            text = {
                Column {
                    Text(
                        "این آهنگ قبلاً تا ${formatDuration(prompt.positionMs)} شنیده شده. " +
                            "از همان‌جا ادامه بدی یا از اول شروع کنی؟"
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { rememberResume = !rememberResume }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = rememberResume,
                            onCheckedChange = { rememberResume = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "انتخابم را یادت باشه، دیگر نپرس",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { player.resolveResume(true, rememberResume) }) {
                    Text("ادامه از ${formatDuration(prompt.positionMs)}")
                }
            },
            dismissButton = {
                TextButton(onClick = { player.resolveResume(false, rememberResume) }) {
                    Text("شروع از اول")
                }
            }
        )
    }
}

@Composable
private fun PlayerSystemBars(darkSkin: Boolean, restoreDark: Boolean) {
    val view = LocalView.current
    DisposableEffect(darkSkin, restoreDark) {
        val activity = view.context.findActivity()
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !darkSkin
        controller?.isAppearanceLightNavigationBars = !darkSkin
        onDispose {
            controller?.isAppearanceLightStatusBars = !restoreDark
            controller?.isAppearanceLightNavigationBars = !restoreDark
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

/**
 * Slim, draggable progress bar. The Material slider is too heavy for the
 * player, so this draws a thin track, a gradient fill and a ringed thumb.
 */
@Composable
private fun PlayerSeekBar(
    positionMs: () -> Long,
    durationMs: Long,
    skin: PlayerSkin,
    onSeek: (Long) -> Unit
) {
    val duration = durationMs.coerceAtLeast(1L)
    var dragging by remember { mutableStateOf(false) }
    var dragMs by remember { mutableLongStateOf(0L) }
    val shown = if (dragging) dragMs else positionMs()
    val fraction = (shown.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val thumbSize = 16.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(duration) {
                    detectTapGestures { offset ->
                        onSeek((offset.x / size.width * duration.toFloat()).toLong().coerceIn(0L, duration))
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            dragMs = (offset.x / size.width * duration.toFloat()).toLong().coerceIn(0L, duration)
                        },
                        onHorizontalDrag = { change, _ ->
                            dragMs = (change.position.x / size.width * duration.toFloat())
                                .toLong().coerceIn(0L, duration)
                        },
                        onDragEnd = {
                            onSeek(dragMs)
                            dragging = false
                        },
                        onDragCancel = { dragging = false }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(skin.trackColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LocalNavaGradient.current)
            )
            Box(
                modifier = Modifier
                    .offset(x = (maxWidth - thumbSize) * fraction)
                    .size(thumbSize)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = formatDuration(shown),
                style = MaterialTheme.typography.labelSmall,
                color = skin.mutedColor
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = skin.mutedColor
            )
        }
    }
}

/**
 * A small status light under the controls dropdown. It glows in the accent
 * colour when its feature is on; in the RGB skin the light slowly cycles
 * through red, green and blue instead.
 */
@Composable
private fun ControlLight(
    label: String,
    active: Boolean,
    skin: PlayerSkin,
    rgb: Boolean,
    accent: Color
) {
    val hue by rememberInfiniteTransition(label = "controlLightHue").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "controlLightHueValue"
    )
    val lightColor = when {
        !active -> skin.mutedColor.copy(alpha = 0.35f)
        rgb -> Color.hsv(hue, 0.80f, 1f)
        else -> accent
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .shadow(if (active) 8.dp else 0.dp, CircleShape)
                .clip(CircleShape)
                .background(lightColor)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) lightColor else skin.mutedColor.copy(alpha = 0.8f),
            maxLines = 1
        )
    }
}

/**
 * One entry of the player's bottom action bar: a rounded icon tile with the
 * label underneath, so every option stays readable and fully on screen.
 */
@Composable
private fun PlayerAction(
    icon: ImageVector,
    label: String,
    detail: String?,
    active: Boolean,
    skin: PlayerSkin,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> skin.mutedColor.copy(alpha = 0.38f)
        active -> MaterialTheme.colorScheme.primary
        else -> skin.onColor
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    else skin.tileColor
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        // Always laid out so every tile in the row keeps the same height.
        Text(
            text = detail.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.height(16.dp)
        )
    }
}
