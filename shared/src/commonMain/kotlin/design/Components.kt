package com.karrarabdali.languages.design

import com.russhwolf.settings.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.models.CourseLevel
import com.karrarabdali.languages.models.Level
import com.karrarabdali.languages.models.Markup
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

// The app's building blocks. Screens are made of these, so the look stays the same everywhere.

// MARK: Surfaces

/// A card: white (or deep blue at night) with soft corners, a hairline and a soft shadow.
@Composable
fun Modifier.card(padding: Dp = 16.dp, radius: Dp = Theme.radius): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(4.dp, shape, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.1f))
        .background(Theme.card, shape)
        .border(1.dp, Theme.hair, shape)
        .padding(padding)
}

/// A surface with the card look but no padding, for cards with a picture on top.
@Composable
fun Modifier.cardSurface(radius: Dp = Theme.radius, elevation: Dp = 4.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.1f))
        .clip(shape)
        .background(Theme.card)
        .border(1.dp, Theme.hair, shape)
}

/// The warm page colour behind a screen.
@Composable
fun Modifier.paperBackground(): Modifier = background(Theme.paper)

/// A button made of any content: tap it, and it reads as a button. Faded and quiet while closed.
@Composable
fun Modifier.tappable(enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier =
    this.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)

// MARK: Levels and progress

/// A level as on the website's level tabs: a coloured stripe, the level, its name and how much is done.
@Composable
fun LevelCard(level: Level, name: String, fraction: Double, selected: Boolean, fill: Boolean = false) {
    val scale by animateFloatAsState(if (selected) 1f else 0.97f, spring())
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .scale(scale)
            // 150 wide in the scrolling row; `fill` takes the width it is given (the row of a wide window)
            .then(if (fill) Modifier.fillMaxWidth().height(112.dp) else Modifier.size(width = 150.dp, height = 112.dp))
            .shadow(if (selected) 8.dp else 3.dp, shape, spotColor = Color.Black.copy(alpha = if (selected) 0.2f else 0.1f))
            .clip(shape)
            .background(Theme.card)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Theme.ink else Theme.hair, shape),
    ) {
        Box(Modifier.width(7.dp).fillMaxHeight().background(level.tone))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).fillMaxHeight()) {
            Text(level.rawValue, style = display(28.sp), color = Theme.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                name.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = Type.mono,
                letterSpacing = 1.2.sp, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressBar(fraction, tone = level.tone, modifier = Modifier.weight(1f))
                Text("${(fraction * 100).roundToInt()}%", style = badge(12.sp), color = Theme.inkSoft)
            }
        }
    }
}

/// How the level cards are laid out. Adaptive: when the window is wide enough (a desktop, a tablet),
/// the six cards share the width in one row, centred; otherwise they scroll. Scrolling: always the
/// scrolling row of 150 dp cards, the first design. Change `LevelStripStyle` to switch back.
enum class LevelStripStyle { Adaptive, Scrolling }

val levelStripStyle = LevelStripStyle.Adaptive

/// The row of level cards at the top of every tab. Tapping a card changes the level everywhere.
@Composable
fun LevelStrip() {
    val store = LocalCourseStore.current
    val levels = store.course?.levels ?: emptyList()
    if (levelStripStyle == LevelStripStyle.Scrolling) {
        ScrollingLevels()
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // six cards of at least 116 dp (a tablet held upright fits them), the gaps and the side margins
        val needed = 116.dp * levels.size + 12.dp * (levels.size - 1).coerceAtLeast(0) + 32.dp
        if (levels.isEmpty() || maxWidth < needed) {
            ScrollingLevels()
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                levels.forEach { level ->
                    Box(Modifier.weight(1f, fill = false).widthIn(min = 116.dp, max = 260.dp)) { LevelTab(level, fill = true) }
                }
            }
        }
    }
}

@Composable
private fun ScrollingLevels() {
    val store = LocalCourseStore.current
    val levels = store.course?.levels ?: emptyList()
    val state = rememberLazyListState()
    val chosen = levels.indexOfFirst { it.id == store.level }
    LaunchedEffect(chosen) { if (chosen >= 0) state.animateScrollToItem(maxOf(chosen - 1, 0)) }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(levels, key = { _, it -> it.id.rawValue }) { _, level -> LevelTab(level, fill = false) }
    }
}

