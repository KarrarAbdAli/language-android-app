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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.Files
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Platform
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.data.VoiceIn
import com.karrarabdali.languages.data.VoiceRecorder
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.screens.ScreenBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
            AsyncContent(entry.id, load = { store.exam(entry.id) }) { exam -> CourseScript(exam.level, real = true) { ExamBody(exam) } }
        }
    }
}

private data class OwnAnswer(val key: String, val label: String, val item: ExamItem)

/// One part's score on a full test's scale, with how it was reached; on a SIELE-style test also its level.
private data class PartScore(val part: Int, val score: Double, val note: String, val level: String? = null)

/// Points as printed: 5, or 2.5 with one decimal.
private fun points(x: Double): String {
    val r = (x * 10).roundToInt()
    return if (r % 10 == 0) "${r / 10}" else "${r / 10}.${r % 10}"
}

/// The file a full test's speaking card is recorded to, in the cache folder: one a card, replaced when
/// the test starts again.
private fun clipName(exam: Exam, part: Int, card: Int) = "exam-${exam.id}-$part-$card"

private fun clipPath(exam: Exam, part: Int, card: Int) = "${Platform.cacheDir}/${clipName(exam, part, card)}.${VoiceIn.fileType}"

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
    /// Full test: the second stage taken in each two-stage part (lower or upper), by part.
    val taken = remember(exam.id) { mutableStateMapOf<Int, String>() }
    /// Full test: recordings play once, as in the real test (the learner may turn this off first).
    var onceOn by remember(exam.id) { mutableStateOf(true) }
    var listen by remember(exam.id) { mutableStateOf<ExamListening?>(null) }
    /// Full test: the learner's rating of each writing task and of the speaking, by unit, then criterion.
    val ratings = remember(exam.id) { mutableStateMapOf<String, Map<Int, Double>>() }
    var rateDone by remember(exam.id) { mutableStateOf(false) }
    val scroll = rememberScrollState()

    LaunchedEffect(part) {
        Speaker.stop()
        started = TimeSource.Monotonic.markNow()
        scroll.scrollTo(0)
    }
    LaunchedEffect(selfDone, rateDone) { scroll.scrollTo(0) }
    // the second stage of a part comes on the same clock
    LaunchedEffect(taken.toMap()) {
        Speaker.stop()
        scroll.scrollTo(0)
    }

    /// The marks of some of a part's tasks: a task's points shared by its items (10 gaps for 5 points
    /// are half a point each).
    fun marks(groups: List<ExamGroup>, p: Int): Pair<Double, Double> {
        var right = 0.0
        var total = 0.0
        for (group in groups) {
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
                right += worth * item.score(letters[key], rated[key], group.limit, group.options?.size)
            }
        }
        return right to total
    }

    /// Right answers out of every task with options (writing and speaking are checked by the learner),
    /// and on an official paper every item the key covers, marked as on the paper.
    fun marked(): Pair<Double, Double> {
        var right = 0.0
        var total = 0.0
        exam.parts.forEachIndexed { p, prt ->
            prt.tasks?.forEachIndexed { t, task ->
                total += 1
                if (answers["$p-$t"] == task.a) right += 1
            }
            val (r, all) = marks(prt.live(taken[p]), p)
            right += r
            total += all
        }
        return right to total
    }

    val (right, total) = marked()
    /// An official past paper has no key: the score shows the learner's answers only.
    val unmarked = total == 0.0 && exam.parts.any { it.groups != null }
    val share = if (total == 0.0) 0.0 else right / total

    /// Answers in the learner's own words, each to compare with the key's and rate.
    val own: List<OwnAnswer> = exam.parts.flatMapIndexed { p, prt ->
        prt.live(taken[p]).flatMap { group ->
            group.marked.mapNotNull { item ->
                val key = "$p-${group.n}.${item.n}"
                val mine = letters[key]
                if (item.model == null || mine == null || mine.isBlank()) null
                else OwnAnswer(key, "${prt.name(store.lang)} · ${Arabic.apart(group.title)} ${item.number}", item)
            }
        }
    }

    /// What the learner rates at the end on the official criteria: each writing task of a part with
    /// criteria, or the speaking part as a whole.
    val units: List<RateUnit> = exam.parts.indices.flatMap { i ->
        val p = exam.parts[i]
        if (p.criteria == null) emptyList()
        else {
            val writing = p.live(taken[i]).filter { it.isWriting }
            if (writing.isEmpty()) listOf(RateUnit(i, null)) else writing.map { RateUnit(i, it) }
        }
    }

    /// A unit's score: the mean of its criteria; one left unrated counts at its lowest level.
    fun unitScore(u: RateUnit): Double {
        val criteria = exam.parts[u.part].criteria ?: emptyList()
        if (criteria.isEmpty()) return 0.0
        return criteria.withIndex().sumOf { (k, c) -> ratings[u.id]?.get(k) ?: c.lowest } / criteria.size
    }

    /// A SIELE-style unit's share of the top rating, 0 to 1: the mean of its criteria; one left unrated
    /// counts at its lowest level.
    fun unitShare(u: RateUnit): Double {
        val criteria = exam.parts[u.part].criteria ?: emptyList()
        if (criteria.isEmpty()) return 0.0
        return criteria.withIndex().sumOf { (k, c) -> (ratings[u.id]?.get(k) ?: c.lowest) / c.top } / criteria.size
    }

    /// Each part's score on the test's scale: marked answers through the part's table, rated tasks by
    /// the learner's ratings (weighted, so IELTS Task 2 counts twice), to the nearest half band.
    /// SIELE-style: 0 to 250 a part, the marked answers as their share of the part's points (right ÷ 38
    /// × 250) and the rated tasks as their share of the top rating, rounded down, with the part's level
    /// from its own table. TCF-style the same way, in percent.
    val partScores: List<PartScore> = if (exam.knownScale == null) emptyList() else exam.parts.indices.mapNotNull { i ->
        val p = exam.parts[i]
        val bits = mutableListOf<Pair<Double, Double>>()
        var note = ""
        val (r, all) = marks(p.live(taken[i]), i)
        if (all > 0) {
            if (exam.leveled) bits.add(r / all to 1.0)
            else {
                val table = p.route?.let { if (taken[i] == "upper") it.upper else it.lower } ?: p.bands
                bits.add((table?.let { ExamBands.lookup(it, r) } ?: (1 + (exam.top - 1) * r / all)) to 1.0)
            }
            note = T("{right} of {total}", mapOf("right" to points(r), "total" to points(all)))
        }
        for (u in units) if (u.part == i) bits.add((if (exam.leveled) unitShare(u) else unitScore(u)) to (u.group?.weight ?: 1.0))
        if (bits.isEmpty()) null
        else {
            if (all == 0.0) note = T("xm.yourRating") else if (bits.size > 1) note += " + " + T("xm.yourRating")
            if (exam.leveled) {
                val score = ExamBands.siele(bits, exam.partTop)
                PartScore(i, score.toDouble(), note, p.level(score)?.rawValue ?: T("below A1"))
            } else {
                val score = ExamBands.half(bits.sumOf { it.first * it.second } / bits.sumOf { it.second })
                PartScore(i, score, note)
            }
        }
    }
    /// A test with no scale of its own (the DELE mocks): each part the learner rated on the official
    /// criteria, as its share of the top rating.
    val ratedParts: List<Pair<Int, Double>> = if (exam.knownScale != null) emptyList() else exam.parts.indices.mapNotNull { i ->
        val mine = units.filter { it.part == i }
        val weight = mine.sumOf { it.group?.weight ?: 1.0 }
        if (weight > 0) i to mine.sumOf { unitShare(it) * (it.group?.weight ?: 1.0) } / weight else null
    }
    /// A test with the real exam's pass mark (DELF, DALF): each paper as a share of its points, `score` 0 to 1.
    /// Marked answers next to a rated text (DELF A1 writing: a form of 10 points, a message of 15) count by
    /// their points.
    val papers: List<PartScore> = if (exam.pass == null) emptyList() else exam.parts.indices.mapNotNull { i ->
        val (r, all) = marks(exam.parts[i].live(taken[i]), i)
        val note = T("{right} of {total}", mapOf("right" to points(r), "total" to points(all)))
        val rated = ratedParts.firstOrNull { it.first == i }?.second
        if (rated == null) {
            if (all > 0) PartScore(i, r / all, note) else null
        } else if (all == 0.0) {
            PartScore(i, rated, T("xm.yourRating"))
        } else {
            val mine = units.filter { it.part == i }
            val worth = mine.sumOf { it.group?.points ?: 0.0 }
            val got = mine.sumOf { unitShare(it) * (it.group?.points ?: 0.0) }
            PartScore(i, (r + got) / (all + worth), note + " + " + T("xm.yourRating"))
        }
    }
    /// The papers' mean: every paper gives the same number of points.
    val overall = if (papers.isEmpty()) 0.0 else papers.sumOf { it.score } / papers.size
    /// The overall score: the parts' mean, to the nearest half. A SIELE-style test has none.
    val band: Double? = if (exam.leveled || partScores.isEmpty()) null else ExamBands.half(partScores.sumOf { it.score } / partScores.size)
    /// A SIELE-style test's total: the parts' scores added up and the most they can be, 250 a part (1,000
    /// for all four), with no level of its own. A TCF-style test keeps it for the progress list and never shows it.
    val sieleTotal: Pair<Int, Int>? =
        if (!exam.leveled || partScores.isEmpty()) null else partScores.sumOf { it.score.toInt() } to exam.partTop * partScores.size

    /// Keeps the result: a full test's score on its scale, the others' share right. A SIELE-style test
    /// keeps its share of the points, as the website does, never a band.
    fun save() {
        if (sieleTotal != null) progress.examScore(exam.id, sieleTotal.first.toDouble() / sieleTotal.second, scale = exam.scale)
        else if (exam.knownScale != null && band != null) progress.examScore(exam.id, band / exam.top, band, exam.scale)
        else if (papers.isNotEmpty()) progress.examScore(exam.id, overall)
        else if (!unmarked) progress.examScore(exam.id, share)
    }

    /// Forgets the last attempt's recordings of this test.
    fun clearClips() {
        exam.parts.forEachIndexed { i, p -> p.cards?.indices?.forEach { k -> Files.delete(clipPath(exam, i, k)) } }
    }

    fun clips(p: Int): Map<Int, String> =
        (exam.parts[p].cards ?: emptyList()).indices.associateWith { clipPath(exam, p, it) }.filterValues { Files.exists(it) }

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
                ScriptChips()
                when {
                    part < 0 -> Overview(exam, onceOn, { onceOn = it }) {
                        answers.clear()
                        texts.clear()
                        letters.clear()
                        rated.clear()
                        selfDone = false
                        taken.clear()
                        ratings.clear()
                        rateDone = false
                        listen = if (exam.cast != null) ExamListening(exam, onceOn) else null
                        clearClips()
                        part = 0
                    }
                    part < exam.parts.size -> PartView(
                        exam, part, answers, texts, letters, taken[part], listen,
                        clip = { c -> clipName(exam, part, c) },
                        stage2 = {
                            // the first stage decides the second: the harder one with at least route.at right
                            val index = part
                            val route = exam.parts[index].route ?: return@PartView
                            val (r, all) = marks(exam.parts[index].live(null).filter { it.stage == "router" }, index)
                            taken[index] = if (all > 0 && r / all >= route.at) "upper" else "lower"
                        },
                    ) {
                        val index = part
                        part = index + 1
                        // answers in the learner's own words, writing and speaking are rated first; the score is kept after that
                        if (index + 1 == exam.parts.size && own.isEmpty() && units.isEmpty()) save()
                    }
                    own.isNotEmpty() && !selfDone -> {
                        SelfCheck(own, letters, rated)
                        PrimaryButton(T("See my result")) {
                            selfDone = true
                            if (units.isEmpty()) save()
                        }
                    }
                    units.isNotEmpty() && !rateDone -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(T("Before your result").uppercase(), style = Type.caption, fontWeight = FontWeight.Black, color = Theme.inkSoft)
                            Text(T("xm.rateTitle"), style = display(24.sp), color = Theme.ink, modifier = Modifier.semantics { heading() })
                            Text(T("xm.rateIntro"), style = Type.subheadline, color = Theme.inkSoft)
                        }
                        for (u in units) {
                            key(u.id) {
                                RateUnitView(
                                    exam, u,
                                    text = u.group?.let { texts["${u.part}-${it.n}-w"] } ?: "",
                                    clips = if (u.group == null) clips(u.part) else emptyMap(),
                                    ratings = ratings[u.id] ?: emptyMap(),
                                ) { k, v -> ratings[u.id] = (ratings[u.id] ?: emptyMap()) + (k to v) }
                            }
                        }
                        PrimaryButton(T("See my result")) {
                            rateDone = true
                            save()
                        }
                    }
                    else -> ExamResult(exam, answers, letters, right, total, unmarked, share, taken, partScores, ratedParts, band, sieleTotal, papers, overall) { part = -1 }
                }
            }
        }
    }
}

