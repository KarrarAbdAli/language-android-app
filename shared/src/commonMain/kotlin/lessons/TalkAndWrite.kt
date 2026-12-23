package com.karrarabdali.languages.lessons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.data.VoiceRecorder
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.*
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

// MARK: Speaking

/// A conversation with a partner. The partner speaks; the learner picks a reply, hears it, says it
/// aloud (and may record it to compare), then goes on. Only one voice speaks at a time.
/// The picture of the place stays pinned at the top. At a party (`lesson.guests`) the learner then
/// taps the guests on the picture to talk to each, and the stars count every turn of every talk.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeakingScreen(lesson: SpeakingLesson) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val scope = rememberCoroutineScope()
    var step by remember(lesson.id) { mutableStateOf(LessonStep.Talk) }
    val model = remember(lesson.id) { TalkModel(lesson.steps.size) }
    val recorder = remember(lesson.id) { VoiceRecorder() }
    var name by remember { mutableStateOf(Settings().getString("name", "")) }
    var translations by remember(lesson.id) { mutableStateOf(true) }
    // Hard mode shows the answers only in English: the learner must know the Polish.
    var hard by rememberStored("talk.hard", false)
    // Arabic says "you" differently to a man and to a woman, and some answers end differently: the learner says once
    // which forms are theirs. Asked only in a talk that has both.
    var woman by rememberStored("talk.woman", false)
    val twoForms = remember(lesson.id) { lesson.hasTwoForms }
    val bottom = rememberViewAnchor()
    val bubbles = remember(lesson.id) { mutableMapOf<Int, ViewAnchor>() }

    // The talk going on: the partner's, or the guest's the learner picked.
    val current = lesson.talk(model.guest)

    val ops = remember(lesson.id) { TalkActions(lesson, model, recorder, progress, scope) }
    ops.voice = store.voice
    ops.lang = store.lang
    ops.woman = woman

    DisposableEffect(lesson.id) { onDispose { ops.quiet() } }
    // the newest line and what to do next stay in view; once more after the content has grown
    LaunchedEffect(model.said.size, model.phase, model.why) {
        delay(60)
        bottom.toEnd()
        delay(350)
        bottom.toEnd()
    }
    // While the whole talk plays again, keep the line being said in view.
    LaunchedEffect(model.speaking) {
        val i = model.speaking
        if (model.phase == TalkModel.Phase.Finished && i != null) bubbles[i]?.reveal()
    }

    fun begin() {
        if (lesson.askName == true) Settings().putString("name", name.trim())
        translations = !hard
        ops.start(hard)
    }

    PinnedPictureLayout(
        maxShare = 0.3f,
        scrollKey = step,
        picture = {
            val guests = lesson.guests
            if (model.phase == TalkModel.Phase.Party && guests != null) {
                PartyPicture(lesson.img, guests, model.met, ops::meet)
            } else {
                PaintingView(lesson.img, current.focus, Modifier.fillMaxSize())
            }
        },
        bar = {
            StepBar(
                listOf(LessonStep.Talk, LessonStep.Words), step, { step = it; ops.quiet() },
                label = { if (it == LessonStep.Words) T("Phrases") else it.title },
                done = { it == LessonStep.Talk && progress.lessonDone(lesson.id) },
            )
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScriptChips()
            if (step == LessonStep.Words) {
                GlossList(lesson.phrases)
                return@Column
            }
            Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                IntroNote(lesson.task(store.lang))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val guests = lesson.guests
                    if (model.phase == TalkModel.Phase.Party && guests != null) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(T("Who do you want to talk to?"), style = Type.headline, color = Theme.ink)
                            Text(T("{n} of {total} met", mapOf("n" to model.met.size, "total" to guests.size)), style = Type.subheadline, color = Theme.inkSoft)
                        }
                    } else {
                        Icon(symbol("person.crop.circle.fill"), null, tint = Theme.violet, modifier = Modifier.size(38.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(current.partner.name, style = Type.headline, color = Theme.ink)
                            Text(current.partner.role(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                        }
                    }
                    if (model.phase != TalkModel.Phase.Setup) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(Theme.card).border(1.dp, Theme.hair, CircleShape)
                                .tappable(label = T("Start again")) { ops.quiet(); model.reset() },
                        ) {
                            Icon(symbol("arrow.counterclockwise"), null, tint = Theme.ink, modifier = Modifier.size(17.dp))
                        }
                    }
                    TranslationToggle(translations) { translations = it }
                }
                if (model.phase == TalkModel.Phase.Setup) {
                    // Before the talk: the name (when the partner asks for it), the level, and Start.
                    val needsName = lesson.askName == true
                    val noName = name.isBlank()
                    Column(Modifier.fillMaxWidth().card(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (needsName) {
                            Text(T("What's your name?"), style = Type.headline, color = Theme.ink)
                            AnswerField(name, { name = it }, T("Your first name"), ofCourse = false, onDone = { if (!noName) begin() })
                        }
                        if (twoForms) {
                            Text(T("sp.youAre"), style = Type.headline, color = Theme.ink)
                            SegmentBar(T("sp.youAre"), listOf(false, true), woman, { woman = it }) { if (it) T("sp.woman") else T("sp.man") }
                        }
                        Text(T("Level"), style = Type.headline, color = Theme.ink)
                        SegmentBar(T("Level"), listOf(false, true), hard, { hard = it }) { if (it) T("Hard") else T("Easy") }
                        Text(
                            if (hard) T("Hard: you only see the English. Choose what you would say in {lang}.") else T("Easy: you see the answers in {lang} and English."),
                            style = Type.subheadline, color = Theme.inkSoft,
                        )
                        PrimaryButton(T("Start the conversation"), enabled = !(needsName && noName), symbol = "mic.fill") { begin() }
                    }
                }
                if (model.guest != null && model.phase in listOf(TalkModel.Phase.Partner, TalkModel.Phase.Choosing, TalkModel.Phase.YourTurn)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.tappable { ops.toParty() }.padding(vertical = 4.dp),
                    ) {
                        Icon(symbol("chevron.left"), null, tint = Theme.ink, modifier = Modifier.size(16.dp))
                        Text(T("Back to the party"), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    }
                }
                model.said.forEachIndexed { i, turn ->
                    val anchor = bubbles.getOrPut(i) { ViewAnchor() }
                    Box(Modifier.viewAnchor(anchor)) {
                        ChatBubble(
                            turn.text, if (translations) Learner.fill(turn.t(store.lang)) else null, turn.mine,
                            if (turn.mine) T("You") else current.partner.name, speaking = model.speaking == i, rom = turn.rom?.let(Learner::fill),
                        ) { ops.replay(i) }
                    }
                }
                when (model.phase) {
                    TalkModel.Phase.Partner -> StatusLine(T("{name} is speaking…", mapOf("name" to current.partner.name)), "ellipsis.bubble.fill")
                    TalkModel.Phase.Choosing -> {
                        // a reply that is wrong only in its ending can only be told by its marks
                        val replies = lesson.talk(model.guest).steps[model.step].options
                        MarksWhenAlike(replies.map { it.text(woman) }, always = replies.any { it.form == true }) { Choices(lesson, model, translations, woman, ops::pick) }
                    }
                    TalkModel.Phase.YourTurn -> {
                        val turn = model.said.lastOrNull()
                        if (turn != null && turn.mine) {
                            YourTurnCard(
                                turn.text, turn.rom?.let(Learner::fill), model.heardMine, recorder, last = model.step + 1 >= current.steps.size, tone = lesson.level.tone,
                                hear = { ops.sayMine(turn.text) }, next = ops::goOn,
                            )
                        }
                    }
                    TalkModel.Phase.TalkOver -> Box(Modifier.padding(top = 4.dp)) {
                        PrimaryButton(if (model.guest == null) T("Talk to the guests") else T("Back to the party"), symbol = "arrow.right") { ops.toParty() }
                    }
                    TalkModel.Phase.Party -> lesson.guests?.let { GuestList(it, model.met, ops::meet) }
                    TalkModel.Phase.Finished -> {
                        val party = lesson.guests != null
                        ResultCard(
                            model.stars,
                            if (party) T("You talked to everyone at the party!") else T("Nice talk!"),
                            T("You chose the right answer first time in {n} of {total} turns.", mapOf("total" to model.doneTotal), n = model.doneClean),
                        ) {
                            Column(Modifier.widthIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!party) SecondaryButton(T("Hear the whole talk"), symbol = "play.fill") { ops.replayAll() }
                                PrimaryButton(
                                    if (model.hard) T("Talk again") else T("Try the hard mode"),
                                    symbol = if (model.hard) "arrow.counterclockwise" else "flame.fill",
                                ) {
                                    hard = true
                                    translations = false
                                    ops.start(true)
                                }
                            }
                        }
                    }
                    TalkModel.Phase.Setup -> {}
                }
                Spacer(Modifier.height(1.dp).viewAnchor(bottom))
            }
        }
    }
}

