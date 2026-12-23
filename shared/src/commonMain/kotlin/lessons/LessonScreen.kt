package com.karrarabdali.languages.lessons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.ReadAlong
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.*
import com.karrarabdali.languages.screens.LessonLink
import com.karrarabdali.languages.screens.ScreenBar
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/// Loads a lesson and shows it with the screen for its kind.
@Composable
fun LessonScreen(link: LessonLink) {
    val store = LocalCourseStore.current
    DisposableEffect(link.id) { onDispose { LinePlayer.stop() } }
    Column(Modifier.fillMaxSize()) {
        ScreenBar(link.title)
        Box(Modifier.weight(1f)) {
            AsyncContent(link.id, load = { store.lesson(link.id) }) { lesson ->
                CourseScript(lesson.level, real = lesson !is GrammarLesson) { when (lesson) {
                    is ListeningLesson -> ListeningScreen(lesson)
                    is ReadingLesson -> ReadingScreen(lesson)
                    is SpeakingLesson -> SpeakingScreen(lesson)
                    is WritingLesson -> WritingScreen(lesson)
                    is GrammarLesson -> GrammarScreen(lesson)
                } }
            }
        }
    }
}

/// The parts of a lesson, shown in the bar under its picture.
enum class LessonStep(val rawValue: String) {
    Story("Story"), Text("Text"), Talk("Talk"), Write("Write"), Learn("Learn"), Lab("Try it"),
    Questions("Questions"), Tasks("Tasks"), Practice("Practice"), Dictation("Dictation"), Words("Words"), Model("Model");

    /// The name in the base language.
    val title: String get() = T(rawValue)
}

/// A list of words and phrases with their meaning; tap to hear.
@Composable
fun GlossList(words: List<Gloss>) = AllMarks {
    val store = LocalCourseStore.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (word in words) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().card(padding = 12.dp, radius = 14.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    RichText(word.w, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
                    Rom(word.rom)
                    Text(word.t(store.lang), style = Type.subheadline, color = Theme.inkSoft)
                }
                SpeakButton(word.w, size = 34.dp)
            }
        }
    }
}

/// Shows or hides the translations of a text, named by the base language: "Show Ukrainian".
@Composable
fun TranslationToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Theme.card)
            .border(1.dp, Theme.hair, CircleShape)
            .tappable { onChange(!on) }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Icon(symbol(if (on) "eye.slash" else "eye"), null, tint = Theme.ink, modifier = Modifier.size(16.dp))
        Text(if (on) T("Hide English") else T("Show English"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, maxLines = 1)
    }
}

// MARK: Listening

