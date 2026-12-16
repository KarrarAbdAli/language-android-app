package com.karrarabdali.languages.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.karrarabdali.languages.data.ImageStore
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.models.*
import kotlinx.coroutines.CancellationException
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Every kind of picture the course uses. Pictures never catch taps themselves: the card or button
// around them does, so a large picture cut down to a small card cannot steal taps from its neighbours.

/// Loads a picture from the server and hands it to `content` once it is there.
@Composable
fun LoadedImage(url: String?, modifier: Modifier = Modifier, content: @Composable BoxScope.(ImageBitmap) -> Unit) {
    var image by remember(url) { mutableStateOf(url?.let { ImageStore.cached(it) }) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        if (url == null || image != null) return@LaunchedEffect
        try {
            image = ImageStore.image(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val loaded = image
        if (loaded != null) {
            content(loaded)
        } else {
            Box(Modifier.matchParentSize().background(Theme.ink.copy(alpha = 0.06f)))
            if (failed) Icon(symbol("photo"), null, tint = Theme.inkSoft)
        }
    }
}

/// A picture from the server that fills its frame.
@Composable
fun RemoteImage(url: String?, modifier: Modifier = Modifier) {
    LoadedImage(url, modifier.clipToBounds()) {
        Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}

/// Set by the picture pinned at the top of a lesson (`PinnedPictureLayout`): there a painting of
/// another shape than its frame shows whole instead of cut to fill it, so no head is cut off.
val LocalWholePaintings = staticCompositionLocalOf { false }

/// True when filling the frame would cut away more than a sixth of the painting,
/// as with a square painting in a wide frame.
fun cutsMuch(imageW: Float, imageH: Float, frameW: Float, frameH: Float): Boolean {
    if (imageW <= 0f || imageH <= 0f || frameW <= 0f || frameH <= 0f) return false
    val r = (imageW / imageH) / (frameW / frameH)
    return max(r, 1 / r) > 1.2f
}

/// A tiny copy of a painting. Drawn large it is a soft blur of the painting, on every Android
/// version (Modifier.blur needs Android 12). Shrunk a quarter at a time, so every pixel counts.
private fun softCopy(image: ImageBitmap): ImageBitmap {
    var src = image
    val short = 12
    while (min(src.width, src.height) > short) {
        val k = max(min(src.width, src.height) / 4, short).toFloat() / min(src.width, src.height)
        val w = max((src.width * k).roundToInt(), 1)
        val h = max((src.height * k).roundToInt(), 1)
        val out = ImageBitmap(w, h)
        androidx.compose.ui.graphics.Canvas(out).drawImageRect(
            src, IntOffset.Zero, IntSize(src.width, src.height), IntOffset.Zero, IntSize(w, h),
            Paint().apply { filterQuality = FilterQuality.Low },
        )
        src = out
    }
    return src
}

/// A painting that fills its frame, slid or zoomed so that its focus point stays in view.
/// At the top of a lesson, a painting whose shape is far from its frame's shows whole (`WholePainting`).
@Composable
fun PaintingView(path: String, focus: Focus? = null, modifier: Modifier = Modifier, ring: Boolean = false) {
    val store = LocalCourseStore.current
    val whole = LocalWholePaintings.current && (focus?.z ?: 1.0) <= 1.0
    LoadedImage(store.asset(path), modifier.clipToBounds()) { image ->
        BoxWithConstraints(Modifier.matchParentSize()) {
            val frame = constraints
            if (whole && cutsMuch(image.width.toFloat(), image.height.toFloat(), frame.maxWidth.toFloat(), frame.maxHeight.toFloat())) {
                WholePainting(image, Modifier.matchParentSize())
            } else {
                FilledPainting(image, focus, ring, Modifier.matchParentSize())
            }
        }
    }
}

@Composable
private fun FilledPainting(image: ImageBitmap, focus: Focus?, ring: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val frame = size
        val fill = max(frame.width / image.width, frame.height / image.height)
        val scale = fill * max(focus?.z ?: 1.0, 1.0).toFloat()
        val w = image.width * scale
        val h = image.height * scale
        val fx = ((focus?.x ?: 50.0) / 100).toFloat()
        val fy = ((focus?.y ?: 50.0) / 100).toFloat()
        val x = min(0f, max(frame.width - w, frame.width / 2 - fx * w))
        val y = min(0f, max(frame.height - h, frame.height / 2 - fy * h))
        drawImage(image, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()))
        // a white ring on the focus point, to show which thing it is
        if (ring && focus != null) {
            val r = min(frame.width, frame.height) * 0.17f
            val at = Offset(x + fx * w, y + fy * h)
            drawCircle(Color.Black.copy(alpha = 0.3f), r, at, style = Stroke(5.dp.toPx()))
            drawCircle(Color.White, r, at, style = Stroke(3.dp.toPx()))
        }
    }
}

/// A whole painting in a frame of another shape: the painting fits inside, and a soft, blurred copy
/// of it fills the rest, so nothing is cut off and the frame never shows empty bands.
@Composable
private fun WholePainting(image: ImageBitmap, modifier: Modifier) {
    val soft = remember(image) { softCopy(image) }
    Box(modifier) {
        // the tiny copy drawn large is soft already; the blur (Android 12 and later) smooths it out
        Image(
            soft, null, Modifier.matchParentSize().blur(18.dp, BlurredEdgeTreatment.Rectangle),
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
        )
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.12f)))
        Canvas(Modifier.matchParentSize()) {
            val frame = size
            val fit = min(frame.width / image.width, frame.height / image.height)
            val w = image.width * fit
            val h = image.height * fit
            val x = (frame.width - w) / 2
            val y = (frame.height - h) / 2
            // a soft shadow around the painting
            for (k in 1..4) {
                val d = k * 2.dp.toPx()
                drawRect(Color.Black.copy(alpha = 0.035f), Offset(x - d, y - d + 2.dp.toPx()), Size(w + 2 * d, h + 2 * d))
            }
            drawImage(image, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()))
        }
    }
}

