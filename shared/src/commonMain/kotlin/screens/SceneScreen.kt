package com.karrarabdali.languages.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.*
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.lessons.GrammarStage
import com.karrarabdali.languages.lessons.LocalScenePointer
import com.karrarabdali.languages.lessons.ScenePointer
import com.karrarabdali.languages.lessons.UnitGrammarView
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.QuizResult
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.random.Random

/// Opens a vocabulary unit: a picture scene or the alphabet.
@Composable
fun UnitScreen(entry: UnitEntry) {
    val store = LocalCourseStore.current
    // The bar shows the unit's name once it has come, as the iOS screen's navigation title.
    var title by remember(entry.id) { mutableStateOf(entry.title ?: "") }
    Column(Modifier.fillMaxSize().paperBackground()) {
        ScreenBar(title)
        Box(Modifier.weight(1f)) {
            AsyncContent(entry.id, load = { store.unit(entry.id) }) { unit ->
                LaunchedEffect(unit) { title = unit.title }
                CourseScript(unit.level) {
                    when (unit) {
                        is SceneUnit -> SceneScreen(unit)
                        is AlphabetUnit -> AlphabetScreen(unit)
                    }
                }
            }
        }
    }
}

/// A picture scene. The whole picture stays pinned at the top with a magnifier on the chosen word under
/// it; the word list scrolls underneath and the player sits at the bottom. Tapping a number or a word
/// never moves the picture. As on the website: Learn (listen and repeat, then cover and say), three
/// games, and the scene's grammar.
@Composable
fun SceneScreen(scene: SceneUnit, initialMode: SceneMode = SceneMode.Learn) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val scope = rememberCoroutineScope()
    var image by remember(scene.id) { mutableStateOf<ImageBitmap?>(null) }
    var mode by remember(scene.id) { mutableStateOf(initialMode) }
    /// What the grammar points at: the picture zooms to it.
    val pointer = remember(scene.id) { ScenePointer() }
    LaunchedEffect(mode) { pointer.item = null }
    val player = remember(scene.id) { ReadAlong() }
    /// "Cover and say": the words hide; the voice says the number, the learner says the word.
    var cover by rememberStored("scene.cover", false)
    /// Learn: the numbers on the picture (a button on its corner hides them to show the painting).
    val showNumbers = rememberStored("scene.dots", true)
    /// Learn: the picture zooms to each word as it is chosen.
    val follow = rememberStored("scene.follow", false)
    /// The voice says each word's number first (Settings can turn it off).
    val sayNumbers = remember { Settings().getBoolean(SayNumbers.key, true) }
    /// Covered words the voice has said (or the learner tapped) this round.
    var revealed by remember(scene.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var gameName by rememberStored("scene.game", SceneGame.Find.rawValue)
    val rounds = remember(scene.id) { WordRounds() }
    var shown by remember(scene.id) { mutableStateOf(false) }

    val tone = scene.level.tone
    val game = SceneGame.from(gameName)
    /// The chosen word: where the player's cursor is.
    val selected: Int? = if (player.touched) player.index else null
    fun isCovered(i: Int) = cover && i !in revealed

    /// Each word the player says, with its number first unless the learner turned numbers off.
    /// Listening: time to repeat it after. Cover and say: time to say it before the voice does.
    fun tracks(): List<ReadAlong.Track> {
        val numbers = store.course?.numbers ?: emptyList()
        return scene.items.mapIndexed { i, item ->
            // "jeden." with its full stop, as the website says it: one recording of each number serves every scene
            val number = if (sayNumbers) (if (i < numbers.size) numbers[i] + "." else "${i + 1}.") else null
            if (cover) ReadAlong.Track(Speaker.spoken(item.w), lead = number, gap = 2.2, pause = 0.8)
            else ReadAlong.Track(Speaker.spoken(item.w), lead = number, pause = 1.6)
        }
    }

    fun say(i: Int?) {
        if (i == null || i >= scene.items.size) return
        Speaker.say(scene.items[i].w, store.voice)
    }

    fun nextRound() {
        shown = false
        val t = rounds.target
        if (game == SceneGame.Name || t == null) return
        scope.launch {
            delay(300)
            if (rounds.target == t && rounds.result == null) say(t)
        }
    }

    /// Eight words: missed ones first, then new ones, then the ones known well (as on the website).
    fun startGame() {
        val scored = scene.items.indices.shuffled().map { i ->
            val box = progress.box(scene.id, scene.items[i].w)
            val priority = box?.let { if (it == 0) -1.0 else it.toDouble() } ?: 0.0
            i to priority + Random.nextDouble(0.0, 0.9)
        }
        rounds.start(scored.sortedBy { it.second }.take(WordRounds.size).map { it.first }.shuffled())
        nextRound()
    }

    fun choose(next: SceneMode) {
        if (next == mode) return
        mode = next
        player.stop()
        Speaker.stop()
        if (next == SceneMode.Games) startGame()
    }

    fun setCover(value: Boolean) {
        if (value == cover) return
        cover = value
        revealed = emptySet()
        player.load(tracks(), store.voice)
    }

    fun heardIndexes(): Set<Int> {
        val heard = progress.heardWords(scene.id)
        return scene.items.indices.filter { scene.items[it].w in heard }.toSet()
    }

    fun heardCurrent() {
        if (!player.isPlaying || player.index >= scene.items.size) return
        progress.heard(scene.id, scene.items[player.index].w, of = scene.items.size)
    }

    /// A tapped word: while playing, the player goes on from it; while paused, it is said once.
    fun select(i: Int) {
        val item = scene.items[i]
        if (cover) revealed = revealed + i
        player.tap(i, say = item.w)
        progress.heard(scene.id, item.w, of = scene.items.size)
    }

    fun answer(right: Boolean, text: String) {
        val t = rounds.target ?: return
        rounds.answer(right, Markup.plain(text))
        progress.mark(scene.id, scene.items[t].w, right)
        say(t)
    }

    fun find(i: Int) {
        val t = rounds.target ?: return
        if (rounds.result != null) return
        val item = scene.items[t]
        val slots = mapOf<String, Any>("num" to t + 1, "w" to item.w, "tr" to item.t(store.lang))
        answer(i == t, if (i == t) T("Yes! {num}: {w} ({tr}).", slots) else T("Not quite. It was {num}: {w} ({tr}).", slots))
    }

    fun name(i: Int) {
        val t = rounds.target ?: return
        val item = scene.items[t]
        val slots = mapOf<String, Any>("w" to item.w, "tr" to item.t(store.lang))
        answer(i == t, if (i == t) T("Yes! {w} means {tr}.", slots) else T("This is {w} ({tr}).", slots))
    }

    fun spell(typed: String) {
        val t = rounds.target ?: return
        val item = scene.items[t]
        // Arabic is typed without its vowel marks
        val target = Arabic.bare(Markup.plain(item.w)).lowercase()
        val given = Arabic.bare(typed).lowercase()
        val right = given == target
        val near = !right && given.withoutSpecialLetters == target.withoutSpecialLetters
        val slots = mapOf<String, Any>("w" to item.w, "tr" to item.t(store.lang))
        answer(right, if (right) T("Yes! {w}.", slots) else if (near) T("Almost. Watch the special letters: {w}.", slots) else T("It is {w} ({tr}).", slots))
    }

    fun finishGame() {
        progress.finishGame(game.rawValue, scene.id, rounds.stars)
        if (game == SceneGame.Find) progress.finishScene(scene.id)
    }

    fun tapDot(i: Int) {
        if (mode == SceneMode.Games) {
            if (game == SceneGame.Find) find(i)
        } else {
            select(i)
        }
    }

    LaunchedEffect(scene.id) {
        player.load(tracks(), store.voice)
        player.sayOnSkip = true
        image = try {
            ImageStore.image(store.asset(scene.img))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    LaunchedEffect(player) {
        snapshotFlow { player.word }.collect { word ->
            if (cover && word != null) revealed = revealed + player.index
        }
    }
    LaunchedEffect(player) {
        snapshotFlow { player.rounds }.drop(1).collect {
            if (cover) progress.finishCover(scene.id)
            revealed = emptySet()
        }
    }
    LaunchedEffect(player.index, player.isPlaying) { heardCurrent() }
    DisposableEffect(scene.id) { onDispose { player.stop() } }

    val canvasSelection: Int? = when (mode) {
        SceneMode.Learn -> selected
        SceneMode.Games -> if (game == SceneGame.Find) (if (rounds.result != null) rounds.target else null) else rounds.target
        SceneMode.Grammar -> null
    }
    val heard = heardIndexes()

    CompositionLocalProvider(LocalScenePointer provides pointer) {
    Column(Modifier.fillMaxSize()) {
        PinnedPictureLayout(
            aspect = image?.let { it.width.toFloat() / it.height } ?: (16f / 9f),
            maxShare = 0.42f,
            scrollKey = mode,
            modifier = Modifier.weight(1f),
            picture = {
                if (mode == SceneMode.Grammar) {
                    GrammarStage(scene, Modifier.fillMaxSize())
                } else {
                    SceneCanvas(
                        image, scene.items, canvasSelection,
                        heard = if (mode == SceneMode.Games) rounds.rightItems else heard, tone = tone,
                        numbers = if (mode == SceneMode.Learn) showNumbers else null,
                        follow = if (mode == SceneMode.Learn) follow else null,
                        modifier = Modifier.fillMaxSize().background(Theme.ink.copy(alpha = 0.06f)),
                        onTap = ::tapDot,
                    )
                }
            },
            bar = {
                Column {
                    StepBar(
                        listOf(SceneMode.Learn, SceneMode.Games, SceneMode.Grammar), mode, ::choose,
                        label = { it.label },
                        done = {
                            when (it) {
                                SceneMode.Learn -> progress.sceneDone(scene.id) && progress.coverDone(scene.id)
                                SceneMode.Games -> progress.gamesDone(scene.id)
                                SceneMode.Grammar -> progress.grammarDone(scene.id)
                            }
                        },
                    )
                    when (mode) {
                        SceneMode.Learn -> WordPanel(
                            scene, selected, covered = selected?.let(::isCovered) ?: false,
                            yourTurn = player.yourTurn, tone = tone,
                        )
                        SceneMode.Games -> {
                            GamePicker(scene.id, game, onSelect = {
                                if (it != game) {
                                    gameName = it.rawValue
                                    startGame()
                                }
                            }, tone = tone)
                            GamePanel(scene, game, rounds, shown, tone, show = { shown = true }, say = { say(rounds.target) })
                        }
                        SceneMode.Grammar -> {}
                    }
                }
            },
        ) {
            when (mode) {
                SceneMode.Learn -> WordGrid(
                    scene, player, cover, sayNumbers, selected, heard, tone,
                    isCovered = ::isCovered, setCover = ::setCover, select = ::select,
                )
                SceneMode.Games -> GameContent(
                    scene, game, rounds, tone,
                    again = ::startGame, name = ::name, spell = ::spell,
                    next = {
                        rounds.next()
                        if (rounds.done) finishGame() else nextRound()
                    },
                )
                SceneMode.Grammar -> Box(Modifier.padding(16.dp).navigationBarsPadding()) { UnitGrammarView(scene) }
            }
        }
        AnimatedVisibility(mode == SceneMode.Learn, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Box(Modifier.background(Theme.paper).navigationBarsPadding().padding(top = 4.dp)) {
                PlayerBar(player, playerTitle(scene, player, cover, selected, ::isCovered), playerSubtitle(player, cover, sayNumbers, selected), tone)
            }
        }
    }
    }
}

enum class SceneMode {
    Learn, Games, Grammar;

    val label: String
        get() = when (this) {
            Learn -> T("Learn")
            Games -> T("Games")
            Grammar -> T("Grammar")
        }
}

private fun playerTitle(scene: SceneUnit, player: ReadAlong, cover: Boolean, selected: Int?, isCovered: (Int) -> Boolean): String {
    val i = selected
    if (i == null || i >= scene.items.size) {
        return if (cover) T("Cover and say") + ": " + T("{n} words", n = scene.items.size) else T("Play all {n} words", n = scene.items.size)
    }
    return if (isCovered(i)) "${i + 1} · " + T("say the word") else "${i + 1} · ${Markup.plain(scene.items[i].w)}"
}

private fun playerSubtitle(player: ReadAlong, cover: Boolean, sayNumbers: Boolean, selected: Int?): String {
    if (player.yourTurn) return if (cover) T("Your turn: say the word now") else T("Your turn: say it")
    if (player.isPlaying) return if (cover) T("Say each word before the voice does") else T("Listen, then say it in the pause")
    if (selected != null) return T("Paused · Play goes on from here")
    if (cover) return if (sayNumbers) T("The words hide. Say each one after its number") else T("Say each word before the voice does")
    return T("Listen and repeat each word")
}

// MARK: Learn

@Composable
private fun WordGrid(
    scene: SceneUnit,
    player: ReadAlong,
    cover: Boolean,
    sayNumbers: Boolean,
    selected: Int?,
    heard: Set<Int>,
    tone: Color,
    isCovered: (Int) -> Boolean,
    setCover: (Boolean) -> Unit,
    select: (Int) -> Unit,
) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val requesters = remember(scene.id) { List(scene.items.size) { ViewAnchor() } }
    LaunchedEffect(player.index, player.isPlaying) {
        if (player.isPlaying && player.index < requesters.size) requesters[player.index].reveal()
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScriptChips()
        SegmentBar(T("How to learn"), listOf(false, true), cover, setCover) { if (it) T("Cover and say") else T("Listen and repeat") }
        Text(
            if (!cover) T("Listen to each word and say it after the voice.")
            else if (sayNumbers) T("The words hide. When you hear the number, say the word, then listen to check.")
            else T("The words hide. When a number lights up, say the word, then check."),
            style = Type.footnote, color = Theme.inkSoft,
        )
        CardGrid(minimum = 165.dp, spacing = 8.dp, count = scene.items.size) { i ->
            Box(Modifier.viewAnchor(requesters[i])) {
                WordRow(
                    i + 1, scene.items[i], selected == i, covered = isCovered(i),
                    speaking = player.isPlaying && player.index == i, heard = i in heard, tone = tone,
                ) { select(i) }
            }
        }
        val listened = progress.sceneDone(scene.id)
        val coveredDone = progress.coverDone(scene.id)
        val note = if (listened && coveredDone) T("All done! Now try the games.")
        else if (listened) T("You have heard every word. Now switch to Cover and say.") else null
        if (note != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Icon(symbol("checkmark.seal.fill"), null, tint = Theme.good, modifier = Modifier.size(18.dp))
                Text(note, style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.good, textAlign = TextAlign.Center)
            }
        }
        Text(scene.alt(store.lang), style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.padding(top = 4.dp))
    }
}

