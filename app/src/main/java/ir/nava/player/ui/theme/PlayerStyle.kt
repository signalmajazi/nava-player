package ir.nava.player.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Visual skins for the full-screen music player. Each one changes the
 * backdrop, the cover treatment and the shape of the controls, the way
 * MIUI-style player themes do.
 */
enum class PlayerStyle(
    val id: Int,
    val label: String,
    val description: String
) {
    GLOW(0, "نورانی", "کاور گرد با هالهٔ نرم و پس‌زمینهٔ رنگارنگ"),
    VINYL(1, "وینیل", "کاور به شکل صفحهٔ گرام با پس‌زمینهٔ تیره"),
    CASSETTE(2, "نوار کاست", "قاب کاست با نوار رنگی وسط و کنترل‌های ساده"),
    COMPACT(3, "CD", "کاور دایره‌ای براق با حلقهٔ نور و فضای تیره"),
    MINIMAL(4, "مینیمال", "کاور بزرگ و تمیز با فضای خالی و کنترل‌های آرام"),
    NEON(5, "نئون", "قاب تیره با نور نئونی متحرک دور کاور"),
    DJ(6, "دی‌جی", "نورها، پرتوها و نوارهای اکولایزر با صدای آهنگ بالا و پایین می‌شوند"),
    HALO(7, "حلقهٔ نور", "کاور دایره‌ای داخل حلقه‌ای از نورهای نقطه‌ای که با صدای آهنگ روشن می‌شوند"),
    RGB(8, "نور رنگی", "همان حلقهٔ نور با کاور دایره‌ای و نورهایی که بین قرمز، سبز و آبی می‌چرخند");

    companion object {
        fun fromId(id: Int): PlayerStyle =
            entries.firstOrNull { it.id == id } ?: GLOW
    }
}

/** Shape and size details the player needs for a given skin. */
data class PlayerLayout(
    val coverWidthFraction: Float,
    val coverCorner: Dp,
    val circularCover: Boolean,
    val blurBackground: Boolean,
    val scrimAlpha: Float,
    val showVinylRings: Boolean,
    val showCassetteFrame: Boolean
)

fun layoutFor(style: PlayerStyle): PlayerLayout = when (style) {
    PlayerStyle.GLOW -> PlayerLayout(
        coverWidthFraction = 0.82f,
        coverCorner = 26.dp,
        circularCover = false,
        blurBackground = true,
        scrimAlpha = 0.45f,
        showVinylRings = false,
        showCassetteFrame = false
    )
    PlayerStyle.VINYL -> PlayerLayout(
        coverWidthFraction = 0.84f,
        coverCorner = 50.dp,
        circularCover = true,
        blurBackground = false,
        scrimAlpha = 0.72f,
        showVinylRings = true,
        showCassetteFrame = false
    )
    PlayerStyle.CASSETTE -> PlayerLayout(
        coverWidthFraction = 0.84f,
        coverCorner = 18.dp,
        circularCover = false,
        blurBackground = false,
        scrimAlpha = 0.6f,
        showVinylRings = false,
        showCassetteFrame = true
    )
    PlayerStyle.COMPACT -> PlayerLayout(
        coverWidthFraction = 0.72f,
        coverCorner = 50.dp,
        circularCover = true,
        blurBackground = true,
        scrimAlpha = 0.8f,
        showVinylRings = false,
        showCassetteFrame = false
    )
    PlayerStyle.MINIMAL -> PlayerLayout(
        coverWidthFraction = 0.80f,
        coverCorner = 18.dp,
        circularCover = false,
        blurBackground = false,
        scrimAlpha = 0.5f,
        showVinylRings = false,
        showCassetteFrame = false
    )
    PlayerStyle.NEON -> PlayerLayout(
        coverWidthFraction = 0.76f,
        coverCorner = 28.dp,
        circularCover = false,
        blurBackground = true,
        scrimAlpha = 0.82f,
        showVinylRings = false,
        showCassetteFrame = false
    )
    PlayerStyle.DJ -> PlayerLayout(
        coverWidthFraction = 0.70f,
        coverCorner = 26.dp,
        circularCover = true,
        blurBackground = true,
        scrimAlpha = 0.74f,
        showVinylRings = false,
        showCassetteFrame = false
    )
    PlayerStyle.HALO -> PlayerLayout(
        coverWidthFraction = 0.78f,
        coverCorner = 50.dp,
        circularCover = true,
        blurBackground = false,
        scrimAlpha = 0.80f,
        showVinylRings = false,
        showCassetteFrame = false
    )
    PlayerStyle.RGB -> PlayerLayout(
        coverWidthFraction = 0.78f,
        coverCorner = 50.dp,
        circularCover = true,
        blurBackground = false,
        scrimAlpha = 0.82f,
        showVinylRings = false,
        showCassetteFrame = false
    )
}