/// The answers of a step: in the course language (with their meaning), or in hard mode only in English.
@Composable
private fun Choices(lesson: SpeakingLesson, model: TalkModel, translations: Boolean, woman: Boolean, pick: (Int) -> Unit) {
    val store = LocalCourseStore.current
    val current = lesson.talk(model.guest)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (model.hard) T("What do you say in {lang}?") else T("Choose your answer."),
            style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft, modifier = Modifier.padding(top = 4.dp),
        )
        for (o in model.order) {
            val reply = current.steps[model.step].options[o]
            val wrong = o in model.wrong
            OptionButton(if (wrong) OptionState.Wrong else OptionState.Idle, enabled = !wrong, action = { pick(o) }) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (model.hard) {
                        Text(Learner.fill(reply.t(store.lang)))
                    } else {
                        RichText(reply.text(woman), Modifier.courseBlock(), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
                        Rom(reply.rom(woman)?.let(Learner::fill))
                        if (translations) Text(Learner.fill(reply.t(store.lang)), style = Type.footnote, color = Theme.inkSoft)
                    }
                }
            }
        }
        model.why?.let { why ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(Theme.tintSun, RoundedCornerShape(14.dp)).padding(12.dp),
            ) {
                Icon(symbol("lightbulb.fill"), null, tint = Theme.sun, modifier = Modifier.size(18.dp))
                AllMarks { RichText(why, style = Type.subheadline, color = Theme.ink) }
            }
        }
    }
}

