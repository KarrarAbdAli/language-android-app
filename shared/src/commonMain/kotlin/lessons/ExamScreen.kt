package com.karrarabdali.languages.lessons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.screens.ScreenBar
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/// A mock exam: an overview, then each part in turn with its clock, then the score.
@Composable
fun ExamScreen(entry: ExamEntry) {
    val store = LocalCourseStore.current
    DisposableEffect(entry.id) { onDispose { Speaker.stop() } }
    Column(Modifier.fillMaxSize()) {
        ScreenBar(entry.title(store.lang))
        Box(Modifier.weight(1f)) {
            AsyncContent(entry.id, load = { store.exam(entry.id) }) { exam -> ExamBody(exam) }
        }
    }
}

private data class OwnAnswer(val key: String, val label: String, val item: ExamItem)

/// Points as printed: 5, or 2.5 with one decimal.
private fun points(x: Double): String {
    val r = (x * 10).roundToInt()
    return if (r % 10 == 0) "${r / 10}" else "${r / 10}.${r % 10}"
}

@Composable
fun ExamBody(exam: Exam) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    /// -1 is the overview; parts.size is the score.
    var part by remember(exam.id) { mutableIntStateOf(-1) }
    /// Chosen options, keyed by "<part>-<task>".
    val answers = remember(exam.id) { mutableStateMapOf<String, Int>() }
    val texts = remember(exam.id) { mutableStateMapOf<String, String>() }
    /// Official papers: the letter or typed answer, keyed by "<part>-<task>.<item>".
    val letters = remember(exam.id) { mutableStateMapOf<String, String>() }
    /// The learner's rating of each answer in their own words, by the same key: 2 right, 1 half, 0 not.
    val rated = remember(exam.id) { mutableStateMapOf<String, Int>() }
    /// The learner has rated their own answers and sees the result.
    var selfDone by remember(exam.id) { mutableStateOf(false) }
    var started by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }
    val scroll = rememberScrollState()

    LaunchedEffect(part) {
        Speaker.stop()
        started = TimeSource.Monotonic.markNow()
        scroll.scrollTo(0)
    }
    LaunchedEffect(selfDone) { scroll.scrollTo(0) }

    /// Right answers out of every task with options (writing and speaking are checked by the learner),
    /// and on an official paper every item the key covers, marked as on the paper: a task's points are
    /// shared by its items (10 gaps for 5 points are half a point each).
    fun marked(): Pair<Double, Double> {
        var right = 0.0
        var total = 0.0
        exam.parts.forEachIndexed { p, prt ->
            prt.tasks?.forEachIndexed { t, task ->
                total += 1
                if (answers["$p-$t"] == task.a) right += 1
            }
            for (group in prt.groups ?: emptyList()) {
                val items = group.marked.filter { it.keyed }
                // an extra task is marked but not counted, as on the paper's key
                if (items.isEmpty() || group.extra != null) continue
                // an item may print its own points (0,5 p.); the others share what is left of the task's
                val own = items.sumOf { it.points ?: 0.0 }
                val slots = items.sumOf { if (it.points == null) it.slots else 0 }
                val each = if (slots > 0) ((group.points ?: (own + slots)) - own) / slots else 0.0
                for (item in items) {
                    val key = "$p-${group.n}.${item.n}"
                    val worth = item.points?.let { it / item.slots } ?: each
                    total += worth * item.slots
                    right += worth * item.score(letters[key], rated[key])
                }
            }
        }
        return right to total
    }

    val (right, total) = marked()
    /// An official past paper has no key: the score shows the learner's answers only.
    val unmarked = total == 0.0 && exam.parts.any { it.groups != null }
    val share = if (total == 0.0) 0.0 else right / total

    /// Answers in the learner's own words, each to compare with the key's and rate.
    val own: List<OwnAnswer> = exam.parts.flatMapIndexed { p, prt ->
        (prt.groups ?: emptyList()).flatMap { group ->
            group.marked.mapNotNull { item ->
                val key = "$p-${group.n}.${item.n}"
                val mine = letters[key]
                if (item.model == null || mine == null || mine.isBlank()) null
                else OwnAnswer(key, "${prt.name(store.lang)} · ${group.title} ${item.number}", item)
            }
        }
    }

    Column(Modifier.fillMaxSize().paperBackground()) {
        if (part >= 0 && part < exam.parts.size) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().background(Theme.card).padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                exam.parts.indices.forEach { i ->
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(CircleShape)
                            .background(if (i < part) Theme.good else if (i == part) Theme.accent else Theme.ink.copy(alpha = 0.12f)),
                    )
                }
                ExamClock(exam.parts[part].minutes, started)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(16.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when {
                    part < 0 -> Overview(exam) {
                        answers.clear()
                        texts.clear()
                        letters.clear()
                        rated.clear()
                        selfDone = false
                        part = 0
                    }
                    part < exam.parts.size -> PartView(exam, part, answers, texts, letters) {
                        val index = part
                        part = index + 1
                        // answers in the learner's own words are rated first; the score is kept after that
                        if (index + 1 == exam.parts.size && own.isEmpty() && !unmarked) progress.examScore(exam.id, share)
                    }
                    !own.isEmpty() && !selfDone -> {
                        SelfCheck(own, letters, rated)
                        PrimaryButton(T("See my result")) {
                            selfDone = true
                            if (!unmarked) progress.examScore(exam.id, share)
                        }
                    }
                    else -> ExamResult(exam, answers, letters, right, total, unmarked, share) { part = -1 }
                }
            }
        }
    }
}

