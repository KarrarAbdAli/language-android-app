package com.karrarabdali.languages.lessons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.data.VoiceOut
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The parts of a full IELTS-style or TOEFL-style practice test (docs/en-exams.md on the website):
// recordings in several voices and accents, heard once; missing letters; word groups to order;
// and rating writing and speaking on the official criteria. The website does the same in learn.js,
// the iOS app in FullExam.swift.

/// The device voices of an exam's speakers: each speaker gets its accent, another voice of that
/// accent where the device has one ("en-GB#1"), and a pitch for its sex, moved a little more for each
/// earlier speaker of the same accent and sex, so two people never sound alike (learn.js castVoices).
class ExamCast(exam: Exam) {
    data class Voice(val language: String, val pitch: Double)

    /// Speakers in the order they first speak, so the narrator gets the first choice of voice.
    val order: List<String>
    private val voices: Map<String, Voice>

    init {
        val cast = exam.cast ?: emptyMap()
        val order = mutableListOf<String>()
        for (line in exam.parts.flatMap { p -> (p.groups ?: emptyList()).flatMap { it.script ?: emptyList() } }) {
            val who = line.who
            if (who != null && who in cast && who !in order) order.add(who)
        }
        for (who in exam.parts.mapNotNull { it.examiner } + cast.keys.sorted()) if (who !in order) order.add(who)
        this.order = order

        val out = mutableMapOf<String, Voice>()
        val accents = mutableMapOf<String, Int>()
        val sexes = mutableMapOf<String, Int>()
        for (who in order) {
            val c = cast[who] ?: continue
            val accent = c.accent.replace('_', '-')
            val k = accents[accent] ?: 0
            accents[accent] = k + 1
            val n = sexes["$accent ${c.sex}"] ?: 0
            sexes["$accent ${c.sex}"] = n + 1
            val pitch = if (c.sex == "f") 1.08 + 0.06 * n else 0.9 - 0.05 * n
            out[who] = Voice(if (k == 0) accent else "$accent#$k", pitch)
        }
        voices = out
    }

    operator fun get(who: String?): Voice = who?.let { voices[it] } ?: Voice("en-GB", 1.0)
}

/// What a full test's recordings need while it runs: the voices, whether each recording plays once,
/// and which ones were heard.
class ExamListening(exam: Exam, once: Boolean) {
    val cast = ExamCast(exam)
    /// Each recording plays once only, as in the real test.
    var once by mutableStateOf(once)
    /// TOEFL: the questions appear after the recording, as there.
    val questionsAfter = exam.scale == "toefl"
    /// Recordings started (a play-once one cannot start again).
    var started by mutableStateOf(setOf<String>())
    /// Recordings heard to the end, or stopped.
    var heard by mutableStateOf(setOf<String>())
}

/// A recording of a full test: its lines in the cast's voices, with the time to read the questions
/// counted down. When the test says so it plays once.
@Composable
fun ScriptPlayer(
    key: String,
    lines: List<ExamLine>,
    label: String,
    listen: ExamListening,
    /// Says under the button that it plays once (the task says it once for its items' lines).
    note: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var playing by remember(key) { mutableStateOf(false) }
    var waitLeft by remember(key) { mutableStateOf<Int?>(null) }
    // a long pause (three minutes to read, DALF C1) may be cut short once the learner is ready
    var long by remember(key) { mutableStateOf(false) }
    var skip by remember(key) { mutableStateOf(false) }
    val store = LocalCourseStore.current
    var job by remember(key) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val locked = listen.once && key in listen.started && !playing
    // a recording that holds its own repeat (A2 Key, every text twice) says so, not "once"
    val twice = remember(lines) {
        val says = lines.filter { it.say != null && it.rubric != true }.map { "${it.who ?: ""}: ${it.say}" }
        says.size > 1 && (says.size - says.toSet().size) * 2 >= says.size
    }

    fun play() {
        listen.started = listen.started + key
        playing = true
        job = scope.launch {
            try {
                for (line in lines) {
                    val wait = line.wait
                    val say = line.say
                    if (wait != null) {
                        if (line.sound == true && Speaker.signal(store.asset("assets/chime.mp3"))) continue
                        long = wait >= 20
                        skip = false
                        for (left in wait downTo 1) {
                            if (skip) break
                            waitLeft = left
                            delay(1000)
                        }
                        waitLeft = null
                    } else if (say != null) {
                        val v = listen.cast[line.who]
                        if (!Speaker.speakAs(say, v.language, v.pitch)) break
                    }
                }
            } catch (e: CancellationException) {
                Speaker.stop()
                throw e
            } finally {
                waitLeft = null
                playing = false
                listen.heard = listen.heard + key
            }
        }
    }

    fun stop() {
        if (!playing) return
        job?.cancel()
        Speaker.stop()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                if (locked) T("xm.heardOnce") else if (playing) T("stop") else label,
                Modifier.width(IntrinsicSize.Max),
                // a play-once recording cannot be stopped and played again
                enabled = !(locked || (playing && listen.once)),
                symbol = if (locked) "checkmark" else if (playing) "stop.fill" else "play.fill",
            ) { if (playing) stop() else play() }
            waitLeft?.let { left ->
                Text(
                    T("xm.readTime", mapOf("t" to "${left / 60}:${(left % 60).toString().padStart(2, '0')}")),
                    style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft,
                )
            }
        }
        if (waitLeft != null && long && !skip) {
            SecondaryButton(T("xm.skipPause"), Modifier.width(IntrinsicSize.Max)) { skip = true }
        }
        if (note && listen.once && key !in listen.started) {
            Text(T(if (twice) "xm.twiceNote" else "xm.onceNote"), style = Type.footnote, color = Theme.inkSoft)
        }
    }
}

