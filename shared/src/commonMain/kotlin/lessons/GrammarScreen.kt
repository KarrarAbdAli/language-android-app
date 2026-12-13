package com.karrarabdali.languages.lessons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.QuizModel
import com.karrarabdali.languages.quiz.QuizView

/// A grammar lesson. The picture at the top follows what the learner looks at: the lesson's hero first,
/// then the picture of a tapped example or of the sentence built in Try it.
@Composable
fun GrammarScreen(lesson: GrammarLesson) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var step by remember(lesson.id) { mutableStateOf(LessonStep.Learn) }
    var shown by remember(lesson.id) { mutableStateOf<Pic?>(null) }
    var rules by remember { mutableStateOf<CourseRules?>(null) }
    val quiz = remember(lesson.id) { QuizModel(lesson.practice) }
    LaunchedEffect(Unit) { rules = runCatching { store.rules() }.getOrNull() }

    fun choose(s: LessonStep) {
        step = s
        shown = null
    }

    PinnedPictureLayout(
        aspect = 2f,
        maxShare = 0.3f,
        scrollKey = step,
        picture = {
            Box(Modifier.fillMaxSize()) {
                Crossfade(shown ?: lesson.hero) { pic -> PicView(pic, Modifier.fillMaxSize()) }
                if (shown != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(36.dp).clip(CircleShape)
                            .background(Theme.card.copy(alpha = 0.9f)).tappable(label = T("Show the lesson picture")) { shown = null },
                    ) {
                        Icon(symbol("arrow.uturn.backward"), null, tint = Theme.ink, modifier = Modifier.size(16.dp))
                    }
                }
            }
        },
        bar = {
            StepBar(listOf(LessonStep.Learn, LessonStep.Lab, LessonStep.Practice), step, ::choose, label = { it.title },
                done = { it == LessonStep.Practice && progress.lessonDone(lesson.id) })
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when (step) {
                LessonStep.Lab -> LabView(lesson.lab) { shown = it }
                LessonStep.Practice -> QuizView(quiz, tone = lesson.level.tone) { progress.finishLesson(lesson.id, it) }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RichText(lesson.caption.text, style = display(22.sp, FontWeight.Bold), color = Theme.ink)
                        Text(lesson.caption.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                    }
                    IntroNote(lesson.intro(store.lang))
                    GrammarTableView(lesson.table) { shown = it }
                    for (rule in lesson.rules) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BlockTitle(rule.title(store.lang), "lightbulb")
                            rule.text?.let { RichText(it(store.lang), style = Type.callout, color = Theme.ink) }
                            for (example in rule.examples) {
                                ExampleRow(example, rules) { example.pic?.let { shown = it } }
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().background(Theme.tintViolet, RoundedCornerShape(16.dp)).padding(14.dp),
                    ) {
                        Icon(symbol("star.fill"), null, tint = Theme.sun, modifier = Modifier.size(18.dp))
                        RichText(lesson.tip(store.lang), style = Type.callout, color = Theme.ink)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(T("Try it"), Modifier.weight(1f)) { choose(LessonStep.Lab) }
                        PrimaryButton(T("Practice"), Modifier.weight(1f)) { choose(LessonStep.Practice) }
                    }
                }
            }
        }
    }
}

/// An example sentence with its picture, its meaning and a "Why?" that explains the coloured ending.
@Composable
fun ExampleRow(example: GrammarExample, rules: CourseRules?, show: () -> Unit) {
    val store = LocalCourseStore.current
    var why by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().card(padding = 12.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().tappable {
                show()
                Speaker.say(example.text, store.voice)
            },
        ) {
            example.pic?.let { Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))) { PicView(it, Modifier.matchParentSize()) } }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                RichText(example.text, style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
                Text(example.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
            }
            SpeakButton(example.text, size = 32.dp)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.tappable { why = !why }.padding(vertical = 2.dp),
        ) {
            Icon(symbol(if (why) "chevron.up" else "questionmark.circle"), null, tint = Theme.violet, modifier = Modifier.size(16.dp))
            Text(if (why) T("Hide why") else T("Why?"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Theme.violet)
        }
        AnimatedVisibility(why) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(Theme.tintViolet, RoundedCornerShape(14.dp)).padding(12.dp),
            ) {
                RichText(example.why(store.lang), style = Type.callout, color = Theme.ink)
                for (id in example.notes) {
                    val rule = rules?.rules?.get(id) ?: continue
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(rule.title(store.lang), style = Type.subheadline, fontWeight = FontWeight.Bold, color = Theme.ink)
                            Pill(kindName(rule.kind), tone = kindTone(rule.kind))
                        }
                        RichText(rule.text(store.lang), style = Type.footnote, color = Theme.inkSoft)
                    }
                }
            }
        }
    }
}

