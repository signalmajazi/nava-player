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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
    LinkEntry.KIND_HLS to "زنده",
    LinkEntry.KIND_DASH to "DASH"
)

private val linkSorts = listOf(
    "new" to "تازه‌ترین",
    "old" to "قدیمی‌ترین",
    "name" to "نام (الفبا)",
    "kind" to "نوع"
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
    var sort by remember { mutableStateOf("new") }
    var confirmClear by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var probeInfo by remember { mutableStateOf<LinkProbe.Result?>(null) }
    var multiOpen by remember { mutableStateOf(false) }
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

    /** Plays links back-to-back: audio in the music player, video in the video player. */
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
            multiError = "لینکی پیدا نشد؛ هر لینک را در یک خط جدا بچسبان."
            return
        }
        multiError = null
        checkingLinks = true
        scope.launch {
            val (resolved, skipped) = resolveLinkEntries(tokens)
            checkingLinks = false
            if (resolved.isEmpty()) {
                multiError = "هیچ لینک مستقیم صدا یا ویدیویی پیدا نشد. صفحه‌های وب معمولی پخش نمی‌شوند."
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
                    multiOpen = false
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

    /** Checks the link (redirect, content type, title) then plays it in-app. */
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
                error = "این آدرس یک صفحهٔ وب است، نه فایل مستقیم صدا یا فیلم. لینک مستقیم (مثل …/song.mp3) را وارد کن."
                return@launch
            }
            if (probe.kind == LinkProbe.KIND_ERROR && !LinkEntry.hasKnownExtension(target)) {
                error = "سرور این لینک را نداد (کد ${faDigits(probe.httpCode.toString())}). ممکن است منقضی شده باشد."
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

    val filteredLinks = remember(links, query, filter, sort) {
        val base = links.filter { entry ->
            val kindOk = filter == "all" || entry.kind == filter
            val queryOk = query.isBlank() ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.url.contains(query, ignoreCase = true)
            kindOk && queryOk
        }
        when (sort) {
            "old" -> base.reversed()
            "name" -> base.sortedBy { it.title.lowercase() }
            "kind" -> base.sortedBy { it.kindLabel }
            else -> base
        }
    }
    val filteredAudio = remember(filteredLinks) { filteredLinks.filter { it.isAudio } }
    val filteredVideo = remember(filteredLinks) { filteredLinks.filter { !it.isAudio } }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        /* ---------- compact header ---------- */
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مرورگر لینک",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "لینک مستقیم آهنگ یا فیلم را بچسبان تا در برنامه پخش شود",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (links.isNotEmpty()) {
                    CountPill(text = "${faDigits(links.size.toString())} لینک")
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = { helpOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.HelpOutline,
                        contentDescription = "راهنما",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        /* ---------- link input card ---------- */
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp)
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                        probeInfo = null
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { if (trimmed.isNotBlank() && !checking) play(trimmed) }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (input.isEmpty()) {
                                    Text(
                                        text = "https://example.com/song.mp3",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                inner()
                            }
                            if (input.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        input = ""
                                        probeInfo = null
                                        error = null
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "پاک کردن",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val text = clipboard.getText()?.text.orEmpty().trim()
                                    if (text.isNotEmpty()) {
                                        input = LinkEntry.withScheme(text)
                                        error = null
                                        probeInfo = null
                                    } else {
                                        toast("چیزی در کلیپ‌بورد نیست")
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = "چسباندن",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                )

                if (kind != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = kindLabel(kind),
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
                                append("بررسی: ")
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

                error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val playEnabled = trimmed.isNotBlank() && !checking
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (playEnabled) LocalNavaGradient.current
                                else SolidColor(MaterialTheme.colorScheme.surfaceContainerHighest)
                            )
                            .clickable(enabled = playEnabled) { play(trimmed) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tint = if (playEnabled) LocalOnNavaGradient.current
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        if (checking) {
                            CircularProgressIndicator(
                                color = tint,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                checking -> "بررسی لینک…"
                                kind == LinkEntry.KIND_AUDIO -> "پخش صدا"
                                else -> "پخش ویدیو"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = tint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SquareAction(
                        icon = Icons.Filled.BookmarkAdd,
                        description = "ذخیره در لینک‌ها",
                        enabled = trimmed.isNotBlank()
                    ) { save(trimmed) }
                    SquareAction(
                        icon = Icons.Filled.OpenInBrowser,
                        description = "باز کردن در مرورگر",
                        enabled = trimmed.isNotBlank()
                    ) { openExternal(LinkEntry.withScheme(trimmed)) }
                    SquareAction(
                        icon = Icons.Filled.ContentCopy,
                        description = "کپی لینک",
                        enabled = trimmed.isNotBlank()
                    ) { copy(LinkEntry.withScheme(trimmed)) }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { multiOpen = !multiOpen }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlaylistAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "چند لینک پشت‌سرهم یا ساخت لیست پخش",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = if (multiOpen) "بستن" else "باز کردن",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(animateFloatAsState(if (multiOpen) 180f else 0f, label = "multi").value)
                    )
                }

                AnimatedVisibility(
                    visible = multiOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactField(
                            value = playlistName,
                            onValueChange = { playlistName = it.take(40) },
                            placeholder = "نام لیست (اختیاری)",
                            singleLine = true
                        )
                        BasicTextField(
                            value = multiInput,
                            onValueChange = {
                                multiInput = it
                                multiError = null
                            },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(10.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (multiInput.isEmpty()) {
                                        Text(
                                            text = "https://example.com/song1.mp3\nhttps://example.com/song2.mp3",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        val multiTokens = remember(multiInput) { parseLinkTokens(multiInput) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (multiTokens.isEmpty()) "هر لینک در یک خط"
                                else "${faDigits(multiTokens.size.toString())} لینک شناسایی شد",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            SquareAction(
                                icon = Icons.Filled.ContentPaste,
                                description = "چسباندن متن",
                                enabled = true,
                                compact = true
                            ) {
                                val text = clipboard.getText()?.text.orEmpty().trim()
                                if (text.isNotEmpty()) {
                                    multiInput = if (multiInput.isBlank()) text else multiInput + "\n" + text
                                } else {
                                    toast("چیزی در کلیپ‌بورد نیست")
                                }
                            }
                        }
                        multiError?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallAction(
                                icon = Icons.Filled.PlayArrow,
                                label = if (checkingLinks) "در حال بررسی…" else "پخش همه",
                                enabled = multiTokens.isNotEmpty() && !checkingLinks,
                                modifier = Modifier.weight(1f)
                            ) { addLinksFromText(multiInput, false) }
                            SmallAction(
                                icon = Icons.Filled.BookmarkAdd,
                                label = "ذخیره لیست",
                                enabled = multiTokens.isNotEmpty() && !checkingLinks,
                                modifier = Modifier.weight(1f)
                            ) { addLinksFromText(multiInput, true) }
                        }
                    }
                }
            }
        }

        /* ---------- saved link playlists ---------- */
        if (linkPlaylists.isNotEmpty()) {
            item {
                SectionLine(
                    title = "لیست‌های لینک",
                    trailing = "${faDigits(linkPlaylists.size.toString())} لیست"
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    linkPlaylists.forEach { playlist ->
                        LinkPlaylistCard(
                            playlist = playlist,
                            expanded = expandedPlaylist == playlist.name,
                            onToggleExpand = {
                                expandedPlaylist = if (expandedPlaylist == playlist.name) null else playlist.name
                            },
                            onPlayEntry = { entry -> startPlayback(entry) },
                            onPlayAudio = { playEntries(playlist.entries.filter { it.isAudio }) },
                            onPlayVideo = { playEntries(playlist.entries.filter { !it.isAudio }) },
                            onRemoveEntry = { entry ->
                                library.removeLinkPlaylistEntry(playlist.name, entry.url)
                            },
                            onDelete = { confirmDeletePlaylist = playlist.name }
                        )
                    }
                }
            }
        }

        /* ---------- history header + search + filters ---------- */
        item {
            SectionLine(
                title = "لینک‌های قبلی",
                trailing = if (links.isEmpty()) null else "${faDigits(links.size.toString())} لینک"
            )
        }

        if (links.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactSearch(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f)
                        )
                        SortMenu(sort = sort, onSort = { sort = it })
                        IconButton(
                            onClick = {
                                if (filteredLinks.isNotEmpty()) playEntries(filteredLinks.shuffled())
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = "پخش تصادفی",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        linkFilters.forEach { (value, label) ->
                            FilterChip(
                                selected = filter == value,
                                onClick = { filter = value },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.height(32.dp)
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
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 22.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "هنوز لینکی ذخیره نشده",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "هر لینکی را پخش کنی، خودکار همین‌جا ذخیره می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (filteredLinks.isEmpty()) {
            item {
                Text(
                    text = "لینکی با این جست‌وجو یا فیلتر پیدا نشد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
        } else {
            if (filteredLinks.size > 1) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (filteredAudio.isNotEmpty()) {
                            SmallAction(
                                icon = Icons.Filled.MusicNote,
                                label = "پخش ${faDigits(filteredAudio.size.toString())} آهنگ",
                                enabled = true,
                                modifier = Modifier.weight(1f)
                            ) { playEntries(filteredAudio) }
                        }
                        if (filteredVideo.isNotEmpty()) {
                            SmallAction(
                                icon = Icons.Filled.Videocam,
                                label = "پخش ${faDigits(filteredVideo.size.toString())} ویدیو",
                                enabled = true,
                                modifier = Modifier.weight(1f)
                            ) { playEntries(filteredVideo) }
                        }
                    }
                }
            }
            items(filteredLinks.size) { idx ->
                val entry = filteredLinks[idx]
                LinkRow(
                    entry = entry,
                    onPlay = { startPlayback(entry) },
                    onPlayFromHere = { playEntries(filteredLinks, entry.url) },
                    onCopy = { copy(entry.url) },
                    onShare = { share(entry.url, entry.title) },
                    onOpenExternal = { openExternal(entry.url) },
                    onDelete = { library.removeLink(entry.url) }
                )
            }
            item {
                TextButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "پاک کردن همهٔ لینک‌ها",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }

    if (confirmDeletePlaylist != null) {
        val name = confirmDeletePlaylist.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmDeletePlaylist = null },
            title = { Text("این لیست حذف شود؟") },
            text = {
                Text("لیست «$name» حذف می‌شود. لینک‌های قبلی و فایل‌های گوشی دست‌نخورده می‌مانند.")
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
            text = { Text("فقط فهرست لینک‌های قبلی پاک می‌شود؛ لیست‌های ساخته‌شده و فایل‌های گوشی دست‌نخورده می‌مانند.") },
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

    if (helpOpen) {
        AlertDialog(
            onDismissRequest = { helpOpen = false },
            title = { Text("چه لینکی کار می‌کند؟") },
            text = {
                Text(
                    "لینک مستقیم فایل صوتی (MP3، M4A، FLAC، OGG، WAV) یا ویدیویی " +
                        "(MP4، MKV، WebM، M3U8 برای پخش زنده) کار می‌کند.\n\n" +
                        "صفحه‌های وب معمولی و لینک صفحهٔ پخش سایت‌ها پخش نمی‌شوند. " +
                        "برای رادیو اینترنتی، آدرس فایل M3U8 یا پلی‌لیست (M3U/PLS) را بده.\n\n" +
                        "در فهرست لینک‌ها می‌توانی جست‌وجو کنی، فیلتر بزنی، مرتب کنی، " +
                        "تصادفی پخش کنی یا چند لینک را در یک لیست پخش ذخیره کنی."
                )
            },
            confirmButton = {
                TextButton(onClick = { helpOpen = false }) { Text("فهمیدم") }
            }
        )
    }
}

/* ---------------- small reusable pieces ---------------- */

@Composable
private fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 10.dp, vertical = 11.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                inner()
            }
        }
    )
}

@Composable
private fun CompactSearch(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = "جست‌وجو در لینک‌ها",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "پاک کردن جست‌وجو",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(17.dp)
                            .clickable { onValueChange("") }
                    )
                }
            }
        }
    )
}