/// What the speaking screen does: the partner's lines, the learner's picks, the replays. Kept in one
/// place, as the iOS SpeakingScreen's private functions.
class TalkActions(
    private val lesson: SpeakingLesson,
    private val model: TalkModel,
    private val recorder: VoiceRecorder,
    private val progress: com.karrarabdali.languages.data.ProgressStore,
    private val scope: CoroutineScope,
) {
    var voice = "pl-PL"
    var lang = "en"
    /// The learner is a woman: the lines that change take their second form.
    var woman = false
    private val current: SpeakingLesson.Talk get() = lesson.talk(model.guest)

    fun quiet() {
        model.run += 1
        model.speaking = null
        Speaker.stop()
        recorder.reset()
    }

    fun start(hard: Boolean) {
        quiet()
        model.reset()
        model.hard = hard
        model.newTalk(lesson.steps.size)
        partnerSays(0)
    }

    /// At a party: talk to guest `i`.
    fun meet(i: Int) {
        quiet()
        model.guest = i
        model.newTalk(current.steps.size)
        partnerSays(0)
    }

    /// At a party: back to the picture, to pick whom to talk to next. A talk left before its end
    /// does not count.
    fun toParty() {
        quiet()
        model.newTalk(0)
        model.phase = TalkModel.Phase.Party
    }

    /// The partner says step `i` (or the last line). The answers show once the partner has finished.
    private fun partnerSays(i: Int) {
        val talk = current
        val step = talk.steps.getOrNull(i)
        val say = step?.say(woman) ?: talk.end.say(woman)
        model.said.add(TalkModel.Turn(say, step?.t ?: talk.end.t, false, if (step != null) step.rom(woman) else talk.end.rom(woman)))
        model.phase = TalkModel.Phase.Partner
        val run = model.run
        val index = model.said.size - 1
        scope.launch {
            delay(250)
            if (run != model.run) return@launch
            model.speaking = index
            Speaker.speak(say, voice, talk.partner.pitch, talk.partner.cast)
            if (run != model.run) return@launch
            model.speaking = null
            if (i < talk.steps.size) {
                // hard mode shows only the English: a reply wrong only in its form would read like a right one
                model.order = talk.steps[i].options.indices.filter { !(model.hard && talk.steps[i].options[it].form == true) }.shuffled()
                model.phase = TalkModel.Phase.Choosing
            } else {
                model.finishTalk()
                val guests = lesson.guests
                if (guests != null && model.met.size < guests.size) {
                    model.phase = TalkModel.Phase.TalkOver
                } else {
                    model.phase = TalkModel.Phase.Finished
                    progress.finishLesson(lesson.id, model.stars)
                }
            }
        }
    }

    fun pick(o: Int) {
        if (model.phase != TalkModel.Phase.Choosing) return
        val reply = current.steps[model.step].options[o]
        if (reply.ok == true) {
            model.said.add(TalkModel.Turn(reply.text(woman), reply.t, true, reply.rom(woman)))
            model.why = null
            model.wrong.clear()
            model.missedThisStep = false
            model.heardMine = false
            model.phase = TalkModel.Phase.YourTurn
            recorder.reset()
            sayMine(reply.text(woman))
        } else {
            if (!model.missedThisStep) model.mistakes += 1
            model.missedThisStep = true
            model.wrong.add(o)
            model.why = reply.why?.invoke(lang) ?: T("Try another answer.")
        }
    }

    /// The voice says the learner's answer in full; then it is their turn.
    fun sayMine(text: String) {
        val run = model.run
        recorder.stopPlaying()
        model.speaking = model.said.size - 1
        scope.launch {
            Speaker.speak(text, voice)
            if (run != model.run) return@launch
            model.speaking = null
            model.heardMine = true
        }
    }

    /// After the learner's turn: the partner goes on.
    fun goOn() {
        quiet()
        model.step += 1
        partnerSays(model.step)
    }

    /// Says the whole talk again, line after line, each in the voice of whoever said it.
    fun replayAll() {
        quiet()
        val run = model.run
        val lines = model.said.toList()
        scope.launch {
            for ((i, turn) in lines.withIndex()) {
                if (run != model.run) return@launch
                model.speaking = i
                Speaker.speak(turn.text, voice, if (turn.mine) 1.0 else current.partner.pitch, if (turn.mine) null else current.partner.cast)
                if (run != model.run) return@launch
                delay(350)
            }
            if (run == model.run) model.speaking = null
        }
    }

    /// Says a line of the conversation again, in the voice of whoever said it.
    fun replay(i: Int) {
        if (model.phase == TalkModel.Phase.Partner || i >= model.said.size) return
        val turn = model.said[i]
        recorder.stopPlaying()
        val run = model.run
        model.speaking = i
        scope.launch {
            Speaker.speak(turn.text, voice, if (turn.mine) 1.0 else current.partner.pitch, if (turn.mine) null else current.partner.cast)
            if (run == model.run && model.speaking == i) model.speaking = null
        }
    }
}

