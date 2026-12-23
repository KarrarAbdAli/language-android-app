package com.karrarabdali.languages.quiz

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/// A run of questions with a progress bar, feedback after each answer and stars at the end.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuizView(
    model: QuizModel,
    context: QuizContext = QuizContext(),
    tone: Color = Theme.accent,
    /// Called once at the end with the stars.
    onFinish: (Int) -> Unit = {},
) {
    val store = LocalCourseStore.current
    val top = rememberViewAnchor()
    val feedback = rememberViewAnchor()
    // after an answer the feedback scrolls into view; a new question starts at the top
    LaunchedEffect(model.result) {
        if (model.result != null) {
            delay(80)
            feedback.reveal()
        }
    }
    LaunchedEffect(model) {
        snapshotFlow { model.index }.drop(1).collect {
            delay(30)
            top.toTop()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(1.dp).viewAnchor(top))
        val question = model.current
        when {
            model.questions.isEmpty() -> EmptyNote(T("No questions here."))
            model.finished -> QuizResult(model.right, model.questions.size, model.stars) { model.restart() }
            question != null -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProgressBar(model.fraction, tone = tone, height = 8.dp, modifier = Modifier.weight(1f))
                    Text("${model.index + 1} / ${model.questions.size}", style = badge(13.sp), color = Theme.inkSoft)
                }
                key(model.index) {
                    QuestionView(question, context, enabled = model.result == null) { ok, answer -> model.judge(ok, answer) }
                }
                val result = model.result
                AnimatedVisibility(result != null, enter = slideInVertically { it / 2 } + fadeIn(), exit = fadeOut()) {
                    if (result != null) {
                        Box(Modifier.viewAnchor(feedback)) {
                            Feedback(result, model.feedback, why(question, store.lang)) {
                                LinePlayer.stop()
                                model.next()
                                if (model.finished) onFinish(model.stars)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun why(question: Question, lang: String): String? = when (question) {
    is ChoiceQuestion -> question.why?.invoke(lang)
    is GapQuestion -> question.why?.invoke(lang)
    is TrueFalseQuestion -> question.why?.invoke(lang)
    else -> null
}

/// Right or not, the right answer and why, and Continue.
@Composable
fun Feedback(result: QuizModel.Result, answer: String?, why: String?, next: () -> Unit) = AllMarks {
    val right = result == QuizModel.Result.Right
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
            .background((if (right) Theme.good else Theme.bad).copy(alpha = 0.1f), RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(symbol(if (right) "checkmark.circle.fill" else "xmark.circle.fill"), null, tint = if (right) Theme.good else Theme.bad, modifier = Modifier.size(22.dp))
            Text(if (right) T("Right!") else T("Not quite"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (right) Theme.good else Theme.bad)
        }
        if (!right && answer != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(T("Answer:"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft, modifier = Modifier.alignByBaseline())
                RichText(answer, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Theme.ink, modifier = Modifier.alignByBaseline())
            }
        }
        if (why != null && (!right || why.isNotEmpty())) {
            RichText(why, style = Type.subheadline, color = Theme.ink)
        }
        PrimaryButton(T("Continue"), tone = if (right) Theme.good else Theme.accent, onClick = next)
    }
}

@Composable
fun QuizResult(right: Int, total: Int, stars: Int, again: () -> Unit) {
    ResultCard(
        stars = stars,
        title = if (stars == 3) T("Excellent!") else if (stars == 2) T("Well done!") else T("Done! Try again for more stars."),
        text = T("{n} of {total} right on the first try", mapOf("total" to total), n = right),
    ) {
        SecondaryButton(T("Try again"), Modifier.widthIn(max = 260.dp), onClick = again)
    }
}

/// The end of a quiz, game or talk: stars, a title, one line, and the buttons for what comes next.
@Composable
fun ResultCard(stars: Int, title: String, text: String, actions: @Composable ColumnScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().card(padding = 0.dp).padding(vertical = 24.dp, horizontal = 8.dp),
    ) {
        StarsView(stars, size = 34.dp)
        Text(title, style = display(24.sp), color = Theme.ink, textAlign = TextAlign.Center)
        Text(text, style = Type.subheadline, color = Theme.inkSoft, textAlign = TextAlign.Center)
        actions()
    }
}

// MARK: Questions

/// One question of any type. `judge` reports whether the learner was right, and the right answer.
@Composable
fun QuestionView(question: Question, context: QuizContext, enabled: Boolean = true, judge: (Boolean, String?) -> Unit) {
    // a judged question takes no more taps, as .allowsHitTesting(false) in the iOS app
    val once: (Boolean, String?) -> Unit = { ok, answer -> if (enabled) judge(ok, answer) }
    when (question) {
        is ChoiceQuestion -> ChoiceView(question, context, enabled, once)
        is GapQuestion -> GapView(question, enabled, once)
        is OrderQuestion -> OrderView(question, enabled, once)
        is TrueFalseQuestion -> TrueFalseView(question, context, enabled, once)
        is FrameQuestion -> FrameChoiceView(question, context, enabled, once)
        is MatchGame -> MarksWhenAlike(question.pairs.map { it.text }) { MatchView(question, enabled, once) }
        // sorted by a vowel mark (ـَ or ـُ): the marks show on the groups and on the words
        is SortGame -> MarksWhenAlike(question.bins.map { it.w }, always = Arabic.alikeWithoutMarks(question.items.map { Markup.plain(it.text) })) { SortView(question, enabled, once) }
        is HearGame -> HearView(question, enabled, once)
    }
}

/// The question's own picture, rounded.
@Composable
fun QuestionPicture(pic: Pic) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(18.dp))) {
            PicView(pic, Modifier.matchParentSize())
        }
    }
}

/// Replays story lines for a listening question.
@Composable
fun ReplayButton(play: List<Int>, context: QuizContext, autoplay: Boolean = true) {
    val store = LocalCourseStore.current
    fun go() {
        val lines = play.mapNotNull { context.lines.getOrNull(it) }
        LinePlayer.play(lines, store.voice, context.pitch, context.cast)
    }
    LaunchedEffect(Unit) { if (autoplay) go() }
    SecondaryButton(T("Listen"), Modifier.widthIn(max = 200.dp), symbol = "play.circle.fill") { go() }
}

/// An answer button: plain, then green if right, red if chosen and wrong.
enum class OptionState { Idle, Right, Wrong, Dim }

@Composable
fun OptionButton(state: OptionState, enabled: Boolean = true, modifier: Modifier = Modifier, action: () -> Unit, label: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val fill = when (state) {
        OptionState.Right -> Theme.good.copy(alpha = 0.12f)
        OptionState.Wrong -> Theme.bad.copy(alpha = 0.12f)
        else -> Theme.card
    }
    val stroke = when (state) {
        OptionState.Right -> Theme.good
        OptionState.Wrong -> Theme.bad
        else -> Theme.hair
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (state == OptionState.Dim) 0.55f else 1f)
            .clip(shape)
            .background(fill)
            .border(if (state == OptionState.Idle || state == OptionState.Dim) 1.dp else 2.dp, stroke, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = action)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            LocalContentColor provides Theme.ink,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { label() }
        }
        when (state) {
            OptionState.Right -> Icon(symbol("checkmark.circle.fill"), null, tint = Theme.good, modifier = Modifier.size(22.dp))
            OptionState.Wrong -> Icon(symbol("xmark.circle.fill"), null, tint = Theme.bad, modifier = Modifier.size(22.dp))
            else -> {}
        }
    }
}

