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
import coil.compose.rememberAsyncImagePainter
import nyc.arash.homescreen.apps.TvApp

/** Matches the 16:9 banner art Android TV apps ship. */
internal const val TileAspect = 16f / 9f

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
    val artworkSurface = remember(app.id) {
        runCatching {
            val pixel = app.banner?.toBitmap(8, 8)?.getPixel(0, 0)
            if (pixel != null && android.graphics.Color.alpha(pixel) > 220) Color(pixel) else null
        }.getOrNull()
    }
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
                .shadow(if (focused) 16.dp else 5.dp, shape, ambientColor = Color(0x66000000), spotColor = Color(0x66000000))
                .clip(shape)
                // Icon-only apps sit on glass; banners keep their own edge color behind the art.
                .then(if (artworkSurface != null) Modifier.background(artworkSurface) else Modifier.glass(shape, strength = 1.1f))
                .alpha(if (dimmed && !focused) 0.4f else 1f),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = rememberAsyncImagePainter(app.banner ?: app.icon),
                contentDescription = null,
                // TV banners are 16:9 like the tile, so Crop fills it edge to edge.
                contentScale = if (app.hasBanner) ContentScale.Crop else ContentScale.Fit,
                modifier = if (app.hasBanner) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(12.dp),
            )
            Box(Modifier.fillMaxSize().background(GlassSheen))
            if (focused) Box(Modifier.fillMaxSize().border(2.5.dp, Color.White, shape))
            else Box(Modifier.fillMaxSize().border(1.dp, GlassRim, shape))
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