// MARK: Overview

@Composable
private fun Overview(exam: Exam, once: Boolean, setOnce: (Boolean) -> Unit, start: () -> Unit) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    // a full-length test on the real scale, or a mock with the real paper's tasks (groups): same parts, questions, timing
    val fullLength = exam.knownScale != null || exam.parts.any { it.groups != null }
    if (fullLength) {
        Text(T("xm.kicker").uppercase(), style = Type.caption, fontWeight = FontWeight.Black, color = Theme.inkSoft)
    }
    Text(exam.title(store.lang), style = display(28.sp), color = Theme.ink, modifier = Modifier.semantics { heading() })
    if (fullLength) {
        // the whole test's minutes, to the nearest five
        val all = (exam.parts.sumOf { it.minutes } / 5.0).roundToInt() * 5
        Text(T("xm.full", all), style = Type.subheadline, color = Theme.ink)
    }
    if (exam.knownScale != null) {
        Text(T(if (exam.tcf) "xm.levelNote" else "xm.scoreNote"), style = Type.subheadline, color = Theme.inkSoft)
    }
    if (exam.official) {
        exam.name?.let { Text(it, style = Type.headline, color = Theme.inkSoft) }
        Text(
            if (exam.answers == ExamBank.Answers.None)
                T("The tasks, numbers and letters are as printed on the paper. No answer key is published for past papers, so you see your answers at the end, next to the transcript.")
            // grammar has a part of its own, or goes with reading (Polish B1: z rozpoznawaniem struktur gramatycznych; telc: Sprachbausteine)
            else if (exam.parts.any { it.id == "grammar" || Regex("gramat|grammatik|sprachbaustein", RegexOption.IGNORE_CASE).containsMatchIn(it.title) })
                T("The tasks, numbers and letters are as printed on the paper. Listening, reading and grammar are marked with the official key; writing you check yourself.")
            else T("The tasks, numbers and letters are as printed on the paper. Listening and reading are marked with the official key; writing you check yourself."),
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
    val band = progress.examBand(exam.id)
    val best = progress.examBest(exam.id)
    if (band != null) {
        Text(
            T(if (band.second == "toefl") "xm.bestScore" else "xm.bestBand", mapOf("n" to ExamBands.text(band.first))),
            style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.good,
        )
    } else if (best != null) {
        Text(T("Your best score: {n}%", (best * 100).roundToInt()), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.good)
    }
    if (exam.parts.any { it.once == true }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().card(padding = 12.dp, radius = 16.dp)
                .toggleable(once, role = Role.Switch, onValueChange = setOnce),
        ) {
            Text(T("xm.once"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink, modifier = Modifier.weight(1f))
            Switch(checked = once, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = Theme.accent))
        }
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
    /// Two-stage part: the second stage taken, or null while the first is on screen.
    taken: String?,
    listen: ExamListening?,
    /// The file name a speaking card's answer is recorded to, on a full test.
    clip: (Int) -> String,
    stage2: () -> Unit,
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
    if (p.route != null) {
        Text(
            if (taken == null) T("xm.stage1Note") else T("xm.stage2Note"),
            style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink,
            modifier = Modifier.fillMaxWidth().background(Theme.tintSun, RoundedCornerShape(12.dp)).padding(12.dp),
        )
    }
    p.text?.let { RichText(it, Modifier.fillMaxWidth().card(), style = TextStyle(fontSize = 18.sp, lineHeight = 26.sp)) }
    // the part's official recording and its lead come first, as printed (TestDaF speaking: the
    // master tape reads each task and times it)
    p.audio?.let { OfficialAudio(listOfNotNull(p.copy?.let(store::asset), it)) }
    p.lead?.let { Text(it, Modifier.courseBlock(), style = Type.footnote, fontWeight = FontWeight.Black, color = Theme.ink) }
    p.tasks?.forEachIndexed { t, task ->
        ExamTaskView(task, t + 1, answers["$index-$t"]) { answers["$index-$t"] = it }
    }
    p.prompt?.let { ExamWriting("$index", it, p.model, p.words, p.checklist ?: emptyList(), texts) }
    p.items?.forEachIndexed { i, item ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.title(store.lang), style = Type.headline, color = Theme.ink)
            // a chart or picture to describe (TestDaF: two charts), shown whole on white
            item.img?.let {
                Box(Modifier.background(androidx.compose.ui.graphics.Color.White, RoundedCornerShape(12.dp)).padding(6.dp)) {
                    FitImage(it, 760.dp, 900.dp, label = item.alt?.invoke(store.lang) ?: T("The picture printed with the task."))
                }
            }
            ExamWriting("$index-$i", item.prompt, item.model, item.words, item.checklist, texts)
        }
    }
    p.cards?.forEachIndexed { c, card ->
        card.head?.let { Text(it, style = display(21.sp, FontWeight.Bold), color = Theme.ink, modifier = Modifier.courseBlock().padding(top = 8.dp).semantics { heading() }) }
        SpeakingCard(
            card, c + 1, card.seconds ?: p.seconds ?: 60, whole = exam.official,
            listen = listen, examiner = p.examiner, file = if (listen == null) null else clip(c),
        )
    }
    val groups = p.shown(taken)
    groups.forEachIndexed { g, group ->
        key(group.n) {
            ExamGroupView(
                group, "$index-${group.n}",
                showSet = group.set != null && (g == 0 || groups[g - 1].set != group.set),
                answers = letters, texts = texts, listen = listen,
            )
        }
    }
    Box(Modifier.padding(top = 8.dp)) {
        if (p.route != null && taken == null) PrimaryButton(T("xm.stage2"), onClick = stage2)
        else PrimaryButton(if (index + 1 < exam.parts.size) T("Next part") else T("See my score"), onClick = next)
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

/// A letter with its option's words, so the review reads on its own: "B) No, go ahead."
private fun shown(k: String?, item: ExamItem, group: ExamGroup): String? {
    if (k == null || item.pick != null || item.tick == true) return k
    val o = (item.opts ?: group.options ?: emptyList()).firstOrNull { it.k == k } ?: return k
    if (o.text.isEmpty()) return k
    return if (o.k == o.text) o.text else "${o.k}) ${o.text}"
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
    taken: Map<Int, String>,
    partScores: List<PartScore>,
    /// Parts the learner rated in a test with no scale of its own, as a share of the top rating.
    ratedParts: List<Pair<Int, Double>>,
    band: Double?,
    /// A SIELE-style test: the parts' points and the most they can be.
    sieleTotal: Pair<Int, Int>?,
    /// A test with the real exam's pass mark (DELF, DALF): each paper's share of its points, and their mean.
    papers: List<PartScore>,
    overall: Double,
    again: () -> Unit,
) {
    val store = LocalCourseStore.current
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val scale = exam.knownScale
    if (sieleTotal != null) {
        // SIELE-style: each part's score and level; the total has no level of its own. TCF-style: levels only
        Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (exam.tcf) T("Your level in each part")
                else T("{n} of {max} points", mapOf("n" to sieleTotal.first, "max" to sieleTotal.second)),
                style = display(30.sp), color = Theme.ink, modifier = Modifier.semantics { heading() },
            )
            Text(
                if (exam.tcf) T("As on a TCF certificate, each part has its own level, and there is no pass or fail.")
                else T("Each part has its own score out of 250 and its own CEFR level, as on a SIELE certificate. The total has no level of its own."),
                style = Type.subheadline, color = Theme.inkSoft,
            )
            for (row in partScores) {
                Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(exam.parts[row.part].name(store.lang), style = Type.headline, color = Theme.ink)
                        Text(row.note, style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                        Text(if (exam.tcf) row.level ?: "" else "${row.score.toInt()} · ${row.level ?: ""}", style = badge(17.sp), color = Theme.ink)
                    }
                    val f = row.score / exam.partTop
                    ProgressBar(f, tone = if (f >= 0.6) Theme.good else Theme.accent, height = 8.dp)
                }
            }
            Text(
                if (exam.tcf) T("This is an estimate from your share of right answers, not an official result. The real TCF score, 100 to 699, counts each question by its difficulty, so nobody can work it out from the number of right answers. The levels for writing and speaking come from your own rating.")
                else T("This is an estimate, not an official score. Reading and listening count your right answers out of 250, as SIELE does; writing and speaking come from your own rating."),
                style = Type.footnote, color = Theme.inkSoft,
            )
        }
    } else if (scale != null && band != null) {
        Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                T(if (scale == "toefl") "xm.toeflScore" else "xm.band", mapOf("n" to ExamBands.text(band))),
                style = display(30.sp), color = Theme.ink, modifier = Modifier.semantics { heading() },
            )
            Text(T("xm.cefr", mapOf("cefr" to ExamBands.cefr(band, scale))), style = Type.subheadline, color = Theme.inkSoft)
            for (row in partScores) {
                Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(exam.parts[row.part].name(store.lang), style = Type.headline, color = Theme.ink)
                        Text(row.note, style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                        Text(ExamBands.text(row.score), style = badge(17.sp), color = Theme.ink)
                    }
                    val f = row.score / exam.top
                    ProgressBar(f, tone = if (f >= 0.6) Theme.good else Theme.accent, height = 8.dp)
                }
            }
            Text(T("xm.estimate"), style = Type.footnote, color = Theme.inkSoft)
        }
    } else if (exam.pass != null && papers.isNotEmpty()) {
        // DELF and DALF: the total and every paper against the real exam's pass mark
        val line = exam.pass.total / 100.0
        val passed = overall >= line && papers.all { it.score >= exam.pass.part / 100.0 }
        Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                T("{pct}% overall", mapOf("pct" to (overall * 100).roundToInt())),
                style = display(30.sp), color = Theme.ink, modifier = Modifier.semantics { heading() },
            )
            Text(
                T(if (passed) "xm.passYes" else "xm.passNo", mapOf("n" to exam.pass.total, "m" to exam.pass.part)),
                style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink,
            )
            for (row in papers) {
                Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(exam.parts[row.part].name(store.lang), style = Type.headline, color = Theme.ink)
                        Text(row.note, style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                        Text("${(row.score * 100).roundToInt()}%", style = badge(17.sp), color = Theme.ink)
                    }
                    ProgressBar(row.score, tone = if (row.score >= line) Theme.good else Theme.accent, height = 8.dp)
                }
            }
            Text(
                T("Writing and speaking scores come from your own check, so treat them as a guide."),
                style = Type.footnote, color = Theme.inkSoft,
            )
        }
    } else if (unmarked) {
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
    if (ratedParts.isNotEmpty() && papers.isEmpty()) {
        Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((i, f) in ratedParts) {
                Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(exam.parts[i].name(store.lang), style = Type.headline, color = Theme.ink)
                        Text(T("xm.yourRating"), style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                        Text("${(f * 100).roundToInt()}%", style = badge(17.sp), color = Theme.ink)
                    }
                    ProgressBar(f, tone = if (f >= 0.6) Theme.good else Theme.accent, height = 8.dp)
                }
            }
        }
    }
    exam.parts.forEachIndexed { p, prt ->
        val groups = prt.live(taken[p])
        if (groups.any { it.marked.isNotEmpty() }) {
            BlockTitle(prt.name(store.lang))
            for (group in groups) {
                for (item in group.marked.filter { it.model == null }) {
                    val mine = letters["$p-${group.n}.${item.n}"]
                    val key = item.accept?.joinToString(" / ") ?: item.a
                    val ok = if (item.tick == true) item.tickShare(mine, group.options?.size) == 1.0 else item.isRight(mine, group.limit)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (key != null) Icon(symbol(if (ok) "checkmark.circle.fill" else "xmark.circle.fill"), null, tint = if (ok) Theme.good else Theme.bad, modifier = Modifier.size(20.dp))
                        else Icon(symbol("circle.dashed"), null, tint = Theme.inkSoft, modifier = Modifier.size(20.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${group.title} ${item.number}", style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                            item.say?.let { Text(it, style = Type.footnote, fontStyle = FontStyle.Italic, color = Theme.inkSoft) }
                            if (scale != null) (item.q ?: item.text)?.let {
                                Text(GapText.underlined(it), style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                            }
                            Text(T("Yours: {answer}", mapOf("answer" to (shown(mine, item, group) ?: "—"))), style = Type.footnote, color = Theme.inkSoft)
                            if (key != null && !ok) {
                                Text(
                                    // — : no box ticked
                                    T("Answer: {answer}", mapOf("answer" to (if (item.accept == null) shown(key, item, group) ?: key else key).ifEmpty { "—" })),
                                    style = Type.footnote, color = Theme.good,
                                )
                                group.limit?.let { limit ->
                                    if (ExamItem.tooLong(mine, limit)) Text(T("xm.tooLong", limit), style = Type.footnote, color = Theme.inkSoft)
                                }
                            }
                        }
                    }
                }
            }
            val recorded = groups.filter { it.script != null }
            if (recorded.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp)) {
                    Disclosure(T("xm.transcripts", mapOf("name" to prt.name(store.lang)))) {
                        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (group in recorded) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(group.label ?: group.title, Modifier.courseBlock(), style = Type.subheadline, fontWeight = FontWeight.Bold, color = Theme.ink)
                                    for (line in (group.script ?: emptyList()).filter { it.say != null }) {
                                        Text(
                                            buildAnnotatedString {
                                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${line.who ?: ""}: ") }
                                                append(line.say ?: "")
                                            },
                                            Modifier.courseBlock(), style = Type.footnote, color = Theme.ink,
                                        )
                                    }
                                }
                            }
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
    DirectionOf(Markup.plain(task.q)) { Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                Box(Modifier.weight(1f)) { MarksWhenAlike(task.opts) { RichText(option) } }
            }
        }
    } }
}

