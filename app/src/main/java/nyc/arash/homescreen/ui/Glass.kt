package nyc.arash.homescreen.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import android.os.Environment
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** One layered wave. Heights are fractions of the screen; the curve runs left to right. */
internal class Ribbon(val y0: Float, val c1: Float, val c2: Float, val y1: Float, val crest: Color, val trough: Color)

/**
 * Procedural wallpapers: soft color fields under layered waves. Drawn, never bundled,
 * so the APK stays small and the art scales to any panel.
 */
internal enum class Wallpaper(
    val label: String,
    val base: List<Color>,
    val glows: List<Triple<Offset, Float, Color>>,
    val ribbons: List<Ribbon>,
    /** Dark tint that frosted panels take from this wallpaper. */
    val panel: List<Color>,
) {
    DUSK(
        "Dusk",
        listOf(Color(0xFF1B1F5E), Color(0xFF5B2A86), Color(0xFFC2436B)),
        listOf(
            Triple(Offset(.16f, .08f), .62f, Color(0xFF4B6BFF)),
            Triple(Offset(.92f, .12f), .55f, Color(0xFFFF8A5B)),
            Triple(Offset(.55f, .95f), .7f, Color(0xFF7A2CBF)),
        ),
        listOf(
            Ribbon(.50f, .26f, .74f, .40f, Color(0xB3FF9E6D), Color(0x33C2436B)),
            Ribbon(.62f, .44f, .86f, .52f, Color(0xB3E0559A), Color(0x337A2CBF)),
            Ribbon(.74f, .60f, .96f, .66f, Color(0xC07A3FD0), Color(0x4D2B1B6B)),
            Ribbon(.86f, .78f, 1.02f, .80f, Color(0xD92A2470), Color(0xE6120F38)),
        ),
        listOf(Color(0xFF2A2163), Color(0xFF3A1D5C), Color(0xFF1B1440)),
    ),
    TIDE(
        "Tide",
        listOf(Color(0xFF062A5C), Color(0xFF0B5FA8), Color(0xFF1FA3C8)),
        listOf(
            Triple(Offset(.12f, .1f), .6f, Color(0xFF3D7BFF)),
            Triple(Offset(.9f, .2f), .55f, Color(0xFF41E0D0)),
            Triple(Offset(.5f, 1f), .7f, Color(0xFF3B2FB8)),
        ),
        listOf(
            Ribbon(.46f, .66f, .28f, .44f, Color(0xB35FE3E0), Color(0x331FA3C8)),
            Ribbon(.58f, .80f, .42f, .56f, Color(0xB32F8FE8), Color(0x330B5FA8)),
            Ribbon(.72f, .92f, .58f, .68f, Color(0xC04A4FD6), Color(0x4D1B2A7A)),
            Ribbon(.84f, 1.0f, .76f, .82f, Color(0xD912235E), Color(0xE6081233)),
        ),
        listOf(Color(0xFF0E2F5E), Color(0xFF0D2450), Color(0xFF0A1838)),
    ),
    EMBER(
        "Ember",
        listOf(Color(0xFF3A0F4A), Color(0xFFB02A4A), Color(0xFFF08A3C)),
        listOf(
            Triple(Offset(.1f, .15f), .6f, Color(0xFFFF5E62)),
            Triple(Offset(.88f, .08f), .55f, Color(0xFFFFC857)),
            Triple(Offset(.45f, 1f), .7f, Color(0xFF5A189A)),
        ),
        listOf(
            Ribbon(.44f, .30f, .70f, .50f, Color(0xB3FFC46B), Color(0x33F08A3C)),
            Ribbon(.58f, .46f, .84f, .60f, Color(0xB3FF6B5E), Color(0x33B02A4A)),
            Ribbon(.72f, .62f, .96f, .70f, Color(0xC0B5318A), Color(0x4D4A1466)),
            Ribbon(.85f, .80f, 1.02f, .82f, Color(0xD93A1050), Color(0xE61A0828)),
        ),
        listOf(Color(0xFF4A173F), Color(0xFF3A1240), Color(0xFF1F0B2B)),
    ),
    AURORA(
        "Aurora",
        listOf(Color(0xFF052B3A), Color(0xFF0F6E6A), Color(0xFF6BCB77)),
        listOf(
            Triple(Offset(.15f, .1f), .6f, Color(0xFF1FB6A6)),
            Triple(Offset(.9f, .15f), .55f, Color(0xFFB8F26B)),
            Triple(Offset(.5f, 1f), .7f, Color(0xFF1E4FA8)),
        ),
        listOf(
            Ribbon(.48f, .68f, .30f, .42f, Color(0xB3C4F58A), Color(0x336BCB77)),
            Ribbon(.60f, .82f, .46f, .56f, Color(0xB33FD0A8), Color(0x330F6E6A)),
            Ribbon(.73f, .94f, .60f, .70f, Color(0xC01F86B8), Color(0x4D103F6B)),
            Ribbon(.85f, 1.0f, .78f, .83f, Color(0xD90B2E4D), Color(0xE606182B)),
        ),
        listOf(Color(0xFF0C3A44), Color(0xFF0B2E40), Color(0xFF081B2C)),
    ),
    GRAPHITE(
        "Graphite",
        listOf(Color(0xFF16181D), Color(0xFF2B3038), Color(0xFF4A5260)),
        listOf(
            Triple(Offset(.15f, .1f), .6f, Color(0xFF5A6578)),
            Triple(Offset(.9f, .15f), .55f, Color(0xFF8A93A6)),
            Triple(Offset(.5f, 1f), .7f, Color(0xFF20242C)),
        ),
        listOf(
            Ribbon(.46f, .30f, .72f, .48f, Color(0x99A4ADBD), Color(0x264A5260)),
            Ribbon(.60f, .46f, .86f, .60f, Color(0x99717A8C), Color(0x262B3038)),
            Ribbon(.73f, .62f, .96f, .70f, Color(0xB3454C5A), Color(0x4D20242C)),
            Ribbon(.85f, .80f, 1.02f, .82f, Color(0xD91E2229), Color(0xE60D0F13)),
        ),
        listOf(Color(0xFF2A2E36), Color(0xFF22262D), Color(0xFF16181D)),
    );

    companion object {
        fun named(name: String?): Wallpaper = entries.firstOrNull { it.name == name } ?: DUSK
    }
}