/// A word of a scene in the list: its number, the word with its gender and what it means. The chosen
/// one is outlined; the one being said shows a moving speaker. Covered, only the number shows.
@Composable
fun WordRow(
    number: Int,
    item: SceneItem,
    selected: Boolean,
    covered: Boolean = false,
    speaking: Boolean,
    heard: Boolean,
    tone: Color,
    action: () -> Unit,
) {
    val store = LocalCourseStore.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) Theme.tintSun else Theme.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) Theme.sun else Theme.hair, shape)
            .clickable(role = Role.Button, onClick = action)
            .semantics { this.selected = selected }
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { SceneDot(number, selected, heard = heard, tone = tone, size = 26.dp) }
        AnimatedContent(covered, modifier = Modifier.weight(1f)) { hidden ->
            if (hidden) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.clearAndSetSemantics { contentDescription = T("Hidden word {n}", n = number) },
                ) {
                    Box(Modifier.size(86.dp, 11.dp).background(Theme.ink.copy(alpha = 0.12f), CircleShape))
                    Box(Modifier.size(58.dp, 8.dp).background(Theme.ink.copy(alpha = 0.07f), CircleShape))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RichText(
                            item.w, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink, maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        item.g?.let { GenderMark(it.rawValue, 12.dp) }
                        if (item.a != null) ArticleTag(item.a)
                    }
                    Rom(item.rom, size = 13.sp)
                    Text(item.gloss(store.lang).ifEmpty { " " }, style = Type.caption, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        AnimatedVisibility(speaking, enter = fadeIn(), exit = fadeOut()) {
            val pulse by rememberInfiniteTransition().animateFloat(0.35f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse))
            Icon(symbol("speaker.wave.2.fill"), null, tint = tone, modifier = Modifier.size(16.dp).alpha(pulse))
        }
    }
}

