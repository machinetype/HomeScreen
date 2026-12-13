package nyc.arash.homescreen.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.asImageBitmap
import nyc.arash.homescreen.apps.TvApp

/** Matches the 16:9 banner art Android TV apps ship. */
internal const val TileAspect = 16f / 9f

/** Corner radius as a share of tile width: 18dp on the six-column grid of a 960dp-wide TV. */
private const val TileCornerFraction = 18f / 130.67f

internal class TileArt(val image: ImageBitmap)

/**
 * Each tile, finished and rasterized once per app: edge color or glass, artwork, sheen, rim and
 * rounded corners in one bitmap. The grid redraws every tile on every scroll frame, so a tile
 * has to cost the TV's GPU one blit rather than a clip and four blended layers.
 */
internal object TileArtCache {
    private const val WIDTH = 384
    private const val HEIGHT = 216
    private val cache = HashMap<String, TileArt>()

    fun get(app: TvApp): TileArt = synchronized(cache) { cache.getOrPut(app.id) { render(app) } }

    /** Forget apps that were uninstalled. */
    fun retain(ids: Set<String>) = synchronized(cache) { cache.keys.retainAll(ids) }

    private fun render(app: TvApp): TileArt {
        val drawable = app.banner ?: app.icon
        val ratio = if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth else 1f
        val sourceWidth = if (app.hasBanner) WIDTH else HEIGHT
        val source = runCatching { drawable.toBitmap(sourceWidth, (sourceWidth * ratio).toInt().coerceIn(1, 1024)) }.getOrNull()
        val out = ImageBitmap(WIDTH, HEIGHT)
        val area = Size(WIDTH.toFloat(), HEIGHT.toFloat())
        val radius = WIDTH * TileCornerFraction
        val rim = WIDTH / 130.67f
        val corners = Path().apply { addRoundRect(RoundRect(0f, 0f, area.width, area.height, CornerRadius(radius))) }
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), area) {
            clipPath(corners) {
                if (app.hasBanner && source != null) {
                    // Banners with an opaque edge get that color behind them, then fill the tile edge to edge.
                    val edge = source.getPixel(0, 0)
                    if (android.graphics.Color.alpha(edge) > 220) drawRect(Color(edge))
                    val scale = maxOf(area.width / source.width, area.height / source.height)
                    val w = (source.width * scale).toInt()
                    val h = (source.height * scale).toInt()
                    drawImage(source.asImageBitmap(), dstOffset = IntOffset((WIDTH - w) / 2, (HEIGHT - h) / 2), dstSize = IntSize(w, h))
                } else {
                    // Icon-only apps sit on glass.
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.White.copy(alpha = .10f))))
                    if (source != null) {
                        val box = area.height * .7f
                        val scale = minOf(box / source.width, box / source.height)
                        val w = (source.width * scale).toInt()
                        val h = (source.height * scale).toInt()
                        drawImage(source.asImageBitmap(), dstOffset = IntOffset((WIDTH - w) / 2, (HEIGHT - h) / 2), dstSize = IntSize(w, h))
                    }
                }
                drawRect(GlassSheen)
                drawRoundRect(GlassRim, Offset(rim / 2, rim / 2), Size(area.width - rim, area.height - rim), CornerRadius(radius - rim / 2), style = Stroke(rim))
            }
        }
        return TileArt(out.onGpu())
    }
}

/** A single focus target. Focus changes the border, never the tile's size or position. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: TvApp,
    onClick: () -> Unit,
    onArrange: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** All Apps shows apps removed from Home faded, so they stay findable and restorable. */
    dimmed: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val art = remember(app.id) { TileArtCache.get(app) }
    Column(
        modifier
            .navigationSound()
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent {
                if (it.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
                    if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) onArrange()
                    true
                } else false
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onArrange,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(TileAspect)
                // Only the focused tile casts a shadow: eighteen live shadows cost frames while scrolling.
                .then(if (focused) Modifier.shadow(16.dp, shape, ambientColor = Color(0x66000000), spotColor = Color(0x66000000)) else Modifier)
                .then(if (dimmed && !focused) Modifier.alpha(0.4f) else Modifier),
        ) {
            Image(bitmap = art.image, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            if (focused) Box(Modifier.fillMaxSize().border(2.5.dp, Color.White, shape))
        }
        Spacer(Modifier.height(9.dp))
        Text(
            if (dimmed) "${app.name} · Hidden" else app.name,
            color = if (focused) Color.White else if (dimmed) Color(0x99FFFFFF) else Color(0xD9FFFFFF),
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