/// One level card that chooses its level, read as a tab.
@Composable
private fun LevelTab(level: CourseLevel, fill: Boolean) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val name = store.levelName(level.id)
    val fraction = progress.fraction(level)
    val on = store.level == level.id
    Box(
        Modifier
            .clickable(role = Role.Tab) { store.level = level.id }
            .clearAndSetSemantics {
                contentDescription = T("{level}, {name}, {n}% done", mapOf("level" to level.id.rawValue, "name" to name, "n" to (fraction * 100).toInt()))
                selected = on
                role = Role.Tab
            },
    ) {
        LevelCard(level.id, name, fraction, on, fill)
    }
}

@Composable
fun ProgressBar(fraction: Double, tone: Color = Theme.accent, height: Dp = 6.dp, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction.coerceIn(0.0, 1.0).toFloat(), spring())
    BoxWithConstraints(modifier.fillMaxWidth().height(height).clip(CircleShape).background(Theme.ink.copy(alpha = 0.1f))) {
        val width = if (f > 0) maxOf(height, maxWidth * f) else 0.dp
        Box(Modifier.width(width).fillMaxHeight().clip(CircleShape).background(tone))
    }
}

@Composable
fun StarsView(stars: Int, size: Dp = 14.dp) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.clearAndSetSemantics { contentDescription = T("{n} of 3 stars", n = stars) },
    ) {
        repeat(3) { i ->
            Icon(
                symbol(if (i < stars) "star.fill" else "star"), null,
                tint = if (i < stars) Theme.sun else Theme.ink.copy(alpha = 0.2f),
                modifier = Modifier.size(size + 2.dp),
            )
        }
    }
}

// MARK: Labels

/// A small capsule label: "8 min", "Listening", "12 words".
@Composable
fun Pill(text: String, symbol: String? = null, tone: Color = Theme.ink) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clip(CircleShape).background(tone.copy(alpha = 0.1f)).padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        if (symbol != null) Icon(symbol(symbol), null, tint = tone, modifier = Modifier.size(13.dp))
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tone)
    }
}

/// A numbered circle, as on the website's lesson cards.
@Composable
fun NumberBadge(number: Int, tone: Color = Theme.sun, size: Dp = 34.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .shadow(2.dp, CircleShape)
            .background(tone, CircleShape)
            .border(2.5.dp, Color.White, CircleShape),
    ) {
        Text("$number", style = badge((size.value * 0.44f).sp), color = hex("#1D2A44"))
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = display(24.sp), color = Theme.ink)
        if (subtitle != null && !subtitle.repeats(title)) Text(subtitle, style = Type.subheadline, color = Theme.inkSoft)
    }
}

// MARK: Choosing

/// A row of chips to switch between parts of a screen: Scenes / Word lists, Listening / Reading ...
@Composable
fun <Option> ChipBar(
    options: List<Option>,
    selection: Option,
    onSelect: (Option) -> Unit,
    label: (Option) -> String,
    symbol: ((Option) -> String)? = null,
    tone: Color = Theme.ink,
) {
    val state = rememberLazyListState()
    // A chip chosen before (and kept) may sit past the edge: bring it into view.
    LaunchedEffect(Unit) { state.scrollToItem(maxOf(options.indexOf(selection) - 1, 0)) }
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(options) { _, option ->
            val on = option == selection
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) tone else Theme.card)
                    .border(1.dp, if (on) Color.Transparent else Theme.hair, CircleShape)
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .semantics { selected = on }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                val color = if (on) Theme.card else Theme.ink
                if (symbol != null) Icon(symbol(symbol(option)), null, tint = color, modifier = Modifier.size(17.dp))
                Text(label(option), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
            }
        }
    }
}

/// Two or three settings side by side, one picked, like a segmented control. Unlike the system
/// one, a long label wraps onto a second line instead of being cut: "Польською + українською".
@Composable
fun <Option> SegmentBar(
    title: String,
    options: List<Option>,
    selection: Option,
    onSelect: (Option) -> Unit,
    label: (Option) -> String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(13.dp))
            .background(Theme.ink.copy(alpha = 0.07f))
            .padding(3.dp)
            .semantics { contentDescription = title },
    ) {
        for (option in options) {
            val on = option == selection
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp)
                    .fillMaxHeight()
                    .then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(10.dp)).background(Theme.card, RoundedCornerShape(10.dp)) else Modifier)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .semantics { selected = on }
                    .padding(horizontal = 6.dp, vertical = 7.dp),
            ) {
                Text(
                    label(option), fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (on) Theme.ink else Theme.inkSoft, textAlign = TextAlign.Center, maxLines = 2,
                )
            }
        }
    }
}