/** Dark tint frosted panels take from whatever is behind them. */
internal val LocalPanelTint = staticCompositionLocalOf { Wallpaper.DUSK.panel }

/** An image the viewer copied to this TV. The app itself ships only drawn wallpapers. */
internal class PhotoWallpaper(val file: File) {
    val id: String get() = file.name
    val label: String get() = file.nameWithoutExtension.replace('-', ' ').replace('_', ' ')
}

internal class LoadedPhoto(val image: ImageBitmap, val tint: List<Color>)

/**
 * The chosen wallpaper stays on this TV. Photos are read from Pictures/HomeScreen, the one place a
 * computer can copy files to over adb; without the storage permission the list is simply empty.
 */
internal class WallpaperStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    @Suppress("DEPRECATION")
    private val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "HomeScreen")

    fun load(): Wallpaper = Wallpaper.named(preferences.getString("wallpaper", null))
    fun save(wallpaper: Wallpaper) { preferences.edit().putString("wallpaper", wallpaper.name).remove("photo").apply() }

    /** File name of the chosen photo, or null while a drawn wallpaper is showing. */
    fun loadPhoto(): String? = preferences.getString("photo", null)
    fun savePhoto(id: String) { preferences.edit().putString("photo", id).apply() }

    fun photos(): List<PhotoWallpaper> = runCatching { folder.listFiles() }.getOrNull().orEmpty()
        .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in PHOTO_TYPES }
        .sortedBy { it.name.lowercase(Locale.ROOT) }
        .map(::PhotoWallpaper)

    companion object {
        private val PHOTO_TYPES = setOf("jpg", "jpeg", "png", "webp")

        /** Decode no larger than the screen: desktop wallpapers are often 6K and would not fit in memory. */
        fun decode(file: File, maxWidth: Int = 1920): LoadedPhoto? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
            val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = sample
                inMutable = true
                // Desktop wallpapers are often Display P3; decode to sRGB once instead of converting every frame.
                if (Build.VERSION.SDK_INT >= 26) inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }) ?: return null
            val corners = Bitmap.createScaledBitmap(bitmap, 2, 2, true)
            val tint = listOf(corners.getPixel(0, 0), corners.getPixel(1, 0), corners.getPixel(1, 1))
                .map { lerp(Color(it), Color(0xFF0A0C14), .6f) }
            // Shade the pixels once here, so the screen draws one opaque image with nothing over it.
            val image = bitmap.asImageBitmap()
            val area = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), area) { drawRect(ReadabilityShade) }
            LoadedPhoto(image.onGpu(), tint)
        }.getOrNull()
    }
}

