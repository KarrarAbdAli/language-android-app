package com.karrarabdali.languages.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.models.Arabic
import com.karrarabdali.languages.models.Level
import com.karrarabdali.languages.models.Markup
import com.karrarabdali.languages.resources.Res
import com.karrarabdali.languages.resources.langjoy_naskh
import com.karrarabdali.languages.resources.langjoy_naskh_plain
import com.russhwolf.settings.Settings
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource

// How Arabic looks. This file alone decides the direction, the font and the size of a course text: every
// screen writes its text with the `Text` below, which gives an Arabic word its own font and draws anything
// else as before. In a course written from left to right nothing here does anything.

/// How the course's text is written on this screen: whether it is Arabic, and what the learner sees of it.
@Immutable
data class Script(
    val arabic: Boolean = false,
    /// The small vowel signs above and below the letters are drawn.
    val marks: Boolean = true,
    /// Latin letters stand under the Arabic.
    val rom: Boolean = false,
    /// The font with every sign, and the one that leaves the short vowels out. The text itself never changes:
    /// the voice reads the signs.
    val full: FontFamily? = null,
    val plain: FontFamily? = null,
) {
    val family: FontFamily? get() = if (marks) full else plain
}

val LocalScript = compositionLocalOf { Script() }

/// "Vowel marks" and "Latin letters": "on", "off", or "auto", which goes by the level. Kept on the device.
object ScriptChoice {
    private val settings = Settings()
    private var marksValue by mutableStateOf(settings.getString("script.marks", "auto"))
    private var romValue by mutableStateOf(settings.getString("script.rom", "auto"))

    var marks: String
        get() = marksValue
        set(value) { marksValue = value; settings.putString("script.marks", value) }
    var rom: String
        get() = romValue
        set(value) { romValue = value; settings.putString("script.rom", value) }

    /// Automatic: no marks from B2 on in `real` texts (a story, a dialogue, a task, an exam), as real books leave them
    /// out, and marks everywhere else. Latin letters at A1 only.
    fun showsMarks(level: Level, real: Boolean): Boolean = if (marks == "auto") !real || level < Level.B2 else marks == "on"
    fun showsRom(level: Level): Boolean = if (rom == "auto") level == Level.A1 else rom == "on"
}

/// The course's script for the content, at a level. Once at the top of the app, and again on a page of its own level.
@Composable
fun CourseScript(level: Level, real: Boolean = false, content: @Composable () -> Unit) {
    val arabic = LocalCourseStore.current.course?.marks == true
    val script = if (!arabic) Script() else Script(true, ScriptChoice.showsMarks(level, real), ScriptChoice.showsRom(level), naskh(Res.font.langjoy_naskh), naskh(Res.font.langjoy_naskh_plain))
    CompositionLocalProvider(LocalScript provides script, content = content)
}

/// Every sign shown, whatever the learner chose: the alphabet page, a tapped word, key words, explanations.
@Composable
fun AllMarks(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScript provides LocalScript.current.copy(marks = true), content = content)
}

/// Every sign shown when the texts to choose from look the same without them.
@Composable
fun MarksWhenAlike(texts: List<String>, always: Boolean = false, content: @Composable () -> Unit) {
    val script = LocalScript.current
    val shown = script.marks || always || (script.arabic && Arabic.alikeWithoutMarks(texts.map(Markup::plain)))
    CompositionLocalProvider(LocalScript provides script.copy(marks = shown), content = content)
}

/// Our own copy of Noto Naskh Arabic (composeResources/files/OFL.txt): one variable font, 400 to 700, with each
/// weight named, so a heavy heading takes its real bold and nothing is thickened by the system.
@Composable
private fun naskh(font: FontResource): FontFamily {
    val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
    val fonts = weights.map { Font(font, it, FontStyle.Normal, FontVariation.Settings(FontVariation.weight(it.weight))) }
    return remember(fonts) { FontFamily(fonts) }
}

/// Arabic letters are small in their font: this much larger, they look as big as the Latin text around them.
private const val ARABIC_SIZE = 1.22f

// MARK: Text

/// The app's text. An Arabic text gets its font, size and direction here; every other text is Material's own.
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    if (!LocalScript.current.arabic) {
        androidx.compose.material3.Text(
            text, modifier, color, autoSize, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style,
        )
    } else {
        Text(
            AnnotatedString(text), modifier, color, autoSize, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style,
        )
    }
}

