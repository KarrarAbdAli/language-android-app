package com.karrarabdali.languages.lessons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.data.TL
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.QuizModel
import com.karrarabdali.languages.quiz.QuizView
import com.karrarabdali.languages.screens.ScreenBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

/// A scene's grammar, opened from the Grammar tab (unit.html?u=<scene>#grammar on the website).
data class UnitGrammarLink(val unit: String, val title: String)

/// A scene's grammar on its own page: the scene's picture at the top, then the rules, the lab and
/// a practice round.
@Composable
fun UnitGrammarScreen(link: UnitGrammarLink) {
    val store = LocalCourseStore.current
    DisposableEffect(link.unit) { onDispose { Speaker.stop() } }
    Column(Modifier.fillMaxSize()) {
        ScreenBar(link.title)
        Box(Modifier.weight(1f)) {
            AsyncContent(link.unit, load = { store.unit(link.unit) }) { unit ->
                if (unit is SceneUnit) {
                    PinnedPictureLayout(maxShare = 0.3f, picture = { PaintingView(unit.img, modifier = Modifier.fillMaxSize()) }) {
                        Box(Modifier.padding(16.dp)) { UnitGrammarView(unit) }
                    }
                } else {
                    EmptyNote(T("This lesson is not ready yet."))
                }
            }
        }
    }
}

/// The grammar lab of a picture scene, as on the website's scene page: rules with examples to hear,
/// a lab to try them, then a practice round. The scene says which: counting at the market, ten/ta/to
/// in the kitchen, or to jest/to są on the square.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UnitGrammarView(scene: SceneUnit) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var quiz by remember(scene.id) { mutableStateOf<QuizModel?>(null) }
    var nouns by remember(scene.id) { mutableStateOf<List<CountNoun>>(emptyList()) }
    val top = rememberViewAnchor()

    LaunchedEffect(scene.id) {
        if (scene.grammar == "numbers") nouns = runCatching { store.grammarData().counting }.getOrDefault(emptyList())
    }
    // the rules and the practice round each start at their top
    LaunchedEffect(scene.id) {
        snapshotFlow { quiz == null }.drop(1).collect {
            delay(30)
            top.toTop()
        }
    }

    fun practice() {
        val questions: List<Question> = when (scene.grammar) {
            "numbers" -> Counting(store.course?.numbers ?: emptyList(), store.lang).questions(nouns)
            "gender" -> GenderLab.questions(scene)
            else -> WhatIsLab.questions(scene)
        }
        quiz = QuizModel(questions)
    }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(1.dp).viewAnchor(top))
        val current = quiz
        if (current != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.tappable { quiz = null }.padding(vertical = 4.dp),
            ) {
                Icon(symbol("chevron.left"), null, tint = Theme.accent, modifier = Modifier.size(16.dp))
                Text(T("Back to the rules"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.accent)
            }
            QuizView(current, tone = scene.level.tone) { progress.finishGrammar(scene.id) }
        } else {
            when (scene.grammar) {
                "numbers" -> CountingLab(nouns, ::practice)
                "gender" -> GenderLab(scene, ::practice)
                else -> WhatIsLab(scene, ::practice)
            }
        }
    }
}

// MARK: Rules

/// A grammar rule: its number, a title, a line about it and examples to tap and hear.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleCard(number: Int, title: String, note: String? = null, examples: List<String>, gender: String? = null) {
    Column(Modifier.fillMaxWidth().card(padding = 16.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(T("Rule {num}", mapOf("num" to number)).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Black, color = Theme.accent)
        Text(title, style = display(19.sp, FontWeight.Bold), color = Theme.ink)
        note?.let { Text(it, style = Type.callout, color = Theme.inkSoft) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 2.dp),
        ) {
            for (example in examples) ExampleChip(example, gender)
        }
    }
}

/// An example to tap and hear, coloured by gender when it has one.
@Composable
fun ExampleChip(text: String, gender: String? = null) {
    val store = LocalCourseStore.current
    val tone = gender?.let { store.role(it)?.composeColor } ?: Theme.ink
    val hint = T("Listen")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(tone.copy(alpha = 0.12f))
            .tappable { Speaker.say(text, store.voice) }
            .semantics { contentDescription = "$text, $hint" }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(symbol("speaker.wave.2.fill"), null, tint = tone, modifier = Modifier.size(13.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = tone)
    }
}