private fun <T> optionState(chosen: T?, value: T, right: T): OptionState {
    if (chosen == null) return OptionState.Idle
    if (value == right) return OptionState.Right
    return if (value == chosen) OptionState.Wrong else OptionState.Dim
}

private val questionStyle: TextStyle get() = display(22.sp, FontWeight.Bold)

@Composable
fun ChoiceView(q: ChoiceQuestion, context: QuizContext, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    var chosen by remember { mutableStateOf<Int?>(null) }
    val ending = q.ending == true
    // The gap: empty until answered, then the right word (an ending joins the letters before it).
    // An Arabic ending keeps the shape it has in the word: joiners round the gap, ـم instead of -m on its tile.
    val gapText: String? = if (chosen == null) (if (ending) "__" else null) else if (ending) Arabic.filling(q.s, q.options[q.a]) else if (LocalScript.current.arabic) q.options[q.a] else " ${q.options[q.a]} "
    val answer = if (ending) Arabic.tile(q.s, q.options[q.a]).removePrefix("-") else q.options[q.a]
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        q.pic?.let { QuestionPicture(it) }
        q.play?.let { ReplayButton(it, context) }
        q.q?.let { RichText(it, Modifier.courseBlock(), style = questionStyle, color = Theme.ink) }
        val sentence = q.s
        if (sentence != null) {
            // A gap with no words round it stands where the Arabic word will: on the right
            val alone = LocalScript.current.arabic && !Arabic.has(sentence)
            Box(Modifier.courseBlock(), contentAlignment = if (alone) Alignment.TopEnd else Alignment.TopStart) {
                RichText(
                    if (ending) Arabic.stems(sentence, q.options[chosen?.let { q.a } ?: 0]) else sentence,
                    if (alone) Modifier else Modifier.courseBlock(), style = questionStyle, color = Theme.ink, gap = gapText,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(q.t(store.lang), style = Type.subheadline, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                if (chosen != null) SpeakButton(sentence.replace("___", q.options[q.a]), size = 32.dp)
            }
        } else {
            Text(q.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
        }
        MarksWhenAlike(q.options) { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            q.options.forEachIndexed { i, option ->
                DirectionOf(option) {
                    OptionButton(optionState(chosen, i, q.a), enabled = enabled, action = {
                        chosen = i
                        Speaker.say(q.s?.replace("___", q.options[q.a]) ?: q.options[q.a], store.voice)
                        judge(i == q.a, answer)
                    }) {
                        RichText(if (ending) Arabic.tile(q.s, option) else option, style = LocalTextStyle.current)
                    }
                }
            }
        } }
    }
}

@Composable
fun TrueFalseView(q: TrueFalseQuestion, context: QuizContext, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    var chosen by remember { mutableStateOf<Boolean?>(null) }
    val (yes, no) = if (LocalScript.current.arabic) "صَحِيح" to "خَطَأ" else "Prawda" to "Fałsz"
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        q.play?.let { ReplayButton(it, context) }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(if (LocalScript.current.arabic) 10.dp else 0.dp)) {
            RichText(q.q, style = questionStyle, color = Theme.ink, modifier = Modifier.weight(1f))
            SpeakButton(q.q, size = 32.dp, onlyRecorded = true)
        }
        Text(q.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (value in listOf(true, false)) {
                OptionButton(optionState(chosen, value, q.a), enabled = enabled, modifier = Modifier.weight(1f), action = {
                    chosen = value
                    judge(value == q.a, if (q.a) "$yes (${T("True")})" else "$no (${T("False")})")
                }) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (value) yes else no)
                        Text(if (value) T("True") else T("False"), style = Type.footnote, color = Theme.inkSoft)
                    }
                }
            }
        }
    }
}