/// Any lesson picture: a painting, a close-up of a scene word, a flag or a colour.
@Composable
fun PicView(pic: Pic, modifier: Modifier = Modifier) {
    Box(modifier.clipToBounds()) {
        when (pic) {
            is PaintedPic -> PaintingView(pic.img, pic.focus, Modifier.matchParentSize())
            is Pic.SceneWord -> SceneWordCrop(pic.unit, pic.word, Modifier.matchParentSize())
            is Pic.Flag -> FlagView(pic.colors, pic.vertical, Modifier.matchParentSize())
            is Pic.Color -> SwatchCard(pic.hex, Modifier.matchParentSize())
        }
    }
}

/// The part of a scene around one of its words, found by the word.
@Composable
fun SceneWordCrop(unit: String, word: String, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    var found by remember(unit, word) { mutableStateOf<Pair<String, SceneItem>?>(null) }
    LaunchedEffect(unit, word) {
        val scene = runCatching { store.scene(unit) }.getOrNull() ?: return@LaunchedEffect
        val item = scene.items.firstOrNull { it.w == word } ?: return@LaunchedEffect
        found = scene.img to item
    }
    val f = found
    if (f != null) SceneCrop(f.first, f.second, modifier = modifier) else Box(modifier.background(Theme.ink.copy(alpha = 0.06f)))
}

