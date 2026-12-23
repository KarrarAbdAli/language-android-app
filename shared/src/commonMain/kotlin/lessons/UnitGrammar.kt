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
                    val pointer = remember(unit.id) { ScenePointer() }
                    CompositionLocalProvider(LocalScenePointer provides pointer) {
                        PinnedPictureLayout(maxShare = 0.34f, picture = { GrammarStage(unit, Modifier.fillMaxSize()) }) {
                            Box(Modifier.padding(16.dp)) { UnitGrammarView(unit) }
                        }
                    }
                } else {
                    EmptyNote(T("This lesson is not ready yet."))
                }
            }
        }
    }
}

/// The thing of a scene that the grammar points at: the picture at the top zooms to it.
class ScenePointer {
    var item by mutableStateOf<SceneItem?>(null)
}

val LocalScenePointer = staticCompositionLocalOf<ScenePointer?> { null }

/// How far the stage zooms in: the whole thing with some of the scene around it, never so close that it blurs.
fun stageZoom(item: SceneItem): Double = (0.625 / item.lens().s).coerceIn(1.4, 3.2)

/// The scene at the top of its grammar. Tapping an example or a close-up zooms it to that thing, with
/// a ring on it and its name; the button in the corner shows the whole picture again.
@Composable
fun GrammarStage(scene: SceneUnit, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    val pointer = LocalScenePointer.current
    val item = pointer?.item
    val spec = androidx.compose.animation.core.tween<Float>(550)
    val x by androidx.compose.animation.core.animateFloatAsState((item?.x ?: 50.0).toFloat(), spec)
    val y by androidx.compose.animation.core.animateFloatAsState((item?.y ?: 50.0).toFloat(), spec)
    val z by androidx.compose.animation.core.animateFloatAsState((item?.let(::stageZoom) ?: 1.0).toFloat(), spec)
    Box(modifier) {
        PaintingView(scene.img, Focus(x.toDouble(), y.toDouble(), z.toDouble()), Modifier.matchParentSize(), ring = item != null)
        if (item != null) {
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier.align(Alignment.BottomStart).padding(10.dp).clip(shape).background(Theme.card.copy(alpha = 0.92f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(item.w, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                Text(item.t(store.lang), style = Type.caption, color = Theme.inkSoft)
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp).size(36.dp).clip(CircleShape)
                    .background(Theme.card.copy(alpha = 0.92f))
                    .tappable(label = T("Show the whole picture")) { pointer.item = null },
                contentAlignment = Alignment.Center,
            ) {
                Icon(symbol("arrow.down.right.and.arrow.up.left"), null, tint = Theme.ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/// The scene word an example names ("To jest fontanna." names fontanna), to point at it.
fun SceneUnit.item(text: String): SceneItem? {
    val words = " " + text.lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.isNotEmpty() }.joinToString(" ") + " "
    return items.sortedByDescending { it.w.length }.firstOrNull { words.contains(" " + it.w.lowercase() + " ") }
}

/// Up to `count` single words of this scene that pass `keep`, the `prefer` ones first, so each scene's
/// rules show things from its own picture.
fun SceneUnit.words(count: Int, prefer: List<String> = emptyList(), keep: (SceneItem) -> Boolean): List<SceneItem> {
    val fit = items.filter { ' ' !in it.w && keep(it) }
    val first = prefer.mapNotNull { p -> fit.firstOrNull { it.w == p } }
    return (first + fit.filter { it !in first }).take(count)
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
            "der-die-das" -> DerDieDasLab.questions(scene, store.course?.art)
            "a-an" -> ArticleLab.questions(scene)
            "el-la" -> ElLaLab.questions(scene)
            "le-la" -> LeLaLab.questions(scene)
            "hadha" -> HadhaLab.questions(scene, store.course?.art)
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
                "numbers" -> CountingLab(scene, nouns, ::practice)
                "gender" -> GenderLab(scene, ::practice)
                "der-die-das" -> DerDieDasLab(scene, ::practice)
                "a-an" -> ArticleLab(scene, ::practice)
                "el-la" -> ElLaLab(scene, ::practice)
                "le-la" -> LeLaLab(scene, ::practice)
                "hadha" -> HadhaLab(scene, store.course?.art, ::practice)
                else -> WhatIsLab(scene, ::practice)
            }
        }
    }
}

// MARK: Rules

/// A grammar rule: its number, a title, a line about it and examples to tap and hear.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleCard(number: Int, title: String, note: String? = null, examples: List<String>, gender: String? = null, scene: SceneUnit? = null) {
    Column(Modifier.fillMaxWidth().card(padding = 16.dp, radius = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(T("Rule {num}", mapOf("num" to number)).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Black, color = Theme.accent)
        Text(title, style = display(19.sp, FontWeight.Bold), color = Theme.ink)
        note?.let { Text(it, style = Type.callout, color = Theme.inkSoft) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 2.dp),
        ) {
            for (example in examples) ExampleChip(example, gender, scene?.item(example))
        }
    }
}

/// An example to tap and hear, coloured by gender when it has one.
@Composable
fun ExampleChip(text: String, gender: String? = null, item: SceneItem? = null) {
    val store = LocalCourseStore.current
    val pointer = LocalScenePointer.current
    val tone = gender?.let { store.role(it)?.composeColor } ?: Theme.ink
    val hint = T("Listen")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(tone.copy(alpha = 0.12f))
            .tappable {
                Speaker.say(text, store.voice)
                if (item != null) pointer?.item = item
            }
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
fun CountingLab(scene: SceneUnit, nouns: List<CountNoun>, practice: () -> Unit) {
    val store = LocalCourseStore.current
    val pointer = LocalScenePointer.current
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
                            .tappable {
                                chosen = i
                                // the fruit on the stall, as the scene names it in the plural
                                scene.items.firstOrNull { it.w == noun.few || it.w == noun.one }?.let { pointer?.item = it }
                            }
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

    /// Three words of the scene that follow the rule for `g` (a consonant, -a, -o or -e at the end),
    /// or the kitchen's when the scene has none.
    fun examples(scene: SceneUnit, g: Gender, kitchen: List<String>): List<String> {
        val ends: (String) -> Boolean = when (g) {
            Gender.F -> { w -> w.endsWith("a") }
            Gender.N -> { w -> w.endsWith("o") || w.endsWith("e") }
            else -> { w -> w.lastOrNull()?.let { it !in "aeiouyąęó" } ?: false }
        }
        val found = scene.words(3, kitchen) { it.g == g && it.plural != true && ends(it.w) }
        return (if (found.isEmpty()) kitchen else found.map { it.w }).map { "${word[g]} $it" }
    }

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
        RuleCard(1, T("Ten: most words that end in a consonant"), examples = GenderLab.examples(scene, Gender.M, listOf("garnek", "stół", "kubek")),
            gender = "m", scene = scene)
        RuleCard(2, T("Ta: most words that end in -a"), examples = GenderLab.examples(scene, Gender.F, listOf("patelnia", "lodówka", "półka")),
            gender = "f", scene = scene)
        RuleCard(
            3, T("To: words that end in -o or -e"),
            T("A few words break the rules, like ten tata (dad). You will meet them later."),
            GenderLab.examples(scene, Gender.N, listOf("okno", "mleko", "krzesło")), gender = "n", scene = scene,
        )
        LabBox(T("Every word in the picture, by gender"), T("Blue for ten, orange for ta, green for to. Tap to hear each one."),
            T("Sort them: 10 words"), practice) {
            PictureWordGrid(GenderLab.words(scene)) { item ->
                PictureWord(scene.img, item, "${GenderLab.word[item.g]} ${item.w}", item.g?.rawValue)
            }
        }
    }
}

// MARK: der, die, das

/// German: der, die or das. Each scene word comes with its article (der Tisch) and its gender; the rules
/// are rough, so the lesson says so: learn every noun with its article.
object DerDieDasLab {
    /// "der Tisch" -> "Tisch"
    fun bare(item: SceneItem): String = item.w.replace(Regex("^(der|die|das)\\s"), "")

    fun words(scene: SceneUnit): List<SceneItem> =
        scene.items.filter { it.g != null && it.g != Gender.P && it.plural != true }

    /// Three words of gender `g` that pass `keep`, or any three of that gender.
    fun examples(scene: SceneUnit, g: Gender, keep: (SceneItem) -> Boolean = { true }): List<String> {
        val all = words(scene).filter { it.g == g }
        val fit = all.filter(keep)
        return fit.ifEmpty { all }.take(3).map { it.w }
    }

    /// Why the word takes its article.
    fun why(item: SceneItem): Localized {
        val w = bare(item)
        if (item.g == Gender.F && w.endsWith("e")) return TL("Most words that end in -e are die.")
        if (item.g == Gender.N && w.endsWith("chen")) return TL("Words that end in -chen are always das.")
        return TL("Learn it with its article: {w}.") { mapOf("w" to item.w) }
    }

    fun questions(scene: SceneUnit, art: Map<String, String>?): List<Question> {
        val fallback = mapOf("m" to "der", "f" to "die", "n" to "das")
        val options = listOf("m", "f", "n").map { art?.get(it) ?: fallback.getValue(it) }
        return words(scene).shuffled().take(10).map { item ->
            val g = item.g ?: Gender.M
            ChoiceQuestion(
                t = TL("{w} means {tr}. Which article goes in front?") { mapOf("w" to bare(item), "tr" to item.t(it)) },
                options = options, a = listOf(Gender.M, Gender.F, Gender.N).indexOf(g).coerceAtLeast(0),
                s = "___ ${bare(item)}", pic = Pic.SceneWord(scene.id, item.w), why = why(item),
            )
        }
    }
}

@Composable
fun DerDieDasLab(scene: SceneUnit, practice: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("der: men, boys and many other words"), T("der Vater, der Sohn. Days, months and seasons are der too."),
            DerDieDasLab.examples(scene, Gender.M), gender = "m", scene = scene)
        RuleCard(2, T("die: women, girls and most words that end in -e"), T("die Mutter, die Tochter, die Tasche."),
            DerDieDasLab.examples(scene, Gender.F) { DerDieDasLab.bare(it).endsWith("e") }, gender = "f", scene = scene)
        RuleCard(3, T("das: little things with -chen, and many other words"), T("das Mädchen, das Brötchen. In the plural every word takes die."),
            DerDieDasLab.examples(scene, Gender.N), gender = "n", scene = scene)
        LabBox(T("Every word in the picture, by gender"),
            T("Blue for der, orange for die, green for das. Tap to hear each one, and learn the article with the word."),
            T("Sort them: 10 words"), practice) {
            PictureWordGrid(DerDieDasLab.words(scene)) { item -> PictureWord(scene.img, item, item.w, item.g?.rawValue) }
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
        val one = scene.words(2, listOf("fontanna", "drzewo")) { it.plural != true }.map(WhatIsLab::line)
        val more = scene.words(2, listOf("rowery", "owoce")) { it.plural == true }.map(WhatIsLab::line)
        RuleCard(1, "Co to jest? To jest...", T("Ask \"what is this?\" and answer with to jest."),
            listOf("Co to jest?") + one.ifEmpty { listOf("To jest fontanna.", "To jest drzewo.") }, scene = scene)
        RuleCard(2, T("More than one? To są..."), T("Jest means \"is\". Są means \"are\". To stays the same."),
            more.ifEmpty { listOf("To są rowery.", "To są owoce.") }, scene = scene)
        LabBox(T("Point and say it"), T("Tap a close-up from the picture to hear it. Then finish each sentence with jest or są."),
            T("Start: 8 pictures"), practice) {
            PictureWordGrid(scene.items) { item -> PictureWord(scene.img, item, WhatIsLab.line(item), null) }
        }
    }
}