// MARK: Overview

@Composable
private fun Overview(exam: Exam, start: () -> Unit) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    Text(exam.title(store.lang), style = display(28.sp), color = Theme.ink, modifier = Modifier.semantics { heading() })
    if (exam.official) {
        exam.name?.let { Text(it, style = Type.headline, color = Theme.inkSoft) }
        Text(
            if (exam.answers == ExamBank.Answers.None)
                T("The tasks, numbers and letters are as printed on the paper. No answer key is published for past papers, so you see your answers at the end, next to the transcript.")
            else T("The tasks, numbers and letters are as printed on the paper. Listening, reading and grammar are marked with the official key; writing you check yourself."),
            style = Type.subheadline, color = Theme.ink,
        )
    }
    Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (fact in exam.facts) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(symbol("info.circle.fill"), null, tint = Theme.sky, modifier = Modifier.size(18.dp).padding(top = 1.dp))
                Text(fact(store.lang), style = Type.subheadline, color = Theme.ink)
            }
        }
    }
    exam.parts.forEachIndexed { i, p ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().card(padding = 12.dp, radius = 16.dp),
        ) {
            NumberBadge(i + 1, tone = exam.level.tone, size = 32.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.name(store.lang), style = Type.headline, color = Theme.ink)
                Text(p.title, style = Type.subheadline, color = Theme.inkSoft)
            }
            Pill(T("{n} min", p.minutes), symbol = "clock")
        }
    }
    progress.examBest(exam.id)?.let { best ->
        Text(T("Your best score: {n}%", (best * 100).roundToInt()), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.good)
    }
    PrimaryButton(T("Start the exam"), onClick = start)
    exam.source?.let { OfficialFiles(it) }
}

// MARK: A part

@Composable
private fun PartView(
    exam: Exam,
    index: Int,
    answers: SnapshotStateMap<String, Int>,
    texts: SnapshotStateMap<String, String>,
    letters: SnapshotStateMap<String, String>,
    next: () -> Unit,
) {
    val store = LocalCourseStore.current
    val p = exam.parts[index]
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            T("Part {n} of {total}", mapOf("total" to exam.parts.size), n = index + 1).uppercase(),
            style = Type.caption, fontWeight = FontWeight.Bold, color = Theme.inkSoft,
        )
        Text(p.name(store.lang), style = display(26.sp), color = Theme.ink, modifier = Modifier.semantics { heading() })
        Text(p.title, style = Type.subheadline, color = Theme.inkSoft)
    }
    IntroNote(p.intro(store.lang))
    p.text?.let { RichText(it, Modifier.fillMaxWidth().card(), style = TextStyle(fontSize = 18.sp, lineHeight = 26.sp)) }
    p.tasks?.forEachIndexed { t, task ->
        ExamTaskView(task, t + 1, answers["$index-$t"]) { answers["$index-$t"] = it }
    }
    p.prompt?.let { ExamWriting("$index", it, p.model, p.words, p.checklist ?: emptyList(), texts) }
    p.items?.forEachIndexed { i, item ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.title(store.lang), style = Type.headline, color = Theme.ink)
            ExamWriting("$index-$i", item.prompt, item.model, item.words, item.checklist, texts)
        }
    }
    p.cards?.forEachIndexed { c, card -> SpeakingCard(card, c + 1, p.seconds ?: 60, whole = exam.official) }
    p.audio?.let { OfficialAudio(listOfNotNull(p.copy?.let(store::asset), it)) }
    p.lead?.let { Text(it, style = Type.footnote, fontWeight = FontWeight.Black, color = Theme.ink) }
    val groups = p.groups ?: emptyList()
    groups.forEachIndexed { g, group ->
        key(group.n) {
            ExamGroupView(
                group, "$index-${group.n}",
                showSet = group.set != null && (g == 0 || groups[g - 1].set != group.set),
                answers = letters, texts = texts,
            )
        }
    }
    Box(Modifier.padding(top = 8.dp)) {
        PrimaryButton(if (index + 1 < exam.parts.size) T("Next part") else T("See my score"), onClick = next)
    }
}