/// The same for styled text. The lines under its case and verb endings (`ending`) are drawn here.
@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val script = LocalScript.current
    if (!script.arabic) {
        androidx.compose.material3.Text(
            text, modifier, color, autoSize, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, emptyMap(), onTextLayout ?: {}, style,
        )
        return
    }
    val given = style.merge(
        TextStyle(
            fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing,
            textDecoration = textDecoration, textAlign = textAlign ?: TextAlign.Unspecified, lineHeight = lineHeight,
        ),
    )
    val lines = remember(text) { text.getStringAnnotations(ENDING, 0, text.length) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val drawn = if (lines.isEmpty()) modifier else modifier.drawBehind {
        val l = layout ?: return@drawBehind
        for (a in lines) endingLine(l, a.start, a.end, Color(a.item.drop(1).toInt()), dotted = a.item.startsWith("v"))
    }
    androidx.compose.material3.Text(
        script.write(text), drawn, color, autoSize = autoSize, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines,
        onTextLayout = { layout = it; onTextLayout?.invoke(it) },
        style = script.style(text.text, given),
    )
}

/// The style of a whole text: its direction, and the Arabic font and size when it is nothing but Arabic.
private fun Script.style(text: String, given: TextStyle): TextStyle {
    val runs = text.any { it.isLetter() }
    val directed = if (!runs) given else given.copy(textDirection = if (Arabic.runsRight(text)) TextDirection.Rtl else TextDirection.Ltr)
    if (!Arabic.has(text)) return directed
    val size = if (given.fontSize.isSpecified) given.fontSize else 16.sp
    // a sentence of the interface with an Arabic word in it: lines of one height
    if (!onlyArabic(text)) return if (given.lineHeight.isSpecified) directed.copy(lineHeight = maxOf(given.lineHeight.value, size.value * 1.7f).sp) else directed.copy(lineHeight = size * 1.75f)
    return arabicStyle(directed, family)
}

private fun arabicStyle(given: TextStyle, family: FontFamily?): TextStyle {
    val size = (if (given.fontSize.isSpecified) given.fontSize else 16.sp) * ARABIC_SIZE
    return given.copy(
        fontFamily = family, fontSize = size, fontStyle = FontStyle.Normal, fontSynthesis = FontSynthesis.None, letterSpacing = 0.sp,
        // the font's own lines are 1.7 times its size: room for the signs; never closer than that
        lineHeight = if (given.lineHeight.isUnspecified) TextUnit.Unspecified else maxOf(given.lineHeight.value * ARABIC_SIZE, size.value * 1.7f).sp,
    )
}

private fun onlyArabic(text: String): Boolean = text.none { it.isLetter() && !Arabic.isRtl(it) }

/// A mixed text: only its Arabic words get the Arabic font, with the signs and spaces between them.
private fun Script.write(text: AnnotatedString): AnnotatedString {
    if (!Arabic.has(text.text) || onlyArabic(text.text)) return text
    val span = SpanStyle(fontFamily = family, fontSize = ARABIC_SIZE.em, fontStyle = FontStyle.Normal, fontSynthesis = FontSynthesis.None, letterSpacing = 0.sp)
    return buildAnnotatedString {
        append(text.text)
        for (r in arabicRuns(text.text)) addStyle(span, r.first, r.last + 1)
        // the text's own colours come after, so an ending keeps the font it asks for
        for (s in text.spanStyles) addStyle(s.item, s.start, s.end)
        for (s in text.paragraphStyles) addStyle(s.item, s.start, s.end)
    }
}

private fun arabicRuns(text: String): List<IntRange> {
    val out = mutableListOf<IntRange>()
    var start = -1
    var end = -1
    for ((i, c) in text.withIndex()) {
        when {
            Arabic.isRtl(c) || c == Arabic.JOINER -> { if (start < 0) start = i; end = i }
            // a word set apart ends there, and so does the run at a Latin letter or a digit
            c.isLetterOrDigit() || c == '\u2069' -> { if (start >= 0) out.add(start..end); start = -1 }
        }
    }
    if (start >= 0) out.add(start..end)
    return out
}

// MARK: Coloured endings

private const val ENDING = "arabic.ending"

/// A coloured piece of an Arabic word: its colour alone, never bold (another weight would move the letters), always
/// with its signs, and a line under a case (solid) or a verb ending (dotted), as on the website.
internal fun AnnotatedString.Builder.ending(text: String, colour: Color, family: String?, script: Script) {
    val start = length
    append(text)
    addStyle(SpanStyle(color = colour, fontFamily = if (script.marks) null else script.full), start, length)
    val line = when (family) { "case" -> "c"; "verb" -> "v"; else -> return }
    addStringAnnotation(ENDING, line + colour.toArgb(), start, length)
}

