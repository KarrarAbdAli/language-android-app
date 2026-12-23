package com.karrarabdali.languages.lessons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.StreamOut
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.AnswerField
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToLong

/// The official recording of an exam part, played as one track, as in the exam room: it holds every
/// task with its instructions and pauses. `urls`: our own copy first, then the publisher's link; when
/// one cannot be played, the next one is tried.
@Composable
fun OfficialAudio(urls: List<String>) {
    var playing by remember(urls) { mutableStateOf(false) }
    var now by remember(urls) { mutableStateOf(0.0) }
    var all by remember(urls) { mutableStateOf<Double?>(null) }
    var which by remember(urls) { mutableStateOf(0) }
    DisposableEffect(urls) { onDispose { StreamOut.stop() } }
    fun start(i: Int) {
        which = i
        StreamOut.play(urls[i], failed = { if (i + 1 < urls.size) start(i + 1) else playing = false }) { playing = false }
    }
    LaunchedEffect(playing) {
        while (playing) {
            now = StreamOut.position()
            all = StreamOut.duration()
            delay(500)
        }
    }
    Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(T("The official recording"), style = Type.headline, color = Theme.ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(Theme.sun)
                    .tappable(label = if (playing) T("Pause") else T("Play recording")) {
                        if (playing) {
                            StreamOut.pause()
                        } else {
                            Speaker.stop()
                            start(which)
                        }
                        playing = !playing
                    },
            ) {
                Icon(symbol(if (playing) "pause.fill" else "play.fill"), null, tint = Theme.ink, modifier = Modifier.size(22.dp))
            }
            val length = all
            Text(if (length != null) "${clock(now)} / ${clock(length)}" else clock(now), style = Type.subheadline, color = Theme.inkSoft)
        }
    }
}