/// TOEFL Complete the Words: a paragraph whose gaps are the missing ends of words, one small box per
/// gap sized for its letters, typed into where they belong.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LetterGapText(group: ExamGroup, key: String, answers: SnapshotStateMap<String, String>, modifier: Modifier = Modifier) {
    val items = (group.items ?: emptyList()).associateBy { it.n }
    val gap = Regex("""\[\[(\d+)]]""")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (paragraph in (group.text ?: "").split("\n\n")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (word in paragraph.split(" ").filter { it.isNotEmpty() }) {
                    val m = gap.find(word)
                    val n = m?.groupValues?.get(1)?.toIntOrNull()
                    val item = n?.let { items[it] }
                    // every word as tall as a box, so the line's words and boxes sit on one line
                    if (m != null && n != null && item != null) {
                        val letters = item.accept?.firstOrNull()?.length ?: 3
                        Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(word.substring(0, m.range.first), fontSize = 17.sp, color = Theme.ink)
                            LetterBox(
                                letters, answers["$key.$n"] ?: "",
                                label = T("xm.letters", mapOf("num" to n), n = letters),
                            ) { answers["$key.$n"] = it }
                            Text(word.substring(m.range.last + 1), fontSize = 17.sp, color = Theme.ink)
                        }
                    } else {
                        Box(Modifier.height(32.dp), contentAlignment = Alignment.CenterStart) {
                            Text(word, fontSize = 17.sp, color = Theme.ink)
                        }
                    }
                }
            }
        }
    }
}

/// One gap of missing letters: a box as wide as its letters that takes no more than that many.
@Composable
private fun LetterBox(letters: Int, answer: String, label: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    BasicTextField(
        answer,
        { new -> onChange(new.filter { !it.isWhitespace() }.take(letters)) },
        singleLine = true,
        textStyle = TextStyle(fontSize = 17.sp, fontFamily = FontFamily.Monospace, color = Theme.ink, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Theme.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        modifier = Modifier.width((letters * 11 + 14).dp).clip(shape).background(Theme.paper)
            .border(1.5.dp, Theme.hair, shape).padding(vertical = 2.dp)
            .semantics { contentDescription = label },
    )
}

/// TOEFL Build a Sentence: the word groups in a shuffled pool; a tap puts one at the end of the
/// sentence, and a tap on it in the sentence takes it out again.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChunkPicker(chunks: List<String>, answer: String?, setAnswer: (String?) -> Unit) {
    val order = remember(chunks) { chunks.indices.shuffled() }
    var chosen by remember(chunks) { mutableStateOf(listOf<Int>()) }
    val hair = Theme.hair

    fun put(list: List<Int>) {
        chosen = list
        setAnswer(if (list.isEmpty()) null else list.joinToString(" ") { chunks[it] })
    }

    CourseDirection { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .drawBehind {
                    drawRoundRect(
                        hair, cornerRadius = CornerRadius(12.dp.toPx()),
                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                    )
                }
                .padding(10.dp),
        ) {
            if (chosen.isEmpty()) Text(T("xm.chunkHint"), style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.padding(vertical = 6.dp))
            chosen.forEachIndexed { at, j ->
                Chip(chunks[j], on = true, label = T("xm.chunkOut", mapOf("w" to chunks[j]))) { put(chosen.filterIndexed { i, _ -> i != at }) }
            }
        }
        val pool = T("xm.chunks")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.semantics { contentDescription = pool },
        ) {
            for (j in order) if (j !in chosen) Chip(chunks[j], on = false) { put(chosen + j) }
        }
    } }
}