/// The lab box: a title, how to use it, what to play with, and the button to practise.
@Composable
fun LabBox(title: String, how: String, start: String, practice: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().background(Theme.tintSky.copy(alpha = 0.6f), RoundedCornerShape(22.dp)).padding(16.dp),
    ) {
        BlockTitle(title, "flask")
        Text(how, style = Type.subheadline, color = Theme.inkSoft)
        content()
        Box(Modifier.padding(top = 4.dp)) { PrimaryButton(start, onClick = practice) }
    }
}

// MARK: Counting at the market

/// The forms after a number, as on the website: 1 the word as it is, 2 to 4 the plural, 5 and more
/// (and 12, 13, 14) a new ending.
class Counting(val numbers: List<String>, val lang: String) {
    companion object {
        fun rule(n: Int): Int {
            if (n == 1) return 1
            val ten = n % 10
            val hundred = n % 100
            return if (ten in 2..4 && hundred !in 12..14) 2 else 3
        }

        /// The letters the three forms share, so the ending can be coloured.
        fun stem(c: CountNoun): String {
            var stem = c.one
            for (w in listOf(c.few, c.many)) while (!w.startsWith(stem)) stem = stem.dropLast(1)
            return stem
        }

        val tones = mapOf(
            "tomato" to "#D9472F", "potato" to "#C8A06A", "cucumber" to "#4C9F5A", "banana" to "#F4C04A", "carrot" to "#E8833A",
            "pear" to "#A8C64E", "lemon" to "#F2D94E", "strawberry" to "#E0475B", "apple" to "#C93A2B",
        )
    }

    fun form(c: CountNoun, n: Int): String = when (rule(n)) {
        1 -> c.one
        2 -> c.few
        else -> c.many
    }

    fun number(c: CountNoun, n: Int): String {
        if (n == 1) return if (c.g == Gender.F) "jedna" else if (c.g == Gender.N) "jedno" else "jeden"
        if (n == 2) return if (c.g == Gender.F) "dwie" else "dwa"
        return numbers.getOrNull(n - 1) ?: "$n"
    }

    fun phrase(c: CountNoun, n: Int): String = "${number(c, n)} ${form(c, n)}"

    /// "5 tomatoes", "5 помідорів" in the learner's language, as on the website.
    fun meaning(c: CountNoun, n: Int): String {
        val word = c.t(lang)
        if (lang != "en") {
            val forms = c.forms?.get(lang)
            if (forms == null || forms.size != 3) return "$n $word"
            val form = when (PluralRule.category(n, lang)) {
                "one" -> forms[0]
                "few" -> forms[1]
                else -> forms[2]
            }
            return "$n $form"
        }
        if (n == 1) return "$n $word"
        if (word.endsWith("y")) return "$n ${word.dropLast(1)}ies"
        if (word.endsWith("o")) return "$n ${word}es"
        return "$n ${word}s"
    }

    /// Six questions: two with 1, two with 2 to 4, two with 5 and more.
    fun questions(nouns: List<CountNoun>): List<Question> =
        nouns.shuffled().take(6).mapIndexed { k, c ->
            val n = if (k % 3 == 0) 1 else if (k % 3 == 1) listOf(2, 3, 4).random() else listOf(5, 6, 7, 8, 10, 12).random()
            val options = listOf(c.one, c.few, c.many).shuffled()
            val right = form(c, n)
            val why = when (rule(n)) {
                1 -> TL("Rule 1: after one, the word stays as it is.")
                2 -> TL("Rule 2: after 2, 3 and 4, the plural.")
                else -> TL("Rule 3: after 5 and more, a new ending: {phrase}.") { mapOf("phrase" to phrase(c, n)) }
            }
            ChoiceQuestion(
                t = TL("How do you say {what} in {lang}?") { mapOf("what" to Counting(numbers, it).meaning(c, n)) },
                options = options, a = options.indexOf(right).coerceAtLeast(0),
                s = "${number(c, n)} ___", pic = Pic.SceneWord("market", c.few), why = why,
            )
        }
}