/// A story in pictures, laid out like the website's listening page: the picture of the part being
/// heard at the top, then the player, the part buttons (1 2 3 4) and a box with the text of that part.
/// The box changes with the part, so nothing scrolls by itself. Play goes on from any tapped word.
@Composable
fun ListeningScreen(lesson: ListeningLesson) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var step by remember(lesson.id) { mutableStateOf(LessonStep.Story) }
    var frame by remember(lesson.id) { mutableIntStateOf(0) }
    var textModeRaw by rememberStored(TextMode.key, TextMode.Course.rawValue)
    val textMode = TextMode.from(textModeRaw)
    var marked by remember(lesson.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    val quiz = remember(lesson.id) { QuizModel(lesson.questions) }
    val player = remember(lesson.id) { ReadAlong() }
    val lines = lesson.lines
    val context = QuizContext(lines, lesson.frames, lesson.img, lesson.voices, lesson.cast)
    val steps = listOf(LessonStep.Story, LessonStep.Questions) + (if (lesson.dictation.isEmpty()) emptyList() else listOf(LessonStep.Dictation)) + LessonStep.Words
    val cast = rememberCast(lines.map { it.who })

    fun firstLine(f: Int): Int = lesson.frames.take(f).sumOf { it.lines.size }
    fun frameOf(line: Int): Int {
        var count = 0
        for ((f, fr) in lesson.frames.withIndex()) {
            count += fr.lines.size
            if (line < count) return f
        }
        return 0
    }
    // Shows the part a line belongs to.
    fun follow(line: Int) {
        val f = frameOf(line)
        if (f != frame) frame = f
    }
    // A question that replays lines shows the picture those lines belong to.
    fun showQuestionFrame() {
        val play = when (val q = quiz.current) {
            is ChoiceQuestion -> q.play
            is TrueFalseQuestion -> q.play
            is FrameQuestion -> q.play
            else -> null
        }
        play?.firstOrNull()?.let { frame = frameOf(it) }
    }
    // A part button: show that part and put the player at its first line. A playing story goes on
    // from there; a paused one waits for Play.
    fun showFrame(f: Int) {
        marked = null
        frame = f
        player.seek(firstLine(f))
    }
    fun choose(s: LessonStep) {
        step = s
        player.stop()
        LinePlayer.stop()
        if (s == LessonStep.Questions) showQuestionFrame()
    }

    LaunchedEffect(lesson.id) {
        player.load(lines.map { ReadAlong.Track(Speaker.spoken(it.text), pitch = lesson.voices[it.who] ?: 1.0, role = lesson.cast[it.who], pause = 0.35) }, store.voice)
    }
    // The picture and the text box follow the voice from part to part.
    LaunchedEffect(player) {
        launch { snapshotFlow { player.index }.drop(1).collect { if (player.touched) follow(it) } }
        launch { snapshotFlow { player.isPlaying }.drop(1).collect { if (it) follow(player.index) } }
        launch { snapshotFlow { quiz.index }.drop(1).collect { showQuestionFrame() } }
    }
    DisposableEffect(player) { onDispose { player.stop() } }

    val playerTitle = if (!player.touched || player.index >= lines.size) T("Play the story") else lines[player.index].who
    val playerSubtitle = run {
        val parts = lesson.frames.size
        val count = lines.size
        if (!player.touched) {
            if (parts > 1) T("{n} parts", n = parts) + " · " + T("{n} lines", n = count) else T("{n} lines", n = count)
        } else {
            val line = T("Line {n} of {total}", mapOf("total" to count), n = player.index + 1)
            if (parts > 1) T("Part {n} of {total}", mapOf("total" to parts), n = frameOf(player.index) + 1) + " · " + line else line
        }
    }

    PinnedPictureLayout(
        scrollKey = step,
        picture = {
            Crossfade(frame, animationSpec = tween(450)) { f ->
                context.frame(f)?.let { PaintingView(it.img, it.focus, Modifier.fillMaxSize()) }
            }
        },
        bar = {
            StepBar(steps, step, ::choose, label = { it.title }, done = { it == LessonStep.Questions && progress.lessonDone(lesson.id) })
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ScriptChips()
            when (step) {
                LessonStep.Questions -> QuizView(quiz, context, lesson.level.tone) { progress.finishLesson(lesson.id, it) }
                LessonStep.Dictation -> DictationView(lesson.dictation.mapNotNull { lines.getOrNull(it) }, lesson.voices, lesson.cast)
                LessonStep.Words -> GlossList(lesson.words)
                else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlayerBar(player, playerTitle, playerSubtitle, tone = lesson.level.tone, floating = false)
                    if (lesson.frames.size > 1) PartPicker(lesson.frames.size, frame, ::showFrame)
                    TextModePicker(textMode) { textModeRaw = it.rawValue }
                    if (frame in lesson.frames.indices) {
                        Crossfade(frame) { f ->
                            StoryCard(
                                lesson.frames[f].lines, firstLine(f), cast, textMode, player, marked, lesson.level.tone,
                            ) { line, word ->
                                marked = line to word.start
                                player.tap(line, word.start, word.text)
                            }
                        }
                    }
                    Text(
                        T("Listen once with no text, then with the {lang} text. Tap a word to hear it; Play goes on from there."),
                        style = Type.footnote, color = Theme.inkSoft,
                    )
                    IntroNote(lesson.intro(store.lang))
                    PrimaryButton(T("Answer the questions")) { choose(LessonStep.Questions) }
                    StoryTranscript(
                        lines, cast, translation = textMode == TextMode.Both,
                        current = if (player.touched) player.index else null, tone = lesson.level.tone,
                    ) { line ->
                        marked = null
                        player.tap(line, 0, Speaker.spoken(lines[line].text))
                    }
                }
            }
        }
    }
}

