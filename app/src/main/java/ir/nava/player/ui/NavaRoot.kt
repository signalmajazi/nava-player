package ir.nava.player.ui

import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import ir.nava.player.R
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.IncomingMedia
import ir.nava.player.data.describeIncoming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.navigation.compose.rememberNavController
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.components.GiftWelcomeHost
import ir.nava.player.ui.components.MiniPlayer
import ir.nava.player.ui.components.NavaTopBar
import ir.nava.player.ui.components.rememberPlaybackPosition
import ir.nava.player.ui.screens.BrowserScreen
import ir.nava.player.ui.screens.HomeScreen
import ir.nava.player.ui.screens.PlayerScreen
import ir.nava.player.ui.screens.PlaylistScreen
import ir.nava.player.ui.screens.PlayerStylesScreen
import ir.nava.player.ui.screens.PrivacyPolicyScreen
import ir.nava.player.ui.screens.SettingsScreen
import ir.nava.player.ui.screens.settings.AboutSettingsScreen
import ir.nava.player.ui.screens.settings.AccountSettingsScreen
import ir.nava.player.ui.screens.settings.AiSettingsScreen
import ir.nava.player.ui.screens.settings.AppearanceSettingsScreen
import ir.nava.player.ui.screens.settings.AudioSettingsScreen
import ir.nava.player.ui.screens.settings.LibrarySettingsScreen
import ir.nava.player.ui.screens.settings.PrivacySettingsScreen
import ir.nava.player.ui.screens.settings.SecuritySettingsScreen
import ir.nava.player.ui.screens.settings.SendMediaScreen
import ir.nava.player.ui.screens.settings.SyncScreen
import ir.nava.player.ui.screens.SongsScreen
import ir.nava.player.ui.screens.VideosScreen
import ir.nava.player.ui.video.VideoPlayerActivity

private data class Tab(val route: String, val label: String, val iconRes: Int)

private val tabs = listOf(
    Tab("home", "خانه", R.drawable.ic_nav_home),
    Tab("songs", "آهنگ‌ها", R.drawable.ic_nav_music),
    Tab("videos", "ویدیوها", R.drawable.ic_nav_video),
    Tab("browser", "مرورگر", R.drawable.ic_nav_browser),
    Tab("settings", "تنظیمات", R.drawable.ic_nav_settings)
)

