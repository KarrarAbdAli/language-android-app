package com.karrarabdali.languages.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.ReadAlong
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.models.StoryLine
import com.karrarabdali.languages.models.TextRange
import com.karrarabdali.languages.models.TextToken

// The pieces of a story told in parts, as on the website's listening page: the player at the top,
// numbered part buttons under it, then a box with the text of the part being heard.

/// How much text a story shows while it is heard: none (blurred, to only listen), the language being
/// learned, or that language with the translation in the base language. The choice is kept between
/// lessons, like the website's "Text" choice.
enum class TextMode(val rawValue: String) {
    None("none"), Course("course"), Both("both");

    /// The website's own labels (ls.subs.*), in the base language: "Polish + English".
    val label: String
        get() = when (this) {
            None -> T("ls.subs.none")
            Course -> T("ls.subs.pl")
            Both -> T("ls.subs.both")
        }

    companion object {
        const val key = "textMode"
        fun from(raw: String): TextMode = entries.firstOrNull { it.rawValue == raw } ?: Course
    }
}

/// The No text / Polish / Polish + English switch. The language names follow the course being
/// learned and the learner's base language.
@Composable
fun TextModePicker(mode: TextMode, onChange: (TextMode) -> Unit) {
    SegmentBar(T("Text"), TextMode.entries, mode, onChange) { it.label }
}

/// Numbered buttons for the parts of a story (1 2 3 4). The part on show is filled. A long story's
/// row scrolls sideways and keeps the part on show in view.
@Composable
fun PartPicker(count: Int, current: Int, select: (Int) -> Unit) {
    EvenRow(count, spacing = 8.dp, maxCell = 52.dp, minCell = 40.dp, current = current) { i ->
        val on = i == current
        val shape = RoundedCornerShape(12.dp)
        val label = T("Part {n} of {total}", mapOf("total" to count), n = i + 1)
        PressScale(onClick = { select(i) }, label = label, modifier = Modifier.semantics { selected = on }, shape = shape) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .background(if (on) Theme.sun else Theme.card, shape)
                    .border(if (on) 2.dp else 1.5.dp, if (on) Theme.navy else Theme.hair, shape),
            ) {
                Text("${i + 1}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (on) Theme.navy else Theme.ink)
            }
        }
    }
}

/// Equal cells in one row, each `maxCell` wide, or narrower when that many would not fit. When they
/// would be narrower than `minCell`, the row scrolls instead, with `current` in the middle.
@Composable
fun EvenRow(
    count: Int, spacing: Dp = 8.dp, maxCell: Dp = 52.dp, minCell: Dp = 40.dp, current: Int = 0,
    cell: @Composable (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val even = if (count == 0) 0.dp else minOf(maxCell, (maxWidth - spacing * (count - 1)) / count)
        val scrolls = even < minCell
        val w = if (scrolls) 46.dp else even
        val scroll = rememberScrollState()
        val middle = with(LocalDensity.current) { ((w + spacing) * current - (maxWidth - w) / 2).roundToPx() }
        LaunchedEffect(current, scrolls, middle) { if (scrolls) scroll.animateScrollTo(middle.coerceAtLeast(0)) }
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing),
            modifier = if (scrolls) Modifier.horizontalScroll(scroll) else Modifier,
        ) {
            for (i in 0 until count) Box(Modifier.width(w)) { cell(i) }
        }
    }
}

/// The text of one part of a story in a box: who speaks, the words to tap, and the translation
/// when asked for. The line being heard is tinted and a line runs under the word being said.
/// With no text the words are blurred, so the learner only listens.
@Composable
fun StoryCard(
    lines: List<StoryLine>,
    /// The number of the part's first line in the whole story, as the player counts lines.
    first: Int,
    cast: Cast,
    mode: TextMode,
    player: ReadAlong,
    /// The tapped word: its line in the whole story and where it starts.
    marked: Pair<Int, Int>? = null,
    tone: androidx.compose.ui.graphics.Color = Theme.accent,
    tap: (line: Int, word: TextToken) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val hidden = mode == TextMode.None
    Box(Modifier.fillMaxWidth().clip(shape).background(Theme.card, shape).border(1.dp, Theme.hair, shape)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .then(if (hidden) Modifier.blur(9.dp).clearAndSetSemantics { } else Modifier),
        ) {
            lines.forEachIndexed { l, line ->
                val index = first + l
                val now = player.touched && player.index == index
                StoryLineRow(
                    line, cast[line.who], translation = mode == TextMode.Both, current = now,
                    cursor = if (now) player.offset else null, span = if (now) player.word else null,
                    speaking = player.isPlaying, marked = if (marked?.first == index) marked.second else null, tone = tone,
                    enabled = !hidden,
                ) { tap(index, it) }
            }
        }
        if (hidden) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.Center).background(Theme.card.copy(alpha = 0.92f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(symbol("ear"), null, tint = Theme.ink, modifier = Modifier.size(16.dp))
                Text(T("Text hidden. Just listen."), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            }
        }
    }
}