/// A chat bubble with a less rounded corner at the bottom on the speaker's side.
fun bubbleShape(right: Boolean): Shape = RoundedCornerShape(
    topStart = 18.dp, topEnd = 18.dp,
    bottomEnd = if (right) 5.dp else 18.dp, bottomStart = if (right) 18.dp else 5.dp,
)

/// Hear a line and write it down.
@Composable
fun DictationView(lines: List<StoryLine>, pitch: Map<String, Double>, cast: Map<String, String> = emptyMap()) {
    val store = LocalCourseStore.current
    val typed = remember { mutableStateMapOf<Int, String>() }
    val checked = remember { mutableStateListOf<Int>() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(T("Listen and write what you hear."), style = Type.subheadline, color = Theme.inkSoft)
        lines.forEachIndexed { i, line ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SecondaryButton(T("Line {n}", n = i + 1), Modifier.width(IntrinsicSize.Max), symbol = "speaker.wave.2.fill") {
                        LinePlayer.play(listOf(line), store.voice, pitch, cast)
                    }
                    Spacer(Modifier.weight(1f))
                    if (i in checked) {
                        val ok = Answers.same(typed[i] ?: "", line.text) || Answers.near(typed[i] ?: "", line.text)
                        Icon(symbol(if (ok) "checkmark.circle.fill" else "xmark.circle.fill"), null, tint = if (ok) Theme.good else Theme.bad, modifier = Modifier.size(26.dp))
                    }
                }
                AnswerField(typed[i] ?: "", { typed[i] = it }, T("Write here"), singleLine = false)
                if (i in checked) {
                    RichText(line.text, Modifier.courseBlock(), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Theme.good)
                } else if (LocalScript.current.arabic) {
                    LetterRow { typed[i] = (typed[i] ?: "") + it }
                    PrimaryButton(T("Check"), enabled = !(typed[i] ?: "").isEmpty()) { checked.add(i) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) { LetterKeys({ typed[i] = (typed[i] ?: "") + it }) }
                        PrimaryButton(T("Check"), Modifier.width(IntrinsicSize.Max), enabled = !(typed[i] ?: "").isEmpty()) { checked.add(i) }
                    }
                }
            }
        }
    }
}

// MARK: Reading

/// The tapped word: its block, where it starts, and the word.
data class WordMark(val block: Int, val start: Int, val word: String)