@Composable
fun NavaRoot(
    library: LibraryViewModel,
    player: PlayerViewModel,
    incoming: IncomingMedia? = null,
    onIncomingConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: "home"
    val state by player.state.collectAsState()
    val miniHidden by player.miniHidden.collectAsState()
    val position = rememberPlaybackPosition(player, state.isPlaying, state.mediaId)

    var hasPermission by remember { mutableStateOf(hasAnyMediaPermission(context)) }

    // Admin-configured welcome gift celebration (shown once, after sign-in).
    GiftWelcomeHost()

    // "Open with": a file handed to Nava from another app. Video files open
    // directly in the video player, songs start playing in the music player.
    LaunchedEffect(incoming?.token) {
        val media = incoming ?: return@LaunchedEffect
        val info = withContext(Dispatchers.IO) { describeIncoming(context, media) }
        runCatching {
            context.grantUriPermission(
                context.packageName,
                media.uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        if (info.isVideo) {
            player.pause()
            val intent = VideoPlayerActivity.intentForUri(context, media.uri, info.title)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
        } else {
            val track = AudioTrack(
                id = -(kotlin.math.abs(media.uri.toString().hashCode().toLong()) % 1_000_000_000L + 10L),
                uri = media.uri,
                title = info.title,
                artist = "باز شده از برنامهٔ دیگر",
                album = "",
                albumId = 0L,
                durationMs = info.durationMs,
                folder = "",
                dateAdded = System.currentTimeMillis(),
                mimeType = info.mimeType
            )
            player.playExternal(track)
            navController.navigate("player") { launchSingleTop = true }
        }
        onIncomingConsumed()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = hasAnyMediaPermission(context)
        if (hasPermission) library.refresh()
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(mediaPermissions())
        } else {
            library.refresh()
        }
    }


    // Starting a video stops the music instead of playing both at once.
    // The browsed list travels with the video so "next video" works.
    val openVideo: (ir.nava.player.data.VideoItem, List<ir.nava.player.data.VideoItem>) -> Unit =
        { video, playlist ->
            player.pause()
            context.startActivity(VideoPlayerActivity.intent(context, video, playlist))
        }

    if (!hasPermission) {
        PermissionScreen(
            onRequest = { permissionLauncher.launch(mediaPermissions()) },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    // The player, the style gallery and every settings sub-page have their
    // own header, so the tab bar and mini player step aside there.
    val showChrome = route != "editor" &&
        route != "player" &&
        route != "account" &&
        !route.startsWith("account/") &&
        route != "styles" &&
        route != "privacy" &&
        !route.startsWith("settings/")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showChrome) {
                NavaTopBar(
                    onAccount = { navController.navigate("account") { launchSingleTop = true } },
                    onPlayAll = {
                        val all = library.tracks.value
                        if (all.isNotEmpty()) {
                            player.setShuffle(false)
                            player.playTracks(all, 0)
                            navController.navigate("player") { launchSingleTop = true }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (showChrome) {
                Column {
                    // The mini player only belongs on the browsing tabs.
                    // Watching a video, opening a link or changing settings
                    // should not have music controls floating above them.
                    if (route != "videos" && route != "browser" && route != "settings") {
                        // Closing the bar removes it completely; the song keeps
                        // playing until the user pauses it. A new song brings
                        // the bar back.
                        AnimatedVisibility(
                            visible = state.hasMedia && !miniHidden,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            MiniPlayer(
                                state = state,
                                positionMs = position,
                                onExpand = {
                                    navController.navigate("player") { launchSingleTop = true }
                                },
                                onPlayPause = { player.togglePlayPause() },
                                onNext = { player.next() },
                                onClose = { player.hideMiniPlayer() },
                                onPrevious = { player.previous() }
                            )
                        }
                    }
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = route == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(if (showChrome) innerPadding else PaddingValues(0.dp))
        ) {
            composable("home") {
                HomeScreen(
                    library = library,
                    player = player,
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                    onOpenVideo = openVideo,
                    onOpenPlaylist = { name ->
                        navController.navigate("playlist/${Uri.encode(name)}")
                    },
                    onGoSongs = { navController.navigate("songs") },
                    onGoVideos = { navController.navigate("videos") },
                    onGoBrowser = { navController.navigate("browser") }
                )
            }

            composable("songs") {
                SongsScreen(
                    library = library,
                    player = player,
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                )
            }

            composable("editor") {
                ir.nava.player.ui.editor.EditorHubScreen(
                    library = library,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("videos") {
                VideosScreen(
                    library = library,
                    onOpenVideo = openVideo
                )
            }

            composable("browser") {
                BrowserScreen(
                    library = library,
                    player = player,
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } }
                )
            }

            composable("settings") {
                SettingsScreen(
                    library = library,
                    onOpenAccount = { navController.navigate("account") },
                    onOpenAppearance = { navController.navigate("settings/appearance") },
                    onOpenEditor = { navController.navigate("editor") },
                    onOpenAudio = { navController.navigate("settings/audio") },
                    onOpenLibrary = { navController.navigate("settings/library") },
                    onOpenSecurity = { navController.navigate("settings/security") },
                    onOpenPrivacy = { navController.navigate("settings/privacy") },
                    onOpenAbout = { navController.navigate("settings/about") },
                    onOpenAi = { navController.navigate("settings/ai") },
                    onOpenSend = { navController.navigate("account/send") { launchSingleTop = true } },
                    onOpenSync = { navController.navigate("account/sync") { launchSingleTop = true } },
                    onOpenStyles = { navController.navigate("styles") }
                )
            }

            composable("account") {
                AccountSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSend = { navController.navigate("account/send") { launchSingleTop = true } },
                    onOpenSync = { navController.navigate("account/sync") { launchSingleTop = true } },
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } }
                )
            }

            composable("account/send") {
                SendMediaScreen(
                    player = player,
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                    onOpenSync = { code ->
                        navController.navigate("account/sync/$code") { launchSingleTop = true }
                    }
                )
            }

            composable("account/sync") {
                SyncScreen(
                    player = player,
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } }
                )
            }

            composable("account/sync/{code}") { entry ->
                val syncCode = entry.arguments?.getString("code").orEmpty()
                SyncScreen(
                    player = player,
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                    initialCode = syncCode
                )
            }

            composable("settings/appearance") {
                AppearanceSettingsScreen(
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenPlayerStyles = { navController.navigate("styles") }
                )
            }

            composable("settings/audio") {
                AudioSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable("settings/library") {
                LibrarySettingsScreen(
                    library = library,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("settings/security") {
                SecuritySettingsScreen(onBack = { navController.popBackStack() })
            }

            composable("settings/privacy") {
                PrivacySettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPolicy = { navController.navigate("privacy") }
                )
            }

            composable("settings/ai") {
                AiSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable("settings/about") {
                AboutSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable("privacy") {
                PrivacyPolicyScreen(onBack = { navController.popBackStack() })
            }

            composable("styles") {
                val styleId by library.playerStyle.collectAsState()
                PlayerStylesScreen(
                    currentStyleId = styleId,
                    accent = MaterialTheme.colorScheme.primary,
                    onSelect = { id ->
                        library.setPlayerStyle(id)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable("playlist/{name}") { entry ->
                val raw = entry.arguments?.getString("name").orEmpty()
                PlaylistScreen(
                    name = Uri.decode(raw),
                    library = library,
                    player = player,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                )
            }

            composable("player") {
                PlayerScreen(
                    player = player,
                    library = library,
                    onBack = { navController.popBackStack() },
                    onOpenStyles = {
                        navController.navigate("styles") { launchSingleTop = true }
                    },
                    onOpenRoom = { code ->
                        navController.navigate("account/sync/$code") { launchSingleTop = true }
                    }
                )
            }
        }
    }
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "دسترسی به فایل‌های گوشی",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "برای دیدن آهنگ‌ها و ویدیوها، آوا به خواندن فایل‌های رسانه‌ای گوشی نیاز دارد. هیچ فایلی از گوشی خارج نمی‌شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onRequest,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("اجازه دادن")
            }
            TextButton(onClick = onOpenSettings) {
                Text("تنظیمات برنامه")
            }
        }
    }
}

private fun hasAnyMediaPermission(context: Context): Boolean {
    val audio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val video = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, audio) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, video) == PackageManager.PERMISSION_GRANTED
}

private fun mediaPermissions(): Array<String> {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }
}