/// The chosen word under the picture: a magnifier on the thing itself, the word with its gender and
/// what it means. Covered, the word waits until the learner has said it.
@Composable
fun WordPanel(scene: SceneUnit, selected: Int?, covered: Boolean = false, yourTurn: Boolean = false, tone: Color) {
    val store = LocalCourseStore.current
    val item = selected?.let { if (it < scene.items.size) scene.items[it] else null }
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().background(Theme.card)
                // a word with vowel marks, its Latin letters and its meaning need more room
                .then(if (LocalScript.current.arabic) Modifier.heightIn(min = 112.dp).padding(vertical = 4.dp) else Modifier.height(90.dp))
                .padding(horizontal = 16.dp),
        ) {
            Loupe(scene.img, item, number = selected?.let { it + 1 }, size = 68.dp, tone = tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (item != null && !covered) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RichText(item.w, style = display(22.sp), color = Theme.ink, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                        item.g?.let { GenderMark(it.rawValue, 16.dp) }
                        if (item.a != null) ArticleTag(item.a)
                    }
                    Rom(item.rom)
                    Text(item.gloss(store.lang), style = Type.subheadline, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (yourTurn) TurnLabel(T("Your turn: say it"), tone)
                } else if (item != null) {
                    Text(T("What is it in {lang}?"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                    if (yourTurn) TurnLabel(T("Say it now"), tone)
                    else Text(T("Say it, then listen to check."), style = Type.subheadline, color = Theme.inkSoft)
                } else {
                    Text(T("Tap a number or a word"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                    Text(T("or press Play. The magnifier shows it up close."), style = Type.subheadline, color = Theme.inkSoft)
                }
            }
            if (item != null && !covered) {
                item.hint?.only(store.lang)?.let { HintButton(it, tone) }
                SpeakButton(item.w, size = 40.dp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Theme.hair))
    }
}

@Composable
private fun TurnLabel(text: String, tone: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(symbol("mic.fill"), null, tint = tone, modifier = Modifier.size(13.dp))
        Text(text, style = Type.caption, fontWeight = FontWeight.Bold, color = Theme.ink)
    }
}

// MARK: Games

@Composable
private fun GameContent(
    scene: SceneUnit,
    game: SceneGame,
    rounds: WordRounds,
    tone: Color,
    again: () -> Unit,
    name: (Int) -> Unit,
    spell: (String) -> Unit,
    next: () -> Unit,
) {
    Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (rounds.done) {
            QuizResult(rounds.right, rounds.total, rounds.stars, again)
        } else {
            Text(game.how, style = Type.subheadline, color = Theme.inkSoft)
            ProgressBar(rounds.step.toDouble() / maxOf(rounds.total, 1), tone = tone, height = 8.dp)
            when (game) {
                SceneGame.Find -> if (rounds.result == null) Text(T("Pinch the picture to zoom in."), style = Type.footnote, color = Theme.inkSoft)
                SceneGame.Name -> NameItOptions(scene, rounds, name)
                SceneGame.Spell -> SpellItBox(scene, rounds, spell)
            }
            val right = rounds.result
            AnimatedVisibility(right != null, enter = expandVertically() + fadeIn(), exit = fadeOut()) {
                if (right != null) RoundFeedback(right, rounds.note, rounds.last, next)
            }
        }
    }
}

// MARK: Alphabet

/// The example word with every place its letter appears in the accent colour, as on the website:
/// ą marked in "ząb" for Ą, "ch" in "chleb".
fun markedLetter(word: String, letter: String, accent: Color): AnnotatedString {
    val plain = Markup.plain(word)
    val low = plain.lowercase()
    val key = letter.lowercase()
    return buildAnnotatedString {
        append(plain)
        if (key.isEmpty() || low.length != plain.length) return@buildAnnotatedString
        var i = low.indexOf(key)
        while (i >= 0) {
            addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Black), i, i + key.length)
            i = low.indexOf(key, i + key.length)
        }
    }
}