private fun clock(seconds: Double): String {
    val s = max(0, seconds.toInt())
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/// Points as the paper prints them: 5, or 2,5; in English and Arabic 2.5.
private fun printed(x: Double, course: String): String {
    val r = (x * 100).roundToLong()
    val whole = r / 100
    val rest = r % 100
    if (rest == 0L) return "$whole"
    val frac = rest.toString().padStart(2, '0').trimEnd('0')
    return whole.toString() + (if (course == "en" || course == "ar") "." else ",") + frac
}

/// A dashed outline over the content, as the paper's boxes.
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp): Modifier = drawWithContent {
    drawContent()
    val w = width.toPx()
    drawRoundRect(
        color, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}

/// Cells in columns of at least `min` wide, as an adaptive grid (not lazy: it sits in a scroll).
@Composable
fun AdaptiveGrid(count: Int, min: Dp, spacing: Dp, cell: @Composable (Int) -> Unit) {
    BoxWithConstraints {
        val columns = maxOf(1, ((maxWidth + spacing) / (min + spacing)).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            for (row in (0 until count).chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    for (i in row) Box(Modifier.weight(1f)) { cell(i) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/// One official task as printed: its number (I, II or Zadanie 1), instruction, warning, picture, text
/// with numbered gaps, word box, shared options (words or pictures) and numbered items. Item 0 is the
/// paper's worked example, shown answered. Answers are kept by "<part>-<task>.<item>".
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamGroupView(
    group: ExamGroup,
    /// "<part>-<task>"
    key: String,
    /// The first task of a writing set (zestaw) shows the set's name above it.
    showSet: Boolean = false,
    answers: SnapshotStateMap<String, String>,
    texts: SnapshotStateMap<String, String>,
    /// A full practice test's recordings (voices, play once); null on an official paper.
    listen: ExamListening? = null,
) {
    val store = LocalCourseStore.current
    val pool = group.options ?: emptyList()
    val isWriting = group.isWriting
    /// TOEFL: the questions wait until the recording has been heard.
    val waiting = listen != null && listen.questionsAfter && group.script != null && key !in listen.heard
    // The bank words the examples used, struck out as on the paper (the first of each).
    val struck = remember(group) {
        val used = GapText.gap.findAll(group.text ?: "").mapNotNull { it.groups[2]?.value?.lowercase() }.toMutableList()
        val out = mutableSetOf<Int>()
        group.bank?.forEachIndexed { i, w ->
            val j = used.indexOf(w.lowercase())
            if (j >= 0) {
                out.add(i)
                used.removeAt(j)
            }
        }
        out
    }
    val inkSoft = Theme.inkSoft

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val set = group.set
        if (showSet && set != null) {
            Text(
                set, style = Type.headline, color = Theme.ink,
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth().background(Theme.ink.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        group.extra?.let { extra ->
            Column(
                Modifier.padding(top = 12.dp).fillMaxWidth().background(Theme.ink.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(extra, style = Type.callout, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                Text(T("An extra task: not counted in your score."), style = Type.footnote, color = Theme.inkSoft)
            }
        }
        // an Arabic title starts on the right, and its points stand on the left
        DirectionOf(group.title) { Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
            Text(group.title, style = display(21.sp, FontWeight.Bold), color = Theme.ink)
            if (Arabic.runsRight(group.title)) Spacer(Modifier.weight(1f))
            group.points?.let { Text("${printed(it, store.code)} p.", style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft) }
        } }
        // a writing task's text is the notice printed above its instruction (an advert, a letter)
        val text = group.text
        if (text != null && isWriting) {
            // paragraphs a little apart, so the posts of a class discussion stand apart
            Column(
                Modifier.fillMaxWidth().dashedBorder(Theme.inkSoft.copy(alpha = 0.6f), 12.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (para in text.split("\n\n")) Text(para, Modifier.courseBlock(), fontSize = 17.sp, color = Theme.ink)
            }
        }
        Text(group.task, Modifier.courseBlock(), style = Type.callout, fontWeight = FontWeight.SemiBold, color = Theme.ink)
        val script = group.script
        if (script != null && listen != null) {
            ScriptPlayer(key, script, T("xm.playLine"), listen)
        } else if (listen != null && listen.once && (group.items ?: emptyList()).any { it.say != null }) {
            Text(T("xm.onceNote"), style = Type.footnote, color = Theme.inkSoft)
        }
        group.note?.let { note ->
            val hair = Theme.hair
            Text(
                note, style = Type.callout, fontStyle = FontStyle.Italic, color = Theme.ink,
                modifier = Modifier.courseBlock().drawBehind { drawRect(hair, size = Size(3.dp.toPx(), size.height)) }.padding(start = 10.dp),
            )
        }
        group.img?.let { FitImage(it, 440.dp, 340.dp, radius = 14.dp, label = group.alt?.invoke(store.lang) ?: T("The picture printed with the task.")) }
        group.example?.let { Text(it, Modifier.courseBlock(), style = Type.callout, fontStyle = FontStyle.Italic, color = Theme.inkSoft) }
        group.texts?.forEach { t ->
            Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // a text with no letter of its own has its title above it
                if (t.k.isEmpty()) t.title?.let { Text(it, Modifier.courseBlock(), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink) }
                Text(
                    if (t.k.isEmpty()) AnnotatedString(t.text) else buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(t.k + (t.title?.let { ". $it" } ?: ".")) }
                        append(" ")
                        append(t.text)
                    },
                    Modifier.courseBlock(), fontSize = 17.sp, color = Theme.ink,
                )
                t.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
            }
        }
        // the word box is printed above the text
        group.bank?.let { bank ->
            val label = T("Words to use") + ": " + bank.joinToString(", ")
            CourseDirection { FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().dashedBorder(Theme.hair, 14.dp).padding(10.dp).semantics(mergeDescendants = true) { contentDescription = label },
            ) {
                bank.forEachIndexed { i, w ->
                    val off = i in struck
                    Text(
                        w, style = Type.callout, fontWeight = FontWeight.SemiBold,
                        textDecoration = if (off) TextDecoration.LineThrough else null,
                        color = if (off) Theme.inkSoft else Theme.ink,
                        modifier = Modifier.clip(CircleShape).background(Theme.card).border(1.dp, Theme.hair, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            } }
        }
        if (group.letters == true) {
            LetterGapText(group, key, answers, Modifier.fillMaxWidth().card())
        } else if (text != null && !isWriting) {
            GapText(text, Modifier.fillMaxWidth().card()) { answers["$key.$it"] }
        }
        group.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
        group.grid?.let { ExamGridTable(it) { n -> answers["$key.$n"] } }
        if (pool.any { it.img != null }) {
            AdaptiveGrid(pool.size, 140.dp, 10.dp) { i ->
                val o = pool[i]
                val label = T("Picture {k}", mapOf("k" to o.k))
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(12.dp)).background(Theme.ink.copy(alpha = 0.04f))
                        .semantics(mergeDescendants = true) { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    o.img?.let { FitImage(it, 1000.dp, 1000.dp, radius = 0.dp) }
                    Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { LetterBadge(o.k) }
                }
            }
        } else if (pool.any { it.text.length > 3 && it.text != it.k }) {
            // "Ja" and "Nein" need no key printed above
            Column(Modifier.fillMaxWidth().card(padding = 12.dp, radius = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (o in pool) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(o.k) }
                            append(" ")
                            append(o.text)
                        },
                        Modifier.courseBlock(), style = Type.callout, color = Theme.ink,
                    )
                }
            }
        }
        if (group.prompt != null || group.words != null) {
            ExamWriting("$key-w", group.prompt ?: "", null, group.words, emptyList(), texts)
        }
        if (waiting) Text(T("xm.after"), style = Type.footnote, color = Theme.inkSoft)
        // the missing letters are typed in the text itself
        (if (waiting || group.letters == true) emptyList() else group.items ?: emptyList()).forEach { item ->
            val say = item.say
            if (say != null && listen != null) {
                // Listen and Choose a Response: the line each item answers, in one of the cast's voices
                val order = listen.cast.order
                val who = if (order.isEmpty()) null else order[item.n % order.size]
                ScriptPlayer(
                    "$key.${item.n}", listOf(ExamLine(who = who, say = say)), T("xm.playLine") + " ${item.number}", listen,
                    note = false, modifier = Modifier.padding(top = 6.dp),
                )
            }
            item.head?.let { Text(it, style = Type.footnote, fontWeight = FontWeight.Black, color = inkSoft, modifier = Modifier.courseBlock().padding(top = 4.dp)) }
            // an example with nothing to ask or choose is filled in in the text
            val hidden = item.example == true && item.q == null && item.img == null && item.text == null && item.opts == null && group.text != null
            if (!hidden) {
                val example = item.example == true
                CourseDirection { ExamItemRow(
                    item, pool,
                    bank = if (group.forms == true || item.model != null) null else group.bank,
                    answer = if (example) item.a ?: item.accept?.firstOrNull() ?: item.model else answers["$key.${item.n}"],
                    enabled = !example,
                ) { new ->
                    if (new == null) answers.remove("$key.${item.n}") else answers["$key.${item.n}"] = new
                } }
            }
        }
    }
}

/// A letter on a picture option, as on the paper.
@Composable
fun LetterBadge(letter: String) {
    val dark = hex("#1D2433")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(30.dp).background(Theme.sun, CircleShape).border(2.dp, dark, CircleShape),
    ) {
        Text(letter, fontSize = 15.sp, fontWeight = FontWeight.Black, color = dark)
    }
}

/// A text with numbered gaps: `[[n]]` shows the learner's answer for item n (or dots), `[[0:word]]` the
/// worked example, filled in.
@Composable
fun GapText(text: String, modifier: Modifier = Modifier, answer: (Int) -> String?) {
    val inkSoft = Theme.inkSoft
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (paragraph in text.split("\n\n")) {
            Text(GapText.gapped(paragraph, inkSoft, answer), Modifier.courseBlock(), fontSize = 17.sp, lineHeight = 26.sp, color = Theme.ink)
        }
    }
}

object GapText {
    /// [[n]] is gap n, [[0:word]] the example, [[-:word]] an example the paper prints with no number.
    val gap = Regex("""\[\[(\d+|-)(?::([^\]]*))?\]\]""")

    /// `__words__` print underlined, as on the paper: the part a task asks about.
    private val underline = Regex("""__(.+?)__""")

    fun underlined(text: String): AnnotatedString = buildAnnotatedString { appendUnderlined(text) }

    private fun AnnotatedString.Builder.appendUnderlined(text: String) {
        var at = 0
        for (m in underline.findAll(text)) {
            append(text.substring(at, m.range.first))
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(m.groupValues[1]) }
            at = m.range.last + 1
        }
        append(text.substring(at))
    }

    fun gapped(paragraph: String, soft: Color, answer: (Int) -> String?): AnnotatedString = buildAnnotatedString {
        var at = 0
        for (m in gap.findAll(paragraph)) {
            appendUnderlined(paragraph.substring(at, m.range.first))
            val n = m.groupValues[1]
            val example = m.groups[2]?.value
            withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Black, baselineShift = BaselineShift(0.4f), color = soft)) {
                append(if (n == "-") "" else n)
            }
            val word = example ?: n.toIntOrNull()?.let(answer)?.takeIf { it.isNotBlank() }
            if (word != null) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(" $word ") }
            } else {
                withStyle(SpanStyle(color = soft)) { append(" ________ ") }
            }
            at = m.range.last + 1
        }
        appendUnderlined(paragraph.substring(at))
    }
}