@Composable
private fun SortMenu(sort: String, onSort: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { open = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Sort,
                contentDescription = "مرتب‌سازی: ${linkSorts.firstOrNull { it.first == sort }?.second ?: ""}",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            linkSorts.forEach { (value, label) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            fontWeight = if (sort == value) FontWeight.Bold else FontWeight.Normal,
                            color = if (sort == value) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        open = false
                        onSort(value)
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionLine(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CountPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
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
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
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
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (audioCount > 0) {
                IconButton(onClick = onPlayAudio, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = "پخش آهنگ‌ها",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (videoCount > 0) {
                IconButton(onClick = onPlayVideo, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = "پخش ویدیوها",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "گزینه‌های لیست",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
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
                modifier = Modifier
                    .size(20.dp)
                    .rotate(chevron)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 8.dp)) {
                playlist.entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPlayEntry(entry) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (entry.isAudio) Icons.Filled.MusicNote
                            else Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodySmall,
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
                        IconButton(onClick = { onRemoveEntry(entry) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "حذف از لیست",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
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
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onPlay() }
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (entry.isAudio) Icons.Filled.MusicNote
                else Icons.Filled.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.kindLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                val meta = formatSize(entry.sizeBytes)
                if (meta != null) {
                    Text(
                        text = " · $meta",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = " · ${entry.url}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "گزینه‌های لینک",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(if (entry.isAudio) "پخش در پلیر آهنگ" else "پخش در پلیر فیلم") },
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
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(if (compact) 38.dp else 46.dp)
            .clip(RoundedCornerShape(if (compact) 12.dp else 14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(if (compact) 18.dp else 21.dp)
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
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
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
 * how many links were web pages or unreachable.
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
    LinkEntry.KIND_HLS -> "پخش زنده HLS"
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
