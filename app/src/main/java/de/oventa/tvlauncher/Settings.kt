package de.oventa.tvlauncher

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Einstellungen im Stil der Android-TV-Systemeinstellungen und gleich aufgebaut wie in StreamTV:
 * links eine scrollbare Liste der Bereiche, rechts die Einstellungen des gewaehlten Bereichs.
 * Fernbedienung: ▲▼ in der Liste wechselt den Bereich sofort, ▶ / OK springt hinein,
 * ◀ am linken Rand bzw. Zurueck wieder in die Liste, Zurueck in der Liste schliesst.
 */

private val White = Color.White
private val Ink get() = Look.Ink
private val Acc get() = Look.accent

private data class Cat(val id: String, val name: String, val icon: ImageVector)

/** Zuletzt gewaehlter Bereich (bleibt beim erneuten Oeffnen erhalten). */
private var lastCat = "wall"

@Composable
internal fun SettingsScreen(
    state: LauncherState, apps: List<TvApp>, visible: List<String>, wallpaper: Int, showInputs: Boolean,
    startCat: String?, onClose: () -> Unit
) {
    val stv = StreamTV.installed.value
    val cats = remember(stv) {
        buildList {
            add(Cat("wall", "Hintergrund", Look.IcWall))
            add(Cat("home", "Startbildschirm", Look.IcHome))
            add(Cat("wl", "Watchlist", Look.IcList))
            if (stv) add(Cat("stv", "StreamTV", Look.IcPlay))
            add(Cat("fx", "Begrüßung & Effekte", Look.IcSpark))
            add(Cat("remote", "Fernbedienung", Look.IcRemote))
            add(Cat("power", "Bildschirmschoner", Look.IcMoon))
            add(Cat("upd", "Updates", Look.IcUpdate))
            add(Cat("sys", "System", Look.IcGear))
        }
    }
    var active by remember { mutableStateOf((startCat ?: lastCat).takeIf { id -> cats.any { it.id == id } } ?: cats.first().id) }
    var sub by remember { mutableStateOf<String?>(null) }          // Unterseite, z. B. "apps"
    val catReq = remember(cats) { cats.associate { it.id to FocusRequester() } }
    val paneFirst = remember { FocusRequester() }
    val subEntry = remember { FocusRequester() }
    var paneHas by remember { mutableStateOf(false) }
    var paneLostAt by remember { mutableStateOf(0L) }
    val scope = rememberCoroutineScope()

    fun focusCat() { try { catReq[active]?.requestFocus() } catch (_: Exception) { } }
    fun focusPane() { try { paneFirst.requestFocus() } catch (_: Exception) { } }

    LaunchedEffect(Unit) { delay(90); focusCat() }
    LaunchedEffect(sub) {
        if (sub != null) { delay(60); focusPane() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.horizontalGradient(listOf(Look.Bg.copy(alpha = 0.97f), Look.Bg.copy(alpha = 0.93f))))
            .onPreviewKeyEvent { e ->
                if (e.key != Key.Back) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyUp) {
                    when {
                        sub != null -> { sub = null; Sounds.close(); scope.launch { delay(60); try { subEntry.requestFocus() } catch (_: Exception) { } } }
                        paneHas -> { Sounds.close(); focusCat() }
                        else -> onClose()
                    }
                }
                true
            }
    ) {
        Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 34.dp, bottom = 0.dp)) {
            // ---- Links: Bereiche ----
            Column(Modifier.width(236.dp).fillMaxHeight()) {
                Text("Einstellungen", color = White, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp, modifier = Modifier.padding(start = 14.dp, bottom = 16.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
                    cats.forEach { c ->
                        CatRow(
                            c, selected = c.id == active,
                            modifier = Modifier.focusRequester(catReq.getValue(c.id)).focusProperties { right = paneFirst },
                            onFocus = {
                                // Aus den Einstellungen nach links: immer zum aktiven Bereich zurueck
                                if (c.id != active && SystemClock.uptimeMillis() - paneLostAt < 150) focusCat()
                                else if (c.id != active) { active = c.id; lastCat = c.id; sub = null }
                            },
                            onClick = { focusPane() }
                        )
                    }
                }
            }
            Spacer(Modifier.width(34.dp))
            // ---- Rechts: Einstellungen des Bereichs ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { st ->
                        if (paneHas && !st.hasFocus) paneLostAt = SystemClock.uptimeMillis()
                        paneHas = st.hasFocus
                    }
            ) {
                AnimatedContent(
                    targetState = active to sub,
                    transitionSpec = { (fadeIn(tween(240)) + slideInHorizontally(tween(320)) { it / 18 }) togetherWith fadeOut(tween(120)) },
                    label = "pane"
                ) { (cat, s) ->
                    Column(Modifier.fillMaxSize()) {
                        val title = cats.firstOrNull { it.id == cat }?.name.orEmpty() + if (s == "apps") "  ›  Apps" else ""
                        Text(title, color = White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 14.dp))
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
                            val p = Pane(paneFirst)
                            if (s == "apps") AppsPage(p, state, apps, visible)
                            else when (cat) {
                                "wall" -> WallPage(p, state, wallpaper)
                                "home" -> HomePage(p, state, apps, visible, showInputs, subEntry) { sub = "apps"; Sounds.open() }
                                "wl" -> WatchlistPage(p, state)
                                "stv" -> StreamTVPage(p, state)
                                "fx" -> FxPage(p, state)
                                "remote" -> RemotePage(p, state)
                                "power" -> PowerPage(p, state)
                                "upd" -> UpdatePage(p)
                                "sys" -> SystemPage(p, state, showInputs)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Vergibt den Fokus-Anker (erstes Element einer Seite) genau einmal. */
private class Pane(private val req: FocusRequester) {
    private var used = false
    fun fm(): Modifier = if (!used) { used = true; Modifier.focusRequester(req) } else Modifier
}

// ---------------- Seiten ----------------

@Composable
private fun WallPage(p: Pane, state: LauncherState, wallpaper: Int) {
    Group {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WALLPAPERS.indices.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { i -> WallThumb(WALLPAPERS[i], WALL_NAMES[i], i == wallpaper, if (i == 0) p.fm() else Modifier) { state.setWallpaper(i) } }
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Group {
        val rot = state.wallRotate.value
        ActionRow("Automatisch wechseln", "Der Reihe nach durch alle Hintergründe", if (rot == 0) "Aus" else if (rot >= 60) "jede Stunde" else "alle $rot Min.") {
            state.setWallRotate(ROTATE_STEPS[(ROTATE_STEPS.indexOf(rot).coerceAtLeast(0) + 1) % ROTATE_STEPS.size])
        }
    }
}

@Composable
private fun HomePage(p: Pane, state: LauncherState, apps: List<TvApp>, visible: List<String>, showInputs: Boolean, subEntry: FocusRequester, openApps: () -> Unit) {
    Group {
        ActionRow("Apps ein-/ausblenden", "Auswahl und Reihenfolge der Kacheln", "${visible.count { v -> apps.any { it.packageName == v } }} sichtbar", p.fm().focusRequester(subEntry)) { openApps() }
        ToggleRow("Eingänge (HDMI) anzeigen", "Unter den Apps, HDMI 1 links … HDMI 4 rechts", showInputs, { state.setShowInputs(!showInputs) })
        ToggleRow("Temperatur Aachen", "Wetter neben der Uhr", state.weather.value, { state.setWeather(!state.weather.value) })
    }
}

@Composable
private fun AppsPage(p: Pane, state: LauncherState, apps: List<TvApp>, visible: List<String>) {
    val ordered = visible.mapNotNull { v -> apps.firstOrNull { it.packageName == v } } + apps.filter { it.packageName !in visible }
    Group {
        ordered.forEachIndexed { i, app ->
            ToggleRow(
                app.label, if (app.packageName in visible) "◀ ▶ verschiebt die Kachel" else null,
                app.packageName in visible, { state.toggleVisible(app.packageName) },
                onMove = { d -> state.move(app.packageName, d) },
                modifier = if (i == 0) p.fm() else Modifier
            )
        }
    }
}

@Composable
private fun WatchlistPage(p: Pane, state: LauncherState) {
    Group {
        if (Watchlist.connected.value) {
            ToggleRow("Auf dem Startbildschirm zeigen", "Watchlist, Empfehlungen und Weiterschauen", state.watchlistOn.value, { state.setWatchlistOn(!state.watchlistOn.value) }, modifier = p.fm())
            val wr = state.wlRotate.value
            ActionRow("Kategorien automatisch wechseln", null, if (wr == 0) "Aus" else if (wr >= 60) "jede Minute" else "alle $wr s") { state.cycleWlRotate() }
            ActionRow("Konto", "Serien-Watchlist", Watchlist.email.value.ifBlank { "verbunden" }) { state.openWatchlistLogin() }
        } else {
            ActionRow("Watchlist verbinden", "Mit dem Serien-Watchlist-Konto anmelden", "Anmelden", p.fm()) { state.openWatchlistLogin() }
        }
    }
}

@Composable
private fun StreamTVPage(p: Pane, state: LauncherState) {
    val ctx = LocalContext.current
    val ver = remember { StreamTV.version(ctx) }
    Group {
        ActionRow("StreamTV öffnen", null, null, p.fm()) { Sounds.open(); state.launchStreamTV() }
        ActionRow("StreamTV-Einstellungen", "Quellen, Wiedergabe, Konto, Datenschutz …", null) { Sounds.open(); state.openStreamTV("streamtv://settings") }
        ActionRow("Akzentfarbe", "Wird aus StreamTV übernommen – dort unter Darstellung ändern", Look.NAMES[Look.accentId.value] ?: "Weiß") {
            Sounds.open(); state.openStreamTV("streamtv://settings/darstellung")
        }
        ActionRow("Suche in StreamTV", "Sender, Serien und Filme durchsuchen", null) { Sounds.open(); state.openStreamTV("streamtv://search") }
    }
    Foot("„Weiterschauen in StreamTV“ erscheint automatisch in der Watchlist-Zeile, OK setzt die Folge direkt fort." + if (ver.isNotBlank()) " StreamTV $ver" else "")
}

@Composable
private fun FxPage(p: Pane, state: LauncherState) {
    Group {
        ToggleRow("Begrüßung", "„Guten Abend …“ beim Drücken der Home-Taste", state.greeting.value, { state.setGreeting(!state.greeting.value) }, modifier = p.fm())
        ToggleRow("Klick-Sounds", "Leise Töne beim Bewegen und Öffnen", state.sounds.value, { state.setSounds(!state.sounds.value) })
        ToggleRow("Animationen", "Intro beim Drücken der Home-Taste, bewegter Hintergrund", state.animations.value, { state.setAnimations(!state.animations.value) })
    }
}

@Composable
private fun RemotePage(p: Pane, state: LauncherState) {
    val learning = LauncherMemory.learningKey.value
    val menuKey = LauncherMemory.menuKey.value
    Group {
        ToggleRow("Zurück lang drücken = Startbildschirm", null, state.longBackHome.value, { state.setLongBackHome(!state.longBackHome.value) }, modifier = p.fm())
        when {
            !state.serviceActive -> Info("Home-Dienst ist nicht aktiv – Tastenbelegung nicht möglich.")
            learning -> ActionRow("Jetzt gewünschte Taste drücken …", null, "Zurück = Abbrechen") { }
            else -> ActionRow("Zusätzliche Taste anlernen", "Öffnet den Startbildschirm", LauncherMemory.keyName(menuKey)) { state.startLearningKey() }
        }
        if (menuKey != 0 && !learning && state.serviceActive) ActionRow("Zusätzliche Taste ausschalten", null, null) { state.disableMenuKey() }
        if (state.serviceActive) Remap.slots.forEach { sl ->
            val missing = state.remapTargetMissing(sl)
            ToggleRow("${sl.label} → ${sl.targetName}", if (missing) "Nicht installiert" else null, state.remap.value[sl.id] ?: true, { state.toggleRemap(sl.id) })
        }
    }
}

@Composable
private fun PowerPage(p: Pane, state: LauncherState) {
    Group {
        if (state.canWritePower) {
            ActionRow("Bildschirmschoner startet nach", null, Power.label(state.screensaverMin.value), p.fm()) { state.cycleScreensaver() }
            ActionRow("TV ausschalten nach", null, Power.label(state.sleepMin.value)) { state.cycleSleep() }
        } else {
            Info("Zum Einstellen einmalig per adb freischalten (siehe Anleitung).")
        }
        ActionRow("Bildschirmschoner jetzt starten", null, null, if (state.canWritePower) Modifier else p.fm()) { state.startScreensaver() }
    }
}

@Composable
private fun UpdatePage(p: Pane) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest = Updater.latest.value
    val pct = Updater.progress.value
    val checking = Updater.checking.value
    val avail = latest.isNotEmpty() && Updater.available(ctx)
    val installed = remember { Updater.installed(ctx) }
    Group {
        when {
            pct >= 0 -> ActionRow("Lade Update …", null, "$pct %", p.fm()) { }
            avail -> ActionRow("Update ${latest.removePrefix("v")} installieren", "Installiert: $installed", null, p.fm()) { Updater.install(ctx) }
            else -> ActionRow(if (checking) "Suche nach Updates …" else "Nach Updates suchen", "TV-Launcher", "Version $installed", p.fm()) {
                scope.launch { Updater.check(ctx, manual = true) }
            }
        }
        ToggleRow("Automatisch nach Updates suchen", null, Updater.autoEnabled(ctx), { Updater.setAutoEnabled(ctx, !Updater.autoEnabled(ctx)) })
        Updater.status.value?.let { Info(it) }
    }
}

@Composable
private fun SystemPage(p: Pane, state: LauncherState, showInputs: Boolean) {
    Group {
        ActionRow(if (state.isFireTv) "Fire TV Einstellungen" else "TV-Einstellungen", "Bild, Ton, Netzwerk, Geräte", null, p.fm()) { state.openSystemSettings() }
        if (state.isGoogleTv) {
            ToggleRow(if (state.stockBusy.value) "Google-TV-Startseite …" else "Google-TV-Startseite erreichbar", null, state.stockOn.value, { state.toggleStockHome() })
            Info(state.stockMsg.value ?: if (state.stockOn.value) "Aus = Home-Taste öffnet immer diesen Launcher." else "Abgeschaltet – Home öffnet immer diesen Launcher.")
            if (state.stockOn.value) ActionRow(state.stockHomeLabel, null, null) { state.openStockHome() }
        } else {
            ActionRow(state.stockHomeLabel, null, null) { state.openStockHome() }
        }
    }
}

// ---------------- Bausteine ----------------

@Composable
private fun CatRow(c: Cat, selected: Boolean, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (f) 1.03f else 1f, spring(0.72f, Spring.StiffnessMediumLow), label = "cat")
    val shape = RoundedCornerShape(12.dp)
    val fg = when { f -> Ink; selected -> White; else -> Look.Mut }
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 1.5.dp)
            .onFocusChanged { st -> if (st.isFocused != f) { f = st.isFocused; if (f) { Sounds.nav(); onFocus() } } }
            .clickable(remember { MutableInteractionSource() }, null) { Sounds.select(); onClick() }
            .graphicsLayer { scaleX = s; scaleY = s }
            .background(if (f) Acc else if (selected) Look.Surface2 else Color.Transparent, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(c.icon, null, colorFilter = ColorFilter.tint(fg), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(c.name, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Karte mit Zeilen (wie die Gruppen in StreamTV). */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.035f)).border(1.dp, Look.Line, shape),
        content = content
    )
}

@Composable
private fun Foot(t: String) {
    Text(t, color = Look.Mut2, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp))
}