@Composable
private fun Chip(text: String, on: Boolean, label: String? = null, onClick: () -> Unit) {
    Text(
        text, style = Type.callout, fontWeight = FontWeight.SemiBold, color = if (on) Theme.card else Theme.ink,
        modifier = Modifier.clip(CircleShape).background(if (on) Theme.ink else Theme.card).border(1.dp, Theme.hair, CircleShape)
            .tappable(label = label, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/// A recording the learner made, played back while they rate their speaking.
@Composable
fun ClipButton(path: String, label: String) {
    var playing by remember(path) { mutableStateOf(false) }
    DisposableEffect(path) {
        onDispose { if (playing) VoiceOut.stopPlaying() }
    }
    SecondaryButton(label, Modifier.width(IntrinsicSize.Max), symbol = if (playing) "stop.fill" else "play.fill") {
        if (playing) {
            VoiceOut.stopPlaying()
            playing = false
        } else {
            Speaker.stop()
            playing = VoiceOut.play(path, 1.0, 0.0) { playing = false }
        }
    }
}

/// A line that opens and closes what is under it, like iOS's DisclosureGroup.
@Composable
fun Disclosure(title: String, style: TextStyle = Type.subheadline, content: @Composable () -> Unit) {
    var open by remember(title) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().tappable { open = !open }.padding(vertical = 6.dp),
        ) {
            Text(title, style = style, fontWeight = FontWeight.SemiBold, color = Theme.ink, modifier = Modifier.weight(1f))
            Icon(symbol(if (open) "chevron.up" else "chevron.down"), null, tint = Theme.inkSoft, modifier = Modifier.size(16.dp))
        }
        AnimatedVisibility(open) { content() }
    }
}

/// What the learner rates at the end: one writing task, or the speaking part as a whole.
data class RateUnit(val part: Int, val group: ExamGroup?) {
    val id: String get() = group?.let { "$part-${it.n}" } ?: "$part"
}

/// One unit to rate: the learner's text or recordings, the model answers, and each criterion's
/// descriptions to pick from.
@Composable
fun RateUnitView(
    exam: Exam,
    unit: RateUnit,
    text: String,
    /// The speaking part's recordings, by card, where there is one.
    clips: Map<Int, String>,
    ratings: Map<Int, Double>,
    rate: (Int, Double) -> Unit,
) {
    val store = LocalCourseStore.current
    val part = exam.parts[unit.part]
    Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val group = unit.group
        Text(
            group?.let { "${part.name(store.lang)} · ${Arabic.apart(it.label ?: it.title)}" } ?: part.name(store.lang),
            style = display(21.sp, FontWeight.Bold), color = Theme.ink, modifier = Modifier.semantics { heading() },
        )
        if (group != null) {
            val mine = text.trim()
            val n = mine.split(Regex("\\s+")).count { it.isNotEmpty() }
            Text(
                group.words?.let { T("xm.yourText", mapOf("min" to it.min), n = n) } ?: T("{n} words.", n),
                style = Type.footnote, fontWeight = FontWeight.Bold, color = Theme.inkSoft,
            )
            if (mine.isEmpty()) {
                Text(T("xm.nothing"), style = Type.footnote, color = Theme.inkSoft)
            } else {
                Box(Modifier.fillMaxWidth().background(Theme.paper, RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Paragraphs(mine.replace("\n", "\n\n"))
                }
            }
            for (m in group.models ?: emptyList()) {
                Disclosure(T("xm.modelAt", mapOf("n" to exam.scoreText(m.score)))) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Paragraphs(m.text.replace("\n\n", "\n").replace("\n", "\n\n"))
                        m.notes?.let { Text(it(store.lang), style = Type.footnote, color = Theme.inkSoft) }
                    }
                }
            }
        } else {
            (part.cards ?: emptyList()).forEachIndexed { k, card ->
                Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    card.head?.let { Text(it, Modifier.courseBlock(), style = Type.footnote, fontWeight = FontWeight.Black, color = Theme.inkSoft) }
                    Text(card.say?.let { "${card.q} $it" } ?: card.q, Modifier.courseBlock(), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    val clip = clips[k]
                    if (clip != null) ClipButton(clip, T("Play recording"))
                    else Text(T("xm.noRecording"), style = Type.footnote, color = Theme.inkSoft)
                    card.model?.let { model ->
                        Disclosure(T("Show a model answer"), style = Type.footnote) {
                            Text(model, Modifier.courseBlock(), style = Type.callout, color = Theme.ink)
                        }
                    }
                }
            }
        }
        (part.criteria ?: emptyList()).forEachIndexed { i, criterion ->
            val name = criterion.name(store.lang)
            Column(
                Modifier.padding(top = 6.dp).semantics { contentDescription = name },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(name, style = Type.headline, color = Theme.ink)
                Text(criterion.about(store.lang), style = Type.footnote, color = Theme.inkSoft)
                for (level in criterion.levels) {
                    val on = ratings[i] == level.at
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().clip(shape)
                            .background(if (on) Theme.accent.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
                            .border(if (on) 2.dp else 1.dp, if (on) Theme.ink else Theme.hair, shape)
                            .tappable { rate(i, level.at) }.semantics { selected = on }
                            .padding(8.dp),
                    ) {
                        Box(
                            Modifier.size(width = 40.dp, height = 28.dp)
                                .background(if (on) Theme.ink else Theme.ink.copy(alpha = 0.07f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(exam.scoreText(level.at), style = badge(14.sp), color = if (on) Theme.card else Theme.ink)
                        }
                        Text(level.text(store.lang), style = Type.subheadline, color = Theme.ink, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