/// One line in a `StoryCard`: the speaker's badge and name, the line, and its translation if shown. An Arabic
/// line stands on the right, with how it sounds and what it means under it, or beside it on a wide screen.
@Composable
fun StoryLineRow(
    line: StoryLine,
    look: Cast.Look,
    translation: Boolean,
    current: Boolean,
    cursor: Int?,
    span: TextRange?,
    speaking: Boolean,
    marked: Int?,
    tone: androidx.compose.ui.graphics.Color,
    enabled: Boolean = true,
    tap: (TextToken) -> Unit,
) {
    val store = LocalCourseStore.current
    val fill by animateColorAsState(if (current) tone.copy(alpha = 0.1f) else tone.copy(alpha = 0f))
    val fromRight = LocalScript.current.arabic
    val words: @Composable () -> Unit = {
        Text(line.who, style = Type.caption, fontWeight = FontWeight.Bold, color = look.color)
        ReadAlongText(
            Speaker.spoken(line.text), style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
            marked = marked, cursor = cursor, span = span, speaking = speaking, tone = tone,
            modifier = if (fromRight) Modifier.fillMaxWidth() else Modifier,
        ) { if (enabled) tap(it) }
    }
    val meaning: @Composable () -> Unit = {
        AnimatedVisibility(translation, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Text(line.t(store.lang), style = Type.callout, color = Theme.inkSoft, modifier = if (fromRight) Modifier.fillMaxWidth() else Modifier)
        }
    }
    val row = Modifier.fillMaxWidth().background(fill, RoundedCornerShape(14.dp)).padding(10.dp)
    CourseDirection {
        BoxWithConstraints {
            val beside = fromRight && maxWidth >= 640.dp
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = row) {
                Box(Modifier.padding(top = 1.dp)) { SpeakerBadge(look, size = 28.dp) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    words()
                    if (!beside) {
                        Rom(line.rom, Modifier.fillMaxWidth(), size = 15.sp)
                        meaning()
                    }
                }
                if (beside) Column(Modifier.weight(1f).padding(top = 18.dp, end = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Rom(line.rom, Modifier.fillMaxWidth(), size = 15.sp)
                    meaning()
                }
            }
        }
    }
}

/// The whole text of a story, folded away under a button. Tap a line to hear it and go there.
@Composable
fun StoryTranscript(
    lines: List<StoryLine>,
    cast: Cast,
    translation: Boolean,
    /// The line the player is on, if it has started.
    current: Int? = null,
    tone: androidx.compose.ui.graphics.Color = Theme.accent,
    select: (Int) -> Unit,
) {
    val store = LocalCourseStore.current
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f)
    val shape = RoundedCornerShape(20.dp)
    val openText = if (open) T("Open") else T("Closed")
    Column(Modifier.fillMaxWidth().clip(shape).background(Theme.card).border(1.dp, Theme.hair, shape)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().tappable { open = !open }.semantics { stateDescription = openText }.padding(16.dp),
        ) {
            Icon(symbol("text.alignleft"), null, tint = Theme.ink, modifier = Modifier.size(20.dp))
            Text(T("Read the whole text"), style = Type.headline, color = Theme.ink, modifier = Modifier.weight(1f))
            Icon(symbol("chevron.down"), null, tint = Theme.ink, modifier = Modifier.size(20.dp).rotate(turn))
        }
        AnimatedVisibility(open) {
            Column {
                HorizontalDivider(color = Theme.hair)
                Spacer(Modifier.height(4.dp))
                lines.forEachIndexed { i, line ->
                    val hint = T("Hear this line")
                    CourseDirection { Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (current == i) tone.copy(alpha = 0.1f) else androidx.compose.ui.graphics.Color.Transparent)
                            .tappable(label = hint) { select(i) }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text("${i + 1}", style = Type.caption, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft, textAlign = TextAlign.End, modifier = Modifier.width(20.dp).padding(top = 2.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(line.who, style = Type.caption, fontWeight = FontWeight.Bold, color = cast[line.who].color)
                            RichText(line.text, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
                            Rom(line.rom, Modifier.fillMaxWidth())
                            if (translation) Text(line.t(store.lang), style = Type.subheadline, color = Theme.inkSoft, modifier = if (LocalScript.current.arabic) Modifier.fillMaxWidth() else Modifier)
                        }
                    } }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