private fun kindName(kind: String): String = when (kind) {
    "always" -> T("Always")
    "pattern" -> T("Most words")
    else -> T("Learn by heart")
}

@Composable
private fun kindTone(kind: String): Color = when (kind) {
    "always" -> Theme.good
    "pattern" -> Theme.sky
    else -> Theme.accent
}

/// The lesson's table: course-language forms in colour, meanings in grey. Scrolls sideways if wide.
@Composable
fun GrammarTableView(table: GrammarTable, show: (Pic) -> Unit) {
    val store = LocalCourseStore.current
    val shape = RoundedCornerShape(18.dp)
    val pics = table.pics
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockTitle(table.title(store.lang), "tablecells")
        Box(Modifier.fillMaxWidth().clip(shape).background(Theme.card).border(1.dp, Theme.hair, shape).horizontalScroll(rememberScrollState())) {
            // a grid whose columns are as wide as their widest cell, as SwiftUI's Grid
            val cells = mutableListOf<@Composable () -> Unit>()
            val columns = table.head.size + (if (pics != null) 1 else 0)
            if (pics != null) cells.add { Spacer(Modifier.size(44.dp, 1.dp)) }
            for (head in table.head) {
                val title = when (head) {
                    TableHead.Base -> store.langName
                    is TableHead.Label -> head.text(store.lang)
                }
                cells.add { Text(title.uppercase(), style = Type.caption, fontWeight = FontWeight.Bold, color = Theme.inkSoft, modifier = Modifier.padding(bottom = 8.dp)) }
            }
            table.rows.forEachIndexed { r, row ->
                if (pics != null) {
                    cells.add {
                        val pic = pics.getOrNull(r)
                        if (pic != null) {
                            Box(Modifier.padding(vertical = 8.dp).size(44.dp).clip(RoundedCornerShape(9.dp)).tappable { show(pic) }) { PicView(pic, Modifier.matchParentSize()) }
                        } else {
                            Spacer(Modifier.padding(vertical = 8.dp).size(44.dp))
                        }
                    }
                }
                for (k in 0 until table.head.size) {
                    val cell = row.getOrNull(k)
                    cells.add {
                        Box(Modifier.padding(vertical = 8.dp).heightIn(min = 28.dp), contentAlignment = Alignment.CenterStart) {
                            when (cell) {
                                is TableCell.Text -> RichText(
                                    cell.text, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink,
                                    modifier = Modifier.tappable { Speaker.say(cell.text, store.voice) },
                                )
                                is TableCell.Meaning -> Text(cell.text(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                                null -> {}
                            }
                        }
                    }
                }
            }
            val hair = Theme.hair
            Box(Modifier.padding(14.dp)) {
                TableGrid(columns, cells.size / columns, spacing = 14.dp, divider = { HorizontalDivider(color = hair) }) { i -> cells[i]() }
            }
        }
    }
}

/// Lays out `rows` × `columns` cells; each column as wide as its widest cell, rows divided by a line.
@Composable
private fun TableGrid(columns: Int, rows: Int, spacing: androidx.compose.ui.unit.Dp, divider: @Composable () -> Unit, cell: @Composable (Int) -> Unit) {
    Layout(content = {
        for (i in 0 until columns * rows) Box { cell(i) }
        for (r in 1 until rows) Box { divider() }
    }) { measurables, _ ->
        val loose = Constraints()
        val cells = measurables.take(columns * rows).map { it.measure(loose) }
        val gap = spacing.roundToPx()
        val widths = (0 until columns).map { c -> (0 until rows).maxOf { r -> cells[r * columns + c].width } }
        val heights = (0 until rows).map { r -> (0 until columns).maxOf { c -> cells[r * columns + c].height } }
        val total = widths.sum() + gap * (columns - 1)
        val lines = measurables.drop(columns * rows).map { it.measure(Constraints.fixedWidth(total)) }
        layout(total, heights.sum()) {
            var y = 0
            for (r in 0 until rows) {
                if (r > 0) lines[r - 1].place(0, y)
                var x = 0
                for (c in 0 until columns) {
                    val p = cells[r * columns + c]
                    p.place(x, y + (heights[r] - p.height) / 2)
                    x += widths[c] + gap
                }
                y += heights[r]
            }
        }
    }
}

/// Try it: pick from one or two lists and see the sentence they make, with its picture pinned above.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabView(lab: Lab, show: (Pic?) -> Unit) {
    val store = LocalCourseStore.current
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }

    fun current(): LabCell? {
        val row = lab.out.getOrNull(a) ?: return null
        return if (lab.b == null) row.firstOrNull() else row.getOrNull(b)
    }
    // The picture for the sentence: its own, else the chosen option's.
    fun update(speak: Boolean = true) {
        val cell = current() ?: return
        val pic: Pic? = cell.pic ?: lab.b?.opts?.getOrNull(b)?.pic ?: lab.a.opts.getOrNull(a)?.pic
        show(pic)
        if (speak) Speaker.say(cell.text, store.voice)
    }
    LaunchedEffect(Unit) { update(speak = false) }

    @Composable
    fun axis(axis: LabAxis, selection: Int, select: (Int) -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(axis.label(store.lang).uppercase(), style = Type.caption, fontWeight = FontWeight.Bold, color = Theme.inkSoft)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                axis.opts.forEachIndexed { i, option ->
                    val on = selection == i
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (on) Theme.ink else Theme.card)
                            .border(1.dp, if (on) Color.Transparent else Theme.hair, CircleShape)
                            .tappable { select(i) }
                            .padding(start = if (option.pic == null) 14.dp else 6.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                    ) {
                        val pic = option.pic
                        val sw = option.sw
                        if (pic != null) Box(Modifier.size(28.dp).clip(CircleShape)) { PicView(pic, Modifier.matchParentSize()) }
                        else if (sw != null) {
                            val colors = allColorsInCSS(sw).ifEmpty { listOf(Theme.inkSoft) }
                            // a thin outline, so white shows on a white chip
                            Box(Modifier.size(22.dp).background(if (colors.size > 1) Brush.verticalGradient(colors) else Brush.verticalGradient(listOf(colors[0], colors[0])), CircleShape).border(1.dp, Theme.ink.copy(alpha = 0.15f), CircleShape))
                        }
                        option.g?.let { GenderMark(it.rawValue, size = 13.dp) }
                        RichText(option.w, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = if (on) Theme.card else Theme.ink)
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BlockTitle(lab.title(store.lang), "wand.and.stars")
        lab.how?.let { Text(it(store.lang), style = Type.subheadline, color = Theme.inkSoft) }
        axis(lab.a, a) { a = it; update() }
        lab.b?.let { axisB -> axis(axisB, b) { b = it; update() } }
        AnimatedContent("$a-$b", transitionSpec = { (scaleIn(initialScale = 0.96f) + fadeIn()) togetherWith fadeOut() }) { _ ->
            val cell = current()
            if (cell != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().background(Theme.tintSun, RoundedCornerShape(20.dp)).padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        RichText(cell.text, style = display(26.sp, FontWeight.Bold), color = Theme.ink, modifier = Modifier.weight(1f))
                        SpeakButton(cell.text, size = 40.dp)
                    }
                    Text(cell.t(store.lang), style = Type.callout, color = Theme.inkSoft)
                }
            }
        }
    }
}
