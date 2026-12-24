package ir.nava.player.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.nava.player.data.LinkEntry
import ir.nava.player.data.LinkPlaylist
import ir.nava.player.data.LinkProbe
import ir.nava.player.data.StreamPlaylist
import ir.nava.player.playback.PlayerViewModel
import ir.nava.player.ui.LibraryViewModel
import ir.nava.player.ui.theme.LocalNavaGradient
import ir.nava.player.ui.theme.LocalOnNavaGradient
import ir.nava.player.ui.theme.NavaColors
import ir.nava.player.ui.video.VideoPlayerActivity
import ir.nava.player.ui.video.faDigits
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

private val linkFilters = listOf(
    "all" to "همه",
    LinkEntry.KIND_AUDIO to "صدا",
    LinkEntry.KIND_VIDEO to "ویدیو",
    LinkEntry.KIND_HLS to "پخش زنده",
    LinkEntry.KIND_DASH to "DASH"
)

@Composable
fun BrowserScreen(
    library: LibraryViewModel,
    player: PlayerViewModel,
    onOpenPlayer: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val links by library.links.collectAsState()
    val linkPlaylists by library.linkPlaylists.collectAsState()

    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var confirmClear by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var probeInfo by remember { mutableStateOf<LinkProbe.Result?>(null) }
    var multiInput by remember { mutableStateOf("") }
    var playlistName by remember { mutableStateOf("") }
    var checkingLinks by remember { mutableStateOf(false) }
    var multiError by remember { mutableStateOf<String?>(null) }
    var expandedPlaylist by remember { mutableStateOf<String?>(null) }
    var confirmDeletePlaylist by remember { mutableStateOf<String?>(null) }

    val trimmed = input.trim()
    val kind = remember(trimmed) {
        if (trimmed.isBlank()) null else LinkEntry.detectKind(trimmed)
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val scope = rememberCoroutineScope()

    /**
     * Plays a list of internet links back-to-back in the app's existing
     * players: audio links go to the normal music player queue, video links
     * open in the normal video player with its queue controls.
     */
    fun playEntries(entries: List<LinkEntry>, startUrl: String? = null) {
        if (entries.isEmpty()) return
        val start = entries.firstOrNull { it.url == startUrl } ?: entries.first()
        val group = entries.filter { it.isAudio == start.isAudio }
        if (group.isEmpty()) return
        val index = group.indexOfFirst { it.url == start.url }.coerceAtLeast(0)
        if (start.isAudio) {
            player.playUrls(group, index)
            onOpenPlayer()
        } else {
            player.pause()
            context.startActivity(VideoPlayerActivity.intentForUrls(context, group, index))
        }
    }

    fun startPlayback(entry: LinkEntry) {
        library.addLink(entry)
        playEntries(listOf(entry))
    }

    fun addLinksFromText(rawText: String, savePlaylist: Boolean) {
        val tokens = parseLinkTokens(rawText)
        if (tokens.isEmpty()) {
            multiError = "لینکی در متن پیدا نشد. هر لینک را در یک خط جدا بچسبان."
            return
        }
        multiError = null
        checkingLinks = true
        scope.launch {
            val (resolved, skipped) = resolveLinkEntries(tokens)
            checkingLinks = false
            if (resolved.isEmpty()) {
                multiError = "هیچ لینک مستقیم صدا یا ویدیویی پیدا نشد. " +
                    "صفحه‌های وب معمولی مثل یوتیوب پخش نمی‌شوند."
                return@launch
            }
            resolved.forEach { library.addLink(it) }
            if (savePlaylist) {
                val name = playlistName.trim().ifBlank {
                    "لیست لینک ${faDigits((linkPlaylists.size + 1).toString())}"
                }
                if (library.addLinkPlaylist(name, resolved)) {
                    playlistName = ""
                    multiInput = ""
                    toast("«$name» ذخیره شد")
                } else {
                    multiError = "ذخیرهٔ لیست انجام نشد."
                }
            } else {
                multiInput = ""
                playEntries(resolved)
            }
            if (skipped > 0) {
                toast("${faDigits(skipped.toString())} لینک نامعتبر یا صفحهٔ وب نادیده گرفته شد")
            }
        }
    }

    /**
     * Checks the link first: follows redirects, reads the real content type
     * and title, then plays it in-app. Web pages (HTML) are reported clearly
     * instead of opening a black player.
     */
    fun play(rawUrl: String, titleHint: String = "") {
        val url = LinkEntry.withScheme(rawUrl)
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            error = "لینک باید با http یا https شروع شود."
            return
        }
        error = null
        probeInfo = null
        checking = true
        scope.launch {
            var target = url
            var title = titleHint.ifBlank { LinkEntry.titleFor(target) }
            // Radio stations hand out a small .pls/.xspf/.m3u file; open it first.
            if (StreamPlaylist.isPlaylistFile(target)) {
                val resolved = StreamPlaylist.resolve(target)
                if (resolved == null) {
                    error = "این فایل پلی‌لیست خوانده نشد."
                    checking = false
                    return@launch
                }
                target = resolved
                title = LinkEntry.titleFor(resolved).ifBlank { title }
            }
            val probe = LinkProbe.probe(target)
            checking = false
            if (probe == null) {
                // Server did not answer the probe (hotlink guard, timeout...).
                // If the address clearly ends in a media file, still try it.
                if (LinkEntry.hasKnownExtension(target)) {
                    val detected = LinkEntry.detectKind(target)
                    startPlayback(
                        LinkEntry(
                            url = target,
                            title = title.ifBlank { LinkEntry.titleFor(target) },
                            kind = detected,
                            mime = mimeForKind(detected)
                        )
                    )
                } else {
                    error = "به این آدرس وصل نشدیم؛ اینترنت و لینک را بررسی کن."
                }
                return@launch
            }
            if (probe.kind == LinkProbe.KIND_HTML) {
                error = "این آدرس یک صفحهٔ وب است، نه فایل مستقیم صدا یا فیلم. " +
                    "لینک مستقیم (مثل …/song.mp3 یا …/video.mp4) را وارد کن."
                return@launch
            }
            if (probe.kind == LinkProbe.KIND_ERROR && !LinkEntry.hasKnownExtension(target)) {
                error = "سرور این لینک را نداد (کد ${faDigits(probe.httpCode.toString())}). " +
                    "ممکن است لینک منقضی یا محدود شده باشد."
                return@launch
            }
            val finalKind = if (probe.kind == LinkProbe.KIND_ERROR) LinkEntry.detectKind(target) else probe.kind
            val finalTitle = probe.title?.takeIf { it.isNotBlank() } ?: title
            probeInfo = probe
            startPlayback(
                LinkEntry(
                    url = probe.finalUrl,
                    title = finalTitle.ifBlank { LinkEntry.titleFor(probe.finalUrl) },
                    kind = finalKind,
                    mime = probe.mime,
                    sizeBytes = probe.sizeBytes
                )
            )
        }
    }

    fun save(rawUrl: String) {
        val url = LinkEntry.withScheme(rawUrl)
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            error = "لینک باید با http یا https شروع شود."
            return
        }
        error = null
        library.addLink(
            LinkEntry(
                url = url,
                title = LinkEntry.titleFor(url),
                kind = LinkEntry.detectKind(url)
            )
        )
        toast("لینک ذخیره شد")
    }

    fun share(url: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "هم‌رسانی لینک"))
        }
    }

    fun openExternal(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { toast("مرورگری برای باز کردن این لینک پیدا نشد") }
    }

    fun copy(url: String) {
        clipboard.setText(AnnotatedString(url))
        toast("لینک کپی شد")
    }

    val filteredLinks = remember(links, query, filter) {
        links.filter { entry ->
            val kindOk = filter == "all" || entry.kind == filter
            val queryOk = query.isBlank() ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.url.contains(query, ignoreCase = true)
            kindOk && queryOk
        }
    }
    val filteredAudio = remember(filteredLinks) { filteredLinks.filter { it.isAudio } }
    val filteredVideo = remember(filteredLinks) { filteredLinks.filter { !it.isAudio } }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                Text(
                    text = "مرورگر لینک",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "لینک مستقیم آهنگ یا فیلم را بچسبان؛ در پلیر آهنگ و پلیر فیلم برنامه پخش می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                        probeInfo = null
                    },
                    placeholder = { Text("https://example.com/song.mp3") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        Row {
                            if (input.isNotBlank()) {
                                IconButton(onClick = {
                                    input = ""
                                    probeInfo = null
                                    error = null
                                }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "پاک کردن",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = {
                                val text = clipboard.getText()?.text.orEmpty().trim()
                                if (text.isNotEmpty()) {
                                    input = LinkEntry.withScheme(text)
                                    error = null
                                    probeInfo = null
                                } else {
                                    toast("چیزی در کلیپ‌بورد نیست")
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = "چسباندن",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (trimmed.isNotBlank() && !checking) play(trimmed)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (kind != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "تشخیص: ${kindLabel(kind)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = LinkEntry.titleFor(LinkEntry.withScheme(trimmed)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                probeInfo?.let { info ->
                    val size = formatSize(info.sizeBytes)
                    if (size != null || info.finalUrl != LinkEntry.withScheme(trimmed)) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = buildString {
                                append("بررسی لینک: ")
                                append(kindLabel(info.kind))
                                if (size != null) append(" · $size")
                                if (info.finalUrl != LinkEntry.withScheme(trimmed)) {
                                    append(" · تغییرمسیر به ${info.finalUrl}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (trimmed.isBlank() || checking) {
                                    Brush.linearGradient(
                                        listOf(
                                            NavaColors.Teal.copy(alpha = 0.35f),
                                            NavaColors.Blue.copy(alpha = 0.35f)
                                        )
                                    )
                                } else {
                                    LocalNavaGradient.current
                                }
                            )
                            .clickable(enabled = trimmed.isNotBlank() && !checking) {
                                play(trimmed)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (checking) {
                                CircularProgressIndicator(
                                    color = LocalOnNavaGradient.current,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = LocalOnNavaGradient.current
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    checking -> "در حال بررسی لینک…"
                                    kind == LinkEntry.KIND_AUDIO -> "پخش صدا"
                                    else -> "پخش ویدیو"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = LocalOnNavaGradient.current,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    SquareAction(
                        icon = Icons.Filled.BookmarkAdd,
                        description = "ذخیره در لینک‌ها",
                        enabled = trimmed.isNotBlank(),
                        onClick = { save(trimmed) }
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallAction(
                        icon = Icons.Filled.OpenInBrowser,
                        label = "مرورگر",
                        enabled = trimmed.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = { openExternal(LinkEntry.withScheme(trimmed)) }
                    )
                    SmallAction(
                        icon = Icons.Filled.ContentCopy,
                        label = "کپی",
                        enabled = trimmed.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = { copy(LinkEntry.withScheme(trimmed)) }
                    )
                    SmallAction(
                        icon = Icons.Filled.Share,
                        label = "هم‌رسانی",
                        enabled = trimmed.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            share(
                                LinkEntry.withScheme(trimmed),
                                LinkEntry.titleFor(LinkEntry.withScheme(trimmed))
                            )
                        }
                    )
                }
            }
        }

        // ---------- multi-link playlist builder ----------
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(width = 4.dp, height = 18.dp)
                            .clip(RoundedCornerShape(50))
                            .background(NavaColors.Teal)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "لیست پخش از چند لینک",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "چند لینک صدا یا فیلم را (هر کدام در یک خط) بچسبان تا پشت سر هم در " +
                        "پلیر آهنگ یا پلیر فیلم برنامه پخش شوند. این لیست‌ها فقط آدرس لینک‌ها را " +
                        "نگه می‌دارند و برای پخش به اینترنت نیاز دارند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("نام لیست (اختیاری)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = multiInput,
                    onValueChange = {
                        multiInput = it
                        multiError = null
                    },
                    placeholder = {
                        Text("https://example.com/song1.mp3\nhttps://example.com/song2.mp3")
                    },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                val multiTokens = remember(multiInput) { parseLinkTokens(multiInput) }
                if (multiTokens.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${faDigits(multiTokens.size.toString())} لینک شناسایی شد",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                multiError?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val enabled = multiTokens.isNotEmpty() && !checkingLinks
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (enabled) LocalNavaGradient.current
                                else Brush.linearGradient(
                                    listOf(
                                        NavaColors.Teal.copy(alpha = 0.35f),
                                        NavaColors.Blue.copy(alpha = 0.35f)
                                    )
                                )
                            )
                            .clickable(enabled = enabled) {
                                addLinksFromText(multiInput, false)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (checkingLinks) {
                                CircularProgressIndicator(
                                    color = LocalOnNavaGradient.current,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = LocalOnNavaGradient.current
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (checkingLinks) "بررسی لینک‌ها…" else "پخش پشت‌سرهم",
                                style = MaterialTheme.typography.titleSmall,
                                color = LocalOnNavaGradient.current,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable(enabled = enabled) {
                                addLinksFromText(multiInput, true)
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = null,
                                tint = if (enabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "ذخیره لیست",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SmallAction(
                    icon = Icons.Filled.ContentPaste,
                    label = "چسباندن چند لینک از کلیپ‌بورد",
                    enabled = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val text = clipboard.getText()?.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            multiInput = text
                            multiError = null
                        } else {
                            toast("چیزی در کلیپ‌بورد نیست")
                        }
                    }
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { helpOpen = !helpOpen }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 4.dp, height = 18.dp)
                            .clip(RoundedCornerShape(50))
                            .background(NavaColors.Teal)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "چه لینکی کار می‌کند؟",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    val chevron by animateFloatAsState(if (helpOpen) 180f else 0f, label = "helpChevron")
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = if (helpOpen) "بستن راهنما" else "باز کردن راهنما",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(chevron)
                    )
                }
                AnimatedVisibility(
                    visible = helpOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Text(
                        text = "لینک مستقیم فایل صوتی (MP3، M4A، FLAC، OGG، WAV) یا ویدیویی " +
                            "(MP4، MKV، WebM، MOV)، پخش‌های HLS با پسوند m3u8 یا DASH با پسوند mpd، " +
                            "و پلی‌لیست‌های رادیو با پسوند pls، xspf یا m3u. آوا پیش از پخش خودِ لینک را " +
                            "بررسی می‌کند، پس لینک‌های کوتاه‌شده و تغییرمسیرها هم درست تشخیص داده می‌شوند " +
                            "و آهنگ‌ها در همین صفحه و فیلم‌ها در پلیر داخلی همین مرورگر پخش می‌شوند. " +
                            "صفحه‌های وب معمولی مثل یوتیوب لینک مستقیم نیستند و پخش نمی‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    )
                }
            }
        }

        if (linkPlaylists.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 4.dp, height = 18.dp)
                            .clip(RoundedCornerShape(50))
                            .background(NavaColors.Teal)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "لیست‌های لینک",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${faDigits(linkPlaylists.size.toString())} لیست",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(linkPlaylists, key = { "playlist:${it.name}" }) { playlist ->
                LinkPlaylistCard(
                    playlist = playlist,
                    expanded = expandedPlaylist == playlist.name,
                    onToggleExpand = {
                        expandedPlaylist = if (expandedPlaylist == playlist.name) null else playlist.name
                    },
                    onPlayEntry = { entry -> playEntries(playlist.entries, entry.url) },
                    onPlayAudio = { playEntries(playlist.entries.filter { it.isAudio }) },
                    onPlayVideo = { playEntries(playlist.entries.filter { !it.isAudio }) },
                    onRemoveEntry = { entry ->
                        library.removeLinkPlaylistEntry(playlist.name, entry.url)
                    },
                    onDelete = { confirmDeletePlaylist = playlist.name }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 18.dp)
                        .clip(RoundedCornerShape(50))
                        .background(NavaColors.Blue)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "لینک‌های قبلی",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (links.isNotEmpty()) {
                    Text(
                        text = "${faDigits(links.size.toString())} لینک",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "پاک کردن همه",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { confirmClear = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (links.isNotEmpty()) {
            item {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("جست‌وجو در لینک‌های قبلی") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (query.isNotBlank()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "پاک کردن جست‌وجو",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        linkFilters.forEach { (value, label) ->
                            FilterChip(
                                selected = filter == value,
                                onClick = { filter = value },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        if (links.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 26.dp, horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "هنوز لینکی ذخیره نشده",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "هر لینکی را پخش کنی، خودکار همین‌جا ذخیره می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (filteredLinks.isEmpty()) {
            item {
                Text(
                    text = "لینکی با این فیلتر پیدا نشد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        if (links.isNotEmpty() && (filteredAudio.isNotEmpty() || filteredVideo.isNotEmpty())) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (filteredAudio.isNotEmpty()) {
                        SmallAction(
                            icon = Icons.Filled.MusicNote,
                            label = "پخش ${faDigits(filteredAudio.size.toString())} آهنگ پشت‌سرهم در پلیر آهنگ",
                            enabled = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { playEntries(filteredAudio) }
                        )
                    }
                    if (filteredVideo.isNotEmpty()) {
                        SmallAction(
                            icon = Icons.Filled.Videocam,
                            label = "پخش ${faDigits(filteredVideo.size.toString())} ویدیو پشت‌سرهم در پلیر فیلم",
                            enabled = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { playEntries(filteredVideo) }
                        )
                    }
                }
            }
        }

        items(filteredLinks, key = { it.url }) { entry ->
            LinkRow(
                entry = entry,
                onPlay = { playEntries(listOf(entry)) },
                onPlayFromHere = { playEntries(filteredLinks, entry.url) },
                onCopy = { copy(entry.url) },
                onShare = { share(entry.url, entry.title) },
                onOpenExternal = { openExternal(entry.url) },
                onDelete = { library.removeLink(entry.url) }
            )
        }
    }

    confirmDeletePlaylist?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmDeletePlaylist = null },
            title = { Text("این لیست حذف شود؟") },
            text = {
                Text(
                    text = "لیست «$name» حذف می‌شود. لینک‌های قبلی و فایل‌های گوشی دست‌نخورده می‌مانند.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    library.deleteLinkPlaylist(name)
                    if (expandedPlaylist == name) expandedPlaylist = null
                    confirmDeletePlaylist = null
                }) {
                    Text("حذف کن", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePlaylist = null }) { Text("انصراف") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("همهٔ لینک‌ها پاک شوند؟") },
            text = {
                Text(
                    "همهٔ لینک‌های ذخیره‌شده از این لیست حذف می‌شوند. فایل‌های گوشی دست‌نخورده می‌مانند.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    library.clearLinks()
                    confirmClear = false
                }) {
                    Text("پاک کن", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun LinkPlaylistCard(
    playlist: LinkPlaylist,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPlayEntry: (LinkEntry) -> Unit,
    onPlayAudio: () -> Unit,
    onPlayVideo: () -> Unit,
    onRemoveEntry: (LinkEntry) -> Unit,
    onDelete: () -> Unit
) {
    val audioCount = playlist.entries.count { it.isAudio }
    val videoCount = playlist.entries.size - audioCount
    var menu by remember { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "playlistChevron")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("${faDigits(playlist.entries.size.toString())} لینک")
                        if (audioCount > 0) append(" · ${faDigits(audioCount.toString())} صدا")
                        if (videoCount > 0) append(" · ${faDigits(videoCount.toString())} ویدیو")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "گزینه‌های لیست",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("حذف لیست", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menu = false
                            onDelete()
                        }
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "بستن لیست" else "باز کردن لیست",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevron)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (audioCount > 0) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(LocalNavaGradient.current)
                        .clickable { onPlayAudio() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = LocalOnNavaGradient.current,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (videoCount == 0) "پخش پشت‌سرهم"
                            else "پخش ${faDigits(audioCount.toString())} آهنگ",
                            style = MaterialTheme.typography.labelLarge,
                            color = LocalOnNavaGradient.current,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (videoCount > 0) {
                val videoTint = if (audioCount > 0) MaterialTheme.colorScheme.onSurface
                else LocalOnNavaGradient.current
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            if (audioCount > 0) {
                                SolidColor(MaterialTheme.colorScheme.surfaceContainerHighest)
                            } else {
                                LocalNavaGradient.current
                            }
                        )
                        .clickable { onPlayVideo() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = videoTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (audioCount == 0) "پخش پشت‌سرهم"
                            else "پخش ${faDigits(videoCount.toString())} ویدیو",
                            style = MaterialTheme.typography.labelLarge,
                            color = videoTint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
                playlist.entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPlayEntry(entry) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (entry.isAudio) Icons.Filled.MusicNote
                            else Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onRemoveEntry(entry) }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "حذف از لیست",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkRow(
    entry: LinkEntry,
    onPlay: () -> Unit,
    onPlayFromHere: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onPlay() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (entry.isAudio) Icons.Filled.MusicNote
                else Icons.Filled.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatSize(entry.sizeBytes)?.let { "${entry.url} · $it" } ?: entry.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = entry.kindLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "گزینه‌های لینک",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = {
                        Text(if (entry.isAudio) "پخش در پلیر آهنگ" else "پخش در پلیر فیلم")
                    },
                    leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    onClick = {
                        menu = false
                        onPlay()
                    }
                )
                DropdownMenuItem(
                    text = { Text("پخش پشت‌سرهم از این لینک") },
                    leadingIcon = { Icon(Icons.Filled.QueueMusic, contentDescription = null) },
                    onClick = {
                        menu = false
                        onPlayFromHere()
                    }
                )
                DropdownMenuItem(
                    text = { Text("کپی لینک") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    onClick = {
                        menu = false
                        onCopy()
                    }
                )
                DropdownMenuItem(
                    text = { Text("هم‌رسانی") },
                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                    onClick = {
                        menu = false
                        onShare()
                    }
                )
                DropdownMenuItem(
                    text = { Text("باز کردن در مرورگر") },
                    leadingIcon = { Icon(Icons.Filled.OpenInBrowser, contentDescription = null) },
                    onClick = {
                        menu = false
                        onOpenExternal()
                    }
                )
                DropdownMenuItem(
                    text = { Text("حذف از لیست", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun SquareAction(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}

@Composable
private fun SmallAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint
        )
    }
}

private val linkTokenRegex = Regex("https?://[^\\s,;\"'<>]+", RegexOption.IGNORE_CASE)

/** Pulls every http(s) link out of pasted text, keeping their order and dropping repeats. */
private fun parseLinkTokens(rawText: String): List<String> =
    linkTokenRegex.findAll(rawText)
        .map { it.value.trimEnd('.', ')', ']', '،', '؛') }
        .filter { it.length > 8 }
        .distinct()
        .toList()

/**
 * Checks every pasted link at once and returns the playable media links plus
 * how many links were web pages or unreachable. Nothing is stored or sent
 * anywhere except the address the user pasted itself.
 */
private suspend fun resolveLinkEntries(tokens: List<String>): Pair<List<LinkEntry>, Int> {
    if (tokens.isEmpty()) return emptyList<LinkEntry>() to 0
    val results = coroutineScope {
        tokens.map { token -> async { resolveOneLink(token) } }.awaitAll()
    }
    val resolved = results.filterNotNull()
    return resolved to (tokens.size - resolved.size)
}

private suspend fun resolveOneLink(rawUrl: String): LinkEntry? {
    var target = LinkEntry.withScheme(rawUrl)
    var title = LinkEntry.titleFor(target)
    if (StreamPlaylist.isPlaylistFile(target)) {
        val resolved = StreamPlaylist.resolve(target) ?: return null
        target = resolved
        title = LinkEntry.titleFor(resolved).ifBlank { title }
    }
    val probe = LinkProbe.probe(target)
    if (probe == null) {
        if (!LinkEntry.hasKnownExtension(target)) return null
        val kind = LinkEntry.detectKind(target)
        return LinkEntry(url = target, title = title, kind = kind, mime = mimeForKind(kind))
    }
    if (probe.kind == LinkProbe.KIND_HTML) return null
    if (probe.kind == LinkProbe.KIND_ERROR && !LinkEntry.hasKnownExtension(target)) return null
    val kind = if (probe.kind == LinkProbe.KIND_ERROR) LinkEntry.detectKind(target) else probe.kind
    val finalTitle = probe.title?.takeIf { it.isNotBlank() } ?: title
    return LinkEntry(
        url = probe.finalUrl,
        title = finalTitle.ifBlank { LinkEntry.titleFor(probe.finalUrl) },
        kind = kind,
        mime = probe.mime ?: mimeForKind(kind),
        sizeBytes = probe.sizeBytes
    )
}

private fun kindLabel(kind: String): String = when (kind) {
    LinkEntry.KIND_AUDIO -> "فایل صوتی"
    LinkEntry.KIND_HLS -> "پخش زنده/چندتکه HLS"
    LinkEntry.KIND_DASH -> "پخش DASH"
    LinkProbe.KIND_HTML -> "صفحهٔ وب"
    else -> "فایل ویدیویی"
}

private fun mimeForKind(kind: String): String? = when (kind) {
    LinkEntry.KIND_HLS -> "application/x-mpegURL"
    LinkEntry.KIND_DASH -> "application/dash+xml"
    else -> null
}

private fun formatSize(bytes: Long?): String? {
    if (bytes == null || bytes <= 0L) return null
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        faDigits(String.format(Locale.US, "%.1f", mb)) + " مگابایت"
    } else {
        faDigits(String.format(Locale.US, "%.0f", bytes / 1024.0)) + " کیلوبایت"
    }
}
