package de.oventa.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Home-Taste -> dieser Launcher (Fire TV und Google TV).
 *
 * Fire OS haelt nach einem Home-Druck App-Starts fuer einige Sekunden zurueck.
 * Deshalb zeigt der Dienst den Startbildschirm sofort als Bedienungshilfe-Overlay
 * (fuer Overlays gilt die Sperre nicht). Sobald Fire OS den Start erlaubt,
 * uebernimmt die normale Activity und das Overlay verschwindet.
 *
 * Ausgewertet wird nur der Paketname des Vordergrundfensters, keine Bildschirminhalte
 * (canRetrieveWindowContent=false). Optional (READ_LOGS per adb) wird der Home-Druck
 * schon im Systemlog erkannt.
 */
class HomeRedirectService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var foreground: String? = null
    private var lastStart = 0L
    private var overlay: ComposeView? = null
    private val owner = OverlayOwner()
    private lateinit var state: LauncherState

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Sounds.init(this)
        LauncherMemory.menuKey.value = Prefs(this).menuKey
        state = LauncherState(this) { /* App gestartet: Overlay bleibt, bis sie im Vordergrund ist */ }
        state.reload()
        startLogWatcher()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.android.systemui") foreground = pkg
        if (pkg == packageName) return
        if (Remap.onForeground(this, pkg)) return
        if (pkg !in STOCK_LAUNCHERS) {
            // Eine andere App ist vorne (z. B. aus dem Overlay gestartet): Overlay weg
            if (pkg != "com.android.systemui") hideOverlay()
            return
        }
        if (System.currentTimeMillis() < Prefs(this).bypassUntil) return
        onHome()
    }

    /**
     * Hauptmenue-Taste (Standard: Guide). Alle anderen Tasten werden sofort unveraendert
     * durchgereicht. Im Anlern-Modus wird die naechste Taste gespeichert.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            handleVolume(code, event.action, event.repeatCount)
            return false   // Taste immer unveraendert weitergeben
        }
        if (LauncherMemory.learningKey.value) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) handler.post { LauncherMemory.learningKey.value = false }
                return true
            }
            if (code in NAV_CODES) return false
            if (event.action == KeyEvent.ACTION_UP) {
                Prefs(this).menuKey = code
                handler.post {
                    LauncherMemory.menuKey.value = code
                    LauncherMemory.learningKey.value = false
                    Sounds.select()
                }
            }
            return true
        }
        if (code == KeyEvent.KEYCODE_BACK && handleBack(event)) return true
        if (Remap.onKey(this, event)) return true
        val menu = LauncherMemory.menuKey.value
        if (menu == 0 || code != menu) return false
        if (event.action == KeyEvent.ACTION_UP) handler.post {
            if (foreground == packageName) start(force = true) else { Prefs(this).bypassUntil = 0L; onHome() }
        }
        return true
    }

    // --- Lautstaerke gedrueckt halten ---
    // Mit aktivem Tastenfilter kommen auf Fire OS beim Halten keine Wiederholungen mehr an.
    // Dann wiederholen wir selbst. Liefert das System doch Wiederholungen, bleibt es dabei.
    private var volDir = 0
    private var systemRepeats = false

    // Google TV / TCL: Die Lautstaerke-Tasten werden schon im WindowManager verarbeitet
    // (TV-Routing) und erreichen weder den Tastenfilter noch eine App, Wiederholungen gibt
    // es dort gar nicht. Druecken und Loslassen erkennen wir dann ueber das Systemlog
    // ("dispatching volume key ..."), siehe startLogWatcher().
    private fun handleVolume(keyCode: Int, action: Int, repeatCount: Int) {
        when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (repeatCount > 0) {
                    // System wiederholt selbst: eigene Wiederholung dauerhaft aus
                    systemRepeats = true; stopVolume(); return
                }
                if (systemRepeats) return
                stopVolume()
                volDir = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER
                handler.postDelayed(volRepeat, VOL_DELAY_MS)
            }
            KeyEvent.ACTION_UP -> stopVolume()
        }
    }

    private val volRepeat: Runnable = object : Runnable {
        override fun run() {
            if (volDir == 0) return
            try {
                (getSystemService(AUDIO_SERVICE) as android.media.AudioManager).adjustSuggestedStreamVolume(
                    volDir, android.media.AudioManager.USE_DEFAULT_STREAM_TYPE, android.media.AudioManager.FLAG_SHOW_UI
                )
            } catch (_: Exception) { }
            handler.postDelayed(this, VOL_STEP_MS)
        }
    }

    private fun stopVolume() { volDir = 0; handler.removeCallbacks(volRepeat) }

    // --- Zurueck lang druecken = Startbildschirm ---
    private var backDownAt = 0L
    private var backLongFired = false
    private var passBack = 0

    /**
     * Kurzer Druck: wird unveraendert als normales "Zurueck" weitergegeben.
     * Langer Druck (ab 0,6 s): Startbildschirm. Die Tastenwiederholung beim Halten wird verschluckt.
     */
    private fun handleBack(e: KeyEvent): Boolean {
        if (passBack > 0) { if (e.action == KeyEvent.ACTION_UP) passBack--; return false }
        if (!Prefs(this).longBackHome || foreground == packageName) return false
        when (e.action) {
            KeyEvent.ACTION_DOWN -> {
                if (e.repeatCount == 0) {
                    backDownAt = SystemClock.uptimeMillis(); backLongFired = false
                    handler.postDelayed(longBack, LONG_BACK_MS)
                }
                return true
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longBack)
                if (!backLongFired) {
                    // Kurzer Druck: normales Zurueck ausloesen; das kuenstliche Ereignis nicht erneut abfangen
                    passBack = 1
                    handler.postDelayed({ passBack = 0 }, 400)
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                return true
            }
        }
        return true
    }

    private val longBack = Runnable {
        backLongFired = true
        Sounds.open()
        Prefs(this).bypassUntil = 0L
        onHome()
    }

    private fun onHome() {
        showOverlay()
        start(force = false)
    }

    private fun start(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastStart < 250) return
        lastStart = now
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try { startActivity(i) } catch (_: Exception) { }
    }

    fun showOverlay() {
        handler.post {
            if (overlay != null) return@post
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val v = ComposeView(this).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setContent { LauncherTheme { LauncherScreen(state, isOverlay = true) } }
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_FULLSCREEN,
                PixelFormat.OPAQUE
            )
            try {
                LauncherMemory.overlayVisible = false
                state.refreshPrefs()
                wm.addView(v, lp)
                LauncherMemory.overlayVisible = true
                overlay = v
                owner.resume()
            } catch (_: Exception) { }
        }
    }

    fun hideOverlay() {
        handler.post {
            val v = overlay ?: return@post
            overlay = null
            LauncherMemory.overlayVisible = false
            try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) { }
        }
    }

    @Volatile private var logThread: Thread? = null
    @Volatile private var logProc: Process? = null
    private var lastLogHome = 0L

    private fun startLogWatcher() {
        if (logThread != null) return
        logThread = Thread {
            try {
                val p = Runtime.getRuntime().exec(arrayOf("logcat", "-v", "brief", "-T", "1", "*:I"))
                logProc = p
                p.inputStream.bufferedReader().useLines { lines ->
                    for (l in lines) {
                        if (l.contains("dispatching volume key")) { onVolumeLog(l); continue }
                        if (l.contains("KEYCODE_HOME") && l.contains("ACTION_DOWN")) {
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastLogHome < 700) continue
                            lastLogHome = now
                            if (System.currentTimeMillis() < Prefs(this).bypassUntil) continue
                            handler.post { onHome() }
                        }
                    }
                }
            } catch (_: Exception) { }
        }.apply { isDaemon = true; name = "home-log"; start() }
    }

    private val repeatRx = Regex("repeatCount=(\\d+)")

    /** Lautstaerke-Taste aus dem Systemlog (Geraete mit TV-Routing, z. B. TCL Google TV). */
    private fun onVolumeLog(l: String) {
        val code = when {
            l.contains("KEYCODE_VOLUME_UP") -> KeyEvent.KEYCODE_VOLUME_UP
            l.contains("KEYCODE_VOLUME_DOWN") -> KeyEvent.KEYCODE_VOLUME_DOWN
            else -> return
        }
        val action = when {
            l.contains("ACTION_DOWN") -> KeyEvent.ACTION_DOWN
            l.contains("ACTION_UP") -> KeyEvent.ACTION_UP
            else -> return
        }
        val rc = repeatRx.find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        handler.post { handleVolume(code, action, rc) }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        try { logProc?.destroy() } catch (_: Exception) { }
        logThread = null
        hideOverlay()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** Minimaler Lifecycle fuer die Compose-Ansicht im Overlay-Fenster. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val ssc = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = ssc.savedStateRegistry
        init {
            ssc.performAttach()
            ssc.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
        }
        fun resume() { registry.currentState = Lifecycle.State.RESUMED }
    }

    companion object {
        /** Original-Startseiten: Fire TV, Google TV (z. B. TCL), klassisches Android TV. */
        val STOCK_LAUNCHERS = listOf(
            "com.amazon.tv.launcher",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher"
        )
        private const val LONG_BACK_MS = 600L
        private const val VOL_DELAY_MS = 500L
        private const val VOL_STEP_MS = 110L
        private val NAV_CODES = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_HOME
        )
        @Volatile var instance: HomeRedirectService? = null
    }
}