/**
 * Full-screen wallpaper, painted once into a bitmap. Scrolling redraws the whole screen every
 * frame, and nine gradient layers per frame is more than a Fire TV GPU can fill; one blit is not.
 */
internal fun Modifier.wallpaper(wallpaper: Wallpaper): Modifier = drawWithCache {
    val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) { paintWallpaper(wallpaper) }
    val finished = image.onGpu()
    onDrawBehind { drawImage(finished) }
}

/**
 * Moves finished pixels into GPU memory as an immutable texture, so drawing them each frame
 * uploads and converts nothing. Older systems keep the ordinary bitmap.
 */
internal fun ImageBitmap.onGpu(): ImageBitmap =
    if (Build.VERSION.SDK_INT < 26) this
    else runCatching { asAndroidBitmap().copy(Bitmap.Config.HARDWARE, false)?.asImageBitmap() }.getOrNull() ?: this

private fun DrawScope.paintWallpaper(wallpaper: Wallpaper) {
    val w = size.width
    val h = size.height
    val base = Brush.linearGradient(wallpaper.base, Offset(0f, 0f), Offset(w, h))
    val glows = wallpaper.glows.map { (center, radius, color) ->
        Brush.radialGradient(listOf(color.copy(alpha = .75f), Color.Transparent), Offset(center.x * w, center.y * h), radius * w)
    }
    val ribbons = wallpaper.ribbons.map { r ->
        val path = Path().apply {
            moveTo(-.05f * w, r.y0 * h)
            cubicTo(.30f * w, r.c1 * h, .68f * w, r.c2 * h, 1.05f * w, r.y1 * h)
            lineTo(1.05f * w, 1.1f * h)
            lineTo(-.05f * w, 1.1f * h)
            close()
        }
        val top = minOf(r.y0, r.c1, r.c2, r.y1) * h
        path to Brush.verticalGradient(listOf(r.crest, r.trough), top, top + .42f * h)
    }
    drawRect(base)
    glows.forEach { drawRect(it) }
    ribbons.forEach { (path, brush) -> drawPath(path, brush) }
    drawRect(ReadabilityShade)
}

/** Keeps headings and tile labels readable over bright art. Baked into every background. */
private val ReadabilityShade = Brush.verticalGradient(listOf(Color(0x40050814), Color(0x26050814), Color(0x8C050814)))

/** Rim light: bright where light lands on the top-left edge, faint through the middle. */
internal val GlassRim = Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x1FFFFFFF), Color(0x12FFFFFF), Color(0x4DFFFFFF)))
internal val GlassSheen = Brush.verticalGradient(listOf(Color(0x30FFFFFF), Color(0x0AFFFFFF), Color.Transparent, Color(0x14000000)))

/** Translucent control surface. [strength] scales the white tint: 1 for resting controls. */
internal fun Modifier.glass(shape: Shape, strength: Float = 1f): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .20f * strength), Color.White.copy(alpha = .09f * strength))))
    .border(1.dp, GlassRim, shape)

/** Frosted sheet for dialogs. Takes its tint from the wallpaper so it reads as glass above it. */
internal fun Modifier.glassPanel(shape: Shape = RoundedCornerShape(28.dp)): Modifier = composed {
    val tint = LocalPanelTint.current
    this.clip(shape)
        .background(Brush.linearGradient(tint.map { it.copy(alpha = .965f) }))
        .background(Brush.verticalGradient(listOf(Color(0x24FFFFFF), Color(0x0AFFFFFF), Color(0x05FFFFFF))))
        .border(1.dp, GlassRim, shape)
}

private val WorldCities = listOf(
    "New York" to ZoneId.of("America/New_York"),
    "Austin" to ZoneId.of("America/Chicago"),
    "Manila" to ZoneId.of("Asia/Manila"),
)

/** Other cities' time in one glass capsule. A weekday appears only when their date differs from here. */
@Composable
internal fun WorldClock(now: LocalDateTime, modifier: Modifier = Modifier) {
    val here = now.atZone(ZoneId.systemDefault())
    Row(
        modifier.glass(RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WorldCities.forEachIndexed { index, (city, zone) ->
            if (index > 0) Box(Modifier.width(1.dp).height(14.dp).background(Color(0x33FFFFFF)))
            val there = here.withZoneSameInstant(zone)
            val (time, period) = formatHM(there.toLocalDateTime(), hour12 = true)
            val day = if (there.toLocalDate() != here.toLocalDate()) " " + there.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) else ""
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(city, color = Color(0xCCFFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                Text("$time $period$day", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
