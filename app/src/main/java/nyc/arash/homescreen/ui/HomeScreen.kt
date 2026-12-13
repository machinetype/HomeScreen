package nyc.arash.homescreen.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import nyc.arash.homescreen.apps.LauncherLayout
import nyc.arash.homescreen.sync.rememberFavoriteSync
import nyc.arash.homescreen.apps.TvApp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import nyc.arash.homescreen.weather.rememberWeather
import nyc.arash.homescreen.weather.weatherDescription
import nyc.arash.homescreen.weather.precipitationSummary
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(apps: List<TvApp>, resumeGeneration: Int = 0, updateVersion: String? = null, updateInstalling: Boolean = false, onInstallUpdate: () -> Unit = {}, onUninstallApp: (TvApp) -> Unit = {}, onLaunchApp: (TvApp) -> Unit) {
    val weather = rememberWeather(resumeGeneration)
    var settingsOpen by remember { mutableStateOf(false) }
    var forecastOpen by remember { mutableStateOf(false) }
    val inputMode = LocalInputModeManager.current
    val sync = rememberFavoriteSync(resumeGeneration)
    val favoriteIds = sync.favoriteIds
    var syncOpen by remember { mutableStateOf(false) }
    var allApps by remember(resumeGeneration) { mutableStateOf(false) }
    var arranging by remember(resumeGeneration) { mutableStateOf<TvApp?>(null) }
    val firstTile = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    var focusRequest by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val layout = remember { LauncherLayout(context) }
    val wallpaperStore = remember { WallpaperStore(context) }
    var wallpaper by remember { mutableStateOf(wallpaperStore.load()) }
    var photoId by remember { mutableStateOf(wallpaperStore.loadPhoto()) }
    // Re-listed on resume, so images copied to the TV appear without restarting Home.
    val photos = remember(resumeGeneration, settingsOpen) { wallpaperStore.photos() }
    val photoFile = photos.firstOrNull { it.id == photoId }?.file
    var photo by remember { mutableStateOf<LoadedPhoto?>(null) }
    var photoFailed by remember { mutableStateOf(false) }
    // Keyed on the file, not on resume: returning Home must not decode the same image again.
    LaunchedEffect(photoFile?.path, photoFile?.lastModified()) {
        photo = photoFile?.let { withContext(Dispatchers.IO) { WallpaperStore.decode(it) } }
        photoFailed = photoFile != null && photo == null
    }
    // Exactly one full-screen layer is ever drawn: the photo, or the drawn wallpaper.
    val drawn = photoFile == null || photoFailed
    var hiddenIds by remember { mutableStateOf(layout.hiddenIds()) }
    // Home tile to focus once the tile that had focus is removed; null when nothing is pending.
    var followFocusId by remember { mutableStateOf<String?>(null) }
    val followFocus = remember { FocusRequester() }
    val favorites = favoriteIds.mapNotNull { id -> apps.find { it.id == id } }
    val watchOrder = listOf("tv.twitch.android.viewer", "com.netflix.ninja", "com.amazon.avod", "com.disney.disneyplus", "com.apple.atve.amazon.appletv", "org.jellyfin.androidtv")
    val more = apps.filter { !it.isUtility && it.id !in favoriteIds && it.id !in hiddenIds }.sortedBy {
        watchOrder.indexOf(it.id).let { rank -> if (rank < 0) Int.MAX_VALUE else rank }
    }
    val now = currentTime()
    val (time, period) = formatHM(now, hour12 = true)
    val location = weather.settings.location
    val reading = weather.reading?.takeIf { it.usable(location, now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
    val weatherTitle = when {
        location == null -> "Set up your local weather."
        reading != null -> "${weather.settings.unit.format(reading.celsius)} · ${weatherDescription(reading.code)} · ${location.name}"
        weather.failed -> "Weather unavailable · ${location.name}"
        else -> "Loading weather · ${location.name}"
    }
    val weatherCredit = reading?.let {
        val observed = Instant.ofEpochMilli(it.observedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
        "${if (weather.failed) "Update unavailable · " else ""}Open-Meteo · as of $observed"
    } ?: "Weather by Open-Meteo"
    fun save(ids: List<String>) { sync.saveFavorites(ids, favoriteIds) }
    fun saveHidden(ids: Set<String>) { hiddenIds = ids; layout.saveHidden(ids) }
    fun removeFromHome(app: TvApp) {
        if (!allApps) followFocusId = LauncherLayout.focusAfterRemoval((favorites + more).map { it.id }, app.id)
        val (nextFavorites, nextHidden) = LauncherLayout.removeFromHome(favoriteIds, hiddenIds, app.id)
        if (nextFavorites != favoriteIds) save(nextFavorites)
        saveHidden(nextHidden)
    }
    fun addFavorite(app: TvApp) {
        val (nextFavorites, nextHidden) = LauncherLayout.addFavorite(favoriteIds, hiddenIds, app.id)
        save(nextFavorites)
        saveHidden(nextHidden)
    }
    fun tileModifier(app: TvApp, first: Boolean): Modifier =
        (if (first) Modifier.focusRequester(firstTile) else Modifier)
            .then(if (app.id == followFocusId) Modifier.focusRequester(followFocus) else Modifier)

    // Rasterize tile art off the main thread before the grid asks for it.
    LaunchedEffect(apps) {
        withContext(Dispatchers.Default) {
            TileArtCache.retain(apps.mapTo(HashSet()) { it.id })
            apps.forEach(TileArtCache::get)
        }
    }
    LaunchedEffect(apps.isNotEmpty(), allApps, focusRequest, resumeGeneration) {
        if (apps.isNotEmpty()) {
            gridState.scrollToItem(0)
            // Lazy grids dispose off-screen tiles. Wait for the first tile to be placed.
            snapshotFlow { gridState.layoutInfo.visibleItemsInfo.any { it.index == 1 } }.first { it }
            withFrameNanos { }
            // Fire OS may retain touch mode after settings/helper setup. TV tiles need keyboard focus.
            inputMode.requestInputMode(InputMode.Keyboard)
            firstTile.requestFocus()
        }
    }
    LaunchedEffect(followFocusId, arranging) {
        // Wait for the dialog to close and the grid to drop the removed tile, then move focus next door.
        if (followFocusId == null || arranging != null) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        inputMode.requestInputMode(InputMode.Keyboard)
        if (runCatching { followFocus.requestFocus() }.isFailure) runCatching { firstTile.requestFocus() }
        followFocusId = null
    }
    BackHandler {
        if (arranging != null) arranging = null
        else if (allApps) allApps = false
        else if (apps.isNotEmpty()) focusRequest++
    }

    CompositionLocalProvider(LocalPanelTint provides (photo?.tint?.takeIf { !drawn } ?: wallpaper.panel)) {
    Box(Modifier.fillMaxSize().then(if (drawn) Modifier.wallpaper(wallpaper) else Modifier.background(Color(0xFF0A0C14)))) {
        if (!drawn) photo?.let {
            Image(it.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 44.dp).padding(top = 25.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NavChip("Home", selected = !allApps, onClick = { allApps = false })
                    NavChip("All Apps", selected = allApps, onClick = { allApps = true })
                    NavChip(if (location == null) "Set up weather" else "Weather", onClick = { if (location == null) settingsOpen = true else forecastOpen = true })
                    if (updateVersion != null) {
                        NavChip(if (updateInstalling) "Installing…" else "Update $updateVersion", onClick = onInstallUpdate, enabled = !updateInstalling)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WorldClock(now)
                    Text("$time $period", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Normal)
                    SettingsButton { settingsOpen = true }
                }
            }
            Spacer(Modifier.height(26.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())).uppercase(Locale.getDefault()), color = Color(0xCCFFFFFF), fontSize = 10.sp, letterSpacing = 1.7.sp)
                if (!allApps && location != null) SourceLink(weatherCredit, "https://open-meteo.com/")
            }
            Spacer(Modifier.height(5.dp))
            if (!allApps && reading != null && location != null) {
                Row(Modifier.fillMaxWidth().height(63.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                    Box(Modifier.size(52.dp).glass(RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                        WeatherGlyph(reading.code, Modifier.size(33.dp), reading.isDay)
                    }
                    Text(weather.settings.unit.format(reading.celsius), color = Color.White, fontSize = 43.sp, fontWeight = FontWeight.Light, letterSpacing = (-1.8).sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(location.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(weatherDescription(reading.code), color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                    WeatherOutlook(reading.precipitationSummary(now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()), Modifier.width(330.dp), onClick = { forecastOpen = true })
                }
                Spacer(Modifier.height(8.dp))
            } else {
                Text(if (allApps) "All your apps." else weatherTitle, color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Light, letterSpacing = (-.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(22.dp))
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val hiddenCount = apps.count { it.id in hiddenIds }
                    SectionHeading(
                        if (allApps) "App Library" else "Favorites",
                        if (!allApps) "Hold OK or tap ☰ to arrange or remove"
                        else if (hiddenCount > 0) "${apps.size} apps · $hiddenCount hidden from Home" else "${apps.size} apps",
                    )
                }
                if (allApps) {
                    itemsIndexed(apps, key = { _, app -> app.id }) { index, app ->
                        AppTile(app, { onLaunchApp(app) }, { arranging = app }, tileModifier(app, index == 0), dimmed = app.id in hiddenIds)
                    }
                } else {
                    itemsIndexed(favorites, key = { _, app -> "favorite:${app.id}" }) { index, app ->
                        AppTile(app, { onLaunchApp(app) }, { arranging = app }, tileModifier(app, index == 0))
                    }
                    if (apps.isEmpty()) {
                        items(6) {
                            Column {
                                Box(Modifier.fillMaxWidth().aspectRatio(TileAspect).glass(RoundedCornerShape(18.dp), strength = .6f))
                                Spacer(Modifier.height(23.dp))
                            }
                        }
                    }
                    if (apps.isNotEmpty() && favorites.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            NavChip("Choose favorites in All Apps", onClick = { allApps = true }, modifier = Modifier.focusRequester(firstTile))
                        }
                    }
                    if (more.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column { Spacer(Modifier.height(8.dp)); SectionHeading("More to watch", "") }
                        }
                        items(more, key = { "more:${it.id}" }) { app -> AppTile(app, { onLaunchApp(app) }, { arranging = app }, tileModifier(app, first = false)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Your apps. Nothing extra.", color = Color(0x99FFFFFF), fontSize = 10.sp)
                Text("← ↑ ↓ →  Navigate     OK  Open     ☰  Arrange or remove", color = Color(0x99FFFFFF), fontSize = 10.sp)
            }
        }
        if (forecastOpen) WeatherForecastDialog(weather, onSettings = { forecastOpen = false; settingsOpen = true }, onDismiss = { forecastOpen = false })
        if (settingsOpen) WeatherSettingsDialog(weather, wallpaper = wallpaper, photos = photos, photoId = photoId.takeIf { id -> photos.any { it.id == id } },
            onWallpaper = { wallpaper = it; photoId = null; wallpaperStore.save(it) },
            onPhoto = { photoId = it.id; wallpaperStore.savePhoto(it.id) }, syncStatus = if (sync.linked) sync.status else "Link another TV", onSync = {
            settingsOpen = false
            syncOpen = true
        }, onDismiss = { settingsOpen = false })
        if (syncOpen) FavoriteSyncDialog(sync, onDismiss = { syncOpen = false; settingsOpen = true })
        arranging?.let { app ->
            ArrangeDialog(
                app, favoriteIds, hidden = app.id in hiddenIds,
                onSave = ::save,
                onAddFavorite = { addFavorite(app) },
                onRemoveFromHome = { removeFromHome(app) },
                onShowOnHome = { saveHidden(hiddenIds - app.id) },
                onUninstall = { onUninstallApp(app) },
                onDismiss = { arranging = null },
            )
        }
    }
    }
}

@Composable
private fun SectionHeading(title: String, hint: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        if (hint.isNotEmpty()) Text(hint, color = Color(0xB3FFFFFF), fontSize = 10.sp)
    }
}

@Composable
internal fun NavChip(label: String, selected: Boolean = false, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, compact: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(if (compact) 10.dp else 50.dp)
    Box(
        modifier
            .navigationSound()
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (focused) Modifier.clip(shape).background(Color(0xF2FFFFFF)).border(1.dp, Color.White, shape)
                else Modifier.glass(shape, strength = if (selected) 1.5f else .7f)
            )
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = if (compact) 6.dp else 19.dp, vertical = if (compact) 6.dp else 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (!enabled) Color(0xFF617089) else if (focused) Color(0xFF111C2F) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.size(34.dp).navigationSound()
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.clip(RoundedCornerShape(50)).background(Color.White) else Modifier.glass(RoundedCornerShape(50)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Settings, "Home Settings", tint = if (focused) Color(0xFF122139) else Color.White, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun ArrangeDialog(
    app: TvApp,
    favorites: List<String>,
    hidden: Boolean,
    onSave: (List<String>) -> Unit,
    onAddFavorite: () -> Unit,
    onRemoveFromHome: () -> Unit,
    onShowOnHome: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstAction = remember { FocusRequester() }
    val index = favorites.indexOf(app.id)
    // Utilities never appear on Home unless favorited, so "remove" only applies to favorites there.
    val onHome = index >= 0 || (!hidden && !app.isUtility)
    LaunchedEffect(app.id) { firstAction.requestFocus() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(370.dp).glassPanel().padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(app.name, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Medium)
            Text(
                when {
                    index >= 0 -> "Favorite ${index + 1} of ${favorites.size}"
                    hidden -> "Hidden from Home. Still installed and in All Apps."
                    else -> "Add this app to your first row."
                },
                color = Color(0xFFA6B6D0), fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            if (index >= 0) {
                NavChip("Move earlier", onClick = { onSave(LauncherLayout.moveFavorite(favorites, index, index - 1)) }, modifier = Modifier.fillMaxWidth().focusRequester(firstAction))
                NavChip("Move later", onClick = { onSave(LauncherLayout.moveFavorite(favorites, index, index + 1)) }, modifier = Modifier.fillMaxWidth())
                NavChip("Remove from favorites", onClick = { onSave(favorites.filterNot { it == app.id }); onDismiss() }, modifier = Modifier.fillMaxWidth())
            } else if (hidden) {
                NavChip("Show on Home", onClick = { onShowOnHome(); onDismiss() }, modifier = Modifier.fillMaxWidth().focusRequester(firstAction))
                NavChip("Add to favorites", onClick = { onAddFavorite(); onDismiss() }, modifier = Modifier.fillMaxWidth())
            } else {
                NavChip("Add to favorites", onClick = { onAddFavorite(); onDismiss() }, modifier = Modifier.fillMaxWidth().focusRequester(firstAction))
            }
            if (onHome) {
                NavChip("Remove from Home", onClick = { onRemoveFromHome(); onDismiss() }, modifier = Modifier.fillMaxWidth())
            }
            if (app.removable) {
                NavChip("Uninstall from TV…", onClick = { onDismiss(); onUninstall() }, modifier = Modifier.fillMaxWidth())
            }
            NavChip("Done", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