@Composable
private fun Info(t: String) {
    Text(t, color = Look.Mut, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
}

@Composable
private fun RowLabel(label: String, sub: String?, f: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = if (f) Ink else White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = if (f) Ink.copy(alpha = 0.62f) else Look.Mut, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ToggleRow(label: String, sub: String?, on: Boolean, onToggle: () -> Unit, onMove: ((Int) -> Unit)? = null, modifier: Modifier = Modifier) {
    var f by remember { mutableStateOf(false) }
    val knob by animateDpAsState(if (on) 18.dp else 0.dp, spring(0.7f, Spring.StiffnessMedium), label = "knob")
    Row(
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .onFocusChanged { f = it.isFocused; if (it.isFocused) Sounds.nav() }
            .onPreviewKeyEvent { e ->
                if (onMove != null && on && e.type == KeyEventType.KeyDown && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) {
                    LauncherMemory.lastNavKey = SystemClock.uptimeMillis()
                    Sounds.nav()
                    onMove(if (e.key == Key.DirectionLeft) -1 else 1); true
                } else false
            }
            .clickable(remember { MutableInteractionSource() }, null) { Sounds.select(); onToggle() }
            .background(if (f) Acc else Color.Transparent)
            .padding(horizontal = 18.dp, vertical = if (sub != null) 11.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowLabel(label, sub, f, Modifier.weight(1f))
        Spacer(Modifier.width(14.dp))
        // Schalter wie in StreamTV: an = Akzentfarbe mit dunklem Knopf
        val track = when { f && on -> Ink; f -> Ink.copy(alpha = 0.25f); on -> Acc; else -> Color(0x5C787880) }
        val dot = when { f && on -> Acc; on -> Ink; else -> White }
        Box(Modifier.size(40.dp, 22.dp).clip(RoundedCornerShape(11.dp)).background(track).padding(2.dp)) {
            Box(Modifier.padding(start = knob).size(18.dp).clip(CircleShape).background(dot))
        }
    }
}

@Composable
private fun ActionRow(label: String, sub: String?, value: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .onFocusChanged { f = it.isFocused; if (it.isFocused) Sounds.nav() }
            .clickable(remember { MutableInteractionSource() }, null) { Sounds.select(); onClick() }
            .background(if (f) Acc else Color.Transparent)
            .padding(horizontal = 18.dp, vertical = if (sub != null) 11.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowLabel(label, sub, f, Modifier.weight(1f))
        if (value != null) Text(value, color = if (f) Ink.copy(alpha = 0.7f) else Look.Mut, fontSize = 12.5.sp, modifier = Modifier.padding(start = 10.dp))
        Text("›", color = if (f) Ink.copy(alpha = 0.6f) else Look.Mut2, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun WallThumb(res: Int, name: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (f) 1.07f else 1f, spring(0.72f, Spring.StiffnessMediumLow), label = "wall")
    val shape = RoundedCornerShape(12.dp)
    Column {
        Box(
            modifier
                .size(124.dp, 70.dp)
                .onFocusChanged { f = it.isFocused; if (it.isFocused) Sounds.nav() }
                .clickable(remember { MutableInteractionSource() }, null) { Sounds.select(); onClick() }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = s; scaleY = s }
                    .clip(shape)
                    .border(if (selected || f) 2.dp else 1.dp, if (f) Acc else if (selected) White else White.copy(alpha = 0.15f), shape)
            ) {
                Image(painterResource(res), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (selected) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).background(White, CircleShape), contentAlignment = Alignment.Center) {
                    Text("✓", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(name, color = if (selected || f) White else Look.Mut, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
    }
}