/// Polish letters that many keyboards lack, to tap into a typed answer.
@Composable
fun LetterKeys(onLetter: (String) -> Unit, letters: List<String> = listOf("ą", "ć", "ę", "ł", "ń", "ó", "ś", "ź", "ż")) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (letter in letters) {
            val shape = RoundedCornerShape(8.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 34.dp, height = 38.dp)
                    .clip(shape)
                    .background(Theme.card)
                    .border(1.dp, Theme.hair, shape)
                    .clickable(role = Role.Button) { onLetter(letter) },
            ) {
                Text(letter, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            }
        }
    }
}

/// The letter keys under a field. Polish: one row that scrolls. Arabic: the whole alphabet, in rows from the right.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LetterRow(modifier: Modifier = Modifier, onLetter: (String) -> Unit) {
    if (!LocalScript.current.arabic) {
        Box(modifier.horizontalScroll(rememberScrollState())) { LetterKeys(onLetter) }
        return
    }
    val letters = LocalCourseStore.current.course?.letters.orEmpty().map { it.toString() }
    CourseDirection {
        FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (letter in letters) {
                val shape = RoundedCornerShape(8.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(width = 36.dp, height = 40.dp).clip(shape).background(Theme.card).border(1.dp, Theme.hair, shape)
                        .clickable(role = Role.Button) { onLetter(letter) },
                ) {
                    Text(letter, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, softWrap = false, modifier = Modifier.wrapContentHeight(unbounded = true))
                }
            }
        }
    }
}

