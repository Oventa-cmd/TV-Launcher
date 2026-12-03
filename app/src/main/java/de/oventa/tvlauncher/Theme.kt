package de.oventa.tvlauncher

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Gemeinsamer Look mit StreamTV (Design „Abyss“): Schrift Inter, fast schwarz,
 * Fokus = helle Fläche in der Akzentfarbe, die StreamTV vorgibt.
 */
object Look {
    val Inter = FontFamily(
        Font(R.font.inter_400, FontWeight.Normal),
        Font(R.font.inter_500, FontWeight.Medium),
        Font(R.font.inter_600, FontWeight.SemiBold),
        Font(R.font.inter_700, FontWeight.Bold),
        Font(R.font.inter_700, FontWeight.Black)
    )

    /** Akzentfarben wie in StreamTV (Einstellungen → Darstellung → Akzentfarbe). */
    private val ACCENTS = mapOf(
        "white" to Color(0xFFF5F5F7), "ice" to Color(0xFFA8C7FA), "mint" to Color(0xFF96E4C4),
        "rose" to Color(0xFFF4AABE), "gold" to Color(0xFFF3D28B)
    )
    val NAMES = mapOf("white" to "Weiß", "ice" to "Eisblau", "mint" to "Mint", "rose" to "Rosé", "gold" to "Gold")

    val accentId = mutableStateOf("white")
    /** Fokus- und Akzentfarbe (Standard Weiß). */
    val accent: Color get() = ACCENTS[accentId.value] ?: ACCENTS.getValue("white")
    /** Schrift auf Akzentflächen. */
    val Ink = Color(0xFF111113)
    /** Hintergrund der Einstellungen (wie StreamTV --bg). */
    val Bg = Color(0xFF050506)
    val Surface = Color.White.copy(alpha = 0.045f)
    val Surface2 = Color.White.copy(alpha = 0.08f)
    val Line = Color.White.copy(alpha = 0.08f)
    val Mut = Color(0xFFF5F5F7).copy(alpha = 0.66f)
    val Mut2 = Color(0xFFF5F5F7).copy(alpha = 0.46f)

    fun setAccent(id: String?) { if (id != null && id in ACCENTS) accentId.value = id }

    /** Schlichte Linien-Symbole (SVG-Pfade, 24×24, Strich 1,8). */
    fun icon(name: String, d: String, fill: String? = null): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(d), stroke = SolidColor(Color.White), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
        )
        if (fill != null) addPath(pathData = addPathNodes(fill), fill = SolidColor(Color.White))
    }.build()

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"

    val IcWall by lazy { icon("wall", "M5,4h14a1.5,1.5 0 0 1 1.5,1.5v13a1.5,1.5 0 0 1-1.5,1.5h-14a1.5,1.5 0 0 1-1.5-1.5v-13a1.5,1.5 0 0 1 1.5-1.5zM3.5,16l5-5 4.5,4.5 2.5-2.5 5,5" + circle(15.5f, 8.5f, 1.6f)) }
    val IcHome by lazy { icon("home", "M4,11.2 12,4.5l8,6.7V19a1,1 0 0 1-1,1h-4.5v-5.2h-5V20H5a1,1 0 0 1-1-1z") }
    val IcList by lazy { icon("list", "M7,4h10a1,1 0 0 1 1,1v15l-6-3.6L6,20V5a1,1 0 0 1 1-1z") }
    val IcPlay by lazy { icon("play", circle(12f, 12f, 8.6f), fill = "M10,8.6v6.8l5.4-3.4z") }
    val IcSpark by lazy { icon("spark", "M12,3.5l1.9,5.2 5.1,1.9-5.1,1.9L12,17.7l-1.9-5.2L5,10.6l5.1-1.9zM18.5,15.5l.8,2.2 2.2.8-2.2.8-.8,2.2-.8-2.2-2.2-.8 2.2-.8z") }
    val IcRemote by lazy { icon("remote", "M9,2.8h6a2,2 0 0 1 2,2v14.4a2,2 0 0 1-2,2H9a2,2 0 0 1-2-2V4.8a2,2 0 0 1 2-2zM10,15h4M10,18h4" + circle(12f, 8.6f, 2.4f)) }
    val IcMoon by lazy { icon("moon", "M19.5,14.3A7.8,7.8 0 0 1 9.7,4.5a7.8,7.8 0 1 0 9.8,9.8z") }
    val IcUpdate by lazy { icon("update", "M12,4v10.5M7.5,10l4.5,4.5 4.5-4.5M5,19.5h14") }
    val IcGear by lazy { icon("gear", circle(12f, 12f, 3f) + "M19.4,13a7.5,7.5 0 0 0 0-2l2-1.5-2-3.5-2.4,1a7.6,7.6 0 0 0-1.7-1L15,3.5h-4l-.4,2.5a7.6,7.6 0 0 0-1.7,1l-2.4-1-2,3.5 2,1.5a7.5,7.5 0 0 0 0,2l-2,1.5 2,3.5 2.4-1a7.6,7.6 0 0 0 1.7,1l.4,2.5h4l.4-2.5a7.6,7.6 0 0 0 1.7-1l2.4,1 2-3.5z") }
}

/** Inter für alle Texte des Launchers. */
@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Look.Inter), content = content)
}