// MARK: Score

@Composable
private fun SelfCheck(own: List<OwnAnswer>, letters: SnapshotStateMap<String, String>, rated: SnapshotStateMap<String, Int>) {
    Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(T("Before your result").uppercase(), style = Type.caption, fontWeight = FontWeight.Black, color = Theme.inkSoft)
        Text(T("Check your own answers"), style = display(24.sp), color = Theme.ink, modifier = Modifier.semantics { heading() })
        Text(
            T("These answers are in your own words. Compare each one with the key. The key also takes other answers that say the same."),
            style = Type.subheadline, color = Theme.inkSoft,
        )
        for (o in own) {
            key(o.key) {
                Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(o.label, style = Type.footnote, fontWeight = FontWeight.Bold, color = Theme.inkSoft)
                    o.item.q?.let { Text(GapText.underlined(it), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink) }
                    Text(T("Yours: {answer}", mapOf("answer" to (letters[o.key] ?: "").trim())), style = Type.footnote, color = Theme.ink)
                    Text(T("Answer: {answer}", mapOf("answer" to (o.item.model ?: ""))), style = Type.footnote, color = Theme.good)
                    val question = T("How close is answer {num}?", mapOf("num" to o.item.number))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.semantics { contentDescription = question }) {
                        for (v in listOf(2, 1, 0)) {
                            val on = rated[o.key] == v
                            Text(
                                if (v == 2) T("Right") else if (v == 1) T("Half right") else T("Not right"),
                                style = Type.footnote, fontWeight = FontWeight.SemiBold, color = if (on) Theme.card else Theme.ink,
                                modifier = Modifier.clip(CircleShape).background(if (on) Theme.ink else Theme.card).border(1.dp, Theme.hair, CircleShape)
                                    .tappable { rated[o.key] = v }.semantics { selected = on }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamResult(
    exam: Exam,
    answers: Map<String, Int>,
    letters: Map<String, String>,
    right: Double,
    total: Double,
    unmarked: Boolean,
    share: Double,
    again: () -> Unit,
) {
    val store = LocalCourseStore.current
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    if (unmarked) {
        Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(T("Your answers"), style = display(26.sp), color = Theme.ink, modifier = Modifier.semantics { heading() })
            Text(T("This paper has no published answer key. Compare your answers with the transcript and the texts."), style = Type.subheadline, color = Theme.inkSoft)
            exam.source?.transcript?.let { transcript ->
                Text(
                    T("Transcript (PDF)"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.accent,
                    modifier = Modifier.tappable { runCatching { uri.openUri(transcript) } },
                )
            }
        }
    } else {
        Column(
            Modifier.fillMaxWidth().card(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${(share * 100).roundToInt()}%", fontSize = 64.sp, fontWeight = FontWeight.Black, color = if (share >= 0.6) Theme.good else Theme.accent)
            Text(
                if (share >= 0.6) T("You would pass this part of the exam.") else T("Not yet: 60% passes. Look at your answers below."),
                style = Type.headline, textAlign = TextAlign.Center, color = Theme.ink,
            )
            Text(
                if (exam.official) T("{right} of {total}", mapOf("right" to points(right), "total" to points(total)))
                else T("{n} of {total} answers right. Writing and speaking you check yourself with their lists.", mapOf("total" to total.toInt()), n = right.toInt()),
                style = Type.footnote, textAlign = TextAlign.Center, color = Theme.inkSoft,
            )
        }
    }
    exam.parts.forEachIndexed { p, prt ->
        val groups = prt.groups
        if (groups != null && groups.any { it.marked.isNotEmpty() }) {
            BlockTitle(prt.name(store.lang))
            for (group in groups) {
                for (item in group.marked.filter { it.model == null }) {
                    val mine = letters["$p-${group.n}.${item.n}"]
                    val key = item.accept?.joinToString(" / ") ?: item.a
                    val ok = item.isRight(mine)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (key != null) Icon(symbol(if (ok) "checkmark.circle.fill" else "xmark.circle.fill"), null, tint = if (ok) Theme.good else Theme.bad, modifier = Modifier.size(20.dp))
                        else Icon(symbol("circle.dashed"), null, tint = Theme.inkSoft, modifier = Modifier.size(20.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${group.title} ${item.number}", style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                            Text(T("Yours: {answer}", mapOf("answer" to (mine ?: "—"))), style = Type.footnote, color = Theme.inkSoft)
                            if (key != null && !ok) Text(T("Answer: {answer}", mapOf("answer" to key)), style = Type.footnote, color = Theme.good)
                        }
                    }
                }
            }
        }
        val tasks = prt.tasks
        if (!tasks.isNullOrEmpty()) {
            BlockTitle(prt.name(store.lang))
            tasks.forEachIndexed { t, task ->
                val chosen = answers["$p-$t"]
                val ok = chosen == task.a
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(symbol(if (ok) "checkmark.circle.fill" else "xmark.circle.fill"), null, tint = if (ok) Theme.good else Theme.bad, modifier = Modifier.size(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        RichText(task.q, style = Type.subheadline.copy(fontWeight = FontWeight.SemiBold))
                        Text(T("Answer: {answer}", mapOf("answer" to Markup.plain(task.opts[task.a]))), style = Type.footnote, color = Theme.good)
                        if (chosen != null && !ok) Text(T("Yours: {answer}", mapOf("answer" to Markup.plain(task.opts[chosen]))), style = Type.footnote, color = Theme.bad)
                    }
                }
            }
        }
    }
    SecondaryButton(T("Take it again"), onClick = again)
    exam.source?.let { OfficialFiles(it) }
}

/// Minutes left in a part. The clock only informs; it never ends the part.
@Composable
fun ExamClock(minutes: Int, started: TimeMark) {
    var now by remember(started) { mutableStateOf(started.elapsedNow().inWholeSeconds) }
    LaunchedEffect(started) {
        while (true) {
            delay(1000)
            now = started.elapsedNow().inWholeSeconds
        }
    }
    val left = max(0, minutes * 60 - now.toInt())
    val tone = if (left < 60) Theme.bad else Theme.ink
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(symbol("timer"), null, tint = tone, modifier = Modifier.size(15.dp))
        Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", style = badge(14.sp), color = tone)
    }
}

@Composable
fun ExamTaskView(task: ExamTask, number: Int, chosen: Int?, choose: (Int) -> Unit) {
    val store = LocalCourseStore.current
    Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$number", style = badge(15.sp), color = Theme.inkSoft, modifier = Modifier.width(22.dp))
            RichText(task.q, style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
        }
        task.audio?.let { audio -> SecondaryButton(T("Listen"), Modifier.width(IntrinsicSize.Max), symbol = "speaker.wave.2.fill") { Speaker.say(audio, store.voice) } }
        task.opts.forEachIndexed { o, option ->
            val on = chosen == o
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (on) Theme.accent.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
                    .tappable { choose(o) }.semantics { selected = on }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(symbol(if (on) "largecircle.fill.circle" else "circle"), null, tint = if (on) Theme.accent else Theme.inkSoft, modifier = Modifier.size(22.dp))
                RichText(option, Modifier.weight(1f))
            }
        }
    }
}

/// A text box for the learner's writing, on paper like the iOS TextEditor.
@Composable
fun WritingBox(text: String, onChange: (String) -> Unit, minHeight: Dp = 140.dp, label: String? = null) {
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        text, onChange,
        textStyle = TextStyle(fontSize = 17.sp, color = Theme.ink),
        cursorBrush = SolidColor(Theme.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth().heightIn(min = minHeight).clip(shape).background(Theme.paper)
            .border(1.5.dp, Theme.hair, shape).padding(12.dp)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
    )
}

/// An exam writing task: the prompt, a text box with its word range, the checklist and the model.
@Composable
fun ExamWriting(key: String, prompt: String, model: String?, words: WordRange?, checklist: List<Localized>, texts: SnapshotStateMap<String, String>) {
    val store = LocalCourseStore.current
    var showModel by remember(key) { mutableStateOf(false) }
    val text = texts[key] ?: ""
    val count = text.split(Regex("\\s+")).count { it.isNotEmpty() }
    Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (prompt.isNotEmpty()) RichText(prompt, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
        WritingBox(text, { texts[key] = it })
        words?.let {
            Text(
                T("{n} words · aim for {aim} ({min} to {max})", mapOf("aim" to it.aim, "min" to it.min, "max" to it.max), n = count),
                style = Type.footnote, fontWeight = FontWeight.SemiBold,
                color = if (count >= it.min && count <= it.max) Theme.good else Theme.inkSoft,
            )
        }
        for (point in checklist) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(symbol("checkmark.circle"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
                Text(point(store.lang), style = Type.subheadline, color = Theme.ink)
            }
        }
        if (model != null) {
            Text(
                if (showModel) T("Hide the model answer") else T("Show a model answer"),
                style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.accent,
                modifier = Modifier.tappable { showModel = !showModel }.padding(vertical = 4.dp),
            )
            AnimatedVisibility(showModel) {
                RichText(model, Modifier.fillMaxWidth().background(Theme.tintSun, RoundedCornerShape(12.dp)).padding(12.dp), style = Type.callout)
            }
        }
    }
}

/// A picture as printed: whole, at most `maxWidth` by `maxHeight`.
@Composable
fun FitImage(path: String, maxWidth: Dp, maxHeight: Dp, modifier: Modifier = Modifier, radius: Dp = 12.dp, label: String? = null) {
    val store = LocalCourseStore.current
    LoadedImage(store.asset(path), modifier.widthIn(max = maxWidth).heightIn(max = maxHeight)) { image ->
        Image(
            image, label, contentScale = ContentScale.Fit,
            modifier = Modifier.aspectRatio(image.width.toFloat() / max(1, image.height)).clip(RoundedCornerShape(radius)),
        )
    }
}

/// An exam speaking card: answer aloud while the clock runs, with help phrases.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeakingCard(card: ExamCard, number: Int, seconds: Int, whole: Boolean = false) {
    var started by remember(card.q) { mutableStateOf<TimeMark?>(null) }
    Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val img = card.img
        if (img != null && whole) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { FitImage(img, 560.dp, 460.dp, radius = 14.dp) }
            card.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
        } else if (img != null) {
            PaintingView(img, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)))
        }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$number", style = badge(15.sp), color = Theme.inkSoft)
            RichText(card.q, Modifier.weight(1f), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
            SpeakButton(card.q, size = 32.dp, onlyRecorded = true)
        }
        card.text?.let { Box(Modifier.fillMaxWidth().background(Theme.paper, RoundedCornerShape(12.dp)).padding(12.dp)) { Paragraphs(it) } }
        card.docs?.forEach { ExamDocView(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (phrase in card.help) {
                RichText(phrase, Modifier.clip(CircleShape).background(Theme.tintViolet).padding(horizontal = 10.dp, vertical = 5.dp), style = Type.footnote)
            }
        }
        val start = started
        if (start != null) {
            var now by remember(start) { mutableStateOf(0L) }
            LaunchedEffect(start) {
                while (true) {
                    now = start.elapsedNow().inWholeSeconds
                    delay(1000)
                }
            }
            val left = max(0, seconds - now.toInt())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProgressBar(left.toDouble() / seconds, tone = if (left < 10) Theme.bad else Theme.sky, height = 8.dp, modifier = Modifier.weight(1f))
                Text(T("{n} s", left), style = badge(14.sp), color = Theme.ink)
            }
        } else {
            SecondaryButton(T("Answer aloud ({n} s)", seconds), Modifier.width(IntrinsicSize.Max)) { started = TimeSource.Monotonic.markNow() }
        }
    }
}

/// Paragraphs split by a blank line, as printed.
@Composable
fun Paragraphs(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in text.split("\n\n")) Text(p, fontSize = 16.sp, lineHeight = 22.sp, color = Theme.ink, modifier = Modifier.fillMaxWidth())
    }
}

/// A document printed with a speaking card (DOKUMENT 1 ...): its title, text, pictures and source.
@Composable
fun ExamDocView(doc: ExamDoc) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Theme.paper).border(1.dp, Theme.hair, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(doc.title, style = Type.headline, color = Theme.ink)
        doc.text?.let { Paragraphs(it) }
        doc.imgs?.forEachIndexed { i, img ->
            FitImage(img, 520.dp, 420.dp, label = T("Picture {k} printed with the document", mapOf("k" to i + 1)))
        }
        doc.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
    }
}
