package com.karrarabdali.languages.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.models.Markup
import com.karrarabdali.languages.models.SceneItem
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/// A painted scene with its numbered dots. The whole picture is always in view; pinch or use the
/// zoom buttons to look closer, and the dots keep their size so that close ones move apart.
/// The chosen dot sits on top. A tap on a dot always counts at once: there is no double-tap.
/// With `numbers`, a button in the corner hides the dots to show the painting itself; with `follow`,
/// another one makes the picture zoom to each word as it is chosen.
@Composable
fun SceneCanvas(
    image: ImageBitmap?,
    items: List<SceneItem>,
    selected: Int?,
    heard: Set<Int> = emptySet(),
    tone: Color = Theme.sun,
    numbers: MutableState<Boolean>? = null,
    follow: MutableState<Boolean>? = null,
    modifier: Modifier = Modifier,
    onTap: (Int) -> Unit,
) {
    val maxZoom = 4f
    val aspect = image?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
    val scope = rememberCoroutineScope()
    val zoom = remember { Animatable(1f) }
    val panX = remember { Animatable(0f) }
    val panY = remember { Animatable(0f) }

    BoxWithConstraints(modifier.aspectRatio(aspect).clipToBounds()) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val dot = (maxWidth * 0.056f).coerceIn(22.dp, 30.dp)

        /// Keeps the zoomed picture covering its frame.
        fun clamp(x: Float, y: Float, z: Float): Offset {
            val maxX = (z - 1) * w / 2
            val maxY = (z - 1) * h / 2
            return Offset(x.coerceIn(-maxX, maxX), y.coerceIn(-maxY, maxY))
        }

        /// The pan that puts word `index` (the middle of its thing) in the middle, as far as the picture allows.
        fun focus(index: Int, z: Float): Offset {
            val lens = items[index].lens((1 / aspect).toDouble())
            return clamp((0.5f - lens.x.toFloat() / 100) * w * z, (0.5f - lens.y.toFloat() / 100) * h * z, z)
        }

        /// How close to come when following the chosen word: the whole thing with some of the scene around it.
        fun followZoom(index: Int): Float =
            (0.55 / items[index].lens((1 / aspect).toDouble()).s).toFloat().coerceIn(1.6f, maxZoom)

        fun animateTo(z: Float, pan: Offset) {
            scope.launch { zoom.animateTo(z, spring()) }
            scope.launch { panX.animateTo(pan.x, spring()) }
            scope.launch { panY.animateTo(pan.y, spring()) }
        }

        LaunchedEffect(selected) {
            if (selected == null || selected >= items.size) return@LaunchedEffect
            if (follow?.value == true) {
                val next = followZoom(selected)
                animateTo(next, focus(selected, next))
            } else if (zoom.value > 1) {
                // when zoomed in, slide the chosen word into view
                animateTo(zoom.value, focus(selected, zoom.value))
            }
        }
        val following = follow?.value
        var firstFollow by remember { mutableStateOf(true) }
        LaunchedEffect(following) {
            if (firstFollow) { firstFollow = false; return@LaunchedEffect }
            if (following == true && selected != null && selected < items.size) {
                val next = followZoom(selected)
                animateTo(next, focus(selected, next))
            } else if (following == false) {
                animateTo(1f, Offset.Zero)
            }
        }
        val showDots = numbers?.value ?: true
        val dotAlpha by animateFloatAsState(if (showDots) 1f else 0f)

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(w, h) {
                    detectTransformGestures { _, pan, change, _ ->
                        val z = (zoom.value * change).coerceIn(1f, maxZoom)
                        val next = if (z > 1f) clamp(panX.value + pan.x, panY.value + pan.y, z) else Offset.Zero
                        scope.launch {
                            zoom.snapTo(z)
                            panX.snapTo(next.x)
                            panY.snapTo(next.y)
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = zoom.value
                    scaleY = zoom.value
                    translationX = panX.value
                    translationY = panY.value
                },
        ) {
            if (image != null) {
                Image(image, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(Theme.ink.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Theme.accent)
                }
            }
            val hit = maxOf(dot, 32.dp)
            val hitPx = with(density) { hit.toPx() }
            items.forEachIndexed { index, item ->
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset((w * item.x / 100 - hitPx / 2).roundToInt(), (h * item.y / 100 - hitPx / 2).roundToInt()) }
                        .size(hit)
                        .zIndex(if (selected == index) 2f else 1f)
                        .graphicsLayer {
                            val s = (if (pressed) 0.9f else 1f) / zoom.value
                            scaleX = s
                            scaleY = s
                            alpha = dotAlpha
                        }
                        .then(
                            if (showDots) Modifier.clickable(source, null) { onTap(index) }
                                .clearAndSetSemantics {
                                    contentDescription = T("{n}, {word}", mapOf("word" to Markup.plain(item.w)), n = index + 1)
                                    role = Role.Button
                                    this.selected = selected == index
                                }
                            else Modifier.clearAndSetSemantics { },
                        ),
                ) {
                    SceneDot(index + 1, selected == index, heard = index in heard, tone = tone, size = dot)
                }
            }
        }

        // the buttons in the top corner: zoom to each word or not, and hide or show the numbers
        if (numbers != null || follow != null) {
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (follow != null) {
                    ZoomButton(
                        "scope", if (follow.value) T("Stop zooming to each word") else T("Zoom to each word"), on = follow.value,
                    ) { follow.value = !follow.value }
                }
                if (numbers != null) NumbersButton(numbers.value) { numbers.value = !numbers.value }
            }
        }

        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (zoom.value > 1.01f) {
                ZoomButton("arrow.down.right.and.arrow.up.left", T("Show the whole picture")) { animateTo(1f, Offset.Zero) }
            }
            if (zoom.value < maxZoom - 0.01f) {
                ZoomButton("plus.magnifyingglass", T("Zoom in")) {
                    val now = zoom.value
                    val next = minOf(now * 1.8f, maxZoom)
                    val pan = if (selected != null && selected < items.size) focus(selected, next)
                    else clamp(panX.value * next / now, panY.value * next / now, next)
                    animateTo(next, pan)
                }
            }
        }
    }
}