/// The part of a scene around one of its words, with a ring on the thing itself.
/// The same sums as the website's picCrop() in learn.js, so both show the same close-up.
@Composable
fun SceneCrop(img: String, item: SceneItem, ring: Boolean = true, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    LoadedImage(store.asset(img), modifier.clipToBounds()) { image ->
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // The website's crop (sceneCrop) for a square frame. A wide or tall frame
            // keeps the same zoom on its shorter side and shows more on the longer one.
            val ratio = image.height.toFloat() / max(image.width, 1)
            val lens = item.lens(ratio.toDouble())
            val bgW = max(max(min(w, h) / lens.s.toFloat(), w), h / ratio)
            val bgH = bgW * ratio
            val px = if (bgW > w) ((lens.x.toFloat() / 100 * bgW - w / 2) / (bgW - w)).coerceIn(0f, 1f) else 0.5f
            val py = if (bgH > h) ((lens.y.toFloat() / 100 * bgH - h / 2) / (bgH - h)).coerceIn(0f, 1f) else 0.5f
            val ox = (w - bgW) * px
            val oy = (h - bgH) * py
            drawImage(image, dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()), dstSize = IntSize(bgW.roundToInt(), bgH.roundToInt()))
            // a close-up that fits the whole thing needs no ring to show which it is
            if (ring && !lens.fits) {
                val d = min(w, h) * 0.3f
                val center = Offset(bgW * item.x.toFloat() / 100 + ox, bgH * item.y.toFloat() / 100 + oy)
                val line = 3.dp.toPx()
                drawCircle(Color.Black.copy(alpha = 0.3f), radius = d / 2 - line / 2, center = center, style = Stroke(line + 2.dp.toPx()))
                drawCircle(Color.White, radius = d / 2 - line / 2, center = center, style = Stroke(line))
            }
        }
    }
}

/// The part of the scene a close-up of a word shows (docs/api.md, Close-ups): centred on the
/// thing's box and wide enough for all of it, or around the dot for a word with no box.
/// `s` is the width shown as a part of the picture's width.
data class Lens(val x: Double, val y: Double, val s: Double, val fits: Boolean)

/// `k` is the picture's height / width.
fun SceneItem.lens(k: Double = 9.0 / 16): Lens {
    val b = box
    if (b == null || b.size != 4) return Lens(x, y, ((zoom ?: 0.2) / 0.8).coerceIn(1.0 / 7, 0.4), false)
    val s = (hypot((b[2] - b[0]) / 100, (b[3] - b[1]) / 100 * k) * 1.15).coerceIn(0.08, minOf(k, 0.42))
    return Lens((b[0] + b[2]) / 2, (b[1] + b[3]) / 2, s, true)
}

/// The part of a 16:9 scene that a square close-up of this word shows (`SceneCrop`), in percent
/// of the picture. Near an edge the close-up slides inwards, so the word is off centre.
val SceneItem.cropWindow: Rect
    get() {
        val lens = lens()
        val zoom = 1 / lens.s
        val tall = zoom * 9 / 16
        val px = if (zoom > 1) ((lens.x / 100 * zoom - 0.5) / (zoom - 1)).coerceIn(0.0, 1.0) else 0.5
        val py = if (tall > 1) ((lens.y / 100 * tall - 0.5) / (tall - 1)).coerceIn(0.0, 1.0) else 0.5
        val t = max(tall, 1.0)
        val left = px * (1 - 1 / zoom) * 100
        val top = py * (1 - 1 / t) * 100
        return Rect(left.toFloat(), top.toFloat(), (left + 100 / zoom).toFloat(), (top + 100 / t).toFloat())
    }

/// Another word whose dot is in this word's close-up, with a small margin. A quiz never offers
/// such a word as a wrong answer: the close-up may show it better than the word asked for.
fun SceneItem.shows(other: SceneItem): Boolean =
    cropWindow.inflate(3f).contains(Offset(other.x.toFloat(), other.y.toFloat()))

/// A word-list word's picture card, square: a close-up of a scene, its own painting, or a drawn card.
@Composable
fun WordPicture(card: PictureCard, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    Box(modifier.clipToBounds()) {
        val fill = Modifier.matchParentSize()
        when (card) {
            is PictureCard.Scene -> SceneRefCrop(card.ref, fill)
            is PictureCard.Painting -> RemoteImage(store.asset(card.path), fill)
            is PictureCard.Number -> NumberCard(card.figure, fill)
            is PictureCard.Swatch -> SwatchCard(card.css, fill)
            is PictureCard.Week -> WeekCard(card.day, fill)
            PictureCard.None -> Box(fill.background(Theme.ink.copy(alpha = 0.06f)))
        }
    }
}