/// A text to read with its picture pinned above. Tap any word to see what it means; the player at
/// the bottom reads the text aloud and goes on from the tapped word.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReadingScreen(lesson: ReadingLesson) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var step by remember(lesson.id) { mutableStateOf(LessonStep.Text) }
    var translations by remember(lesson.id) { mutableStateOf(false) }
    var lexicon by remember { mutableStateOf<Lexicon?>(null) }
    var marked by remember(lesson.id) { mutableStateOf<WordMark?>(null) }
    val quiz = remember(lesson.id) { QuizModel(lesson.questions) }
    val player = remember(lesson.id) { ReadAlong() }
    val blocks = remember(lesson.id) { lesson.blocks.map { ViewAnchor() } }
    // A text with story pictures: the scene shown on top, and what makes it follow the scrolling.
    val scenes = remember(lesson.id) { lesson.scenes() }
    var scene by remember(lesson.id) { mutableIntStateOf(0) }
    val follower = remember(lesson.id) { SceneFollower() }

    // Shows the scene a block belongs to. While `hold` lasts, scrolling does not change it.
    fun showScene(block: Int, hold: Long = 600) {
        val k = scenes?.ofBlock?.getOrNull(block) ?: return
        follower.hold(hold)
        scene = k
    }

    LaunchedEffect(lesson.id) {
        player.load(lesson.blocks.map { b -> ReadAlong.Track(Speaker.spoken(b.text), role = b.from?.let { lesson.cast?.get(it) }, pause = 0.45) }, store.voice)
        lexicon = runCatching { store.lexicon() }.getOrNull()
    }
    // The part being read comes out from under the player.
    LaunchedEffect(player) {
        launch { snapshotFlow { player.index }.drop(1).collect { if (player.isPlaying) { showScene(it); blocks.getOrNull(it)?.reveal() } } }
        launch { snapshotFlow { player.isPlaying }.drop(1).collect { if (it) { showScene(player.index); blocks.getOrNull(player.index)?.reveal() } } }
    }
    DisposableEffect(player) { onDispose { player.stop() } }

    val playerTitle = if (!player.touched || player.index >= lesson.blocks.size) T("Listen to the text") else Speaker.spoken(lesson.blocks[player.index].text)
    val playerSubtitle = if (!player.touched) T("Tap any word to start there")
    else T("Part {n} of {total}", mapOf("total" to lesson.blocks.size), n = player.index + 1) + (if (player.isPlaying) "" else " · " + T("paused at the line"))

    Column(Modifier.fillMaxSize()) {
        PinnedPictureLayout(
            maxShare = if (scenes == null) 0.3f else 0.36f,
            scrollKey = step,
            modifier = Modifier.weight(1f),
            picture = {
                if (scenes != null && step == LessonStep.Text) {
                    Crossfade(scene, animationSpec = tween(450)) { k ->
                        scenes.frames.getOrNull(k)?.let { PaintingView(it.img, it.focus, Modifier.fillMaxSize()) }
                    }
                } else {
                    PaintingView(lesson.img, modifier = Modifier.fillMaxSize())
                }
            },
            bar = {
                StepBar(listOf(LessonStep.Text, LessonStep.Questions, LessonStep.Words), step, { step = it; player.stop() },
                    label = { it.title }, done = { it == LessonStep.Questions && progress.lessonDone(lesson.id) })
            },
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ScriptChips()
                when (step) {
                    LessonStep.Questions -> QuizView(quiz, tone = lesson.level.tone) { progress.finishLesson(lesson.id, it) }
                    LessonStep.Words -> GlossList(lesson.words)
                    else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (scenes != null) {
                            val scroller = LocalContentScroller.current
                            LaunchedEffect(scroller, player) {
                                if (scroller == null) return@LaunchedEffect
                                snapshotFlow { scroller.scrolled }.drop(1).collect {
                                    withFrameNanos { }
                                    if (player.isPlaying) return@collect
                                    follower.block(blocks, scroller)?.let { scene = scenes.ofBlock[it] }
                                }
                            }
                        }
                        IntroNote(lesson.intro(store.lang))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(T("Tap a word to see what it means."), style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                            TranslationToggle(translations) { translations = it }
                        }
                        ReadingBlocks(
                            lesson, translations, marked, player, lesson.level.tone, blocks,
                            inScene = { scenes != null && scenes.ofBlock.getOrNull(it) == scene },
                        ) { block, token ->
                            player.tap(block, token.start, token.text)
                            showScene(block)
                            marked = if (token.hasLetters) WordMark(block, token.start, token.text) else null
                        }
                        if (lesson.paper == null) {
                            Text(lesson.caption(store.lang), style = Type.footnote, fontStyle = FontStyle.Italic, color = Theme.inkSoft)
                        }
                        Box(Modifier.padding(top = 6.dp)) {
                            PrimaryButton(T("Answer the questions")) { step = LessonStep.Questions; player.stop() }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(step == LessonStep.Text, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Box(Modifier.navigationBarsPadding().padding(bottom = 4.dp)) {
                PlayerBar(player, playerTitle, playerSubtitle, tone = lesson.level.tone) {
                    Box(Modifier.animateContentSize()) {
                        marked?.let { m ->
                            WordGloss(m.word, lexicon?.meaning(m.word)?.invoke(store.lang)) { marked = null }
                        }
                    }
                }
            }
        }
    }
}

/// Picks the block that the scene on top follows while the learner scrolls. The line that picks it moves from
/// the top of the free space (at the start of the text) to its bottom (at the end), so every part gets its turn.
class SceneFollower {
    private var until = TimeSource.Monotonic.markNow()

    /// For this long a scroll is ours, or follows a tap: it does not change the scene.
    fun hold(ms: Long) {
        until = TimeSource.Monotonic.markNow() + ms.milliseconds
    }

    fun block(anchors: List<ViewAnchor>, scroller: ContentScroller): Int? {
        if (until.hasNotPassedNow()) return null
        val places = anchors.map { scroller.place(it) ?: return null }
        if (places.isEmpty()) return null
        val top = places.first().first
        val free = scroller.height.toFloat()
        val through = (-top / maxOf(1f, places.last().second - top - free)).coerceIn(0f, 1f)
        val line = free * 0.05f + through * free * 0.9f
        return places.indexOfLast { it.first <= line }.coerceAtLeast(0)
    }
}

/// The tapped word and its meaning, at the top of the player.
@Composable
fun WordGloss(word: String, meaning: String?, close: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                // a tapped word always shows its vowel marks
                AllMarks { Text(word, style = display(20.sp), color = Theme.ink) }
                Text(meaning ?: T("No meaning for this form yet"), style = Type.subheadline, color = if (meaning == null) Theme.inkSoft else Theme.ink)
            }
            SpeakButton(word, size = 36.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(28.dp).clip(CircleShape).background(Theme.ink.copy(alpha = 0.07f)).tappable(label = T("Close"), onClick = close),
            ) {
                Icon(symbol("xmark"), null, tint = Theme.inkSoft, modifier = Modifier.size(14.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Theme.hair))
    }
}

/// A reading text laid out by its format: a chat, signs, a menu, a postcard ...
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReadingBlocks(
    lesson: ReadingLesson,
    translations: Boolean,
    marked: WordMark?,
    player: ReadAlong,
    tone: Color,
    requesters: List<ViewAnchor> = emptyList(),
    /// A text with story pictures: whether a block belongs to the scene on top.
    inScene: (Int) -> Boolean = { false },
    tap: (Int, TextToken) -> Unit,
) {
    val store = LocalCourseStore.current

    val paper = lesson.paper

    // A small square word or action picture beside its line (a sign and what it means).
    @Composable
    fun smallPic(block: ReadingBlock, side: Dp) {
        val pic = block.pic
        if (pic != null && block.story == null) {
            Box(Modifier.size(side).clip(RoundedCornerShape(12.dp))) { PaintingView(pic.img, pic.focus, Modifier.matchParentSize()) }
        }
    }

    @Composable
    fun words(block: ReadingBlock, index: Int) {
        val here = player.touched && player.index == index
        val serif = FontFamily.Serif
        val style = if (paper != null) when (block.k) {
            "h" -> if (index == 0) TextStyle(fontSize = 27.sp, fontWeight = FontWeight.Bold, fontFamily = serif, lineHeight = 31.sp)
            else TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = serif)
            "sub" -> TextStyle(fontSize = 17.sp, fontStyle = FontStyle.Italic, fontFamily = serif)
            "lead" -> TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = serif)
            "quote" -> TextStyle(fontSize = 20.sp, fontStyle = FontStyle.Italic, fontFamily = serif)
            "fig" -> TextStyle(fontSize = 14.sp, fontStyle = FontStyle.Italic, fontFamily = serif)
            else -> TextStyle(fontSize = 18.sp, fontFamily = serif)
        } else when (block.k) {
            "h" -> TextStyle(fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
            "sign" -> TextStyle(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            "addr" -> TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
            else -> TextStyle(fontSize = 18.sp)
        }
        ReadAlongText(
            Speaker.spoken(block.text), style = style,
            color = if (paper == null) Theme.ink else if (block.k == "sub" || block.k == "fig") Press.soft else Press.ink,
            marked = if (marked?.block == index) marked.start else null,
            cursor = if (here) player.offset else null, span = if (here) player.word else null,
            speaking = player.isPlaying, tone = tone,
            // Arabic starts on the right of the page; in a bubble or on a sign it stays as wide as its words
            modifier = if (block.k == "msg" || block.k == "sign") Modifier else Modifier.courseBlock(),
        ) { tap(index, it) }
    }

    @Composable
    fun blockView(block: ReadingBlock, index: Int) {
        val meaning = if (translations) block.t?.invoke(store.lang) else null
        when (block.k) {
            "msg" -> {
                val me = block.side == "me"
                Column(
                    horizontalAlignment = if (me) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxWidth().padding(start = if (me) 40.dp else 0.dp, end = if (me) 0.dp else 40.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        block.from?.let { Text(it, style = Type.caption, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft) }
                        block.time?.let { Text(it, style = Type.caption2, color = Theme.inkSoft) }
                    }
                    val shape = bubbleShape(me)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.background(if (me) Theme.tintSky else Theme.card, shape)
                            .border(if (inScene(index)) 2.5.dp else 1.dp, if (inScene(index)) Theme.sun else Theme.hair, shape).padding(12.dp),
                    ) {
                        words(block, index)
                        meaning?.let { Text(it, style = Type.footnote, color = Theme.inkSoft) }
                    }
                }
            }
            "sign" -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
                    .then(if (inScene(index)) Modifier.border(3.dp, Theme.sun, RoundedCornerShape(13.dp)).padding(3.dp) else Modifier)
                    .background(Theme.card, RoundedCornerShape(10.dp))
                    .border(2.5.dp, Theme.ink.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(if (block.pic != null && block.story == null) 10.dp else 16.dp),
            ) {
                smallPic(block, 72.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    words(block, index)
                    meaning?.let { Text(it, style = Type.footnote, color = Theme.inkSoft) }
                }
            }
            else -> DirectionOf(block.text) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                if (block.pic != null && block.story == null) {
                    smallPic(block, 64.dp)
                } else if (block.k == "item") {
                    Box(Modifier.padding(top = 9.dp).size(7.dp).background(Theme.accent, CircleShape))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    words(block, index)
                    meaning?.let { Text(it, Modifier.courseBlock(), style = Type.footnote, color = Theme.inkSoft) }
                }
                block.price?.let { Text(it, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink) }
            } }
        }
    }

    val litColor = Theme.sun.copy(alpha = 0.16f)
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            lesson.blocks.forEachIndexed { i, block ->
                val lit = inScene(i) && block.k != "msg" && block.k != "sign"
                Box(
                    (requesters.getOrNull(i)?.let { Modifier.viewAnchor(it) } ?: Modifier)
                        .then(if (lit) Modifier.litBehind(litColor) else Modifier),
                ) { blockView(block, i) }
            }
        }
    }
    if (paper != null) {
        CourseDirection { Newspaper(paper, lesson.blocks, requesters, translations) { block, i -> words(block, i) } }
        return
    }
    when (lesson.format) {
        "chat", "signs" -> content()
        "note", "postcard", "poem" -> Box(
            Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(6.dp), spotColor = Color.Black.copy(alpha = 0.1f))
                .background(Theme.tintSun, RoundedCornerShape(6.dp)).padding(18.dp),
        ) { content() }
        else -> Box(Modifier.fillMaxWidth().card(padding = 18.dp)) { content() }
    }
}