class TalkModel(steps: Int) {
    /// `rom`: the line in Latin letters, in an Arabic course.
    data class Turn(val text: String, val t: Localized, val mine: Boolean, val rom: String? = null)

    enum class Phase {
        /// Before the start.
        Setup,
        /// The partner is speaking; the answers wait.
        Partner,
        /// The learner picks an answer.
        Choosing,
        /// The learner's answer was said; now they say it themselves.
        YourTurn,
        /// At a party: a talk is over, and there are guests left to talk to.
        TalkOver,
        /// At a party: the learner picks whom to talk to on the picture.
        Party,
        Finished,
    }

    /// The steps of the talk going on.
    var steps by mutableIntStateOf(steps)
        private set
    var phase by mutableStateOf(Phase.Setup)
    /// At a party: the guest being talked to (`null`: the partner) and the guests already met.
    var guest by mutableStateOf<Int?>(null)
    val met = mutableStateListOf<Int>()
    /// The turns of the finished talks, and how many of them were right first time.
    var doneTotal by mutableIntStateOf(0)
    var doneClean by mutableIntStateOf(0)
    /// This talk is in hard mode: answers in English only.
    var hard by mutableStateOf(false)
    /// The answers of this step in the order shown (shuffled, so the right one is not always first).
    var order by mutableStateOf<List<Int>>(emptyList())
    val said = mutableStateListOf<Turn>()
    var step by mutableIntStateOf(0)
    val wrong = mutableStateListOf<Int>()
    var missedThisStep = false
    var why by mutableStateOf<String?>(null)
    var mistakes by mutableIntStateOf(0)
    /// The voice has said the learner's answer once.
    var heardMine by mutableStateOf(false)
    /// The bubble being said now.
    var speaking by mutableStateOf<Int?>(null)
    /// Goes up whenever voices stop, so a line that is late cannot start over a newer one.
    var run = 0