/// Word `i` of scene `u`, cut from the scene.
@Composable
fun SceneRefCrop(ref: SceneWordRef, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    var found by remember(ref) { mutableStateOf<Pair<String, SceneItem>?>(null) }
    LaunchedEffect(ref) {
        val scene = runCatching { store.scene(ref.u) }.getOrNull() ?: return@LaunchedEffect
        if (ref.i < scene.items.size) found = scene.img to scene.items[ref.i]
    }
    val f = found
    if (f != null) SceneCrop(f.first, f.second, modifier = modifier) else Box(modifier.background(Theme.ink.copy(alpha = 0.06f)))
}

/// A number or ordinal, drawn.
@Composable
fun NumberCard(figure: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Theme.tintSun), contentAlignment = Alignment.Center) {
        val size = maxWidth.value * if (figure.length > 4) 0.16f else 0.34f
        Text(
            figure, fontSize = size.sp, fontWeight = FontWeight.Black, color = Theme.ink, maxLines = 1,
            softWrap = false, modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/// A colour, drawn as a tile. Gold and silver come as CSS gradients.
@Composable
fun SwatchCard(css: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Theme.ink.copy(alpha = 0.05f)), contentAlignment = Alignment.Center) {
        val side = min(maxWidth.value, maxHeight.value).dp
        val colors = allColorsInCSS(css).ifEmpty { listOf(Color.Gray) }
        val shape = RoundedCornerShape(side * 0.12f)
        val brush = if (colors.size == 1) Brush.linearGradient(listOf(colors[0], colors[0])) else Brush.linearGradient(colors)
        Box(
            Modifier
                .size(side * 0.62f)
                .shadow(side * 0.04f, shape)
                .background(brush, shape)
                .border(1.5.dp, Color.Black.copy(alpha = 0.14f), shape),
        )
    }
}

/// A week of seven squares with one day lit (1 is Monday).
@Composable
fun WeekCard(day: Int, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.background(Theme.tintViolet).padding(horizontal = 14.dp),
    ) {
        for (d in 1..7) {
            val lit = d == day
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .zIndex(if (lit) 1f else 0f)
                    .scale(if (lit) 1.45f else 1f)
                    .then(if (lit) Modifier.shadow(2.dp, RoundedCornerShape(4.dp)) else Modifier)
                    .background(
                        if (lit) Theme.accent else Theme.ink.copy(alpha = if (d > 5) 0.24f else 0.13f),
                        RoundedCornerShape(4.dp),
                    ),
            )
        }
    }
}

/// A flag drawn as stripes, top to bottom (left to right when vertical).
@Composable
fun FlagView(colors: List<String>, vertical: Boolean = false, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Theme.tintSky), contentAlignment = Alignment.Center) {
        val w = maxWidth * 0.72f
        val h = w * 0.62f
        val stripes = Modifier.size(w, h).shadow(3.dp).border(1.dp, Color.Black.copy(alpha = 0.15f))
        if (vertical) {
            Row(stripes) { colors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(hex(it))) } }
        } else {
            Column(stripes) { colors.forEach { Box(Modifier.weight(1f).fillMaxWidth().background(hex(it))) } }
        }
    }
}

/// The website's gender symbol for m, f, n or p, in its colour from roles.json.
@Composable
fun GenderMark(key: String, size: Dp = 16.dp) {
    val store = LocalCourseStore.current
    val role = store.role(key) ?: return
    val vector = role.symbol?.let { Assets.symbol(it) } ?: return
    Icon(
        vector, role.name(store.lang), tint = role.composeColor,
        modifier = Modifier.size(size),
    )
}