@Composable
fun SceneDot(number: Int, selected: Boolean, heard: Boolean = false, tone: Color, size: Dp = 24.dp) {
    val scale by animateFloatAsState(if (selected) 1.3f else 1f, spring())
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .scale(scale)
            .shadow(2.dp, CircleShape)
            .background(if (selected) Theme.accent else Color.White, CircleShape)
            .border(2.dp, if (selected) Color.White else if (heard) Theme.good else tone, CircleShape),
    ) {
        Text(
            "$number", fontSize = (size.value * (if (number > 99) 0.36f else 0.48f)).sp, fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else hex("#1D2A44"), maxLines = 1,
        )
    }
}

/// A round button on the picture; `on` (a toggle that is on) fills it with the accent colour.
@Composable
private fun ZoomButton(symbol: String, label: String, on: Boolean = false, action: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .shadow(3.dp, CircleShape)
            .background(if (on) Theme.accent else Theme.card.copy(alpha = 0.92f), CircleShape)
            .clickable(role = Role.Button, onClick = action)
            .clearAndSetSemantics { contentDescription = label; role = Role.Button; selected = on },
    ) {
        Icon(symbol(symbol), null, tint = if (on) Color.White else Theme.ink, modifier = Modifier.size(20.dp))
    }
}

/// Hides the numbers on the picture, or shows them again: a small dot with a 1, struck through when hidden.
@Composable
private fun NumbersButton(on: Boolean, action: () -> Unit) {
    val label = if (on) T("Hide numbers") else T("Show numbers")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .shadow(3.dp, CircleShape)
            .background(Theme.card.copy(alpha = 0.92f), CircleShape)
            .clickable(role = Role.Button, onClick = action)
            .clearAndSetSemantics { contentDescription = label; role = Role.Button },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { alpha = if (on) 1f else 0.55f }
                .background(Color.White, CircleShape)
                .border(2.dp, Theme.sun, CircleShape),
        ) {
            Text("1", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = hex("#1D2A44"), maxLines = 1)
        }
        if (!on) {
            Box(
                Modifier
                    .size(width = 30.dp, height = 3.dp)
                    .graphicsLayer { rotationZ = -45f }
                    .background(Theme.ink, CircleShape),
            )
        }
    }
}