/// A text field for a typed answer, in the course's colours.
@Composable
fun AnswerField(
    text: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    /// Words in the course language. The learner's own name is not: it runs as they write it.
    ofCourse: Boolean = true,
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        placeholder = { Text(placeholder, color = Theme.inkSoft) },
        singleLine = singleLine,
        minLines = minLines,
        textStyle = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink).let { if (ofCourse) courseField(it) else it },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
            imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Theme.card, unfocusedContainerColor = Theme.card,
            focusedBorderColor = Theme.accent, unfocusedBorderColor = Theme.hair,
            cursorColor = Theme.accent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun GapView(q: GapQuestion, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    // Arabic with another alif or ه for ة: right, and the exact spelling is shown
    val near = checked && q.a.none { Answers.same(it, text) } && q.a.any { Answers.near(text, it) }
    fun check() {
        if (checked || text.isBlank()) return
        checked = true
        focus.clearFocus()
        val ok = q.a.any { Answers.same(it, text) || Answers.near(text, it) }
        Speaker.say(q.s.replace("___", q.a[0]), store.voice)
        judge(ok, q.a[0])
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        q.pic?.let { QuestionPicture(it) }
        RichText(q.s, Modifier.courseBlock(), style = questionStyle, color = Theme.ink, gap = if (checked) q.a[0] else null)
        Text(q.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
        AnswerField(text, { if (!checked) text = it }, T("Type the missing word"), onDone = ::check)
        if (near) RichText(T("ls.near", mapOf("s" to Markup.plain(q.a[0]))), style = Type.subheadline, color = Theme.ink)
        LetterRow { if (!checked) text += it }
        if (!checked) PrimaryButton(T("Check"), enabled = enabled && text.isNotBlank(), onClick = ::check)
    }
}

/// A place for a dragged word: before a word of the sentence, at its end, or back with the words left.
private sealed interface Spot {
    data class Before(val i: Int) : Spot
    data object End : Spot
    data object Pool : Spot
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderView(q: OrderQuestion, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    val pool = remember { mutableStateListOf<Int>() }
    val placed = remember { mutableStateListOf<Int>() }
    var checked by remember { mutableStateOf(false) }
    // The tiles are the letters of one word (the Arabic letters lessons).
    val spell = q.join == true
    // Where a dragged word would land, lit while it is over that place.
    var target by remember { mutableStateOf<Spot?>(null) }
    // Where each tile and the two areas are on screen, to find the place under a dragged word.
    val tiles = remember { mutableStateMapOf<Int, Rect>() }
    var sentenceArea by remember { mutableStateOf(Rect.Zero) }
    var poolArea by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(Unit) {
        if (pool.isNotEmpty() || placed.isNotEmpty()) return@LaunchedEffect
        var order = q.words.indices.toList()
        // Shuffle until the sentence reads differently: with a word twice ("po … po"), a new
        // order of the tiles can still spell the answer.
        if (q.words.toSet().size > 1) {
            while (order.map { q.words[it] } == q.words) order = order.shuffled()
        }
        pool.addAll(order)
    }

    fun spotAt(p: Offset, dragged: Int): Spot? {
        for (i in placed) {
            if (i != dragged && tiles[i]?.contains(p) == true) return Spot.Before(i)
        }
        if (sentenceArea.contains(p)) return Spot.End
        if (poolArea.contains(p)) return Spot.Pool
        return null
    }

    // A word dropped on a place: it leaves where it was and goes there.
    fun drop(i: Int, spot: Spot) {
        target = null
        if (checked || spot == Spot.Before(i)) return
        val fromPool = i in pool
        pool.remove(i)
        placed.remove(i)
        when (spot) {
            is Spot.Before -> placed.add(placed.indexOf(spot.i).takeIf { it >= 0 } ?: placed.size, i)
            Spot.End -> placed.add(i)
            Spot.Pool -> pool.add(i)
        }
        if (fromPool && spot != Spot.Pool) Speaker.say(q.words[i], store.voice, onlyRecorded = true)
    }

    // A word tile. Hold it to lift it, then drag it; a tap still moves it the plain way (TalkBack too).
    @Composable
    fun chip(i: Int, filled: Boolean, tap: () -> Unit) {
        var drag by remember(i) { mutableStateOf(Offset.Zero) }
        var lifted by remember(i) { mutableStateOf(false) }
        var origin by remember(i) { mutableStateOf(Rect.Zero) }
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier
                .zIndex(if (lifted) 1f else 0f)
                .onGloballyPositioned { if (!lifted) { origin = it.boundsInRoot(); tiles[i] = origin } }
                .graphicsLayer {
                    translationX = drag.x; translationY = drag.y
                    if (lifted) { scaleX = 1.08f; scaleY = 1.08f; shadowElevation = 12f }
                }
                .then(
                    if (checked) Modifier else Modifier.pointerInput(i, filled) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { lifted = true },
                            onDrag = { change, amount ->
                                change.consume()
                                drag += amount
                                target = spotAt(origin.center + drag, i)
                            },
                            onDragEnd = {
                                val spot = spotAt(origin.center + drag, i)
                                lifted = false
                                drag = Offset.Zero
                                if (spot != null) drop(i, spot) else target = null
                            },
                            onDragCancel = { lifted = false; drag = Offset.Zero; target = null },
                        )
                    },
                )
                .clip(shape)
                .background(if (filled) Theme.tintSun else Theme.card)
                .border(1.5.dp, Theme.hair, shape)
                .clickable(enabled = !checked, role = Role.Button, onClick = tap)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            RichText(q.words[i], style = TextStyle(fontSize = if (spell) 24.sp else 18.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(if (spell) T("ls.spellQ") else T("Put the words in order."), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
        Text(q.t(store.lang), style = display(20.sp, FontWeight.Bold), color = Theme.ink)
        if (!checked) Text(if (spell) T("Tap the letters, or drag them into place.") else T("Tap the words, or drag them into place."), style = Type.footnote, color = Theme.inkSoft)
        CourseDirection { FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .onGloballyPositioned { sentenceArea = it.boundsInRoot() }
                .background(Theme.ink.copy(alpha = if (target == Spot.End) 0.08f else 0.04f), RoundedCornerShape(14.dp))
                .border(1.5.dp, if (target == Spot.End) Theme.accent else Theme.hair, RoundedCornerShape(14.dp))
                .padding(10.dp),
        ) {
            for (i in placed.toList()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // a word dropped on this one goes before it; the bar shows where
                    if (target == Spot.Before(i)) {
                        Box(Modifier.padding(end = 4.dp).width(4.dp).height(36.dp).background(Theme.accent, CircleShape))
                    }
                    chip(i, filled = true) {
                        if (!checked) {
                            placed.remove(i)
                            pool.add(i)
                        }
                    }
                }
            }
        } }
        // the letters joined into the word as it grows
        if (spell) Text(
            placed.joinToString("") { q.words[it] }.ifEmpty { " " }, style = display(32.sp, FontWeight.SemiBold), color = Theme.ink,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
        )
        CourseDirection { FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .onGloballyPositioned { poolArea = it.boundsInRoot() }
                .background(if (target == Spot.Pool) Theme.ink.copy(alpha = 0.06f) else Color.Transparent, RoundedCornerShape(14.dp)),
        ) {
            for (i in pool.toList()) {
                chip(i, filled = false) {
                    pool.remove(i)
                    placed.add(i)
                    Speaker.say(q.words[i], store.voice, onlyRecorded = true)
                }
            }
        } }
        if (!checked) {
            PrimaryButton(T("Check"), enabled = enabled && pool.isEmpty()) {
                checked = true
                val space = if (spell) "" else " "
                val sentence = q.words.joinToString(space)
                Speaker.say(sentence, store.voice)
                val said = placed.joinToString(space) { q.words[it] }
                // two Arabic tiles that differ only in their vowel marks say the same
                val same = Arabic.has(said) && (listOf(sentence) + q.alt).any { Answers.same(it, said) }
                judge(said == sentence || said in q.alt || same, sentence)
            }
        }
    }
}