    /// Turns of this talk answered right the first time.
    val clean: Int get() = max(steps - mistakes, 0)

    /// Stars as on the website, over every finished talk: all turns clean 3, at least 70 % 2, at least 35 % 1.
    val stars: Int
        get() {
            val total = doneTotal.toDouble()
            if (doneClean >= doneTotal) return 3
            if (doneClean >= ceil(total * 0.7)) return 2
            if (doneClean >= ceil(total * 0.35)) return 1
            return 0
        }

    /// A talk has ended: count its turns, and the guest as met.
    fun finishTalk() {
        doneTotal += steps
        doneClean += clean
        guest?.let { if (it !in met) met.add(it) }
    }

    /// Back to the start of the lesson.
    fun reset() {
        phase = Phase.Setup
        guest = null
        met.clear()
        doneTotal = 0
        doneClean = 0
        newTalk(steps)
    }

    /// A new talk of `steps` turns, with nothing said yet.
    fun newTalk(steps: Int) {
        this.steps = steps
        said.clear()
        step = 0
        wrong.clear()
        missedThisStep = false
        why = null
        mistakes = 0
        heardMine = false
        speaking = null
        order = emptyList()
    }
}

/// A party picture with a numbered pin on each guest: tap one to talk to them. It fills its frame
/// like `PaintingView` with no focus, so the pins sit on the guests.
@Composable
fun PartyPicture(path: String, guests: List<Guest>, met: List<Int>, pick: (Int) -> Unit) {
    val store = LocalCourseStore.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val frameW = constraints.maxWidth.toFloat()
        val frameH = constraints.maxHeight.toFloat()
        LoadedImage(store.asset(path), Modifier.fillMaxSize()) { image ->
            val fill = max(frameW / image.width, frameH / image.height)
            val w = image.width * fill
            val h = image.height * fill
            val ox = (frameW - w) / 2
            val oy = (frameH - h) / 2
            // the picture fills the frame, centred, as on iOS; Crop scales it the same way
            Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            // the pins are placed from the frame's top-left corner
            Box(Modifier.matchParentSize()) {
                guests.forEachIndexed { i, guest ->
                    val x = ox + (guest.focus.x / 100 * w).toFloat()
                    val y = oy + (guest.focus.y / 100 * h).toFloat()
                    val half = with(density) { 22.dp.toPx() }
                    Box(Modifier.offset { IntOffset((x - half).roundToInt(), (y - half).roundToInt()) }) {
                        PartyPin(i + 1, guest.partner.name, i in met) { pick(i) }
                    }
                }
            }
        }
    }
}

/// A guest's pin on the party picture: their number, or a tick once the learner has talked to them.
@Composable
fun PartyPin(number: Int, name: String, met: Boolean, tap: () -> Unit) {
    val label = if (met) T("You talked to {name}", mapOf("name" to name)) else T("Talk to {name}", mapOf("name" to name))
    Box(Modifier.size(44.dp).clip(CircleShape).tappable(label = label, onClick = tap), contentAlignment = Alignment.Center) {
        GuestMark(number, met, 32.dp)
    }
}

@Composable
private fun GuestMark(number: Int, met: Boolean, size: androidx.compose.ui.unit.Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .shadow(4.dp, CircleShape)
            .background(if (met) Theme.good else Theme.sun, CircleShape)
            .border(2.5.dp, if (met) Theme.good else Color.Black.copy(alpha = 0.8f), CircleShape),
    ) {
        if (met) Icon(symbol("checkmark"), null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
        else Text("$number", fontSize = (size.value * 0.47f).sp, fontWeight = FontWeight.Black, color = Color.Black.copy(alpha = 0.85f))
    }
}