/// A table printed with the task (a timetable, a form): its gap cells show what the items below say,
/// as the gaps in a text do; grey cells are grey on the paper. A wide table scrolls sideways.
@Composable
fun ExamGridTable(grid: ExamGrid, answer: (Int) -> String?) {
    val inkSoft = Theme.inkSoft
    val label = T("The table printed with the task")
    fun content(c: ExamGridCell): AnnotatedString = buildAnnotatedString {
        append(c.text ?: "")
        // the paper's worked example, written in the cell's box
        c.example?.let { ex ->
            if (!c.text.isNullOrEmpty()) append(" ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline, color = inkSoft)) { append(ex) }
            c.after?.let { append(" $it") }
            return@buildAnnotatedString
        }
        val n = c.gap ?: return@buildAnnotatedString
        if (!c.text.isNullOrEmpty()) append(" ")
        withStyle(SpanStyle(fontSize = 10.sp, fontWeight = FontWeight.Black, baselineShift = BaselineShift(0.4f), color = inkSoft)) { append("$n") }
        val word = answer(n)
        if (word != null && word.isNotBlank()) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(" $word") }
        } else {
            withStyle(SpanStyle(color = inkSoft)) { append(" …") }
        }
        // printed after the gap (ca. ___ %)
        c.after?.let { append(" $it") }
    }
    // a list printed as a table with no column heads (a shop's categories) has no head row
    val head = if (grid.cols.any { it.isNotEmpty() }) listOf(grid.cols.map { AnnotatedString(it) to (true to false) }) else emptyList()
    val rows = head +
        grid.rows.map { row -> row.mapIndexed { j, c -> content(c) to ((j == 0) to (c.shade == true)) } }
    val columns = rows.maxOf { it.size }
    val hair = Theme.hair
    val shade = Theme.ink.copy(alpha = 0.10f)
    CourseDirection { Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).semantics { contentDescription = label }) {
        Layout(
            content = {
                for (row in rows) for (k in 0 until columns) {
                    val cell = row.getOrNull(k)
                    Box(
                        Modifier.background(if (cell?.second?.second == true) shade else Color.Transparent).border(0.5.dp, hair)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        if (cell != null) {
                            Text(cell.first, fontSize = 15.sp, fontWeight = if (cell.second.first) FontWeight.Bold else FontWeight.Normal, color = Theme.ink)
                        }
                    }
                }
            },
            modifier = Modifier.border(1.dp, hair),
        ) { measurables, _ ->
            val lo = 64.dp.roundToPx()
            val hi = 220.dp.roundToPx()
            val count = rows.size
            val widths = (0 until columns).map { c ->
                (0 until count).maxOf { r -> measurables[r * columns + c].maxIntrinsicWidth(Constraints.Infinity).coerceIn(lo, hi) }
            }
            val heights = (0 until count).map { r ->
                (0 until columns).maxOf { c -> measurables[r * columns + c].minIntrinsicHeight(widths[c]) }
            }
            val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i % columns], heights[i / columns])) }
            layout(widths.sum(), heights.sum()) {
                var y = 0
                for (r in 0 until count) {
                    var x = 0
                    for (c in 0 until columns) {
                        placeables[r * columns + c].placeRelative(x, y)
                        x += widths[c]
                    }
                    y += heights[r]
                }
            }
        }
    } }
}