/// Picture words in columns of at least 140 dp, as the iOS adaptive grid (not lazy: it sits in a scroll).
@Composable
internal fun PictureWordGrid(items: List<SceneItem>, cell: @Composable (SceneItem) -> Unit) {
    BoxWithConstraints {
        val columns = maxOf(1, ((maxWidth + 10.dp) / (140.dp + 10.dp)).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in items.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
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
    val pointer = LocalScenePointer.current
    val tone = gender?.let { store.role(it)?.composeColor } ?: Theme.ink
    val shape = RoundedCornerShape(16.dp)
    val meaning = item.t(store.lang)
    val on = pointer?.item == item
    Column(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(Theme.card)
            .border(if (on) 2.5.dp else 1.dp, if (on) Theme.accent else Theme.hair, shape)
            .tappable(label = "$text, $meaning") {
                Speaker.say(text, store.voice)
                pointer?.item = item
            }
            .semantics { selected = on },
    ) {
        Box(Modifier.fillMaxWidth().height(116.dp)) {
            SceneCrop(img, item, modifier = Modifier.matchParentSize())
        }
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(symbol("speaker.wave.2.fill"), null, tint = tone, modifier = Modifier.padding(top = 3.dp).size(13.dp))
            // room for two lines in every card, so a row of cards has one height
            Column(Modifier.weight(1f).heightIn(min = 58.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = tone, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(meaning, style = Type.caption, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