/// Rules for counting, and a lab: pick a fruit, change the number, watch the ending.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CountingLab(nouns: List<CountNoun>, practice: () -> Unit) {
    val store = LocalCourseStore.current
    var chosen by remember { mutableIntStateOf(0) }
    var n by remember { mutableIntStateOf(5) }
    val counting = Counting(store.course?.numbers ?: emptyList(), store.lang)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("One: the word as it is"), T("Jeden, jedna or jedno match the word: he, she or it."),
            listOf("jeden pomidor", "jedna gruszka", "jedno jabłko"))
        RuleCard(2, T("Two, three, four: the plural"), T("Say dwie, not dwa, for \"she\" words like gruszka."),
            listOf("dwa pomidory", "dwie gruszki", "trzy jabłka"))
        RuleCard(3, T("Five and more: a new ending"), T("The same goes for 12, 13 and 14: dwanaście pomidorów."),
            listOf("pięć pomidorów", "sześć gruszek", "siedem jabłek"))
        val c = nouns.getOrNull(chosen) ?: return@Column
        LabBox(T("Count at the market"), T("Pick a fruit or vegetable, then change the number. Watch the ending."),
            T("Test yourself: 6 questions"), practice) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                nouns.forEachIndexed { i, noun ->
                    val on = i == chosen
                    Text(
                        noun.one, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) Theme.card else Theme.ink,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (on) Theme.ink else Theme.card)
                            .border(1.dp, if (on) Color.Transparent else Theme.hair, CircleShape)
                            .tappable { chosen = i }
                            .semantics { selected = on }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                    )
                }
            }
            fun change(to: Int) {
                n = to
                Speaker.say(counting.phrase(c, to), store.voice)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AnimatedContent(n, transitionSpec = {
                    if (targetState > initialState) (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                    else (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
                }, modifier = Modifier.weight(1f)) { value ->
                    Text("$value", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Theme.ink, modifier = Modifier.clearAndSetSemantics { })
                }
                NumberStepper(n, 1..14, T("How many"), ::change)
            }
            val stem = Counting.stem(c)
            val word = counting.form(c, n)
            val ending = word.drop(stem.length)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val accent = Theme.accent
                Text(
                    buildAnnotatedString {
                        append("${counting.number(c, n)} $stem")
                        withStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)) { append(ending) }
                    },
                    style = display(26.sp), color = Theme.ink, modifier = Modifier.weight(1f),
                )
                SpeakButton(counting.phrase(c, n), size = 40.dp)
            }
            Text(
                listOf(
                    T("Rule {num}.", mapOf("num" to Counting.rule(n))),
                    if (ending.isEmpty()) T("The ending drops away.") else T("Ending: -{e}.", mapOf("e" to ending)),
                    T("It means {what}.", mapOf("what" to counting.meaning(c, n))),
                ).joinToString(" "),
                style = Type.subheadline, color = Theme.inkSoft,
            )
            val tone = hex(Counting.tones[c.t("en")] ?: "#D9472F")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clearAndSetSemantics { },
            ) {
                repeat(n) {
                    Box(Modifier.size(26.dp).background(tone, CircleShape).border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
                }
            }
        }
    }
}

/// A minus and a plus, as SwiftUI's Stepper: one adjustable control for screen readers (swipe up or
/// down), two buttons for touch and keyboard.
@Composable
fun NumberStepper(value: Int, range: IntRange, label: String, change: (Int) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clip(shape).background(Theme.card).border(1.dp, Theme.hair, shape)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = "$value"
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), range.last - range.first - 1)
                setProgress { target ->
                    val to = target.roundToInt().coerceIn(range)
                    if (to != value) change(to)
                    true
                }
            },
    ) {
        StepperHalf("\u2212", value > range.first) { change(value - 1) }
        Box(Modifier.width(1.dp).height(22.dp).background(Theme.hair))
        StepperHalf("+", value < range.last) { change(value + 1) }
    }
}

@Composable
private fun StepperHalf(glyph: String, enabled: Boolean, tap: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(width = 52.dp, height = 40.dp).tappable(enabled = enabled, onClick = tap).clearAndSetSemantics { },
    ) {
        Text(glyph, fontSize = 24.sp, fontWeight = FontWeight.Medium, color = if (enabled) Theme.ink else Theme.inkSoft.copy(alpha = 0.4f))
    }
}

// MARK: Ten, ta, to

/// Rules for ten, ta and to, every kitchen word with its own, and a sorting round.
object GenderLab {
    val word = mapOf(Gender.M to "ten", Gender.F to "ta", Gender.N to "to")

    fun words(scene: SceneUnit): List<SceneItem> = scene.items.filter { it.g != null && word[it.g] != null }