/// One numbered item: a short text or picture it asks about, then lettered choices, word choices,
/// the task's shared letters, a word from the box, or a typed answer.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamItemRow(
    item: ExamItem,
    pool: List<ExamLabelled>,
    bank: List<String>? = null,
    answer: String?,
    enabled: Boolean = true,
    setAnswer: (String?) -> Unit,
) {
    val code = LocalCourseStore.current.code
    /// Several answers: a number to pick, or a row of boxes to tick.
    val many = item.pick != null || item.tick == true

    /// Whether option k is chosen; an item that asks for several answers keeps them as "1, 4".
    fun isOn(k: String): Boolean = if (!many) answer == k else k in ExamItem.picks(answer)

    /// Choose option k. With several to pick, a tap toggles it, and when they are all chosen the
    /// oldest one gives way; a row of boxes takes any number.
    fun choose(k: String) {
        if (!enabled) return
        if (!many) {
            setAnswer(k)
            return
        }
        val cur = ExamItem.picks(answer).toMutableList()
        if (k in cur) cur.remove(k) else cur.add(k)
        item.pick?.let { pick -> while (cur.size > pick) cur.removeAt(0) }
        setAnswer(if (cur.isEmpty()) null else cur.joinToString(", "))
    }

    Column(
        Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp)
            .then(if (item.example == true) Modifier.dashedBorder(Theme.hair, 18.dp) else Modifier),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (item.number.isNotEmpty()) Text(item.number, style = badge(15.sp), color = Theme.inkSoft, modifier = Modifier.widthIn(min = 22.dp))
            if (LocalScript.current.arabic) Spacer(Modifier.weight(1f))
            item.points?.let { Text("(${printed(it, code)} p.)", style = Type.caption, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft) }
            if (item.example == true) {
                Text(
                    T("Example"), style = Type.caption, fontWeight = FontWeight.Bold, color = Theme.inkSoft,
                    modifier = Modifier.border(1.dp, Theme.hair, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        item.text?.let {
            if ("\n" in it) {
                // a text of several paragraphs printed above the item (a second letter) reads as the task's texts do
                Column(
                    Modifier.fillMaxWidth().background(Theme.paper, RoundedCornerShape(12.dp)).border(1.dp, Theme.hair, RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (para in it.split("\n\n")) Text(GapText.underlined(para), Modifier.courseBlock(), fontSize = 17.sp, color = Theme.ink)
                }
            } else {
                Text(
                    GapText.underlined(it), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                    modifier = Modifier.fillMaxWidth().background(Theme.ink.copy(alpha = 0.05f), RoundedCornerShape(12.dp)).padding(10.dp),
                )
            }
        }
        item.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
        item.img?.let { FitImage(it, 280.dp, 220.dp, label = T("Picture {k}", mapOf("k" to item.number))) }
        item.q?.let { Text(GapText.underlined(it), Modifier.courseBlock(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink) }
        item.pick?.let { Text(T("Choose {n}.", mapOf("n" to it)), style = Type.footnote, fontWeight = FontWeight.Bold, color = Theme.inkSoft) }
        if (item.pick == null && item.tick == true) {
            Text(T("Tick every answer that fits."), style = Type.footnote, fontWeight = FontWeight.Bold, color = Theme.inkSoft)
        }
        val opts = item.opts
        val label = T("Answer {num}", mapOf("num" to item.number))
        when {
            // an example the recording answers itself ("A – PRZYKŁAD"): nothing to choose
            item.example == true && item.a == null && item.accept == null && item.model == null -> {}
            bank != null && opts == null -> {
                var open by remember { mutableStateOf(false) }
                val fieldShape = RoundedCornerShape(12.dp)
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth().clip(fieldShape).background(Theme.paper)
                            .border(1.5.dp, Theme.hair, fieldShape)
                            .tappable(enabled = enabled) { open = true }
                            .semantics { contentDescription = label; stateDescription = answer ?: "" }
                            .padding(10.dp),
                    ) {
                        Text(answer ?: "…", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, modifier = Modifier.weight(1f))
                        Icon(symbol("chevron.up.chevron.down"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(open, { open = false }, modifier = Modifier.background(Theme.card)) {
                        for (w in bank.distinct()) {
                            DropdownMenuItem(text = { Text(w, color = Theme.ink) }, onClick = {
                                setAnswer(w)
                                open = false
                            })
                        }
                    }
                }
            }
            item.chunks != null -> ChunkPicker(item.chunks, answer, setAnswer)
            item.model != null -> {
                // an answer in the learner's own words: compared with the key's after the paper
                AnswerField(answer ?: "", { setAnswer(it) }, label, singleLine = false, minLines = 2)
            }
            item.accept != null || (opts == null && pool.isEmpty()) -> {
                if (enabled) AnswerField(answer ?: "", { setAnswer(it) }, label)
                else Text(answer ?: "", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                    modifier = Modifier.fillMaxWidth().background(Theme.paper, RoundedCornerShape(12.dp)).padding(10.dp))
            }
            opts != null && opts.any { it.img != null } -> {
                // the item's own pictures to choose from (symbols): the letter above each picture
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (o in opts) {
                        val on = isOn(o.k)
                        val pic = if (o.text.isEmpty()) T("Picture {k}", mapOf("k" to o.k)) else "${o.k}: ${o.text}"
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                .background(if (on) Theme.accent.copy(alpha = 0.10f) else Theme.card)
                                .border(2.dp, if (on) Theme.ink else Theme.hair, RoundedCornerShape(14.dp))
                                .tappable(enabled = enabled, label = pic) { choose(o.k) }.semantics { selected = on }
                                .padding(8.dp),
                        ) {
                            Text(o.k, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                            o.img?.let {
                                Box(Modifier.size(104.dp).background(Color.White, RoundedCornerShape(10.dp)).padding(4.dp), contentAlignment = Alignment.Center) {
                                    FitImage(it, 96.dp, 96.dp, radius = 0.dp)
                                }
                            }
                            // the words printed under a picture on the paper (Dreißig Euro.)
                            if (o.text.isNotEmpty() && o.text != o.k) {
                                Text(o.text, style = Type.footnote, color = Theme.ink, textAlign = TextAlign.Center, modifier = Modifier.width(104.dp))
                            }
                        }
                    }
                }
            }
            // a short word with its own letter (A: an, B: für) is shown in full too: only bare letters stay compact
            opts != null && opts.any { it.text.length > 3 || (it.text.isNotEmpty() && it.text != it.k) } -> {
                for (o in opts) MarksWhenAlike(opts.map { it.text }) {
                    val on = isOn(o.k)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (on) Theme.accent.copy(alpha = 0.08f) else Color.Transparent)
                            .tappable(enabled = enabled) { choose(o.k) }.semantics { selected = on }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(symbol(if (many) (if (on) "checkmark.square.fill" else "square") else if (on) "largecircle.fill.circle" else "circle"), null, tint = if (on) Theme.accent else Theme.inkSoft, modifier = Modifier.size(22.dp))
                        // word choices print no letters; lettered ones read "a) uczeń"
                        Text(
                            if (o.k == o.text) AnnotatedString(o.text) else buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(o.k + ")") }
                                append(" ")
                                append(o.text)
                            },
                            style = Type.body, color = Theme.ink, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            else -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (o in opts ?: pool) {
                        val on = isOn(o.k)
                        val name = if (o.text.isEmpty()) o.k else "${o.k}, ${o.text}"
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 40.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (on) Theme.ink else Theme.card).border(1.dp, Theme.hair, RoundedCornerShape(10.dp))
                                .tappable(enabled = enabled, label = name) { choose(o.k) }.semantics { selected = on }
                                .padding(horizontal = 6.dp),
                        ) {
                            Text(o.k, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (on) Theme.card else Theme.ink)
                        }
                    }
                }
            }
        }
    }
}