/// Listening: which picture fits?
@Composable
fun FrameChoiceView(q: FrameQuestion, context: QuizContext, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    var chosen by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        q.play?.let { ReplayButton(it, context) }
        RichText(q.q, Modifier.courseBlock(), style = questionStyle, color = Theme.ink)
        Text(q.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
        TwoColumns(q.options.size) { i ->
            PictureOption(context.frame(q.options[i]), pictureState(chosen, i, q.a), enabled = enabled) {
                chosen = i
                judge(i == q.a, null)
            }
        }
    }
}

/// Two equal columns, as LazyVGrid with two flexible columns.
@Composable
fun TwoColumns(count: Int, spacing: Dp = 10.dp, item: @Composable (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        for (start in 0 until count step 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                for (i in start until start + 2) Box(Modifier.weight(1f)) { if (i < count) item(i) }
            }
        }
    }
}

/// A picture to tap as an answer.
enum class PictureState { Idle, Right, Wrong, Dim, Selected }

private fun pictureState(chosen: Int?, i: Int, right: Int): PictureState {
    if (chosen == null) return PictureState.Idle
    if (i == right) return PictureState.Right
    return if (i == chosen) PictureState.Wrong else PictureState.Dim
}

@Composable
fun PictureOption(pic: Pic?, state: PictureState = PictureState.Idle, aspect: Float = 4f / 3f, enabled: Boolean = true, modifier: Modifier = Modifier, action: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val stroke = when (state) {
        PictureState.Right -> Theme.good
        PictureState.Wrong -> Theme.bad
        PictureState.Selected -> Theme.accent
        else -> Theme.hair
    }
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .alpha(if (state == PictureState.Dim) 0.45f else 1f)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = action),
    ) {
        if (pic != null) PicView(pic, Modifier.matchParentSize()) else Box(Modifier.matchParentSize().background(Theme.ink.copy(alpha = 0.06f)))
        Box(Modifier.matchParentSize().border(if (state == PictureState.Idle || state == PictureState.Dim) 1.dp else 4.dp, stroke, shape))
        if (state == PictureState.Right || state == PictureState.Wrong) {
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(Color.White, CircleShape)) {
                Icon(
                    symbol(if (state == PictureState.Right) "checkmark.circle.fill" else "xmark.circle.fill"), null,
                    tint = if (state == PictureState.Right) Theme.good else Theme.bad, modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/// Hear a sentence and tap its picture.
@Composable
fun HearView(game: HearGame, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    var chosen by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { Speaker.say(game.say, store.voice) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(T("Listen and tap the picture"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
        PrimaryButton(T("Listen"), Modifier.widthIn(max = 220.dp), tone = Theme.sky, symbol = "speaker.wave.3.fill") {
            Speaker.say(game.say, store.voice)
        }
        if (chosen != null) {
            RichText(game.say, Modifier.courseBlock(), style = display(20.sp, FontWeight.Bold), color = Theme.ink)
            Text(game.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
        }
        TwoColumns(game.options.size) { i ->
            PictureOption(game.options[i], pictureState(chosen, i, game.a), aspect = 1f, enabled = enabled) {
                chosen = i
                judge(i == game.a, Markup.plain(game.say))
            }
        }
    }
}

/// Tap a word, then its picture.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchView(game: MatchGame, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    val scope = rememberCoroutineScope()
    val words = remember { game.pairs.indices.shuffled() }
    val pictures = remember { game.pairs.indices.shuffled() }
    var picked by remember { mutableStateOf<Int?>(null) }
    val matched = remember { mutableStateListOf<Int>() }
    var miss by remember { mutableStateOf<Int?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }

    fun tapPicture(i: Int) {
        val p = picked ?: return
        if (i in matched) return
        if (p == i) {
            matched.add(i)
            picked = null
            if (matched.size == game.pairs.size) judge(mistakes == 0, null)
        } else {
            mistakes += 1
            miss = i
            scope.launch {
                delay(600)
                if (miss == i) miss = null
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(T("Tap a word, then its picture"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
        CourseDirection { FlowRow(Modifier.courseBlock(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in words) {
                val done = i in matched
                Box(
                    Modifier
                        .alpha(if (done) 0.6f else 1f)
                        .clip(CircleShape)
                        .background(if (done) Theme.good.copy(alpha = 0.14f) else if (picked == i) Theme.tintSun else Theme.card)
                        .border(if (picked == i) 2.5.dp else 1.5.dp, if (picked == i) Theme.accent else Theme.hair, CircleShape)
                        .clickable(enabled = enabled && !done, role = Role.Button) {
                            picked = i
                            Speaker.say(game.pairs[i].text, store.voice)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    RichText(game.pairs[i].text, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
                }
            }
        } }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = maxOf(1, ((maxWidth + 10.dp) / (100.dp + 10.dp)).toInt())
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (start in pictures.indices step columns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (k in start until start + columns) {
                            Box(Modifier.weight(1f)) {
                                val i = pictures.getOrNull(k) ?: return@Box
                                val state = if (i in matched) PictureState.Right else if (miss == i) PictureState.Wrong else PictureState.Idle
                                PictureOption(game.pairs[i].pic, state, aspect = 1f, enabled = enabled) { tapPicture(i) }
                                if (i in matched) {
                                    RichText(
                                        game.pairs[i].text, style = Type.caption.copy(fontWeight = FontWeight.Bold), color = Theme.ink,
                                        modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                                            .background(Theme.card.copy(alpha = 0.9f), CircleShape)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/// Put each picture into its bin.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SortView(game: SortGame, enabled: Boolean, judge: (Boolean, String?) -> Unit) {
    val store = LocalCourseStore.current
    val scope = rememberCoroutineScope()
    val order = remember { game.items.indices.shuffled() }
    var step by remember { mutableIntStateOf(0) }
    val placed = remember { mutableStateMapOf<Int, Int>() }
    var mistakes by remember { mutableIntStateOf(0) }
    var wrongBin by remember { mutableStateOf<Int?>(null) }

    fun drop(b: Int) {
        if (step >= order.size) return
        val i = order[step]
        val item = game.items[i]
        if (item.bin == b) {
            Speaker.say(item.text, store.voice)
            placed[i] = b
            step += 1
            if (step == order.size) judge(mistakes == 0, null)
        } else {
            mistakes += 1
            wrongBin = b
            scope.launch {
                delay(500)
                if (wrongBin == b) wrongBin = null
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(T("Where does it go? Tap its group"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
        if (step < order.size) {
            val item = game.items[order[step]]
            key(step) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().card(padding = 10.dp, radius = 18.dp),
                ) {
                    Box(Modifier.size(110.dp).clip(RoundedCornerShape(14.dp))) { PicView(item.pic, Modifier.matchParentSize()) }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RichText(item.text, style = questionStyle, color = Theme.ink)
                        Text(item.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                        Text(T("{n} of {total}", mapOf("total" to order.size), n = step + 1), style = Type.caption, color = Theme.inkSoft)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            game.bins.forEachIndexed { b, bin ->
                val shape = RoundedCornerShape(14.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 110.dp)
                        .clip(shape)
                        .background(if (wrongBin == b) Theme.bad.copy(alpha = 0.14f) else Theme.card)
                        .border(1.5.dp, if (wrongBin == b) Theme.bad else Theme.hair, shape)
                        .clickable(enabled = enabled, role = Role.Button) { drop(b) }
                        .padding(8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        bin.g?.let { GenderMark(it.rawValue, size = 14.dp) }
                        RichText(bin.w, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = Theme.ink)
                    }
                    Text(bin.t(store.lang), style = Type.caption2, color = Theme.inkSoft, maxLines = 2, textAlign = TextAlign.Center)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (i in placed.filter { it.value == b }.keys.sorted()) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(6.dp))) { PicView(game.items[i].pic, Modifier.matchParentSize()) }
                        }
                    }
                }
            }
        }
    }
}