    fun questions(scene: SceneUnit): List<Question> =
        words(scene).shuffled().take(10).map { item ->
            val g = item.g ?: Gender.M
            val options = listOf("ten", "ta", "to")
            val why = when (g) {
                Gender.F -> TL("{w}. It ends in -a.") { mapOf("w" to "ta ${item.w}") }
                Gender.N -> TL("{w}. It ends in -{e}.") { mapOf("w" to "to ${item.w}", "e" to item.w.takeLast(1)) }
                else -> TL("{w}. It ends in a consonant.") { mapOf("w" to "ten ${item.w}") }
            }
            ChoiceQuestion(
                t = TL("{w} means {tr}. Which word goes in front?") { mapOf("w" to item.w, "tr" to item.t(it)) },
                options = options, a = options.indexOf(word[g] ?: "ten").coerceAtLeast(0),
                s = "___ ${item.w}", pic = Pic.SceneWord(scene.id, item.w), why = why,
            )
        }
}

@Composable
fun GenderLab(scene: SceneUnit, practice: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("Ten: most words that end in a consonant"), examples = listOf("ten garnek", "ten stół", "ten kubek"), gender = "m")
        RuleCard(2, T("Ta: most words that end in -a"), examples = listOf("ta patelnia", "ta lodówka", "ta półka"), gender = "f")
        RuleCard(
            3, T("To: words that end in -o or -e"),
            T("A few words break the rules, like ten tata (dad). You will meet them later."),
            listOf("to okno", "to mleko", "to krzesło"), gender = "n",
        )
        LabBox(T("Every kitchen word, by gender"), T("Blue for ten, orange for ta, green for to. Tap to hear each one."),
            T("Sort the kitchen: 10 words"), practice) {
            PictureWordGrid(GenderLab.words(scene)) { item ->
                PictureWord(scene.img, item, "${GenderLab.word[item.g]} ${item.w}", item.g?.rawValue)
            }
        }
    }
}

// MARK: To jest, to są

/// Rules for to jest and to są, close-ups from the square, and a round of pictures.
object WhatIsLab {
    fun line(item: SceneItem): String = "To ${if (item.plural == true) "są" else "jest"} ${item.w}."

    fun questions(scene: SceneUnit): List<Question> {
        val one = scene.items.filter { it.plural != true }.shuffled().take(6)
        val more = scene.items.filter { it.plural == true }.take(2)
        return (one + more).shuffled().map { item ->
            val options = listOf("jest", "są")
            ChoiceQuestion(
                t = item.t, options = options, a = if (item.plural == true) 1 else 0,
                s = "To ___ ${item.w}.", pic = Pic.SceneWord(scene.id, item.w),
                why = if (item.plural == true) TL("{w} More than one: są.") { mapOf("w" to line(item)) }
                else TL("{w} One thing: jest.") { mapOf("w" to line(item)) },
            )
        }
    }
}

@Composable
fun WhatIsLab(scene: SceneUnit, practice: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, "Co to jest? To jest...", T("Ask \"what is this?\" and answer with to jest."),
            listOf("Co to jest?", "To jest fontanna.", "To jest drzewo."))
        RuleCard(2, T("More than one? To są..."), T("Jest means \"is\". Są means \"are\". To stays the same."),
            listOf("To są rowery.", "To są owoce."))
        LabBox(T("Point and say it"), T("Tap a close-up from the square to hear it. Then finish each sentence with jest or są."),
            T("Start: 8 pictures"), practice) {
            PictureWordGrid(scene.items) { item -> PictureWord(scene.img, item, WhatIsLab.line(item), null) }
        }
    }
}

/// Picture words in columns of at least 150 dp, as the iOS adaptive grid (not lazy: it sits in a scroll).
@Composable
private fun PictureWordGrid(items: List<SceneItem>, cell: @Composable (SceneItem) -> Unit) {
    BoxWithConstraints {
        val columns = maxOf(1, ((maxWidth + 8.dp) / (150.dp + 8.dp)).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in items.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                    for (item in row) Box(Modifier.weight(1f).fillMaxHeight()) { cell(item) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/// A word of a scene with a close-up of it: tap to hear.
@Composable
fun PictureWord(img: String, item: SceneItem, text: String, gender: String?) {
    val store = LocalCourseStore.current
    val tone = gender?.let { store.role(it)?.composeColor } ?: Theme.ink
    val shape = RoundedCornerShape(14.dp)
    val meaning = item.t(store.lang)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(Theme.card)
            .border(1.dp, Theme.hair, shape)
            .tappable(label = "$text, $meaning") { Speaker.say(text, store.voice) }
            .padding(8.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).border(2.dp, tone.copy(alpha = 0.5f), CircleShape)) {
            SceneCrop(img, item, ring = false, modifier = Modifier.matchParentSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tone, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(meaning, style = Type.caption, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