/// The official files of a paper, folded away under the Start button and the score: there for anyone
/// who wants the original, without pulling the learner away from the exam.
@Composable
fun OfficialFiles(source: ExamBank.Source) {
    var open by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    @Composable
    fun file(title: String, symbol: String, url: String) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.tappable(label = title) { runCatching { uri.openUri(url) } }.padding(vertical = 4.dp),
        ) {
            Icon(symbol(symbol), null, tint = Theme.accent, modifier = Modifier.size(16.dp))
            Text(title, style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.accent)
        }
    }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.tappable { open = !open }.semantics { stateDescription = if (open) "open" else "closed" }.padding(vertical = 4.dp),
        ) {
            Icon(symbol("building.columns"), null, tint = Theme.inkSoft, modifier = Modifier.size(16.dp))
            Text(T("Official files"), style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft, modifier = Modifier.weight(1f, fill = false))
            Icon(symbol(if (open) "chevron.up" else "chevron.down"), null, tint = Theme.inkSoft, modifier = Modifier.size(14.dp))
        }
        if (open) {
            Text(
                if ("certyfikatpolski" in source.paper) T("The original paper and recording on certyfikatpolski.pl, the State Commission's site.")
                else T("The original paper and recording on the site of {who}.", mapOf("who" to source.publisher)),
                style = Type.footnote, color = Theme.inkSoft,
            )
            file(T("Paper (PDF)"), "doc.text", source.paper)
            // a recording's link names what it opens: an MP3, a zip of tracks or a video
            source.audio?.let {
                val ext = it.substringBefore('?').substringAfterLast('.').lowercase()
                file(when (ext) { "zip" -> T("Recordings (ZIP)"); "mp4" -> T("Recording (video)"); else -> T("Recording (MP3)") }, "waveform", it)
            }
            val apart = source.transcript != null && source.transcript != source.key
            source.transcript?.let { if (apart) file(T("Transcript (PDF)"), "text.quote", it) }
            source.key?.let { file(if (apart) T("Answer key (PDF)") else T("Transcript and key (PDF)"), "checkmark.circle", it) }
        }
    }
}
