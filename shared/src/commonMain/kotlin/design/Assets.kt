package com.karrarabdali.languages.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/// The pictures the app carries itself, as the iOS app's Assets.xcassets: the website's symbols
/// (site/assets/symbols/*.svg, 24 by 24), named as roles.json names them. Circles and rounded
/// rectangles of the SVGs are written as paths.
object Assets {
    fun symbol(name: String): ImageVector? = symbols[name]

    private val symbols: Map<String, ImageVector> by lazy {
        mapOf(
            "g-m" to vector(
                "g-m",
                circle(12f, 4.4f, 2.9f),
                rect(7.4f, 8.4f, 9.2f, 7.4f, 2.7f),
                rect(8.5f, 13.4f, 3.1f, 9f, 1.55f),
                rect(12.4f, 13.4f, 3.1f, 9f, 1.55f),
            ),
            "g-f" to vector(
                "g-f",
                circle(12f, 4.4f, 2.9f),
                "M9.7 8.4h4.6a2.2 2.2 0 0 1 2.1 1.5l2.4 6.6a1.3 1.3 0 0 1-1.2 1.8H6.4a1.3 1.3 0 0 1-1.2-1.8l2.4-6.6a2.2 2.2 0 0 1 2.1-1.5z",
                rect(9.2f, 16.6f, 2.5f, 5.8f, 1.25f),
                rect(12.3f, 16.6f, 2.5f, 5.8f, 1.25f),
            ),
            "g-n" to vector(
                "g-n",
                circle(12f, 8.6f, 3.4f),
                "M12 4.6c-.2-1.6.9-2.6 2.3-2.4-.3.9-.9 1.7-2.3 2.4z",
                rect(8.4f, 12.6f, 7.2f, 5.4f, 2.5f),
                rect(9.2f, 16f, 2.5f, 6.2f, 1.25f),
                rect(12.3f, 16f, 2.5f, 6.2f, 1.25f),
            ),
            "g-p" to vector(
                "g-p",
                circle(4.9f, 9.6f, 2.2f),
                "M1.6 19.6v-3.2a3.1 3.1 0 0 1 3.1-3.1h.4a3.1 3.1 0 0 1 3.1 3.1v3.2z",
                circle(19.1f, 9.6f, 2.2f),
                "M15.8 19.6v-3.2a3.1 3.1 0 0 1 3.1-3.1h.4a3.1 3.1 0 0 1 3.1 3.1v3.2z",
                circle(12f, 6.6f, 2.6f),
                "M8.6 19.6v-5.2a3.4 3.4 0 0 1 3.4-3.4 3.4 3.4 0 0 1 3.4 3.4v5.2z",
            ),
            "alive" to vector(
                "alive",
                "M12 21.2s-8.6-5-8.6-11.3A4.9 4.9 0 0 1 12 6.6a4.9 4.9 0 0 1 8.6 3.3c0 6.3-8.6 11.3-8.6 11.3z",
            ),
            "thing" to ImageVector.Builder("thing", 24.dp, 24.dp, 24f, 24f)
                .addPath(addPathNodes("M12 2.6l8.2 4.6L12 11.8 3.8 7.2z"), fill = SolidColor(Color.Black), fillAlpha = 0.55f)
                .addPath(addPathNodes("M3.4 8.8l7.8 4.4v8.9l-7.8-4.4z"), fill = SolidColor(Color.Black))
                .addPath(addPathNodes("M20.6 8.8l-7.8 4.4v8.9l7.8-4.4z"), fill = SolidColor(Color.Black), fillAlpha = 0.78f)
                .build(),
        )
    }

    private fun vector(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (path in paths) builder.addPath(addPathNodes(path), fill = SolidColor(Color.Black))
        return builder.build()
    }

    private fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float): String =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"
}