/// The alphabet: every letter with its name and a word. The chosen letter stays big at the top. The Arabic one runs
/// from the right, always shows its vowel marks, and has the game "Find the letter".
@Composable
fun AlphabetScreen(unit: AlphabetUnit) {
    if (!LocalScript.current.arabic) {
        LettersPage(unit)
        return
    }
    var part by remember(unit.id) { mutableStateOf(AlphabetPart.Letters) }
    AllMarks {
        Column(Modifier.fillMaxSize().paperBackground()) {
            StepBar(
                AlphabetPart.entries, part, { Speaker.stop(); part = it },
                label = { if (it == AlphabetPart.Letters) T("alpha.tabLetters") else T("alpha.tabGame") },
            )
            Box(Modifier.weight(1f)) { if (part == AlphabetPart.Letters) LettersPage(unit) else LetterGame(unit) }
        }
    }
}

@Composable
private fun LettersPage(unit: AlphabetUnit) {
    val arabic = LocalScript.current.arabic
    val store = LocalCourseStore.current
    val scope = rememberCoroutineScope()
    var selected by remember(unit.id) { mutableStateOf<Letter?>(null) }
    DisposableEffect(unit.id) { onDispose { Speaker.stop() } }
    val all = remember(unit.id) { unit.letters + unit.pairs }
    val at = selected?.let { all.indexOf(it) }?.takeIf { it >= 0 }
    val scroll = rememberScrollState()
    // where each tile is, to bring the chosen one into view when back and next walk past the screen
    val tops = remember(unit.id) { mutableMapOf<Letter, Float>() }
    var gridTop by remember { mutableStateOf(0f) }
    var gridHeight by remember { mutableStateOf(0) }

    fun pick(letter: Letter) {
        selected = letter
        scope.launch {
            Speaker.speak(letter.name, store.voice)
            if (selected == letter) Speaker.say(letter.w, store.voice)
        }
        tops[letter]?.let { top ->
            scope.launch { scroll.animateScrollTo((scroll.value + top - gridTop - gridHeight / 2f + 40f).toInt().coerceAtLeast(0)) }
        }
    }
    fun step(by: Int) = pick(all[at?.let { (it + by + all.size) % all.size } ?: 0])

    @Composable
    fun Grid(letters: List<Letter>) = CourseDirection {
        CardGrid(minimum = 70.dp, spacing = 8.dp, count = letters.size) { k ->
            val letter = letters[k]
            val on = selected == letter
            val shape = RoundedCornerShape(14.dp)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 70.dp)
                    .onGloballyPositioned { tops[letter] = it.positionInRoot().y }
                    .clip(shape)
                    .background(if (on) Theme.tintSun else Theme.card)
                    .border(if (on) 2.dp else 1.dp, if (on) Theme.sun else Theme.hair, shape)
                    .clickable(role = Role.Button) { pick(letter) }
                    .semantics { this.selected = on },
            ) {
                Text(letter.l, style = badge(26.sp), fontWeight = FontWeight.Black, color = if (letter.special == true) Theme.accent else Theme.ink)
                Text(if (arabic) markedArabicLetter(letter.w, letter.l, Theme.accent) else markedLetter(letter.w, letter.l, Theme.accent), style = Type.caption2, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    Column(Modifier.fillMaxSize().paperBackground()) {
        val swipe = Modifier.pointerInput(unit.id) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = { if (dx < -60f) step(1) else if (dx > 60f) step(-1) },
            ) { _, amount -> dx += amount }
        }
        if (arabic) ArabicLetterHero(selected, unit.intro(store.lang), swipe) else LetterHero(selected, unit.intro(store.lang), swipe)
        Column(
            Modifier.weight(1f)
                .onGloballyPositioned { gridTop = it.positionInRoot().y; gridHeight = it.size.height }
                .verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Grid(unit.letters)
            if (unit.pairs.isNotEmpty()) {
                BlockTitle(if (arabic) T("alpha.pairs") else T("Letters that go together"), "link")
                if (arabic) Text(T("alpha.pairsLede"), style = Type.subheadline, color = Theme.inkSoft)
                Grid(unit.pairs)
            }
        }
        // back and next under the letters, with the neighbouring letters on the buttons, so the
        // alphabet can be walked through one letter at a time with the thumb
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().background(Theme.card).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            StepButton(
                at?.let { all[(it - 1 + all.size) % all.size].l } ?: "", "chevron.right", before = true,
                label = T("alpha.prev"), enabled = at != null,
            ) { step(-1) }
            Text(
                at?.let { T("alpha.at", mapOf("total" to all.size), n = it + 1) } ?: T("alpha.count", mapOf("p" to unit.pairs.size), n = unit.letters.size),
                style = Type.footnote, color = Theme.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            StepButton(
                at?.let { all[(it + 1) % all.size].l } ?: all.firstOrNull()?.l.orEmpty(), "chevron.right", before = false,
                label = T("alpha.next"),
            ) { step(1) }
        }
    }
}

