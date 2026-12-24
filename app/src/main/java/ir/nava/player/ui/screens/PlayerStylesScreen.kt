package ir.nava.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.nava.player.ui.components.PlayerCoverArt
import ir.nava.player.ui.theme.PlayerSkin
import ir.nava.player.ui.theme.PlayerStyle
import ir.nava.player.ui.theme.onGradientColor
import ir.nava.player.ui.theme.skinFor

/**
 * Full-screen style gallery: one large live preview per page, its name
 * underneath and an Apply button, matching how MIUI-style players present
 * themes. Applying a style closes the gallery and restyles the player.
 */
@Composable
fun PlayerStylesScreen(
    currentStyleId: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    onBack: () -> Unit
) {
    val styles = remember { PlayerStyle.entries }
    val startIndex = styles.indexOfFirst { it.id == currentStyleId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startIndex) { styles.size }
    val page = styles[pagerState.currentPage]
    val alreadyActive = page.id == currentStyleId

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "سبک‌های پخش",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "برای دیدن بقیه، کنار بکش",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 40.dp),
            pageSpacing = 16.dp,
            modifier = Modifier.weight(1f)
        ) { index ->
            StylePage(
                style = styles[index],
                accent = accent,
                active = styles[index].id == currentStyleId
            )
        }

        // Page dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            styles.forEachIndexed { index, _ ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (index == pagerState.currentPage) 9.dp else 7.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == pagerState.currentPage) accent
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        Text(
            text = page.label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            textAlign = TextAlign.Center
        )
        Text(
            text = page.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 2.dp),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(14.dp))

        // Apply button, like the reference design
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .height(54.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (alreadyActive) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.onBackground
                )
                .clickable { onSelect(page.id) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (alreadyActive) "همین سبک فعال است" else "اعمال این سبک",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (alreadyActive) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.background
            )
        }

        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun StylePage(style: PlayerStyle, accent: Color, active: Boolean) {
    val skin = skinFor(
        style = style,
        accent = accent,
        background = MaterialTheme.colorScheme.background,
        onBackground = MaterialTheme.colorScheme.onBackground,
        mutedColor = MaterialTheme.colorScheme.onSurfaceVariant,
        chipColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(26.dp))
            .background(skin.backdrop)
            .border(
                width = if (active) 2.5.dp else 1.dp,
                color = if (active) accent else skin.onColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(26.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                // The gallery keeps the previews spinning so the motion is
                // visible before a style is applied.
                PlayerCoverArt(
                    style = style,
                    artworkUri = null,
                    accent = accent,
                    modifier = Modifier.fillMaxSize(0.96f),
                    corner = 24.dp,
                    playing = true
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "نمونه آهنگ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = skin.onColor
                    )
                    Text(
                        text = "آوا پلیر",
                        style = MaterialTheme.typography.labelSmall,
                        color = skin.mutedColor
                    )
                }
                Icon(
                    imageVector = Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    tint = skin.mutedColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            PreviewProgress(skin = skin, accent = accent)

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Repeat,
                    contentDescription = null,
                    tint = skin.mutedColor,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = null,
                    tint = skin.onColor,
                    modifier = Modifier.size(22.dp)
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = null,
                        tint = onGradientColor(accent),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = null,
                    tint = skin.onColor,
                    modifier = Modifier.size(22.dp)
                )
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = null,
                    tint = skin.mutedColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = onGradientColor(accent),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PreviewProgress(skin: PlayerSkin, accent: Color) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(skin.trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent)
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "۰۰:۵۶",
                style = MaterialTheme.typography.labelSmall,
                color = skin.mutedColor
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "۰۳:۳۰",
                style = MaterialTheme.typography.labelSmall,
                color = skin.mutedColor
            )
        }
    }
}