/// A text box for the learner's writing, on paper like the iOS TextEditor.
@Composable
fun WritingBox(text: String, onChange: (String) -> Unit, minHeight: Dp = 140.dp, label: String? = null) {
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        text, onChange,
        textStyle = courseField(TextStyle(fontSize = 17.sp, color = Theme.ink)),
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
        if (prompt.isNotEmpty()) RichText(prompt, Modifier.courseBlock(), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
        WritingBox(text, { texts[key] = it })
        if (words != null && words.aim > 0) {
            Text(
                T("{n} words · aim for {aim} ({min} to {max})", mapOf("aim" to words.aim, "min" to words.min, "max" to words.max), n = count),
                style = Type.footnote, fontWeight = FontWeight.SemiBold,
                color = if (count >= words.min && count <= words.max) Theme.good else Theme.inkSoft,
            )
        } else {
            // aim 0 or no range: the paper gives no length
            Text(T("{n} words.", mapOf("n" to count)), style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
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

/// An exam speaking card: answer aloud while the clock runs, with help phrases. On a full practice
/// test the examiner's voice reads the question (or the sentence to repeat, heard once), Part 2 gives
/// time to prepare first, and the answer is recorded to play back when the learner rates it.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeakingCard(
    card: ExamCard,
    number: Int,
    seconds: Int,
    /// An official paper's picture is shown whole, as printed; a painted one fills a wide frame.
    whole: Boolean = false,
    /// A full practice test's voices; null on the other exams.
    listen: ExamListening? = null,
    /// The cast key of the voice that reads the question.
    examiner: String? = null,
    /// The recording's file name (a full test keeps one recording a card).
    file: String? = null,
) {
    var started by remember(card.q, file) { mutableStateOf<TimeMark?>(null) }
    var preparing by remember(card.q, file) { mutableStateOf<TimeMark?>(null) }
    var recorder by remember(card.q, file) { mutableStateOf<VoiceRecorder?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(card.q, file) {
        onDispose { recorder?.finish() }
    }

    /// The clock starts, and on a full test the answer is recorded until the time is up.
    fun talk() {
        Speaker.stop()
        started = TimeSource.Monotonic.markNow()
        if (file == null) return
        val r = VoiceRecorder(limit = seconds.toDouble(), file = file, playBack = false)
        recorder = r
        r.record()
    }

    fun prepare(prep: Int) {
        Speaker.stop()
        preparing = TimeSource.Monotonic.markNow()
        scope.launch {
            delay(prep * 1000L)
            preparing = null
            talk()
        }
    }

    Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val img = card.img
        if (img != null && whole) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { FitImage(img, 560.dp, 460.dp, radius = 14.dp) }
            card.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
        } else if (img != null) {
            PaintingView(img, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)))
        }
        DirectionOf(Markup.plain(card.q)) { Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$number", style = badge(15.sp), color = Theme.inkSoft)
            RichText(card.q, Modifier.weight(1f), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
            if (listen == null) SpeakButton(card.q, size = 32.dp, onlyRecorded = true)
        } }
        if (listen != null) {
            val say = card.say
            if (say != null) {
                // Listen and Repeat: the sentence is heard, never shown, and heard once when the test says so
                ScriptPlayer("say-${file ?: number}", listOf(ExamLine(who = examiner, say = say)), T("xm.hearSentence"), listen)
            } else {
                SecondaryButton(T("xm.hearQuestion"), Modifier.width(IntrinsicSize.Max), symbol = "speaker.wave.2.fill") {
                    val v = listen.cast[examiner]
                    scope.launch { Speaker.speakAs(card.q, v.language, v.pitch) }
                }
            }
        }
        card.text?.let { Box(Modifier.fillMaxWidth().background(Theme.paper, RoundedCornerShape(12.dp)).padding(12.dp)) { Paragraphs(it) } }
        card.docs?.forEach { ExamDocView(it) }
        CourseDirection { FlowRow(Modifier.courseBlock(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (phrase in card.help) {
                RichText(phrase, Modifier.clip(CircleShape).background(Theme.tintViolet).padding(horizontal = 10.dp, vertical = 5.dp), style = Type.footnote)
            }
        } }
        val start = started
        val prepStart = preparing
        val prep = card.prep
        if (start != null) {
            val left = secondsLeft(start, seconds)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (listen != null && left > 0) Text(T("xm.talkNow"), style = Type.footnote, fontWeight = FontWeight.Black, color = Theme.ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProgressBar(left.toDouble() / seconds, tone = if (left < 10) Theme.bad else Theme.sky, height = 8.dp, modifier = Modifier.weight(1f))
                    Text(T("{n} s", left), style = badge(14.sp), color = Theme.ink)
                }
            }
            recorder?.let { r ->
                if (r.state == VoiceRecorder.State.Recording) {
                    SecondaryButton(T("sp.stopRec"), Modifier.width(IntrinsicSize.Max), symbol = "stop.fill") { r.finish() }
                } else if (r.state == VoiceRecorder.State.Denied) {
                    Text(T("The microphone is off for Langjoy. Turn it on in Settings to record, or just say it aloud."), style = Type.footnote, color = Theme.inkSoft)
                }
            }
        } else if (prepStart != null && prep != null) {
            val left = secondsLeft(prepStart, prep)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(T("xm.prepNow"), style = Type.footnote, fontWeight = FontWeight.Black, color = Theme.ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProgressBar(left.toDouble() / prep, tone = Theme.sun, height = 8.dp, modifier = Modifier.weight(1f))
                    Text(T("{n} s", left), style = badge(14.sp), color = Theme.ink)
                }
            }
        } else if (prep != null && prep > 0) {
            SecondaryButton(T("xm.prepStart", mapOf("prep" to span(prep), "talk" to span(seconds))), Modifier.width(IntrinsicSize.Max)) { prepare(prep) }
        } else {
            SecondaryButton(T("Answer aloud ({n} s)", seconds), Modifier.width(IntrinsicSize.Max)) { talk() }
        }
    }
}

/// Seconds left of `total` since `start`, counting down once a second.
@Composable
private fun secondsLeft(start: TimeMark, total: Int): Int {
    var now by remember(start) { mutableStateOf(0L) }
    LaunchedEffect(start) {
        while (true) {
            now = start.elapsedNow().inWholeSeconds
            delay(1000)
        }
    }
    return max(0, total - now.toInt())
}

/// "1 minute", "45 seconds"
private fun span(s: Int): String = if (s % 60 == 0) T("xm.mins", s / 60) else T("xm.secs", s)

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
        Text(doc.title, Modifier.courseBlock(), style = Type.headline, color = Theme.ink)
        doc.text?.let { Paragraphs(it) }
        doc.imgs?.forEachIndexed { i, img ->
            FitImage(img, 520.dp, 420.dp, label = T("Picture {k} printed with the document", mapOf("k" to i + 1)))
        }
        doc.src?.let { Text(it, style = Type.caption, color = Theme.inkSoft) }
    }
}