/**
 * Everything the player draws on top of a skin's backdrop. Dark skins keep
 * white text no matter which app theme is active, so a skin never ends up
 * with black text on a black backdrop.
 */
data class PlayerSkin(
    val backdrop: Brush,
    val scrim: Color,
    val onColor: Color,
    val mutedColor: Color,
    val chipColor: Color,
    val trackColor: Color,
    val panelColor: Color,
    val tileColor: Color,
    val dark: Boolean
)

/** Deep backdrop used by the dark skins. */
fun darkBackdrop(): Brush = Brush.verticalGradient(
    listOf(Color(0xFF14161C), Color(0xFF0A0C10), Color(0xFF050608))
)

/** Backdrop for the cassette skin: soft charcoal with a warm bottom. */
fun cassetteBackdrop(): Brush = Brush.verticalGradient(
    listOf(Color(0xFF1B1D22), Color(0xFF15171C), Color(0xFF101216))
)

/** Backdrop for the bright glow skin, tinted by the current accent. */
fun glowBackdrop(accent: Color, background: Color): Brush = Brush.verticalGradient(
    listOf(accent.copy(alpha = 0.30f), background, background)
)

/** Flat backdrop for the minimal skin: the app background, barely tinted. */
fun minimalBackdrop(accent: Color, background: Color): Brush = Brush.verticalGradient(
    listOf(accent.copy(alpha = 0.10f), background, background)
)

/** Dark backdrop for the neon skin, with the accent bleeding in at the top. */
fun neonBackdrop(accent: Color): Brush = Brush.verticalGradient(
    listOf(accent.copy(alpha = 0.22f), Color(0xFF0B0E14), Color(0xFF05070B))
)

/** Dark backdrop for the halo skin: near black with a cool glow up top. */
fun haloBackdrop(accent: Color): Brush = Brush.verticalGradient(
    listOf(
        accent.copy(alpha = 0.16f).compositeOver(Color(0xFF0D1117)),
        Color(0xFF080B10),
        Color(0xFF04060A)
    )
)

/** Dark backdrop for the RGB skin; the animated lights add the colour. */
fun rgbBackdrop(): Brush = Brush.verticalGradient(
    listOf(Color(0xFF120A14), Color(0xFF07090E), Color(0xFF040508))
)

/** Dark club backdrop for the DJ skin; the lights layer does the rest. */
fun djBackdrop(accent: Color): Brush = Brush.verticalGradient(
    listOf(
        Color(0xFF12081F),
        accent.copy(alpha = 0.16f).compositeOver(Color(0xFF0A0713)),
        Color(0xFF06040B)
    )
)

private val DarkOn = Color(0xFFF3F6FB)
private val DarkMuted = Color(0xFFA3ADBC)
private val DarkChip = Color(0xFF232833)
private val DarkTrack = Color(0xFF3A4150)
private val DarkPanel = Color(0xFF151920)
private val DarkTile = Color(0xFF232A36)

/**
 * Resolves the colours that sit on top of the skin. [onBackground],
 * [mutedColor] and [chipColor] come from the active Material theme and are
 * only used by the glow skin, which follows the app's light/dark mode.
 */