// MARK: Buttons

/// The main action of a screen: a filled capsule. Greyed out while it cannot be used.
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    tone: Color = Theme.accent,
    enabled: Boolean = true,
    symbol: String? = null,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .scale(if (pressed) 0.98f else 1f)
            .alpha(if (pressed) 0.85f else 1f)
            .clip(CircleShape)
            .background(if (enabled) tone else Theme.ink.copy(alpha = 0.1f))
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
    ) {
        val color = if (enabled) Color.White else Theme.inkSoft
        if (symbol != null) {
            Icon(symbol(symbol), null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.Center)
    }
}

/// A quieter action: an outlined capsule. Faded while it cannot be used.
@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    symbol: String? = null,
    onClick: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(Theme.card)
            .border(BorderStroke(1.5.dp, Theme.hair), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        if (symbol != null) {
            Icon(symbol(symbol), null, tint = Theme.ink, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, textAlign = TextAlign.Center)
    }
}

/// A memory hint under a word: a small bulb and the line.
@Composable
fun HintLine(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.clearAndSetSemantics { contentDescription = T("Memory hint") + ": " + text },
    ) {
        Icon(symbol("lightbulb"), null, tint = Theme.accent, modifier = Modifier.size(14.dp).padding(top = 1.dp))
        Text(text, style = Type.caption, color = Theme.inkSoft)
    }
}

/// A bulb that opens a word's memory hint in a small bubble, for places with no room for the line.
@Composable
fun HintButton(text: String, tone: Color = Theme.accent) {
    var open by remember(text) { mutableStateOf(false) }
    Box {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tone.copy(alpha = 0.12f))
                .tappable(label = T("Memory hint")) { open = !open },
        ) {
            Icon(symbol(if (open) "lightbulb.fill" else "lightbulb"), null, tint = tone, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Theme.card) {
            Text(text, style = Type.subheadline, color = Theme.ink, modifier = Modifier.widthIn(max = 280.dp).padding(16.dp))
        }
    }
}

/// A round button that says a text in the course language.
@Composable
fun SpeakButton(text: String, pitch: Double = 1.0, size: Dp = 36.dp, onlyRecorded: Boolean = false, onTap: (() -> Unit)? = null) {
    // Shown only when the text has a recording (or the learner chose the device's voice): for texts
    // the website never says aloud, so they are not left to the device's voice.
    if (onlyRecorded && !Speaker.canSay(text)) return
    val store = LocalCourseStore.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Theme.accent.copy(alpha = 0.12f))
            .tappable(label = T("Listen")) {
                onTap?.invoke() // for example to show the example's picture at the top
                Speaker.say(text, store.voice, pitch)
            },
    ) {
        Icon(symbol("speaker.wave.2.fill"), null, tint = Theme.accent, modifier = Modifier.size(size * 0.5f))
    }
}

// MARK: Lesson cards

