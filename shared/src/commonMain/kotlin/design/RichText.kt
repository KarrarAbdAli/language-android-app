package com.karrarabdali.languages.design

import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.models.Arabic
import com.karrarabdali.languages.models.Markup
import com.karrarabdali.languages.models.TextRange
import com.karrarabdali.languages.models.TextToken
import com.russhwolf.settings.Settings

/// Course-language text with its endings and gendered words in their colours from roles.json.
/// Also used for translations and "Why?" notes, which may carry the same marks.
@Composable
fun RichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = Theme.ink,
    gap: String? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        richText(text, gap), modifier = modifier, style = style, color = color,
        // an ellipsis only with a line limit, as on iOS: without one the text always wraps whole
        maxLines = maxLines, overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

/// The marked text as styled text: each coloured run in its role's colour and bold. An Arabic ending keeps its
/// weight and gets a line under it instead (`ending`), and stays joined to its word.
@Composable
fun richText(text: String, gap: String? = null): AnnotatedString {
    val store = LocalCourseStore.current
    val accent = Theme.accent
    val inkSoft = Theme.inkSoft
    val script = LocalScript.current
    val runs = Markup.runs(if (script.arabic) Arabic.joined(text) else text)
    val colours = runs.map { run -> run.role?.let { key -> if (key.isEmpty()) accent else store.role(key)?.composeColor ?: accent } }
    return buildAnnotatedString {
        for ((run, colour) in runs.zip(colours)) {
            val parts = run.text.split("___")
            parts.forEachIndexed { i, part ->
                val piece = Learner.show(part)
                when {
                    colour == null -> append(piece)
                    script.arabic && Arabic.has(piece) -> ending(piece, colour, run.role?.let(store::role)?.family, script)
                    else -> withStyle(SpanStyle(color = colour, fontWeight = FontWeight.Bold)) { append(piece) }
                }
                if (i < parts.size - 1) {
                    if (script.arabic && gap != null && Arabic.has(gap)) {
                        // the word that fills an Arabic gap: a line under it, as under an ending
                        append(gap.takeWhile { it == ' ' })
                        ending(gap.trim(), accent, "case", script)
                        append(gap.takeLastWhile { it == ' ' })
                        return@forEachIndexed
                    }
                    // An empty gap is a line of underscores: an underline under spaces is not
                    // drawn at the start or end of a line. A filled gap underlines its word.
                    val style = if (gap == null) SpanStyle(color = inkSoft, fontWeight = FontWeight.Bold)
                    else SpanStyle(color = accent, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
                    withStyle(style) { append(gap ?: "______") }
                }
            }
        }
    }
}

/// The learner's own name, which speaking lessons put where a text says @name.
object Learner {
    val name: String
        get() = Settings().getString("name", "").trim().ifEmpty { "Ty" }

    fun fill(text: String): String = text.replace("@name", name)

    /// The same for a text on screen: a name in Latin letters keeps to itself inside an Arabic line.
    fun show(text: String): String = if (Arabic.has(text)) text.replace("@name", "\u2068$name\u2069") else fill(text)
}

/// A text read aloud by a `ReadAlong` player. Every word can be tapped. The tapped word gets a
/// marker; a line glides from word to word under the word the voice is saying, or, when paused,
/// sits under the word Play starts from. When the voice says a stretch it cannot place word by word
/// (a recording with no word timings), the whole stretch is underlined.
@Composable
fun ReadAlongText(
    /// The text as the voice says it (`Speaker.spoken`), so word offsets match the player's.
    text: String,
    style: TextStyle = TextStyle(fontSize = 19.sp),
    color: Color = Theme.ink,
    /// The start of the tapped word.
    marked: Int? = null,
    /// Where the player is in this text, if it is here.
    cursor: Int? = null,
    /// What the voice is saying now in this text: one word, or a stretch of words.
    span: TextRange? = null,
    speaking: Boolean = false,
    tone: Color = Theme.accent,
    modifier: Modifier = Modifier,
    onTap: (TextToken) -> Unit,
) {
    val tokens = remember(text) { TextToken.split(text) }
    val stretch = if (speaking) readAlongStretch(span, tokens) else null
    val markColour = Theme.sun.copy(alpha = 0.55f)
    val stretchColour = tone.copy(alpha = 0.12f)
    val annotated = remember(text, marked, stretch, markColour, stretchColour) {
        buildAnnotatedString {
            for (token in tokens) {
                val under = stretch != null && token.isWord && stretch.intersection(token.range).length > 0
                when {
                    token.isWord && marked == token.start -> withStyle(SpanStyle(background = markColour)) { append(token.text) }
                    under -> withStyle(SpanStyle(background = stretchColour, textDecoration = TextDecoration.Underline)) { append(token.text) }
                    else -> append(token.text)
                }
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // the word under the cursor, where the gliding line sits
    val here = if (stretch == null && cursor != null) tokens.firstOrNull { it.isWord && it.contains(cursor) } else null
    val box = layout?.let { l -> here?.let { wordBox(l, it) } }
    val glide by animateRectAsState(box ?: Rect.Zero, tween(180))
    val lineColour = if (speaking) Theme.ink.copy(alpha = 0.8f) else Theme.inkSoft
    val fill = tone.copy(alpha = if (speaking) 0.16f else 0f)
    Text(
        annotated,
        // Arabic needs taller lines for its signs
        style = style.copy(lineHeight = style.fontSize * if (LocalScript.current.arabic && Arabic.has(text)) 1.9f else 1.45f),
        color = color,
        onTextLayout = { layout = it },
        modifier = modifier
            .drawBehind {
                if (box == null) return@drawBehind
                val r = glide
                drawRoundRect(fill, Offset(r.left - 2.dp.toPx(), r.top), Size(r.width + 4.dp.toPx(), r.height), CornerRadius(4.dp.toPx()))
                drawRoundRect(lineColour, Offset(r.left, r.bottom + 1.dp.toPx()), Size(r.width, 2.5.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
            .pointerInput(tokens) {
                detectTapGestures { p ->
                    val l = layout ?: return@detectTapGestures
                    val at = l.getOffsetForPosition(p)
                    val token = tokens.firstOrNull { it.isWord && (it.contains(at) || it.end == at) } ?: tokens.firstOrNull { it.contains(at) }
                    if (token != null) onTap(token)
                }
            }
            .semantics {
                contentDescription = text
                role = Role.Button
                onClick { tokens.firstOrNull { it.isWord }?.let(onTap); true }
            },
    )
}

/// The box of a word in laid-out text: from its first letter to its last, on the line it starts on.
private fun wordBox(layout: TextLayoutResult, token: TextToken): Rect? {
    if (token.text.isEmpty() || token.end > layout.layoutInput.text.length) return null
    val line = layout.getLineForOffset(token.start)
    if (Arabic.has(token.text)) {
        // from its leftmost letter to its rightmost: the word runs from the right, and its signs have no width
        val boxes = (token.start until token.end).filter { layout.getLineForOffset(it) == line }.map(layout::getBoundingBox).filter { it.width > 0f }
        if (boxes.isEmpty()) return null
        return Rect(boxes.minOf { it.left }, layout.getLineTop(line), boxes.maxOf { it.right }, layout.getLineBottom(line) - 3)
    }
    val a = layout.getBoundingBox(token.start)
    val b = layout.getBoundingBox(token.end - 1)
    val top = layout.getLineTop(line)
    val bottom = layout.getLineBottom(line)
    val right = if (layout.getLineForOffset(token.end - 1) == line) b.right else layout.getLineRight(line)
    // the line's height without the extra line spacing below the letters
    return Rect(a.left, top, right, minOf(bottom, top + (a.bottom - a.top)))
}

/// The stretch being said when it is more than one word (a recording with no word timings);
/// null for a single word, which gets the gliding line instead.
fun readAlongStretch(span: TextRange?, tokens: List<TextToken>): TextRange? {
    if (span == null) return null
    val inside = tokens.filter { it.isWord && span.intersection(it.range).length > 0 }
    return if (inside.size > 1) span else null
}

/// The learner's own text in the course colours: endings by their job, as in the grammar lessons,
/// and other known words by gender or as verbs. `LiveColour` decides; `colours` comes from
/// `CourseStore.textColours()`.
@Composable
fun ColouredText(text: String, colours: TextColours, style: TextStyle = Type.body, color: Color = Theme.ink, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    val pieces = LiveColour.pieces(text, colours).pieces
    val script = LocalScript.current
    val roles = pieces.mapNotNull { it.job }.distinct().associateWith { store.role(it)?.composeColor }
    val annotated = buildAnnotatedString {
        for (piece in pieces) {
            val c = piece.job?.let { roles[it] }
            when {
                c == null -> append(piece.text)
                script.arabic && Arabic.has(piece.text) -> ending(piece.text, c, null, script)
                else -> withStyle(SpanStyle(color = c, fontWeight = FontWeight.Bold)) { append(piece.text) }
            }
        }
    }
    Text(annotated, style = style, color = color, modifier = modifier)
}

/// The colours a learner's text uses, each with its job's name from roles.json.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColourKey(text: String, colours: TextColours) {
    val store = LocalCourseStore.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (key in LiveColour.pieces(text, colours).used) {
            val role = store.role(key) ?: continue
            val c = role.composeColor
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .background(c.copy(alpha = 0.1f), CircleShape)
                    .border(1.dp, c.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                if (role.symbol != null) GenderMark(key, size = 13.dp)
                else Box(Modifier.size(11.dp).background(c, RoundedCornerShape(3.dp)))
                Text(role.nameIn(store.code)(store.lang), style = Type.caption, fontWeight = FontWeight.Bold, color = c)
            }
        }
    }
}