fun skinFor(
    style: PlayerStyle,
    accent: Color,
    background: Color,
    onBackground: Color,
    mutedColor: Color,
    chipColor: Color
): PlayerSkin = when (style) {
    PlayerStyle.GLOW -> PlayerSkin(
        backdrop = glowBackdrop(accent, background),
        scrim = background,
        onColor = onBackground,
        mutedColor = mutedColor,
        chipColor = chipColor,
        trackColor = mutedColor.copy(alpha = 0.28f),
        panelColor = chipColor,
        tileColor = background,
        dark = background.luminance() < 0.4f
    )
    PlayerStyle.VINYL -> PlayerSkin(
        backdrop = darkBackdrop(),
        scrim = Color(0xFF05070A),
        onColor = DarkOn,
        mutedColor = DarkMuted,
        chipColor = DarkChip,
        trackColor = DarkTrack,
        panelColor = DarkPanel,
        tileColor = DarkTile,
        dark = true
    )
    PlayerStyle.CASSETTE -> PlayerSkin(
        backdrop = cassetteBackdrop(),
        scrim = Color(0xFF0A0C0F),
        onColor = DarkOn,
        mutedColor = DarkMuted,
        chipColor = DarkChip,
        trackColor = DarkTrack,
        panelColor = DarkPanel,
        tileColor = DarkTile,
        dark = true
    )
    PlayerStyle.COMPACT -> PlayerSkin(
        backdrop = darkBackdrop(),
        scrim = Color(0xFF05070A),
        onColor = DarkOn,
        mutedColor = DarkMuted,
        chipColor = DarkChip,
        trackColor = DarkTrack,
        panelColor = DarkPanel,
        tileColor = DarkTile,
        dark = true
    )
    PlayerStyle.MINIMAL -> PlayerSkin(
        backdrop = minimalBackdrop(accent, background),
        scrim = background,
        onColor = onBackground,
        mutedColor = mutedColor,
        chipColor = chipColor,
        trackColor = mutedColor.copy(alpha = 0.24f),
        panelColor = chipColor,
        tileColor = background,
        dark = background.luminance() < 0.4f
    )
    PlayerStyle.NEON -> PlayerSkin(
        backdrop = neonBackdrop(accent),
        scrim = Color(0xFF05070B),
        onColor = DarkOn,
        mutedColor = DarkMuted,
        chipColor = Color(0xFF161B26),
        trackColor = Color(0xFF2A3342),
        panelColor = Color(0xFF0F131B),
        tileColor = Color(0xFF1A2331),
        dark = true
    )
    PlayerStyle.DJ -> PlayerSkin(
        backdrop = djBackdrop(accent),
        scrim = Color(0xFF06040B),
        onColor = DarkOn,
        mutedColor = Color(0xFFB6B0C8),
        chipColor = Color(0xFF1B1430),
        trackColor = Color(0xFF342A4D),
        panelColor = Color(0xFF120D20),
        tileColor = Color(0xFF1E1733),
        dark = true
    )
    PlayerStyle.HALO -> PlayerSkin(
        backdrop = haloBackdrop(accent),
        scrim = Color(0xFF05070A),
        onColor = DarkOn,
        mutedColor = DarkMuted,
        chipColor = Color(0xFF1C222B),
        trackColor = Color(0xFF333B48),
        panelColor = Color(0xFF10141B),
        tileColor = Color(0xFF1A2029),
        dark = true
    )
    PlayerStyle.RGB -> PlayerSkin(
        backdrop = rgbBackdrop(),
        scrim = Color(0xFF040508),
        onColor = DarkOn,
        mutedColor = Color(0xFFB3B8C6),
        chipColor = Color(0xFF1B1F28),
        trackColor = Color(0xFF30343F),
        panelColor = Color(0xFF0D1016),
        tileColor = Color(0xFF171B23),
        dark = true
    )
}