/// A big picture card for a lesson, scene or exam: the picture, a number, a label, the title and its
/// meaning, a line about it and how long it takes.
@Composable
fun LessonCard(
    picture: String?,
    title: String,
    subtitle: String,
    number: Int? = null,
    about: String? = null,
    label: Pair<String, String>? = null,
    minutes: Int? = null,
    tone: Color = Theme.sun,
    done: Boolean = false,
    stars: Int? = null,
    aspect: Float = 16f / 9f,
    modifier: Modifier = Modifier,
) {
    Column(modifier.cardSurface(elevation = 6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(aspect)) {
            RemoteImage(picture, Modifier.fillMaxSize())
            if (number != null) Box(Modifier.align(Alignment.TopStart).padding(12.dp)) { NumberBadge(number, tone) }
            if (label != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Theme.card.copy(alpha = 0.88f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(symbol(label.second), null, tint = Theme.ink, modifier = Modifier.size(14.dp))
                    Text(label.first, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                }
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RichText(title, style = display(21.sp), color = Theme.ink)
            if (!subtitle.repeats(Markup.plain(title))) {
                Text(subtitle, style = Type.subheadline, color = Theme.inkSoft)
            }
            if (!about.isNullOrEmpty()) {
                Text(about, style = Type.footnote, color = Theme.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        // cards side by side are equally tall; the row with the arrow sits at the foot of each
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            if (minutes != null) Pill(T("{n} min", n = minutes), symbol = "clock")
            Spacer(Modifier.weight(1f))
            if (stars != null && stars > 0) StarsView(stars)
            Spacer(Modifier.width(6.dp))
            Icon(
                symbol(if (done) "checkmark.circle.fill" else "arrow.right.circle.fill"), null,
                tint = if (done) Theme.good else Theme.accent, modifier = Modifier.size(28.dp),
            )
        }
    }
}

// MARK: Loading

sealed interface Loadable<out Value> {
    data object Loading : Loadable<Nothing>
    data class Loaded<Value>(val value: Value) : Loadable<Value>
    data class Failed(val message: String) : Loadable<Nothing>
}

/// Loads something from the course, shows a spinner while it comes, and an error with Try again.
@Composable
fun <Value> AsyncContent(id: Any, load: suspend () -> Value, content: @Composable (Value) -> Unit) {
    var state by remember(id) { mutableStateOf<Loadable<Value>>(Loadable.Loading) }
    var attempt by remember(id) { mutableIntStateOf(0) }
    LaunchedEffect(id, attempt) {
        state = Loadable.Loading
        state = try {
            Loadable.Loaded(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Loadable.Failed(e.message ?: e.toString())
        }
    }
    when (val s = state) {
        Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Theme.accent) }
        is Loadable.Loaded -> content(s.value)
        is Loadable.Failed -> Unavailable(
            title = T("Can't load this"), symbol = "exclamationmark.triangle", message = s.message,
        ) { PrimaryButton(T("Try again"), Modifier.widthIn(max = 260.dp)) { attempt += 1 } }
    }
}

/// A big symbol, a title, a line and actions, in the middle of an empty screen
/// (ContentUnavailableView in the iOS app).
@Composable
fun Unavailable(title: String, symbol: String, message: String, actions: @Composable ColumnScope.() -> Unit = {}) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().padding(32.dp),
    ) {
        Icon(symbol(symbol), null, tint = Theme.inkSoft, modifier = Modifier.size(48.dp))
        Text(title, style = display(22.sp, FontWeight.Bold), color = Theme.ink, textAlign = TextAlign.Center)
        Text(message, style = Type.subheadline, color = Theme.inkSoft, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        actions()
    }
}

/// A short note in an empty place.
@Composable
fun EmptyNote(text: String, symbol: String = "sparkles") {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
    ) {
        Icon(symbol(symbol), null, tint = Theme.inkSoft.copy(alpha = 0.6f), modifier = Modifier.size(34.dp))
        Text(text, style = Type.callout, color = Theme.inkSoft, textAlign = TextAlign.Center)
    }
}

/// A shape for the clip of a picture card's corners.
fun rounded(radius: Dp): Shape = RoundedCornerShape(radius)

// MARK: Settings kept on the device

/// A setting kept on the device that a screen reads and changes, like SwiftUI's @AppStorage:
/// `var cover by rememberStored("scene.cover", false)`.
@Composable
fun rememberStored(key: String, default: Boolean): MutableState<Boolean> = remember(key) {
    val settings = Settings()
    Stored(mutableStateOf(settings.getBoolean(key, default))) { settings.putBoolean(key, it) }
}

@Composable
fun rememberStored(key: String, default: String): MutableState<String> = remember(key) {
    val settings = Settings()
    Stored(mutableStateOf(settings.getString(key, default))) { settings.putString(key, it) }
}

private class Stored<T>(private val state: MutableState<T>, private val write: (T) -> Unit) : MutableState<T> {
    override var value: T
        get() = state.value
        set(value) {
            state.value = value
            write(value)
        }

    override fun component1(): T = value
    override fun component2(): (T) -> Unit = { value = it }
}

/// A translation that says the same as the title, as every English title does in the English course:
/// it is left out rather than shown twice.
fun String.repeats(other: String): Boolean = trim().equals(other.trim(), ignoreCase = true)