private fun DrawScope.endingLine(layout: TextLayoutResult, start: Int, end: Int, colour: Color, dotted: Boolean) {
    if (end > layout.layoutInput.text.length || start >= end) return
    val text = layout.layoutInput.text
    var from = start
    while (from < end - 1 && text[from] == Arabic.JOINER) from += 1
    // a sign has no width of its own: it stands on the letter before it
    if (Arabic.isMark(text[from])) while (from > 0 && (Arabic.isMark(text[from]) || text[from] == Arabic.JOINER)) from -= 1
    val row = layout.getLineForOffset(from)
    var left = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    for (i in from until end) {
        if (layout.getLineForOffset(i) != row) break
        val box = layout.getBoundingBox(i)
        if (box.width <= 0f) continue
        left = minOf(left, box.left)
        right = maxOf(right, box.right)
    }
    if (left >= right) return
    val size = layout.getLineBottom(row) - layout.getLineTop(row)
    val y = minOf(layout.getLineBottom(row) - 1.dp.toPx(), layout.getLineBaseline(row) + size * 0.3f)
    if (dotted) {
        val dot = 2.4.dp.toPx()
        drawLine(colour, Offset(left + dot / 2, y), Offset(right, y), dot, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(0.1f, dot * 2)))
    } else {
        drawLine(colour, Offset(left, y), Offset(right, y), 2.dp.toPx())
    }
}

// MARK: Fields, rows and Latin letters

/// The style of a field that takes the learner's own words in the course language: from the right in an Arabic course.
@Composable
fun courseField(style: TextStyle): TextStyle {
    val script = LocalScript.current
    if (!script.arabic) return style
    return arabicStyle(style, script.full).copy(textDirection = TextDirection.ContentOrRtl, textAlign = TextAlign.Start)
}

/// Rows of word tiles, a letter grid, a table's cells: in an Arabic course they run from the right.
@Composable
fun CourseDirection(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalLayoutDirection provides if (LocalScript.current.arabic) LayoutDirection.Rtl else LocalLayoutDirection.current,
        content = content,
    )
}

/// The same around one text, for a row that belongs to it: from the right only when the text is Arabic.
@Composable
fun DirectionOf(text: String, content: @Composable () -> Unit) {
    if (Arabic.runsRight(text)) CourseDirection(content) else content()
}

/// A course text that stands as a block of its own: an Arabic one fills the width, so it starts on the right.
@Composable
fun Modifier.courseBlock(): Modifier = if (LocalScript.current.arabic) fillMaxWidth() else this

/// How an Arabic word or line sounds, in Latin letters under it: small, soft and in the interface's font.
@Composable
fun Rom(text: String?, modifier: Modifier = Modifier, size: TextUnit = 14.sp, color: Color = Theme.inkSoft, textAlign: TextAlign? = null) {
    if (text.isNullOrEmpty() || !LocalScript.current.rom) return
    Text(text, modifier, color, fontSize = size, fontWeight = FontWeight.Normal, textAlign = textAlign)
}

/// "Vowel marks" and "Latin letters", two small chips on a scene, a word list and a lesson of the Arabic course.
@Composable
fun ScriptChips(modifier: Modifier = Modifier) {
    val script = LocalScript.current
    if (!script.arabic) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        modifier = modifier.fillMaxWidth(),
    ) {
        ScriptChip("بَ", T("script.marks"), T("script.marksNote"), script.marks) { ScriptChoice.marks = if (script.marks) "off" else "on" }
        ScriptChip("ba", T("script.rom"), T("script.romNote"), script.rom) { ScriptChoice.rom = if (script.rom) "off" else "on" }
    }
}

@Composable
private fun ScriptChip(sample: String, label: String, note: String, on: Boolean, action: () -> Unit) {
    val color = if (on) Theme.card else Theme.ink
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (on) Theme.ink else Theme.card)
            .border(1.dp, if (on) Color.Transparent else Theme.hair, CircleShape)
            .tappable(onClick = action)
            .clearAndSetSemantics {
                contentDescription = "$label. $note"
                selected = on
                role = Role.Switch
                onClick { action(); true }
            }
            .height(34.dp)
            .padding(horizontal = 12.dp),
    ) {
        AllMarks { Text(sample, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color) }
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}
