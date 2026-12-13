package com.karrarabdali.languages.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/// The learning layout: a picture pinned at the top that never scrolls away, and the content scrolling
/// underneath it. The picture can change as the learner moves through the content.
/// On a wide, short screen (an open foldable, a phone or tablet on its side) the picture sits on the
/// left at full height instead, and the content scrolls beside it.
@Composable
fun PinnedPictureLayout(
    aspect: Float = 16f / 9f,
    /// The picture's height is capped at this share of the screen, so the content keeps room.
    maxShare: Float = 0.36f,
    /// When this changes (another step of the lesson), the content scrolls back to its top.
    scrollKey: Any = 0,
    modifier: Modifier = Modifier,
    picture: @Composable () -> Unit,
    bar: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // While the keyboard is up the picture folds away, so the field being typed in keeps its room.
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val scroll = rememberScrollState()
    val contentScroller = remember(scroll) { ContentScroller(scroll) }
    LaunchedEffect(scrollKey) { scroll.scrollTo(0) }
    val scroller: @Composable (Modifier) -> Unit = { modifier ->
        Box(
            modifier.onGloballyPositioned { contentScroller.viewport = it }.verticalScroll(scroll),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                CompositionLocalProvider(LocalContentScroller provides contentScroller) { content() }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().paperBackground()) {
        if (sideBySide(maxWidth, maxHeight)) {
            // the picture as large as the height allows, but never more than about half the width
            val width = minOf(maxWidth * 0.55f, maxHeight * aspect)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(width).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width, width / aspect).clipToBounds()) { picture() }
                    Box(Modifier.align(Alignment.CenterEnd).width(1.dp).fillMaxHeight().background(Theme.hair))
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    bar()
                    scroller(Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            val target = if (keyboard) 0.dp else minOf(maxWidth / aspect, maxHeight * maxShare)
            val height by animateDpAsState(target)
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
                    picture()
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(Theme.hair))
                }
                bar()
                scroller(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/// The scroll of a `PinnedPictureLayout`'s content, so a part of it can scroll itself into view, as
/// `ScrollViewReader.scrollTo(id, anchor:)` does on iOS.
class ContentScroller(private val state: ScrollState) {
    internal var viewport: LayoutCoordinates? = null

    private fun top(target: LayoutCoordinates): Float? {
        val view = viewport ?: return null
        if (!view.isAttached || !target.isAttached) return null
        return view.localPositionOf(target, Offset.Zero).y
    }

    private suspend fun by(dy: Float) {
        if (dy != 0f) state.animateScrollTo((state.value + dy).roundToInt().coerceIn(0, state.maxValue))
    }

    /// Puts the target's top at the top of the visible area.
    suspend fun toTop(target: LayoutCoordinates) {
        by(top(target) ?: return)
    }

    /// Scrolls as little as needed to show the target whole; its top, when it is taller than the view.
    suspend fun reveal(target: LayoutCoordinates) {
        val y = top(target) ?: return
        val height = viewport?.size?.height ?: return
        val bottom = y + target.size.height
        by(if (y < 0) y else if (bottom > height) minOf(bottom - height, y) else 0f)
    }

    /// Scrolls to the end of the content.
    suspend fun toEnd() {
        state.animateScrollTo(state.maxValue)
    }
}

val LocalContentScroller = staticCompositionLocalOf<ContentScroller?> { null }

/// A place in the content to scroll to. Inside a `PinnedPictureLayout` it moves that layout's scroll
/// itself; elsewhere it is brought into view in the nearest scroll.
@OptIn(ExperimentalFoundationApi::class)
class ViewAnchor {
    internal val requester = BringIntoViewRequester()
    internal var coords: LayoutCoordinates? = null
    internal var scroller: ContentScroller? = null

    /// Its top at the top of the visible area.
    suspend fun toTop() {
        val s = scroller
        val c = coords
        if (s != null && c != null) s.toTop(c) else requester.bringIntoView()
    }

    /// As little scrolling as shows it.
    suspend fun reveal() {
        val s = scroller
        val c = coords
        if (s != null && c != null) s.reveal(c) else requester.bringIntoView()
    }

    /// The end of the content (for an anchor at the bottom of it).
    suspend fun toEnd() {
        val s = scroller
        if (s != null) s.toEnd() else requester.bringIntoView()
    }
}

@Composable
fun rememberViewAnchor(): ViewAnchor = remember { ViewAnchor() }

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.viewAnchor(anchor: ViewAnchor): Modifier = composed {
    anchor.scroller = LocalContentScroller.current
    bringIntoViewRequester(anchor.requester).onGloballyPositioned { anchor.coords = it }
}

/// Wide and short: at least 640 dp wide and clearly wider than tall.
fun sideBySide(width: Dp, height: Dp): Boolean = width >= 640.dp && width > height * 1.2f

/// A segmented bar under a pinned picture: Story / Questions / Words ...
@Composable
fun <Step> StepBar(steps: List<Step>, selection: Step, onSelect: (Step) -> Unit, label: (Step) -> String, done: (Step) -> Boolean = { false }) {
    Box(Modifier.fillMaxWidth().background(Theme.paper).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().clip(CircleShape).background(Theme.card).border(1.dp, Theme.hair, CircleShape).padding(4.dp),
        ) {
            for (step in steps) {
                val on = step == selection
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (on) Theme.ink else Theme.card.copy(alpha = 0f))
                        .clickable(role = Role.Tab) { onSelect(step) }
                        .semantics { selected = on }
                        .padding(vertical = 9.dp),
                ) {
                    if (done(step)) Icon(symbol("checkmark.circle.fill"), null, tint = if (on) Theme.card else Theme.good, modifier = Modifier.size(17.dp))
                    Text(label(step), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) Theme.card else Theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/// A short heading inside a lesson.
@Composable
fun BlockTitle(text: String, symbol: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().semantics { heading() }) {
        if (symbol != null) Icon(symbol(symbol), null, tint = Theme.accent, modifier = Modifier.size(20.dp))
        Text(text, style = display(19.sp, FontWeight.Bold), color = Theme.ink)
    }
}

/// The intro line at the top of a lesson.
@Composable
fun IntroNote(text: String) {
    Text(
        text, style = Type.callout, color = Theme.ink,
        modifier = Modifier.fillMaxWidth().background(Theme.tintSun, RoundedCornerShape(16.dp)).padding(14.dp),
    )
}