/// The guests at a party as a list, numbered like their pins on the picture.
@Composable
fun GuestList(guests: List<Guest>, met: List<Int>, pick: (Int) -> Unit) {
    val store = LocalCourseStore.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        guests.forEachIndexed { i, guest ->
            val done = i in met
            val shape = RoundedCornerShape(16.dp)
            val label = (if (done) T("You talked to {name}", mapOf("name" to guest.partner.name)) else T("Talk to {name}", mapOf("name" to guest.partner.name))) +
                ", " + guest.partner.role(store.lang)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().clip(shape).background(Theme.card).border(1.5.dp, Theme.hair, shape)
                    .tappable(label = label) { pick(i) }.padding(12.dp),
            ) {
                GuestMark(i + 1, done, 30.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(guest.partner.name, style = Type.headline, color = if (done) Theme.inkSoft else Theme.ink)
                    Text(guest.partner.role(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                }
                Icon(symbol("chevron.right"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/// A small line that says what is happening: who is speaking, what comes next.
@Composable
fun StatusLine(text: String, symbol: String) {
    val pulse = rememberInfiniteTransition()
    val alpha by pulse.animateFloat(1f, 0.35f, infiniteRepeatable(tween(700), RepeatMode.Reverse))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 6.dp),
    ) {
        Icon(symbol(symbol), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp).alpha(alpha))
        Text(text, style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
    }
}

/// After the learner picks an answer: hear it, say it aloud, record it to compare, then go on.
@Composable
fun YourTurnCard(
    text: String,
    /// The same in Latin letters, in an Arabic course.
    rom: String?,
    /// The voice has said it once.
    heard: Boolean,
    recorder: VoiceRecorder,
    last: Boolean,
    tone: Color,
    hear: () -> Unit,
    next: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().card(padding = 16.dp, radius = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedContent(heard, transitionSpec = { fadeIn() togetherWith fadeOut() }) { h ->
                Icon(symbol(if (h) "mic.fill" else "ear.fill"), null, tint = tone, modifier = Modifier.size(20.dp))
            }
            Text(if (heard) T("Your turn: say it aloud") else T("Listen to your answer…"), style = Type.headline, color = Theme.ink)
        }
        Column {
            RichText(text, Modifier.courseBlock(), style = display(21.sp), color = Theme.ink)
            Rom(rom, size = 15.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(T("Hear it"), Modifier.weight(1f), symbol = "speaker.wave.2.fill", onClick = hear)
            Box(Modifier.weight(1f)) { RecordButton(recorder) }
        }
        Text(
            if (recorder.state == VoiceRecorder.State.Denied) T("The microphone is off for Langjoy. Turn it on in Settings to record, or just say it aloud.")
            else T("Record yourself and compare. The recording stays on this device."),
            style = Type.footnote, color = Theme.inkSoft,
        )
        Box(Modifier.padding(top = 2.dp)) {
            PrimaryButton(if (last) T("Finish") else T("Continue"), symbol = "arrow.right", onClick = next)
        }
    }
}

/// Record, stop, and play the recording back.
@Composable
fun RecordButton(recorder: VoiceRecorder) {
    val state = recorder.state
    val title = when (state) {
        VoiceRecorder.State.Recording -> T("Stop")
        VoiceRecorder.State.Recorded -> if (recorder.playing) T("Playing…") else T("Play my voice")
        else -> T("Record")
    }
    val icon = when (state) {
        VoiceRecorder.State.Recording -> "stop.circle.fill"
        VoiceRecorder.State.Recorded -> "play.circle.fill"
        else -> "mic.circle.fill"
    }
    val pulse = rememberInfiniteTransition()
    val alpha by pulse.animateFloat(1f, 0.45f, infiniteRepeatable(tween(600), RepeatMode.Reverse))
    val busy = state == VoiceRecorder.State.Recording || recorder.playing
    Box {
        Box(Modifier.alpha(if (busy) alpha else 1f)) {
            SecondaryButton(title, enabled = state != VoiceRecorder.State.Denied, symbol = icon) {
                when (state) {
                    VoiceRecorder.State.Recording -> recorder.finish()
                    VoiceRecorder.State.Recorded -> recorder.playMine()
                    else -> recorder.record()
                }
            }
        }
        if (state == VoiceRecorder.State.Recorded) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(26.dp).clip(CircleShape)
                    .background(Theme.bad).tappable(label = T("Record again")) { recorder.record() },
            ) {
                Icon(symbol("arrow.counterclockwise"), null, tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
fun ChatBubble(text: String, meaning: String?, mine: Boolean, name: String, speaking: Boolean = false, rom: String? = null, tap: () -> Unit) {
    val shape = bubbleShape(mine)
    val hint = T("Says it again")
    Column(
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxWidth().padding(start = if (mine) 44.dp else 0.dp, end = if (mine) 0.dp else 44.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(name, style = Type.caption, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
            if (speaking) {
                val pulse = rememberInfiniteTransition()
                val alpha by pulse.animateFloat(1f, 0.3f, infiniteRepeatable(tween(500), RepeatMode.Reverse))
                Icon(symbol("speaker.wave.2.fill"), null, tint = Theme.accent, modifier = Modifier.size(13.dp).alpha(alpha))
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(shape)
                .background(if (mine) Theme.accent else Theme.card)
                .then(if (mine) Modifier else Modifier.border(1.dp, Theme.hair, shape))
                .tappable(label = hint, onClick = tap)
                .padding(12.dp),
        ) {
            RichText(text, style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium), color = if (mine) Color.White else Theme.ink)
            Rom(rom, color = if (mine) Color.White.copy(alpha = 0.85f) else Theme.inkSoft)
            meaning?.let { RichText(it, style = Type.footnote, color = if (mine) Color.White.copy(alpha = 0.85f) else Theme.inkSoft) }
        }
    }
}

// MARK: Writing

/// Small tasks first, then the learner writes a short text and checks it against a list and a model.
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WritingScreen(lesson: WritingLesson) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val focus = LocalFocusManager.current
    val settings = remember { Settings() }
    var step by remember(lesson.id) { mutableStateOf(if (lesson.tasks.isEmpty()) LessonStep.Write else LessonStep.Tasks) }
    val quiz = remember(lesson.id) { QuizModel(lesson.tasks) }
    var text by remember(lesson.id) { mutableStateOf(settings.getString("draft.${lesson.id}", "")) }
    val ticked = remember(lesson.id) {
        mutableStateListOf<Int>().apply { addAll(settings.getString("checks.${lesson.id}", "").split(",").mapNotNull { it.toIntOrNull() }) }
    }
    var colours by remember { mutableStateOf(TextColours()) }
    var writing by remember { mutableStateOf(false) }

    fun setText(new: String) {
        text = new
        settings.putString("draft.${lesson.id}", new)
    }
    fun tick(i: Int) {
        if (i in ticked) ticked.remove(i) else ticked.add(i)
        settings.putString("checks.${lesson.id}", ticked.sorted().joinToString(","))
    }

    // Words as the website counts them: runs of letters.
    val wordCount = TextToken.split(text).count { it.hasLetters }
    // The website takes a text of at least half the aim; the full aim turns the count green.
    val enough = wordCount * 2 >= lesson.minWords

    LaunchedEffect(Unit) { colours = store.textColours() }
    DisposableEffect(lesson.id) { onDispose { Speaker.stop() } }

    PinnedPictureLayout(
        maxShare = if (writing) 0.16f else 0.3f,
        scrollKey = step,
        picture = { PaintingView(lesson.img, modifier = Modifier.fillMaxSize()) },
        bar = {
            StepBar(
                (if (lesson.tasks.isEmpty()) emptyList() else listOf(LessonStep.Tasks)) + listOf(LessonStep.Write, LessonStep.Model),
                step, { step = it }, label = { it.title },
                done = { (it == LessonStep.Tasks && quiz.finished) || (it == LessonStep.Write && progress.lessonDone(lesson.id)) },
            )
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ScriptChips()
            when (step) {
                LessonStep.Write -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(lesson.prompt(store.lang), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    if (lesson.bank.isNotEmpty()) {
                        Text(T("Tap a word to add it"), style = Type.caption, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (word in lesson.bank) {
                                val shape = RoundedCornerShape(10.dp)
                                Column(
                                    Modifier.clip(shape).background(Theme.card).border(1.dp, Theme.hair, shape)
                                        .tappable {
                                            val plain = Markup.plain(word.w)
                                            setText(text + (if (text.isEmpty() || text.endsWith(" ") || text.endsWith("\n")) "" else " ") + plain + " ")
                                            Speaker.say(plain, store.voice)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    RichText(word.w, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
                                    Rom(word.rom, size = 12.sp)
                                    Text(word.t(store.lang), style = Type.caption2, color = Theme.inkSoft)
                                }
                            }
                        }
                    }
                    val shape = RoundedCornerShape(16.dp)
                    val countLabel = T("{n} of {total} words", mapOf("total" to lesson.minWords), n = wordCount)
                    Box(
                        Modifier.fillMaxWidth().clip(shape).background(Theme.card)
                            .border(1.5.dp, if (writing) Theme.accent else Theme.hair, shape),
                    ) {
                        if (text.isEmpty()) {
                            Text(lesson.placeholder(store.lang), fontSize = 18.sp, color = Theme.inkSoft.copy(alpha = 0.7f), modifier = Modifier.courseBlock().padding(horizontal = 14.dp, vertical = 14.dp))
                        }
                        BasicTextField(
                            text, ::setText,
                            textStyle = courseField(TextStyle(fontSize = 18.sp, color = Theme.ink)),
                            cursorBrush = SolidColor(Theme.accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp).onFocusChanged { writing = it.isFocused }
                                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 36.dp),
                        )
                        Text(
                            T("{n} / {total} words", mapOf("total" to lesson.minWords), n = wordCount),
                            style = Type.footnote, fontWeight = FontWeight.SemiBold,
                            color = if (wordCount >= lesson.minWords) Theme.good else Theme.inkSoft,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).semantics { contentDescription = countLabel },
                        )
                    }
                    LetterRow { setText(text + it) }
                    if (text.isNotBlank()) {
                        Column(Modifier.fillMaxWidth().card(padding = 14.dp, radius = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(T("Your words in colour").uppercase(), style = Type.caption, fontWeight = FontWeight.Bold, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                                SecondaryButton(T("Read mine"), Modifier.width(IntrinsicSize.Max), symbol = "speaker.wave.2.fill") { Speaker.say(text, store.voice) }
                            }
                            ColouredText(text, colours, style = TextStyle(fontSize = 18.sp), color = Theme.ink, modifier = Modifier.fillMaxWidth())
                            ColourKey(text, colours)
                        }
                    }
                    BlockTitle(T("Check your text"), "checklist")
                    lesson.check.forEachIndexed { i, point ->
                        val on = i in ticked
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().tappable { tick(i) }.padding(vertical = 2.dp),
                        ) {
                            Icon(symbol(if (on) "checkmark.square.fill" else "square"), null, tint = if (on) Theme.good else Theme.inkSoft, modifier = Modifier.size(24.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(point.t(store.lang), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                                // an Arabic example stands apart from the English, a little larger
                                RichText(point.ex, style = if (Arabic.runsRight(Markup.plain(point.ex))) TextStyle(fontSize = 17.sp) else Type.subheadline, color = Theme.inkSoft)
                            }
                        }
                    }
                    PrimaryButton(T("I'm done"), enabled = enough) {
                        focus.clearFocus()
                        val n = ticked.size
                        progress.finishLesson(lesson.id, if (n == lesson.check.size) 3 else if (n * 2 >= lesson.check.size) 2 else 1)
                        step = LessonStep.Model
                    }
                    if (!enough) {
                        Text(
                            T("Write at least {n} words to finish. Aim for {aim}.", mapOf("aim" to lesson.minWords), n = (lesson.minWords + 1) / 2),
                            style = Type.footnote, color = Theme.inkSoft,
                        )
                    }
                }
                LessonStep.Model -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(T("A model answer. Compare it with yours."), style = Type.subheadline, color = Theme.inkSoft)
                    for (line in lesson.model) {
                        Row(Modifier.fillMaxWidth().card(padding = 12.dp, radius = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                RichText(line.text, Modifier.courseBlock(), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium), color = Theme.ink)
                                Text(line.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                            }
                            SpeakButton(line.text, size = 32.dp)
                        }
                    }
                    if (text.isNotEmpty()) {
                        BlockTitle(T("Your text"), "pencil")
                        ColouredText(text, colours, style = TextStyle(fontSize = 17.sp), color = Theme.ink, modifier = Modifier.fillMaxWidth().card(padding = 14.dp, radius = 14.dp))
                    }
                }
                else -> {
                    IntroNote(lesson.intro(store.lang))
                    QuizView(quiz, tone = lesson.level.tone)
                    if (quiz.finished) PrimaryButton(T("Now write your text")) { step = LessonStep.Write }
                }
            }
        }
    }
}