/// The light tint behind the blocks of the scene on top, a little wider than the text.
private fun Modifier.litBehind(color: Color) = drawBehind {
    val x = 8.dp.toPx()
    val y = 4.dp.toPx()
    drawRoundRect(color, Offset(-x, -y), Size(size.width + 2 * x, size.height + 2 * y), CornerRadius(8.dp.toPx()))
}

/// Newspaper colours: cream paper, a yellowed sheet for a real old article, black ink and a red for the section.
private object Press {
    val sheet: Color @Composable @ReadOnlyComposable get() = Theme.pick("#FBF8F1", "#24211C")
    val old: Color @Composable @ReadOnlyComposable get() = Theme.pick("#F3E8CF", "#2A2419")
    val ink: Color @Composable @ReadOnlyComposable get() = Theme.pick("#1C1A17", "#ECE4D2")
    val soft: Color @Composable @ReadOnlyComposable get() = Theme.pick("#5B544A", "#BCB09A")
    val hair: Color @Composable @ReadOnlyComposable get() = Theme.pick("#D8D0BF", "#4A4335")
    val red: Color @Composable @ReadOnlyComposable get() = Theme.pick("#A3271B", "#FF8F78")
}

/// Two thin rules, as under a newspaper's masthead.
@Composable
private fun DoubleRule() {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Press.ink))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Press.ink))
    }
}

