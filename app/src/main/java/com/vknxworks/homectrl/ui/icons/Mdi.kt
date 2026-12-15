package com.vknxworks.homectrl.ui.icons

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap

/**
 * The Material Design Icons Home Assistant draws with (Pictogrammers, Apache-2.0), the same set HomeCtrl for
 * Linux bundles (assets/mdi.tsv: name, tab, SVG path on a 24 × 24 grid).
 */
object Mdi {
    private var paths: Map<String, String> = emptyMap()
    private val vectors = ConcurrentHashMap<String, ImageVector>()

    fun load(context: Context) {
        paths = runCatching {
            context.assets.open("mdi.tsv").bufferedReader().useLines { lines ->
                lines.mapNotNull { l -> val i = l.indexOf('\t'); if (i > 0) l.substring(0, i) to l.substring(i + 1) else null }.toMap()
            }
        }.getOrDefault(emptyMap())
    }

    fun names(): Set<String> = paths.keys

    /** The icon "mdi:sofa" (or "sofa"), or null when it isn't bundled. */
    fun vector(name: String?): ImageVector? {
        val n = name?.removePrefix("mdi:")?.removePrefix("hass:") ?: return null
        vectors[n]?.let { return it }
        val d = paths[n] ?: return null
        val v = runCatching {
            ImageVector.Builder(name = n, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
                .addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
                .build()
        }.getOrNull() ?: return null
        vectors[n] = v
        return v
    }
}

/** An MDI icon by name, tinted; nothing when the name isn't bundled. */
@Composable
fun MdiIcon(name: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current, contentDescription: String? = null) {
    val v = remember(name) { Mdi.vector(name) ?: Mdi.vector("checkbox-blank-circle-outline") } ?: return
    Icon(v, contentDescription, modifier.size(size), tint = tint)
}

/** An MDI icon as a vector for components that take one (a blank square when it isn't bundled). */
fun MdiVector(name: String?): ImageVector = Mdi.vector(name) ?: Mdi.vector("checkbox-blank-circle-outline") ?: ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).build()