/// A capsule with a letter and an arrow: "‹ A", "C ›".
@Composable
private fun StepButton(text: String, symbol: String, before: Boolean, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.widthIn(min = 96.dp).height(48.dp).alpha(if (enabled) 1f else 0.35f).clip(CircleShape)
            .background(Theme.ink.copy(alpha = 0.08f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 18.dp),
    ) {
        // the same chevron as next, turned round ("chevron.left" is the back arrow of the screen bar)
        if (before) Icon(symbol("chevron.right"), null, tint = Theme.ink, modifier = Modifier.size(20.dp).graphicsLayer(scaleX = -1f))
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
        if (!before) Icon(symbol(symbol), null, tint = Theme.ink, modifier = Modifier.size(20.dp))
    }
}

/// The chosen letter, big, with a picture of its example word beside it: "A", then a bus for "autobus".
/// Before a letter is chosen it shows the alphabet's introduction.
@Composable
fun LetterHero(letter: Letter?, intro: String, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    Box(modifier.fillMaxWidth().heightIn(min = 132.dp).background(Theme.tintSun).padding(16.dp), contentAlignment = Alignment.CenterStart) {
        if (letter != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        Text(letter.l, style = badge(58.sp), fontWeight = FontWeight.Black, color = if (letter.special == true) Theme.accent else Theme.ink)
                        Text(letter.name, style = Type.headline, color = Theme.inkSoft, modifier = Modifier.padding(bottom = 10.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(markedLetter(letter.w, letter.l, Theme.accent), style = display(24.sp), color = Theme.ink)
                        SpeakButton(letter.w, size = 34.dp)
                    }
                    val tr = letter.t(store.lang)
                    if (!tr.repeats(Markup.plain(letter.w))) Text(tr, style = Type.subheadline, color = Theme.inkSoft)
                    Text(letter.sound(store.lang), style = Type.footnote, color = Theme.ink, maxLines = 2)
                }
                if (letter.card != PictureCard.None) {
                    val shape = RoundedCornerShape(20.dp)
                    WordPicture(
                        letter.card,
                        Modifier.size(112.dp).clip(shape).border(1.dp, Theme.hair, shape)
                            .semantics { contentDescription = Markup.plain(letter.w) },
                    )
                }
            }
        } else {
            Text(intro, style = Type.callout, color = Theme.ink)
        }
    }
}