/// A newspaper page: the masthead and date line, the section and a stamp (a real article, or one written
/// for the course), the headline and the line under it, the byline, then the article, and at the foot where
/// the text comes from. The main picture stays pinned above; its caption follows the byline.
@Composable
private fun Newspaper(
    paper: Paper,
    blocks: List<ReadingBlock>,
    requesters: List<ViewAnchor>,
    translations: Boolean,
    words: @Composable (ReadingBlock, Int) -> Unit,
) {
    val store = LocalCourseStore.current
    val uri = LocalUriHandler.current
    var head = -1
    blocks.forEachIndexed { i, b -> if ((i == 0 && b.k == "h") || (i == head + 1 && b.k == "sub")) head = i }
    val shape = RoundedCornerShape(6.dp)
    val serif = FontFamily.Serif

    @Composable
    fun byline() {
        paper.author?.let { Text(it.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, color = Press.soft) }
        paper.caption?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                Icon(symbol("photo"), null, tint = Press.soft, modifier = Modifier.padding(top = 2.dp).size(14.dp))
                Text(it, fontSize = 13.sp, fontStyle = FontStyle.Italic, fontFamily = serif, color = Press.soft)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Press.hair))
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().shadow(10.dp, shape, spotColor = Color.Black.copy(alpha = 0.12f))
            .background(if (paper.real) Press.old else Press.sheet, shape).border(1.dp, Press.hair, shape).padding(18.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            // a long name ("El Pobrecito Hablador") gets smaller letters, never a second line
            BasicText(
                paper.name,
                style = TextStyle(fontWeight = FontWeight.Bold, fontFamily = serif, color = Press.ink).let { if (Arabic.has(paper.name)) courseField(it) else it }.copy(textAlign = TextAlign.Center),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 32.sp, stepSize = 0.5.sp),
            )
            paper.motto?.let { Text(it, fontSize = 12.sp, fontStyle = FontStyle.Italic, fontFamily = serif, color = Press.soft, textAlign = TextAlign.Center) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Press.ink))
            Text(
                listOfNotNull(paper.place, paper.date, paper.issue, paper.price).joinToString("  ·  ").uppercase(),
                fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFamily = serif, letterSpacing = 0.6.sp, color = Press.soft, textAlign = TextAlign.Center,
            )
            DoubleRule()
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Column(Modifier.width(IntrinsicSize.Max)) {
                    Text(paper.section.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = serif, letterSpacing = 1.6.sp, color = Press.red)
                    Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(2.dp).background(Press.red))
                }
            }
            if (paper.real) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.rotate(-2f).border(2.dp, Press.red, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(T("Real article").uppercase(), fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = Press.red)
                    paper.year?.let { Text(it.toString(), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Press.red) }
                }
            } else {
                Text(
                    T("Written for Langjoy").uppercase(), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Press.soft,
                    modifier = Modifier.border(1.5.dp, Press.soft, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        blocks.forEachIndexed { i, block ->
            val meaning = if (translations) block.t?.invoke(store.lang) else null
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = (requesters.getOrNull(i)?.let { Modifier.viewAnchor(it) } ?: Modifier).padding(top = if (block.k == "h" && i > 0) 6.dp else 0.dp),
            ) {
                when (block.k) {
                    "quote" -> {
                        Box(Modifier.fillMaxWidth().height(2.dp).background(Press.ink))
                        Box(Modifier.padding(vertical = 4.dp)) { words(block, i) }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Press.ink))
                    }
                    "fig" -> {
                        block.pic?.let { pic ->
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(3.dp)).border(1.dp, Press.hair, RoundedCornerShape(3.dp))) {
                                PaintingView(pic.img, pic.focus, Modifier.matchParentSize())
                            }
                        }
                        words(block, i)
                    }
                    else -> words(block, i)
                }
                meaning?.let { Text(it, style = Type.footnote, color = Press.soft) }
            }
            if (i == head) byline()
        }
        if (head < 0) byline()
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.padding(bottom = 3.dp)) { DoubleRule() }
            val foot = Type.footnote
            if (paper.real) {
                Text(T("First printed in {paper}, {date}. Public domain: free for everyone to use.", mapOf("paper" to paper.name, "date" to paper.date)), style = foot, color = Press.soft)
                paper.note?.let { Text(it(store.lang), style = foot, color = Press.soft) }
                paper.source?.let { src ->
                    Text(
                        T("Read the original") + ": " + src.name, style = foot, fontWeight = FontWeight.Bold, color = Press.red,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.tappable(label = T("Read the original") + ": " + src.name) { runCatching { uri.openUri(src.url) } },
                    )
                }
            } else {
                Text(T("Written for this course in the style of a newspaper. The people and places in it are made up."), style = foot, color = Press.soft)
            }
            if (paper.ours == true) Text(T("Painted for Langjoy; not in the original."), style = foot, color = Press.soft)
        }
    }
}
